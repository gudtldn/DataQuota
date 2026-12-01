package dev.gudtldn.dataquota.domain.policy

import dev.gudtldn.dataquota.domain.model.CycleState
import dev.gudtldn.dataquota.domain.model.DailyRecord
import dev.gudtldn.dataquota.domain.model.LedgerEntry
import dev.gudtldn.dataquota.domain.model.LedgerType
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class DynamicRedistributionPolicyTest {

    private val policy = DynamicRedistributionPolicy()

    private fun record(date: LocalDate, used: Long) =
        DailyRecord(date = date, usedBytes = used, allowanceBytes = 0)

    @Test
    fun reflectsRemainingDaysAcrossLeapYearCycle() {
        val monthlyQuota = 2_900_000_000L
        val date = LocalDate.of(2028, 2, 15)
        val leapCycle = CycleState(
            cycleStart = LocalDate.of(2028, 2, 1),
            cycleEnd = LocalDate.of(2028, 3, 1), // 29일 주기입니다.
            monthlyQuotaBytes = monthlyQuota,
            cumulativeUsedBytes = 0,
        )
        val nonLeapCycle = leapCycle.copy(
            cycleStart = LocalDate.of(2027, 2, 1),
            cycleEnd = LocalDate.of(2027, 3, 1), // 28일 주기입니다.
        )
        val nonLeapDate = LocalDate.of(2027, 2, 15)

        val leapAllowance = policy.computeDailyAllowance(leapCycle, date)
        val nonLeapAllowance = policy.computeDailyAllowance(nonLeapCycle, nonLeapDate)

        // 총량과 사용량이 같아도 윤년 쪽은 남은 일수가 하루 더 많아 할당이 더 작습니다.
        assertEquals(monthlyQuota / 15, leapAllowance) // 남은 일수 15
        assertEquals(monthlyQuota / 14, nonLeapAllowance) // 남은 일수 14
        assert(leapAllowance < nonLeapAllowance)
    }

    @Test
    fun keepsReserveBackOnLastDay() {
        val cycle = CycleState(
            cycleStart = LocalDate.of(2027, 1, 1),
            cycleEnd = LocalDate.of(2027, 2, 1),
            monthlyQuotaBytes = 3_100_000_000L,
            cumulativeUsedBytes = 2_800_000_000L,
            dailyRecords = listOf(record(LocalDate.of(2027, 1, 30), 2_800_000_000L)),
            lastDayReserveBytes = 100_000_000L,
        )

        // 마지막 날(1/31)에는 남은 3억에서 예비분 1억을 남기고 2억만 오늘 몫으로 줍니다.
        assertEquals(200_000_000L, policy.computeDailyAllowance(cycle, LocalDate.of(2027, 1, 31)))
    }

    @Test
    fun ignoresReserveBeforeLastDay() {
        val cycle = CycleState(
            cycleStart = LocalDate.of(2027, 1, 1),
            cycleEnd = LocalDate.of(2027, 2, 1),
            monthlyQuotaBytes = 3_100_000_000L,
            cumulativeUsedBytes = 0,
            lastDayReserveBytes = 100_000_000L,
        )

        // 1/30은 남은 날이 이틀이라 예비분 없이 그대로 나눕니다.
        assertEquals(1_550_000_000L, policy.computeDailyAllowance(cycle, LocalDate.of(2027, 1, 30)))
    }

    @Test
    fun lastDayAllowanceIsZeroWhenReserveExceedsRemaining() {
        val cycle = CycleState(
            cycleStart = LocalDate.of(2027, 1, 1),
            cycleEnd = LocalDate.of(2027, 2, 1),
            monthlyQuotaBytes = 3_100_000_000L,
            cumulativeUsedBytes = 3_050_000_000L,
            dailyRecords = listOf(record(LocalDate.of(2027, 1, 30), 3_050_000_000L)),
            lastDayReserveBytes = 100_000_000L,
        )

        assertEquals(0L, policy.computeDailyAllowance(cycle, LocalDate.of(2027, 1, 31)))
    }

    @Test
    fun dividesRemainingQuotaByRemainingDays() {
        val cycle = CycleState(
            cycleStart = LocalDate.of(2027, 1, 1),
            cycleEnd = LocalDate.of(2027, 2, 1), // 31일
            monthlyQuotaBytes = 3_100_000_000L,
            cumulativeUsedBytes = 1_000_000_000L,
            dailyRecords = listOf(record(LocalDate.of(2027, 1, 5), 1_000_000_000L)), // 1/11 이전에 확정된 사용량입니다.
        )
        val allowance = policy.computeDailyAllowance(cycle, LocalDate.of(2027, 1, 11)) // 남은 21일
        assertEquals((3_100_000_000L - 1_000_000_000L) / 21, allowance)
    }

    @Test
    fun returnsZeroWhenQuotaAlreadyExceeded() {
        val cycle = CycleState(
            cycleStart = LocalDate.of(2027, 1, 1),
            cycleEnd = LocalDate.of(2027, 2, 1),
            monthlyQuotaBytes = 1_000_000_000L,
            cumulativeUsedBytes = 1_500_000_000L, // 이미 초과한 상태입니다.
            dailyRecords = listOf(record(LocalDate.of(2027, 1, 10), 1_500_000_000L)),
        )
        assertEquals(0L, policy.computeDailyAllowance(cycle, LocalDate.of(2027, 1, 15)))
    }

    @Test
    fun givesWholeRemainingQuotaOnLastDay() {
        val cycle = CycleState(
            cycleStart = LocalDate.of(2027, 2, 1),
            cycleEnd = LocalDate.of(2027, 3, 1), // 28일
            monthlyQuotaBytes = 2_800_000_000L,
            cumulativeUsedBytes = 2_700_000_000L,
            dailyRecords = listOf(record(LocalDate.of(2027, 2, 27), 2_700_000_000L)),
        )
        val lastDay = LocalDate.of(2027, 2, 28)
        assertEquals(100_000_000L, policy.computeDailyAllowance(cycle, lastDay))
    }

    @Test
    fun raisesLaterAllowanceWhenEarlyDaysAreSaved() {
        val cycle = CycleState(
            cycleStart = LocalDate.of(2027, 1, 1),
            cycleEnd = LocalDate.of(2027, 2, 1), // 31일
            monthlyQuotaBytes = 3_100_000_000L,
            cumulativeUsedBytes = 0, // 첫날에 하나도 쓰지 않은 상태입니다.
        )
        val day1Allowance = policy.computeDailyAllowance(cycle, LocalDate.of(2027, 1, 1)) // 31일로 나눠 1억입니다.
        val day2Cycle = cycle.copy(
            cumulativeUsedBytes = 50_000_000L, // 절반만 사용했습니다.
            dailyRecords = listOf(record(LocalDate.of(2027, 1, 1), 50_000_000L)),
        )
        val day2Allowance = policy.computeDailyAllowance(day2Cycle, LocalDate.of(2027, 1, 2)) // 남은 30일

        assertEquals(100_000_000L, day1Allowance)
        // 남은 할당 3,050,000,000을 30일로 나누므로 하루 몫이 늘어납니다.
        assert(day2Allowance > day1Allowance)
    }

    @Test
    fun worksWhenCycleStartsOnDay28() {
        val cycle = CycleState(
            cycleStart = LocalDate.of(2027, 2, 28),
            cycleEnd = LocalDate.of(2027, 3, 28), // 28일
            monthlyQuotaBytes = 2_800_000_000L,
            cumulativeUsedBytes = 0,
        )
        assertEquals(100_000_000L, policy.computeDailyAllowance(cycle, LocalDate.of(2027, 2, 28)))
    }

    @Test
    fun todayUsageDoesNotChangeTodayAllowanceOnFirstDay() {
        val base = CycleState(
            cycleStart = LocalDate.of(2027, 1, 1),
            cycleEnd = LocalDate.of(2027, 1, 31), // 30일
            monthlyQuotaBytes = 2_400_000_000L,
            cumulativeUsedBytes = 0,
        )
        val today = LocalDate.of(2027, 1, 1)

        val atStart = policy.computeDailyAllowance(base, today)
        val afterUsing70Mb = policy.computeDailyAllowance(base.copy(cumulativeUsedBytes = 70_000_000L), today)

        assertEquals(80_000_000L, atStart)
        assertEquals(atStart, afterUsing70Mb) // 수정 전에는 약 77.4MB로 줄어들었습니다.
    }

    @Test
    fun addsOnlyBorrowedAmountOfTheSameDay() {
        val today = LocalDate.of(2027, 1, 1)
        val cycle = CycleState(
            cycleStart = today,
            cycleEnd = LocalDate.of(2027, 1, 31), // 30일, 기본 몫 8천만
            monthlyQuotaBytes = 2_400_000_000L,
            cumulativeUsedBytes = 0,
            ledger = listOf(
                LedgerEntry(date = today, type = LedgerType.BORROWED, bytes = 50_000_000L, createdAt = Instant.EPOCH),
                LedgerEntry(date = today, type = LedgerType.BORROWED, bytes = 10_000_000L, createdAt = Instant.EPOCH),
                LedgerEntry(date = today.plusDays(1), type = LedgerType.BORROWED, bytes = 30_000_000L, createdAt = Instant.EPOCH),
            ),
        )
        // 오늘 차용분 6천만만 더해지고, 내일 날짜의 항목은 오늘 한도에 영향을 주지 않습니다.
        assertEquals(140_000_000L, policy.computeDailyAllowance(cycle, today))
    }

    @Test
    fun nextDayAllowanceShrinksByBorrowedAmountOnceItIsUsed() {
        val day1 = LocalDate.of(2027, 1, 1)
        val borrowedAndUsed = DailyRecord(date = day1, usedBytes = 120_000_000L, allowanceBytes = 120_000_000L)
        val cycle = CycleState(
            cycleStart = day1,
            cycleEnd = LocalDate.of(2027, 1, 31), // 30일
            monthlyQuotaBytes = 2_400_000_000L,
            cumulativeUsedBytes = 120_000_000L,
            dailyRecords = listOf(borrowedAndUsed),
        )
        // 첫날에 4천만을 더 써서 1억 2천만을 썼으므로 (24억 - 1.2억) / 29 = 78,620,689입니다.
        assertEquals(78_620_689L, policy.computeDailyAllowance(cycle, day1.plusDays(1)))
    }

    @Test
    fun subtractsManualOffsetFromRemainingQuota() {
        val today = LocalDate.of(2027, 1, 1)
        val cycle = CycleState(
            cycleStart = today,
            cycleEnd = LocalDate.of(2027, 1, 31), // 30일
            monthlyQuotaBytes = 2_400_000_000L,
            cumulativeUsedBytes = 0,
            manualOffsetBytes = 300_000_000L,
        )
        // 통신사 집계가 시스템보다 3억 크다고 보정하면 (24억 - 3억) / 30 = 7천만입니다.
        assertEquals(70_000_000L, policy.computeDailyAllowance(cycle, today))
        // 반대로 음수 보정은 남은 총량을 늘립니다.
        assertEquals(90_000_000L, policy.computeDailyAllowance(cycle.copy(manualOffsetBytes = -300_000_000L), today))
    }

    @Test
    fun todayUsageDoesNotChangeTodayAllowanceOnLastDay() {
        val cycle = CycleState(
            cycleStart = LocalDate.of(2027, 2, 1),
            cycleEnd = LocalDate.of(2027, 3, 1),
            monthlyQuotaBytes = 2_800_000_000L,
            cumulativeUsedBytes = 2_700_000_000L + 60_000_000L, // 오늘 6천만을 사용 중입니다.
            dailyRecords = listOf(record(LocalDate.of(2027, 2, 27), 2_700_000_000L)),
        )
        // 남은 1억 전량이 오늘 몫입니다. 수정 전에는 6천만을 쓴 시점에 몫이 4천만으로 줄어 이미 초과로 판정됐습니다.
        assertEquals(100_000_000L, policy.computeDailyAllowance(cycle, LocalDate.of(2027, 2, 28)))
    }
}
