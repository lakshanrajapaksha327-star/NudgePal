package com.nudgepal.app.ui.screens.plan

import android.Manifest
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.nudgepal.app.data.entity.AppLimit
import com.nudgepal.app.domain.companion.CompanionMessages
import com.nudgepal.app.domain.companion.NudgeIntensity
import com.nudgepal.app.domain.companion.TaperPace
import com.nudgepal.app.domain.taper.TaperAction
import com.nudgepal.app.domain.taper.TaperWeekBar
import com.nudgepal.app.domain.usage.UsageRepository
import com.nudgepal.app.service.MonitorService
import com.nudgepal.app.ui.components.GlassCard
import com.nudgepal.app.ui.components.NudgeBackground
import com.nudgepal.app.ui.components.PillButton
import com.nudgepal.app.ui.components.PillButtonVariant
import com.nudgepal.app.ui.theme.NudgeColors
import com.nudgepal.app.ui.theme.NudgePalTheme
import com.nudgepal.app.util.TimeFormatters

@Composable
fun PlanScreen(
    state: PlanUiState,
    hasUsageAccess: Boolean = true,
    hasNotificationPermission: Boolean,
    onLoadInstalledApps: () -> Unit,
    onSetDailyGoal: (Int) -> Unit,
    onSetMonitoringEnabled: (Boolean) -> Unit,
    onSetPauseNudgesToday: (Boolean) -> Unit,
    onUpsertAppLimit: (packageName: String, appName: String, limitMin: Int) -> Unit,
    onToggleAppPause: (AppLimit, Boolean) -> Unit,
    onToggleAppTaper: (AppLimit, Boolean) -> Unit,
    onDeleteAppLimit: (String) -> Unit,
    onSetTaperPace: (TaperPace) -> Unit,
    onSetTaperTargetMinutes: (Int) -> Unit = {},
    onSetSmartAutoTaper: (Boolean) -> Unit,
    onSetWeekendLooser: (Boolean) -> Unit,
    onSetTaperPaused: (Boolean) -> Unit,
    onSetRecoveryMode: (NudgeIntensity) -> Unit,
    onAcceptProposal: () -> Unit,
    onDismissProposal: () -> Unit,
    onOpenUsagePermission: () -> Unit = {},
    onOpenOverlayPermission: () -> Unit,
    onSeedDebug: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showAppPicker by remember { mutableStateOf(false) }
    var editingApp by remember { mutableStateOf<Pair<String, String>?>(null) }
    var editingInitialMin by remember { mutableFloatStateOf(45f) }
    var showNotifDialog by remember { mutableStateOf(false) }

    fun startMonitoringIfPossible() {
        if (!hasUsageAccess) {
            Toast.makeText(
                context,
                context.getString(R.string.plan_monitoring_needs_usage),
                Toast.LENGTH_LONG
            ).show()
            onOpenUsagePermission()
            return
        }
        val started = MonitorService.start(context)
        if (started) {
            onSetMonitoringEnabled(true)
        } else {
            onSetMonitoringEnabled(false)
            Toast.makeText(
                context,
                context.getString(R.string.plan_monitoring_start_failed),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        startMonitoringIfPossible()
        if (!granted) {
            Toast.makeText(
                context,
                context.getString(R.string.permission_notif_title),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    fun enableMonitoringWithPermissionCheck() {
        if (!hasUsageAccess) {
            Toast.makeText(
                context,
                context.getString(R.string.plan_monitoring_needs_usage),
                Toast.LENGTH_LONG
            ).show()
            onOpenUsagePermission()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
            showNotifDialog = true
        } else {
            startMonitoringIfPossible()
        }
    }

    val whyText = state.settings.whyText.ifBlank {
        stringResource(CompanionMessages.whyChoiceLabelRes(state.settings.whyChoice))
    }

    NudgeBackground(modifier = modifier) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .align(Alignment.TopCenter)
                .statusBarsPadding(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Text(
                    text = stringResource(R.string.plan_title),
                    style = MaterialTheme.typography.headlineLarge,
                    color = NudgeColors.TextPrimary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.plan_why_quote, whyText),
                    style = MaterialTheme.typography.bodySmall,
                    color = NudgeColors.AccentLight
                )
            }

            // Daily Goal Card
            item {
                var sliderGoal by remember(state.settings.dailyGoalMinutes) {
                    mutableFloatStateOf(state.settings.dailyGoalMinutes.toFloat())
                }
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.plan_daily_goal_label),
                            style = MaterialTheme.typography.titleMedium,
                            color = NudgeColors.TextPrimary
                        )
                        Text(
                            text = TimeFormatters.formatDurationMinutes(sliderGoal.toInt()),
                            style = MaterialTheme.typography.titleLarge,
                            color = NudgeColors.AccentOrange
                        )
                    }
                    Slider(
                        value = sliderGoal,
                        onValueChange = { sliderGoal = it },
                        onValueChangeFinished = { onSetDailyGoal(sliderGoal.toInt()) },
                        valueRange = 30f..480f,
                        steps = 29,
                        colors = SliderDefaults.colors(
                            thumbColor = NudgeColors.AccentOrange,
                            activeTrackColor = NudgeColors.AccentOrange,
                            inactiveTrackColor = NudgeColors.TrackFill
                        ),
                        modifier = Modifier.testTag("plan_daily_goal_slider")
                    )
                }
            }

            // Monitoring & Pause-for-today controls
            item {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp)
                ) {
                    SwitchRow(
                        title = stringResource(R.string.plan_monitoring_title),
                        subtitle = stringResource(R.string.plan_monitoring_desc),
                        checked = state.settings.monitoringEnabled,
                        testTag = "plan_monitoring_switch",
                        onCheckedChange = { enable ->
                            if (enable) {
                                enableMonitoringWithPermissionCheck()
                            } else {
                                onSetMonitoringEnabled(false)
                                MonitorService.stop(context)
                            }
                        }
                    )
                    HorizontalDivider(
                        color = NudgeColors.GlassBorder,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                    SwitchRow(
                        title = stringResource(R.string.plan_pause_today_title),
                        subtitle = stringResource(R.string.plan_pause_today_desc),
                        checked = state.isNudgesPausedToday,
                        testTag = "plan_pause_today_switch",
                        onCheckedChange = onSetPauseNudgesToday
                    )
                }
            }

            // App Limits Section
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.plan_app_limits_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = NudgeColors.TextPrimary
                        )
                        TextButton(
                            onClick = {
                                onLoadInstalledApps()
                                showAppPicker = true
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("plan_add_app_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                tint = NudgeColors.AccentOrange,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.size(4.dp))
                            Text(
                                text = stringResource(R.string.plan_add_app),
                                color = NudgeColors.AccentOrange
                            )
                        }
                    }

                    if (state.appLimits.isEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.plan_no_limits_yet),
                            style = MaterialTheme.typography.bodySmall,
                            color = NudgeColors.TextSecondary
                        )
                    } else {
                        Spacer(modifier = Modifier.height(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            val today = java.time.LocalDate.now()
                            state.appLimits.forEach { limit ->
                                val activeGoal = com.nudgepal.app.domain.taper.TaperPlanner.effectiveAppGoalMinutes(
                                    limit = limit,
                                    date = today,
                                    weekendLooser = state.settings.weekendLooser
                                )
                                AppLimitItemRow(
                                    limit = limit,
                                    activeGoalMinutes = activeGoal,
                                    onEdit = {
                                        editingApp = limit.packageName to limit.appName
                                        editingInitialMin = limit.dailyLimitMin.toFloat()
                                    },
                                    onDelete = { onDeleteAppLimit(limit.packageName) },
                                    onTogglePause = { enabled ->
                                        if (enabled && !Settings.canDrawOverlays(context)) {
                                            onOpenOverlayPermission()
                                        }
                                        onToggleAppPause(limit, enabled)
                                    },
                                    onToggleTaper = { enabled -> onToggleAppTaper(limit, enabled) }
                                )
                            }
                        }
                    }
                }
            }

            // Pending weekly goal confirmation banner
            if (state.settings.hasPendingWeeklyProposal) {
                item {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        borderColor = NudgeColors.AccentOrange.copy(alpha = 0.55f)
                    ) {
                        Text(
                            text = stringResource(
                                R.string.plan_taper_pending_title,
                                TimeFormatters.formatDurationMinutes(state.settings.pendingWeeklyGoalMin)
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            color = NudgeColors.AccentLight
                        )
                        if (state.settings.pendingWeeklySummary.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = state.settings.pendingWeeklySummary,
                                style = MaterialTheme.typography.bodySmall,
                                color = NudgeColors.TextSecondary
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            PillButton(
                                text = stringResource(R.string.plan_taper_accept),
                                onClick = onAcceptProposal,
                                modifier = Modifier.weight(1f)
                            )
                            PillButton(
                                text = stringResource(R.string.plan_taper_keep),
                                onClick = onDismissProposal,
                                variant = PillButtonVariant.Secondary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Stage 5: Taper Plan Section
            item {
                val eval = state.taperEvaluation
                val actionLabel = when (eval.action) {
                    TaperAction.STEP_DOWN -> stringResource(R.string.plan_taper_action_step_down)
                    TaperAction.HOLD -> stringResource(R.string.plan_taper_action_hold)
                    TaperAction.EASE_UP -> stringResource(R.string.plan_taper_action_ease)
                    TaperAction.PAUSED -> stringResource(R.string.plan_taper_action_paused)
                    TaperAction.AT_TARGET -> stringResource(R.string.plan_taper_action_target)
                }

                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.TrendingDown,
                            contentDescription = null,
                            tint = NudgeColors.SuccessTeal,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = stringResource(R.string.plan_taper_heading),
                            style = MaterialTheme.typography.titleMedium,
                            color = NudgeColors.TextPrimary
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(
                            R.string.plan_taper_pace_line,
                            stringResource(CompanionMessages.paceTitleRes(state.settings.taperPace)),
                            state.settings.taperPace.weeklyReductionPercent
                        ) + " · $actionLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = NudgeColors.TextSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    // Pace selector chips
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TaperPace.entries.forEach { pace ->
                            val selected = state.settings.taperPace == pace
                            FilterChip(
                                selected = selected,
                                onClick = { onSetTaperPace(pace) },
                                label = { Text(stringResource(CompanionMessages.paceTitleRes(pace))) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = NudgeColors.AccentOrange,
                                    selectedLabelColor = NudgeColors.OnAccentDark,
                                    labelColor = NudgeColors.TextSecondary
                                ),
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    TaperBarChart(bars = eval.fiveWeekBars)
                }
            }

            // Cumulative saved card
            item {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = NudgeColors.SuccessTeal.copy(alpha = 0.35f)
                ) {
                    Text(
                        text = stringResource(
                            R.string.plan_taper_saved_card,
                            TimeFormatters.formatDurationMinutes(state.taperEvaluation.savedMinutesThisMonth)
                        ),
                        style = MaterialTheme.typography.titleLarge,
                        color = NudgeColors.SuccessTeal
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.plan_taper_saved_sub),
                        style = MaterialTheme.typography.bodySmall,
                        color = NudgeColors.TextSecondary
                    )
                }
            }

            // Taper rule rows
            item {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp)
                ) {
                    SwitchRow(
                        title = stringResource(R.string.plan_taper_auto),
                        subtitle = stringResource(R.string.plan_taper_auto_desc),
                        checked = state.settings.smartAutoTaper,
                        onCheckedChange = onSetSmartAutoTaper
                    )
                    HorizontalDivider(color = NudgeColors.GlassBorder, modifier = Modifier.padding(vertical = 8.dp))
                    SwitchRow(
                        title = stringResource(R.string.plan_taper_weekend),
                        subtitle = stringResource(R.string.plan_taper_weekend_desc),
                        checked = state.settings.weekendLooser,
                        onCheckedChange = onSetWeekendLooser
                    )
                    HorizontalDivider(color = NudgeColors.GlassBorder, modifier = Modifier.padding(vertical = 8.dp))
                    SwitchRow(
                        title = stringResource(R.string.plan_taper_pause),
                        subtitle = stringResource(R.string.plan_taper_pause_desc),
                        checked = state.settings.taperPaused,
                        onCheckedChange = onSetTaperPaused
                    )
                    HorizontalDivider(color = NudgeColors.GlassBorder, modifier = Modifier.padding(vertical = 10.dp))
                    var targetSlider by remember(state.settings.taperTargetMinutes) {
                        mutableFloatStateOf(state.settings.taperTargetMinutes.toFloat())
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.plan_taper_target_label),
                            style = MaterialTheme.typography.bodyMedium,
                            color = NudgeColors.TextPrimary
                        )
                        Text(
                            text = TimeFormatters.formatDurationMinutes(targetSlider.toInt()),
                            style = MaterialTheme.typography.titleSmall,
                            color = NudgeColors.SuccessTeal
                        )
                    }
                    Slider(
                        value = targetSlider,
                        onValueChange = { targetSlider = it },
                        onValueChangeFinished = { onSetTaperTargetMinutes(targetSlider.toInt()) },
                        valueRange = 15f..360f,
                        steps = 22,
                        colors = SliderDefaults.colors(
                            thumbColor = NudgeColors.SuccessTeal,
                            activeTrackColor = NudgeColors.SuccessTeal,
                            inactiveTrackColor = NudgeColors.TrackFill
                        ),
                        modifier = Modifier.testTag("plan_taper_target_slider")
                    )
                    HorizontalDivider(color = NudgeColors.GlassBorder, modifier = Modifier.padding(vertical = 8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.plan_taper_step_label),
                            style = MaterialTheme.typography.bodyMedium,
                            color = NudgeColors.TextPrimary
                        )
                        Text(
                            text = stringResource(R.string.plan_taper_step_value, state.taperEvaluation.weeklyStepMinutes),
                            style = MaterialTheme.typography.titleSmall,
                            color = NudgeColors.AccentLight
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.plan_taper_recovery_label),
                        style = MaterialTheme.typography.bodyMedium,
                        color = NudgeColors.TextPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NudgeIntensity.entries.forEach { mode ->
                            FilterChip(
                                selected = state.settings.recoveryMode == mode,
                                onClick = { onSetRecoveryMode(mode) },
                                label = { Text(stringResource(CompanionMessages.intensityTitleRes(mode))) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = NudgeColors.AccentOrange,
                                    selectedLabelColor = NudgeColors.OnAccentDark,
                                    labelColor = NudgeColors.TextSecondary
                                ),
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }
            }

            if (BuildConfig.DEBUG) {
                item {
                    PillButton(
                        text = stringResource(R.string.plan_debug_seed_button),
                        onClick = onSeedDebug,
                        variant = PillButtonVariant.Secondary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("plan_debug_seed_button")
                    )
                }
            }
        }
    }

    if (showNotifDialog) {
        AlertDialog(
            onDismissRequest = { showNotifDialog = false },
            containerColor = NudgeColors.BackgroundMid,
            title = {
                Text(
                    text = stringResource(R.string.permission_notif_title),
                    color = NudgeColors.TextPrimary
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.permission_notif_body),
                    color = NudgeColors.TextSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showNotifDialog = false
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                ) {
                    Text(stringResource(R.string.action_allow), color = NudgeColors.AccentOrange)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showNotifDialog = false
                        startMonitoringIfPossible()
                    }
                ) {
                    Text(stringResource(R.string.action_not_now), color = NudgeColors.TextSecondary)
                }
            }
        )
    }

    if (showAppPicker) {
        AppPickerDialog(
            apps = state.installedApps,
            isLoading = state.isLoadingApps,
            onDismiss = { showAppPicker = false },
            onSelect = { app ->
                showAppPicker = false
                editingApp = app.packageName to app.appName
                editingInitialMin = 45f
            }
        )
    }

    editingApp?.let { (pkg, name) ->
        var limitSlider by remember(pkg) { mutableFloatStateOf(editingInitialMin) }
        AlertDialog(
            onDismissRequest = { editingApp = null },
            containerColor = NudgeColors.BackgroundMid,
            title = {
                Text(
                    text = stringResource(R.string.plan_limit_dialog_title, name),
                    color = NudgeColors.TextPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.plan_limit_minutes, limitSlider.toInt()),
                        style = MaterialTheme.typography.titleLarge,
                        color = NudgeColors.AccentOrange
                    )
                    Slider(
                        value = limitSlider,
                        onValueChange = { limitSlider = it },
                        valueRange = 10f..240f,
                        steps = 22,
                        colors = SliderDefaults.colors(
                            thumbColor = NudgeColors.AccentOrange,
                            activeTrackColor = NudgeColors.AccentOrange,
                            inactiveTrackColor = NudgeColors.TrackFill
                        )
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onUpsertAppLimit(pkg, name, limitSlider.toInt())
                        editingApp = null
                    }
                ) {
                    Text(stringResource(R.string.action_save), color = NudgeColors.AccentOrange)
                }
            },
            dismissButton = {
                TextButton(onClick = { editingApp = null }) {
                    Text(stringResource(R.string.action_cancel), color = NudgeColors.TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = NudgeColors.TextPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = NudgeColors.TextSecondary
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = NudgeColors.OnAccentDark,
                checkedTrackColor = NudgeColors.AccentOrange,
                uncheckedThumbColor = NudgeColors.TextSecondary,
                uncheckedTrackColor = NudgeColors.TrackFill
            ),
            modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier
        )
    }
}

