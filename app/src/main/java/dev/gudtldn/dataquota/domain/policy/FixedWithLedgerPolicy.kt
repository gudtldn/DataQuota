package dev.gudtldn.dataquota.domain.policy

import dev.gudtldn.dataquota.domain.model.CycleCalculator
import dev.gudtldn.dataquota.domain.model.CycleState
import dev.gudtldn.dataquota.domain.model.LedgerType
import java.time.LocalDate
import javax.inject.Inject

/**
 * 고정 할당 + 원장(저축/차용) 정책: 기준 몫은 "월 총량 / 월 일수"로 고정하고,
 * 그날 원장에 쌓인 저축(BANKED)/차용(BORROWED)/수동보정(MANUAL_OFFSET) 항목을 더해 최종 할당을 낸다.
 *
 * baseShare는 [CycleCalculator.totalDaysInCycle]에서 나오므로 28/29/30/31일 달이 자동 반영된다.
 * 저축/차용 누적 로직(원장에 얼마를 쌓을지) 자체는 UseCase 책임이고, 이 정책은 "그날 원장 합계"만 읽는다.
 */
class FixedWithLedgerPolicy @Inject constructor() : QuotaPolicy {

    override val id: String = "fixed_with_ledger"

    override fun computeDailyAllowance(cycle: CycleState, date: LocalDate): Long {
        val totalDays = CycleCalculator.totalDaysInCycle(cycle.cycleStart, cycle.cycleEnd)
        if (totalDays <= 0) return 0
        val baseShare = cycle.monthlyQuotaBytes / totalDays

        val adjustment = cycle.ledger
            .filter { it.date == date }
            .sumOf { entry ->
                when (entry.type) {
                    LedgerType.BANKED -> entry.bytes
                    LedgerType.BORROWED -> -entry.bytes
                    LedgerType.MANUAL_OFFSET -> entry.bytes // 부호를 그대로 반영
                }
            }

        return (baseShare + adjustment).coerceAtLeast(0)
    }
}
