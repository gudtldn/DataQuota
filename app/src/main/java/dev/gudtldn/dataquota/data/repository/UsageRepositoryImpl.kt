package dev.gudtldn.dataquota.data.repository

import dev.gudtldn.dataquota.data.local.db.DailyUsageDao
import dev.gudtldn.dataquota.data.local.db.DailyUsageEntity
import dev.gudtldn.dataquota.data.local.db.UsageSnapshotDao
import dev.gudtldn.dataquota.data.local.db.UsageSnapshotEntity
import dev.gudtldn.dataquota.domain.model.CycleState
import dev.gudtldn.dataquota.domain.model.DailyRecord
import dev.gudtldn.dataquota.domain.repository.UsageRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/**
 * [UsageRepository] 구현체입니다. ledger는 이 클래스의 책임이 아니므로(단일 책임 분리),
 * 반환하는 [CycleState.ledger]는 항상 기본값(빈 리스트)입니다 — 원장까지 합쳐진 완전한
 * [CycleState]가 필요한 호출부(Phase 4 ViewModel)가 [dev.gudtldn.dataquota.domain.repository.LedgerRepository]와
 * combine해서 채워야 합니다.
 */
@Singleton
class UsageRepositoryImpl @Inject constructor(
    private val usageSnapshotDao: UsageSnapshotDao,
    private val dailyUsageDao: DailyUsageDao,
) : UsageRepository {

    override suspend fun recordSnapshot(cumulativeBytes: Long, cycleStartMs: Long, timestampMs: Long) {
        usageSnapshotDao.insert(
            UsageSnapshotEntity(timestampMs = timestampMs, cycleStartMs = cycleStartMs, cumulativeBytes = cumulativeBytes)
        )
    }

    override fun observeCycleState(cycleStart: LocalDate, cycleEnd: LocalDate, monthlyQuotaBytes: Long): Flow<CycleState> {
        val cycleStartMs = cycleStart.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

        return combine(
            dailyUsageDao.observeRange(cycleStart, cycleEnd.minusDays(1)), // cycleEnd는 exclusive라서 하루 전까지 조회합니다.
            usageSnapshotDao.observeLatest(cycleStartMs),
        ) { dailyEntities, latestSnapshot ->
            val cumulativeUsed = latestSnapshot?.cumulativeBytes ?: 0L
            CycleState(
                cycleStart = cycleStart,
                cycleEnd = cycleEnd,
                monthlyQuotaBytes = monthlyQuotaBytes,
                cumulativeUsedBytes = cumulativeUsed,
                dailyRecords = dailyEntities.map { it.toDomain() },
            )
        }
    }

    override suspend fun confirmDailyRecord(record: DailyRecord) {
        dailyUsageDao.upsert(record.toEntity())
    }

    override suspend fun latestCumulativeBefore(cycleStartMs: Long, beforeMs: Long): Long? =
        usageSnapshotDao.latestCumulativeBefore(cycleStartMs, beforeMs)

    override suspend fun pruneOlderCycles(cycleStartMs: Long) {
        usageSnapshotDao.deleteOlderCycles(cycleStartMs)
    }

    private fun DailyUsageEntity.toDomain() = DailyRecord(
        date = date, usedBytes = usedBytes, allowanceBytes = allowanceBytes,
        carriedInBytes = carriedInBytes, borrowedBytes = borrowedBytes,
    )

    private fun DailyRecord.toEntity() = DailyUsageEntity(
        date = date, usedBytes = usedBytes, allowanceBytes = allowanceBytes,
        carriedInBytes = carriedInBytes, borrowedBytes = borrowedBytes,
    )
}
