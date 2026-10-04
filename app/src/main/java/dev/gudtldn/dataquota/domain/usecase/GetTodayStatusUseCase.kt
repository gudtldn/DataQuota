package dev.gudtldn.dataquota.domain.usecase

import dev.gudtldn.dataquota.domain.model.CycleCalculator
import dev.gudtldn.dataquota.domain.model.CycleState
import dev.gudtldn.dataquota.domain.model.TodayStatus
import dev.gudtldn.dataquota.domain.policy.QuotaPolicy
import dev.gudtldn.dataquota.domain.repository.LedgerRepository
import dev.gudtldn.dataquota.domain.repository.UsageRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject

/**
 * 오늘 하루의 사용 현황([TodayStatus])을 실시간으로 내보냅니다.
 *
 * 계산 자체(순수 부분)는 [computeStatus]로 분리했습니다. Room과 Flow 없이 [CycleState] 값만으로
 * JUnit이 모두 검증할 수 있게 하기 위해서입니다. [invoke]는 그 순수 함수에 실제 데이터를 흘려보내는 얇은 어댑터입니다.
 */
class GetTodayStatusUseCase @Inject constructor(
    private val usageRepository: UsageRepository,
    private val ledgerRepository: LedgerRepository,
) {
    operator fun invoke(
        cycleStart: LocalDate,
        cycleEnd: LocalDate,
        monthlyQuotaBytes: Long,
        policy: QuotaPolicy,
        today: LocalDate = LocalDate.now(),
        isBlocked: Boolean = false,
        manualOffsetBytes: Long = 0,
    ): Flow<TodayStatus> {
        return observeCycle(cycleStart, cycleEnd, monthlyQuotaBytes, manualOffsetBytes)
            .map { cycle -> computeStatus(cycle, policy, today, isBlocked) }
    }

    /**
     * 사용량, 원장, 수동 보정을 합친 주기 상태를 실시간으로 내보냅니다.
     * 오늘 상태뿐 아니라 차용 가능 여부처럼 주기 전체가 필요한 계산에서도 같은 값을 쓰도록 따로 꺼냈습니다.
     */
    fun observeCycle(
        cycleStart: LocalDate,
        cycleEnd: LocalDate,
        monthlyQuotaBytes: Long,
        manualOffsetBytes: Long = 0,
    ): Flow<CycleState> {
        return combine(
            usageRepository.observeCycleState(cycleStart, cycleEnd, monthlyQuotaBytes),
            ledgerRepository.observeLedger(cycleStart, cycleEnd),
        ) { cycle, ledger ->
            cycle.copy(ledger = ledger, manualOffsetBytes = manualOffsetBytes)
        }
    }

    companion object {
        /**
         * [CycleState]로부터 오늘 상태를 계산하는 순수 함수입니다.
         *
         * "오늘 사용량"은 [CycleState.dailyRecords]에 오늘자 레코드로 들어 있지 않습니다(하루가 끝나지 않아 확정 전이므로).
         * 대신 `cumulativeUsedBytes(주기 시작~현재 누적) − 확정된 과거 일자들의 합`으로 오늘 몫만 역산합니다.
         */
        fun computeStatus(cycle: CycleState, policy: QuotaPolicy, today: LocalDate, isBlocked: Boolean): TodayStatus {
            val allowance = policy.computeDailyAllowance(cycle, today)

            val confirmedUsedBeforeToday = cycle.dailyRecords
                .filter { it.date < today }
                .sumOf { it.usedBytes }
            val usedToday = (cycle.cumulativeUsedBytes - confirmedUsedBeforeToday).coerceAtLeast(0)
            val remaining = allowance - usedToday

            val totalDays = CycleCalculator.totalDaysInCycle(cycle.cycleStart, cycle.cycleEnd)
            val remainingDays = CycleCalculator.remainingDaysInclusive(cycle.cycleEnd, today)
            // 오늘을 포함해서 주기의 며칠째인지(1..totalDays)입니다.
            val elapsedDaysInclusive = (totalDays - remainingDays + 1).coerceIn(1, totalDays)
            val cycleProgressPercent = elapsedDaysInclusive.toFloat() / totalDays.toFloat()

            val usedSoFar = cycle.cumulativeUsedBytes + cycle.manualOffsetBytes
            val averagePerDay = usedSoFar.toDouble() / elapsedDaysInclusive
            val projectedCycleEndUsageBytes = (averagePerDay * totalDays).toLong()

            return TodayStatus(
                date = today,
                allowanceBytes = allowance,
                usedBytes = usedToday,
                remainingBytes = remaining,
                cycleProgressPercent = cycleProgressPercent,
                projectedCycleEndUsageBytes = projectedCycleEndUsageBytes,
                isBlocked = isBlocked,
            )
        }
    }
}
