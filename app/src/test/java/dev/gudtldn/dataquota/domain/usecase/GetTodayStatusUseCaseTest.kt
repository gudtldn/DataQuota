package dev.gudtldn.dataquota.domain.usecase

import dev.gudtldn.dataquota.domain.model.CycleState
import dev.gudtldn.dataquota.domain.model.DailyRecord
import dev.gudtldn.dataquota.domain.policy.DynamicRedistributionPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class GetTodayStatusUseCaseTest {

    private val policy = DynamicRedistributionPolicy()

    @Test
    fun `정상 사용 중이면 잔량이 양수이고 차단 아님`() {
        // 2일째: 1일차(확정, 9천만 사용 — 원래 할당 1억보다 적게 써서 절약)에 이어
        // 오늘(1/2) 4천만을 더 썼다. DynamicRedistributionPolicy는 "지금까지의 전체 누적사용"을
        // 반영해 남은 할당을 다시 계산하므로, allowance 자체도 오늘 몫만큼 줄어든 값으로 나온다.
        val cycle = CycleState(
            cycleStart = LocalDate.of(2027, 1, 1),
            cycleEnd = LocalDate.of(2027, 2, 1), // 31일
            monthlyQuotaBytes = 3_100_000_000L,
            cumulativeUsedBytes = 130_000_000L, // 1일차 9천만 + 오늘 4천만
            dailyRecords = listOf(
                DailyRecord(date = LocalDate.of(2027, 1, 1), usedBytes = 90_000_000L, allowanceBytes = 100_000_000L),
            ),
        )
        val status = GetTodayStatusUseCase.computeStatus(
            cycle, policy, today = LocalDate.of(2027, 1, 2), isBlocked = false,
        )
        // 남은 30일, 남은할당 = 3_100_000_000 - 130_000_000 = 2_970_000_000 → 2_970_000_000/30 = 99_000_000
        assertEquals(99_000_000L, status.allowanceBytes)
        assertEquals(40_000_000L, status.usedBytes) // 130_000_000 - 90_000_000(확정된 1일차)
        assertEquals(59_000_000L, status.remainingBytes)
        assertFalse(status.isBlocked)
    }

    @Test
    fun `초과 사용이면 잔량이 음수`() {
        val cycle = CycleState(
            cycleStart = LocalDate.of(2027, 1, 1),
            cycleEnd = LocalDate.of(2027, 2, 1),
            monthlyQuotaBytes = 3_100_000_000L,
            cumulativeUsedBytes = 3_000_000_000L, // 첫날에 할당(31일 균등분보다 훨씬 큰 값)을 훌쩍 넘겨 씀
        )
        val status = GetTodayStatusUseCase.computeStatus(
            cycle, policy, today = LocalDate.of(2027, 1, 1), isBlocked = true,
        )
        assert(status.remainingBytes < 0)
        assertTrue(status.isBlocked)
    }

    @Test
    fun `윤년 29일 주기 15일째의 진행률은 15over29에 근접한다`() {
        val cycle = CycleState(
            cycleStart = LocalDate.of(2028, 2, 1),
            cycleEnd = LocalDate.of(2028, 3, 1), // 29일
            monthlyQuotaBytes = 2_900_000_000L,
            cumulativeUsedBytes = 500_000_000L,
        )
        val status = GetTodayStatusUseCase.computeStatus(
            cycle, policy, today = LocalDate.of(2028, 2, 15), isBlocked = false,
        )
        val expected = 15f / 29f
        assertEquals(expected, status.cycleProgressPercent, 0.001f)
    }

    @Test
    fun `오늘까지의 페이스를 주기 전체로 외삽한 예상 소진량을 계산한다`() {
        val cycle = CycleState(
            cycleStart = LocalDate.of(2027, 1, 1),
            cycleEnd = LocalDate.of(2027, 2, 1), // 31일
            monthlyQuotaBytes = 3_100_000_000L,
            cumulativeUsedBytes = 1_100_000_000L, // 11일간 하루 평균 100_000_000
        )
        val status = GetTodayStatusUseCase.computeStatus(
            cycle, policy, today = LocalDate.of(2027, 1, 11), isBlocked = false,
        )
        // 하루 평균 100_000_000 * 31일 = 3_100_000_000
        assertEquals(3_100_000_000L, status.projectedCycleEndUsageBytes)
    }
}
