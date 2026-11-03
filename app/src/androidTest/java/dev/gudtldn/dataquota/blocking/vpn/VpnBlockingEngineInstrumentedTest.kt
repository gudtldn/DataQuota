package dev.gudtldn.dataquota.blocking.vpn

import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.VpnService
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import dev.gudtldn.dataquota.MainActivity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket

/**
 * docs/DevelopmentPlan.md의 "남은 리스크" 중 가장 큰 것 — "VPN 드롭이 실제로 통신을 막는가" —
 * 를 에뮬레이터에서 실측합니다. Hilt 테스트 인프라(HiltTestApplication 등) 없이 [VpnBlockingEngine]을
 * 직접 생성해서 검증 범위를 좁혔습니다(계획서 핵심 설계 결정 5).
 */
class VpnBlockingEngineInstrumentedTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val engine = VpnBlockingEngine(context)

    @Test
    fun blockingCutsConnectivityAndUnblockingRestoresIt() = runBlocking {
        grantVpnConsentIfNeeded()
        assertTrue("VPN 동의가 완료돼 있어야 한다", engine.isAvailable())

        assertTrue("차단 전에는 인터넷에 연결돼야 한다", canReachInternet())

        val blockResult = engine.setBlocked(true)
        assertTrue("setBlocked(true)는 성공해야 한다: ${blockResult.exceptionOrNull()}", blockResult.isSuccess)
        waitUntil(timeoutMs = 8000) { engine.state.value.isBlocking }
        assertTrue("상태가 isBlocking=true로 반영돼야 한다", engine.state.value.isBlocking)

        // 엔진이 isBlocking=true를 올린 직후에도 OS는 아직 VPN 네트워크를 CONNECTING으로 두고 있어
        // 기본 네트워크가 바뀌기 전에는 연결이 새어 나갑니다(logcat으로 확인). 전환이 끝나길 기다립니다.
        waitUntil(timeoutMs = 8000) { isVpnDefaultNetwork() }
        assertTrue("OS의 기본 네트워크가 VPN으로 바뀌어야 한다", isVpnDefaultNetwork())
        assertFalse("차단 중에는 인터넷에 연결되면 안 된다", canReachInternet(timeoutMs = 3000))

        val unblockResult = engine.setBlocked(false)
        assertTrue("setBlocked(false)는 성공해야 한다: ${unblockResult.exceptionOrNull()}", unblockResult.isSuccess)
        waitUntil(timeoutMs = 8000) { !engine.state.value.isBlocking }
        assertFalse("상태가 isBlocking=false로 반영돼야 한다", engine.state.value.isBlocking)

        waitUntil(timeoutMs = 8000) { !isVpnDefaultNetwork() }
        assertTrue("해제 후에는 다시 인터넷에 연결돼야 한다", canReachInternet())
    }

    /** 현재 기본 네트워크가 VPN 전송이면 true입니다. */
    private fun isVpnDefaultNetwork(): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val capabilities = manager.getNetworkCapabilities(manager.activeNetwork) ?: return false
        return capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
    }

    /** 8.8.8.8:53에 짧은 타임아웃으로 TCP 연결을 시도합니다. VPN이 모든 트래픽을 드롭 중이면 실패합니다. */
    private fun canReachInternet(timeoutMs: Int = 5000): Boolean {
        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress("8.8.8.8", 53), timeoutMs)
                true
            }
        } catch (_: IOException) {
            false
        }
    }

    /**
     * VpnService.prepare()가 반환하는 동의 Intent를 실행하고, 시스템 다이얼로그를 UiAutomator로 통과시킵니다.
     *
     * 처음엔 `Context.startActivity() + FLAG_ACTIVITY_NEW_TASK`로 시도했으나, 이 동의 다이얼로그가
     * 투명 테마 Activity라 백그라운드에서 새 태스크로 띄우면 최신 Android의 배경 실행(BAL) 제한에 걸려
     * 렌더링되기도 전에 즉시 종료됨을 실측으로 확인했습니다(로그에 "Displayed" 라인 자체가 찍히지 않았습니다).
     * 그래서 실제 포그라운드 Activity(MainActivity)를 [ActivityScenario]로 띄운 뒤, 그 Activity에서
     * `startActivityForResult`로 같은 태스크 위에 띄웁니다 — 투명 다이얼로그가 그 위에 정상 렌더링됩니다.
     *
     * 버튼은 텍스트("OK"/"확인")가 아니라 리소스ID(android:id/button1)로 찾습니다 — 표준 AlertDialog의
     * 긍정 버튼 ID는 Android 버전·로케일과 무관하게 안정적이기 때문입니다(계획서 핵심 설계 결정 4).
     */
    private fun grantVpnConsentIfNeeded() {
        val prepareIntent = VpnService.prepare(context) ?: return // 이미 동의된 상태입니다.

        val scenario = ActivityScenario.launch(MainActivity::class.java)
        try {
            scenario.onActivity { activity ->
                @Suppress("DEPRECATION")
                activity.startActivityForResult(prepareIntent, VPN_PREPARE_REQUEST_CODE)
            }

            val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
            device.wait(Until.hasObject(By.res("android", "button1")), 8000)
            device.findObject(By.res("android", "button1"))?.click()
            device.waitForIdle(2000)
        } finally {
            scenario.close()
        }
    }

    private fun waitUntil(timeoutMs: Long, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return
            Thread.sleep(200)
        }
    }

    companion object {
        private const val VPN_PREPARE_REQUEST_CODE = 1
    }
}
