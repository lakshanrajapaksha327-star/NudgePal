package com.nudgepal.app.ui.screens.rhythm

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.R
import com.nudgepal.app.data.entity.Reminder
import com.nudgepal.app.domain.companion.CompanionMessages
import com.nudgepal.app.domain.companion.ReminderType
import com.nudgepal.app.ui.components.GlassCard
import com.nudgepal.app.ui.components.NudgeBackground
import com.nudgepal.app.ui.components.PillButton
import com.nudgepal.app.ui.theme.NudgeColors
import com.nudgepal.app.ui.theme.NudgePalTheme
import com.nudgepal.app.util.TimeFormatters
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RhythmScreen(
    state: RhythmUiState,
    onSelectFilter: (RhythmFilter) -> Unit,
    onSaveReminder: (Reminder, onExactNeeded: () -> Unit) -> Unit,
    onMarkCompleted: (Reminder) -> Unit,
    onToggleEnabled: (Reminder, Boolean) -> Unit,
    onDeleteReminder: (Reminder) -> Unit,
    onUndoDelete: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showEditorSheet by remember { mutableStateOf(false) }
    var editingReminder by remember { mutableStateOf<Reminder?>(null) }
    var showExactAlarmDialog by remember { mutableStateOf(false) }
    val deletedMsg = stringResource(R.string.rhythm_deleted_undo)
    val undoLabel = stringResource(R.string.action_undo)

    NudgeBackground(modifier = modifier) {
        Box(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .align(Alignment.TopCenter)
                    .statusBarsPadding(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 124.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Text(
                        text = stringResource(R.string.rhythm_title),
                        style = MaterialTheme.typography.headlineLarge,
                        color = NudgeColors.TextPrimary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val chips = listOf(
                            RhythmFilter.ALL to R.string.rhythm_filter_all,
                            RhythmFilter.MEDICATION to R.string.rhythm_filter_med,
                            RhythmFilter.BREAKS to R.string.rhythm_filter_break,
                            RhythmFilter.HABITS to R.string.rhythm_filter_habit,
                            RhythmFilter.TASKS to R.string.rhythm_filter_task
                        )
                        chips.forEach { (filter, labelRes) ->
                            FilterChip(
                                selected = state.filter == filter,
                                onClick = { onSelectFilter(filter) },
                                label = { Text(stringResource(labelRes)) },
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

                if (!state.canScheduleExactAlarms) {
                    item {
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            borderColor = NudgeColors.AccentOrange.copy(alpha = 0.45f),
                            onClick = { showExactAlarmDialog = true },
                            contentPadding = PaddingValues(14.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = NudgeColors.AccentOrange,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = stringResource(R.string.rhythm_inexact_warning),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NudgeColors.AccentLight
                                )
                            }
                        }
                    }
                }

                if (state.filteredReminders.isEmpty()) {
                    item {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = stringResource(R.string.rhythm_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = NudgeColors.TextSecondary
                            )
                        }
                    }
                } else {
                    items(state.filteredReminders, key = { it.id }) { reminder ->
                        val dismissState = rememberSwipeToDismissBoxState(
                            confirmValueChange = { value ->
                                if (value == SwipeToDismissBoxValue.EndToStart) {
                                    onDeleteReminder(reminder)
                                    scope.launch {
                                        val res = snackbarHostState.showSnackbar(
                                            message = deletedMsg,
                                            actionLabel = undoLabel,
                                            duration = SnackbarDuration.Short
                                        )
                                        if (res == SnackbarResult.ActionPerformed) {
                                            onUndoDelete()
                                        }
                                    }
                                    true
                                } else {
                                    false
                                }
                            }
                        )
                        SwipeToDismissBox(
                            state = dismissState,
                            enableDismissFromStartToEnd = false,
                            backgroundContent = {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(22.dp))
                                        .background(NudgeColors.AccentOrange.copy(alpha = 0.25f))
                                        .padding(end = 20.dp),
                                    contentAlignment = Alignment.CenterEnd
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = stringResource(R.string.action_delete),
                                        tint = NudgeColors.TextPrimary
                                    )
                                }
                            },
                            content = {
                                TimelineReminderRow(
                                    reminder = reminder,
                                    isDoneToday = reminder.lastCompletedDate == state.todayDateKey,
                                    canScheduleExact = state.canScheduleExactAlarms,
                                    onClick = {
                                        editingReminder = reminder
                                        showEditorSheet = true
                                    },
                                    onComplete = { onMarkCompleted(reminder) },
                                    onToggleEnabled = { enabled -> onToggleEnabled(reminder, enabled) }
                                )
                            }
                        )
                    }
                }
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 100.dp)
            )

            FloatingActionButton(
                onClick = {
                    editingReminder = null
                    showEditorSheet = true
                },
                containerColor = NudgeColors.AccentOrange,
                contentColor = NudgeColors.OnAccentDark,
                shape = CircleShape,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 20.dp, bottom = 104.dp)
                    .size(56.dp)
                    .testTag("rhythm_add_fab")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = stringResource(R.string.cd_add_reminder)
                )
            }
        }
    }

    if (showEditorSheet) {
        ReminderEditorSheet(
            initial = editingReminder,
            onDismiss = { showEditorSheet = false },
            onSave = { reminder ->
                showEditorSheet = false
                onSaveReminder(reminder) { showExactAlarmDialog = true }
            }
        )
    }

    if (showExactAlarmDialog) {
        AlertDialog(
            onDismissRequest = { showExactAlarmDialog = false },
            containerColor = NudgeColors.BackgroundMid,
            title = {
                Text(
                    text = stringResource(R.string.permission_exact_title),
                    color = NudgeColors.TextPrimary
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.permission_exact_body),
                    color = NudgeColors.TextSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showExactAlarmDialog = false
                        onOpenExactAlarmSettings()
                    }
                ) {
                    Text(stringResource(R.string.permission_exact_cta), color = NudgeColors.AccentOrange)
                }
            },
            dismissButton = {
                TextButton(onClick = { showExactAlarmDialog = false }) {
                    Text(stringResource(R.string.action_not_now), color = NudgeColors.TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun TimelineReminderRow(
    reminder: Reminder,
    isDoneToday: Boolean,
    canScheduleExact: Boolean,
    onClick: () -> Unit,
    onComplete: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit
) {
    val type = ReminderType.fromKey(reminder.type)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Column(
            modifier = Modifier
                .width(56.dp)
                .padding(top = 14.dp),
            horizontalAlignment = Alignment.End
        ) {
            Text(
                text = reminder.timeOfDay,
                style = MaterialTheme.typography.titleSmall,
                color = if (isDoneToday) NudgeColors.SuccessTeal else NudgeColors.AccentLight
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        GlassCard(
            modifier = Modifier.weight(1f),
            borderColor = when {
                isDoneToday -> NudgeColors.SuccessTeal.copy(alpha = 0.45f)
                reminder.priority -> NudgeColors.AccentOrange.copy(alpha = 0.45f)
                else -> NudgeColors.GlassBorder
            },
            onClick = onClick,
            contentPadding = PaddingValues(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = reminder.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = NudgeColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (reminder.priority && !isDoneToday) {
                            Surface(
                                color = NudgeColors.AccentOrange,
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = stringResource(R.string.rhythm_priority_tag),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = NudgeColors.OnAccentDark,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = buildString {
                            append(stringResource(CompanionMessages.reminderTypeLabelRes(type)))
                            if (reminder.notes.isNotBlank()) append(" · ${reminder.notes}")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = NudgeColors.TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (isDoneToday) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = stringResource(R.string.action_done),
                        tint = NudgeColors.SuccessTeal,
                        modifier = Modifier.size(26.dp)
                    )
                } else {
                    Switch(
                        checked = reminder.enabled,
                        onCheckedChange = onToggleEnabled,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = NudgeColors.OnAccentDark,
                            checkedTrackColor = NudgeColors.AccentOrange,
                            uncheckedThumbColor = NudgeColors.TextSecondary,
                            uncheckedTrackColor = NudgeColors.TrackFill
                        )
                    )
                }
            }

            if (!canScheduleExact && reminder.enabled && (reminder.priority || type == ReminderType.MEDICATION)) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = NudgeColors.AccentOrange,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = stringResource(R.string.rhythm_inexact_warning),
                        style = MaterialTheme.typography.labelSmall,
                        color = NudgeColors.AccentLight
                    )
                }
            }

            if (!isDoneToday && reminder.enabled) {
                Spacer(modifier = Modifier.height(10.dp))
                PillButton(
                    text = if (type == ReminderType.MEDICATION) {
                        stringResource(R.string.rhythm_take_now)
                    } else {
                        stringResource(R.string.rhythm_mark_done)
                    },
                    onClick = onComplete,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderEditorSheet(
    initial: Reminder?,
    onDismiss: () -> Unit,
    onSave: (Reminder) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var title by remember { mutableStateOf(initial?.title.orEmpty()) }
    var selectedType by remember { mutableStateOf(ReminderType.fromKey(initial?.type)) }
    val (initHour, initMin) = remember(initial) {
        TimeFormatters.parseHourMinute(initial?.timeOfDay ?: "09:00", 9, 0)
    }
    val timePickerState = rememberTimePickerState(initialHour = initHour, initialMinute = initMin, is24Hour = true)
    var repeatDays by remember { mutableIntStateOf(initial?.repeatDays ?: Reminder.ALL_DAYS_MASK) }
    var oneTimeDate by remember { mutableStateOf(initial?.oneTimeDate.orEmpty()) }
    var priority by remember { mutableStateOf(initial?.priority ?: false) }
    var notes by remember { mutableStateOf(initial?.notes.orEmpty()) }

    val dayChips = listOf(
        Reminder.DAY_MON to "M",
        Reminder.DAY_TUE to "T",
        Reminder.DAY_WED to "W",
        Reminder.DAY_THU to "T",
        Reminder.DAY_FRI to "F",
        Reminder.DAY_SAT to "S",
        Reminder.DAY_SUN to "S"
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = NudgeColors.BackgroundMid
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(if (initial == null) R.string.rhythm_add_title else R.string.rhythm_edit_title),
                style = MaterialTheme.typography.headlineMedium,
                color = NudgeColors.TextPrimary
            )

            OutlinedTextField(
                value = title,
                onValueChange = { if (it.length <= 60) title = it },
                label = { Text(stringResource(R.string.rhythm_field_title)) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = NudgeColors.AccentOrange,
                    unfocusedBorderColor = NudgeColors.GlassBorder,
                    focusedTextColor = NudgeColors.TextPrimary,
                    unfocusedTextColor = NudgeColors.TextPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("rhythm_title_input")
            )

            Text(
                text = stringResource(R.string.rhythm_field_type),
                style = MaterialTheme.typography.labelMedium,
                color = NudgeColors.TextSecondary
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ReminderType.entries.forEach { type ->
                    FilterChip(
                        selected = selectedType == type,
                        onClick = { selectedType = type },
                        label = { Text(stringResource(CompanionMessages.reminderTypeLabelRes(type))) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = NudgeColors.AccentOrange,
                            selectedLabelColor = NudgeColors.OnAccentDark,
                            labelColor = NudgeColors.TextSecondary
                        ),
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }

            if (selectedType == ReminderType.MEDICATION) {
                Surface(
                    color = NudgeColors.SuccessTeal.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(
                        text = stringResource(R.string.rhythm_med_safety_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = NudgeColors.SuccessTeal,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Text(
                text = stringResource(R.string.rhythm_field_time),
                style = MaterialTheme.typography.labelMedium,
                color = NudgeColors.TextSecondary
            )
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                TimePicker(state = timePickerState)
            }

            Text(
                text = stringResource(R.string.rhythm_field_days),
                style = MaterialTheme.typography.labelMedium,
                color = NudgeColors.TextSecondary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                dayChips.forEach { (bit, label) ->
                    val selected = (repeatDays and bit) != 0
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) NudgeColors.AccentOrange else NudgeColors.SecondaryButtonFill)
                            .clickable {
                                repeatDays = if (selected) repeatDays and bit.inv() else repeatDays or bit
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) NudgeColors.OnAccentDark else NudgeColors.TextSecondary
                        )
                    }
                }
            }

            OutlinedTextField(
                value = oneTimeDate,
                onValueChange = { oneTimeDate = it.trim().take(10) },
                label = { Text(stringResource(R.string.rhythm_field_onetime)) },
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

            OutlinedTextField(
                value = notes,
                onValueChange = { if (it.length <= 160) notes = it },
                label = { Text(stringResource(R.string.rhythm_field_notes)) },
                singleLine = false,
                maxLines = 3,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = NudgeColors.AccentOrange,
                    unfocusedBorderColor = NudgeColors.GlassBorder,
                    focusedTextColor = NudgeColors.TextPrimary,
                    unfocusedTextColor = NudgeColors.TextPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { priority = !priority },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.rhythm_field_priority),
                    style = MaterialTheme.typography.bodyMedium,
                    color = NudgeColors.TextPrimary
                )
                Switch(
                    checked = priority,
                    onCheckedChange = { priority = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = NudgeColors.OnAccentDark,
                        checkedTrackColor = NudgeColors.AccentOrange
                    )
                )
            }

            PillButton(
                text = stringResource(R.string.action_save),
                enabled = title.isNotBlank(),
                onClick = {
                    val saved = Reminder(
                        id = initial?.id ?: 0L,
                        title = title.trim(),
                        type = selectedType.key,
                        timeOfDay = TimeFormatters.formatHourMinute(timePickerState.hour, timePickerState.minute),
                        repeatDays = if (repeatDays == 0) Reminder.ALL_DAYS_MASK else repeatDays,
                        oneTimeDate = oneTimeDate.takeIf { TimeFormatters.localDateFromKey(it) != null },
                        priority = priority,
                        enabled = initial?.enabled ?: true,
                        lastCompletedDate = initial?.lastCompletedDate,
                        notes = notes.trim()
                    )
                    onSave(saved)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("rhythm_save_button")
            )
            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun RhythmScreenPreview() {
    NudgePalTheme {
        RhythmScreen(
            state = RhythmUiState(
                filteredReminders = listOf(
                    Reminder(1, "Morning Vitamins", ReminderType.MEDICATION.key, "08:30", priority = true),
                    Reminder(2, "Evening Wind-down", ReminderType.WIND_DOWN.key, "21:30", notes = "Dim screen & read")
                ),
                canScheduleExactAlarms = false
            ),
            onSelectFilter = {},
            onSaveReminder = { _, _ -> },
            onMarkCompleted = {},
            onToggleEnabled = { _, _ -> },
            onDeleteReminder = {},
            onUndoDelete = {},
            onOpenExactAlarmSettings = {}
        )
    }
}
