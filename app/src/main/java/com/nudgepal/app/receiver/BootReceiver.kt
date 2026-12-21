package com.nudgepal.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.nudgepal.app.NudgePalApplication
import com.nudgepal.app.service.BubbleService
import com.nudgepal.app.service.MonitorService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Reschedules all enabled reminders after reboot, time change, or timezone change,
 * and restarts MonitorService/BubbleService only if the user explicitly enabled them.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val allowed = action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_TIME_CHANGED ||
            action == Intent.ACTION_TIMEZONE_CHANGED
        if (!allowed) return

        val app = context.applicationContext as? NudgePalApplication ?: return
        val container = app.appContainer
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val reminders = container.reminderRepository.getEnabled()
                reminders.forEach { reminder ->
                    container.reminderScheduler.schedule(reminder)
                }

                if (action == Intent.ACTION_BOOT_COMPLETED) {
                    val settings = container.preferencesStore.settingsFlow.first()
                    if (settings.monitoringEnabled && container.usageRepository.hasUsageAccess()) {
                        val started = MonitorService.start(context)
                        if (started) {
                            container.nudgeRuntimeState.recordMonitorHeartbeat()
                        }
                    }
                    if (settings.bubbleEnabled) {
                        BubbleService.start(context)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
