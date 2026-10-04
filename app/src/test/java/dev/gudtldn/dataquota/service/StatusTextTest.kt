package dev.gudtldn.dataquota.service

import dev.gudtldn.dataquota.domain.model.BlockDecision
import dev.gudtldn.dataquota.domain.model.BlockReason
import dev.gudtldn.dataquota.domain.model.TodayStatus
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.LocalDate

class StatusTextTest {

    private fun status(used: Long = 40_000_000, allowance: Long = 100_000_000, blocked: Boolean = false) = TodayStatus(
        date = LocalDate.of(2027, 1, 1),
        allowanceBytes = allowance,
        usedBytes = used,
        remainingBytes = allowance - used,
        cycleProgressPercent = 0.1f,
        projectedCycleEndUsageBytes = 0,
        isBlocked = blocked,
    )

    private fun result(
        status: TodayStatus? = status(),
        reason: BlockReason = BlockReason.WITHIN_ALLOWANCE,
        problem: MonitorProblem? = null,
    ) = TickResult(
        status = status,
        decision = BlockDecision(shouldBlock = false, reason = reason),
        problem = problem,
        nextDelay = Duration.ofMinutes(5),
    )

    @Test
    fun showsUsageAndRemainingNormally() {
        assertEquals("오늘 40.0MB / 100.0MB (남은 60.0MB)", StatusText.of(result()))
    }

    @Test
    fun showsBlockedState() {
        val text = StatusText.of(result(status = status(used = 150_000_000, blocked = true)))

        assertEquals("차단 중 · 오늘 150.0MB / 100.0MB", text)
    }

    @Test
    fun showsGraceState() {
        val text = StatusText.of(result(reason = BlockReason.TEMPORARILY_UNBLOCKED))

        assertEquals("임시 해제 중 · 오늘 40.0MB / 100.0MB", text)
    }

    @Test
    fun showsWifiState() {
        val text = StatusText.of(result(reason = BlockReason.NOT_CELLULAR))

        assertEquals("오늘 40.0MB / 100.0MB (Wi-Fi 연결 중)", text)
    }

    @Test
    fun showsConsentRequired() {
        val text = StatusText.of(result(problem = MonitorProblem.VPN_CONSENT_REQUIRED))

        assertEquals("VPN 동의가 필요합니다 · 오늘 40.0MB / 100.0MB", text)
    }

    @Test
    fun showsEngineFailure() {
        val text = StatusText.of(result(problem = MonitorProblem.ENGINE_FAILURE))

        assertEquals("차단 장치 오류 · 오늘 40.0MB / 100.0MB", text)
    }

    @Test
    fun showsPermissionGuidanceWhenUsageCannotBeRead() {
        val text = StatusText.of(result(status = null, problem = MonitorProblem.USAGE_PERMISSION_MISSING))

        assertEquals("사용정보 접근 권한이 필요합니다. 설정에서 허용해 주세요.", text)
    }
}
