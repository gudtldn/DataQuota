package dev.gudtldn.dataquota.data.local.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.gudtldn.dataquota.domain.model.CarrierBasis
import dev.gudtldn.dataquota.domain.model.MonitorSettings
import dev.gudtldn.dataquota.domain.model.UserSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/**
 * docs/DevelopmentPlan.md 3절 "DataStore(Preferences) 설정 항목"에 정의된 값들을 저장하고 내보냅니다.
 * 각 키에 합리적인 기본값을 둬서, 앱을 처음 실행해도(아직 설정 화면을 거치지 않아도) 나머지 로직이
 * null 처리 없이 동작하도록 했습니다.
 */
@Singleton
class SettingsRepository @Inject constructor(@ApplicationContext private val context: Context) {

    private object Keys {
        val MONTHLY_QUOTA_BYTES = longPreferencesKey("monthly_quota_bytes")
        val CYCLE_START_DAY = intPreferencesKey("cycle_start_day")
        val BLOCKING_ENABLED = booleanPreferencesKey("blocking_enabled")
        val WHITELISTED_PACKAGES = stringSetPreferencesKey("whitelisted_packages")
        val WARN_THRESHOLD_PERCENT = intPreferencesKey("warn_threshold_percent")
        val CARRIER_RATIO_PERMILLE = intPreferencesKey("carrier_ratio_permille")
        /** 예전 MB 보정값입니다. 비율로 바뀌면서 쓰지 않으므로, 설정을 저장할 때 지웁니다. */
        val LEGACY_MANUAL_OFFSET_BYTES = longPreferencesKey("manual_offset_bytes")
        val GRACE_UNBLOCK_UNTIL_MS = longPreferencesKey("grace_unblock_until_ms")
        val ACTIVE_ENGINE_ID = stringPreferencesKey("active_engine_id")
        val LAST_WARNED_EPOCH_DAY = longPreferencesKey("last_warned_epoch_day")
        val LAST_DAY_RESERVE_BYTES = longPreferencesKey("last_day_reserve_bytes")
    }

    val monthlyQuotaBytes: Flow<Long> =
        context.dataStore.data.map { it[Keys.MONTHLY_QUOTA_BYTES] ?: DEFAULT_MONTHLY_QUOTA_BYTES }

    val cycleStartDay: Flow<Int> =
        context.dataStore.data.map { it[Keys.CYCLE_START_DAY] ?: 1 }

    val blockingEnabled: Flow<Boolean> =
        context.dataStore.data.map { it[Keys.BLOCKING_ENABLED] ?: true }

    val whitelistedPackages: Flow<Set<String>> =
        context.dataStore.data.map { it[Keys.WHITELISTED_PACKAGES] ?: emptySet() }

    val warnThresholdPercent: Flow<Int> =
        context.dataStore.data.map { it[Keys.WARN_THRESHOLD_PERCENT] ?: 80 }

    val graceUnblockUntilMs: Flow<Long> =
        context.dataStore.data.map { it[Keys.GRACE_UNBLOCK_UNTIL_MS] ?: 0L }

    val activeEngineId: Flow<String> =
        context.dataStore.data.map { it[Keys.ACTIVE_ENGINE_ID] ?: "VPN" }

