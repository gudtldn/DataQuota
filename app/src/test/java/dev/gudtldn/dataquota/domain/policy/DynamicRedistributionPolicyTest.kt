package dev.gudtldn.dataquota.domain.policy

import dev.gudtldn.dataquota.domain.model.CycleState
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class DynamicRedistributionPolicyTest {

    private val policy = DynamicRedistributionPolicy()

    @Test
    fun `2028년 2월 29일이 낀 주기에서 남은 일수를 정확히 반영한다`() {
        val monthlyQuota = 2_900_000_000L
        val date = LocalDate.of(2028, 2, 15)
        val leapCycle = CycleState(
            cycleStart = LocalDate.of(2028, 2, 1),
            cycleEnd = LocalDate.of(2028, 3, 1), // 29일 주기
            monthlyQuotaBytes = monthlyQuota,
            cumulativeUsedBytes = 0,
        )
        val nonLeapCycle = leapCycle.copy(
            cycleStart = LocalDate.of(2027, 2, 1),
            cycleEnd = LocalDate.of(2027, 3, 1), // 28일 주기
        )
        val nonLeapDate = LocalDate.of(2027, 2, 15)

        val leapAllowance = policy.computeDailyAllowance(leapCycle, date)
        val nonLeapAllowance = policy.computeDailyAllowance(nonLeapCycle, nonLeapDate)

        // 같은 총량·같은 누적사용이어도 윤년 쪽은 남은 일수가 하루 더 많아 할당이 더 작다.
        assertEquals(monthlyQuota / 15, leapAllowance) // remainingDays = 15
        assertEquals(monthlyQuota / 14, nonLeapAllowance) // remainingDays = 14
        assert(leapAllowance < nonLeapAllowance)
    }

    @Test
    fun `정상 사용 패턴에서는 남은 할당을 남은 일수로 나눈다`() {
        val cycle = CycleState(
            cycleStart = LocalDate.of(2027, 1, 1),
            cycleEnd = LocalDate.of(2027, 2, 1), // 31일
            monthlyQuotaBytes = 3_100_000_000L,
            cumulativeUsedBytes = 1_000_000_000L,
        )
        val allowance = policy.computeDailyAllowance(cycle, LocalDate.of(2027, 1, 11)) // 남은 21일
        assertEquals((3_100_000_000L - 1_000_000_000L) / 21, allowance)
    }

    @Test
    fun `초과 사용 시 할당은 0이고 음수가 되지 않는다`() {
        val cycle = CycleState(
            cycleStart = LocalDate.of(2027, 1, 1),
            cycleEnd = LocalDate.of(2027, 2, 1),
            monthlyQuotaBytes = 1_000_000_000L,
            cumulativeUsedBytes = 1_500_000_000L, // 이미 초과
        )
        assertEquals(0L, policy.computeDailyAllowance(cycle, LocalDate.of(2027, 1, 15)))
    }

    @Test
    fun `주기 마지막 날엔 남은 할당 전량이 오늘 몫`() {
        val cycle = CycleState(
            cycleStart = LocalDate.of(2027, 2, 1),
            cycleEnd = LocalDate.of(2027, 3, 1), // 28일
            monthlyQuotaBytes = 2_800_000_000L,
            cumulativeUsedBytes = 2_700_000_000L,
        )
        val lastDay = LocalDate.of(2027, 2, 28)
        assertEquals(100_000_000L, policy.computeDailyAllowance(cycle, lastDay))
    }

    @Test
    fun `초반에 절약하면 남은 날들의 할당이 늘어난다`() {
        val cycle = CycleState(
            cycleStart = LocalDate.of(2027, 1, 1),
            cycleEnd = LocalDate.of(2027, 2, 1), // 31일
            monthlyQuotaBytes = 3_100_000_000L,
            cumulativeUsedBytes = 0, // 첫날부터 하나도 안 씀 (절약)
        )
        val day1Allowance = policy.computeDailyAllowance(cycle, LocalDate.of(2027, 1, 1)) // 31일분: 100_000_000
        val day2CycleAfterSaving = cycle.copy(cumulativeUsedBytes = 50_000_000L) // 절반만 씀
        val day2Allowance = policy.computeDailyAllowance(day2CycleAfterSaving, LocalDate.of(2027, 1, 2)) // 남은 30일

        assertEquals(100_000_000L, day1Allowance)
        // 남은 할당(3_050_000_000)을 30일로 나누면 하루 몫이 늘어난다.
        assert(day2Allowance > day1Allowance)
    }

    @Test
    fun `시작일 28일 케이스에서도 정확히 계산된다`() {
        val cycle = CycleState(
            cycleStart = LocalDate.of(2027, 2, 28),
            cycleEnd = LocalDate.of(2027, 3, 28), // 28일
            monthlyQuotaBytes = 2_800_000_000L,
            cumulativeUsedBytes = 0,
        )
        assertEquals(100_000_000L, policy.computeDailyAllowance(cycle, LocalDate.of(2027, 2, 28)))
    }
}
