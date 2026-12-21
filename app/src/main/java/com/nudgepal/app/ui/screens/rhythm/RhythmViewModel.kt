package com.nudgepal.app.ui.screens.rhythm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nudgepal.app.data.entity.Reminder
import com.nudgepal.app.data.repository.ReminderRepository
import com.nudgepal.app.domain.companion.ReminderType
import com.nudgepal.app.domain.reminder.ReminderScheduler
import com.nudgepal.app.util.TimeFormatters
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class RhythmFilter {
    ALL,
    MEDICATION,
    BREAKS,
    HABITS,
    TASKS
}

data class RhythmUiState(
    val filter: RhythmFilter = RhythmFilter.ALL,
    val allReminders: List<Reminder> = emptyList(),
    val filteredReminders: List<Reminder> = emptyList(),
    val canScheduleExactAlarms: Boolean = true,
    val todayDateKey: String = TimeFormatters.todayDateKey()
)

class RhythmViewModel(
    private val reminderRepository: ReminderRepository,
    private val reminderScheduler: ReminderScheduler
) : ViewModel() {

    private val filterFlow = MutableStateFlow(RhythmFilter.ALL)
    private val exactAllowedFlow = MutableStateFlow(reminderScheduler.canScheduleExactAlarms())
    private var lastDeleted: Reminder? = null

    val uiState: StateFlow<RhythmUiState> = combine(
        filterFlow,
        reminderRepository.observeAll(),
        exactAllowedFlow
    ) { filter, reminders, exact ->
        val filtered = when (filter) {
            RhythmFilter.ALL -> reminders
            RhythmFilter.MEDICATION -> reminders.filter { it.type == ReminderType.MEDICATION.key }
            RhythmFilter.BREAKS -> reminders.filter { it.type == ReminderType.BREAK.key }
            RhythmFilter.HABITS -> reminders.filter {
                it.type == ReminderType.HABIT.key || it.type == ReminderType.WIND_DOWN.key
            }
            RhythmFilter.TASKS -> reminders.filter { it.type == ReminderType.TASK.key }
        }
        RhythmUiState(
            filter = filter,
            allReminders = reminders,
            filteredReminders = filtered,
            canScheduleExactAlarms = exact,
            todayDateKey = TimeFormatters.todayDateKey()
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = RhythmUiState()
    )

    fun setFilter(filter: RhythmFilter) {
        filterFlow.value = filter
    }

    fun refreshExactAlarmState() {
        exactAllowedFlow.value = reminderScheduler.canScheduleExactAlarms()
    }

    fun saveReminder(reminder: Reminder, onExactCheckNeeded: () -> Unit) {
        viewModelScope.launch {
            val id = reminderRepository.upsert(reminder)
            val saved = reminder.copy(id = if (reminder.id == 0L) id else reminder.id)
            val scheduledExact = reminderScheduler.schedule(saved)
            exactAllowedFlow.value = reminderScheduler.canScheduleExactAlarms()
            if (saved.enabled &&
                (saved.priority || saved.type == ReminderType.MEDICATION.key) &&
                !scheduledExact &&
                !reminderScheduler.canScheduleExactAlarms()
            ) {
                onExactCheckNeeded()
            }
        }
    }

    fun markCompletedToday(reminder: Reminder) {
        viewModelScope.launch {
            val todayKey = TimeFormatters.todayDateKey()
            reminderRepository.markCompleted(reminder.id, todayKey)
            reminderScheduler.cancel(reminder.id)
            if (reminder.oneTimeDate.isNullOrBlank()) {
                if (reminder.enabled) {
                    reminderScheduler.schedule(reminder.copy(lastCompletedDate = todayKey), skipToday = true)
                }
            } else {
                reminderRepository.setEnabled(reminder.id, false)
            }
        }
    }

    fun toggleEnabled(reminder: Reminder, enabled: Boolean) {
        viewModelScope.launch {
            reminderRepository.setEnabled(reminder.id, enabled)
            val updated = reminder.copy(enabled = enabled)
            if (enabled) reminderScheduler.schedule(updated) else reminderScheduler.cancel(reminder.id)
        }
    }

    fun deleteReminder(reminder: Reminder) {
        lastDeleted = reminder
        viewModelScope.launch {
            reminderScheduler.cancel(reminder.id)
            reminderRepository.deleteById(reminder.id)
        }
    }

    fun undoDelete() {
        val restored = lastDeleted ?: return
        lastDeleted = null
        viewModelScope.launch {
            val newId = reminderRepository.upsert(restored.copy(id = 0L))
            reminderScheduler.schedule(restored.copy(id = newId))
        }
    }

    companion object {
        fun factory(
            reminderRepository: ReminderRepository,
            reminderScheduler: ReminderScheduler
        ): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return RhythmViewModel(reminderRepository, reminderScheduler) as T
                }
            }
        }
    }
}
