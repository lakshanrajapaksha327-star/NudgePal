package com.nudgepal.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.R
import com.nudgepal.app.ui.theme.NudgeColors

/**
 * Half-circle usage gauge displaying today's total vs daily goal.
 * Uses a teal (#7FD1B9) to orange (#F59A3C) sweep gradient with large time text centered inside.
 */
@Composable
fun UsageGauge(
    progress: Float,
    primaryLabel: String,
    secondaryLabel: String,
    statusLabel: String?,
    modifier: Modifier = Modifier
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val animationsOn = androidx.compose.runtime.remember(context) {
        com.nudgepal.app.util.AnimationPrefs.areAnimationsEnabled(context)
    }
    val clamped = progress.coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = clamped,
        animationSpec = tween(durationMillis = if (animationsOn) 650 else 0),
        label = "gaugeProgress"
    )
    val gaugeDesc = stringResource(R.string.cd_usage_gauge)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(176.dp)
            .semantics { contentDescription = gaugeDesc },
        contentAlignment = Alignment.BottomCenter
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(170.dp)
                .padding(horizontal = 16.dp)
        ) {
            val strokePx = 18.dp.toPx()
            val arcDiameter = minOf(size.width - strokePx * 1.4f, (size.height - strokePx) * 2f)
            val left = (size.width - arcDiameter) / 2f
            val top = size.height - (arcDiameter / 2f) - strokePx * 0.65f
            val arcSize = Size(arcDiameter, arcDiameter)

            drawArc(
                color = NudgeColors.TrackFill,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(left, top),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            if (animatedProgress > 0.005f) {
                val gradient = Brush.horizontalGradient(
                    colors = listOf(
                        NudgeColors.SuccessTeal,
                        NudgeColors.CompanionYellow,
                        NudgeColors.AccentOrange
                    ),
                    startX = left,
                    endX = left + arcDiameter
                )
                drawArc(
                    brush = gradient,
                    startAngle = 180f,
                    sweepAngle = 180f * animatedProgress,
                    useCenter = false,
                    topLeft = Offset(left, top),
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(bottom = 14.dp)
        ) {
            Text(
                text = primaryLabel,
                style = MaterialTheme.typography.displayLarge,
                color = NudgeColors.TextPrimary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = secondaryLabel,
                style = MaterialTheme.typography.bodySmall,
                color = NudgeColors.TextSecondary
            )
            if (!statusLabel.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (progress > 1f) NudgeColors.AccentLight else NudgeColors.SuccessTeal
                )
            }
        }
    }
}
