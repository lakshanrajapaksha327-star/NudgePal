package com.example.platform

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.local.NudgePalDatabase
import com.example.data.local.UserPreferencesDataStore
import com.example.domain.engine.CompanionEngine
import com.example.domain.model.MessageCategory
import com.example.domain.model.ReminderCategory
import com.example.domain.model.RepeatRule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Handles scheduled reminder triggers and notification action buttons (Mark Taken/Done, Snooze).
 * Medication reminders use direct, clear language and are never suppressed by screen-time back-off.
 */
class ReminderAlarmReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_REMINDER_TRIGGER = "com.example.nudgepal.ACTION_REMINDER_TRIGGER"
        const val ACTION_REMINDER_DONE = "com.example.nudgepal.ACTION_REMINDER_DONE"
        const val ACTION_REMINDER_SNOOZE = "com.example.nudgepal.ACTION_REMINDER_SNOOZE"

        const val EXTRA_REMINDER_ID = "extra_reminder_id"
        const val EXTRA_IS_SNOOZE = "extra_is_snooze"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val reminderId = intent.getLongExtra(EXTRA_REMINDER_ID, -1L)
        if (reminderId <= 0L) return

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        val notificationId = intent.getIntExtra(
            NudgeNotificationHelper.EXTRA_NOTIFICATION_ID,
            (20_000 + (reminderId and 0xFFFF)).toInt()
        )
        val isSnooze = intent.getBooleanExtra(EXTRA_IS_SNOOZE, false)

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = NudgePalDatabase.getInstance(appContext)
                val dao = db.reminderDao()
                val reminder = dao.getById(reminderId) ?: return@launch
                val notificationHelper = NudgeNotificationHelper(appContext)
                val scheduler = ReminderScheduler(appContext)
                val prefs = UserPreferencesDataStore(appContext).preferencesFlow.first()

                when (intent.action) {
                    ACTION_REMINDER_TRIGGER -> {
                        if (!reminder.isEnabled) return@launch
                        val isMedication = reminder.categoryEnum == ReminderCategory.MEDICATION

                        val body = if (isMedication) {
                            CompanionEngine.message(MessageCategory.MEDICATION_WORDING, prefs.personality)
                        } else if (reminder.description.isNotBlank()) {
                            reminder.description
                        } else {
                            "Scheduled for ${reminder.formattedTime}."
                        }

                        // Medication reminders always attempt delivery regardless of coaching pause/back-off
                        notificationHelper.showReminderNotification(
                            reminderId = reminder.id,
                            title = reminder.title,
                            body = body,
                            isMedication = isMedication,
                            isPriority = reminder.priority
                        )

                        // Reschedule next repeating occurrence (skip overwriting regular alarm on snooze trigger)
                        if (!isSnooze && reminder.repeatRuleEnum != RepeatRule.ONCE) {
                            val nextNow = System.currentTimeMillis() + 61_000L
                            scheduler.scheduleReminder(reminder, nextNow)
                        }
                    }

                    ACTION_REMINDER_DONE -> {
                        val nowLabel = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date())
                        dao.update(
                            reminder.copy(
                                isCompletedToday = true,
                                completedAtLabel = nowLabel,
                                snoozeMinutes = 0
                            )
                        )
                        notificationHelper.cancelNotification(notificationId)
                    }

                    ACTION_REMINDER_SNOOZE -> {
                        val snoozeMins = prefs.snoozeDurationMinutes.coerceIn(5, 60)
                        val updated = reminder.copy(
                            snoozeMinutes = (reminder.snoozeMinutes + snoozeMins).coerceAtMost(180),
                            isCompletedToday = false,
                            completedAtLabel = null
                        )
                        dao.update(updated)
                        scheduler.scheduleSnooze(updated, snoozeMins)
                        notificationHelper.cancelNotification(notificationId)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
