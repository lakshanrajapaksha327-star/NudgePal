package com.nudgepal.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.nudgepal.app.NudgePalApplication
import com.nudgepal.app.data.entity.NudgeLog
import com.nudgepal.app.domain.nudge.NudgeGovernor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Handles notification actions ("5 more min", "I'm done", "Remind me later")
 * and swipe dismissals (DELETE_INTENT) for gentle nudges.
 */
class NudgeActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val packageName = intent.getStringExtra(EXTRA_PACKAGE_NAME).orEmpty()
        val logId = intent.getLongExtra(EXTRA_LOG_ID, -1L)
        val notifId = intent.getIntExtra(EXTRA_NOTIF_ID, -1)

        val app = context.applicationContext as? NudgePalApplication ?: return
        val container = app.appContainer
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val now = System.currentTimeMillis()
                val settings = container.preferencesStore.settingsFlow.first()

                if (notifId > 0) {
                    container.notificationHelper.cancel(notifId)
                }

                when (action) {
                    ACTION_EXTEND_5M -> {
                        if (packageName == com.nudgepal.app.domain.nudge.NudgeRuntimeState.GLOBAL_DAILY_PKG) {
                            container.nudgeRuntimeState.addGlobalExtraMinutes(5, now)
                        } else if (packageName.isNotBlank()) {
                            container.nudgeRuntimeState.addExtraMinutes(packageName, 5, now)
                        }
                        if (logId > 0L) {
                            container.nudgeLogRepository.updateResponse(logId, NudgeLog.RESPONSE_SNOOZED)
                        }
                    }

                    ACTION_DONE -> {
                        if (logId > 0L) {
                            container.nudgeLogRepository.updateResponse(logId, NudgeLog.RESPONSE_FOLLOWED)
                        }
                    }

                    ACTION_LATER -> {
                        if (packageName == com.nudgepal.app.domain.nudge.NudgeRuntimeState.GLOBAL_DAILY_PKG) {
                            container.nudgeRuntimeState.setGlobalSnoozedForMinutes(
                                settings.intensity.snoozeMinutes,
                                now
                            )
                        } else if (packageName.isNotBlank()) {
                            container.nudgeRuntimeState.setSnoozedForMinutes(
                                packageName,
                                settings.intensity.snoozeMinutes,
                                now
                            )
                        }
                        if (logId > 0L) {
                            container.nudgeLogRepository.updateResponse(logId, NudgeLog.RESPONSE_SNOOZED)
                        }
                    }

                    ACTION_DISMISSED -> {
                        if (logId > 0L) {
                            container.nudgeLogRepository.updateResponse(logId, NudgeLog.RESPONSE_DISMISSED)
                        }
                        val recent = container.nudgeLogRepository.getRecent(15)
                        val backoffUntil = NudgeGovernor.computeBackoffAfterDismissal(recent, now)
                        if (backoffUntil != null) {
                            container.preferencesStore.setBackoffUntil(backoffUntil)
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_EXTEND_5M = "com.nudgepal.app.action.NUDGE_EXTEND_5M"
        const val ACTION_DONE = "com.nudgepal.app.action.NUDGE_DONE"
        const val ACTION_LATER = "com.nudgepal.app.action.NUDGE_LATER"
        const val ACTION_DISMISSED = "com.nudgepal.app.action.NUDGE_DISMISSED"

        const val EXTRA_PACKAGE_NAME = "extra_package_name"
        const val EXTRA_LEVEL = "extra_level"
        const val EXTRA_MESSAGE_ID = "extra_message_id"
        const val EXTRA_LOG_ID = "extra_log_id"
        const val EXTRA_NOTIF_ID = "extra_notif_id"
    }
}
