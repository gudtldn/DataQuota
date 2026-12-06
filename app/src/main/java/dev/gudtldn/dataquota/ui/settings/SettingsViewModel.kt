package dev.gudtldn.dataquota.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.gudtldn.dataquota.data.local.prefs.SettingsRepository
import dev.gudtldn.dataquota.data.system.AppInfo
import dev.gudtldn.dataquota.data.system.InstalledAppsSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    /** 저장된 값을 읽어 입력 칸을 채우기 전에는 false입니다. 그 전에 저장하면 빈 칸이 저장될 수 있어서 구분합니다. */
    val loaded: Boolean = false,
    val form: SettingsForm = SettingsForm(),
    val errors: SettingsErrors = SettingsErrors(),
    val blockingEnabled: Boolean = true,
    val whitelistedPackages: Set<String> = emptySet(),
    val apps: List<AppInfo> = emptyList(),
)

/**
 * 설정 화면의 상태와 저장을 맡습니다. 입력 칸은 "저장"을 누를 때 한꺼번에 검증해서 저장하고,
 * 차단 기능 스위치와 차단 제외 앱은 누르는 즉시 저장합니다.
 */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val installedAppsSource: InstalledAppsSource,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 1)

    /** 스낵바로 보여 줄 한 번짜리 안내 문구입니다. */
    val messages: Flow<String> = _messages

    init {
        viewModelScope.launch {
            val saved = settingsRepository.userSettings.first()
            _uiState.update {
                it.copy(
                    loaded = true,
                    form = SettingsFormParser.toForm(saved),
                    blockingEnabled = saved.blockingEnabled,
                )
            }
        }
        // 차단 제외 앱은 저장된 값을 그대로 따라가게 해서, 화면 표시와 저장 내용이 어긋나지 않게 합니다.
        viewModelScope.launch {
            settingsRepository.whitelistedPackages.collect { packages ->
                _uiState.update { it.copy(whitelistedPackages = packages) }
            }
        }
        viewModelScope.launch {
            val apps = installedAppsSource.loadLaunchableApps()
            _uiState.update { it.copy(apps = apps) }
        }
    }

    // 고치기 시작한 칸의 오류 표시는 함께 지웁니다.
    fun onQuotaChange(text: String) = _uiState.update {
        it.copy(form = it.form.copy(quotaGb = text), errors = it.errors.copy(quotaGb = null))
    }

    fun onCycleStartDayChange(text: String) = _uiState.update {
        it.copy(form = it.form.copy(cycleStartDay = text), errors = it.errors.copy(cycleStartDay = null))
    }

    fun onCarrierRatioChange(text: String) = _uiState.update {
        it.copy(form = it.form.copy(carrierRatioPercent = text), errors = it.errors.copy(carrierRatioPercent = null))
    }

    fun onLastDayReserveChange(text: String) = _uiState.update {
        it.copy(form = it.form.copy(lastDayReserveMb = text), errors = it.errors.copy(lastDayReserveMb = null))
    }

    fun onWarnThresholdChange(percent: Int) = _uiState.update {
        it.copy(form = it.form.copy(warnThresholdPercent = percent))
    }

    /** 입력 칸을 검증해서 모두 통과하면 저장하고, 아니면 칸마다 오류를 표시합니다. */
    fun save() {
        if (!_uiState.value.loaded) return
        viewModelScope.launch {
            when (val result = SettingsFormParser.parse(_uiState.value.form)) {
                is SettingsParseResult.Invalid -> _uiState.update { it.copy(errors = result.errors) }
                is SettingsParseResult.Valid -> {
                    val parsed = result.value
                    settingsRepository.saveBasicSettings(
                        monthlyQuotaBytes = parsed.monthlyQuotaBytes,
                        cycleStartDay = parsed.cycleStartDay,
                        warnThresholdPercent = parsed.warnThresholdPercent,
                        lastDayReserveBytes = parsed.lastDayReserveBytes,
                        carrierRatioPermille = parsed.carrierRatioPermille,
                    )
                    _uiState.update { it.copy(errors = SettingsErrors()) }
                    _messages.emit("설정을 저장했습니다")
                }
            }
        }
    }

    fun setBlockingEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setBlockingEnabled(enabled)
            _uiState.update { it.copy(blockingEnabled = enabled) }
        }
    }

    /** 앱을 차단 제외 목록에 넣거나 뺍니다. 이미 차단 중이면 다음 차단부터 적용됩니다. */
    fun toggleWhitelisted(packageName: String) {
        viewModelScope.launch { settingsRepository.toggleWhitelistedPackage(packageName) }
    }
}
