package com.nudgepal.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.nudgepal.app.domain.companion.CompanionMood
import com.nudgepal.app.ui.theme.NudgeColors
import com.nudgepal.app.ui.theme.NudgePalTheme

/**
 * Reusable Compose Canvas companion: a round yellow character (#FFC46B) wearing headphones.
 * Supports Happy, Sleepy, Worried, and Celebrating moods.
 */
@Composable
fun CompanionAvatar(
    size: Dp = 88.dp,
    mood: CompanionMood = CompanionMood.Happy,
    modifier: Modifier = Modifier
) {
    val description = stringResource(R.string.cd_companion_avatar)
    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = description }
    ) {
        val w = this.size.width
        val h = this.size.height
        val cx = w / 2f
        val cy = h * 0.54f
        val headRadius = w * 0.34f

        // Soft ambient warm halo behind the companion.
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    NudgeColors.CompanionYellow.copy(alpha = if (mood == CompanionMood.Celebrating) 0.34f else 0.22f),
                    Color.Transparent
                ),
                center = Offset(cx, cy),
                radius = w * 0.49f
            ),
            radius = w * 0.49f,
            center = Offset(cx, cy)
        )

        // Headphone headband arc over the top.
        drawArc(
            color = NudgeColors.HeadphoneShade,
            startAngle = 190f,
            sweepAngle = 160f,
            useCenter = false,
            topLeft = Offset(cx - headRadius * 1.13f, cy - headRadius * 1.24f),
            size = Size(headRadius * 2.26f, headRadius * 2.15f),
            style = Stroke(width = w * 0.085f, cap = StrokeCap.Round)
        )
        drawArc(
            color = NudgeColors.HeadphoneHighlight,
            startAngle = 212f,
            sweepAngle = 116f,
            useCenter = false,
            topLeft = Offset(cx - headRadius * 1.11f, cy - headRadius * 1.27f),
            size = Size(headRadius * 2.22f, headRadius * 2.10f),
            style = Stroke(width = w * 0.025f, cap = StrokeCap.Round)
        )

        // Ear cups on left & right.
        val cupW = w * 0.13f
        val cupH = h * 0.28f
        val cupTop = cy - cupH * 0.52f
        drawRoundRect(
            color = NudgeColors.HeadphoneShade,
            topLeft = Offset(cx - headRadius - cupW * 0.65f, cupTop),
            size = Size(cupW, cupH),
            cornerRadius = CornerRadius(cupW * 0.48f, cupW * 0.48f)
        )
        drawRoundRect(
            color = NudgeColors.AccentOrange,
            topLeft = Offset(cx - headRadius - cupW * 0.55f, cupTop + cupH * 0.22f),
            size = Size(cupW * 0.30f, cupH * 0.56f),
            cornerRadius = CornerRadius(cupW * 0.15f, cupW * 0.15f)
        )
        drawRoundRect(
            color = NudgeColors.HeadphoneShade,
            topLeft = Offset(cx + headRadius - cupW * 0.35f, cupTop),
            size = Size(cupW, cupH),
            cornerRadius = CornerRadius(cupW * 0.48f, cupW * 0.48f)
        )
        drawRoundRect(
            color = NudgeColors.AccentOrange,
            topLeft = Offset(cx + headRadius + cupW * 0.25f, cupTop + cupH * 0.22f),
            size = Size(cupW * 0.30f, cupH * 0.56f),
            cornerRadius = CornerRadius(cupW * 0.15f, cupW * 0.15f)
        )

        // Round yellow head with subtle top-left highlight.
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    NudgeColors.AccentLight,
                    NudgeColors.CompanionYellow,
                    NudgeColors.AccentOrange.copy(alpha = 0.85f)
                ),
                center = Offset(cx - headRadius * 0.28f, cy - headRadius * 0.35f),
                radius = headRadius * 1.45f
            ),
            radius = headRadius,
            center = Offset(cx, cy)
        )

        // Subtle cheeks.
        val cheekOffset = headRadius * 0.50f
        val cheekY = cy + headRadius * 0.14f
        drawCircle(
            color = NudgeColors.AccentOrange.copy(alpha = 0.30f),
            radius = headRadius * 0.15f,
            center = Offset(cx - cheekOffset, cheekY)
        )
        drawCircle(
            color = NudgeColors.AccentOrange.copy(alpha = 0.30f),
            radius = headRadius * 0.15f,
            center = Offset(cx + cheekOffset, cheekY)
        )

        val eyeDx = headRadius * 0.34f
        val eyeY = cy - headRadius * 0.10f
        val strokeWidth = w * 0.036f

        // Expression by mood.
        when (mood) {
            CompanionMood.Happy -> {
                drawCircle(NudgeColors.CompanionInk, radius = headRadius * 0.09f, center = Offset(cx - eyeDx, eyeY))
                drawCircle(NudgeColors.CompanionInk, radius = headRadius * 0.09f, center = Offset(cx + eyeDx, eyeY))
                drawArc(
                    color = NudgeColors.CompanionInk,
                    startAngle = 20f,
                    sweepAngle = 140f,
                    useCenter = false,
                    topLeft = Offset(cx - headRadius * 0.28f, cy - headRadius * 0.02f),
                    size = Size(headRadius * 0.56f, headRadius * 0.40f),
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
            }
            CompanionMood.Sleepy -> {
                // Closed peaceful curved eyes.
                drawArc(
                    color = NudgeColors.CompanionInk,
                    startAngle = 15f,
                    sweepAngle = 150f,
                    useCenter = false,
                    topLeft = Offset(cx - eyeDx - headRadius * 0.13f, eyeY - headRadius * 0.04f),
                    size = Size(headRadius * 0.26f, headRadius * 0.16f),
                    style = Stroke(width = strokeWidth * 0.9f, cap = StrokeCap.Round)
                )
                drawArc(
                    color = NudgeColors.CompanionInk,
                    startAngle = 15f,
                    sweepAngle = 150f,
                    useCenter = false,
                    topLeft = Offset(cx + eyeDx - headRadius * 0.13f, eyeY - headRadius * 0.04f),
                    size = Size(headRadius * 0.26f, headRadius * 0.16f),
                    style = Stroke(width = strokeWidth * 0.9f, cap = StrokeCap.Round)
                )
                // Small calm mouth.
                drawCircle(
                    color = NudgeColors.CompanionInk,
                    radius = headRadius * 0.08f,
                    center = Offset(cx, cy + headRadius * 0.26f),
                    style = Stroke(width = strokeWidth * 0.85f)
                )
            }
            CompanionMood.Worried -> {
                // Slightly raised inner brows + open empathetic dots + gentle wavy frown.
                drawLine(
                    color = NudgeColors.CompanionInk,
                    start = Offset(cx - eyeDx - headRadius * 0.12f, eyeY - headRadius * 0.16f),
                    end = Offset(cx - eyeDx + headRadius * 0.10f, eyeY - headRadius * 0.24f),
                    strokeWidth = strokeWidth * 0.8f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = NudgeColors.CompanionInk,
                    start = Offset(cx + eyeDx + headRadius * 0.12f, eyeY - headRadius * 0.16f),
                    end = Offset(cx + eyeDx - headRadius * 0.10f, eyeY - headRadius * 0.24f),
                    strokeWidth = strokeWidth * 0.8f,
                    cap = StrokeCap.Round
                )
                drawCircle(NudgeColors.CompanionInk, radius = headRadius * 0.085f, center = Offset(cx - eyeDx, eyeY))
                drawCircle(NudgeColors.CompanionInk, radius = headRadius * 0.085f, center = Offset(cx + eyeDx, eyeY))
                drawArc(
                    color = NudgeColors.CompanionInk,
                    startAngle = 205f,
                    sweepAngle = 130f,
                    useCenter = false,
                    topLeft = Offset(cx - headRadius * 0.26f, cy + headRadius * 0.16f),
                    size = Size(headRadius * 0.52f, headRadius * 0.30f),
                    style = Stroke(width = strokeWidth * 0.9f, cap = StrokeCap.Round)
                )
            }
            CompanionMood.Celebrating -> {
                // Joyful inverted-U eyes.
                val eyePathL = Path().apply {
                    moveTo(cx - eyeDx - headRadius * 0.12f, eyeY + headRadius * 0.04f)
                    lineTo(cx - eyeDx, eyeY - headRadius * 0.10f)
                    lineTo(cx - eyeDx + headRadius * 0.12f, eyeY + headRadius * 0.04f)
                }
                val eyePathR = Path().apply {
                    moveTo(cx + eyeDx - headRadius * 0.12f, eyeY + headRadius * 0.04f)
                    lineTo(cx + eyeDx, eyeY - headRadius * 0.10f)
                    lineTo(cx + eyeDx + headRadius * 0.12f, eyeY + headRadius * 0.04f)
                }
                drawPath(eyePathL, NudgeColors.CompanionInk, style = Stroke(strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawPath(eyePathR, NudgeColors.CompanionInk, style = Stroke(strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawArc(
                    color = NudgeColors.CompanionInk,
                    startAngle = 10f,
                    sweepAngle = 160f,
                    useCenter = false,
                    topLeft = Offset(cx - headRadius * 0.34f, cy - headRadius * 0.04f),
                    size = Size(headRadius * 0.68f, headRadius * 0.48f),
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
                // Small sparkle accents beside the headphones (Canvas geometric shapes, no emojis).
                drawCircle(NudgeColors.SuccessTeal, radius = w * 0.032f, center = Offset(w * 0.16f, h * 0.22f))
                drawCircle(NudgeColors.AccentLight, radius = w * 0.025f, center = Offset(w * 0.86f, h * 0.24f))
                drawCircle(NudgeColors.SuccessTeal, radius = w * 0.022f, center = Offset(w * 0.82f, h * 0.14f))
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF121F27)
@Composable
private fun CompanionAvatarPreview() {
    NudgePalTheme {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CompanionAvatar(size = 64.dp, mood = CompanionMood.Happy)
            CompanionAvatar(size = 64.dp, mood = CompanionMood.Sleepy)
            CompanionAvatar(size = 64.dp, mood = CompanionMood.Worried)
            CompanionAvatar(size = 64.dp, mood = CompanionMood.Celebrating)
        }
    }
}
