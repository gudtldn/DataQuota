package dev.gudtldn.dataquota.service

import dev.gudtldn.dataquota.blocking.BlockingEngine
import dev.gudtldn.dataquota.domain.model.BlockDecision
import dev.gudtldn.dataquota.domain.model.BlockReason
import dev.gudtldn.dataquota.domain.model.CarrierBasis
import dev.gudtldn.dataquota.domain.model.CycleCalculator
import dev.gudtldn.dataquota.domain.model.DailyRecord
import dev.gudtldn.dataquota.domain.model.MonitorSettings
import dev.gudtldn.dataquota.domain.model.TodayStatus
import dev.gudtldn.dataquota.domain.policy.PollingPolicy
import dev.gudtldn.dataquota.domain.policy.QuotaPolicy
import dev.gudtldn.dataquota.domain.repository.BlockEventRepository
import dev.gudtldn.dataquota.domain.repository.CellularUsageSource
import dev.gudtldn.dataquota.domain.repository.LedgerRepository
import dev.gudtldn.dataquota.domain.repository.UsageRepository
import dev.gudtldn.dataquota.domain.usecase.ConfirmPastDaysUseCase
import dev.gudtldn.dataquota.domain.usecase.EvaluateBlockingUseCase
import dev.gudtldn.dataquota.domain.usecase.GetTodayStatusUseCase
import kotlinx.coroutines.flow.first
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/** 한 번의 감시 주기에 필요한 입력입니다. 시각과 연결 상태를 밖에서 받아서 테스트가 시간을 제어할 수 있습니다. */
data class TickInput(
    val now: Instant,
    val zone: ZoneId,
    val settings: MonitorSettings,
    val isCellular: Boolean,
)

/** 감시 주기가 정상적으로 끝나지 못한 이유입니다. 알림으로 사용자에게 알려 줍니다. */
enum class MonitorProblem {
    /** 사용정보 접근 권한이 없어서 사용량을 읽을 수 없습니다. */
    USAGE_PERMISSION_MISSING,

    /** 차단해야 하는데 VPN 사용 동의가 아직 없습니다. */
    VPN_CONSENT_REQUIRED,

    /** 차단 엔진이 켜기/끄기에 실패했습니다. */
    ENGINE_FAILURE,
}

data class TickResult(
    val status: TodayStatus?,
    val decision: BlockDecision?,
    val problem: MonitorProblem?,
    /** 다음 주기까지 쉬는 시간입니다. */
    val nextDelay: Duration,
    /**
     * 지금부터 이만큼 더 쓰면 쉬는 중이라도 바로 깨워 달라고 시스템에 걸어 둘 사용량입니다.
     * 한도 안에서 셀룰러로 쓰는 중이라 차단할 일이 생길 수 있을 때만 값이 있고, 아니면 null(걸어 둔 것을 풉니다)입니다.
     */
    val usageAlarmBytes: Long? = null,
)

/**
 * 감시 루프의 한 주기입니다. 측정, 지난 날 확정, 판정, 차단 엔진 켜기/끄기를 순서대로 수행합니다.
 *
 * 저장소와 엔진을 모두 인터페이스로 받으므로 Android 없이 가짜 구현으로 시나리오를 검증할 수 있습니다.
 * 반복과 대기는 [QuotaMonitor]가 맡고, 이 클래스는 "지금 한 번" 무엇을 할지만 결정합니다.
 */
