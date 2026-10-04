package dev.gudtldn.dataquota.data.system

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 알림이 실제로 표시될 수 있는 상태인지 확인합니다. Android 13 이상의 `POST_NOTIFICATIONS` 거부뿐 아니라
 * 사용자가 설정에서 이 앱의 알림을 끈 경우도 함께 걸러 냅니다.
 */
@Singleton
class NotificationPermissionChecker @Inject constructor(@ApplicationContext private val context: Context) {

    fun areNotificationsEnabled(): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled()

    /** 이 앱의 알림 설정 화면으로 보냅니다. 권한 요청 창이 더 이상 뜨지 않을 때의 대안입니다. */
    fun buildNotificationSettingsIntent(): Intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
}
