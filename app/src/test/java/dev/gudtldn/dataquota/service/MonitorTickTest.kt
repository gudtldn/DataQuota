package dev.gudtldn.dataquota.service

import dev.gudtldn.dataquota.domain.model.BlockReason
import dev.gudtldn.dataquota.domain.model.DailyRecord
import dev.gudtldn.dataquota.domain.model.MonitorSettings
import dev.gudtldn.dataquota.domain.policy.DynamicRedistributionPolicy
import dev.gudtldn.dataquota.domain.policy.PollingPolicy
import dev.gudtldn.dataquota.domain.usecase.ConfirmPastDaysUseCase
import dev.gudtldn.dataquota.domain.usecase.EvaluateBlockingUseCase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class MonitorTickTest {

    private val zone = ZoneId.of("UTC")
    private val usage = FakeUsageRepository(zone)
    private val ledger = FakeLedgerRepository()
    private val source = FakeCellularUsageSource(cumulativeBytes = 0)
    private val events = FakeBlockEventRepository()
    private val engine = FakeBlockingEngine()
    private val policy = DynamicRedistributionPolicy()
    private val monitorTick = MonitorTick(
        usageRepository = usage,
        ledgerRepository = ledger,
        cellularUsageSource = source,
        blockEventRepository = events,
        blockingEngine = engine,
        policy = policy,
        confirmPastDays = ConfirmPastDaysUseCase(usage, policy),
        evaluateBlocking = EvaluateBlockingUseCase(),
    )

    // 31일 주기에 31억 바이트이므로 하루 기본 몫은 1억 바이트입니다.
    private val settings = MonitorSettings(
        monthlyQuotaBytes = 3_100_000_000L,
        cycleStartDay = 1,
        blockingEnabled = true,
        graceUnblockUntilMs = 0,
    )

    private fun at(text: String): Instant = Instant.parse(text)

    private fun tick(now: Instant, isCellular: Boolean = true, settings: MonitorSettings = this.settings) =
        runBlocking { monitorTick.tick(TickInput(now, zone, settings, isCellular)) }

    @Test
    fun blocksWhenOverAllowanceOnCellular() {
        source.cumulativeBytes = 150_000_000L

        val result = tick(at("2027-01-01T10:00:00Z"))

        assertEquals(listOf(true), engine.setBlockedCalls)
        assertEquals(BlockReason.OVER_ALLOWANCE, result.decision?.reason)
        assertTrue(result.status!!.isBlocked)
        assertEquals(1, events.events.size)
        assertEquals(PollingPolicy.RELAXED, result.nextDelay) // 차단 중에는 가장 긴 주기로 쉽니다.
    }

    @Test
    fun doesNotBlockWithinAllowance() {
        source.cumulativeBytes = 50_000_000L

        val result = tick(at("2027-01-01T10:00:00Z"))

        assertTrue(engine.setBlockedCalls.isEmpty())
        assertEquals(50_000_000L, result.status!!.remainingBytes)
        assertEquals(PollingPolicy.MODERATE, result.nextDelay) // 잔량이 정확히 50%이므로 2분입니다.
    }

    @Test
    fun polls30SecondsWhenAllowanceIsAlmostGone() {
        source.cumulativeBytes = 90_000_000L

        val result = tick(at("2027-01-01T10:00:00Z"))

        assertEquals(PollingPolicy.URGENT, result.nextDelay)
    }

    @Test
    fun unblocksAndClosesEventWhenWifiConnects() {
        source.cumulativeBytes = 150_000_000L
        tick(at("2027-01-01T10:00:00Z"))

        val result = tick(at("2027-01-01T10:05:00Z"), isCellular = false)

        assertEquals(listOf(true, false), engine.setBlockedCalls)
        assertEquals(BlockReason.NOT_CELLULAR, result.decision?.reason)
        assertFalse(result.status!!.isBlocked)
        assertEquals(at("2027-01-01T10:05:00Z"), events.events.single().endedAt)
    }

    @Test
    fun doesNotDuplicateBlockEventOnRepeatedTicks() {
        source.cumulativeBytes = 150_000_000L

        tick(at("2027-01-01T10:00:00Z"))
        tick(at("2027-01-01T10:05:00Z"))
        tick(at("2027-01-01T10:10:00Z"))

        assertEquals(listOf(true), engine.setBlockedCalls)
        assertEquals(1, events.events.size)
    }

    @Test
    fun doesNotBlockWhileGraceIsActive() {
        source.cumulativeBytes = 150_000_000L
        val now = at("2027-01-01T10:00:00Z")
        val graceSettings = settings.copy(graceUnblockUntilMs = now.plusSeconds(10).toEpochMilli())

        val result = tick(now, settings = graceSettings)

        assertTrue(engine.setBlockedCalls.isEmpty())
        assertEquals(BlockReason.TEMPORARILY_UNBLOCKED, result.decision?.reason)
        assertEquals(Duration.ofSeconds(10), result.nextDelay) // 만료 즉시 다시 판정하도록 쉬는 시간을 줄입니다.
    }

    @Test
    fun blocksAgainOnceGraceExpires() {
        source.cumulativeBytes = 150_000_000L
        val now = at("2027-01-01T10:00:00Z")
        val graceSettings = settings.copy(graceUnblockUntilMs = now.plusSeconds(10).toEpochMilli())
        tick(now, settings = graceSettings)

        val result = tick(now.plusSeconds(10), settings = graceSettings)

        assertEquals(listOf(true), engine.setBlockedCalls)
        assertEquals(BlockReason.OVER_ALLOWANCE, result.decision?.reason)
    }

    @Test
    fun confirmsPreviousDayAtRollover() {
        source.cumulativeBytes = 60_000_000L
        tick(at("2027-01-01T23:59:59Z"))

        source.cumulativeBytes = 65_000_000L
        val result = tick(at("2027-01-02T00:00:01Z"))

        val confirmed = usage.records.getValue(LocalDate.of(2027, 1, 1))
        assertEquals(60_000_000L, confirmed.usedBytes) // 자정 이전에 찍은 스냅샷까지가 첫날 사용량입니다.
        assertEquals(100_000_000L, confirmed.allowanceBytes)
        assertEquals(5_000_000L, result.status!!.usedBytes)
        assertEquals(101_333_333L, result.status.allowanceBytes) // (31억 - 6천만) / 30
    }

    @Test
    fun recordsPreExistingUsageAsYesterdayOnFirstTickMidCycle() {
        source.cumulativeBytes = 800_000_000L

        val result = tick(at("2027-01-11T09:00:00Z"))

        assertEquals(800_000_000L, usage.records.getValue(LocalDate.of(2027, 1, 10)).usedBytes)
        assertEquals(0L, result.status!!.usedBytes) // 설치 전 사용량이 오늘 사용량으로 잡히지 않습니다.
        assertEquals(109_523_809L, result.status.allowanceBytes) // (31억 - 8억) / 21
        assertTrue(engine.setBlockedCalls.isEmpty())
    }

    @Test
    fun doesNotDoubleCountDaysAlreadyConfirmedWhenCycleStartDayChanges() {
        // 예전 주기에서 1/11~1/14에 하루 1억씩 확정된 상태에서 주기 시작일을 11일로 바꿉니다.
        // 새 주기(1/11~)의 누적은 4억 3천만(확정분 4억 + 오늘 3천만)이고 새 주기의 스냅샷은 아직 없습니다.
        (11..14).forEach { day ->
            usage.records[LocalDate.of(2027, 1, day)] =
                DailyRecord(date = LocalDate.of(2027, 1, day), usedBytes = 100_000_000L, allowanceBytes = 100_000_000L)
        }
        source.cumulativeBytes = 430_000_000L

        val result = tick(at("2027-01-15T09:00:00Z"), settings = settings.copy(cycleStartDay = 11))

        val confirmedTotal = usage.records.values.sumOf { it.usedBytes }
        assertEquals(430_000_000L, confirmedTotal) // 8억 3천만이 되면 이중 계산입니다.
        assertEquals(130_000_000L, usage.records.getValue(LocalDate.of(2027, 1, 14)).usedBytes)
        assertEquals(0L, result.status!!.usedBytes)
    }

    @Test
    fun skipsSnapshotWhenCumulativeIsUnchanged() {
        source.cumulativeBytes = 10_000_000L

        tick(at("2027-01-01T10:00:00Z"))
        tick(at("2027-01-01T10:05:00Z"))
        source.cumulativeBytes = 12_000_000L
        tick(at("2027-01-01T10:10:00Z"))

        assertEquals(listOf(10_000_000L, 12_000_000L), usage.snapshots.map { it.cumulativeBytes })
    }

    @Test
    fun reportsMissingUsagePermission() {
        source.cumulativeBytes = null

        val result = tick(at("2027-01-01T10:00:00Z"))

        assertEquals(MonitorProblem.USAGE_PERMISSION_MISSING, result.problem)
        assertNull(result.status)
        assertTrue(engine.setBlockedCalls.isEmpty())
    }

    @Test
    fun reportsConsentRequiredWhenEngineIsUnavailable() {
        source.cumulativeBytes = 150_000_000L
        engine.available = false

        val result = tick(at("2027-01-01T10:00:00Z"))

        assertEquals(MonitorProblem.VPN_CONSENT_REQUIRED, result.problem)
        assertTrue(engine.setBlockedCalls.isEmpty())
        assertTrue(events.events.isEmpty())
        assertFalse(result.status!!.isBlocked)
    }

    @Test
    fun reportsEngineFailureWithoutRecordingEvent() {
        source.cumulativeBytes = 150_000_000L
        engine.failOnSetBlocked = true

        val result = tick(at("2027-01-01T10:00:00Z"))

        assertEquals(MonitorProblem.ENGINE_FAILURE, result.problem)
        assertTrue(events.events.isEmpty())
        assertNotNull(result.decision)
    }

    @Test
    fun wakesOneSecondBeforeEndOfDay() {
        source.cumulativeBytes = 50_000_000L

        val result = tick(at("2027-01-01T23:59:30Z"))

        assertEquals(Duration.ofSeconds(29), result.nextDelay)
    }

    @Test
    fun retriesPermissionCheckAfterOneMinute() {
        source.cumulativeBytes = null

        val result = tick(at("2027-01-01T10:00:00Z"))

        assertEquals(Duration.ofMinutes(1), result.nextDelay)
    }

    @Test
    fun pollsRelaxedWhenOverAllowanceWithBlockingDisabled() {
        source.cumulativeBytes = 150_000_000L

        val result = tick(at("2027-01-01T10:00:00Z"), settings = settings.copy(blockingEnabled = false))

        assertEquals(BlockReason.BLOCKING_DISABLED, result.decision?.reason)
        assertEquals(PollingPolicy.RELAXED, result.nextDelay) // 차단할 수 없으니 30초마다 확인해도 할 일이 없습니다.
    }

    @Test
    fun pollsRelaxedWhenOverAllowanceWithoutVpnConsent() {
        source.cumulativeBytes = 150_000_000L
        engine.available = false

        val result = tick(at("2027-01-01T10:00:00Z"))

        assertEquals(MonitorProblem.VPN_CONSENT_REQUIRED, result.problem)
        assertEquals(PollingPolicy.RELAXED, result.nextDelay)
    }

    @Test
    fun keepsRetryingQuicklyAfterEngineFailure() {
        source.cumulativeBytes = 150_000_000L
        engine.failOnSetBlocked = true

        val result = tick(at("2027-01-01T10:00:00Z"))

        assertEquals(MonitorProblem.ENGINE_FAILURE, result.problem)
        assertEquals(PollingPolicy.URGENT, result.nextDelay) // 일시적인 실패일 수 있어 곧바로 다시 시도합니다.
    }

    @Test
    fun armsUsageAlarmAtRemainingAllowanceOnCellular() {
        source.cumulativeBytes = 30_000_000L

        val result = tick(at("2027-01-01T10:00:00Z"))

        assertEquals(70_000_000L, result.usageAlarmBytes) // 남은 7천만을 더 쓰면 바로 깨어나도록 겁니다.
    }

    @Test
    fun keepsUsageAlarmArmedWhenAllowanceIsExactlyUsedUp() {
        source.cumulativeBytes = 100_000_000L // 한도와 같아서 아직 차단하지 않습니다.

        val result = tick(at("2027-01-01T10:00:00Z"))

        assertFalse(result.status!!.isBlocked)
        assertEquals(1L, result.usageAlarmBytes) // 한 바이트라도 더 쓰면 깨어나야 합니다.
    }

    @Test
    fun noUsageAlarmWhenThereIsNothingToCatch() {
        source.cumulativeBytes = 30_000_000L
        val now = at("2027-01-01T10:00:00Z")

        assertNull(tick(now, isCellular = false).usageAlarmBytes)
        assertNull(tick(now, settings = settings.copy(blockingEnabled = false)).usageAlarmBytes)
        assertNull(tick(now, settings = settings.copy(graceUnblockUntilMs = now.plusSeconds(60).toEpochMilli())).usageAlarmBytes)
    }

    @Test
    fun noUsageAlarmWhileBlocked() {
        source.cumulativeBytes = 150_000_000L

        val result = tick(at("2027-01-01T10:00:00Z"))

        assertTrue(result.status!!.isBlocked)
        assertNull(result.usageAlarmBytes)
    }

    @Test
    fun keepsReserveAndPollsUrgentlyOnLastDay() {
        // 1/31 첫 측정에서 이전 누적 28억은 어제 확정분이 되고, 남은 3억 중 예비분 1억을 뺀 2억이 오늘 몫입니다.
        source.cumulativeBytes = 2_800_000_000L
        val reserveSettings = settings.copy(lastDayReserveBytes = 100_000_000L)

        val result = tick(at("2027-01-31T09:00:00Z"), settings = reserveSettings)

        assertEquals(200_000_000L, result.status!!.allowanceBytes)
        assertEquals(PollingPolicy.URGENT, result.nextDelay) // 잔량이 넉넉해도 마지막 날은 30초마다 확인합니다.
    }

    @Test
    fun judgesUsageOnCarrierBasis() {
        // 통신사가 폰의 절반만 센다면 폰 기준 1.5억은 통신사 기준 7천5백만이라 한도 1억 안입니다.
        source.cumulativeBytes = 150_000_000L

        val result = tick(at("2027-01-01T10:00:00Z"), settings = settings.copy(carrierRatioPermille = 500))

        assertTrue(engine.setBlockedCalls.isEmpty())
        assertEquals(75_000_000L, result.status!!.usedBytes)
        assertEquals(25_000_000L, result.status!!.remainingBytes)
    }

    @Test
    fun armsUsageAlarmInPhoneBytes() {
        // 통신사 기준 잔량 2천5백만은 폰 기준으로 5천만이므로, 시스템 알람은 폰 기준 값으로 겁니다.
        source.cumulativeBytes = 150_000_000L

        val result = tick(at("2027-01-01T10:00:00Z"), settings = settings.copy(carrierRatioPermille = 500))

        assertEquals(50_000_000L, result.usageAlarmBytes)
    }

    @Test
    fun storesConfirmedDaysInPhoneBytes() {
        val ratioSettings = settings.copy(carrierRatioPermille = 500)
        source.cumulativeBytes = 60_000_000L
        tick(at("2027-01-01T23:00:00Z"), settings = ratioSettings)

        source.cumulativeBytes = 80_000_000L
        val result = tick(at("2027-01-02T01:00:00Z"), settings = ratioSettings)

        // 저장 기록은 폰이 잰 원래 값이어야 나중에 비율을 바꿔도 과거가 꼬이지 않습니다.
        assertEquals(60_000_000L, usage.records.getValue(LocalDate.of(2027, 1, 1)).usedBytes)
        assertEquals(10_000_000L, result.status!!.usedBytes) // 오늘 폰 기준 2천만 → 통신사 기준 1천만
    }

    @Test
    fun closesBlockEventAndReportsConsentWhenAnotherVpnTakesOver() {
        source.cumulativeBytes = 150_000_000L
        tick(at("2027-01-01T10:00:00Z"))
        engine.revokeByAnotherVpn()

        val result = tick(at("2027-01-01T10:05:00Z"))

        assertEquals(MonitorProblem.VPN_CONSENT_REQUIRED, result.problem)
        assertFalse(result.status!!.isBlocked)
        // 실제로 차단이 풀린 시각에 이력을 닫아야, 다시 동의받아 차단할 때 새 이력이 열립니다.
        assertEquals(at("2027-01-01T10:05:00Z"), events.events.single().endedAt)
    }

    @Test
    fun blocksAgainAsSoonAsConsentIsRestored() {
        source.cumulativeBytes = 150_000_000L
        tick(at("2027-01-01T10:00:00Z"))
        engine.revokeByAnotherVpn()
        tick(at("2027-01-01T10:05:00Z"))
        engine.available = true

        val result = tick(at("2027-01-01T10:06:00Z"))

        assertEquals(listOf(true, true), engine.setBlockedCalls)
        assertTrue(result.status!!.isBlocked)
        assertEquals(2, events.events.size)
    }
}
