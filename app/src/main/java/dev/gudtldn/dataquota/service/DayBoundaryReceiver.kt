package dev.gudtldn.dataquota.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

/**
 * [DayBoundaryAlarm]이 울리면 감시 루프를 깨웁니다.
 *
 * 알람이 잡아 주는 wakelock은 [onReceive]가 끝나면 풀려서, 그대로 두면 루프가 돌기 전에 기기가 다시 잠들 수 있습니다.
 * 그래서 루프가 한 주기를 마칠 시간만큼 짧은 wakelock을 따로 잡습니다(시간이 지나면 저절로 풀립니다).
 */
class DayBoundaryReceiver : BroadcastReceiver() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface DayBoundaryEntryPoint {
        fun monitorWakeUp(): MonitorWakeUp
        fun dayBoundaryAlarm(): DayBoundaryAlarm
    }

    override fun onReceive(context: Context, intent: Intent) {
        val entryPoint = EntryPointAccessors.fromApplication(context, DayBoundaryEntryPoint::class.java)
        val powerManager = context.getSystemService(PowerManager::class.java)
        powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_LOCK_TAG).acquire(WAKE_LOCK_TIMEOUT_MS)

        entryPoint.monitorWakeUp().request()
        // 다음 날 알람을 겁니다. 감시 서비스가 꺼져 있으면 신호는 버려지지만, 서비스가 다시 뜨면 알람도 다시 겁니다.
        entryPoint.dayBoundaryAlarm().schedule()
    }

    private companion object {
        const val WAKE_LOCK_TAG = "DataQuota:dayBoundary"
        const val WAKE_LOCK_TIMEOUT_MS = 30_000L
    }
}
