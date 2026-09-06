package dev.gudtldn.dataquota.domain.policy

import dev.gudtldn.dataquota.domain.model.CycleCalculator
import dev.gudtldn.dataquota.domain.model.CycleState
import java.time.LocalDate
import javax.inject.Inject

/**
 * 동적 재분배 정책: 매일 "(월 총량 − 주기 누적 사용) / 남은 일수"로 재계산한다.
 * 아낀 만큼 자동으로 이후 몫이 늘고, 과하게 쓴 다음 날부터 자동으로 줄어들어
 * 주기 말에 정확히 소진되도록 수렴한다.
 *
 * 윤년·월경계 처리는 이 클래스가 직접 하지 않는다 — [CycleCalculator.remainingDaysInclusive]가
 * [CycleState.cycleEnd] 기준으로 순수하게 계산해 주므로, 이 정책은 그 결과만 나눗셈에 쓴다.
 */
class DynamicRedistributionPolicy @Inject constructor() : QuotaPolicy {

    override val id: String = "dynamic_redistribution"

    override fun computeDailyAllowance(cycle: CycleState, date: LocalDate): Long {
        val remainingDays = CycleCalculator.remainingDaysInclusive(cycle.cycleEnd, date)
        if (remainingDays <= 0) return 0

        val remainingQuota = cycle.monthlyQuotaBytes - cycle.cumulativeUsedBytes
        if (remainingQuota <= 0) return 0

        // 정수 나눗셈(버림). 마지막 날(remainingDays == 1)엔 남은 할당 전부가 오늘 몫이 된다.
        return remainingQuota / remainingDays
    }
}
