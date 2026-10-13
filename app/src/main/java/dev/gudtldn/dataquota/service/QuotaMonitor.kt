package dev.gudtldn.dataquota.service

import android.util.Log
import dev.gudtldn.dataquota.data.local.prefs.SettingsRepository
import dev.gudtldn.dataquota.data.system.ConnectivityMonitor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 감시 루프입니다. [MonitorTick]을 반복해서 부르고, 다음 주기까지는 쉽니다.
 *
 * 쉬는 도중에도 셀룰러 연결 상태나 설정이 바뀌거나 [MonitorWakeUp] 신호가 오면 즉시 깨어납니다. Wi-Fi로 바뀌면 바로 차단을 풀고,
 * 셀룰러로 돌아오면 바로 다시 판정해야 하기 때문입니다. 반복 한 번의 내용은 [MonitorTick]이 정하고,
 * 이 클래스는 시간과 깨우기만 다룹니다.
 */
@Singleton
class QuotaMonitor @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val connectivityMonitor: ConnectivityMonitor,
    private val monitorTick: MonitorTick,
    private val monitorWakeUp: MonitorWakeUp,
) {
    /** 코루틴이 취소될 때까지 반복합니다. 주기가 끝날 때마다 [onResult]로 결과를 알립니다. */
    suspend fun run(onResult: suspend (TickResult) -> Unit) = coroutineScope {
        val isCellular = connectivityMonitor.isCellularConnected.stateIn(this, SharingStarted.Eagerly, false)
        val wakeUp = Channel<Unit>(Channel.CONFLATED)
        launch { isCellular.collect { wakeUp.trySend(Unit) } }
        launch { settingsRepository.monitorSettings.collect { wakeUp.trySend(Unit) } }
        launch { monitorWakeUp.requests.collect { wakeUp.trySend(Unit) } }

        // 연결 콜백의 첫 값이 도착할 시간을 줍니다. 그 전에 판정하면 Wi-Fi/셀룰러를 잘못 볼 수 있습니다.
        delay(STARTUP_DELAY_MS)

        while (isActive) {
            wakeUp.tryReceive() // 시작할 때 쌓인 깨우기 신호는 이번 주기에서 처리하므로 비웁니다.
            val result = runTick(isCellular.value)
            result?.let { report(it, onResult) }

            val restMs = (result?.nextDelay ?: FAILURE_RETRY_DELAY).toMillis()
            withTimeoutOrNull(restMs) { wakeUp.receive() }
        }
    }

    private suspend fun runTick(isCellular: Boolean): TickResult? = try {
        val settings = settingsRepository.monitorSettings.first()
        monitorTick.tick(TickInput(Instant.now(), ZoneId.systemDefault(), settings, isCellular))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // 한 번 실패했다고 감시가 멈추면 안 되므로 기록만 남기고 다음 주기에 다시 시도합니다.
        Log.e(TAG, "감시 주기가 실패했습니다", e)
        null
    }

    /** 결과 표시(알림)가 실패해도 차단 판정은 계속돼야 하므로, 실패는 기록만 남기고 루프를 이어 갑니다. */
    private suspend fun report(result: TickResult, onResult: suspend (TickResult) -> Unit) {
        try {
            onResult(result)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "감시 결과를 알리지 못했습니다", e)
        }
    }

    companion object {
        private const val TAG = "QuotaMonitor"
        private const val STARTUP_DELAY_MS = 1_000L
        private val FAILURE_RETRY_DELAY: Duration = Duration.ofMinutes(1)
    }
}
