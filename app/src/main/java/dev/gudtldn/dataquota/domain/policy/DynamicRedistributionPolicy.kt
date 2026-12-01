package dev.gudtldn.dataquota.domain.policy

import dev.gudtldn.dataquota.domain.model.CycleCalculator
import dev.gudtldn.dataquota.domain.model.CycleState
import dev.gudtldn.dataquota.domain.model.LedgerType
import java.time.LocalDate
import javax.inject.Inject

/**
 * 동적 재분배 정책입니다. 매일 "(월 총량 − 오늘 이전까지의 확정 사용량 − 수동 보정) / 남은 일수"로 기본 몫을 다시 계산하고,
 * 그날 원장에 기록된 차용분을 더해 최종 한도를 냅니다.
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

        val remainingQuota = remainingQuotaAtStartOf(cycle, date)
        if (remainingQuota <= 0) return 0

        // 정수 나눗셈(버림)입니다. 마지막 날(remainingDays == 1)에는 예비분을 뺀 남은 할당 전부가 오늘 몫이 됩니다.
        val baseAllowance = if (remainingDays == 1) {
            (remainingQuota - cycle.lastDayReserveBytes).coerceAtLeast(0)
        } else {
            remainingQuota / remainingDays
        }

        val borrowedToday = cycle.ledger
            .filter { it.date == date && it.type == LedgerType.BORROWED }
            .sumOf { it.bytes }

        return baseAllowance + borrowedToday
    }

    companion object {
        /** [date]가 시작되는 시점의 남은 총량입니다. 그날 사용분과 그날의 차용분은 포함하지 않습니다. */
        fun remainingQuotaAtStartOf(cycle: CycleState, date: LocalDate): Long {
            val confirmedUsedBeforeDate = cycle.dailyRecords
                .filter { it.date < date }
                .sumOf { it.usedBytes }
            return cycle.monthlyQuotaBytes - confirmedUsedBeforeDate - cycle.manualOffsetBytes
        }
    }
}
