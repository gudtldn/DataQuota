package dev.gudtldn.dataquota.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val Base = Typography()

/**
 * Material 3 기본 글자 크기를 쓰되, 제목과 큰 숫자를 조금 더 굵게 해서 위계를 분명히 합니다.
 * 숫자가 바뀔 때 자릿수 폭이 흔들리지 않도록 큰 숫자 스타일에는 고정폭 숫자(tnum)를 켭니다.
 */
val Typography = Typography(
    displayMedium = Base.displayMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.5).sp, fontFeatureSettings = "tnum"),
    displaySmall = Base.displaySmall.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.25).sp, fontFeatureSettings = "tnum"),
    headlineMedium = Base.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
    headlineSmall = Base.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
    titleLarge = Base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
    titleMedium = Base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    titleSmall = Base.titleSmall.copy(fontWeight = FontWeight.SemiBold),
    labelLarge = Base.labelLarge.copy(fontWeight = FontWeight.SemiBold),
)

/** 카드 안의 수치(예: "1.65GB")처럼 작지만 숫자가 중심인 글자에 씁니다. */
val NumericTitle: TextStyle = Base.titleLarge.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum")
