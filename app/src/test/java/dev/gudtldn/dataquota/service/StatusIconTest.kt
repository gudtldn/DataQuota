package dev.gudtldn.dataquota.service

import dev.gudtldn.dataquota.R
import dev.gudtldn.dataquota.domain.model.TodayStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class StatusIconTest {

    private fun status(used: Long, allowance: Long = 1_000, blocked: Boolean = false) = TodayStatus(
        date = LocalDate.of(2026, 12, 13),
        allowanceBytes = allowance,
        usedBytes = used,
        remainingBytes = allowance - used,
        cycleProgressPercent = 0.5f,
        projectedCycleEndUsageBytes = 0,
        isBlocked = blocked,
    )

    @Test
    fun `상태를 모르면 단계가 없고 기본 아이콘을 쓴다`() {
        assertNull(StatusIcon.level(null))
        assertEquals(R.drawable.ic_stat_dataquota, StatusIcon.drawableFor(null))
    }

    @Test
    fun `사용률을 10퍼센트 단위로 내림한다`() {
        assertEquals(0, StatusIcon.level(status(used = 0)))
        assertEquals(0, StatusIcon.level(status(used = 99)))
        assertEquals(1, StatusIcon.level(status(used = 100)))
        assertEquals(7, StatusIcon.level(status(used = 750)))
        assertEquals(9, StatusIcon.level(status(used = 999)))
    }

    @Test
    fun `한도를 다 쓰거나 넘기면 꽉 찬 고리를 쓴다`() {
        assertEquals(10, StatusIcon.level(status(used = 1_000)))
        assertEquals(10, StatusIcon.level(status(used = 5_000)))
        assertEquals(R.drawable.ic_stat_quota_100, StatusIcon.drawableFor(status(used = 1_000)))
    }

    @Test
    fun `오늘 몫이 0이면 꽉 찬 고리를 쓴다`() {
        assertEquals(10, StatusIcon.level(status(used = 0, allowance = 0)))
        assertEquals(10, StatusIcon.level(status(used = 0, allowance = -5)))
    }

    @Test
    fun `음수 사용량은 0으로 본다`() {
        assertEquals(0, StatusIcon.level(status(used = -10)))
    }

    @Test
    fun `차단 중이면 사용량과 관계없이 차단 아이콘을 쓴다`() {
        assertEquals(StatusIcon.LEVEL_BLOCKED, StatusIcon.level(status(used = 300, blocked = true)))
        assertEquals(R.drawable.ic_stat_quota_blocked, StatusIcon.drawableFor(status(used = 300, blocked = true)))
    }

    @Test
    fun `큰 값에서도 넘치지 않는다`() {
        assertEquals(5, StatusIcon.level(status(used = Long.MAX_VALUE / 2, allowance = Long.MAX_VALUE)))
    }

    @Test
    fun `단계마다 서로 다른 아이콘을 쓴다`() {
        val icons = (0..10).map { StatusIcon.drawableFor(status(used = it * 100L)) }
        assertEquals(11, icons.toSet().size)
    }
}
