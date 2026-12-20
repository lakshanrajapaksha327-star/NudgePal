package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.engine.TaperPlanner
import com.example.ui.theme.LocalNudgeColors

/**
 * Curved hero gauge displaying daily screen time relative to the user's own goal.
 * Designed as an inviting mirror rather than a warning dial.
 */
@Composable
fun UsageArcGauge(
    usedMinutes: Int,
    goalMinutes: Int,
    modifier: Modifier = Modifier,
    subtitle: String? = null
) {
    val safeGoal = goalMinutes.coerceAtLeast(1)
    val rawRatio = usedMinutes.toFloat() / safeGoal.toFloat()
    val animatedProgress by animateFloatAsState(
        targetValue = rawRatio.coerceIn(0.03f, 1f),
        animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
        label = "usage_arc_sweep"
    )

    val trackColor = LocalNudgeColors.current.gaugeTrack
    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val warmAccent = LocalNudgeColors.current.warmAccent
    val overGoal = usedMinutes > goalMinutes

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1.75f),
        contentAlignment = Alignment.BottomCenter
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .matchParentSize()
                .padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
            val strokeWidth = (size.minDimension * 0.13f).coerceIn(14.dp.toPx(), 24.dp.toPx())
            val arcDiameter = minOf(size.width - strokeWidth, (size.height - strokeWidth / 2f) * 2f)
            val left = (size.width - arcDiameter) / 2f
            val top = size.height - arcDiameter / 2f - strokeWidth / 2f
            val arcSize = Size(arcDiameter, arcDiameter)

            drawArc(
                color = trackColor,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(left, top),
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )

            val arcBrush = if (overGoal) {
                Brush.linearGradient(listOf(warmAccent, tertiary))
            } else {
                Brush.linearGradient(listOf(primary, warmAccent))
            }

            drawArc(
                brush = arcBrush,
                startAngle = 180f,
                sweepAngle = 180f * animatedProgress,
                useCenter = false,
                topLeft = Offset(left, top),
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )

            // Soft indicator dot at end of arc
            val endAngleRad = Math.toRadians((180.0 + 180.0 * animatedProgress))
            val radius = arcDiameter / 2f
            val centerX = left + radius
            val centerY = top + radius
            val dotX = centerX + (radius * kotlin.math.cos(endAngleRad)).toFloat()
            val dotY = centerY + (radius * kotlin.math.sin(endAngleRad)).toFloat()
            drawCircle(
                color = if (overGoal) tertiary else warmAccent,
                radius = strokeWidth * 0.34f,
                center = Offset(dotX, dotY)
            )
            drawCircle(
                color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.85f),
                radius = strokeWidth * 0.16f,
                center = Offset(dotX, dotY)
            )
        }

        Column(
            modifier = Modifier.padding(bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = TaperPlanner.formatDuration(usedMinutes),
                style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle ?: "of ${TaperPlanner.formatDuration(goalMinutes)} goal",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