@Composable
private fun AppLimitItemRow(
    limit: AppLimit,
    activeGoalMinutes: Int,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onTogglePause: (Boolean) -> Unit,
    onToggleTaper: (Boolean) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(NudgeColors.SecondaryButtonFill, RoundedCornerShape(16.dp))
            .clickable(onClick = onEdit)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = limit.appName,
                    style = MaterialTheme.typography.titleSmall,
                    color = NudgeColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(
                        R.string.plan_app_limit_row_active,
                        TimeFormatters.formatDurationMinutes(limit.dailyLimitMin),
                        TimeFormatters.formatDurationMinutes(activeGoalMinutes)
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = NudgeColors.AccentLight
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = stringResource(R.string.action_delete),
                    tint = NudgeColors.TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = limit.pauseEnabled,
                onClick = { onTogglePause(!limit.pauseEnabled) },
                label = { Text(stringResource(R.string.plan_app_pause_toggle)) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = NudgeColors.SuccessTeal.copy(alpha = 0.25f),
                    selectedLabelColor = NudgeColors.SuccessTeal,
                    labelColor = NudgeColors.TextSecondary
                ),
                modifier = Modifier.heightIn(min = 48.dp)
            )
            FilterChip(
                selected = limit.taperEnabled,
                onClick = { onToggleTaper(!limit.taperEnabled) },
                label = { Text(stringResource(R.string.plan_app_taper_toggle)) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = NudgeColors.AccentOrange.copy(alpha = 0.25f),
                    selectedLabelColor = NudgeColors.AccentLight,
                    labelColor = NudgeColors.TextSecondary
                ),
                modifier = Modifier.heightIn(min = 48.dp)
            )
        }
    }
}

