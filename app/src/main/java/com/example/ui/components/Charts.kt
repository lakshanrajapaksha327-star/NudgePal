package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.local.DailyStatEntity
import com.example.domain.engine.TaperPlanner
import com.example.domain.model.HourlyUsagePoint
import com.example.domain.model.TaperWeekPlan
import com.example.ui.theme.LocalNudgeColors

@Composable
fun HourlyRhythmChart(
    points: List<HourlyUsagePoint>,
    modifier: Modifier = Modifier
) {
    if (points.isEmpty()) return
    val maxMinutes = (points.maxOfOrNull { it.minutes } ?: 30).coerceAtLeast(10)
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val trackColor = LocalNudgeColors.current.gaugeTrack
    val animatedScale by animateFloatAsState(
        targetValue = 1f,
        animationSpec = tween(650, easing = FastOutSlowInEasing),
        label = "hourly_bar_anim"
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp)
        ) {
            val count = points.size
            val slotWidth = size.width / count
            val barWidth = (slotWidth * 0.44f).coerceIn(10.dp.toPx(), 24.dp.toPx())
            val maxBarHeight = size.height - 12.dp.toPx()

            points.forEachIndexed { index, point ->
                val centerX = slotWidth * index + slotWidth / 2f
                val left = centerX - barWidth / 2f
                val fraction = (point.minutes.toFloat() / maxMinutes.toFloat()) * animatedScale
                val barHeight = (maxBarHeight * fraction).coerceAtLeast(6.dp.toPx())
                val isPeak = point.minutes == maxMinutes

                drawRoundRect(
                    color = trackColor.copy(alpha = 0.55f),
                    topLeft = Offset(left, 6.dp.toPx()),
                    size = Size(barWidth, maxBarHeight),
                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                )

                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = if (isPeak) {
                            listOf(primary, secondary)
                        } else {
                            listOf(primary.copy(alpha = 0.78f), primary.copy(alpha = 0.35f))
                        }
                    ),
                    topLeft = Offset(left, 6.dp.toPx() + maxBarHeight - barHeight),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            points.forEach { point ->
                Text(
                    text = point.hourLabel,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun WeeklyComparisonChart(
    days: List<com.example.data.local.DailyStatEntity>,
    goalMinutes: Int,
    modifier: Modifier = Modifier
) {
    if (days.isEmpty()) return
    val sorted = days.sortedBy { it.date }.takeLast(7)
    val maxVal = maxOf(
        goalMinutes + 30,
        sorted.maxOfOrNull { (it.totalAppUsageMillis / 60_000L).toInt() } ?: 180
    ).coerceAtLeast(60)
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val outline = MaterialTheme.colorScheme.outline

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(168.dp)
        ) {
            val topPad = 14.dp.toPx()
            val bottomPad = 6.dp.toPx()
            val usableHeight = size.height - topPad - bottomPad

            val goalY = topPad + usableHeight * (1f - (goalMinutes.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f))
            drawLine(
                color = outline.copy(alpha = 0.75f),
                start = Offset(0f, goalY),
                end = Offset(size.width, goalY),
                strokeWidth = 1.5.dp.toPx(),
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
            )

            val slot = size.width / sorted.size
            val barW = (slot * 0.48f).coerceIn(14.dp.toPx(), 30.dp.toPx())

            sorted.forEachIndexed { i, day ->
                val dayMins = (day.totalAppUsageMillis / 60_000L).toInt()
                val isToday = i == sorted.lastIndex
                val cx = slot * i + slot / 2f
                val fraction = (dayMins.toFloat() / maxVal.toFloat()).coerceIn(0.05f, 1f)
                val h = usableHeight * fraction
                val top = topPad + usableHeight - h
                val underGoal = day.goalAchieved

                val brush = when {
                    isToday -> Brush.verticalGradient(listOf(primary, primary.copy(alpha = 0.55f)))
                    !underGoal -> Brush.verticalGradient(listOf(tertiary.copy(alpha = 0.90f), tertiary.copy(alpha = 0.45f)))
                    else -> Brush.verticalGradient(listOf(secondary.copy(alpha = 0.85f), secondary.copy(alpha = 0.38f)))
                }

                drawRoundRect(
                    brush = brush,
                    topLeft = Offset(cx - barW / 2f, top),
                    size = Size(barW, h),
                    cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            sorted.forEachIndexed { i, day ->
                val isToday = i == sorted.lastIndex
                val dayMins = (day.totalAppUsageMillis / 60_000L).toInt()
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (isToday) "Today" else day.date.takeLast(5),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (isToday) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    Text(
                        text = TaperPlanner.formatDuration(dayMins),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                    )
                }
            }
        }
    }
}

@Composable
fun TaperPlanBarChart(
    plan: List<TaperWeekPlan>,
    modifier: Modifier = Modifier
) {
    if (plan.isEmpty()) return
    val maxMinutes = (plan.maxOfOrNull { it.targetMinutes } ?: 240).coerceAtLeast(60)
    val warmAccent = LocalNudgeColors.current.warmAccent
    val tertiary = MaterialTheme.colorScheme.tertiary
    val primary = MaterialTheme.colorScheme.primary

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(172.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            plan.forEach { week ->
                val heightFraction = (week.targetMinutes.toFloat() / maxMinutes.toFloat()).coerceIn(0.28f, 1f)
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom
                ) {
                    if (week.isCurrent) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(warmAccent)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "Now",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.surface
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                    Text(
                        text = TaperPlanner.formatDuration(week.targetMinutes),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (week.isCurrent) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (week.isCurrent) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    val barBrush = if (week.isCurrent) {
                        Brush.verticalGradient(listOf(warmAccent, tertiary.copy(alpha = 0.72f)))
                    } else {
                        Brush.verticalGradient(listOf(primary.copy(alpha = 0.72f), primary.copy(alpha = 0.26f)))
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height((112f * heightFraction).dp)
                            .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomStart = 6.dp, bottomEnd = 6.dp))
                            .background(barBrush)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            plan.forEach { week ->
                Text(
                    text = week.weekLabel,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = if (week.isCurrent) FontWeight.Bold else FontWeight.Normal
                    ),
                    color = if (week.isCurrent) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun MiniAppWeekChart(
    values: List<Int>,
    accentColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    if (values.isEmpty()) return
    val maxVal = (values.maxOrNull() ?: 30).coerceAtLeast(10)
    val labels = listOf("M", "T", "W", "T", "F", "S", "T")

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            values.forEachIndexed { idx, value ->
                val fraction = (value.toFloat() / maxVal.toFloat()).coerceIn(0.12f, 1f)
                val isLast = idx == values.lastIndex
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom
                ) {
                    Text(
                        text = "${value}m",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isLast) accentColor else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height((62f * fraction).dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (isLast) accentColor else accentColor.copy(alpha = 0.40f)
                            )
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            labels.take(values.size).forEachIndexed { idx, label ->
                Text(
                    text = label,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (idx == values.lastIndex) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }
    }
}
