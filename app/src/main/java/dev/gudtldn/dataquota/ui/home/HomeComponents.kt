package dev.gudtldn.dataquota.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.gudtldn.dataquota.ui.theme.DataQuotaTheme
import dev.gudtldn.dataquota.ui.theme.StatusColor

/** 배지 상태에 맞는 상태 색입니다. 차단 중과 한도 초과는 같은 위험 색을 씁니다. */
@Composable
fun statusColorOf(badge: HomeBadge): StatusColor = when (badge) {
    HomeBadge.NORMAL -> DataQuotaTheme.status.normal
    HomeBadge.WARNING -> DataQuotaTheme.status.warning
    HomeBadge.GRACE -> DataQuotaTheme.status.grace
    HomeBadge.OVER_LIMIT, HomeBadge.BLOCKED -> DataQuotaTheme.status.danger
}

fun badgeLabel(badge: HomeBadge): String = when (badge) {
    HomeBadge.NORMAL -> "정상"
    HomeBadge.WARNING -> "한도에 가까워요"
    HomeBadge.OVER_LIMIT -> "한도 초과"
    HomeBadge.GRACE -> "임시 해제 중"
    HomeBadge.BLOCKED -> "차단 중"
}

/** 점 하나와 짧은 글자로 된 상태 표시입니다. */
@Composable
fun StatusPill(text: String, color: StatusColor, modifier: Modifier = Modifier) {
    Surface(color = color.container, contentColor = color.onContainer, shape = CircleShape, modifier = modifier) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color.accent))
            Text(text = text, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** 제목·큰 값·보조 설명으로 된 작은 정보 카드입니다. [footer]에는 진행 막대 같은 것을 넣습니다. */
@Composable
fun StatTile(
    label: String,
    value: String,
    caption: String,
    modifier: Modifier = Modifier,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    footer: (@Composable () -> Unit)? = null,
) {
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            Text(value, style = dev.gudtldn.dataquota.ui.theme.NumericTitle, color = valueColor)
            Text(
                text = caption,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (footer != null) {
                Spacer(Modifier.height(12.dp))
                footer()
            }
        }
    }
}

/** 아이콘·제목·설명으로 된, 누르면 동작하는 카드입니다. 홈 화면의 빠른 동작에 씁니다. */
@Composable
fun ActionTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    iconTint: Color = MaterialTheme.colorScheme.primary,
) {
    Card(
        onClick = onClick,
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = containerColor),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Box(
                modifier = Modifier.size(40.dp).clip(CircleShape).background(iconTint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.height(12.dp))
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
