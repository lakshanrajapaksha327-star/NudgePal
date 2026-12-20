package com.example.platform

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.local.NudgePalDatabase
import com.example.data.local.UserPreferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Reschedules enabled reminders after device reboot, clock changes, or timezone changes.
 * Restarts OverlayService only when the user opted in AND overlay permission is still granted.
 */
class RescheduleRemindersReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_TIME_CHANGED &&
            action != Intent.ACTION_TIMEZONE_CHANGED
        ) {
            return
        }

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = NudgePalDatabase.getInstance(appContext)
                val reminders = db.reminderDao().getAll()
                val scheduler = ReminderScheduler(appContext)
                scheduler.rescheduleAll(reminders)

                val prefs = UserPreferencesDataStore(appContext).preferencesFlow.first()
                if (prefs.floatingBubbleEnabled && OverlayService.canDrawOverlays(appContext)) {
                    OverlayService.startIfPermitted(appContext)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
