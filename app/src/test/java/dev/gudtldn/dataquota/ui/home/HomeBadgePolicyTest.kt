package dev.gudtldn.dataquota.ui.home

import dev.gudtldn.dataquota.domain.model.TodayStatus
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class HomeBadgePolicyTest {

    private fun status(used: Long, allowance: Long = 100, blocked: Boolean = false) = TodayStatus(
        date = LocalDate.of(2027, 1, 1),
        allowanceBytes = allowance,
        usedBytes = used,
        remainingBytes = allowance - used,
        cycleProgressPercent = 0f,
        projectedCycleEndUsageBytes = 0,
        isBlocked = blocked,
    )

    private fun badge(status: TodayStatus, grace: Boolean = false, warn: Int = 80) =
        HomeBadgePolicy.of(status, graceActive = grace, warnThresholdPercent = warn)

    @Test
    fun blockedHasHighestPriority() {
        assertEquals(HomeBadge.BLOCKED, badge(status(used = 150, blocked = true), grace = true))
    }

    @Test
    fun overLimitWithoutGraceIsOverLimit() {
        assertEquals(HomeBadge.OVER_LIMIT, badge(status(used = 101)))
    }

    @Test
    fun overLimitDuringGraceIsGrace() {
        assertEquals(HomeBadge.GRACE, badge(status(used = 101), grace = true))
    }

    @Test
    fun warningStartsExactlyAtThreshold() {
        assertEquals(HomeBadge.NORMAL, badge(status(used = 79)))
        assertEquals(HomeBadge.WARNING, badge(status(used = 80)))
        assertEquals(HomeBadge.WARNING, badge(status(used = 100))) // 딱 소진한 상태는 아직 초과가 아닙니다.
    }

    @Test
    fun zeroAllowanceWithoutUsageIsNormal() {
        assertEquals(HomeBadge.NORMAL, badge(status(used = 0, allowance = 0)))
    }

    @Test
    fun graceWithoutOverLimitDoesNotChangeBadge() {
        assertEquals(HomeBadge.NORMAL, badge(status(used = 10), grace = true))
    }
}
