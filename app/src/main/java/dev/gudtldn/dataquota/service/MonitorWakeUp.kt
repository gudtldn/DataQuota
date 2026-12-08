package dev.gudtldn.dataquota.service

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 감시 루프를 즉시 깨우는 신호입니다. 차용처럼 설정이 아닌 곳(원장)이 바뀌어서 한도가 달라졌을 때,
 * 다음 주기까지 기다리지 않고 바로 다시 판정하게 하려고 씁니다. 감시 서비스가 꺼져 있으면 신호는 버려집니다.
 *
 * 반대 방향으로, 루프가 한 주기를 마칠 때마다 [tickCompleted]로 그 주기의 번호를 알려서 새로고침한 화면이 결과를 기다릴 수
 * 있게 합니다. 번호는 주기가 시작할 때 매기므로, 새로고침 요청보다 먼저 시작한 주기의 완료를 새 결과로 착각하지 않습니다.
 */
@Singleton
class MonitorWakeUp @Inject constructor() {

    private val _requests = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val requests: Flow<Unit> = _requests

    fun request() {
        _requests.tryEmit(Unit)
    }

    private val startedTicks = AtomicLong(0)

    /** 지금까지 시작한 마지막 주기의 번호입니다. 새로고침은 이보다 큰 번호의 완료를 기다립니다. */
    val latestStartedTick: Long
        get() = startedTicks.get()

    private val _tickCompleted = MutableSharedFlow<Long>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val tickCompleted: Flow<Long> = _tickCompleted

    /** 주기를 시작하면서 부르고, 돌려받은 번호를 [notifyTickCompleted]에 넘깁니다. */
    fun notifyTickStarted(): Long = startedTicks.incrementAndGet()

    fun notifyTickCompleted(tickNumber: Long) {
        _tickCompleted.tryEmit(tickNumber)
    }
}
