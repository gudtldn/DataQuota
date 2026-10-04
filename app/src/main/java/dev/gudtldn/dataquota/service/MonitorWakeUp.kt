package dev.gudtldn.dataquota.service

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 감시 루프를 즉시 깨우는 신호입니다. 차용처럼 설정이 아닌 곳(원장)이 바뀌어서 한도가 달라졌을 때,
 * 다음 주기까지 기다리지 않고 바로 다시 판정하게 하려고 씁니다. 감시 서비스가 꺼져 있으면 신호는 버려집니다.
 */
@Singleton
class MonitorWakeUp @Inject constructor() {

    private val _requests = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val requests: Flow<Unit> = _requests

    fun request() {
        _requests.tryEmit(Unit)
    }
}
