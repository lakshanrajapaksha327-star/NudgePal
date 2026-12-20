package com.nudgepal.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.R
import com.nudgepal.app.NudgePalApplication
import com.nudgepal.app.domain.companion.CompanionMessages
import com.nudgepal.app.domain.companion.ReminderType
import com.nudgepal.app.util.TimeFormatters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Handles scheduled reminder alarms plus notification "Done" and "Snooze 10 min" actions.
 * Medication reminders bypass nudge caps, quiet hours, and pause-for-today and use plain text.
 */
class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: ACTION_FIRE
        val reminderId = intent.getLongExtra(EXTRA_REMINDER_ID, -1L)
        val notifId = intent.getIntExtra(EXTRA_NOTIF_ID, -1)
        if (reminderId <= 0L) return

        val app = context.applicationContext as? NudgePalApplication ?: return
        val container = app.appContainer
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (action) {
                    ACTION_DONE -> {
                        if (notifId > 0) container.notificationHelper.cancel(notifId)
                        container.reminderRepository.markCompleted(
                            id = reminderId,
                            dateKey = TimeFormatters.todayDateKey()
                        )
                    }

                    ACTION_SNOOZE_10M -> {
                        if (notifId > 0) container.notificationHelper.cancel(notifId)
                        container.reminderScheduler.snoozeTenMinutes(reminderId)
                    }

                    ACTION_FIRE -> {
                        val reminder = container.reminderRepository.getById(reminderId) ?: return@launch
                        if (!reminder.enabled) return@launch

                        val type = ReminderType.fromKey(reminder.type)
                        val isMedication = type == ReminderType.MEDICATION
                        val title = if (isMedication) {
                            context.getString(R.string.reminder_med_plain, reminder.title)
                        } else {
                            reminder.title
                        }
                        val body = when {
                            isMedication -> reminder.notes.ifBlank {
                                context.getString(R.string.reminder_med_plain, reminder.title)
                            }
                            type == ReminderType.WIND_DOWN -> context.getString(R.string.reminder_wind_down_body)
                            reminder.notes.isNotBlank() -> reminder.notes
                            else -> context.getString(CompanionMessages.reminderTypeLabelRes(type))
                        }

                        container.notificationHelper.showReminderNotification(
                            reminderId = reminder.id,
                            title = title,
                            body = body,
                            isMedication = isMedication
                        )

                        // Reschedule repeating reminders for next occurrence; disable completed one-time.
                        if (reminder.oneTimeDate.isNullOrBlank()) {
                            container.reminderScheduler.schedule(reminder)
                        } else {
                            container.reminderRepository.setEnabled(reminder.id, false)
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_FIRE = "com.nudgepal.app.action.REMINDER_FIRE"
        const val ACTION_DONE = "com.nudgepal.app.action.REMINDER_DONE"
        const val ACTION_SNOOZE_10M = "com.nudgepal.app.action.REMINDER_SNOOZE_10M"

        const val EXTRA_REMINDER_ID = "extra_reminder_id"
        const val EXTRA_NOTIF_ID = "extra_notif_id"
    }
}
