package dev.gudtldn.dataquota.domain.policy

import dev.gudtldn.dataquota.domain.model.CycleCalculator
import dev.gudtldn.dataquota.domain.model.CycleState
import java.time.LocalDate
import javax.inject.Inject

/**
 * 동적 재분배 정책입니다. 매일 "(월 총량 − 오늘 이전까지의 확정 사용량) / 남은 일수"로 다시 계산합니다.
 * 아낀 만큼 이후 몫이 자동으로 늘고, 많이 쓴 다음 날부터는 자동으로 줄어서 주기 말에 정확히 소진되도록 수렴합니다.
 *
 * 남은 총량은 [date] 이전의 확정 기록만으로 구합니다. 오늘 사용분이 들어 있는 [CycleState.cumulativeUsedBytes]를
 * 쓰면 오늘 쓸수록 오늘 몫이 줄어서 차단 기준이 R/(n+1)로 내려갑니다(마지막 날에는 남은 양의 절반).
 *
 * 윤년과 월경계는 [CycleCalculator.remainingDaysInclusive]가 [CycleState.cycleEnd] 기준으로 계산하므로,
 * 이 정책은 그 결과를 나눗셈에만 사용합니다.
 */
class DynamicRedistributionPolicy @Inject constructor() : QuotaPolicy {

    override val id: String = "dynamic_redistribution"

    override fun computeDailyAllowance(cycle: CycleState, date: LocalDate): Long {
        val remainingDays = CycleCalculator.remainingDaysInclusive(cycle.cycleEnd, date)
        if (remainingDays <= 0) return 0

        val confirmedUsedBeforeDate = cycle.dailyRecords
            .filter { it.date < date }
            .sumOf { it.usedBytes }
        val remainingQuota = cycle.monthlyQuotaBytes - confirmedUsedBeforeDate
        if (remainingQuota <= 0) return 0

        // 정수 나눗셈(버림)입니다. 마지막 날(remainingDays == 1)에는 남은 할당 전부가 오늘 몫이 됩니다.
        return remainingQuota / remainingDays
    }
}
