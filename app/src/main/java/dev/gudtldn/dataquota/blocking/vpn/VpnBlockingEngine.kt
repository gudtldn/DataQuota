package dev.gudtldn.dataquota.blocking.vpn

import android.content.Context
import android.content.Intent
import android.net.VpnService
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.gudtldn.dataquota.blocking.BlockingEngine
import dev.gudtldn.dataquota.blocking.BlockingState
import dev.gudtldn.dataquota.blocking.EngineId
import kotlinx.coroutines.flow.StateFlow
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
            // startActivityForResult로 띄워야 하는데, 이 엔진은 Context만 들고 있어 여기서
            // 직접 처리할 수 없습니다 — Phase 4 UI가 담당할 몫입니다(이번 범위 밖).
            return Result.failure(
                IllegalStateException("VPN 사용 동의가 필요합니다. VpnService.prepare()가 반환한 Intent를 Activity에서 실행하세요.")
            )
        }
        return try {
            val action = if (blocked) DataQuotaVpnService.ACTION_START else DataQuotaVpnService.ACTION_STOP
            context.startService(Intent(context, DataQuotaVpnService::class.java).setAction(action))
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
