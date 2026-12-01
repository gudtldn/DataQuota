package dev.gudtldn.dataquota.domain.usecase

import dev.gudtldn.dataquota.domain.model.CycleState
import dev.gudtldn.dataquota.domain.model.DailyRecord
import dev.gudtldn.dataquota.domain.model.LedgerEntry
import dev.gudtldn.dataquota.domain.model.LedgerType
import dev.gudtldn.dataquota.domain.policy.DynamicRedistributionPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class BorrowFromFutureUseCaseTest {

    private val policy = DynamicRedistributionPolicy()

    private fun cycleOf(start: LocalDate, end: LocalDate, quota: Long) =
        CycleState(cycleStart = start, cycleEnd = end, monthlyQuotaBytes = quota, cumulativeUsedBytes = 0)

    private fun borrowedEntry(date: LocalDate, bytes: Long) =
        LedgerEntry(date = date, type = LedgerType.BORROWED, bytes = bytes, createdAt = Instant.EPOCH)

    @Test
    fun allowsWhenFutureAverageStaysAboveMinimum() {
        val cycle = cycleOf(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 2, 1), 3_100_000_000L)
        // 1/10의 기본 몫은 약 1.409억, 5억을 빌리면 한도는 약 6.409억입니다.
        // 남는 총량 약 24.59억을 남은 21일로 나누면 약 1.171억이라 최소 보장량 1억 이상입니다.
        val allowed = BorrowFromFutureUseCase.canBorrow(
            cycle, today = LocalDate.of(2027, 1, 10), bytes = 500_000_000L,
            minGuaranteedBytesPerDay = 100_000_000L, policy = policy,
        )
        assertTrue(allowed)
    }

    @Test
    fun deniesWhenFutureAverageFallsBelowMinimum() {
        val cycle = cycleOf(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 2, 1), 3_100_000_000L)
        val denied = BorrowFromFutureUseCase.canBorrow(
            cycle, today = LocalDate.of(2027, 1, 10), bytes = 500_000_000L,
            minGuaranteedBytesPerDay = 150_000_000L, policy = policy,
        )
        assertFalse(denied)
    }

    @Test
    fun deniesOnLastDayBecauseThereIsNoFutureToBorrowFrom() {
        val cycle = cycleOf(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 2, 1), 3_100_000_000L)
        val allowed = BorrowFromFutureUseCase.canBorrow(
            cycle, today = LocalDate.of(2027, 1, 31), bytes = 1L,
            minGuaranteedBytesPerDay = 0L, policy = policy,
        )
        assertFalse(allowed)
    }

    @Test
    fun deniesWhenBorrowExceedsRemainingQuota() {
        val cycle = cycleOf(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 2, 1), 3_100_000_000L)
        val denied = BorrowFromFutureUseCase.canBorrow(
            cycle, today = LocalDate.of(2027, 1, 10), bytes = 3_100_000_000L,
            minGuaranteedBytesPerDay = 0L, policy = policy,
        )
        assertFalse(denied)
    }

    @Test
    fun countsLastDayReserveAsUnusableWhenCheckingMinimum() {
        // 1/30(마지막 날 직전) 시작 시 남은 총량은 4억입니다. 1억을 빌리면 한도 3억, 남는 1억에서 예비분 1억을 빼면
        // 마지막 날 몫이 0이 되므로 최소 보장량 1억을 지키지 못합니다.
        val cycle = cycleOf(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 2, 1), 3_100_000_000L).copy(
            dailyRecords = listOf(DailyRecord(LocalDate.of(2027, 1, 29), 2_700_000_000L, 0)),
            lastDayReserveBytes = 100_000_000L,
        )

        val allowed = BorrowFromFutureUseCase.canBorrow(
            cycle, today = LocalDate.of(2027, 1, 30), bytes = 100_000_000L,
            minGuaranteedBytesPerDay = 100_000_000L, policy = policy,
        )

        assertFalse(allowed)
    }

    @Test
    fun deniesNonPositiveAmount() {
        val cycle = cycleOf(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 2, 1), 3_100_000_000L)
        val today = LocalDate.of(2027, 1, 10)
        assertFalse(BorrowFromFutureUseCase.canBorrow(cycle, today, 0L, 0L, policy))
        assertFalse(BorrowFromFutureUseCase.canBorrow(cycle, today, -1L, 0L, policy))
    }

    @Test
    fun countsAmountAlreadyBorrowedToday() {
        val today = LocalDate.of(2027, 1, 10)
        val cycle = cycleOf(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 2, 1), 3_100_000_000L)
        val alreadyBorrowed = cycle.copy(ledger = listOf(borrowedEntry(today, 500_000_000L)))
        val minGuaranteed = 100_000_000L

        // 처음 5억을 빌리는 것은 허용되지만, 이미 5억을 빌린 상태에서 5억을 더 빌리면
        // 남는 총량 약 19.59억을 21일로 나눈 평균이 약 9.33천만이라 최소 보장량에 못 미칩니다.
        assertTrue(BorrowFromFutureUseCase.canBorrow(cycle, today, 500_000_000L, minGuaranteed, policy))
        assertFalse(BorrowFromFutureUseCase.canBorrow(alreadyBorrowed, today, 500_000_000L, minGuaranteed, policy))
    }

    @Test
    fun leapYearChangesWhetherSameAmountIsAllowed() {
        val leapCycle = cycleOf(LocalDate.of(2028, 2, 1), LocalDate.of(2028, 3, 1), 2_900_000_000L)
        val nonLeapCycle = cycleOf(LocalDate.of(2027, 2, 1), LocalDate.of(2027, 3, 1), 2_900_000_000L)
        val minGuaranteed = 132_000_000L
        val borrowBytes = 300_000_000L

        // 윤년: 남은 19일(오늘 제외), 남는 총량 24.55억 / 19 = 약 1.292억 < 1.32억이라 거부합니다.
        val leapResult = BorrowFromFutureUseCase.canBorrow(
            leapCycle, today = LocalDate.of(2028, 2, 10), bytes = borrowBytes,
            minGuaranteedBytesPerDay = minGuaranteed, policy = policy,
        )
        // 비윤년: 남은 18일, 남는 총량 약 24.47억 / 18 = 약 1.359억 >= 1.32억이라 허용합니다.
        val nonLeapResult = BorrowFromFutureUseCase.canBorrow(
            nonLeapCycle, today = LocalDate.of(2027, 2, 10), bytes = borrowBytes,
            minGuaranteedBytesPerDay = minGuaranteed, policy = policy,
        )

        assertFalse(leapResult)
        assertTrue(nonLeapResult)
    }

    @Test
    fun defaultMinimumIsHalfOfBaseAllowanceIgnoringBorrows() {
        val today = LocalDate.of(2027, 1, 1)
        val cycle = cycleOf(today, LocalDate.of(2027, 1, 31), 2_400_000_000L) // 30일, 기본 몫 8천만
        val withBorrow = cycle.copy(ledger = listOf(borrowedEntry(today, 500_000_000L)))

        assertEquals(40_000_000L, BorrowFromFutureUseCase.defaultMinGuaranteedBytesPerDay(cycle, today, policy))
        assertEquals(40_000_000L, BorrowFromFutureUseCase.defaultMinGuaranteedBytesPerDay(withBorrow, today, policy))
    }
}
