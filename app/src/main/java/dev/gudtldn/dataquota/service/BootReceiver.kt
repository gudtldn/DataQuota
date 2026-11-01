package dev.gudtldn.dataquota.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint

/**
 * 기기 재부팅 후, 그리고 앱 업데이트 후 [QuotaMonitorService]를 자동으로 다시 띄웁니다.
 * 업데이트하면 프로세스가 종료되면서 감시와 VPN 차단이 함께 꺼지는데, 앱을 열기 전까지 그대로 두면 차단이 풀린 채로 남습니다.
 * 두 브로드캐스트 모두 백그라운드에서 포그라운드 서비스를 시작할 수 있는 예외에 해당합니다.
 */
@AndroidEntryPoint
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            context.startForegroundService(Intent(context, QuotaMonitorService::class.java))
        }
    }
}
