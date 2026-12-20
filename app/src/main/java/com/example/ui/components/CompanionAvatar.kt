package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.domain.model.CompanionMood
import com.example.ui.theme.LocalNudgeColors

/**
 * Expressive, calm pebble companion rendered in Compose Canvas so it adapts
 * cleanly across light/dark themes and companion mood states.
 */
@Composable
fun CompanionAvatar(
    mood: CompanionMood,
    modifier: Modifier = Modifier,
    size: Dp = 64.dp,
    animateBreathing: Boolean = true,
    showGlow: Boolean = true,
    description: String = "NudgePal companion feeling ${mood.label}"
) {
    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val warmAccent = LocalNudgeColors.current.warmAccent

    val bodyTop = Color(0xFFFFF8EC)
    val bodyBottom = Color(0xFFF3E2CA)
    val faceInk = Color(0xFF1E3234)
    val blushColor = tertiary.copy(alpha = 0.28f)

    val transition = rememberInfiniteTransition(label = "companion_breath")
    val breath by if (animateBreathing) {
        transition.animateFloat(
            initialValue = 0.96f,
            targetValue = 1.03f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2800, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "breath_scale"
        )
    } else {
        androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(1f) }
    }

    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = description }
    ) {
        val w = this.size.width
        val h = this.size.height
        val cx = w / 2f
        val cy = h / 2f

        if (showGlow) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        (if (mood == CompanionMood.SLEEPY) primary else warmAccent).copy(alpha = 0.30f),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy),
                    radius = w * 0.54f * breath
                ),
                radius = w * 0.54f * breath,
                center = Offset(cx, cy)
            )
        }

        // Subtle curved headphone band
        val headWidth = w * 0.60f * breath
        val headHeight = h * 0.54f * breath
        val headLeft = cx - headWidth / 2f
        val headTop = cy - headHeight / 2f + h * 0.04f

        val bandStroke = w * 0.055f
        val bandColor = if (mood == CompanionMood.SLEEPY) primary else tertiary
        drawArc(
            color = bandColor,
            startAngle = 190f,
            sweepAngle = 160f,
            useCenter = false,
            topLeft = Offset(cx - headWidth * 0.56f, headTop - headHeight * 0.16f),
            size = Size(headWidth * 1.12f, headHeight * 0.96f),
            style = Stroke(width = bandStroke, cap = StrokeCap.Round)
        )

        // Ear cushions
        val cupW = w * 0.11f
        val cupH = h * 0.20f
        drawRoundRect(
            color = bandColor,
            topLeft = Offset(headLeft - cupW * 0.65f, cy - cupH * 0.28f),
            size = Size(cupW, cupH),
            cornerRadius = CornerRadius(cupW / 2f, cupW / 2f)
        )
        drawRoundRect(
            color = bandColor,
            topLeft = Offset(headLeft + headWidth - cupW * 0.35f, cy - cupH * 0.28f),
            size = Size(cupW, cupH),
            cornerRadius = CornerRadius(cupW / 2f, cupW / 2f)
        )

        // Soft rounded pebble body
        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(bodyTop, bodyBottom),
                startY = headTop,
                endY = headTop + headHeight
            ),
            topLeft = Offset(headLeft, headTop),
            size = Size(headWidth, headHeight),
            cornerRadius = CornerRadius(headWidth * 0.46f, headHeight * 0.52f)
        )

        // Soft warm cheek blush
        val eyeY = headTop + headHeight * 0.46f
        val eyeOffsetX = headWidth * 0.21f
        drawCircle(
            color = blushColor,
            radius = w * 0.055f,
            center = Offset(cx - eyeOffsetX - w * 0.03f, eyeY + h * 0.08f)
        )
        drawCircle(
            color = blushColor,
            radius = w * 0.055f,
            center = Offset(cx + eyeOffsetX + w * 0.03f, eyeY + h * 0.08f)
        )

        // Expressive eyes by mood
        val eyeStroke = Stroke(width = w * 0.036f, cap = StrokeCap.Round)
        when (mood) {
            CompanionMood.SLEEPY -> {
                listOf(-1f, 1f).forEach { dir ->
                    val ex = cx + dir * eyeOffsetX
                    drawArc(
                        color = faceInk,
                        startAngle = 15f,
                        sweepAngle = 150f,
                        useCenter = false,
                        topLeft = Offset(ex - w * 0.045f, eyeY - h * 0.02f),
                        size = Size(w * 0.09f, h * 0.05f),
                        style = eyeStroke
                    )
                }
            }
            CompanionMood.HAPPY -> {
                listOf(-1f, 1f).forEach { dir ->
                    val ex = cx + dir * eyeOffsetX
                    drawArc(
                        color = faceInk,
                        startAngle = 195f,
                        sweepAngle = 150f,
                        useCenter = false,
                        topLeft = Offset(ex - w * 0.045f, eyeY - h * 0.035f),
                        size = Size(w * 0.09f, h * 0.06f),
                        style = eyeStroke
                    )
                }
            }
            CompanionMood.RELAXED, CompanionMood.ENCOURAGING -> {
                val eyeRadius = w * 0.038f
                drawCircle(
                    color = faceInk,
                    radius = eyeRadius,
                    center = Offset(cx - eyeOffsetX, eyeY)
                )
                drawCircle(
                    color = faceInk,
                    radius = eyeRadius,
                    center = Offset(cx + eyeOffsetX, eyeY)
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.85f),
                    radius = eyeRadius * 0.34f,
                    center = Offset(cx - eyeOffsetX - eyeRadius * 0.28f, eyeY - eyeRadius * 0.28f)
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.85f),
                    radius = eyeRadius * 0.34f,
                    center = Offset(cx + eyeOffsetX - eyeRadius * 0.28f, eyeY - eyeRadius * 0.28f)
                )
            }
        }

        // Gentle smile / expression
        val mouthStroke = Stroke(width = w * 0.034f, cap = StrokeCap.Round)
        val mouthY = eyeY + h * 0.085f
        when (mood) {
            CompanionMood.ENCOURAGING -> {
                val path = Path().apply {
                    moveTo(cx - w * 0.055f, mouthY + h * 0.01f)
                    quadraticTo(cx, mouthY + h * 0.058f, cx + w * 0.055f, mouthY + h * 0.004f)
                }
                drawPath(path, color = faceInk, style = mouthStroke)
            }
            CompanionMood.SLEEPY -> {
                val path = Path().apply {
                    moveTo(cx - w * 0.045f, mouthY + h * 0.01f)
                    quadraticTo(cx, mouthY + h * 0.032f, cx + w * 0.045f, mouthY + h * 0.01f)
                }
                drawPath(path, color = faceInk, style = mouthStroke)
            }
            CompanionMood.HAPPY, CompanionMood.RELAXED -> {
                val path = Path().apply {
                    moveTo(cx - w * 0.068f, mouthY)
                    quadraticTo(cx, mouthY + h * 0.068f, cx + w * 0.068f, mouthY)
                }
                drawPath(path, color = faceInk, style = mouthStroke)
            }
        }
    }
}
