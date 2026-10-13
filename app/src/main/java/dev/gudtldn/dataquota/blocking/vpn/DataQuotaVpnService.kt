package dev.gudtldn.dataquota.blocking.vpn

import android.content.Intent
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.ParcelFileDescriptor
import dagger.hilt.android.AndroidEntryPoint
import dev.gudtldn.dataquota.blocking.BlockingState
import dev.gudtldn.dataquota.blocking.EngineId
import dev.gudtldn.dataquota.data.local.prefs.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.FileInputStream
import java.io.IOException
import javax.inject.Inject

/**
 * 모든 트래픽을 tun 인터페이스로 유인한 뒤 그냥 버리는 "전체 드롭" VpnService입니다.
 *
 * 일반 앱은 모바일 데이터 스위치를 직접 끌 수 없어 이 우회가 필요합니다(docs/DevelopmentPlan.md 2-2절).
 * 별도 포워딩 로직이 없습니다 — tun fd에서 읽은 패킷을 어디에도 전달하지 않고 폐기하는 것 자체가
 * "차단"의 구현입니다. 화이트리스트 앱은 [android.net.VpnService.Builder.addDisallowedApplication]로
 * 터널 밖으로 우회시킵니다.
 */
@AndroidEntryPoint
class DataQuotaVpnService : VpnService() {

    @Inject
    lateinit var settingsRepository: SettingsRepository

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * 시작/중지 요청을 들어온 순서대로 하나씩 처리하는 줄입니다.
     *
     * 시작은 설정을 읽느라 잠시 멈추는데, 그 사이에 중지가 먼저 끝나면 중지 뒤에 터널이 열려 차단이 풀리지 않습니다.
     * 요청을 한 코루틴이 차례로 처리하게 해서 이 순서 뒤집힘을 막습니다.
     */
    private val commands = Channel<Command>(Channel.UNLIMITED)

    private val tunLock = Any()
    private var tunInterface: ParcelFileDescriptor? = null
    private var drainJob: Job? = null

    private data class Command(val action: String, val startId: Int)

    override fun onCreate() {
        super.onCreate()
        serviceScope.launch {
            for (command in commands) {
                when (command.action) {
                    ACTION_START -> startBlocking(command.startId)
                    ACTION_STOP -> {
                        closeTunnel()
                        // 뒤에 더 새로운 시작 요청이 와 있으면 서비스를 멈추지 않습니다.
                        stopSelfResult(command.startId)
                    }
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        intent?.action?.let { commands.trySend(Command(it, startId)) }
        return START_STICKY
    }

    private suspend fun startBlocking(startId: Int) {
        if (synchronized(tunLock) { tunInterface != null }) return // 이미 실행 중입니다.

        try {
            val whitelist = settingsRepository.whitelistedPackages.first()
            val builder = Builder()
                .addAddress("10.215.173.1", 32)
                .addAddress("fd00::1", 128)
                .addRoute("0.0.0.0", 0)
                .addRoute("::", 0)
                .setBlocking(true)
                .setSession("DataQuota")

            whitelist.forEach { packageName ->
                try {
                    builder.addDisallowedApplication(packageName)
                } catch (_: PackageManager.NameNotFoundException) {
                    // 삭제된 앱이면 조용히 무시합니다.
                }
            }

            val established = builder.establish()
            if (established == null) {
                // VpnService.prepare()로 사용자 동의를 아직 받지 못한 경우 establish()가 null을 반환합니다.
                _state.value = BlockingState(EngineId.VPN, isBlocking = false, lastError = "VPN 동의가 필요합니다")
                stopSelfResult(startId)
                return
            }
            val job = currentCoroutineContext()[Job]
            val opened = synchronized(tunLock) {
                // 터널을 여는 사이에 onDestroy()가 범위를 취소했다면 열린 터널이 남지 않게 바로 닫습니다.
                // 같은 잠금 안에서 확인해야 onDestroy()의 closeTunnel()과 순서가 엇갈려도 터널이 새지 않습니다.
                if (job?.isActive == false) {
                    established.close()
                    false
                } else {
                    tunInterface = established
                    drainJob = serviceScope.launch { drainPackets(established) }
                    true
                }
            }
            if (opened) _state.value = BlockingState(EngineId.VPN, isBlocking = true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.value = BlockingState(EngineId.VPN, isBlocking = false, lastError = e.message)
            stopSelfResult(startId)
        }
    }

    /** tun fd에서 패킷을 읽어 그대로 버립니다. 실제 차단 효과는 이 루프 자체에서 나옵니다. */
    private fun drainPackets(pfd: ParcelFileDescriptor) {
        val buffer = ByteArray(32_767)
        FileInputStream(pfd.fileDescriptor).use { input ->
            try {
                while (true) {
                    if (input.read(buffer) < 0) break
                }
            } catch (_: IOException) {
                // closeTunnel()이 pfd.close()를 호출하면 이 스레드의 read()가 예외로 풀려납니다.
                // (코루틴 취소는 협조적이라 블로킹 read() 자체를 끊지 못하므로, fd 닫기가 실제 탈출 경로입니다.)
            }
        }
    }

    private fun closeTunnel() {
        synchronized(tunLock) {
            drainJob?.cancel()
            drainJob = null
            tunInterface?.close()
            tunInterface = null
        }
        _state.value = BlockingState(EngineId.VPN, isBlocking = false)
    }

    /** 사용자가 시스템 설정에서 직접 VPN을 끈 경우 시스템이 호출합니다. */
    override fun onRevoke() {
        closeTunnel()
        stopSelf()
        super.onRevoke()
    }

    override fun onDestroy() {
        // 처리 중인 시작 요청을 먼저 취소해야 닫은 뒤에 터널이 다시 열리지 않습니다.
        serviceScope.cancel()
        closeTunnel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "dev.gudtldn.dataquota.action.VPN_START"
        const val ACTION_STOP = "dev.gudtldn.dataquota.action.VPN_STOP"

        private val _state = MutableStateFlow(BlockingState(EngineId.VPN, isBlocking = false))
        val state: StateFlow<BlockingState> = _state.asStateFlow()
    }
}
