package dev.gudtldn.dataquota.service

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class DayBoundaryAlarmTest {

    private val seoul = ZoneId.of("Asia/Seoul")

    @Test
    fun triggersOneSecondBeforeLocalMidnight() {
        val next = DayBoundaryAlarm.nextTriggerAt(Instant.parse("2027-01-01T03:00:00Z"), seoul) // 서울 12:00

        assertEquals(Instant.parse("2027-01-01T14:59:59Z"), next) // 서울 23:59:59
    }

    @Test
    fun movesToNextDayOnceTodaysTriggerHasPassed() {
        val next = DayBoundaryAlarm.nextTriggerAt(Instant.parse("2027-01-01T14:59:59.500Z"), seoul)

        assertEquals(Instant.parse("2027-01-02T14:59:59Z"), next)
    }
}
