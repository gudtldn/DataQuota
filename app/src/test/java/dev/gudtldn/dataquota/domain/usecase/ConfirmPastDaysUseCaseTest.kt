package dev.gudtldn.dataquota.domain.usecase

import dev.gudtldn.dataquota.domain.model.CycleState
import dev.gudtldn.dataquota.domain.model.DailyRecord
import dev.gudtldn.dataquota.domain.policy.DynamicRedistributionPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ConfirmPastDaysUseCaseTest {

    private val policy = DynamicRedistributionPolicy()

    // 30일 주기에 30억 바이트이므로 첫날 기본 몫은 1억 바이트입니다.
    private val cycleStart = LocalDate.of(2027, 1, 1)
    private val cycle = CycleState(
        cycleStart = cycleStart,
        cycleEnd = LocalDate.of(2027, 1, 31),
        monthlyQuotaBytes = 3_000_000_000L,
        cumulativeUsedBytes = 0,
    )

    private fun compute(
        cycle: CycleState,
        today: LocalDate,
        cumulativeAtEndOfDay: Map<LocalDate, Long?>,
    ) = ConfirmPastDaysUseCase.computeRecordsToConfirm(cycle, today, cumulativeAtEndOfDay, policy)

    @Test
    fun confirmsEachMissingDayFromEndOfDayCumulativeDifferences() {
        val records = compute(
            cycle,
            today = LocalDate.of(2027, 1, 4),
            cumulativeAtEndOfDay = mapOf(
                LocalDate.of(2027, 1, 1) to 60_000_000L,
                LocalDate.of(2027, 1, 2) to 150_000_000L,
                LocalDate.of(2027, 1, 3) to 150_000_000L,
            ),
        )

        assertEquals(listOf(60_000_000L, 90_000_000L, 0L), records.map { it.usedBytes })
        assertEquals(listOf(1, 2, 3), records.map { it.date.dayOfMonth })
    }

    @Test
    fun allowanceOfEachConfirmedDayReflectsEarlierDays() {
        val records = compute(
            cycle,
            today = LocalDate.of(2027, 1, 3),
            cumulativeAtEndOfDay = mapOf(
                LocalDate.of(2027, 1, 1) to 60_000_000L,
                LocalDate.of(2027, 1, 2) to 150_000_000L,
            ),
        )

        assertEquals(100_000_000L, records[0].allowanceBytes) // 30억 / 30일
        assertEquals(101_379_310L, records[1].allowanceBytes) // (30억 - 6천만) / 29일
    }

    @Test
    fun keepsUsageInPhoneBytesButComputesAllowanceOnCarrierBasis() {
        val records = ConfirmPastDaysUseCase.computeRecordsToConfirm(
            cycle,
            today = LocalDate.of(2027, 1, 3),
            cumulativeAtEndOfDay = mapOf(LocalDate.of(2027, 1, 1) to 600_000_000L),
            policy = policy,
            carrierPermille = 500,
        )

        assertEquals(600_000_000L, records[0].usedBytes) // 저장은 폰 기준 원래 값입니다.
        assertEquals(93_103_448L, records[1].allowanceBytes) // (30억 - 통신사 기준 3억) / 29일
    }

    @Test
    fun treatsDayWithoutSnapshotAsUnused() {
        val records = compute(
            cycle,
            today = LocalDate.of(2027, 1, 3),
            cumulativeAtEndOfDay = mapOf(
                LocalDate.of(2027, 1, 1) to null,
                LocalDate.of(2027, 1, 2) to null,
            ),
        )

        assertEquals(listOf(0L, 0L), records.map { it.usedBytes })
    }

    @Test
    fun skipsAlreadyConfirmedDays() {
        val confirmed = DailyRecord(date = LocalDate.of(2027, 1, 1), usedBytes = 60_000_000L, allowanceBytes = 100_000_000L)

        val records = compute(
            cycle.copy(dailyRecords = listOf(confirmed)),
            today = LocalDate.of(2027, 1, 3),
            cumulativeAtEndOfDay = mapOf(LocalDate.of(2027, 1, 2) to 100_000_000L),
        )

        assertEquals(1, records.size)
        assertEquals(LocalDate.of(2027, 1, 2), records.single().date)
        assertEquals(40_000_000L, records.single().usedBytes) // 누적 1억에서 앞서 확정된 6천만을 뺍니다.
    }

    @Test
    fun clampsNegativeDifferenceToZero() {
        val confirmed = DailyRecord(date = LocalDate.of(2027, 1, 1), usedBytes = 60_000_000L, allowanceBytes = 100_000_000L)

        val records = compute(
            cycle.copy(dailyRecords = listOf(confirmed)),
            today = LocalDate.of(2027, 1, 3),
            cumulativeAtEndOfDay = mapOf(LocalDate.of(2027, 1, 2) to 10_000_000L), // 카운터가 줄어든 경우입니다.
        )

        assertEquals(0L, records.single().usedBytes)
    }

    @Test
    fun confirmsNothingOnFirstDayOfCycle() {
        val records = compute(cycle, today = cycleStart, cumulativeAtEndOfDay = emptyMap())

        assertTrue(records.isEmpty())
    }
}
