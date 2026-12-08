package dev.gudtldn.dataquota.service

import dev.gudtldn.dataquota.domain.model.BlockDecision
import dev.gudtldn.dataquota.domain.model.BlockReason
import dev.gudtldn.dataquota.domain.model.TodayStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.LocalDate

class QuotaAlertPolicyTest {

    private val today = LocalDate.of(2027, 1, 10)

    private fun result(
        used: Long,
        allowance: Long = 100_000_000,
        blocked: Boolean = false,
        reason: BlockReason = BlockReason.WITHIN_ALLOWANCE,
        date: LocalDate = today,
    ) = TickResult(
        status = TodayStatus(
            date = date,
            allowanceBytes = allowance,
            usedBytes = used,
            remainingBytes = allowance - used,
            cycleProgressPercent = 0.3f,
            projectedCycleEndUsageBytes = 0,
            isBlocked = blocked,
        ),
        decision = BlockDecision(shouldBlock = blocked, reason = reason),
        problem = null,
        nextDelay = Duration.ofMinutes(1),
    )

    private val known = AlertMemory(wasBlocked = false, lastDate = today)

    private fun kinds(evaluation: AlertEvaluation) = evaluation.alerts.map { it.kind }

    @Test
    fun noAlertBelowWarningThreshold() {
        val evaluation = QuotaAlertPolicy.evaluate(known, result(used = 79_000_000), warnThresholdPercent = 80)

        assertTrue(evaluation.alerts.isEmpty())
        assertEquals(null, evaluation.memory.warnedDate)
    }

    @Test
    fun warnsOnceWhenThresholdReached() {
        val first = QuotaAlertPolicy.evaluate(known, result(used = 80_000_000), warnThresholdPercent = 80)
        val second = QuotaAlertPolicy.evaluate(first.memory, result(used = 90_000_000), warnThresholdPercent = 80)

        assertEquals(listOf(AlertKind.WARNING), kinds(first))
        assertEquals("오늘 데이터의 80%를 썼습니다", first.alerts.single().title)
        assertEquals("80.0MB / 100.0MB 사용 · 남은 20.0MB", first.alerts.single().text)
        assertEquals(today, first.memory.warnedDate)
        assertTrue(second.alerts.isEmpty())
    }

    @Test
    fun warnsAgainOnNextDay() {
        val memory = known.copy(warnedDate = today)
        val tomorrow = today.plusDays(1)

        val evaluation = QuotaAlertPolicy.evaluate(memory, result(used = 85_000_000, date = tomorrow), warnThresholdPercent = 80)

        assertEquals(listOf(AlertKind.WARNING), kinds(evaluation))
        assertEquals(tomorrow, evaluation.memory.warnedDate)
    }

    @Test
    fun blockStartReplacesWarningInSameTick() {
        val evaluation = QuotaAlertPolicy.evaluate(
            known,
            result(used = 120_000_000, blocked = true, reason = BlockReason.OVER_ALLOWANCE),
            warnThresholdPercent = 80,
        )

        assertEquals(listOf(AlertKind.BLOCK_STARTED), kinds(evaluation))
        assertEquals("오늘 한도 100.0MB를 모두 썼습니다. 앱에서 미리 빌리거나 잠시 해제할 수 있습니다.", evaluation.alerts.single().text)
        // 차단 알림으로 이미 알렸으므로 같은 날 경고는 다시 보내지 않습니다.
        assertEquals(today, evaluation.memory.warnedDate)
    }

    @Test
    fun noBlockAlertsOnFirstTickAfterStart() {
        val evaluation = QuotaAlertPolicy.evaluate(
            AlertMemory(warnedDate = today),
            result(used = 120_000_000, blocked = true, reason = BlockReason.OVER_ALLOWANCE),
            warnThresholdPercent = 80,
        )

        assertTrue(evaluation.alerts.isEmpty())
        assertEquals(true, evaluation.memory.wasBlocked)
    }

    @Test
    fun blockEndedOnWifiExplainsReason() {
        val memory = AlertMemory(wasBlocked = true, lastDate = today, warnedDate = today)

        val evaluation = QuotaAlertPolicy.evaluate(memory, result(used = 120_000_000, reason = BlockReason.NOT_CELLULAR), 80)

        assertEquals(listOf(AlertKind.BLOCK_ENDED), kinds(evaluation))
        assertEquals("Wi-Fi에 연결되어 차단할 필요가 없습니다.", evaluation.alerts.single().text)
    }

