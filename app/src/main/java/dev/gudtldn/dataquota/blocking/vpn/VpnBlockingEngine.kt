package dev.gudtldn.dataquota.blocking.vpn

import android.content.Context
import android.content.Intent
import android.net.VpnService
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.gudtldn.dataquota.blocking.BlockingEngine
import dev.gudtldn.dataquota.blocking.BlockingState
import dev.gudtldn.dataquota.blocking.EngineId
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

/**
 * [BlockingEngine]의 기본(VPN) 구현. 실제 tun 처리는 [DataQuotaVpnService]가 담당합니다 —
 * `VpnService.Builder`는 VpnService 인스턴스 안에서만 만들 수 있어(내부 클래스), 이 엔진은
 * Intent로 서비스를 시작/중지시키는 얇은 어댑터 역할만 합니다. 상태도 서비스의 companion
 * StateFlow를 그대로 노출합니다(같은 프로세스이므로 별도 IPC 없이 공유 가능).
 */
@Singleton
class VpnBlockingEngine @Inject constructor(
    @ApplicationContext private val context: Context,
) : BlockingEngine {

    override val id: EngineId = EngineId.VPN

    override val state: StateFlow<BlockingState> = DataQuotaVpnService.state

    /** VPN 동의가 이미 끝나 있는지(= 재동의 없이 바로 차단을 걸 수 있는지) 확인합니다. */
    override suspend fun isAvailable(): Boolean = VpnService.prepare(context) == null

    override suspend fun setBlocked(blocked: Boolean): Result<Unit> {
        if (blocked && VpnService.prepare(context) != null) {
            // prepare()가 null이 아니면 아직 동의를 받지 못한 것입니다. 그 Intent는 Activity에서
            // startActivityForResult로 띄워야 해서, 동의는 홈 화면의 권한 안내 카드가 받습니다.
            return Result.failure(
                IllegalStateException("VPN 사용 동의가 필요합니다. VpnService.prepare()가 반환한 Intent를 Activity에서 실행하세요.")
            )
        }
        return try {
            val action = if (blocked) DataQuotaVpnService.ACTION_START else DataQuotaVpnService.ACTION_STOP
            val intent = Intent(context, DataQuotaVpnService::class.java).setAction(action)
            if (blocked) {
                awaitBlockingStarted(state) { context.startService(intent) }
            } else {
                context.startService(intent)
                Result.success(Unit)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    companion object {
        /** 터널 수립은 설정 읽기와 `establish()` 정도라 보통 1초 안에 끝납니다. */
        private const val START_TIMEOUT_MS = 5_000L

        /**
         * [start]로 차단을 요청한 뒤, 터널이 실제로 열릴 때까지 기다려 결과를 돌려줍니다.
         *
         * 서비스 시작 요청은 비동기라서 요청이 접수됐다고 차단이 걸린 것은 아닙니다. 상태가 차단 중으로 바뀌면 성공,
         * 오류와 함께 바뀌거나 시간 안에 바뀌지 않으면 실패입니다. 같은 오류가 반복되면 상태 값이 그대로라 새 값이
         * 오지 않는데, 이 경우도 시간 초과로 실패 처리됩니다.
         */
        internal suspend fun awaitBlockingStarted(
            state: StateFlow<BlockingState>,
            timeoutMs: Long = START_TIMEOUT_MS,
            start: () -> Unit,
        ): Result<Unit> = coroutineScope {
            // 요청을 보내기 전에 구독을 시작해야, 아주 빨리 끝난 상태 변화도 놓치지 않습니다.
            val next = async(start = CoroutineStart.UNDISPATCHED) { state.drop(1).first() }
            start()
            val changed = withTimeoutOrNull(timeoutMs) { next.await() }
            next.cancel()
            val current = changed ?: state.value
            if (current.isBlocking) {
                Result.success(Unit)
            } else {
                Result.failure(IllegalStateException(current.lastError ?: "VPN 터널을 열지 못했습니다"))
            }
        }
    }
}
