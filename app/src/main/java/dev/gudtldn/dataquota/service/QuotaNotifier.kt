package dev.gudtldn.dataquota.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.gudtldn.dataquota.R
import javax.inject.Inject
import javax.inject.Singleton

/** [QuotaMonitorService]의 상시 알림을 만듭니다. 오늘 사용량/잔량을 상시 알림에 띄워 UX 이득도 겸합니다. */
@Singleton
class QuotaNotifier @Inject constructor(@ApplicationContext private val context: Context) {

    fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "데이터 사용량 모니터링",
            NotificationManager.IMPORTANCE_LOW, // 소리와 진동 없이 상태바에만 표시합니다.
        )
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(channel)
    }

    /** 같은 id로 다시 알려서 상시 알림의 문구만 바꿉니다. 알림 권한이 없으면 시스템이 무시합니다. */
    fun update(contentText: String) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, buildForegroundNotification(contentText))
    }

    fun buildForegroundNotification(contentText: String): Notification =
        Notification.Builder(context, CHANNEL_ID)
            .setContentTitle("데이터 사용량 감시 중")
            .setContentText(contentText)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setOngoing(true)
            .build()

    companion object {
        const val CHANNEL_ID = "quota_monitor"
        const val NOTIFICATION_ID = 1
    }
}