    @Test
    fun blockEndedAfterBorrowShowsNewAllowance() {
        val memory = AlertMemory(wasBlocked = true, lastDate = today, warnedDate = today)

        val evaluation = QuotaAlertPolicy.evaluate(
            memory,
            result(used = 120_000_000, allowance = 130_000_000, reason = BlockReason.WITHIN_ALLOWANCE),
            warnThresholdPercent = 80,
        )

        assertEquals("오늘 한도가 130.0MB로 늘었습니다.", evaluation.alerts.single().text)
    }

    @Test
    fun blockEndedAtMidnightMentionsNewDay() {
        val memory = AlertMemory(wasBlocked = true, lastDate = today, warnedDate = today)
        val tomorrow = today.plusDays(1)

        val evaluation = QuotaAlertPolicy.evaluate(memory, result(used = 0, date = tomorrow), warnThresholdPercent = 80)

        assertEquals(listOf(AlertKind.BLOCK_ENDED), kinds(evaluation))
        assertEquals("새 날이 시작됐습니다. 오늘 한도는 100.0MB입니다.", evaluation.alerts.single().text)
    }

    @Test
    fun warnsWhenOverLimitButNotBlocked() {
        // 차단 기능을 꺼 둔 경우에도 사용량 경고는 받아야 합니다.
        val evaluation = QuotaAlertPolicy.evaluate(
            known,
            result(used = 150_000_000, reason = BlockReason.BLOCKING_DISABLED),
            warnThresholdPercent = 80,
        )

        assertEquals(listOf(AlertKind.WARNING), kinds(evaluation))
        assertEquals("150.0MB / 100.0MB 사용 · 남은 0B", evaluation.alerts.single().text)
    }

    @Test
    fun noWarningWhenAllowanceIsZero() {
        val evaluation = QuotaAlertPolicy.evaluate(known, result(used = 10, allowance = 0), warnThresholdPercent = 80)

        assertTrue(evaluation.alerts.isEmpty())
    }

    @Test
    fun keepsMemoryWhenStatusIsMissing() {
        val memory = AlertMemory(wasBlocked = true, lastDate = today)
        val noStatus = TickResult(status = null, decision = null, problem = MonitorProblem.USAGE_PERMISSION_MISSING, nextDelay = Duration.ofMinutes(1))

        val evaluation = QuotaAlertPolicy.evaluate(memory, noStatus, warnThresholdPercent = 80)

        assertTrue(evaluation.alerts.isEmpty())
        assertEquals(memory, evaluation.memory)
    }

    private fun bypassed() = result(used = 150_000_000, reason = BlockReason.OVER_ALLOWANCE)
        .let { it.copy(decision = it.decision!!.copy(shouldBlock = true), problem = MonitorProblem.VPN_CONSENT_REQUIRED) }

    @Test
    fun alertsOnceWhenAnotherVpnReleasesTheBlock() {
        val blocked = AlertMemory(wasBlocked = true, lastDate = today)

        val first = QuotaAlertPolicy.evaluate(blocked, bypassed(), warnThresholdPercent = 80)
        val second = QuotaAlertPolicy.evaluate(first.memory, bypassed(), warnThresholdPercent = 80)

        // 일반 "차단을 풀었습니다" 대신, 다시 허용하라는 알림 하나만 보냅니다.
        assertEquals(listOf(AlertKind.BLOCK_BYPASSED), kinds(first))
        assertTrue(second.alerts.isEmpty())
    }

    @Test
    fun alertsBypassEvenRightAfterServiceStart() {
        val evaluation = QuotaAlertPolicy.evaluate(AlertMemory(), bypassed(), warnThresholdPercent = 80)

        assertEquals(listOf(AlertKind.BLOCK_BYPASSED), kinds(evaluation))
    }

    @Test
    fun alertsBypassAgainAfterBlockingWorkedInBetween() {
        val first = QuotaAlertPolicy.evaluate(known, bypassed(), warnThresholdPercent = 80)
        val restored = QuotaAlertPolicy.evaluate(
            first.memory, result(used = 150_000_000, blocked = true, reason = BlockReason.OVER_ALLOWANCE), 80,
        )

        val again = QuotaAlertPolicy.evaluate(restored.memory, bypassed(), warnThresholdPercent = 80)

        assertEquals(listOf(AlertKind.BLOCK_BYPASSED), kinds(again))
    }
}
