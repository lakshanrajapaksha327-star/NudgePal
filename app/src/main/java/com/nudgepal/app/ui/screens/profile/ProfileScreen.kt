package com.nudgepal.app.ui.screens.profile

import android.Manifest
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.R
import com.nudgepal.app.domain.companion.CompanionMessages
import com.nudgepal.app.domain.companion.CompanionMood
import com.nudgepal.app.domain.companion.CompanionPersonality
import com.nudgepal.app.domain.companion.NudgeIntensity
import com.nudgepal.app.service.BubbleService
import com.nudgepal.app.service.MonitorService
import com.nudgepal.app.ui.components.CompanionAvatar
import com.nudgepal.app.ui.components.GlassCard
import com.nudgepal.app.ui.components.NudgeBackground
import com.nudgepal.app.ui.theme.NudgeColors
import com.nudgepal.app.ui.theme.NudgePalTheme
import com.nudgepal.app.util.TimeFormatters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    state: ProfileUiState,
    hasUsageAccess: Boolean,
    hasNotificationPermission: Boolean,
    hasExactAlarmPermission: Boolean,
    hasOverlayPermission: Boolean,
    onSetPersonality: (CompanionPersonality) -> Unit,
    onSetIntensity: (NudgeIntensity) -> Unit,
    onSetNudgeCaps: (maxPerHour: Int, maxPerDay: Int) -> Unit,
    onSetQuietHours: (start: String, end: String) -> Unit,
    onSetPauseNudgesToday: (Boolean) -> Unit,
    onSetMonitoringEnabled: (Boolean) -> Unit,
    onSetBubbleEnabled: (Boolean) -> Unit,
    onSetNickname: (String) -> Unit = {},
    onOpenUsagePermission: () -> Unit,
    onOpenOverlayPermission: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    onOpenAboutData: () -> Unit = {},
    onOpenBatteryHelp: () -> Unit = {},
    onPermissionStateChanged: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var editingQuietStart by remember { mutableStateOf(false) }
    var editingQuietEnd by remember { mutableStateOf(false) }
    var showNotifDialog by remember { mutableStateOf(false) }
    var showNicknameDialog by remember { mutableStateOf(false) }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { onPermissionStateChanged() }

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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = stringResource(R.string.profile_title),
                            style = MaterialTheme.typography.headlineLarge,
                            color = NudgeColors.TextPrimary
                        )
                        Text(
                            text = "${state.settings.nickname} · ${stringResource(R.string.profile_edit_nickname)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = NudgeColors.AccentLight,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clickable { showNicknameDialog = true }
                                .padding(top = 6.dp)
                                .testTag("profile_edit_nickname")
                        )
                    }
                    CompanionAvatar(size = 58.dp, mood = CompanionMood.Happy)
                }
            }

            // Companion vibe & intensity
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.profile_companion_section),
                        style = MaterialTheme.typography.titleMedium,
                        color = NudgeColors.TextPrimary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CompanionPersonality.entries.forEach { p ->
                            FilterChip(
                                selected = state.settings.personality == p,
                                onClick = { onSetPersonality(p) },
                                label = {
                                    Text(
                                        text = stringResource(CompanionMessages.personalityTitleRes(p))
                                            .substringBefore(" ")
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = NudgeColors.AccentOrange,
                                    selectedLabelColor = NudgeColors.OnAccentDark,
                                    labelColor = NudgeColors.TextSecondary
                                ),
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NudgeIntensity.entries.forEach { intensity ->
                            FilterChip(
                                selected = state.settings.intensity == intensity,
                                onClick = { onSetIntensity(intensity) },
                                label = { Text(stringResource(CompanionMessages.intensityTitleRes(intensity))) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = NudgeColors.SuccessTeal,
                                    selectedLabelColor = NudgeColors.OnAccentDark,
                                    labelColor = NudgeColors.TextSecondary
                                ),
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }
            }

            // Nudge Governor controls
            item {
                var maxHour by remember(state.settings.maxNudgesPerHour) {
                    mutableFloatStateOf(state.settings.maxNudgesPerHour.toFloat())
                }
                var maxDay by remember(state.settings.maxNudgesPerDay) {
                    mutableFloatStateOf(state.settings.maxNudgesPerDay.toFloat())
                }
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.profile_governor_section),
                        style = MaterialTheme.typography.titleMedium,
                        color = NudgeColors.TextPrimary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.profile_max_hour),
                            style = MaterialTheme.typography.bodyMedium,
                            color = NudgeColors.TextSecondary
                        )
                        Text(
                            text = maxHour.toInt().toString(),
                            style = MaterialTheme.typography.titleSmall,
                            color = NudgeColors.AccentLight
                        )
                    }
                    Slider(
                        value = maxHour,
                        onValueChange = { maxHour = it },
                        onValueChangeFinished = { onSetNudgeCaps(maxHour.toInt(), maxDay.toInt()) },
                        valueRange = 1f..6f,
                        steps = 4,
                        colors = SliderDefaults.colors(
                            thumbColor = NudgeColors.AccentOrange,
                            activeTrackColor = NudgeColors.AccentOrange
                        )
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.profile_max_day),
                            style = MaterialTheme.typography.bodyMedium,
                            color = NudgeColors.TextSecondary
                        )
                        Text(
                            text = maxDay.toInt().toString(),
                            style = MaterialTheme.typography.titleSmall,
                            color = NudgeColors.AccentLight
                        )
                    }
                    Slider(
                        value = maxDay,
                        onValueChange = { maxDay = it },
                        onValueChangeFinished = { onSetNudgeCaps(maxHour.toInt(), maxDay.toInt()) },
                        valueRange = 1f..16f,
                        steps = 14,
                        colors = SliderDefaults.colors(
                            thumbColor = NudgeColors.AccentOrange,
                            activeTrackColor = NudgeColors.AccentOrange
                        )
                    )
                    HorizontalDivider(color = NudgeColors.GlassBorder, modifier = Modifier.padding(vertical = 8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.profile_quiet_hours),
                            style = MaterialTheme.typography.bodyMedium,
                            color = NudgeColors.TextPrimary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { editingQuietStart = true }) {
                                Text(state.settings.quietStart, color = NudgeColors.AccentLight)
                            }
                            TextButton(onClick = { editingQuietEnd = true }) {
                                Text(state.settings.quietEnd, color = NudgeColors.AccentLight)
                            }
                        }
                    }
                    HorizontalDivider(color = NudgeColors.GlassBorder, modifier = Modifier.padding(vertical = 6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { onSetPauseNudgesToday(!state.isNudgesPausedToday) },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = stringResource(R.string.plan_pause_today_title),
                                style = MaterialTheme.typography.bodyMedium,
                                color = NudgeColors.TextPrimary
                            )
                            Text(
                                text = stringResource(R.string.plan_pause_today_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = NudgeColors.TextSecondary
                            )
                        }
                        Switch(
                            checked = state.isNudgesPausedToday,
                            onCheckedChange = onSetPauseNudgesToday,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = NudgeColors.OnAccentDark,
                                checkedTrackColor = NudgeColors.AccentOrange
                            )
                        )
                    }
                }
            }

            // Optional Services: Floating Bubble & Active Monitoring
            item {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.profile_features_section),
                        style = MaterialTheme.typography.titleMedium,
                        color = NudgeColors.TextPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = stringResource(R.string.profile_bubble_title),
                                style = MaterialTheme.typography.bodyMedium,
                                color = NudgeColors.TextPrimary
                            )
                            Text(
                                text = stringResource(R.string.profile_bubble_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = NudgeColors.TextSecondary
                            )
                        }
                        Switch(
                            checked = state.settings.bubbleEnabled,
                            onCheckedChange = { enable ->
                                if (enable) {
                                    if (!Settings.canDrawOverlays(context)) {
                                        onOpenOverlayPermission()
                                    } else {
                                        val started = BubbleService.start(context)
                                        onSetBubbleEnabled(started)
                                    }
                                } else {
                                    onSetBubbleEnabled(false)
                                    BubbleService.stop(context)
                                }
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = NudgeColors.OnAccentDark,
                                checkedTrackColor = NudgeColors.AccentOrange
                            ),
                            modifier = Modifier.testTag("profile_bubble_switch")
                        )
                    }
                    HorizontalDivider(color = NudgeColors.GlassBorder, modifier = Modifier.padding(vertical = 8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = stringResource(R.string.plan_monitoring_title),
                                style = MaterialTheme.typography.bodyMedium,
                                color = NudgeColors.TextPrimary
                            )
                            Text(
                                text = stringResource(R.string.plan_monitoring_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = NudgeColors.TextSecondary
                            )
                        }
                        Switch(
                            checked = state.settings.monitoringEnabled,
                            onCheckedChange = { enable ->
                                if (enable) {
                                    if (!hasUsageAccess) {
                                        android.widget.Toast.makeText(
                                            context,
                                            context.getString(R.string.plan_monitoring_needs_usage),
                                            android.widget.Toast.LENGTH_LONG
                                        ).show()
                                        onOpenUsagePermission()
                                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
                                        showNotifDialog = true
                                    } else {
                                        val started = MonitorService.start(context)
                                        onSetMonitoringEnabled(started)
                                        if (!started) {
                                            android.widget.Toast.makeText(
                                                context,
                                                context.getString(R.string.plan_monitoring_start_failed),
                                                android.widget.Toast.LENGTH_LONG
                                            ).show()
                                        }
                                    }
                                } else {
                                    onSetMonitoringEnabled(false)
                                    MonitorService.stop(context)
                                }
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = NudgeColors.OnAccentDark,
                                checkedTrackColor = NudgeColors.AccentOrange
                            )
                        )
                    }
                }
            }

            // Permissions checklist
            item {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.profile_permissions_section),
                        style = MaterialTheme.typography.titleMedium,
                        color = NudgeColors.TextPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    PermissionStatusRow(
                        label = stringResource(R.string.profile_perm_usage),
                        granted = hasUsageAccess,
                        onClick = onOpenUsagePermission
                    )
                    HorizontalDivider(color = NudgeColors.GlassBorder)
                    PermissionStatusRow(
                        label = stringResource(R.string.profile_perm_notif),
                        granted = hasNotificationPermission,
                        onClick = { showNotifDialog = true }
                    )
                    HorizontalDivider(color = NudgeColors.GlassBorder)
                    PermissionStatusRow(
                        label = stringResource(R.string.profile_perm_exact),
                        granted = hasExactAlarmPermission,
                        onClick = onOpenExactAlarmSettings
                    )
                    HorizontalDivider(color = NudgeColors.GlassBorder)
                    PermissionStatusRow(
                        label = stringResource(R.string.profile_perm_overlay),
                        granted = hasOverlayPermission,
                        onClick = onOpenOverlayPermission
                    )
                }
            }

            // Trust & Device Help links (Stage 8)
            item {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.profile_trust_section),
                        style = MaterialTheme.typography.titleMedium,
                        color = NudgeColors.TextPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    TrustLinkRow(
                        title = stringResource(R.string.profile_about_title),
                        subtitle = stringResource(R.string.profile_about_sub),
                        testTag = "profile_about_row",
                        onClick = onOpenAboutData
                    )
                    HorizontalDivider(color = NudgeColors.GlassBorder)
                    TrustLinkRow(
                        title = stringResource(R.string.profile_battery_title),
                        subtitle = stringResource(R.string.profile_battery_sub),
                        testTag = "profile_battery_row",
                        onClick = onOpenBatteryHelp
                    )
                }
            }

            // Privacy statement
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = NudgeColors.SuccessTeal
                        )
                        Text(
                            text = stringResource(R.string.profile_privacy_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = NudgeColors.TextSecondary
                        )
                    }
                }
            }
        }
    }

    if (editingQuietStart) {
        val (h, m) = TimeFormatters.parseHourMinute(state.settings.quietStart, 22, 0)
        val picker = rememberTimePickerState(h, m, is24Hour = true)
        AlertDialog(
            onDismissRequest = { editingQuietStart = false },
            containerColor = NudgeColors.BackgroundMid,
            title = { Text(stringResource(R.string.onboarding_quiet_start), color = NudgeColors.TextPrimary) },
            text = { TimePicker(state = picker) },
            confirmButton = {
                TextButton(onClick = {
                    onSetQuietHours(TimeFormatters.formatHourMinute(picker.hour, picker.minute), state.settings.quietEnd)
                    editingQuietStart = false
                }) { Text(stringResource(R.string.action_save), color = NudgeColors.AccentOrange) }
            },
            dismissButton = {
                TextButton(onClick = { editingQuietStart = false }) {
                    Text(stringResource(R.string.action_cancel), color = NudgeColors.TextSecondary)
                }
            }
        )
    }

    if (editingQuietEnd) {
        val (h, m) = TimeFormatters.parseHourMinute(state.settings.quietEnd, 7, 0)
        val picker = rememberTimePickerState(h, m, is24Hour = true)
        AlertDialog(
            onDismissRequest = { editingQuietEnd = false },
            containerColor = NudgeColors.BackgroundMid,
            title = { Text(stringResource(R.string.onboarding_quiet_end), color = NudgeColors.TextPrimary) },
            text = { TimePicker(state = picker) },
            confirmButton = {
                TextButton(onClick = {
                    onSetQuietHours(state.settings.quietStart, TimeFormatters.formatHourMinute(picker.hour, picker.minute))
                    editingQuietEnd = false
                }) { Text(stringResource(R.string.action_save), color = NudgeColors.AccentOrange) }
            },
            dismissButton = {
                TextButton(onClick = { editingQuietEnd = false }) {
                    Text(stringResource(R.string.action_cancel), color = NudgeColors.TextSecondary)
                }
            }
        )
    }

    if (showNotifDialog) {
        AlertDialog(
            onDismissRequest = { showNotifDialog = false },
            containerColor = NudgeColors.BackgroundMid,
            title = { Text(stringResource(R.string.permission_notif_title), color = NudgeColors.TextPrimary) },
            text = { Text(stringResource(R.string.permission_notif_body), color = NudgeColors.TextSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    showNotifDialog = false
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }) { Text(stringResource(R.string.action_allow), color = NudgeColors.AccentOrange) }
            },
            dismissButton = {
                TextButton(onClick = { showNotifDialog = false }) {
                    Text(stringResource(R.string.action_not_now), color = NudgeColors.TextSecondary)
                }
            }
        )
    }

    if (showNicknameDialog) {
        var draft by remember(state.settings.nickname) { mutableStateOf(state.settings.nickname) }
        AlertDialog(
            onDismissRequest = { showNicknameDialog = false },
            containerColor = NudgeColors.BackgroundMid,
            title = { Text(stringResource(R.string.profile_edit_nickname), color = NudgeColors.TextPrimary) },
            text = {
                androidx.compose.material3.OutlinedTextField(
                    value = draft,
                    onValueChange = { if (it.length <= 24) draft = it },
                    label = { Text(stringResource(R.string.profile_nickname_label)) },
                    singleLine = true,
                    colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = NudgeColors.AccentOrange,
                        unfocusedBorderColor = NudgeColors.GlassBorder,
                        focusedTextColor = NudgeColors.TextPrimary,
                        unfocusedTextColor = NudgeColors.TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onSetNickname(draft)
                    showNicknameDialog = false
                }) { Text(stringResource(R.string.action_save), color = NudgeColors.AccentOrange) }
            },
            dismissButton = {
                TextButton(onClick = { showNicknameDialog = false }) {
                    Text(stringResource(R.string.action_cancel), color = NudgeColors.TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun TrustLinkRow(
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp)
            .testTag(testTag),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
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
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = NudgeColors.TextSecondary
        )
    }
}

@Composable
private fun PermissionStatusRow(
    label: String,
    granted: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = NudgeColors.TextPrimary
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = if (granted) stringResource(R.string.profile_perm_granted) else stringResource(R.string.action_enable),
                style = MaterialTheme.typography.labelSmall,
                color = if (granted) NudgeColors.SuccessTeal else NudgeColors.AccentOrange
            )
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = NudgeColors.TextSecondary
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ProfileScreenPreview() {
    NudgePalTheme {
        ProfileScreen(
            state = ProfileUiState(),
            hasUsageAccess = true,
            hasNotificationPermission = true,
            hasExactAlarmPermission = false,
            hasOverlayPermission = false,
            onSetPersonality = {},
            onSetIntensity = {},
            onSetNudgeCaps = { _, _ -> },
            onSetQuietHours = { _, _ -> },
            onSetPauseNudgesToday = {},
            onSetMonitoringEnabled = {},
            onSetBubbleEnabled = {},
            onOpenUsagePermission = {},
            onOpenOverlayPermission = {},
            onOpenExactAlarmSettings = {},
            onPermissionStateChanged = {}
        )
    }
}
