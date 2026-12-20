package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.TrendingDown
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.engine.ReplacementActivityEngine
import com.example.domain.engine.TaperPlanner
import com.example.domain.model.HistoryRange
import com.example.domain.model.TaperPace
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.HourlyRhythmChart
import com.example.ui.components.SectionHeaderRow
import com.example.ui.components.TaperPlanBarChart
import com.example.ui.components.UsageAccessOnboardingCard
import com.example.ui.components.UsageAccessStatusPill
import com.example.ui.components.WeeklyComparisonChart
import com.example.ui.theme.LocalNudgeColors
import com.example.ui.viewmodel.NudgePalUiState
import kotlin.math.roundToInt

@Composable
fun InsightsScreen(
    state: NudgePalUiState,
    onSelectTaperPace: (TaperPace) -> Unit,
    onApplySuggestedGoal: (Int) -> Unit,
    onUpdateTargetUsage: (Int) -> Unit,
    onToggleTaperPaused: (Boolean) -> Unit,
    onToggleMaintainMode: (Boolean) -> Unit,
    onToggleExperiment: (String) -> Unit,
    onOpenAppDetail: (String) -> Unit,
    onEnableUsageAccess: () -> Unit,
    onRefreshUsage: () -> Unit,
    modifier: Modifier = Modifier
) {
    val prefs = state.preferences
    var selectedRange by remember { mutableStateOf(HistoryRange.WEEK) }

    val rangedStats = remember(state.dailyStatsHistory, selectedRange) {
        state.dailyStatsHistory.take(selectedRange.days).sortedBy { it.date }
    }
    val averageMillis = if (rangedStats.isEmpty()) 0L else rangedStats.sumOf { it.totalAppUsageMillis } / rangedStats.size
    val averageMins = (averageMillis / 60_000L).toInt()
    val interactiveAvgMins = if (rangedStats.isEmpty()) 0 else (rangedStats.sumOf { it.deviceInteractiveMillis } / rangedStats.size / 60_000L).toInt()

    val taperPlan = remember(prefs.baselineDailyMinutes, prefs.targetUsageMinutes, prefs.taperPace) {
        TaperPlanner.buildPlan(
            baselineMinutes = maxOf(prefs.baselineDailyMinutes, prefs.targetUsageMinutes),
            goalFloorMinutes = minOf(prefs.targetUsageMinutes, prefs.baselineDailyMinutes),
            pace = prefs.taperPace
        )
    }
    val adaptation = state.taperAdaptation
    val report = state.progressReport
    var targetDraft by remember(prefs.targetUsageMinutes) { mutableFloatStateOf(prefs.targetUsageMinutes.toFloat()) }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Insights & Progress",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    UsageAccessStatusPill(hasAccess = state.hasUsageAccess)
                }
            }

            if (!state.hasUsageAccess) {
                item {
                    UsageAccessOnboardingCard(
                        onEnableClick = onEnableUsageAccess,
                        onRefreshClick = onRefreshUsage
                    )
                }
            } else {
                // Range switcher: Day / Week / Month
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HistoryRange.entries.forEach { range ->
                            FilterChip(
                                selected = selectedRange == range,
                                onClick = { selectedRange = range },
                                label = { Text(range.label) },
                                modifier = Modifier.testTag("insights_range_${range.name.lowercase()}")
                            )
                        }
                    }
                }

                // Real Summary Card separating Foreground App Usage & Device Interactive Time
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(26.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, LocalNudgeColors.current.cardBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "${selectedRange.label}ly Average Snapshot",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${rangedStats.size} stored day(s) in local Room history",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Outlined.TrendingDown,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Text("Foreground apps", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            TaperPlanner.formatDuration(averageMins),
                                            style = MaterialTheme.typography.titleLarge,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                Surface(
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Text("Device interactive", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            TaperPlanner.formatDuration(interactiveAvgMins),
                                            style = MaterialTheme.typography.titleLarge,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Daily / Historical chart
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(26.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, LocalNudgeColors.current.cardBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = if (selectedRange == HistoryRange.DAY) "Today's 3-hour Rhythm" else "${selectedRange.label}ly Foreground History",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (selectedRange == HistoryRange.DAY) {
                                if (state.hourlyBreakdown.any { it.minutes > 0 }) {
                                    HourlyRhythmChart(points = state.hourlyBreakdown)
                                } else {
                                    EmptyStateCard(
                                        icon = Icons.Outlined.BarChart,
                                        title = "No hourly events yet",
                                        description = "Today's UsageEvents buckets will appear here as you use apps."
                                    )
                                }
                            } else if (rangedStats.isNotEmpty()) {
                                WeeklyComparisonChart(
                                    days = rangedStats,
                                    goalMinutes = prefs.dailyGoalMinutes
                                )
                            } else {
                                EmptyStateCard(
                                    icon = Icons.Outlined.BarChart,
                                    title = "No stored snapshots yet",
                                    description = "Refresh on Today to capture your first real daily snapshot."
                                )
                            }
                        }
                    }
                }
            }

            // Gradual Taper Plan
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(26.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, LocalNudgeColors.current.cardBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column {
                            Text(
                                text = "Slow & Steady Taper Plan",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${prefs.taperPace.summary} · Hold or ease anytime, never punish.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TaperPace.entries.forEach { pace ->
                                FilterChip(
                                    selected = prefs.taperPace == pace,
                                    onClick = { onSelectTaperPace(pace) },
                                    label = { Text(pace.label) },
                                    modifier = Modifier.testTag("taper_pace_${pace.name.lowercase()}")
                                )
                            }
                        }

                        TaperPlanBarChart(plan = taperPlan)

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Adaptive status: ${adaptation.action.replace('_', ' ')}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = adaptation.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                if ((adaptation.action == "STEP_DOWN" || adaptation.action == "EASE") &&
                                    adaptation.nextGoalMinutes != prefs.dailyGoalMinutes
                                ) {
                                    Button(
                                        onClick = { onApplySuggestedGoal(adaptation.nextGoalMinutes) },
                                        modifier = Modifier.testTag("apply_taper_goal_button"),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text("Apply ${TaperPlanner.formatDuration(adaptation.nextGoalMinutes)} goal")
                                    }
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Final target floor", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    TaperPlanner.formatDuration(((targetDraft / 15f).roundToInt() * 15).coerceIn(30, 480)),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Slider(
                                value = targetDraft,
                                onValueChange = { targetDraft = it },
                                onValueChangeFinished = {
                                    onUpdateTargetUsage(((targetDraft / 15f).roundToInt() * 15).coerceIn(30, 480))
                                },
                                valueRange = 30f..480f,
                                steps = 29
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Pause taper", style = MaterialTheme.typography.titleSmall)
                                Text("Hold your goal steady during busy weeks.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = prefs.taperPaused,
                                onCheckedChange = onToggleTaperPaused,
                                modifier = Modifier.testTag("taper_pause_switch")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Maintain mode", style = MaterialTheme.typography.titleSmall)
                                Text("Stay comfortably at your final target.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = prefs.maintainMode,
                                onCheckedChange = onToggleMaintainMode,
                                modifier = Modifier.testTag("taper_maintain_switch")
                            )
                        }
                    }
                }
            }

            // Progress Report (cumulative, never resets to zero)
            if (state.dailyStatsHistory.isNotEmpty()) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        color = LocalNudgeColors.current.warmAccentContainer.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, LocalNudgeColors.current.warmAccent.copy(alpha = 0.28f))
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Outlined.EmojiEvents, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                                Text("Progress Report", style = MaterialTheme.typography.titleMedium)
                            }
                            Text(
                                text = "A missed day never resets you to zero. ${state.daysUnderGoalThisWeek} of ${state.dailyStatsHistory.take(7).size} recent days under your goal.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text("Weekly avg", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(TaperPlanner.formatDuration(report.weeklyAvgMinutes), style = MaterialTheme.typography.titleMedium)
                                    }
                                }
                                Surface(
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text("Monthly avg", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(TaperPlanner.formatDuration(report.monthlyAvgMinutes), style = MaterialTheme.typography.titleMedium)
                                    }
                                }
                                Surface(
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text("Saved total", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(TaperPlanner.formatDuration(report.cumulativeMinutesReduced), style = MaterialTheme.typography.titleMedium, color = LocalNudgeColors.current.success)
                                    }
                                }
                            }
                            Text(
                                text = "Best week: ${report.bestWeekLabel} (${TaperPlanner.formatDuration(report.bestWeekAvgMinutes)}/day)",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (report.achievements.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    report.achievements.forEach { badge ->
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.CheckCircle,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                                tint = LocalNudgeColors.current.success
                                            )
                                            Text(badge, style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                state.dailyStatsHistory.take(7).reversed().forEach { day ->
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (day.goalAchieved) LocalNudgeColors.current.success
                                                    else MaterialTheme.colorScheme.surfaceVariant
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (day.goalAchieved) {
                                                Icon(
                                                    imageVector = Icons.Outlined.CheckCircle,
                                                    contentDescription = "${day.date} under goal",
                                                    tint = MaterialTheme.colorScheme.surface,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                        Text(day.date.takeLast(2), style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Top Applications breakdown
            if (state.topFiveApps.isNotEmpty()) {
                item { SectionHeaderRow(title = "Top Applications Today") }
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, LocalNudgeColors.current.cardBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            val total = state.totalMinutesToday.coerceAtLeast(1)
                            state.topFiveApps.take(5).forEach { app ->
                                val share = (app.usedMinutesToday.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                                val accent = Color(app.accentHex)
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onOpenAppDetail(app.packageName) }
                                        .padding(vertical = 4.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(app.appName, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            "${TaperPlanner.formatDuration(app.usedMinutesToday)} · ${(share * 100).toInt()}%",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { share },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(8.dp)
                                            .clip(RoundedCornerShape(50)),
                                        color = accent,
                                        trackColor = LocalNudgeColors.current.gaugeTrack,
                                        strokeCap = StrokeCap.Round
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item { SectionHeaderRow(title = "Gentle Experiments") }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ReplacementActivityEngine.environmentExperiments.forEach { exp ->
                        val active = exp.id in prefs.activeExperimentIds
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .clickable { onToggleExperiment(exp.id) },
                            shape = RoundedCornerShape(20.dp),
                            color = if (active) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.50f)
                            else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                1.dp,
                                if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                                else LocalNudgeColors.current.cardBorder
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = if (active) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                                    contentDescription = if (active) "Active experiment" else "Try experiment",
                                    tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(exp.title, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "${exp.description} · ${exp.impactNote}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}
