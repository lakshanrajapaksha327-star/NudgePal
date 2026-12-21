package com.nudgepal.app.receiver

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.nudgepal.app.NudgePalApplication
import com.nudgepal.app.domain.reminder.ReminderScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Listens for exact-alarm special access changes (API 31+) and upgrades only
 * priority or medication reminders to exact scheduling when permission is granted.
 * Ordinary reminders stay on inexact scheduling.
 */
class ExactAlarmStateReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED) return
        val app = context.applicationContext as? NudgePalApplication ?: return
        val container = app.appContainer
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (!container.reminderScheduler.canScheduleExactAlarms()) return@launch
                val reminders = container.reminderRepository.getEnabled()
                reminders
                    .filter { ReminderScheduler.requiresExactTiming(it) }
                    .forEach { reminder ->
                        container.reminderScheduler.schedule(reminder)
                    }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
