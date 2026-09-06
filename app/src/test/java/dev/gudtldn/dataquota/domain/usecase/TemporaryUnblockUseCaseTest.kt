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
    fun `15분 계산`() {
        assertEquals(now.plus(Duration.ofMinutes(15)), useCase(15, now))
    }

    @Test
    fun `30분 계산`() {
        assertEquals(now.plus(Duration.ofMinutes(30)), useCase(30, now))
    }

    @Test
    fun `60분 계산`() {
        assertEquals(now.plus(Duration.ofMinutes(60)), useCase(60, now))
    }

    @Test
    fun `0 이하 값은 예외를 던진다`() {
        assertThrows(IllegalArgumentException::class.java) { useCase(0, now) }
        assertThrows(IllegalArgumentException::class.java) { useCase(-5, now) }
    }
}
