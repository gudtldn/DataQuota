package dev.gudtldn.dataquota.ui.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import dev.gudtldn.dataquota.util.ByteFormatter
import kotlin.math.abs

/**
 * 오늘 사용량을 270도 호로 보여 주는 게이지입니다. 호가 한도 대비 사용 비율이고, 가운데에 남은 양(초과 시 초과량)이 나옵니다.
 */
@Composable
fun UsageGauge(
    usedBytes: Long,
    allowanceBytes: Long,
    remainingBytes: Long,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val targetFraction = when {
        allowanceBytes > 0 -> (usedBytes.toFloat() / allowanceBytes).coerceIn(0f, 1f)
        usedBytes > 0 -> 1f
        else -> 0f
    }
    val fraction by animateFloatAsState(targetValue = targetFraction, animationSpec = tween(durationMillis = 700), label = "gaugeFraction")
    val trackColor = color.copy(alpha = 0.16f)

    // 270도 호는 아래쪽이 비어 있으므로, 원(정사각형)을 위에 맞춰 그리고 빈 아래쪽은 높이에서 뺍니다.
    BoxWithConstraints(modifier = modifier.widthIn(max = 260.dp).fillMaxWidth().aspectRatio(1f / VISIBLE_HEIGHT_RATIO)) {
        val diameter = maxWidth
        Box(
            modifier = Modifier.wrapContentHeight(align = Alignment.Top, unbounded = true).size(diameter),
            contentAlignment = Alignment.Center,
        ) {
            GaugeContent(fraction, trackColor, color, usedBytes, allowanceBytes, remainingBytes)
        }
    }
}

@Composable
private fun GaugeContent(
    fraction: Float,
    trackColor: Color,
    color: Color,
    usedBytes: Long,
    allowanceBytes: Long,
    remainingBytes: Long,
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val strokeWidth = size.minDimension * 0.075f
            val topLeft = Offset(strokeWidth / 2, strokeWidth / 2)
            val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
            val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round)

            drawArc(trackColor, START_ANGLE, SWEEP_ANGLE, useCenter = false, topLeft = topLeft, size = arcSize, style = stroke)
            if (fraction > 0f) {
                drawArc(color, START_ANGLE, SWEEP_ANGLE * fraction, useCenter = false, topLeft = topLeft, size = arcSize, style = stroke)
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = if (remainingBytes >= 0) "오늘 남은 양" else "오늘 초과",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = ByteFormatter.format(abs(remainingBytes)),
                style = MaterialTheme.typography.displayMedium,
                color = color,
            )
            Text(
                text = "${ByteFormatter.format(usedBytes)} 사용 · 한도 ${ByteFormatter.format(allowanceBytes)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private const val START_ANGLE = 135f
private const val SWEEP_ANGLE = 270f

/** 호의 양 끝(아래 45도 지점)과 선 두께까지 담는 높이입니다. 지름에 대한 비율입니다. */
private const val VISIBLE_HEIGHT_RATIO = 0.9f
