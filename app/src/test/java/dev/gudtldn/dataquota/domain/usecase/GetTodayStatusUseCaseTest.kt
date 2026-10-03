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
    fun hasPositiveRemainingWhenWithinAllowance() {
        // 2일째입니다. 1일차(확정, 9천만 사용 — 원래 할당 1억보다 적게 써서 절약)에 이어
        // 오늘(1/2) 4천만을 더 썼습니다. 오늘 몫은 오늘 시작 시점(확정 기록 기준)으로 고정되므로
        // 오늘 쓴 4천만은 allowance에 영향을 주지 않습니다.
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
        // 남은 30일, 남은 할당 = 3_100_000_000 - 90_000_000(확정된 1일차) = 3_010_000_000 → /30 = 100_333_333
        assertEquals(100_333_333L, status.allowanceBytes)
        assertEquals(40_000_000L, status.usedBytes) // 130_000_000 - 90_000_000(확정된 1일차)
        assertEquals(60_333_333L, status.remainingBytes)
        assertFalse(status.isBlocked)
    }

    @Test
    fun hasNegativeRemainingWhenOverAllowance() {
        val cycle = CycleState(
            cycleStart = LocalDate.of(2027, 1, 1),
            cycleEnd = LocalDate.of(2027, 2, 1),
            monthlyQuotaBytes = 3_100_000_000L,
            cumulativeUsedBytes = 3_000_000_000L, // 첫날에 하루 몫(약 1억)을 훌쩍 넘겨 사용했습니다.
        )
        val status = GetTodayStatusUseCase.computeStatus(
            cycle, policy, today = LocalDate.of(2027, 1, 1), isBlocked = true,
        )
        assert(status.remainingBytes < 0)
        assertTrue(status.isBlocked)
    }

    @Test
    fun cycleProgressOnDay15OfLeapCycleIsCloseTo15Over29() {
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
    fun projectsCycleEndUsageFromCurrentPace() {
        val cycle = CycleState(
            cycleStart = LocalDate.of(2027, 1, 1),
            cycleEnd = LocalDate.of(2027, 2, 1), // 31일
            monthlyQuotaBytes = 3_100_000_000L,
            cumulativeUsedBytes = 1_100_000_000L, // 11일 동안 하루 평균 100_000_000
        )
        val status = GetTodayStatusUseCase.computeStatus(
            cycle, policy, today = LocalDate.of(2027, 1, 11), isBlocked = false,
        )
        // 하루 평균 100_000_000 * 31일 = 3_100_000_000
        assertEquals(3_100_000_000L, status.projectedCycleEndUsageBytes)
    }
}