    /** 설정 화면이 필요로 하는 값 전체를 한 번에 읽습니다. */
    val userSettings: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        UserSettings(
            monthlyQuotaBytes = prefs[Keys.MONTHLY_QUOTA_BYTES] ?: DEFAULT_MONTHLY_QUOTA_BYTES,
            cycleStartDay = prefs[Keys.CYCLE_START_DAY] ?: 1,
            blockingEnabled = prefs[Keys.BLOCKING_ENABLED] ?: true,
            whitelistedPackages = prefs[Keys.WHITELISTED_PACKAGES] ?: emptySet(),
            warnThresholdPercent = prefs[Keys.WARN_THRESHOLD_PERCENT] ?: 80,
            lastDayReserveBytes = prefs[Keys.LAST_DAY_RESERVE_BYTES] ?: DEFAULT_LAST_DAY_RESERVE_BYTES,
            carrierRatioPermille = prefs[Keys.CARRIER_RATIO_PERMILLE] ?: CarrierBasis.DEFAULT_PERMILLE,
        )
    }

    /** 감시 루프가 필요로 하는 설정을 한 번에 읽습니다. 값이 바뀔 때만 새로 내보냅니다. */
    val monitorSettings: Flow<MonitorSettings> = context.dataStore.data.map { prefs ->
        MonitorSettings(
            monthlyQuotaBytes = prefs[Keys.MONTHLY_QUOTA_BYTES] ?: DEFAULT_MONTHLY_QUOTA_BYTES,
            cycleStartDay = prefs[Keys.CYCLE_START_DAY] ?: 1,
            blockingEnabled = prefs[Keys.BLOCKING_ENABLED] ?: true,
            graceUnblockUntilMs = prefs[Keys.GRACE_UNBLOCK_UNTIL_MS] ?: 0L,
            lastDayReserveBytes = prefs[Keys.LAST_DAY_RESERVE_BYTES] ?: DEFAULT_LAST_DAY_RESERVE_BYTES,
            carrierRatioPermille = prefs[Keys.CARRIER_RATIO_PERMILLE] ?: CarrierBasis.DEFAULT_PERMILLE,
        )
    }.distinctUntilChanged()

    /** 설정 화면의 "저장"에서 입력 칸의 값을 한 번에 씁니다. 한 번의 쓰기라서 감시 루프가 한 번만 깨어납니다. */
    suspend fun saveBasicSettings(
        monthlyQuotaBytes: Long,
        cycleStartDay: Int,
        warnThresholdPercent: Int,
        lastDayReserveBytes: Long,
        carrierRatioPermille: Int,
    ) {
        require(cycleStartDay in 1..28) { "cycleStartDay must be 1..28, got $cycleStartDay" }
        require(lastDayReserveBytes >= 0) { "lastDayReserveBytes must be >= 0, got $lastDayReserveBytes" }
        require(carrierRatioPermille in CarrierBasis.MIN_PERMILLE..CarrierBasis.MAX_PERMILLE) {
            "carrierRatioPermille must be ${CarrierBasis.MIN_PERMILLE}..${CarrierBasis.MAX_PERMILLE}, got $carrierRatioPermille"
        }
        context.dataStore.edit {
            it[Keys.MONTHLY_QUOTA_BYTES] = monthlyQuotaBytes
            it[Keys.CYCLE_START_DAY] = cycleStartDay
            it[Keys.WARN_THRESHOLD_PERCENT] = warnThresholdPercent
            it[Keys.LAST_DAY_RESERVE_BYTES] = lastDayReserveBytes
            it[Keys.CARRIER_RATIO_PERMILLE] = carrierRatioPermille
            it.remove(Keys.LEGACY_MANUAL_OFFSET_BYTES)
        }
    }

    suspend fun setBlockingEnabled(value: Boolean) = context.dataStore.edit { it[Keys.BLOCKING_ENABLED] = value }

    /**
     * 차단 제외 목록에 앱을 넣거나 뺍니다. 읽기와 쓰기를 한 번의 `edit` 안에서 해서, 빠르게 연달아 바꿔도
     * 앞선 변경이 덮어써지지 않습니다.
     */
    suspend fun toggleWhitelistedPackage(packageName: String) = context.dataStore.edit {
        val current = it[Keys.WHITELISTED_PACKAGES] ?: emptySet()
        it[Keys.WHITELISTED_PACKAGES] = if (packageName in current) current - packageName else current + packageName
    }

    suspend fun setGraceUnblockUntilMs(value: Long) = context.dataStore.edit { it[Keys.GRACE_UNBLOCK_UNTIL_MS] = value }
    suspend fun setActiveEngineId(value: String) = context.dataStore.edit { it[Keys.ACTIVE_ENGINE_ID] = value }

    /**
     * 경고 알림을 마지막으로 보낸 날입니다. 사용자 설정은 아니지만, 프로세스가 다시 떠도 같은 날 경고를 반복하지 않으려고
     * 앱의 작은 상태 값을 함께 보관하는 이 저장소에 둡니다.
     */
    val lastWarnedDate: Flow<LocalDate?> =
        context.dataStore.data.map { prefs -> prefs[Keys.LAST_WARNED_EPOCH_DAY]?.let(LocalDate::ofEpochDay) }

    suspend fun setLastWarnedDate(value: LocalDate) =
        context.dataStore.edit { it[Keys.LAST_WARNED_EPOCH_DAY] = value.toEpochDay() }

    companion object {
        const val DEFAULT_MONTHLY_QUOTA_BYTES = 2_400_000_000L // 2.4GB, 계획서의 예시값입니다.

        /** 100MB입니다. 30초 확인 간격과 측정 지연 사이에 셀 수 있는 양을 넉넉히 잡았습니다. */
        const val DEFAULT_LAST_DAY_RESERVE_BYTES = 100_000_000L
    }
}
