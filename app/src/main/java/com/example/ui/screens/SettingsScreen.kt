package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BubbleChart
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.SelfImprovement
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.engine.TaperPlanner
import com.example.domain.model.CompanionPersonality
import com.example.domain.model.NudgeIntensity
import com.example.domain.model.ThemePreference
import com.example.ui.components.NudgeConfirmDialog
import com.example.ui.theme.LocalNudgeColors
import com.example.ui.viewmodel.NudgePalUiState
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    state: NudgePalUiState,
    hasNotificationPermission: Boolean,
    canScheduleExactAlarms: Boolean,
    canDrawOverlays: Boolean,
    onEnableUsageAccess: () -> Unit,
    onRequestExactAlarmAccess: () -> Unit,
    onRequestOverlayAccess: () -> Unit,
    onUpdateUserName: (String) -> Unit,
    onUpdateDailyGoal: (Int) -> Unit,
    onUpdateTheme: (ThemePreference) -> Unit,
    onUpdatePersonality: (CompanionPersonality) -> Unit,
    onUpdateIntensity: (NudgeIntensity) -> Unit,
    onUpdateWarningPercent: (Int) -> Unit,
    onUpdateLongSessionMinutes: (Int) -> Unit,
    onUpdateSnoozeDuration: (Int) -> Unit,
    onUpdateMaxNudgesPerHour: (Int) -> Unit,
    onUpdateMaxNudgesPerDay: (Int) -> Unit,
    onToggleCoachingPaused: (Boolean) -> Unit,
    onToggleNotifications: (Boolean) -> Unit,
    onToggleMedPriority: (Boolean) -> Unit,
    onToggleQuietHours: (Boolean) -> Unit,
    onToggleFloatingBubble: (Boolean) -> Unit,
    onToggleSessionMonitor: (Boolean) -> Unit,
    onToggleAiCompanion: (Boolean) -> Unit,
    onToggleLocalOnlyPrivacy: (Boolean) -> Unit,
    onDeleteAllData: () -> Unit,
    onOpenCompanion: () -> Unit,
    modifier: Modifier = Modifier
) {
    val prefs = state.preferences
    var showNameDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showEthicsDialog by remember { mutableStateOf(false) }
    var notifGrantedLocal by remember(hasNotificationPermission) { mutableStateOf(hasNotificationPermission) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notifGrantedLocal = granted
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Column {
                    Text(
                        text = "Profile & Settings",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Transparent controls over every limit, reminder, and permission.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Permissions — live real status!
            item {
                SettingsSectionCard(
                    title = "Permissions",
                    icon = Icons.Outlined.Security
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Usage Access (UsageStatsManager)", style = MaterialTheme.typography.titleSmall)
                            Text(
                                if (state.hasUsageAccess) "Granted — tracking real foreground app usage locally."
                                else "Needed to read real app usage and launch counts.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (state.hasUsageAccess) {
                            StatusChip("Granted", positive = true)
                        } else {
                            TextButton(onClick = onEnableUsageAccess) { Text("Enable") }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Notifications (POST_NOTIFICATIONS)", style = MaterialTheme.typography.titleSmall)
                            Text(
                                if (notifGrantedLocal) "Granted — can deliver gentle limit check-ins."
                                else "Allow to receive Level 1/2/3 limit notifications.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (notifGrantedLocal) {
                            StatusChip("Granted", positive = true)
                        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            TextButton(onClick = {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }) { Text("Allow") }
                        } else {
                            StatusChip("System", positive = false)
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Exact Alarms (SCHEDULE_EXACT_ALARM)", style = MaterialTheme.typography.titleSmall)
                            Text(
                                if (canScheduleExactAlarms) "Granted — priority reminders can fire precisely on time."
                                else "Optional. Falls back to battery-friendly inexact reminders.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (canScheduleExactAlarms) {
                            StatusChip("Granted", positive = true)
                        } else {
                            TextButton(onClick = onRequestExactAlarmAccess) { Text("Allow") }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Display Over Apps (Optional Bubble)", style = MaterialTheme.typography.titleSmall)
                            Text(
                                if (canDrawOverlays) "Granted — you can turn on the tucked floating companion bubble."
                                else "Needed only if you choose to enable the floating bubble.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (canDrawOverlays) {
                            StatusChip("Granted", positive = true)
                        } else {
                            TextButton(onClick = onRequestOverlayAccess) { Text("Allow") }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("USE_EXACT_ALARM / Accessibility / All Packages", style = MaterialTheme.typography.titleSmall)
                            StatusChip("Not used", positive = false)
                        }
                        Text(
                            "Intentionally excluded to protect your privacy and battery.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // General & Daily Goal
            item {
                SettingsSectionCard(
                    title = "General & Screen-Time Goal",
                    icon = Icons.Outlined.Timer
                ) {
                    SettingsActionRow(
                        title = "Display name",
                        subtitle = prefs.userName,
                        actionLabel = "Edit",
                        onClick = { showNameDialog = true }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    SliderSettingRow(
                        label = "Overall daily screen-time goal",
                        valueLabel = TaperPlanner.formatDuration(prefs.dailyGoalMinutes),
                        value = prefs.dailyGoalMinutes.toFloat(),
                        range = 60f..480f,
                        steps = 27,
                        onFinish = { onUpdateDailyGoal(((it / 15f).roundToInt() * 15).coerceIn(30, 720)) }
                    )
                    SliderSettingRow(
                        label = "Warning threshold (Level 1)",
                        valueLabel = "${prefs.warningPercent}%",
                        value = prefs.warningPercent.toFloat(),
                        range = 50f..90f,
                        steps = 7,
                        onFinish = { onUpdateWarningPercent((it / 5f).roundToInt() * 5) }
                    )
                    SliderSettingRow(
                        label = "Long-session warning",
                        valueLabel = "${prefs.longSessionWarningMinutes}m",
                        value = prefs.longSessionWarningMinutes.toFloat(),
                        range = 10f..60f,
                        steps = 9,
                        onFinish = { onUpdateLongSessionMinutes((it / 5f).roundToInt() * 5) }
                    )
                    SliderSettingRow(
                        label = "Default snooze duration",
                        valueLabel = "${prefs.snoozeDurationMinutes}m",
                        value = prefs.snoozeDurationMinutes.toFloat(),
                        range = 5f..30f,
                        steps = 4,
                        onFinish = { onUpdateSnoozeDuration((it / 5f).roundToInt() * 5) }
                    )
                }
            }

            // Appearance
            item {
                SettingsSectionCard(title = "Appearance", icon = Icons.Outlined.Palette) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemePreference.entries.forEach { theme ->
                            FilterChip(
                                selected = prefs.themePreference == theme,
                                onClick = { onUpdateTheme(theme) },
                                label = { Text(theme.label) },
                                modifier = Modifier.testTag("theme_chip_${theme.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            // Notification & NudgeGovernor rules
            item {
                SettingsSectionCard(
                    title = "Nudge Governor & Quiet Hours",
                    icon = Icons.Outlined.Notifications
                ) {
                    SettingsSwitchRow(
                        title = "Allow coaching notifications",
                        subtitle = "Regular notifications only — no intrusive overlays.",
                        checked = prefs.notificationsEnabled,
                        onCheckedChange = onToggleNotifications
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    SettingsSwitchRow(
                        title = "Prioritize medication reminders",
                        subtitle = "Never suppressed by screen-time back-off.",
                        checked = prefs.medicationAlertsPriority,
                        onCheckedChange = onToggleMedPriority
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    SettingsSwitchRow(
                        title = "Respect quiet hours (${prefs.quietHoursStart} – ${prefs.quietHoursEnd})",
                        subtitle = "No habit-coaching nudges during sleep hours.",
                        checked = prefs.quietHoursEnabled,
                        onCheckedChange = onToggleQuietHours
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    SliderSettingRow(
                        label = "Max coaching nudges per hour",
                        valueLabel = "${prefs.maxNudgesPerHour}",
                        value = prefs.maxNudgesPerHour.toFloat(),
                        range = 1f..6f,
                        steps = 4,
                        onFinish = { onUpdateMaxNudgesPerHour(it.roundToInt()) }
                    )
                    SliderSettingRow(
                        label = "Max coaching nudges per day",
                        valueLabel = "${prefs.maxNudgesPerDay}",
                        value = prefs.maxNudgesPerDay.toFloat(),
                        range = 1f..15f,
                        steps = 13,
                        onFinish = { onUpdateMaxNudgesPerDay(it.roundToInt()) }
                    )
                }
            }

            // Companion Preferences
            item {
                SettingsSectionCard(title = "Companion Preferences", icon = Icons.Outlined.SelfImprovement) {
                    SettingsSwitchRow(
                        title = "Pause screen-time coaching today",
                        subtitle = "Auto-resets tomorrow morning.",
                        checked = prefs.coachingPausedToday,
                        onCheckedChange = onToggleCoachingPaused,
                        testTag = "settings_pause_coaching_switch"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CompanionPersonality.entries.forEach { p ->
                            FilterChip(
                                selected = prefs.personality == p,
                                onClick = { onUpdatePersonality(p) },
                                label = { Text(p.displayName.substringBefore(" ")) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NudgeIntensity.entries.forEach { intensity ->
                            FilterChip(
                                selected = prefs.nudgeIntensity == intensity,
                                onClick = { onUpdateIntensity(intensity) },
                                label = { Text(intensity.label) }
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onOpenCompanion,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Open Companion & edit \"My Why\"")
                    }
                }
            }

            // Transparent Nudge Log Viewer
            if (state.nudgeLogs.isNotEmpty()) {
                item {
                    SettingsSectionCard(title = "Recent Nudge Log", icon = Icons.Outlined.History) {
                        state.nudgeLogs.take(5).forEach { log ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${log.packageName.substringAfterLast('.')} · L${log.nudgeLevel}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    text = log.response,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            // Floating Companion Bubble (real WindowManager overlay)
            item {
                SettingsSectionCard(title = "Floating Companion Bubble", icon = Icons.Outlined.BubbleChart) {
                    Text(
                        text = "An optional draggable companion peeking gently along your screen edge (~38% visible). Tap it anytime for screen-time balance, top 3 apps, and your next reminder.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!canDrawOverlays) {
                        OutlinedButton(
                            onClick = onRequestOverlayAccess,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("settings_enable_overlay_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("Enable Overlay Access")
                        }
                    }
                    SettingsSwitchRow(
                        title = "Show floating bubble",
                        subtitle = if (canDrawOverlays) "Syncs live with your local Room usage and reminders."
                        else "Grant Overlay Access above first.",
                        checked = prefs.floatingBubbleEnabled && canDrawOverlays,
                        onCheckedChange = onToggleFloatingBubble,
                        testTag = "settings_floating_bubble_switch"
                    )
                }
            }

            // Stage 8 Optional Selected-App Session Detection (best-effort UsageEvents)
            item {
                val monitoredCount = state.apps.count { it.monitoringEnabled || it.curiousPauseEnabled }
                SettingsSectionCard(title = "Optional Session Awareness", icon = Icons.Outlined.History) {
                    Text(
                        text = "Best-effort foreground awareness for $monitoredCount selected app${if (monitoredCount == 1) "" else "s"} using Android UsageEvents. Starts only when you turn it on, pauses while the screen is off, and shows a Stop button in the status notification.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Platform limit: UsageEvents is not instant pre-launch blocking, and NudgePal never uses AccessibilityService or prevents you from using an app.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!state.hasUsageAccess) {
                        OutlinedButton(
                            onClick = onEnableUsageAccess,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("Enable Usage Access First")
                        }
                    }
                    SettingsSwitchRow(
                        title = "Enable session awareness service",
                        subtitle = if (!state.hasUsageAccess) {
                            "Requires Usage Access above."
                        } else if (canDrawOverlays) {
                            "Shows a small dismissible awareness card on selected apps."
                        } else {
                            "Overlay access off — uses gentle notifications as fallback."
                        },
                        checked = prefs.sessionMonitorEnabled && state.hasUsageAccess,
                        onCheckedChange = onToggleSessionMonitor,
                        testTag = "settings_session_monitor_switch"
                    )
                }
            }

            // Privacy & Data Reset
            item {
                SettingsSectionCard(title = "Privacy & Optional AI", icon = Icons.Outlined.PrivacyTip) {
                    SettingsSwitchRow(
                        title = "Optional Gemini AI Companion",
                        subtitle = "Off by default. Only sends messages you explicitly type; never uploads app usage, opens, medication, or schedule.",
                        checked = prefs.aiCompanionEnabled,
                        onCheckedChange = onToggleAiCompanion,
                        testTag = "settings_ai_companion_switch"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    SettingsSwitchRow(
                        title = "Keep tracking data on-device only",
                        subtitle = "Usage logs, limits, reminders, and reflections stay strictly local in Room & DataStore.",
                        checked = prefs.localOnlyPrivacyEnabled,
                        onCheckedChange = onToggleLocalOnlyPrivacy
                    )
                    OutlinedButton(
                        onClick = { showEthicsDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("What NudgePal does & doesn't do")
                    }
                    Button(
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("settings_delete_data_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        )
                    ) {
                        Icon(imageVector = Icons.Outlined.DeleteOutline, contentDescription = null)
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Delete All Local Data")
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    if (showNameDialog) {
        var nameDraft by remember(prefs.userName) { mutableStateOf(prefs.userName) }
        AlertDialog(
            onDismissRequest = { showNameDialog = false },
            title = { Text("Your display name") },
            text = {
                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { nameDraft = it },
                    singleLine = true,
                    label = { Text("First name or nickname") }
                )
            },
            confirmButton = {
                Button(onClick = {
                    onUpdateUserName(nameDraft)
                    showNameDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showNameDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showEthicsDialog) {
        AlertDialog(
            onDismissRequest = { showEthicsDialog = false },
            title = { Text("Our Promise to You") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "• Shows honest UsageStatsManager mirrors & launches.\n• Never locks apps or uses guilt.\n• Keeps medication details, usage, and reflections strictly on-device.\n• Never suppresses medication reminders during coaching back-off.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            },
            confirmButton = {
                Button(onClick = { showEthicsDialog = false }) { Text("Got it") }
            }
        )
    }

    if (showDeleteConfirm) {
        NudgeConfirmDialog(
            title = "Delete all local data?",
            message = "This permanently clears stored usage snapshots, limits, reminders, nudge logs, reflections, and preferences from this device.",
            confirmLabel = "Delete All",
            isDestructive = true,
            onConfirm = {
                onDeleteAllData()
                showDeleteConfirm = false
            },
            onDismiss = { showDeleteConfirm = false }
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, LocalNudgeColors.current.cardBorder)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(imageVector = icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            }
            content()
        }
    }
}

@Composable
private fun SliderSettingRow(
    label: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    onFinish: (Float) -> Unit
) {
    var draft by remember(value) { mutableFloatStateOf(value) }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.titleSmall)
            Text(valueLabel, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        Slider(
            value = draft,
            onValueChange = { draft = it },
            onValueChangeFinished = { onFinish(draft) },
            valueRange = range,
            steps = steps
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier
        )
    }
}

@Composable
private fun SettingsActionRow(
    title: String,
    subtitle: String,
    actionLabel: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        TextButton(onClick = onClick) { Text(actionLabel) }
    }
}

@Composable
private fun StatusChip(label: String, positive: Boolean) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (positive) LocalNudgeColors.current.successContainer else MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = if (positive) LocalNudgeColors.current.onSuccessContainer else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
