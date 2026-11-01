package dev.gudtldn.dataquota.blocking.vpn

import dev.gudtldn.dataquota.blocking.BlockingState
import dev.gudtldn.dataquota.blocking.EngineId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VpnBlockingEngineTest {

    private val state = MutableStateFlow(BlockingState(EngineId.VPN, isBlocking = false))

    @Test
    fun succeedsOnlyWhenTunnelIsActuallyUp() = runBlocking {
        val result = VpnBlockingEngine.awaitBlockingStarted(state) {
            state.value = BlockingState(EngineId.VPN, isBlocking = true)
        }

        assertTrue(result.isSuccess)
    }

    @Test
    fun failsWithServiceErrorWhenTunnelCannotBeEstablished() = runBlocking {
        val result = VpnBlockingEngine.awaitBlockingStarted(state) {
            state.value = BlockingState(EngineId.VPN, isBlocking = false, lastError = "VPN 동의가 필요합니다")
        }

        assertTrue(result.isFailure)
        assertEquals("VPN 동의가 필요합니다", result.exceptionOrNull()?.message)
    }

    @Test
    fun failsWhenStateNeverChanges() = runBlocking {
        // 같은 오류가 반복되면 상태 값이 그대로라 새 값이 오지 않습니다. 이 경우도 차단이 아니므로 실패여야 합니다.
        state.value = BlockingState(EngineId.VPN, isBlocking = false, lastError = "이전 오류")

        val result = VpnBlockingEngine.awaitBlockingStarted(state, timeoutMs = 50) { }

        assertTrue(result.isFailure)
        assertEquals("이전 오류", result.exceptionOrNull()?.message)
    }
}
