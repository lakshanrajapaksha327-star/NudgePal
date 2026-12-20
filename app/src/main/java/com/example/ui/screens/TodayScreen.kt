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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.engine.CompanionEngine
import com.example.domain.engine.TaperPlanner
import com.example.domain.model.ReminderCategory
import com.example.ui.components.AppUsageRow
import com.example.ui.components.CompanionAvatar
import com.example.ui.components.CompanionSpeechBubble
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MetricMiniTile
import com.example.ui.components.SectionHeaderRow
import com.example.ui.components.UsageAccessOnboardingCard
import com.example.ui.components.UsageAccessStatusPill
import com.example.ui.components.UsageArcGauge
import com.example.ui.theme.LocalNudgeColors
import com.example.ui.viewmodel.NudgePalUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun TodayScreen(
    state: NudgePalUiState,
    onOpenCompanion: () -> Unit,
    onOpenApps: () -> Unit,
    onOpenAppDetail: (String) -> Unit,
    onOpenSchedule: () -> Unit,
    onOpenInsights: () -> Unit,
    onOpenPausePreview: () -> Unit,
    onEnableUsageAccess: () -> Unit,
    onRefreshUsage: () -> Unit,
    onUpdateDailyGoal: (Int) -> Unit,
    onCompleteNextReminder: () -> Unit,
    onTogglePauseCoaching: () -> Unit,
    modifier: Modifier = Modifier
) {
    val todayLabel = remember {
        SimpleDateFormat("EEEE, MMMM d", Locale.getDefault()).format(Date())
    }
    var showGoalDialog by remember { mutableStateOf(false) }

    val prefs = state.preferences
    val remainingMinutes = prefs.dailyGoalMinutes - state.totalMinutesToday
    val greeting = CompanionEngine.greeting(
        personality = prefs.personality,
        userName = prefs.userName,
        daysUnderGoal = state.daysUnderGoalThisWeek,
        coachingPaused = prefs.coachingPausedToday
    )
    val motivation = CompanionEngine.dailyMotivation(
        personality = prefs.personality,
        remainingMinutes = remainingMinutes,
        statedWhy = prefs.statedWhy
    )

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = todayLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Hi, ${prefs.userName}",
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(
                            onClick = onRefreshUsage,
                            modifier = Modifier.testTag("today_refresh_usage")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = "Refresh real usage stats",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        IconButton(
                            onClick = onOpenSchedule,
                            modifier = Modifier.testTag("today_reminders_icon")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.NotificationsActive,
                                contentDescription = "Open reminders",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Surface(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onOpenCompanion)
                                .testTag("today_companion_button"),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                CompanionAvatar(
                                    mood = state.activeMood,
                                    size = 44.dp,
                                    showGlow = false
                                )
                            }
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    UsageAccessStatusPill(hasAccess = state.hasUsageAccess)
                    if (prefs.coachingPausedToday) {
                        TextButton(onClick = onTogglePauseCoaching) {
                            Text("Resume coaching")
                        }
                    } else {
                        TextButton(
                            onClick = onTogglePauseCoaching,
                            modifier = Modifier.testTag("today_pause_coaching")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PauseCircle,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Pause today", style = MaterialTheme.typography.labelLarge)
                        }
                    }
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
                // Hero Mindful Balance Gauge Card with DISTINCT Foreground App vs Interactive Time
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(28.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, LocalNudgeColors.current.cardBorder),
                        tonalElevation = 1.dp
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f),
                                            MaterialTheme.colorScheme.surface
                                        )
                                    )
                                )
                                .padding(20.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = "Foreground App Usage",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = if (remainingMinutes >= 0) {
                                                "${TaperPlanner.formatDuration(remainingMinutes)} buffer remaining"
                                            } else {
                                                "${TaperPlanner.formatDuration(-remainingMinutes)} past goal · no stress"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (remainingMinutes >= 0) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.tertiary
                                            }
                                        )
                                    }
                                    FilledTonalButton(
                                        onClick = { showGoalDialog = true },
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("today_edit_goal_button"),
                                        shape = RoundedCornerShape(14.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Edit,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Goal", style = MaterialTheme.typography.labelLarge)
                                    }
                                }

                                UsageArcGauge(
                                    usedMinutes = state.totalMinutesToday,
                                    goalMinutes = prefs.dailyGoalMinutes,
                                    subtitle = "of ${TaperPlanner.formatDuration(prefs.dailyGoalMinutes)} daily goal"
                                )

                                // Distinct metrics: Device Interactive Time (separate!), Pickups, Care
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    MetricMiniTile(
                                        label = "Interactive",
                                        value = TaperPlanner.formatDuration(state.deviceInteractiveMinutesToday),
                                        icon = Icons.Outlined.PhoneAndroid,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    MetricMiniTile(
                                        label = "Launches",
                                        value = "${state.totalOpensToday} opens",
                                        icon = Icons.Outlined.TouchApp,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    MetricMiniTile(
                                        label = "Care",
                                        value = "${state.completedCareTasks}/${state.totalActiveCareTasks}",
                                        icon = Icons.Outlined.CheckCircle,
                                        tint = MaterialTheme.colorScheme.tertiary,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                CompanionSpeechBubble(
                    message = "$greeting\n$motivation",
                    mood = state.activeMood,
                    onClick = onOpenCompanion,
                    modifier = Modifier.testTag("today_companion_bubble")
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenSchedule,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("quick_reminders_button"),
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AccessTime,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Reminders", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = onOpenApps,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("quick_limits_button"),
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Tune,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("App Limits", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    FilledTonalButton(
                        onClick = onOpenPausePreview,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("quick_pause_preview_button"),
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Pause", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            // Next upcoming reminder
            item {
                val next = state.nextUpcomingReminder
                if (next != null) {
                    val isMed = next.categoryEnum == ReminderCategory.MEDICATION
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .clickable(onClick = onOpenSchedule),
                        shape = RoundedCornerShape(22.dp),
                        color = if (isMed) {
                            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.58f)
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.52f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (isMed) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.28f)
                            else MaterialTheme.colorScheme.secondary.copy(alpha = 0.22f)
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        if (isMed) MaterialTheme.colorScheme.tertiary
                                        else MaterialTheme.colorScheme.secondary
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isMed) Icons.Outlined.Medication else Icons.Outlined.AccessTime,
                                    contentDescription = next.categoryEnum.label,
                                    tint = MaterialTheme.colorScheme.surface
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Up next · ${next.formattedTime}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = next.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Button(
                                onClick = onCompleteNextReminder,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("today_complete_next_reminder"),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isMed) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary
                                )
                            ) {
                                Text(if (isMed) "Taken" else "Done")
                            }
                        }
                    }
                }
            }

            if (state.dailyStatsHistory.isNotEmpty()) {
                item {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .clickable(onClick = onOpenInsights),
                        shape = RoundedCornerShape(22.dp),
                        color = LocalNudgeColors.current.successContainer.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, LocalNudgeColors.current.success.copy(alpha = 0.25f))
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(LocalNudgeColors.current.success.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.EmojiEvents,
                                    contentDescription = "Daily achievement",
                                    tint = LocalNudgeColors.current.success
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${state.daysUnderGoalThisWeek} of ${state.dailyStatsHistory.take(7).size} recorded days under goal",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = LocalNudgeColors.current.onSuccessContainer
                                )
                                Text(
                                    text = "Stored locally from real Android usage snapshots.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LocalNudgeColors.current.onSuccessContainer.copy(alpha = 0.85f)
                                )
                            }
                        }
                    }
                }
            }

            item {
                SectionHeaderRow(
                    title = "Top 5 Apps Today",
                    actionLabel = "See all",
                    onActionClick = onOpenApps
                )
            }

            item {
                if (state.topFiveApps.isEmpty()) {
                    EmptyStateCard(
                        icon = Icons.Outlined.PhoneAndroid,
                        title = if (state.hasUsageAccess) "No app usage recorded yet today" else "Waiting for Usage Access",
                        description = if (state.hasUsageAccess) {
                            "Once you use apps on this device today, they will appear here automatically."
                        } else {
                            "Enable Usage Access above to view your real top applications. NudgePal never displays fake statistics."
                        },
                        actionLabel = if (state.hasUsageAccess) "Refresh" else "Enable Usage Access",
                        onActionClick = if (state.hasUsageAccess) onRefreshUsage else onEnableUsageAccess
                    )
                } else {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, LocalNudgeColors.current.cardBorder)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                            state.topFiveApps.forEachIndexed { index, app ->
                                AppUsageRow(
                                    app = app,
                                    compact = true,
                                    onClick = { onOpenAppDetail(app.packageName) }
                                )
                                if (index < state.topFiveApps.lastIndex) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = 6.dp),
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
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

    if (showGoalDialog) {
        var sliderMinutes by remember(prefs.dailyGoalMinutes) {
            mutableFloatStateOf(prefs.dailyGoalMinutes.toFloat())
        }
        AlertDialog(
            onDismissRequest = { showGoalDialog = false },
            title = { Text("Daily screen-time goal", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Choose a pace that feels realistic and kind. You can adjust this anytime.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = TaperPlanner.formatDuration((sliderMinutes / 15f).roundToInt() * 15),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Slider(
                        value = sliderMinutes,
                        onValueChange = { sliderMinutes = it },
                        valueRange = 60f..480f,
                        steps = 27
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("1h", style = MaterialTheme.typography.labelSmall)
                        Text("8h", style = MaterialTheme.typography.labelSmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val rounded = ((sliderMinutes / 15f).roundToInt() * 15).coerceIn(30, 720)
                        onUpdateDailyGoal(rounded)
                        showGoalDialog = false
                    }
                ) {
                    Text("Save Goal")
                }
            },
            dismissButton = {
                TextButton(onClick = { showGoalDialog = false }) { Text("Cancel") }
            }
        )
    }
}
