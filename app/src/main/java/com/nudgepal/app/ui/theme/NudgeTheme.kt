package com.nudgepal.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R

object NudgeColors {
    val BackgroundGlowTopRight = Color(0xFF2F5566)
    val BackgroundMid = Color(0xFF1B303B)
    val BackgroundDeep = Color(0xFF121F27)

    val GlassFill = Color.White.copy(alpha = 0.07f)
    val GlassBorder = Color.White.copy(alpha = 0.13f)
    val SecondaryButtonFill = Color.White.copy(alpha = 0.10f)
    val TrackFill = Color.White.copy(alpha = 0.12f)

    val TextPrimary = Color(0xFFF4F1EA)
    val TextSecondary = Color(0xFFB4C6CD)

    val AccentOrange = Color(0xFFF59A3C)
    val AccentLight = Color(0xFFFFD28A)
    val OnAccentDark = Color(0xFF1B1208)

    val SuccessTeal = Color(0xFF7FD1B9)
    val CompanionYellow = Color(0xFFFFC46B)
    val HeadphoneShade = Color(0xFF263B47)
    val HeadphoneHighlight = Color(0xFF425D6D)
    val CompanionInk = Color(0xFF1F160A)
}

val InterFontFamily = FontFamily(
    Font(R.font.inter, FontWeight.Normal),
    Font(R.font.inter, FontWeight.Medium),
    Font(R.font.inter, FontWeight.SemiBold),
    Font(R.font.inter, FontWeight.Bold)
)

private val NudgeDarkColorScheme = darkColorScheme(
    primary = NudgeColors.AccentOrange,
    onPrimary = NudgeColors.OnAccentDark,
    primaryContainer = NudgeColors.AccentOrange.copy(alpha = 0.22f),
    onPrimaryContainer = NudgeColors.AccentLight,
    secondary = NudgeColors.SuccessTeal,
    onSecondary = NudgeColors.OnAccentDark,
    background = NudgeColors.BackgroundDeep,
    onBackground = NudgeColors.TextPrimary,
    surface = NudgeColors.BackgroundMid,
    onSurface = NudgeColors.TextPrimary,
    surfaceVariant = NudgeColors.GlassFill,
    onSurfaceVariant = NudgeColors.TextSecondary,
    outline = NudgeColors.GlassBorder,
    outlineVariant = NudgeColors.GlassBorder
)

/**
 * Typography with Inter font and strict minimum size of 12sp everywhere.
 */
val NudgeTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 36.sp,
        lineHeight = 42.sp,
        letterSpacing = (-1.0).sp,
        color = NudgeColors.TextPrimary
    ),
    headlineLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.7).sp,
        color = NudgeColors.TextPrimary
    ),
    headlineMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.4).sp,
        color = NudgeColors.TextPrimary
    ),
    titleLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 19.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.3).sp,
        color = NudgeColors.TextPrimary
    ),
    titleMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.15).sp,
        color = NudgeColors.TextPrimary
    ),
    titleSmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = NudgeColors.TextPrimary
    ),
    bodyLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 23.sp,
        color = NudgeColors.TextPrimary
    ),
    bodyMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = NudgeColors.TextSecondary
    ),
    bodySmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp,
        color = NudgeColors.TextSecondary
    ),
    labelLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.1).sp,
        color = NudgeColors.TextPrimary
    ),
    labelMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        color = NudgeColors.TextSecondary
    ),
    labelSmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        color = NudgeColors.TextSecondary
    )
)

@Composable
fun NudgePalTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = NudgeDarkColorScheme,
        typography = NudgeTypography,
        content = content
    )
}
