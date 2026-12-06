package dev.gudtldn.dataquota.ui.home

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.gudtldn.dataquota.blocking.BlockingEngine
import dev.gudtldn.dataquota.data.local.prefs.SettingsRepository
import dev.gudtldn.dataquota.data.system.NotificationPermissionChecker
import dev.gudtldn.dataquota.data.system.UsagePermissionChecker
import dev.gudtldn.dataquota.domain.model.CycleCalculator
import dev.gudtldn.dataquota.domain.model.MonitorSettings
import dev.gudtldn.dataquota.domain.policy.QuotaPolicy
import dev.gudtldn.dataquota.domain.usecase.BorrowFromFutureUseCase
import dev.gudtldn.dataquota.domain.usecase.GetTodayStatusUseCase
import dev.gudtldn.dataquota.domain.usecase.TemporaryUnblockUseCase
import dev.gudtldn.dataquota.service.MonitorWakeUp
import dev.gudtldn.dataquota.util.ByteFormatter
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import javax.inject.Inject

/**
 * 홈 화면의 상태를 만들고 사용자 동작을 도메인 UseCase로 넘깁니다.
 * 화면에 보일 값의 계산은 [HomeStateFactory]가 하고, 이 클래스는 흐름을 합치는 일만 합니다.
 */
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val getTodayStatus: GetTodayStatusUseCase,
    private val borrowFromFuture: BorrowFromFutureUseCase,
    private val temporaryUnblock: TemporaryUnblockUseCase,
    private val policy: QuotaPolicy,
    private val blockingEngine: BlockingEngine,
    private val usagePermissionChecker: UsagePermissionChecker,
    private val notificationPermissionChecker: NotificationPermissionChecker,
    private val monitorWakeUp: MonitorWakeUp,
) : ViewModel() {

    private val permissions = MutableStateFlow(PermissionState())
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 1)

    /** 스낵바로 보여 줄 한 번짜리 안내 문구입니다. */
    val messages: Flow<String> = _messages

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<HomeUiState> =
        combine(settingsRepository.monitorSettings, currentDate()) { settings, date -> settings to date }
            .flatMapLatest { (settings, date) -> observeState(settings, date) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), HomeUiState())

    private fun observeState(settings: MonitorSettings, date: LocalDate): Flow<HomeUiState> {
        val cycleStart = CycleCalculator.resolveCycleStart(date, settings.cycleStartDay)
        val cycleEnd = CycleCalculator.resolveCycleEnd(cycleStart)
        return combine(
            getTodayStatus.observeCycle(
                cycleStart, cycleEnd, settings.monthlyQuotaBytes, settings.carrierRatioPermille, settings.lastDayReserveBytes,
            ),
            blockingEngine.state,
            settingsRepository.warnThresholdPercent,
            permissions,
            ticker(),
        ) { cycle, engineState, warnThresholdPercent, permissionState, _ ->
            val status = GetTodayStatusUseCase.computeStatus(cycle, policy, date, isBlocked = engineState.isBlocking)
            HomeStateFactory.create(cycle, status, settings, warnThresholdPercent, date, Instant.now(), policy, permissionState)
        }
    }

    /** 자정이 지나면 새 날짜를 내보내서 오늘 상태가 새 날 기준으로 다시 계산되게 합니다. */
    private fun currentDate(): Flow<LocalDate> = flow {
        while (true) {
            val now = LocalDateTime.now()
            emit(now.toLocalDate())
            delay(Duration.between(now, now.toLocalDate().plusDays(1).atStartOfDay()).toMillis() + 1_000)
        }
    }

    /** 임시 해제 만료처럼 시간이 지나야 바뀌는 표시를 갱신하려고 주기적으로 상태를 다시 계산합니다. */
    private fun ticker(): Flow<Unit> = flow {
        while (true) {
            emit(Unit)
            delay(TICK_INTERVAL_MS)
        }
    }

    fun refreshPermissions() {
        viewModelScope.launch {
            permissions.value = PermissionState(
                usageAccess = usagePermissionChecker.hasUsageAccess(),
                vpnConsent = blockingEngine.isAvailable(),
                notifications = notificationPermissionChecker.areNotificationsEnabled(),
            )
        }
    }

    /** 미래 몫을 [bytes]만큼 미리 빌려서 오늘 한도를 올립니다. 감시 루프를 깨워서 바로 다시 판정하게 합니다. */
    fun borrow(bytes: Long) {
        viewModelScope.launch {
            val settings = settingsRepository.monitorSettings.first()
            val today = LocalDate.now()
            val cycleStart = CycleCalculator.resolveCycleStart(today, settings.cycleStartDay)
            val cycleEnd = CycleCalculator.resolveCycleEnd(cycleStart)
            val cycle = getTodayStatus.observeCycle(
                cycleStart, cycleEnd, settings.monthlyQuotaBytes, settings.carrierRatioPermille, settings.lastDayReserveBytes,
            ).first()
            val minGuaranteed = BorrowFromFutureUseCase.defaultMinGuaranteedBytesPerDay(cycle, today, policy)

            borrowFromFuture(cycle, today, bytes, minGuaranteed, policy)
                .onSuccess {
                    monitorWakeUp.request()
                    _messages.emit("${ByteFormatter.format(bytes)}를 미리 빌렸습니다")
                }
                .onFailure { _messages.emit(it.message ?: "차용에 실패했습니다") }
        }
    }

    /** 지금부터 [minutes]분 동안 차단을 보류합니다. 만료 시각을 설정에 저장하면 감시 루프가 알아서 처리합니다. */
    fun startGrace(minutes: Int) {
        viewModelScope.launch {
            settingsRepository.setGraceUnblockUntilMs(temporaryUnblock(minutes).toEpochMilli())
            _messages.emit("${minutes}분 동안 차단을 해제합니다")
        }
    }

    fun cancelGrace() {
        viewModelScope.launch {
            settingsRepository.setGraceUnblockUntilMs(0)
            _messages.emit("임시 해제를 취소했습니다")
        }
    }

    fun usageAccessSettingsIntent(): Intent = usagePermissionChecker.buildUsageAccessSettingsIntent()

    fun notificationSettingsIntent(): Intent = notificationPermissionChecker.buildNotificationSettingsIntent()

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
        const val TICK_INTERVAL_MS = 30_000L
    }
}
