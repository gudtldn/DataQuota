package dev.gudtldn.dataquota.domain.usecase

import dev.gudtldn.dataquota.domain.model.CycleCalculator
import dev.gudtldn.dataquota.domain.model.CycleState
import dev.gudtldn.dataquota.domain.model.TodayStatus
import dev.gudtldn.dataquota.domain.policy.QuotaPolicy
import dev.gudtldn.dataquota.domain.repository.UsageRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject

/**
 * 오늘 하루의 사용 현황([TodayStatus])을 실시간으로 노출한다.
 *
 * 계산 자체(순수 부분)는 [computeStatus]로 분리했다 — Room/Flow 없이 [CycleState] 값만으로
 * JUnit이 전부 검증할 수 있게 하기 위함이다. [invoke]는 그 순수 함수에 실제 데이터를 흘려보내는 얇은 어댑터일 뿐이다.
 */
class GetTodayStatusUseCase @Inject constructor(
    private val usageRepository: UsageRepository,
) {
    operator fun invoke(
        cycleStart: LocalDate,
        cycleEnd: LocalDate,
        monthlyQuotaBytes: Long,
        policy: QuotaPolicy,
        today: LocalDate = LocalDate.now(),
        isBlocked: Boolean = false,
    ): Flow<TodayStatus> {
        return usageRepository.observeCycleState(cycleStart, cycleEnd, monthlyQuotaBytes)
            .map { cycle -> computeStatus(cycle, policy, today, isBlocked) }
    }

    companion object {
        /**
         * [CycleState]로부터 오늘 상태를 계산하는 순수 함수.
         *
         * "오늘 사용량"은 [CycleState.dailyRecords]에 별도 오늘자 레코드로 들어있지 않다(아직 하루가
         * 끝나지 않아 확정되지 않았으므로). 대신 `cumulativeUsedBytes(주기 시작~현재 누적) − 확정된
         * 과거 일자들의 합`으로 today의 몫만 역산한다.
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
            // 오늘을 포함해 "주기 며칠째"인지 (1..totalDays)
            val elapsedDaysInclusive = (totalDays - remainingDays + 1).coerceIn(1, totalDays)
            val cycleProgressPercent = elapsedDaysInclusive.toFloat() / totalDays.toFloat()

            val averagePerDay = cycle.cumulativeUsedBytes.toDouble() / elapsedDaysInclusive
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
