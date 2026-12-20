package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.ReminderEntity
import com.example.domain.model.ReminderCategory
import com.example.domain.model.RepeatRule
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.NudgeConfirmDialog
import com.example.ui.components.ReminderTimelineCard
import com.example.ui.theme.LocalNudgeColors
import com.example.ui.viewmodel.NudgePalUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@Composable
fun ScheduleScreen(
    state: NudgePalUiState,
    canScheduleExactAlarms: Boolean,
    onRequestExactAlarmAccess: () -> Unit,
    onSaveReminder: (ReminderEntity) -> Unit,
    onDeleteReminder: (ReminderEntity) -> Unit,
    onToggleDone: (ReminderEntity) -> Unit,
    onSnooze: (ReminderEntity) -> Unit,
    onToggleEnabled: (ReminderEntity, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedCategory by remember { mutableStateOf<ReminderCategory?>(null) }
    var editingReminder by remember { mutableStateOf<ReminderEntity?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var deleteCandidate by remember { mutableStateOf<ReminderEntity?>(null) }

    val filtered = remember(state.reminders, selectedCategory) {
        state.reminders
            .filter { selectedCategory == null || it.categoryEnum == selectedCategory }
            .sortedBy { it.sortMinutes }
    }
    val completedCount = state.reminders.count { it.isCompletedToday }
    val medCount = state.reminders.count { it.categoryEnum == ReminderCategory.MEDICATION && it.isEnabled }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingReminder = null
                    showEditor = true
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.testTag("schedule_add_fab")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = "Add new reminder"
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 640.dp),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Column {
                        Text(
                            text = "Daily Rhythm",
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Medication, tasks, and personal care — stored privately on-device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, LocalNudgeColors.current.cardBorder)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Completed today",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "$completedCount of ${state.reminders.size}",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = LocalNudgeColors.current.success
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Medication,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.tertiary
                                    )
                                    Text(
                                        text = "$medCount medication active",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Text(
                                    text = "Duplicate reminders prevented automatically",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                if (!canScheduleExactAlarms) {
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.50f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.25f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Alarm,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Using battery-friendly inexact alarms",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = "Reminders may arrive a few minutes late unless exact alarm access is enabled.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                TextButton(
                                    onClick = onRequestExactAlarmAccess,
                                    modifier = Modifier.testTag("schedule_exact_alarm_button")
                                ) {
                                    Text("Allow")
                                }
                            }
                        }
                    }
                }

                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedCategory == null,
                            onClick = { selectedCategory = null },
                            label = { Text("All") },
                            modifier = Modifier.testTag("schedule_filter_all")
                        )
                        ReminderCategory.entries.forEach { cat ->
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = {
                                    selectedCategory = if (selectedCategory == cat) null else cat
                                },
                                label = { Text(cat.label) },
                                modifier = Modifier.testTag("schedule_filter_${cat.name.lowercase()}")
                            )
                        }
                    }
                }

                if (filtered.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Outlined.EventAvailable,
                            title = if (state.reminders.isEmpty()) "No reminders yet" else "No reminders in this category",
                            description = "Add a medication reminder, calm break, or personal task. Everything stays on your device.",
                            actionLabel = "Add reminder",
                            onActionClick = {
                                editingReminder = null
                                showEditor = true
                            }
                        )
                    }
                } else {
                    itemsIndexed(filtered, key = { _, item -> item.id }) { index, reminder ->
                        ReminderTimelineCard(
                            reminder = reminder,
                            isLast = index == filtered.lastIndex,
                            snoozeDurationMinutes = state.preferences.snoozeDurationMinutes,
                            onToggleDone = { onToggleDone(reminder) },
                            onSnooze = { onSnooze(reminder) },
                            onToggleEnabled = { enabled -> onToggleEnabled(reminder, enabled) },
                            onEdit = {
                                editingReminder = reminder
                                showEditor = true
                            }
                        )
                    }
                }
            }
        }
    }

    if (showEditor) {
        ReminderEditorDialog(
            existing = editingReminder,
            canScheduleExactAlarms = canScheduleExactAlarms,
            onDismiss = { showEditor = false },
            onSave = { updated ->
                onSaveReminder(updated)
                showEditor = false
            },
            onDelete = editingReminder?.let { existing ->
                {
                    showEditor = false
                    deleteCandidate = existing
                }
            }
        )
    }

    deleteCandidate?.let { target ->
        NudgeConfirmDialog(
            title = "Delete reminder?",
            message = "Remove \"${target.title}\" from your local schedule?",
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = {
                onDeleteReminder(target)
                deleteCandidate = null
            },
            onDismiss = { deleteCandidate = null }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderEditorDialog(
    existing: ReminderEntity?,
    canScheduleExactAlarms: Boolean,
    onDismiss: () -> Unit,
    onSave: (ReminderEntity) -> Unit,
    onDelete: (() -> Unit)?
) {
    val todayDateKey = remember {
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    }
    var title by remember(existing) { mutableStateOf(existing?.title ?: "") }
    var description by remember(existing) { mutableStateOf(existing?.description ?: "") }
    var category by remember(existing) { mutableStateOf(existing?.categoryEnum ?: ReminderCategory.PERSONAL) }
    var repeatRule by remember(existing) { mutableStateOf(existing?.repeatRuleEnum ?: RepeatRule.DAILY) }
    var selectedDays by remember(existing) {
        mutableStateOf(
            existing?.selectedDays
                ?.split(",")
                ?.map { it.trim().uppercase() }
                ?.filter { it.isNotEmpty() }
                ?.toSet()
                ?: emptySet()
        )
    }
    var scheduledDate by remember(existing) { mutableStateOf(existing?.scheduledDate?.ifBlank { todayDateKey } ?: todayDateKey) }
    var customIntervalDays by remember(existing) { mutableIntStateOf(existing?.customIntervalDays?.coerceIn(1, 90) ?: 2) }
    var priority by remember(existing) { mutableStateOf(existing?.priority ?: (category == ReminderCategory.MEDICATION)) }
    var exactTimeRequested by remember(existing) { mutableStateOf(existing?.exactTimeRequested ?: false) }
    var hour by remember(existing) { mutableIntStateOf(existing?.timeHour ?: 9) }
    var minute by remember(existing) { mutableIntStateOf(existing?.timeMinute ?: 0) }
    var showTimePicker by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }

    val formattedTime = remember(hour, minute) {
        val period = if (hour >= 12) "PM" else "AM"
        val h12 = when {
            hour == 0 -> 12
            hour > 12 -> hour - 12
            else -> hour
        }
        "$h12:${minute.toString().padStart(2, '0')} $period"
    }

    val weekdayTokens = remember {
        listOf("MON" to "M", "TUE" to "T", "WED" to "W", "THU" to "Th", "FRI" to "F", "SAT" to "Sa", "SUN" to "Su")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (existing == null) "New Reminder" else "Edit Reminder",
                    style = MaterialTheme.typography.titleLarge
                )
                if (onDelete != null) {
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Delete reminder",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    placeholder = { Text("e.g., Evening medication or walk") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reminder_title_input")
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description (optional)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, LocalNudgeColors.current.cardBorder),
                    onClick = { showTimePicker = true }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Outlined.Schedule, contentDescription = null)
                            Text("Scheduled time", style = MaterialTheme.typography.bodyMedium)
                        }
                        Text(
                            text = formattedTime,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                if (repeatRule == RepeatRule.ONCE || repeatRule == RepeatRule.WEEKLY || repeatRule == RepeatRule.CUSTOM_DAYS) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, LocalNudgeColors.current.cardBorder),
                        onClick = { showDatePicker = true }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Outlined.CalendarToday, contentDescription = null)
                                Text(
                                    if (repeatRule == RepeatRule.ONCE) "Date" else "Start date",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            Text(
                                text = scheduledDate,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                Text("Category", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReminderCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = {
                                category = cat
                                if (cat == ReminderCategory.MEDICATION) {
                                    priority = true
                                    exactTimeRequested = true
                                }
                            },
                            label = { Text(cat.label) }
                        )
                    }
                }

                Text("Repeat", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RepeatRule.entries.forEach { rule ->
                        FilterChip(
                            selected = repeatRule == rule,
                            onClick = { repeatRule = rule },
                            label = { Text(rule.label) }
                        )
                    }
                }

                if (repeatRule == RepeatRule.SELECTED_DAYS) {
                    Text("Choose weekdays", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        weekdayTokens.forEach { (token, short) ->
                            val isSelected = token in selectedDays
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    selectedDays = if (isSelected) selectedDays - token else selectedDays + token
                                },
                                label = { Text(short) }
                            )
                        }
                    }
                }

                if (repeatRule == RepeatRule.CUSTOM_DAYS) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Every $customIntervalDays day(s)", style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { customIntervalDays = (customIntervalDays - 1).coerceAtLeast(1) }
                            ) { Text("-") }
                            OutlinedButton(
                                onClick = { customIntervalDays = (customIntervalDays + 1).coerceAtMost(90) }
                            ) { Text("+") }
                        }
                    }
                }

                if (category == ReminderCategory.MEDICATION) {
                    Text(
                        text = "Uses direct wording (\"It's time for your scheduled medication.\") and is never suppressed by screen-time back-off.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Priority reminder", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = priority, onCheckedChange = { priority = it })
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Request exact time", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = exactTimeRequested, onCheckedChange = { exactTimeRequested = it })
                    }
                    if (exactTimeRequested && !canScheduleExactAlarms) {
                        Text(
                            text = "Exact alarm permission is not granted yet; NudgePal will use a battery-friendly inexact fallback until enabled.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val scheduled = "${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}"
                    val daysCsv = selectedDays.joinToString(",")
                    val saved = (existing ?: ReminderEntity(
                        title = title.trim(),
                        description = description.trim(),
                        category = category.name,
                        scheduledTime = scheduled,
                        scheduledDate = scheduledDate,
                        repeatRule = repeatRule.name,
                        selectedDays = daysCsv,
                        customIntervalDays = customIntervalDays,
                        priority = priority,
                        exactTimeRequested = exactTimeRequested
                    )).copy(
                        title = title.trim(),
                        description = description.trim(),
                        category = category.name,
                        scheduledTime = scheduled,
                        scheduledDate = scheduledDate,
                        repeatRule = repeatRule.name,
                        selectedDays = daysCsv,
                        customIntervalDays = customIntervalDays,
                        priority = priority,
                        exactTimeRequested = exactTimeRequested
                    )
                    onSave(saved)
                },
                enabled = title.isNotBlank(),
                modifier = Modifier.testTag("reminder_save_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )

    if (showTimePicker) {
        val pickerState = rememberTimePickerState(initialHour = hour, initialMinute = minute)
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Select reminder time") },
            text = { TimePicker(state = pickerState) },
            confirmButton = {
                Button(onClick = {
                    hour = pickerState.hour
                    minute = pickerState.minute
                    showTimePicker = false
                }) { Text("Set Time") }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) { Text("Cancel") }
            }
        )
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                Button(onClick = {
                    datePickerState.selectedDateMillis?.let { utcMillis ->
                        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                            timeZone = TimeZone.getTimeZone("UTC")
                        }
                        scheduledDate = fmt.format(Date(utcMillis))
                    }
                    showDatePicker = false
                }) { Text("Set Date") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}
