package dev.gudtldn.dataquota.service

import dev.gudtldn.dataquota.blocking.BlockingEngine
import dev.gudtldn.dataquota.blocking.BlockingState
import dev.gudtldn.dataquota.blocking.EngineId
import dev.gudtldn.dataquota.domain.model.BlockReason
import dev.gudtldn.dataquota.domain.model.CycleState
import dev.gudtldn.dataquota.domain.model.DailyRecord
import dev.gudtldn.dataquota.domain.model.LedgerEntry
import dev.gudtldn.dataquota.domain.repository.BlockEventRepository
import dev.gudtldn.dataquota.domain.repository.CellularUsageSource
import dev.gudtldn.dataquota.domain.repository.LedgerRepository
import dev.gudtldn.dataquota.domain.repository.UsageRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** 메모리에만 저장하는 [UsageRepository]입니다. 시간대가 있어야 주기 시작 시각(epoch millis)을 계산할 수 있습니다. */
class FakeUsageRepository(private val zone: ZoneId) : UsageRepository {

    data class Snapshot(val cumulativeBytes: Long, val cycleStartMs: Long, val timestampMs: Long)

    val snapshots = mutableListOf<Snapshot>()
    val records = mutableMapOf<LocalDate, DailyRecord>()

    override suspend fun recordSnapshot(cumulativeBytes: Long, cycleStartMs: Long, timestampMs: Long) {
        snapshots.add(Snapshot(cumulativeBytes, cycleStartMs, timestampMs))
    }

    override fun observeCycleState(
        cycleStart: LocalDate,
        cycleEnd: LocalDate,
        monthlyQuotaBytes: Long,
    ): Flow<CycleState> = flow {
        val cycleStartMs = cycleStart.atStartOfDay(zone).toInstant().toEpochMilli()
        val latest = snapshots.filter { it.cycleStartMs == cycleStartMs }.maxByOrNull { it.timestampMs }
        emit(
            CycleState(
                cycleStart = cycleStart,
                cycleEnd = cycleEnd,
                monthlyQuotaBytes = monthlyQuotaBytes,
                cumulativeUsedBytes = latest?.cumulativeBytes ?: 0,
                dailyRecords = records.values.filter { it.date >= cycleStart && it.date < cycleEnd }.sortedBy { it.date },
            )
        )
    }

    override suspend fun confirmDailyRecord(record: DailyRecord) {
        records[record.date] = record
    }

    override suspend fun latestCumulativeBefore(cycleStartMs: Long, beforeMs: Long): Long? =
        snapshots.filter { it.cycleStartMs == cycleStartMs && it.timestampMs < beforeMs }
            .maxByOrNull { it.timestampMs }?.cumulativeBytes

    override suspend fun pruneOlderCycles(cycleStartMs: Long) {
        snapshots.removeAll { it.cycleStartMs < cycleStartMs }
    }
}

class FakeLedgerRepository : LedgerRepository {
    val entries = mutableListOf<LedgerEntry>()

    override fun observeLedger(cycleStart: LocalDate, cycleEnd: LocalDate): Flow<List<LedgerEntry>> =
        flowOf(entries.filter { it.date >= cycleStart && it.date < cycleEnd })

    override suspend fun addEntry(entry: LedgerEntry) {
        entries.add(entry)
    }
}

class FakeCellularUsageSource(var cumulativeBytes: Long?) : CellularUsageSource {
    override fun queryCumulativeCellularBytes(cycleStartMs: Long, nowMs: Long): Long? = cumulativeBytes
}

class FakeBlockEventRepository : BlockEventRepository {
    data class Event(val id: Long, val reason: BlockReason, val startedAt: Instant, var endedAt: Instant? = null)

    val events = mutableListOf<Event>()

    override suspend fun start(reason: BlockReason, engineId: String, at: Instant): Long {
        val id = events.size + 1L
        events.add(Event(id, reason, at))
        return id
    }

    override suspend fun close(id: Long, at: Instant) {
        events.first { it.id == id }.endedAt = at
    }
}

/** 호출 기록을 남기는 [BlockingEngine]입니다. 켜기/끄기는 실제 서비스와 달리 즉시 상태에 반영됩니다. */
class FakeBlockingEngine : BlockingEngine {
    override val id: EngineId = EngineId.VPN

    private val _state = MutableStateFlow(BlockingState(EngineId.VPN, isBlocking = false))
    override val state: StateFlow<BlockingState> = _state

    var available = true
    var failOnSetBlocked = false
    val setBlockedCalls = mutableListOf<Boolean>()

    override suspend fun isAvailable(): Boolean = available

    override suspend fun setBlocked(blocked: Boolean): Result<Unit> {
        setBlockedCalls.add(blocked)
        if (failOnSetBlocked) return Result.failure(IllegalStateException("engine failure"))
        _state.value = BlockingState(EngineId.VPN, isBlocking = blocked)
        return Result.success(Unit)
    }
    /** 다른 VPN 앱이 켜져서 시스템이 이 앱의 VPN 동의를 회수한 상황을 흉내 냅니다. */
    fun revokeByAnotherVpn() {
        available = false
        _state.value = BlockingState(EngineId.VPN, isBlocking = false)
    }
}
