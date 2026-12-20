package com.example.platform

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.example.data.local.NudgePalDatabase
import com.example.data.local.UserPreferencesDataStore
import com.example.domain.engine.NudgeGovernor
import com.example.domain.model.NudgeResponse
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Handles notification action taps and swipe-dismissals even when the app UI is closed.
 * Persists user responses to NudgeLogEntity and enforces consecutive-dismiss back-off.
 */
class NudgeActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val logId = intent.getLongExtra(NudgeNotificationHelper.EXTRA_LOG_ID, -1L)
        val packageName = intent.getStringExtra(NudgeNotificationHelper.EXTRA_PACKAGE_NAME).orEmpty()
        val notificationId = intent.getIntExtra(NudgeNotificationHelper.EXTRA_NOTIFICATION_ID, -1)

        if (notificationId != -1) {
            NotificationManagerCompat.from(context).cancel(notificationId)
        }

        val response = when (intent.action) {
            NudgeNotificationHelper.ACTION_DONE -> NudgeResponse.DONE
            NudgeNotificationHelper.ACTION_EXTEND_5M -> NudgeResponse.EXTEND_5M
            NudgeNotificationHelper.ACTION_SNOOZE -> NudgeResponse.SNOOZED
            NudgeNotificationHelper.ACTION_DISMISSED -> NudgeResponse.DISMISSED
            else -> return
        }

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = NudgePalDatabase.getInstance(context)
                if (logId > 0L) {
                    db.nudgeLogDao().updateResponse(logId, response.name)
                }

                // If user tapped "5 more minutes", gently bump currentGoalMillis by 5 min
                if (response == NudgeResponse.EXTEND_5M && packageName.isNotBlank()) {
                    val limit = db.appLimitDao().getByPackage(packageName)
                    if (limit != null) {
                        db.appLimitDao().upsert(
                            limit.copy(currentGoalMillis = limit.currentGoalMillis + (5L * 60_000L))
                        )
                    }
                }

                // If 3 consecutive coaching nudges were dismissed, record temporary back-off
                if (response == NudgeResponse.DISMISSED) {
                    val recent = db.nudgeLogDao().getRecentUserResponses(NudgeGovernor.DISMISS_BACKOFF_THRESHOLD)
                    if (recent.size >= NudgeGovernor.DISMISS_BACKOFF_THRESHOLD &&
                        recent.all { it.response == NudgeResponse.DISMISSED.name }
                    ) {
                        UserPreferencesDataStore(context)
                            .updateBackoffUntil(System.currentTimeMillis() + NudgeGovernor.BACKOFF_DURATION_MILLIS)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
