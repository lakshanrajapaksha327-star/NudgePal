package com.nudgepal.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.nudgepal.app.ui.theme.NudgeColors
import com.nudgepal.app.util.AnimationPrefs
import kotlin.random.Random

private data class ConfettiDot(
    val xFraction: Float,
    val startOffset: Float,
    val radiusDp: Float,
    val speedFactor: Float,
    val colorIndex: Int
)

/**
 * Subtle decorative Canvas confetti ribbon shown when the daily goal is celebrated.
 * Automatically disables motion when system "Remove animations" is enabled.
 */
@Composable
fun ConfettiOverlay(
    visible: Boolean,
    modifier: Modifier = Modifier
) {
    if (!visible) return
    val context = LocalContext.current
    val animationsOn = remember(context) { AnimationPrefs.areAnimationsEnabled(context) }
    if (!animationsOn) return

    val dots = remember {
        val rng = Random(2026)
        List(18) {
            ConfettiDot(
                xFraction = rng.nextFloat(),
                startOffset = rng.nextFloat(),
                radiusDp = 2.5f + rng.nextFloat() * 3f,
                speedFactor = 0.6f + rng.nextFloat() * 0.7f,
                colorIndex = rng.nextInt(3)
            )
        }
    }

    val transition = rememberInfiniteTransition(label = "confetti")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 4_200, easing = LinearEasing)),
        label = "confetti_phase"
    )

    val palette = listOf(NudgeColors.SuccessTeal, NudgeColors.AccentOrange, NudgeColors.AccentLight)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(92.dp)
    ) {
        dots.forEach { dot ->
            val yFrac = (dot.startOffset + phase * dot.speedFactor) % 1f
            val alpha = (1f - yFrac) * 0.75f
            drawCircle(
                color = palette[dot.colorIndex].copy(alpha = alpha),
                radius = dot.radiusDp.dp.toPx(),
                center = Offset(x = size.width * dot.xFraction, y = size.height * yFrac)
            )
        }
    }
}
