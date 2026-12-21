package com.nudgepal.app.ui.screens.home

import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.example.R
import com.nudgepal.app.data.datastore.UserSettings
import com.nudgepal.app.domain.companion.CompanionMessages
import com.nudgepal.app.domain.companion.CompanionPersonality
import com.nudgepal.app.domain.companion.WhyChoice
import com.nudgepal.app.domain.usage.AppUsageItem
import com.nudgepal.app.domain.usage.TodayUsageSnapshot
import com.nudgepal.app.ui.components.CompanionAvatar
import com.nudgepal.app.ui.components.ConfettiOverlay
import com.nudgepal.app.ui.components.GlassCard
import com.nudgepal.app.ui.components.NudgeBackground
import com.nudgepal.app.ui.components.PillButton
import com.nudgepal.app.ui.components.PillButtonVariant
import com.nudgepal.app.ui.components.UsageGauge
import com.nudgepal.app.ui.theme.NudgeColors
import com.nudgepal.app.ui.theme.NudgePalTheme
import com.nudgepal.app.util.TimeFormatters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: HomeUiState,
    onRefresh: () -> Unit,
    onGrantUsageAccess: () -> Unit,
    onRestartMonitor: () -> Unit = {},
    onOpenBatteryHelp: () -> Unit = {},
    onDismissGentleHelp: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val settings = state.settings
    val snapshot = (state.usageState as? HomeUsageState.Loaded)?.snapshot
    val hasData = snapshot != null
    val totalMin = snapshot?.totalMinutes ?: 0
    val today = java.time.LocalDate.now()
    val goalMin = com.nudgepal.app.domain.taper.TaperPlanner.effectiveGoalForDate(
        baseGoalMinutes = settings.dailyGoalMinutes,
        date = today,
        weekendLooser = settings.weekendLooser
    )
    val isQuiet = TimeFormatters.isQuietHoursNow(settings.quietStart, settings.quietEnd)
    val mood = CompanionMessages.moodForUsage(
        totalMinutes = totalMin,
        dailyGoalMinutes = goalMin,
        isQuietHours = isQuiet,
        hasUsageData = hasData,
        streakDays = state.streakDays
    )

    NudgeBackground(modifier = modifier) {
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .align(Alignment.TopCenter),
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = 16.dp,
                    bottom = 112.dp // Clear floating bottom pill nav
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header: Greeting + CompanionAvatar
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = stringResource(
                                    CompanionMessages.greetingRes(settings.personality),
                                    settings.nickname
                                ),
                                style = MaterialTheme.typography.headlineMedium,
                                color = NudgeColors.TextPrimary
                            )
                            StreakPill(
                                streakDays = state.streakDays,
                                bestWeekDays = state.consistency.bestWeekDays,
                                daysUnderGoalThisMonth = state.consistency.daysUnderGoalThisMonth
                            )
                        }
                        CompanionAvatar(size = 64.dp, mood = mood)
                    }
                }

                // Stage 7: Open-app companion check-in greeting (max once per 3h)
                if (state.companionGreeting.isNotBlank()) {
                    item {
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(14.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.home_greeting_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = NudgeColors.AccentLight
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = state.companionGreeting,
                                style = MaterialTheme.typography.bodyMedium,
                                color = NudgeColors.TextPrimary
                            )
                        }
                    }
                }

                // Stage 8: Gentle restart card if MonitorService was killed in background
                if (state.isMonitorLikelyKilled) {
                    item {
                        GlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("home_monitor_killed_card"),
                            borderColor = NudgeColors.AccentOrange.copy(alpha = 0.45f),
                            contentPadding = PaddingValues(16.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.home_monitor_killed_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = NudgeColors.AccentLight
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.home_monitor_killed_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = NudgeColors.TextSecondary
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                PillButton(
                                    text = stringResource(R.string.home_monitor_restart),
                                    onClick = onRestartMonitor,
                                    modifier = Modifier.weight(1f)
                                )
                                PillButton(
                                    text = stringResource(R.string.home_battery_tips),
                                    onClick = onOpenBatteryHelp,
                                    variant = PillButtonVariant.Secondary,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                // Stage 8: Soft "gentle help" card after repeated late-night use + negative reflections
                if (state.showGentleHelp) {
                    item {
                        GlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("home_gentle_help_card"),
                            borderColor = NudgeColors.SuccessTeal.copy(alpha = 0.45f),
                            contentPadding = PaddingValues(16.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.home_gentle_help_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = NudgeColors.SuccessTeal
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.home_gentle_help_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = NudgeColors.TextPrimary
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            PillButton(
                                text = stringResource(R.string.home_gentle_help_dismiss),
                                onClick = onDismissGentleHelp,
                                variant = PillButtonVariant.Secondary,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                // Gentle non-blocking permission card if Usage Access denied/revoked
                if (state.usageState is HomeUsageState.PermissionRequired) {
                    item {
                        GlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("home_permission_card"),
                            borderColor = NudgeColors.AccentOrange.copy(alpha = 0.45f),
                            contentPadding = PaddingValues(18.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = NudgeColors.AccentOrange,
                                    modifier = Modifier.size(24.dp)
                                )
                                Text(
                                    text = stringResource(R.string.home_permission_card_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = NudgeColors.TextPrimary
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.home_permission_card_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = NudgeColors.TextSecondary
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            PillButton(
                                text = stringResource(R.string.home_permission_card_action),
                                onClick = onGrantUsageAccess,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("home_grant_access_button")
                            )
                        }
                    }
                }

                // Half-circle gauge card
                item {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 18.dp)
                    ) {
                        val gaugeProgress = if (hasData) totalMin.toFloat() / goalMin.coerceAtLeast(1) else 0f
                        val primaryText = when (state.usageState) {
                            HomeUsageState.Loading -> "--"
                            HomeUsageState.PermissionRequired -> "--"
                            HomeUsageState.NoDataYet -> stringResource(R.string.home_no_data_title)
                            is HomeUsageState.Error -> "--"
                            is HomeUsageState.Loaded -> TimeFormatters.formatDurationMillis(snapshot!!.totalDurationMillis)
                        }
                        val screenSub = snapshot?.screenInteractiveDurationMillis?.takeIf { it >= 60_000L }
                            ?.let { TimeFormatters.formatDurationMillis(it) }
                        val secondaryText = if (screenSub != null) {
                            stringResource(
                                R.string.home_goal_subtitle_with_screen,
                                TimeFormatters.formatDurationMinutes(goalMin),
                                screenSub
                            )
                        } else {
                            stringResource(
                                R.string.home_goal_subtitle,
                                TimeFormatters.formatDurationMinutes(goalMin)
                            )
                        }
                        val statusText = when {
                            state.usageState is HomeUsageState.Loading -> stringResource(R.string.home_loading)
                            hasData && totalMin <= goalMin -> stringResource(
                                R.string.home_goal_remaining,
                                TimeFormatters.formatDurationMinutes(goalMin - totalMin)
                            )
                            hasData && totalMin > goalMin -> stringResource(
                                R.string.home_goal_over,
                                TimeFormatters.formatDurationMinutes(totalMin - goalMin)
                            )
                            else -> null
                        }
                        Box(modifier = Modifier.fillMaxWidth()) {
                            ConfettiOverlay(
                                visible = hasData && mood == com.nudgepal.app.domain.companion.CompanionMood.Celebrating,
                                modifier = Modifier.align(Alignment.TopCenter)
                            )
                            UsageGauge(
                                progress = gaugeProgress,
                                primaryLabel = primaryText,
                                secondaryLabel = secondaryText,
                                statusLabel = statusText
                            )
                        }
                    }
                }

                // Three stat cards: Pickups, Mindful pauses, Care tasks
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val pickupsLabel = if (snapshot?.pickupsAreScreenInteractive == false) {
                            stringResource(R.string.home_stat_app_opens)
                        } else {
                            stringResource(R.string.home_stat_pickups)
                        }
                        StatMiniCard(
                            icon = Icons.Rounded.PhoneAndroid,
                            value = snapshot?.pickups?.toString() ?: stringResource(R.string.home_stat_no_data),
                            label = pickupsLabel,
                            tint = NudgeColors.AccentLight,
                            modifier = Modifier.weight(1f)
                        )
                        StatMiniCard(
                            icon = Icons.Rounded.SelfImprovement,
                            value = state.pausesToday.toString(),
                            label = stringResource(R.string.home_stat_pauses),
                            tint = NudgeColors.SuccessTeal,
                            modifier = Modifier.weight(1f)
                        )
                        val careTasksValue = if (state.totalTasksToday > 0) {
                            "${state.completedTasksToday}/${state.totalTasksToday}"
                        } else {
                            stringResource(R.string.home_stat_no_data)
                        }
                        StatMiniCard(
                            icon = Icons.Rounded.CheckCircleOutline,
                            value = careTasksValue,
                            label = stringResource(R.string.home_stat_tasks),
                            tint = NudgeColors.CompanionYellow,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Focus apps section OR explicit "No data yet" / error card
                when (val usage = state.usageState) {
                    is HomeUsageState.Loaded -> {
                        item {
                            GlassCard(
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(18.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.home_focus_apps_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = NudgeColors.TextPrimary
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                                val maxDuration = usage.snapshot.apps.firstOrNull()?.durationMillis?.coerceAtLeast(1L) ?: 1L
                                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                    state.topThreeApps.forEach { app ->
                                        val limit = state.limitsByPackage[app.packageName]
                                        val effectiveLimit = limit?.let {
                                            com.nudgepal.app.domain.taper.TaperPlanner.effectiveAppGoalMinutes(
                                                limit = it,
                                                date = today,
                                                weekendLooser = settings.weekendLooser
                                            )
                                        }
                                        val fraction = if (effectiveLimit != null && effectiveLimit > 0) {
                                            (app.usedMinutes.toFloat() / effectiveLimit.toFloat()).coerceIn(0.05f, 1f)
                                        } else {
                                            (app.durationMillis.toFloat() / maxDuration.toFloat()).coerceIn(0.05f, 1f)
                                        }
                                        FocusAppRow(
                                            app = app,
                                            barFraction = fraction,
                                            limitMinutes = effectiveLimit
                                        )
                                    }
                                }
                            }
                        }
                    }
                    HomeUsageState.NoDataYet -> {
                        item {
                            GlassCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("home_no_data_card"),
                                contentPadding = PaddingValues(18.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.home_no_data_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = NudgeColors.TextPrimary
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = stringResource(R.string.home_no_data_body),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NudgeColors.TextSecondary
                                )
                            }
                        }
                    }
                    is HomeUsageState.Error -> {
                        item {
                            GlassCard(
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(18.dp)
                            ) {
                                Text(
                                    text = usage.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NudgeColors.AccentLight
                                )
                            }
                        }
                    }
                    HomeUsageState.Loading, HomeUsageState.PermissionRequired -> Unit
                }

                // Subtle "My why" card echoing the user's own words
                item {
                    val choiceLabel = stringResource(CompanionMessages.whyChoiceLabelRes(settings.whyChoice))
                    val displayWhy = settings.whyText.ifBlank { choiceLabel }
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(16.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.home_my_why_label),
                            style = MaterialTheme.typography.labelSmall,
                            color = NudgeColors.AccentLight
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = displayWhy,
                            style = MaterialTheme.typography.bodyMedium,
                            color = NudgeColors.TextPrimary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StreakPill(
    streakDays: Int,
    bestWeekDays: Int,
    daysUnderGoalThisMonth: Int
) {
    val label = when {
        bestWeekDays > 0 || daysUnderGoalThisMonth > 0 ->
            stringResource(R.string.home_best_week, bestWeekDays, daysUnderGoalThisMonth)
        streakDays == 1 -> stringResource(R.string.home_streak_one)
        streakDays > 1 -> stringResource(R.string.home_streak_many, streakDays)
        else -> stringResource(R.string.home_streak_zero)
    }
    Surface(
        shape = RoundedCornerShape(50),
        color = NudgeColors.SuccessTeal.copy(alpha = 0.14f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.LocalFireDepartment,
                contentDescription = null,
                tint = if (streakDays > 0) NudgeColors.AccentOrange else NudgeColors.SuccessTeal,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = NudgeColors.SuccessTeal
            )
        }
    }
}

@Composable
private fun StatMiniCard(
    icon: ImageVector,
    value: String,
    label: String,
    tint: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    GlassCard(
        modifier = modifier,
        cornerRadius = 20.dp,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            color = NudgeColors.TextPrimary,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = NudgeColors.TextSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun FocusAppRow(
    app: AppUsageItem,
    barFraction: Float,
    limitMinutes: Int? = null
) {
    val iconBitmap = remember(app.icon) {
        drawableToImageBitmapOrNull(app.icon)
    }
    val opensText = if (app.openCount == 1) {
        stringResource(R.string.home_focus_apps_one_open)
    } else {
        stringResource(R.string.home_focus_apps_opens, app.openCount)
    }
    val durationLabel = if (limitMinutes != null && limitMinutes > 0) {
        stringResource(
            R.string.home_focus_apps_limit,
            TimeFormatters.formatDurationMillis(app.durationMillis),
            TimeFormatters.formatDurationMinutes(limitMinutes)
        )
    } else {
        TimeFormatters.formatDurationMillis(app.durationMillis)
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(NudgeColors.SecondaryButtonFill),
            contentAlignment = Alignment.Center
        ) {
            if (iconBitmap != null) {
                Image(
                    bitmap = iconBitmap,
                    contentDescription = app.appName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Apps,
                    contentDescription = app.appName,
                    tint = NudgeColors.TextSecondary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = app.appName,
                    style = MaterialTheme.typography.titleSmall,
                    color = NudgeColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = durationLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = NudgeColors.AccentLight
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(NudgeColors.TrackFill)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(barFraction)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(
                            Brush.horizontalGradient(
                                listOf(NudgeColors.SuccessTeal, NudgeColors.AccentOrange)
                            )
                        )
                )
            }
            Text(
                text = opensText,
                style = MaterialTheme.typography.labelSmall,
                color = NudgeColors.TextSecondary
            )
        }
    }
}

private fun drawableToImageBitmapOrNull(drawable: Drawable?) = runCatching {
    drawable?.toBitmap(width = 96, height = 96)?.asImageBitmap()
}.getOrNull()

@Preview(showBackground = true)
@Composable
private fun HomeScreenLoadedPreview() {
    NudgePalTheme {
        HomeScreen(
            state = HomeUiState(
                settings = UserSettings(
                    onboardingDone = true,
                    nickname = "Chief",
                    personality = CompanionPersonality.CHEERFUL_BUDDY,
                    whyChoice = WhyChoice.RESTFUL_SLEEP,
                    whyText = "More quiet reading before bed."
                ),
                consistency = com.nudgepal.app.data.repository.ConsistencySummary(
                    streakDays = 4,
                    bestWeekDays = 5,
                    daysUnderGoalThisMonth = 11
                ),
                pausesToday = 3,
                completedTasksToday = 2,
                totalTasksToday = 3,
                usageState = HomeUsageState.Loaded(
                    TodayUsageSnapshot(
                        dateKey = "2026-12-20",
                        totalMinutes = 142,
                        totalDurationMillis = 142L * 60_000L,
                        pickups = 34,
                        pickupsAreScreenInteractive = true,
                        apps = listOf(
                            AppUsageItem("com.example.feed", "Social Feed", 68L * 60_000L, 14),
                            AppUsageItem("com.example.video", "Video Stream", 44L * 60_000L, 5),
                            AppUsageItem("com.example.chat", "Messenger", 30L * 60_000L, 12)
                        ),
                        capturedAtMillis = 0L
                    )
                )
            ),
            onRefresh = {},
            onGrantUsageAccess = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun HomeScreenPermissionPreview() {
    NudgePalTheme {
        HomeScreen(
            state = HomeUiState(
                settings = UserSettings(onboardingDone = true, nickname = "Chief"),
                usageState = HomeUsageState.PermissionRequired
            ),
            onRefresh = {},
            onGrantUsageAccess = {}
        )
    }
}
