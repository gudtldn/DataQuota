package dev.gudtldn.dataquota

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 앱을 열 때 감시 서비스를 시작합니다. 이미 실행 중이면 루프는 하나만 유지됩니다.
        startForegroundService(Intent(this, QuotaMonitorService::class.java))
        enableEdgeToEdge()
        setContent {
            DataQuotaTheme {
                // 화면이 둘뿐이라 별도 내비게이션 라이브러리 없이 설정 화면 표시 여부 하나로 전환합니다.
                var showSettings by rememberSaveable { mutableStateOf(false) }
                if (showSettings) {
                    BackHandler { showSettings = false }
                    SettingsScreen(viewModel = settingsViewModel, onBack = { showSettings = false })
                } else {
                    HomeScreen(viewModel = homeViewModel, onOpenSettings = { showSettings = true })
                }
            }
        }
    }
}
