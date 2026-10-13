package dev.gudtldn.dataquota.service

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * 상시 Foreground Service입니다. 서비스가 살아 있는 동안 [QuotaMonitor] 루프를 돌리고,
 * 매 주기의 결과를 상시 알림 문구로 보여 줍니다.
 *
 * 폴링 주기(5분/2분/30초), 자정 확정, 차단 제어는 모두 [MonitorTick]과 [QuotaMonitor]가 정합니다.
 * 이 서비스는 프로세스를 포그라운드로 유지하고 루프의 수명을 서비스 수명에 맞추는 일만 합니다.
 */
@AndroidEntryPoint
class QuotaMonitorService : Service() {

    @Inject
    lateinit var quotaNotifier: QuotaNotifier

    @Inject
    lateinit var quotaMonitor: QuotaMonitor

    @Inject
    lateinit var quotaAlertTracker: QuotaAlertTracker

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var monitorJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        quotaNotifier.createNotificationChannels()
        val notification = quotaNotifier.buildForegroundNotification("데이터 사용량을 감시하고 있습니다")
        startForeground(QuotaNotifier.NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // 시작 요청이 여러 번 와도 루프는 하나만 돌립니다.
        if (monitorJob?.isActive != true) {
            monitorJob = serviceScope.launch {
                quotaMonitor.run { result ->
                    quotaNotifier.update(StatusText.of(result))
                    quotaAlertTracker.onTick(result)
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }
}