@Composable
private fun TaperBarChart(bars: List<TaperWeekBar>) {
    val description = stringResource(R.string.cd_taper_chart)
    val maxMin = (bars.maxOfOrNull { it.minutes } ?: 240).coerceAtLeast(60).toFloat()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = description }
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
        ) {
            val count = bars.size.coerceAtLeast(1)
            val gap = size.width * 0.05f
            val barWidth = (size.width - gap * (count + 1)) / count
            val chartBottom = size.height

            bars.forEachIndexed { index, bar ->
                val ratio = (bar.minutes / maxMin).coerceIn(0.12f, 1f)
                val barHeight = (chartBottom - 16f) * ratio
                val left = gap + index * (barWidth + gap)
                val top = chartBottom - barHeight

                val brush = when {
                    bar.isCurrentWeek -> Brush.verticalGradient(
                        listOf(NudgeColors.AccentLight, NudgeColors.AccentOrange)
                    )
                    bar.isTarget -> Brush.verticalGradient(
                        listOf(NudgeColors.SuccessTeal, NudgeColors.SuccessTeal.copy(alpha = 0.45f))
                    )
                    else -> Brush.verticalGradient(
                        listOf(NudgeColors.TrackFill.copy(alpha = 0.45f), NudgeColors.TrackFill)
                    )
                }

                drawRoundRect(
                    brush = brush,
                    topLeft = Offset(left, top),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(18f, 18f)
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            bars.forEach { bar ->
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = TimeFormatters.formatDurationMinutes(bar.minutes),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (bar.isCurrentWeek) NudgeColors.AccentLight else NudgeColors.TextSecondary,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = bar.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (bar.isCurrentWeek) NudgeColors.TextPrimary else NudgeColors.TextSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun AppPickerDialog(
    apps: List<UsageRepository.InstalledAppInfo>,
    isLoading: Boolean,
    onDismiss: () -> Unit,
    onSelect: (UsageRepository.InstalledAppInfo) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(apps, query) {
        if (query.isBlank()) apps
        else apps.filter {
            it.appName.contains(query, ignoreCase = true) ||
                it.packageName.contains(query, ignoreCase = true)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NudgeColors.BackgroundMid,
        title = {
            Text(
                text = stringResource(R.string.plan_picker_title),
                color = NudgeColors.TextPrimary
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(stringResource(R.string.plan_picker_search)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = stringResource(R.string.cd_search),
                            tint = NudgeColors.TextSecondary
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = NudgeColors.AccentOrange,
                        unfocusedBorderColor = NudgeColors.GlassBorder,
                        focusedTextColor = NudgeColors.TextPrimary,
                        unfocusedTextColor = NudgeColors.TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                if (isLoading) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = NudgeColors.AccentOrange)
                    }
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(filtered, key = { it.packageName }) { app ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clickable { onSelect(app) }
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = app.appName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = NudgeColors.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = app.packageName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = NudgeColors.TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close), color = NudgeColors.TextSecondary)
            }
        }
    )
}

@Preview(showBackground = true)
@Composable
private fun PlanScreenPreview() {
    NudgePalTheme {
        PlanScreen(
            state = PlanUiState(
                appLimits = listOf(
                    AppLimit("com.example.feed", "Social Feed", 45, 40, taperEnabled = true, pauseEnabled = true)
                )
            ),
            hasNotificationPermission = true,
            onLoadInstalledApps = {},
            onSetDailyGoal = {},
            onSetMonitoringEnabled = {},
            onSetPauseNudgesToday = {},
            onUpsertAppLimit = { _, _, _ -> },
            onToggleAppPause = { _, _ -> },
            onToggleAppTaper = { _, _ -> },
            onDeleteAppLimit = {},
            onSetTaperPace = {},
            onSetSmartAutoTaper = {},
            onSetWeekendLooser = {},
            onSetTaperPaused = {},
            onSetRecoveryMode = {},
            onAcceptProposal = {},
            onDismissProposal = {},
            onOpenOverlayPermission = {},
            onSeedDebug = {}
        )
    }
}
