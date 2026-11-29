package dev.gudtldn.dataquota.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// 청록 계열 브랜드 색입니다. Material 3 색 역할에 맞춰 밝은/어두운 테마를 각각 정의합니다.

internal val LightColors = lightColorScheme(
    primary = Color(0xFF00696B),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF9CF1F2),
    onPrimaryContainer = Color(0xFF002020),
    secondary = Color(0xFF4A6363),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFCCE8E8),
    onSecondaryContainer = Color(0xFF051F20),
    tertiary = Color(0xFF4B607C),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFD3E4FF),
    onTertiaryContainer = Color(0xFF041C35),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF4FBFA),
    onBackground = Color(0xFF161D1D),
    surface = Color(0xFFF4FBFA),
    onSurface = Color(0xFF161D1D),
    surfaceVariant = Color(0xFFDAE5E4),
    onSurfaceVariant = Color(0xFF3F4948),
    outline = Color(0xFF6F7979),
    outlineVariant = Color(0xFFBEC9C8),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEEF5F4),
    surfaceContainer = Color(0xFFE8EFEE),
    surfaceContainerHigh = Color(0xFFE3E9E9),
    surfaceContainerHighest = Color(0xFFDDE4E3),
)

internal val DarkColors = darkColorScheme(
    primary = Color(0xFF80D5D6),
    onPrimary = Color(0xFF003738),
    primaryContainer = Color(0xFF004F51),
    onPrimaryContainer = Color(0xFF9CF1F2),
    secondary = Color(0xFFB0CCCC),
    onSecondary = Color(0xFF1B3435),
    secondaryContainer = Color(0xFF324B4C),
    onSecondaryContainer = Color(0xFFCCE8E8),
    tertiary = Color(0xFFB3C8E8),
    onTertiary = Color(0xFF1C314B),
    tertiaryContainer = Color(0xFF334863),
    onTertiaryContainer = Color(0xFFD3E4FF),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF0E1515),
    onBackground = Color(0xFFDDE4E3),
    surface = Color(0xFF0E1515),
    onSurface = Color(0xFFDDE4E3),
    surfaceVariant = Color(0xFF3F4948),
    onSurfaceVariant = Color(0xFFBEC9C8),
    outline = Color(0xFF899392),
    outlineVariant = Color(0xFF3F4948),
    surfaceContainerLowest = Color(0xFF090F0F),
    surfaceContainerLow = Color(0xFF161D1D),
    surfaceContainer = Color(0xFF1A2121),
    surfaceContainerHigh = Color(0xFF252B2B),
    surfaceContainerHighest = Color(0xFF2F3636),
)

/**
 * 사용 상태(정상·경고·초과·임시 해제)를 나타내는 색 한 벌입니다. [accent]는 게이지와 강조 글자,
 * [container]/[onContainer]는 상태 카드 배경과 그 위 글자에 씁니다.
 */
data class StatusColor(val accent: Color, val container: Color, val onContainer: Color)

data class StatusPalette(
    val normal: StatusColor,
    val warning: StatusColor,
    val danger: StatusColor,
    val grace: StatusColor,
)

internal val LightStatusPalette = StatusPalette(
    normal = StatusColor(accent = Color(0xFF00696B), container = Color(0xFFD2F1EF), onContainer = Color(0xFF002020)),
    warning = StatusColor(accent = Color(0xFF8A5100), container = Color(0xFFFFE3C4), onContainer = Color(0xFF2C1600)),
    danger = StatusColor(accent = Color(0xFFBA1A1A), container = Color(0xFFFFDAD6), onContainer = Color(0xFF410002)),
    grace = StatusColor(accent = Color(0xFF3F5F90), container = Color(0xFFD6E3FF), onContainer = Color(0xFF001B3D)),
)

internal val DarkStatusPalette = StatusPalette(
    normal = StatusColor(accent = Color(0xFF80D5D6), container = Color(0xFF00393A), onContainer = Color(0xFFB6EFEE)),
    warning = StatusColor(accent = Color(0xFFFFB95C), container = Color(0xFF4A2800), onContainer = Color(0xFFFFDDB8)),
    danger = StatusColor(accent = Color(0xFFFFB4AB), container = Color(0xFF690005), onContainer = Color(0xFFFFDAD6)),
    grace = StatusColor(accent = Color(0xFFA9C7FF), container = Color(0xFF26477A), onContainer = Color(0xFFD6E3FF)),
)
