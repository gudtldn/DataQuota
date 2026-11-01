package dev.gudtldn.dataquota.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 하루가 끝나기 1초 전에 감시 루프를 깨우는 알람입니다.
 *
 * 감시 루프의 대기는 코루틴 `delay`라서 기기가 잠들면 함께 멈춥니다(포그라운드 서비스는 프로세스만 살려 둡니다).
 * 화면을 끈 채 자정을 넘기면 그날의 마지막 스냅샷이 늦게 찍혀 사용량이 다음 날로 넘어가므로, 이 시각만은
 * Doze 중에도 울리는 정확한 알람으로 깨웁니다. 하루 한 번이라 Doze의 알람 빈도 제한에 걸리지 않습니다.
 */
@Singleton
class DayBoundaryAlarm @Inject constructor(@ApplicationContext private val context: Context) {

    private val alarmManager: AlarmManager
        get() = context.getSystemService(AlarmManager::class.java)

    /** 다음 "하루가 끝나기 1초 전"에 알람을 겁니다. 같은 PendingIntent를 쓰므로 여러 번 불러도 알람은 하나입니다. */
    fun schedule(now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()) {
        val triggerAtMs = nextTriggerAt(now, zone).toEpochMilli()
        val pendingIntent = pendingIntent()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pendingIntent)
        } else {
            // 정확한 알람 권한을 사용자가 거둔 경우입니다. 몇 분 늦을 수 있지만 Doze 중에도 울립니다.
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pendingIntent)
        }
    }

    fun cancel() {
        alarmManager.cancel(pendingIntent())
    }

    private fun pendingIntent(): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, DayBoundaryReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        /** [now] 이후 처음 오는 "하루가 끝나기 1초 전" 시각입니다. 그 1초 안이면 다음 날 것을 돌려줍니다. */
        fun nextTriggerAt(now: Instant, zone: ZoneId): Instant {
            val today = now.atZone(zone).toLocalDate()
            val todayTrigger = today.plusDays(1).atStartOfDay(zone).toInstant().minusSeconds(1)
            return if (now.isBefore(todayTrigger)) {
                todayTrigger
            } else {
                today.plusDays(2).atStartOfDay(zone).toInstant().minusSeconds(1)
            }
        }
    }
}
