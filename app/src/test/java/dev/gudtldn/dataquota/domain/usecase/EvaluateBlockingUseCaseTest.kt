package dev.gudtldn.dataquota.domain.usecase

import dev.gudtldn.dataquota.domain.model.BlockReason
import dev.gudtldn.dataquota.domain.model.TodayStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class EvaluateBlockingUseCaseTest {

    private val useCase = EvaluateBlockingUseCase()
    private val now = Instant.parse("2027-01-15T12:00:00Z")

    private fun statusOf(used: Long, allowance: Long) = TodayStatus(
        date = LocalDate.of(2027, 1, 15),
        allowanceBytes = allowance,
        usedBytes = used,
        remainingBytes = allowance - used,
        cycleProgressPercent = 0.5f,
        projectedCycleEndUsageBytes = 0,
        isBlocked = false,
    )

    @Test
    fun `차단 기능이 꺼져 있으면 초과해도 차단하지 않는다`() {
        val decision = useCase(
            todayStatus = statusOf(used = 200, allowance = 100),
            isCellularConnected = true,
            blockingEnabled = false,
            graceUnblockUntil = null,
            now = now,
        )
        assertFalse(decision.shouldBlock)
        assertEquals(BlockReason.BLOCKING_DISABLED, decision.reason)
    }

    @Test
    fun `Wi-Fi 등 셀룰러가 아니면 초과해도 차단하지 않는다`() {
        val decision = useCase(
            todayStatus = statusOf(used = 200, allowance = 100),
            isCellularConnected = false,
            blockingEnabled = true,
            graceUnblockUntil = null,
            now = now,
        )
        assertFalse(decision.shouldBlock)
        assertEquals(BlockReason.NOT_CELLULAR, decision.reason)
    }

    @Test
    fun `초과 + 셀룰러 + 차단활성 + 임시해제 없음이면 차단한다`() {
        val decision = useCase(
            todayStatus = statusOf(used = 200, allowance = 100),
            isCellularConnected = true,
            blockingEnabled = true,
            graceUnblockUntil = null,
            now = now,
        )
        assertTrue(decision.shouldBlock)
        assertEquals(BlockReason.OVER_ALLOWANCE, decision.reason)
    }

    @Test
    fun `임시해제 만료시각이 미래면 초과해도 차단하지 않는다`() {
        val decision = useCase(
            todayStatus = statusOf(used = 200, allowance = 100),
            isCellularConnected = true,
            blockingEnabled = true,
            graceUnblockUntil = now.plusSeconds(600),
            now = now,
        )
        assertFalse(decision.shouldBlock)
        assertEquals(BlockReason.TEMPORARILY_UNBLOCKED, decision.reason)
    }

    @Test
    fun `임시해제 만료시각이 과거면 다시 차단한다`() {
        val decision = useCase(
            todayStatus = statusOf(used = 200, allowance = 100),
            isCellularConnected = true,
            blockingEnabled = true,
            graceUnblockUntil = now.minusSeconds(600),
            now = now,
        )
        assertTrue(decision.shouldBlock)
        assertEquals(BlockReason.OVER_ALLOWANCE, decision.reason)
    }

    @Test
    fun `할당을 정확히 소진했을 뿐 초과는 아니면 차단하지 않는다`() {
        val decision = useCase(
            todayStatus = statusOf(used = 100, allowance = 100), // used == allowance, 초과 아님
            isCellularConnected = true,
            blockingEnabled = true,
            graceUnblockUntil = null,
            now = now,
        )
        assertFalse(decision.shouldBlock)
        assertEquals(BlockReason.WITHIN_ALLOWANCE, decision.reason)
    }
}
