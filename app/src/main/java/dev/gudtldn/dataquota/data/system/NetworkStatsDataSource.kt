package dev.gudtldn.dataquota.data.system

import android.app.usage.NetworkStatsManager
import android.content.Context
import android.net.NetworkCapabilities
import android.os.RemoteException
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.gudtldn.dataquota.domain.repository.CellularUsageSource
import javax.inject.Inject
import javax.inject.Singleton

/**
 * NetworkStatsManager로 "청구 주기 시작 ~ 현재"의 셀룰러 누적 바이트를 조회합니다.
 *
 * 반드시 긴 구간(주기 시작부터)만 질의합니다 — NetworkStatsManager는 내부적으로 약 2시간 단위
 * 버킷에 사용량을 기록하고, 조회 구간이 버킷 경계와 어긋나면 비례 배분으로 보간한 근사값을
 * 반환합니다. 짧은 구간(예: "오늘 자정~현재")을 직접 물어보면 이 보간 오차가 두드러집니다.
 * 일별 사용량은 이 누적값을 폴링 시점마다 Room에 스냅샷으로 쌓아 차분(오늘 스냅샷 − 어제 스냅샷)으로
 * 유도합니다 — 그 차분 로직은 UsageRepositoryImpl의 책임이고, 이 클래스는 순수 조회만 담당합니다.
 */
@Singleton
class NetworkStatsDataSource @Inject constructor(
    @ApplicationContext private val context: Context,
) : CellularUsageSource {

    private val networkStatsManager: NetworkStatsManager
        get() = context.getSystemService(Context.NETWORK_STATS_SERVICE) as NetworkStatsManager

    /**
     * [cycleStartMs]부터 [nowMs]까지의 셀룰러 누적 송수신 바이트 합을 구합니다.
     * `PACKAGE_USAGE_STATS` 권한이 없으면 [SecurityException]이 발생하므로 null로 감싸 반환합니다.
     */
    override fun queryCumulativeCellularBytes(cycleStartMs: Long, nowMs: Long): Long? {
        return try {
            val bucket = networkStatsManager.querySummaryForDevice(
                NetworkCapabilities.TRANSPORT_CELLULAR,
                null, // Android 11+에서는 subscriberId로 null만 허용합니다(모든 SIM 합산).
                cycleStartMs,
                nowMs,
            )
            bucket.rxBytes + bucket.txBytes
        } catch (_: SecurityException) {
            null
        } catch (_: RemoteException) {
            null
        }
    }
}
