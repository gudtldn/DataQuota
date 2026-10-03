package dev.gudtldn.dataquota.service

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * 상시 Foreground Service입니다. 잔량에 따라 폴링 주기를 5분/2분/30초로 바꿔가며 감시하는 것이
 * 최종 목표지만(docs/DevelopmentPlan.md 2-3절), 그 시간 기반 동작은 실기기에서 장기간
 * 관찰해야 신뢰할 수 있어 이번 범위에서는 생명주기와 알림만 갖춘 골격으로 둡니다.
 *
 * TODO(실기기 검증 후): 적응형 폴링 루프와 자정 경과 감지(전날 확정, 새 날짜 레코드 생성)를 구현합니다.
 */
@AndroidEntryPoint
class QuotaMonitorService : Service() {

    @Inject
    lateinit var quotaNotifier: QuotaNotifier

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        quotaNotifier.createNotificationChannel()
        val notification = quotaNotifier.buildForegroundNotification("데이터 사용량을 감시하고 있습니다")
        startForeground(QuotaNotifier.NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY
}
