package dev.gudtldn.dataquota.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val LocalStatusPalette = staticCompositionLocalOf { LightStatusPalette }

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

/**
 * 앱 테마입니다. 상태 색(정상·경고·초과·임시 해제)이 뜻을 유지하도록 기본값은 고정 브랜드 색을 쓰고,
 * [dynamicColor]를 켜면 Android 12 이상에서 배경화면 기반 색(Material You)을 씁니다. 상태 색은 어느 쪽이든 같습니다.
 */
@Composable
fun DataQuotaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }

    CompositionLocalProvider(LocalStatusPalette provides if (darkTheme) DarkStatusPalette else LightStatusPalette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = AppShapes,
            content = content,
        )
    }
}

/** 현재 테마의 상태 색입니다. `MaterialTheme.colorScheme`처럼 `DataQuotaTheme.status`로 꺼내 씁니다. */
object DataQuotaTheme {
    val status: StatusPalette
        @Composable @ReadOnlyComposable get() = LocalStatusPalette.current
}
