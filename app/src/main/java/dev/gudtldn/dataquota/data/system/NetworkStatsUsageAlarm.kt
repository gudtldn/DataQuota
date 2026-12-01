package dev.gudtldn.dataquota.data.system

import android.app.usage.NetworkStatsManager
import android.content.Context
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.gudtldn.dataquota.domain.repository.UsageAlarm
import javax.inject.Inject
import javax.inject.Singleton

/**
 * [NetworkStatsManager.registerUsageCallback]으로 셀룰러 사용량 알람을 겁니다.
 *
 * 시스템은 등록한 뒤부터 쓴 양을 기준값과 비교하고, 넘으면 기준을 새로 잡아 같은 양마다 다시 알립니다(AOSP NetworkStatsObservers).
 * 그래서 감시 루프가 매 주기 "오늘 남은 양"으로 다시 걸면, 남은 양을 다 쓰는 시점에 루프가 깨어납니다.
 * 시스템이 기준값을 최소 약 2MB로 올리므로 그보다 작은 잔량은 주기적인 확인이 잡습니다.
 */
@Singleton
class NetworkStatsUsageAlarm @Inject constructor(
    @ApplicationContext private val context: Context,
) : UsageAlarm {

    private val networkStatsManager: NetworkStatsManager
        get() = context.getSystemService(Context.NETWORK_STATS_SERVICE) as NetworkStatsManager

    /** 콜백은 메인 스레드에서 받습니다. 하는 일은 감시 루프를 깨우는 신호 하나뿐이라 가볍습니다. */
    private val handler = Handler(Looper.getMainLooper())

    private var registered: NetworkStatsManager.UsageCallback? = null

    @Synchronized
    override fun arm(thresholdBytes: Long, onReached: () -> Unit) {
        unregisterCurrent()
        val callback = object : NetworkStatsManager.UsageCallback() {
            override fun onThresholdReached(networkType: Int, subscriberId: String?) = onReached()
        }
        try {
            // Android 11+에서는 subscriberId로 null만 허용합니다(모든 SIM 합산). NetworkStatsDataSource와 같은 범위입니다.
            networkStatsManager.registerUsageCallback(NetworkCapabilities.TRANSPORT_CELLULAR, null, thresholdBytes, callback, handler)
            registered = callback
        } catch (e: RuntimeException) {
            // 권한이 없거나 시스템 서비스가 거부해도 주기적인 확인이 남아 있으므로 기록만 남깁니다.
            Log.w(TAG, "사용량 알람을 걸지 못했습니다", e)
        }
    }

    @Synchronized
    override fun disarm() = unregisterCurrent()

    private fun unregisterCurrent() {
        val callback = registered ?: return
        registered = null
        try {
            networkStatsManager.unregisterUsageCallback(callback)
        } catch (e: RuntimeException) {
            Log.w(TAG, "사용량 알람을 풀지 못했습니다", e)
        }
    }

    private companion object {
        const val TAG = "NetworkStatsUsageAlarm"
    }
}
