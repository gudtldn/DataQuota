package dev.gudtldn.dataquota.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import dev.gudtldn.dataquota.ui.theme.DataQuotaTheme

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
                icon = Icons.Filled.Info,
                title = "사용정보 접근 권한이 필요해요",
                description = "허용하기 전에는 사용량을 측정할 수 없어 0으로 보입니다.",
                onGrant = onGrantUsageAccess,
            )
        }
        if (!state.vpnConsent) {
            PermissionCard(
                icon = Icons.Filled.Lock,
                title = "VPN 사용 동의가 필요해요",
                description = "한도를 넘었을 때 데이터를 차단하려면 필요합니다.",
                onGrant = onGrantVpnConsent,
            )
        }
        if (!state.notifications) {
            PermissionCard(
                icon = Icons.Filled.Notifications,
                title = "알림을 허용해 주세요",
                description = "상시 알림으로 사용량과 차단 상태를 바로 볼 수 있어요.",
                onGrant = onGrantNotifications,
            )
        }
    }
}

@Composable
private fun PermissionCard(icon: ImageVector, title: String, description: String, onGrant: () -> Unit) {
    val color = DataQuotaTheme.status.warning
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = color.container, contentColor = color.onContainer),
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(icon, contentDescription = null, tint = color.accent, modifier = Modifier.size(24.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(description, style = MaterialTheme.typography.bodySmall)
            }
            Button(
                onClick = onGrant,
                colors = ButtonDefaults.buttonColors(containerColor = color.accent, contentColor = color.container),
            ) { Text("허용") }
        }
    }
}
