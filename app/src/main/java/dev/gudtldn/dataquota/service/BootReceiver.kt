package dev.gudtldn.dataquota.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint

/** 기기 재부팅 후 [QuotaMonitorService]를 자동으로 다시 띄웁니다. */
@AndroidEntryPoint
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            context.startForegroundService(Intent(context, QuotaMonitorService::class.java))
        }
    }
}
