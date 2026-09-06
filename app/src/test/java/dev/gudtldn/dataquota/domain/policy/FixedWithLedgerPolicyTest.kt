package dev.gudtldn.dataquota.domain.policy

import dev.gudtldn.dataquota.domain.model.CycleState
import dev.gudtldn.dataquota.domain.model.LedgerEntry
import dev.gudtldn.dataquota.domain.model.LedgerType
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class FixedWithLedgerPolicyTest {

    private val policy = FixedWithLedgerPolicy()

    private fun cycleOf(start: LocalDate, end: LocalDate, quota: Long, ledger: List<LedgerEntry> = emptyList()) =
        CycleState(cycleStart = start, cycleEnd = end, monthlyQuotaBytes = quota, cumulativeUsedBytes = 0, ledger = ledger)

    private fun entry(date: LocalDate, type: LedgerType, bytes: Long) =
        LedgerEntry(date = date, type = type, bytes = bytes, createdAt = Instant.EPOCH)

    @Test
    fun `월 길이별 baseShare가 정확하다`() {
        val date28 = LocalDate.of(2027, 2, 15)
        val cycle28 = cycleOf(LocalDate.of(2027, 2, 1), LocalDate.of(2027, 3, 1), 2_800_000_000L)
        assertEquals(100_000_000L, policy.computeDailyAllowance(cycle28, date28))

        val date29 = LocalDate.of(2028, 2, 15)
        val cycle29 = cycleOf(LocalDate.of(2028, 2, 1), LocalDate.of(2028, 3, 1), 2_900_000_000L)
        assertEquals(100_000_000L, policy.computeDailyAllowance(cycle29, date29))

        val date30 = LocalDate.of(2027, 4, 15)
        val cycle30 = cycleOf(LocalDate.of(2027, 4, 1), LocalDate.of(2027, 5, 1), 3_000_000_000L)
        assertEquals(100_000_000L, policy.computeDailyAllowance(cycle30, date30))

        val date31 = LocalDate.of(2027, 1, 15)
        val cycle31 = cycleOf(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 2, 1), 3_100_000_000L)
        assertEquals(100_000_000L, policy.computeDailyAllowance(cycle31, date31))
    }

    @Test
    fun `원장에 항목이 없으면 baseShare와 정확히 같다`() {
        val cycle = cycleOf(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 2, 1), 3_100_000_000L)
        assertEquals(100_000_000L, policy.computeDailyAllowance(cycle, LocalDate.of(2027, 1, 20)))
    }

    @Test
    fun `BANKED 항목이 있으면 그날 할당이 늘어난다`() {
        val date = LocalDate.of(2027, 1, 10)
        val cycle = cycleOf(
            LocalDate.of(2027, 1, 1), LocalDate.of(2027, 2, 1), 3_100_000_000L,
            ledger = listOf(entry(date, LedgerType.BANKED, 20_000_000L)),
        )
        assertEquals(100_000_000L + 20_000_000L, policy.computeDailyAllowance(cycle, date))
    }

    @Test
    fun `BORROWED 항목이 있으면 그날 할당이 줄어들되 0 밑으로 내려가지 않는다`() {
        val date = LocalDate.of(2027, 1, 10)
        val cycle = cycleOf(
            LocalDate.of(2027, 1, 1), LocalDate.of(2027, 2, 1), 3_100_000_000L,
            ledger = listOf(entry(date, LedgerType.BORROWED, 40_000_000L)),
        )
        assertEquals(100_000_000L - 40_000_000L, policy.computeDailyAllowance(cycle, date))

        // baseShare(100_000_000)보다 큰 차용은 0으로 클램프된다.
        val overBorrowCycle = cycleOf(
            LocalDate.of(2027, 1, 1), LocalDate.of(2027, 2, 1), 3_100_000_000L,
            ledger = listOf(entry(date, LedgerType.BORROWED, 500_000_000L)),
        )
        assertEquals(0L, policy.computeDailyAllowance(overBorrowCycle, date))
    }

    @Test
    fun `MANUAL_OFFSET은 부호를 그대로 반영한다`() {
        val date = LocalDate.of(2027, 1, 10)
        val positiveCycle = cycleOf(
            LocalDate.of(2027, 1, 1), LocalDate.of(2027, 2, 1), 3_100_000_000L,
            ledger = listOf(entry(date, LedgerType.MANUAL_OFFSET, 5_000_000L)),
        )
        assertEquals(105_000_000L, policy.computeDailyAllowance(positiveCycle, date))

        val negativeCycle = cycleOf(
            LocalDate.of(2027, 1, 1), LocalDate.of(2027, 2, 1), 3_100_000_000L,
            ledger = listOf(entry(date, LedgerType.MANUAL_OFFSET, -5_000_000L)),
        )
        assertEquals(95_000_000L, policy.computeDailyAllowance(negativeCycle, date))
    }

    @Test
    fun `같은 날짜의 원장 항목 여러 개는 합산된다`() {
        val date = LocalDate.of(2027, 1, 10)
        val cycle = cycleOf(
            LocalDate.of(2027, 1, 1), LocalDate.of(2027, 2, 1), 3_100_000_000L,
            ledger = listOf(
                entry(date, LedgerType.BANKED, 20_000_000L),
                entry(date, LedgerType.BORROWED, 10_000_000L),
                entry(date, LedgerType.MANUAL_OFFSET, -2_000_000L),
            ),
        )
        // 100_000_000 + 20_000_000 - 10_000_000 - 2_000_000
        assertEquals(108_000_000L, policy.computeDailyAllowance(cycle, date))
    }

    @Test
    fun `다른 날짜의 원장 항목은 오늘 할당에 영향을 주지 않는다`() {
        val today = LocalDate.of(2027, 1, 10)
        val otherDay = LocalDate.of(2027, 1, 11)
        val cycle = cycleOf(
            LocalDate.of(2027, 1, 1), LocalDate.of(2027, 2, 1), 3_100_000_000L,
            ledger = listOf(entry(otherDay, LedgerType.BANKED, 50_000_000L)),
        )
        assertEquals(100_000_000L, policy.computeDailyAllowance(cycle, today))
    }
}
