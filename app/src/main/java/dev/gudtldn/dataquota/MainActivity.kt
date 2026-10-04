package dev.gudtldn.dataquota

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import dagger.hilt.android.AndroidEntryPoint
import dev.gudtldn.dataquota.service.QuotaMonitorService
import dev.gudtldn.dataquota.ui.home.HomeScreen
import dev.gudtldn.dataquota.ui.home.HomeViewModel
import dev.gudtldn.dataquota.ui.theme.DataQuotaTheme

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val homeViewModel: HomeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 설정 화면이 생기기 전까지는 앱을 열 때 감시 서비스를 시작합니다. 이미 실행 중이면 루프는 하나만 유지됩니다.
        startForegroundService(Intent(this, QuotaMonitorService::class.java))
        enableEdgeToEdge()
        setContent {
            DataQuotaTheme {
                HomeScreen(viewModel = homeViewModel)
            }
        }
    }
}
