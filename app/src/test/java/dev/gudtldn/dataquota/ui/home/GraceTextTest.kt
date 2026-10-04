package dev.gudtldn.dataquota.ui.home

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class GraceTextTest {

    private val now = Instant.parse("2027-01-10T10:00:00Z")

    @Test
    fun showsWholeMinutes() {
        assertEquals("10분 남음", GraceText.remaining(now.plusSeconds(600), now))
    }

    @Test
    fun roundsPartialMinutesUp() {
        assertEquals("2분 남음", GraceText.remaining(now.plusSeconds(61), now))
        assertEquals("1분 남음", GraceText.remaining(now.plusSeconds(1), now))
    }

    @Test
    fun showsSoonEndingWhenExpired() {
        assertEquals("곧 종료", GraceText.remaining(now, now))
        assertEquals("곧 종료", GraceText.remaining(now.minusSeconds(5), now))
    }
}
