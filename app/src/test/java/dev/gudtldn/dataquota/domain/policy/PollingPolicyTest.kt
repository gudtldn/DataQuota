package dev.gudtldn.dataquota.domain.policy

import org.junit.Assert.assertEquals
import org.junit.Test

class PollingPolicyTest {

    private fun interval(
        remaining: Long,
        allowance: Long = 100,
        blocked: Boolean = false,
        cellular: Boolean = true,
        canBlock: Boolean = true,
        lastDay: Boolean = false,
    ) = PollingPolicy.nextInterval(remaining, allowance, blocked, cellular, canBlock, lastDay)

    @Test
    fun urgentAllDayOnLastDayOfCycle() {
        // 마지막 날의 초과는 다음 날이 메워 주지 못하므로 잔량이 넉넉해도 30초마다 확인합니다.
        assertEquals(PollingPolicy.URGENT, interval(remaining = 100, lastDay = true))
    }

    @Test
    fun lastDayStillRelaxesWhenBlockedOrOffCellular() {
        assertEquals(PollingPolicy.RELAXED, interval(remaining = 100, lastDay = true, blocked = true))
        assertEquals(PollingPolicy.RELAXED, interval(remaining = 100, lastDay = true, cellular = false))
        assertEquals(PollingPolicy.RELAXED, interval(remaining = 100, lastDay = true, canBlock = false))
    }

    @Test
    fun relaxedWhenMoreThanHalfRemains() {
        assertEquals(PollingPolicy.RELAXED, interval(remaining = 51))
        assertEquals(PollingPolicy.RELAXED, interval(remaining = 100))
    }

    @Test
    fun moderateAtHalfAndDownToTwentyPercent() {
        assertEquals(PollingPolicy.MODERATE, interval(remaining = 50))
        assertEquals(PollingPolicy.MODERATE, interval(remaining = 20))
    }

    @Test
    fun urgentBelowTwentyPercent() {
        assertEquals(PollingPolicy.URGENT, interval(remaining = 19))
        assertEquals(PollingPolicy.URGENT, interval(remaining = 0))
    }

    @Test
    fun urgentWhenOverAllowanceAndStillUnblocked() {
        assertEquals(PollingPolicy.URGENT, interval(remaining = -30))
    }

    @Test
    fun urgentWhenAllowanceIsZero() {
        assertEquals(PollingPolicy.URGENT, interval(remaining = 0, allowance = 0))
    }

    @Test
    fun relaxedWhileBlockedRegardlessOfRemaining() {
        assertEquals(PollingPolicy.RELAXED, interval(remaining = -30, blocked = true))
    }

    @Test
    fun relaxedWhenNotOnCellular() {
        assertEquals(PollingPolicy.RELAXED, interval(remaining = 5, cellular = false))
    }

    @Test
    fun relaxedWhenOverAllowanceButBlockingIsImpossible() {
        assertEquals(PollingPolicy.RELAXED, interval(remaining = -1, canBlock = false))
    }

    @Test
    fun keepsNormalPollingBeforeLimitEvenIfBlockingIsImpossible() {
        // 차단을 못 해도 경고 알림은 보내므로 한도에 닿기 전에는 평소처럼 확인합니다.
        assertEquals(PollingPolicy.URGENT, interval(remaining = 10, canBlock = false))
        assertEquals(PollingPolicy.URGENT, interval(remaining = 0, canBlock = false))
    }
}
