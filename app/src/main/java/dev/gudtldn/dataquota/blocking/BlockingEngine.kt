package dev.gudtldn.dataquota.blocking

import kotlinx.coroutines.flow.StateFlow

/** 어떤 수단으로 데이터를 차단하는지 식별합니다. */
enum class EngineId { VPN, SHIZUKU, NOOP }

data class BlockingState(
    val engineId: EngineId,
    val isBlocking: Boolean,
    val lastError: String? = null,
)

/**
 * 데이터 차단 수단을 추상화한 인터페이스입니다. 기본 구현은 [dev.gudtldn.dataquota.blocking.vpn.VpnBlockingEngine]
 * (VpnService로 모든 트래픽을 드롭). 일반 앱은 모바일 데이터 스위치를 직접 제어할 수 없어 이 우회가 필요합니다
 * (자세한 근거는 docs/DevelopmentPlan.md 참고).
 */
interface BlockingEngine {
    val id: EngineId
    suspend fun isAvailable(): Boolean
    suspend fun setBlocked(blocked: Boolean): Result<Unit>
    val state: StateFlow<BlockingState>
}
