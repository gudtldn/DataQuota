package dev.gudtldn.dataquota.domain.repository

import dev.gudtldn.dataquota.domain.model.CycleState
import dev.gudtldn.dataquota.domain.model.DailyRecord
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/**
 * 사용량 데이터의 출입구입니다. domain은 이 인터페이스만 알고, Room/NetworkStatsManager 등
 * 실제 구현(data 계층)은 모릅니다 — 그래서 UseCase는 순수 JVM에서 fake 구현으로도 테스트할 수 있습니다.
 */
interface UsageRepository {
    /** 폴링 시점의 셀룰러 누적 바이트 스냅샷을 기록합니다. */
    suspend fun recordSnapshot(cumulativeBytes: Long, cycleStartMs: Long, timestampMs: Long)

    /** [cycleStart]~[cycleEnd] 구간의 [CycleState]를 실시간으로 관찰합니다. */
    fun observeCycleState(cycleStart: LocalDate, cycleEnd: LocalDate, monthlyQuotaBytes: Long): Flow<CycleState>

    /** 하루가 끝났을 때(자정 경과) 그날의 최종 기록을 확정해 저장합니다. */
    suspend fun confirmDailyRecord(record: DailyRecord)

    /**
     * [beforeMs]보다 이전에 기록된 스냅샷 중 가장 최근 것의 누적 바이트를 돌려줍니다.
     * 하루가 끝난 시점의 누적량을 구할 때 쓰며, 해당 주기에 스냅샷이 없으면 null입니다.
     */
    suspend fun latestCumulativeBefore(cycleStartMs: Long, beforeMs: Long): Long?

    /** [cycleStartMs]보다 이전 주기의 스냅샷을 정리합니다. */
    suspend fun pruneOlderCycles(cycleStartMs: Long)
}
