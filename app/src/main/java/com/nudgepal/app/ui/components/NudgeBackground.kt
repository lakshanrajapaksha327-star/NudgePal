package com.nudgepal.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.nudgepal.app.ui.theme.NudgeColors

/**
 * Full-screen dark ambient background: radial top-right glow (#2F5566) over vertical #1B303B -> #121F27.
 */
@Composable
fun NudgeBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        NudgeColors.BackgroundMid,
                        NudgeColors.BackgroundDeep
                    )
                )
            )
            .drawBehind {
                val glowRadius = maxOf(size.width, size.height) * 0.72f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            NudgeColors.BackgroundGlowTopRight.copy(alpha = 0.92f),
                            NudgeColors.BackgroundGlowTopRight.copy(alpha = 0.25f),
                            Color.Transparent
                        ),
                        center = Offset(x = size.width * 0.92f, y = size.height * 0.08f),
                        radius = glowRadius
                    ),
                    radius = glowRadius,
                    center = Offset(x = size.width * 0.92f, y = size.height * 0.08f)
                )
            },
        content = content
    )
}
