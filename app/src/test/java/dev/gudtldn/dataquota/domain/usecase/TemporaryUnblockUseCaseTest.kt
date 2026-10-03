package dev.gudtldn.dataquota.domain.usecase

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.Duration
import java.time.Instant

class TemporaryUnblockUseCaseTest {

    private val useCase = TemporaryUnblockUseCase()
    private val now = Instant.parse("2027-01-15T12:00:00Z")

    @Test
    fun computes15MinuteExpiry() {
        assertEquals(now.plus(Duration.ofMinutes(15)), useCase(15, now))
    }

    @Test
    fun computes30MinuteExpiry() {
        assertEquals(now.plus(Duration.ofMinutes(30)), useCase(30, now))
    }

    @Test
    fun computes60MinuteExpiry() {
        assertEquals(now.plus(Duration.ofMinutes(60)), useCase(60, now))
    }

    @Test
    fun throwsForZeroOrNegativeMinutes() {
        assertThrows(IllegalArgumentException::class.java) { useCase(0, now) }
        assertThrows(IllegalArgumentException::class.java) { useCase(-5, now) }
    }
}
