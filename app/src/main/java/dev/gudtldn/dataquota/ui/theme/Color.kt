package dev.gudtldn.dataquota.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// 파랑 계열 브랜드 색입니다. Material 3 색 역할에 맞춰 밝은/어두운 테마를 각각 정의합니다.

internal val LightColors = lightColorScheme(
    primary = Color(0xFF1F5FD6),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDAE2FF),
    onPrimaryContainer = Color(0xFF001946),
    secondary = Color(0xFF575E71),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDBE2F9),
    onSecondaryContainer = Color(0xFF141B2C),
    tertiary = Color(0xFF715573),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFBD7FC),
    onTertiaryContainer = Color(0xFF29132D),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF9F9FF),
    onBackground = Color(0xFF1A1B20),
    surface = Color(0xFFF9F9FF),
    onSurface = Color(0xFF1A1B20),
    surfaceVariant = Color(0xFFE1E2EC),
    onSurfaceVariant = Color(0xFF44464F),
    outline = Color(0xFF757780),
    outlineVariant = Color(0xFFC5C6D0),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF3F3FA),
    surfaceContainer = Color(0xFFEDEDF4),
    surfaceContainerHigh = Color(0xFFE8E7EF),
    surfaceContainerHighest = Color(0xFFE2E2E9),
)

internal val DarkColors = darkColorScheme(
    primary = Color(0xFFB1C5FF),
    onPrimary = Color(0xFF002C70),
    primaryContainer = Color(0xFF00429D),
    onPrimaryContainer = Color(0xFFDAE2FF),
    secondary = Color(0xFFBFC6DC),
    onSecondary = Color(0xFF293041),
    secondaryContainer = Color(0xFF3F4759),
    onSecondaryContainer = Color(0xFFDBE2F9),
    tertiary = Color(0xFFDFBBDE),
    onTertiary = Color(0xFF402843),
    tertiaryContainer = Color(0xFF583E5B),
    onTertiaryContainer = Color(0xFFFBD7FC),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF111318),
    onBackground = Color(0xFFE2E2E9),
    surface = Color(0xFF111318),
    onSurface = Color(0xFFE2E2E9),
    surfaceVariant = Color(0xFF44464F),
    onSurfaceVariant = Color(0xFFC5C6D0),
    outline = Color(0xFF8F9099),
    outlineVariant = Color(0xFF44464F),
    surfaceContainerLowest = Color(0xFF0C0E13),
    surfaceContainerLow = Color(0xFF1A1B20),
    surfaceContainer = Color(0xFF1E1F25),
    surfaceContainerHigh = Color(0xFF282A2F),
    surfaceContainerHighest = Color(0xFF33353A),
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
    normal = StatusColor(accent = Color(0xFF1F5FD6), container = Color(0xFFDDE6FF), onContainer = Color(0xFF001946)),
    warning = StatusColor(accent = Color(0xFF8A5100), container = Color(0xFFFFE3C4), onContainer = Color(0xFF2C1600)),
    danger = StatusColor(accent = Color(0xFFBA1A1A), container = Color(0xFFFFDAD6), onContainer = Color(0xFF410002)),
    grace = StatusColor(accent = Color(0xFF6B4FB8), container = Color(0xFFEADDFF), onContainer = Color(0xFF22005D)),
)

internal val DarkStatusPalette = StatusPalette(
    normal = StatusColor(accent = Color(0xFFB1C5FF), container = Color(0xFF0F3A86), onContainer = Color(0xFFDAE2FF)),
    warning = StatusColor(accent = Color(0xFFFFB95C), container = Color(0xFF4A2800), onContainer = Color(0xFFFFDDB8)),
    danger = StatusColor(accent = Color(0xFFFFB4AB), container = Color(0xFF690005), onContainer = Color(0xFFFFDAD6)),
    grace = StatusColor(accent = Color(0xFFD0BCFF), container = Color(0xFF4B3591), onContainer = Color(0xFFEADDFF)),
)