@Singleton
class MonitorTick @Inject constructor(
    private val usageRepository: UsageRepository,
    private val ledgerRepository: LedgerRepository,
    private val cellularUsageSource: CellularUsageSource,
    private val blockEventRepository: BlockEventRepository,
    private val blockingEngine: BlockingEngine,
    private val policy: QuotaPolicy,
    private val confirmPastDays: ConfirmPastDaysUseCase,
    private val evaluateBlocking: EvaluateBlockingUseCase,
) {
    /** 진행 중인 차단 이력의 id입니다. 엔진 켜기가 비동기라서 중복 기록을 막는 기준으로도 씁니다. */
    private var openBlockEventId: Long? = null

    suspend fun tick(input: TickInput): TickResult {
        val settings = input.settings
        val today = input.now.atZone(input.zone).toLocalDate()
        val cycleStart = CycleCalculator.resolveCycleStart(today, settings.cycleStartDay)
        val cycleEnd = CycleCalculator.resolveCycleEnd(cycleStart)
        val cycleStartMs = cycleStart.atStartOfDay(input.zone).toInstant().toEpochMilli()
        val nowMs = input.now.toEpochMilli()

        val cumulative = cellularUsageSource.queryCumulativeCellularBytes(cycleStartMs, nowMs)
            ?: return TickResult(null, null, MonitorProblem.USAGE_PERMISSION_MISSING, PERMISSION_RETRY_DELAY)

        val confirmedRecords = usageRepository.observeCycleState(cycleStart, cycleEnd, settings.monthlyQuotaBytes)
            .first().dailyRecords
        recordMeasurement(cumulative, cycleStartMs, nowMs, today, cycleStart, confirmedRecords)

        // 저장소의 사용량은 폰 기준이라, 지난 날 확정까지는 그대로 두고 판정 직전에 통신사 기준으로 바꿉니다.
        val ratio = settings.carrierRatioPermille
        val phoneCycle = usageRepository.observeCycleState(cycleStart, cycleEnd, settings.monthlyQuotaBytes).first()
            .copy(
                ledger = ledgerRepository.observeLedger(cycleStart, cycleEnd).first(),
                lastDayReserveBytes = settings.lastDayReserveBytes,
            )
        val newlyConfirmed = confirmPastDays(phoneCycle, today, input.zone, ratio)
        val cycle = CarrierBasis.scale(
            phoneCycle.copy(dailyRecords = phoneCycle.dailyRecords + newlyConfirmed),
            ratio,
        )

        val status = GetTodayStatusUseCase.computeStatus(cycle, policy, today, isBlocked = false)
        val graceUntil = settings.graceUnblockUntilMs.takeIf { it > 0 }?.let { Instant.ofEpochMilli(it) }
        val decision = evaluateBlocking(status, input.isCellular, settings.blockingEnabled, graceUntil, input.now)

        val (isBlockedNow, problem) = applyDecision(decision, input.now)

        val canBlock = decision.reason != BlockReason.BLOCKING_DISABLED && problem != MonitorProblem.VPN_CONSENT_REQUIRED
        val interval = PollingPolicy.nextInterval(
            remainingBytes = status.remainingBytes,
            allowanceBytes = status.allowanceBytes,
            isBlocked = isBlockedNow,
            isCellular = input.isCellular,
            canBlock = canBlock,
            isLastDay = CycleCalculator.remainingDaysInclusive(cycleEnd, today) == 1,
        )
        val isGraceActive = graceUntil != null && graceUntil.isAfter(input.now)
        return TickResult(
            status = status.copy(isBlocked = isBlockedNow),
            decision = decision,
            problem = problem,
            nextDelay = capDelay(interval, input.now, input.zone, settings.graceUnblockUntilMs),
            // 한도에 딱 닿은 순간(잔량 0)에도 걸어 둬야 한 바이트만 더 써도 바로 깨어납니다.
            // 시스템이 기준값을 약 2MB 이상으로 올리므로 1바이트 하한은 0을 피하는 용도입니다.
            // 시스템은 폰 기준으로 세므로 통신사 기준 잔량을 폰 기준으로 되돌려서 겁니다.
            usageAlarmBytes = CarrierBasis.toPhone(status.remainingBytes, ratio).coerceAtLeast(1).takeIf {
                decision.reason == BlockReason.WITHIN_ALLOWANCE && !isBlockedNow && canBlock && !isGraceActive
            },
        )
    }

    /**
     * 이번 측정값을 스냅샷으로 저장하고 오래된 주기의 스냅샷을 정리합니다.
     *
     * 주기 중간에 처음 설치하면 그 주기의 스냅샷이 하나도 없는데, 이때 누적량 전부를 "오늘 사용"으로 잡으면
     * 설치하자마자 차단됩니다. 그래서 첫 측정에서는 기존 누적량을 어제 확정분으로 한꺼번에 기록합니다.
     *
     * 주기 시작일을 주기 중간에 바꾼 경우에도 같은 상황이 됩니다. 새 주기 안에 이미 확정된 날이 있으면
     * 그 사용량은 누적량에서 빼고, 나머지만 어제 기록에 더해서 같은 사용량을 두 번 세지 않게 합니다.
     */
    private suspend fun recordMeasurement(
        cumulative: Long,
        cycleStartMs: Long,
        nowMs: Long,
        today: LocalDate,
        cycleStart: LocalDate,
        confirmedRecords: List<DailyRecord>,
    ) {
        val previous = usageRepository.latestCumulativeBefore(cycleStartMs, Long.MAX_VALUE)
        if (previous == null && today > cycleStart) {
            val yesterday = today.minusDays(1)
            val alreadyConfirmed = confirmedRecords.filter { it.date < today }.sumOf { it.usedBytes }
            val remainder = (cumulative - alreadyConfirmed).coerceAtLeast(0)
            if (remainder > 0) {
                val yesterdayRecord = confirmedRecords.firstOrNull { it.date == yesterday }
                // 기존 누적분을 한꺼번에 담은 기록이라 날짜별 한도는 의미가 없어 0으로 둡니다.
                usageRepository.confirmDailyRecord(
                    DailyRecord(
                        date = yesterday,
                        usedBytes = (yesterdayRecord?.usedBytes ?: 0) + remainder,
                        allowanceBytes = yesterdayRecord?.allowanceBytes ?: 0,
                    )
                )
            }
        }
        if (previous != cumulative) {
            usageRepository.recordSnapshot(cumulative, cycleStartMs, nowMs)
        }
        usageRepository.pruneOlderCycles(cycleStartMs)
    }

    /** 판정에 맞게 엔진을 켜거나 끄고, (지금 차단 중인지, 문제가 있었는지)를 돌려줍니다. */
    private suspend fun applyDecision(decision: BlockDecision, now: Instant): Pair<Boolean, MonitorProblem?> {
        val engineBlocking = blockingEngine.state.value.isBlocking
        var isBlockedNow = engineBlocking
        var problem: MonitorProblem? = null

        if (decision.shouldBlock) {
            if (!engineBlocking) {
                if (!blockingEngine.isAvailable()) {
                    problem = MonitorProblem.VPN_CONSENT_REQUIRED
                } else if (blockingEngine.setBlocked(true).isSuccess) {
                    isBlockedNow = true
                } else {
                    problem = MonitorProblem.ENGINE_FAILURE
                }
            }
            if (isBlockedNow && openBlockEventId == null) {
                openBlockEventId = blockEventRepository.start(decision.reason, blockingEngine.id.name, now)
            }
            // 다른 VPN 앱이 켜지면 시스템이 이 앱의 터널을 회수해서 차단이 밖에서 풀립니다. 다시 걸지 못했다면
            // 그 시각에 이력을 닫아 두어야, 동의를 다시 받아 차단할 때 새 이력이 열립니다.
            val endedEventId = openBlockEventId
            if (!isBlockedNow && endedEventId != null) {
                blockEventRepository.close(endedEventId, now)
                openBlockEventId = null
            }
        } else if (engineBlocking || openBlockEventId != null) {
            if (blockingEngine.setBlocked(false).isSuccess) {
                isBlockedNow = false
                openBlockEventId?.let { blockEventRepository.close(it, now) }
                openBlockEventId = null
            } else {
                problem = MonitorProblem.ENGINE_FAILURE
            }
        }
        return isBlockedNow to problem
    }

    /**
     * 쉬는 시간을 두 가지 시각 앞에서 끊습니다.
     * - 임시 해제 만료: 만료 즉시 다시 차단해야 합니다.
     * - 하루가 끝나기 1초 전: 그날의 마지막 스냅샷이 자정 이전에 찍혀야 사용량이 다음 날로 넘어가지 않습니다.
     */
    private fun capDelay(interval: Duration, now: Instant, zone: ZoneId, graceUntilMs: Long): Duration {
        var delay = interval
        if (graceUntilMs > now.toEpochMilli()) {
            delay = minOf(delay, Duration.ofMillis(graceUntilMs - now.toEpochMilli()))
        }
        val endOfDay = now.atZone(zone).toLocalDate().plusDays(1).atStartOfDay(zone).toInstant()
        delay = minOf(delay, Duration.between(now, endOfDay).minusSeconds(1))
        return maxOf(delay, MIN_DELAY)
    }

    companion object {
        private val MIN_DELAY: Duration = Duration.ofSeconds(1)
        private val PERMISSION_RETRY_DELAY: Duration = Duration.ofMinutes(1)
    }
}
