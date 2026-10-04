package dev.gudtldn.dataquota.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** 아직 허용되지 않은 권한마다 안내 카드를 하나씩 보여 줍니다. 모두 허용되어 있으면 아무것도 그리지 않습니다. */
@Composable
fun PermissionCards(
    state: PermissionState,
    onGrantUsageAccess: () -> Unit,
    onGrantVpnConsent: () -> Unit,
    onGrantNotifications: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (state.allGranted) return

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!state.usageAccess) {
            PermissionCard(
                title = "사용정보 접근 권한이 필요합니다",
                description = "사용량을 측정하려면 허용해야 합니다. 허용하기 전에는 사용량이 0으로 보입니다.",
                onGrant = onGrantUsageAccess,
            )
        }
        if (!state.vpnConsent) {
            PermissionCard(
                title = "VPN 사용 동의가 필요합니다",
                description = "한도를 넘었을 때 데이터를 차단하려면 필요합니다. 동의하기 전에는 차단이 걸리지 않습니다.",
                onGrant = onGrantVpnConsent,
            )
        }
        if (!state.notifications) {
            PermissionCard(
                title = "알림을 허용해 주세요",
                description = "상시 알림으로 사용량과 차단 상태를 바로 확인할 수 있습니다.",
                onGrant = onGrantNotifications,
            )
        }
    }
}

@Composable
private fun PermissionCard(title: String, description: String, onGrant: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Button(onClick = onGrant, modifier = Modifier.padding(top = 8.dp)) {
                Text("허용하기")
            }
        }
    }
}
