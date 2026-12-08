package dev.gudtldn.dataquota

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import dagger.hilt.android.AndroidEntryPoint
import dev.gudtldn.dataquota.service.QuotaMonitorService
import dev.gudtldn.dataquota.ui.home.HomeScreen
import dev.gudtldn.dataquota.ui.home.HomeViewModel
import dev.gudtldn.dataquota.ui.settings.SettingsScreen
import dev.gudtldn.dataquota.ui.settings.SettingsViewModel
import dev.gudtldn.dataquota.ui.theme.DataQuotaTheme

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val homeViewModel: HomeViewModel by viewModels()
    private val settingsViewModel: SettingsViewModel by viewModels()

    /** "차단이 풀렸습니다" 알림으로 열렸을 때 홈 화면이 VPN 허용 창을 바로 띄우게 하는 표시입니다. */
    private var pendingVpnConsent by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 화면 회전처럼 다시 만들어질 때는 이미 처리한 요청이므로 처음 열릴 때만 읽습니다.
        if (savedInstanceState == null) consumeVpnConsentRequest(intent)
        // 앱을 열 때 감시 서비스를 시작합니다. 이미 실행 중이면 루프는 하나만 유지됩니다.
        startForegroundService(Intent(this, QuotaMonitorService::class.java))
        enableEdgeToEdge()
        setContent {
            DataQuotaTheme {
                // 화면이 둘뿐이라 별도 내비게이션 라이브러리 없이 설정 화면 표시 여부 하나로 전환합니다.
                var showSettings by rememberSaveable { mutableStateOf(false) }
                // 설정 화면을 보던 중에 "차단이 풀렸습니다" 알림을 누르면 홈으로 돌아가서 허용 창을 바로 띄웁니다.
                LaunchedEffect(pendingVpnConsent) {
                    if (pendingVpnConsent) showSettings = false
                }
                if (showSettings) {
                    BackHandler { showSettings = false }
                    SettingsScreen(viewModel = settingsViewModel, onBack = { showSettings = false })
                } else {
                    HomeScreen(
                        viewModel = homeViewModel,
                        onOpenSettings = { showSettings = true },
                        vpnConsentRequested = pendingVpnConsent,
                        onVpnConsentRequestHandled = { pendingVpnConsent = false },
                    )
                }
            }
        }
    }

    /** 앱이 이미 떠 있을 때 알림을 누르면 새 Activity 대신 이 함수로 들어옵니다(SINGLE_TOP). */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        consumeVpnConsentRequest(intent)
    }

    private fun consumeVpnConsentRequest(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_REQUEST_VPN_CONSENT, false) == true) pendingVpnConsent = true
    }

    companion object {
        const val EXTRA_REQUEST_VPN_CONSENT = "dev.gudtldn.dataquota.extra.REQUEST_VPN_CONSENT"
    }
}
