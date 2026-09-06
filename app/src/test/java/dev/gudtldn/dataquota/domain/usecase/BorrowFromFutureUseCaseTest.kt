package dev.gudtldn.dataquota.domain.usecase

import dev.gudtldn.dataquota.domain.model.CycleState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class BorrowFromFutureUseCaseTest {

    private fun cycleOf(start: LocalDate, end: LocalDate, quota: Long) =
        CycleState(cycleStart = start, cycleEnd = end, monthlyQuotaBytes = quota, cumulativeUsedBytes = 0)

    @Test
    fun `차용 후에도 남은 날 평균이 최소 보장량 이상이면 허용`() {
        val cycle = cycleOf(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 2, 1), 3_100_000_000L)
        // 남은 21일(오늘 제외), (3.1B-0.5B)/21 = 약 1.238억 >= 1억
        val allowed = BorrowFromFutureUseCase.canBorrow(
            cycle, today = LocalDate.of(2027, 1, 10), bytes = 500_000_000L, minGuaranteedBytesPerDay = 100_000_000L,
        )
        assertTrue(allowed)
    }

    @Test
    fun `차용 후 남은 날 평균이 최소 보장량 미달이면 거부`() {
        val cycle = cycleOf(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 2, 1), 3_100_000_000L)
        val denied = BorrowFromFutureUseCase.canBorrow(
            cycle, today = LocalDate.of(2027, 1, 10), bytes = 500_000_000L, minGuaranteedBytesPerDay = 150_000_000L,
        )
        assertFalse(denied)
    }

    @Test
    fun `주기 마지막 날은 빌려올 미래가 없어 항상 거부`() {
        val cycle = cycleOf(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 2, 1), 3_100_000_000L)
        val lastDay = LocalDate.of(2027, 1, 31)
        val allowed = BorrowFromFutureUseCase.canBorrow(
            cycle, today = lastDay, bytes = 1L, minGuaranteedBytesPerDay = 0L,
        )
        assertFalse(allowed)
    }

    @Test
    fun `윤년 여부에 따라 동일 차용량의 허용 여부가 달라질 수 있다`() {
        val leapCycle = cycleOf(LocalDate.of(2028, 2, 1), LocalDate.of(2028, 3, 1), 2_900_000_000L)
        val nonLeapCycle = cycleOf(LocalDate.of(2027, 2, 1), LocalDate.of(2027, 3, 1), 2_900_000_000L)
        val minGuaranteed = 140_000_000L
        val borrowBytes = 300_000_000L

        // 윤년: 남은(오늘 제외) 19일, (2.9B-0.3B)/19 ≈ 1.368억 < 1.4억 → 거부
        val leapResult = BorrowFromFutureUseCase.canBorrow(
            leapCycle, today = LocalDate.of(2028, 2, 10), bytes = borrowBytes, minGuaranteedBytesPerDay = minGuaranteed,
        )
        // 비윤년: 남은 18일, (2.9B-0.3B)/18 ≈ 1.444억 >= 1.4억 → 허용
        val nonLeapResult = BorrowFromFutureUseCase.canBorrow(
            nonLeapCycle, today = LocalDate.of(2027, 2, 10), bytes = borrowBytes, minGuaranteedBytesPerDay = minGuaranteed,
        )

        assertFalse(leapResult)
        assertTrue(nonLeapResult)
    }
}
