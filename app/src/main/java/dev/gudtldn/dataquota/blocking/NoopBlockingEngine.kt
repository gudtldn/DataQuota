package dev.gudtldn.dataquota.blocking

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 아무것도 하지 않는 차단 엔진입니다. 테스트나 "차단 없이 경고만" 모드의 폴백으로 씁니다.
 */
@Singleton
class NoopBlockingEngine @Inject constructor() : BlockingEngine {

    override val id: EngineId = EngineId.NOOP

    private val _state = MutableStateFlow(BlockingState(engineId = EngineId.NOOP, isBlocking = false))
    override val state: StateFlow<BlockingState> = _state.asStateFlow()

    override suspend fun isAvailable(): Boolean = true

    override suspend fun setBlocked(blocked: Boolean): Result<Unit> {
        _state.value = BlockingState(engineId = EngineId.NOOP, isBlocking = blocked)
        return Result.success(Unit)
    }
}
