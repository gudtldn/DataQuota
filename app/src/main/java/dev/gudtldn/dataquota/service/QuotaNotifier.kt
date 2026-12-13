package dev.gudtldn.dataquota.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.annotation.DrawableRes
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.gudtldn.dataquota.MainActivity
import dev.gudtldn.dataquota.R
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 앱의 알림을 만듭니다. 채널은 세 개입니다.
 * - 상시 알림: [QuotaMonitorService]를 포그라운드로 유지하면서 오늘 사용량을 조용히 보여 줍니다.
 * - 경고·차단 알림: 사용자가 바로 알아야 하는 변화라서 소리가 나는 별도 채널로 보냅니다.
 * - 차단 풀림 경고: 다른 VPN 앱 때문에 차단이 풀렸을 때 화면 위로 띄워서 다시 허용하게 합니다.
 *
 * 채널을 나눠야 사용자가 시스템 설정에서 상시 알림은 숨기고 경고만 받는 식으로 따로 조절할 수 있습니다.
 */
@Singleton
class QuotaNotifier @Inject constructor(@ApplicationContext private val context: Context) {

    private val manager: NotificationManager
        get() = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    fun createNotificationChannels() {
        val monitorChannel = NotificationChannel(
            CHANNEL_ID,
            "데이터 사용량 모니터링",
            NotificationManager.IMPORTANCE_LOW, // 소리와 진동 없이 상태바에만 표시합니다.
        ).apply {
            // 항상 떠 있는 알림이라 앱 아이콘 배지가 늘 붙어 정보가 되지 않으므로 끕니다.
            // 채널 설정은 처음 만들 때 고정되므로 이미 설치된 기기에는 재설치 전까지 반영되지 않습니다.
            setShowBadge(false)
        }
        val alertChannel = NotificationChannel(
            ALERT_CHANNEL_ID,
            "경고와 차단 알림",
            NotificationManager.IMPORTANCE_DEFAULT, // 소리로 알리되 화면 위로 튀어나오지는 않습니다.
        ).apply {
            description = "오늘 한도의 경고 비율에 도달하거나 차단이 시작되고 풀릴 때 알립니다."
        }
        val bypassChannel = NotificationChannel(
            BYPASS_CHANNEL_ID,
            "차단 풀림 경고",
            NotificationManager.IMPORTANCE_HIGH, // 차단이 몰래 풀린 상태라 화면 위로 띄워서 바로 알립니다.
        ).apply {
            description = "다른 VPN 앱 때문에 한도를 넘었는데도 차단하지 못할 때 알립니다."
        }
        manager.createNotificationChannels(listOf(monitorChannel, alertChannel, bypassChannel))
    }

    /**
     * 같은 id로 다시 알려서 상시 알림의 문구와 상태 표시줄 아이콘을 바꿉니다. [iconRes]는 [StatusIcon]이 오늘
     * 사용량에 맞춰 고른 아이콘입니다. 알림 권한이 없으면 시스템이 무시합니다.
     */
    fun update(contentText: String, @DrawableRes iconRes: Int = R.drawable.ic_stat_dataquota) {
        manager.notify(NOTIFICATION_ID, buildForegroundNotification(contentText, iconRes))
    }

    fun buildForegroundNotification(
        contentText: String,
        @DrawableRes iconRes: Int = R.drawable.ic_stat_dataquota,
    ): Notification =
        Notification.Builder(context, CHANNEL_ID)
            .setContentTitle("데이터 사용량 감시 중")
            .setContentText(contentText)
            .setSmallIcon(iconRes)
            // 아이콘이 바뀔 때마다 알림이 다시 울리거나 깜빡이지 않게 합니다.
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent())
            .setOngoing(true)
            .build()

    /**
     * 경고·차단 알림을 띄웁니다. 차단 시작과 해제는 같은 id를 써서, 풀린 뒤에 "차단했습니다" 알림이 남아 있지 않게
     * 해제 알림으로 바꿔 씁니다. 알림 권한이 없으면 시스템이 무시합니다.
     */
    fun showAlert(alert: QuotaAlert) {
        val isBypass = alert.kind == AlertKind.BLOCK_BYPASSED
        val notification = Notification.Builder(context, if (isBypass) BYPASS_CHANNEL_ID else ALERT_CHANNEL_ID)
            .setContentTitle(alert.title)
            .setContentText(alert.text)
            .setStyle(Notification.BigTextStyle().bigText(alert.text))
            .setSmallIcon(R.drawable.ic_stat_dataquota)
            .setContentIntent(if (isBypass) openAppIntent(requestVpnConsent = true) else openAppIntent())
            .setAutoCancel(true)
            .build()
        manager.notify(alertNotificationId(alert.kind), notification)
    }

    /**
     * 앱을 엽니다. [requestVpnConsent]이면 열자마자 VPN 허용 창을 띄우게 합니다. 두 경우가 서로 덮어쓰지 않도록
     * PendingIntent의 요청 코드를 나눕니다.
     */
    private fun openAppIntent(requestVpnConsent: Boolean = false): PendingIntent = PendingIntent.getActivity(
        context,
        if (requestVpnConsent) REQUEST_CODE_VPN_CONSENT else REQUEST_CODE_OPEN_APP,
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(MainActivity.EXTRA_REQUEST_VPN_CONSENT, requestVpnConsent),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun alertNotificationId(kind: AlertKind): Int = when (kind) {
        AlertKind.WARNING -> WARNING_NOTIFICATION_ID
        AlertKind.BLOCK_STARTED, AlertKind.BLOCK_ENDED, AlertKind.BLOCK_BYPASSED -> BLOCK_NOTIFICATION_ID
    }

    companion object {
        const val CHANNEL_ID = "quota_monitor"
        const val ALERT_CHANNEL_ID = "quota_alerts"
        const val BYPASS_CHANNEL_ID = "block_bypassed"
        private const val REQUEST_CODE_OPEN_APP = 0
        private const val REQUEST_CODE_VPN_CONSENT = 1
        const val NOTIFICATION_ID = 1
        private const val WARNING_NOTIFICATION_ID = 2
        private const val BLOCK_NOTIFICATION_ID = 3
    }
}
