package com.example.platform

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.domain.engine.NudgeCandidate
import com.example.domain.model.NudgeLevel

class NudgeNotificationHelper(private val context: Context) {

    companion object {
        const val CHANNEL_COACHING = "nudgepal_coaching"
        const val CHANNEL_MEDICATION = "nudgepal_medication"
        const val CHANNEL_OVERLAY = "nudgepal_overlay"
        const val CHANNEL_MONITOR = "nudgepal_session_monitor"

        const val ACTION_DONE = "com.example.nudgepal.ACTION_DONE"
        const val ACTION_EXTEND_5M = "com.example.nudgepal.ACTION_EXTEND_5M"
        const val ACTION_SNOOZE = "com.example.nudgepal.ACTION_SNOOZE"
        const val ACTION_DISMISSED = "com.example.nudgepal.ACTION_DISMISSED"

        const val EXTRA_LOG_ID = "extra_log_id"
        const val EXTRA_PACKAGE_NAME = "extra_package_name"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
        const val EXTRA_OPEN_ROUTE = "extra_open_route"

        const val ROUTE_SCHEDULE = "schedule"
    }

    init {
        ensureChannels()
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
    }

    fun ensureChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val coachingChannel = NotificationChannel(
            CHANNEL_COACHING,
            "Gentle Screen-Time Nudges",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Friendly optional check-ins when approaching or reaching your app goals."
            setShowBadge(false)
        }

        val medicationChannel = NotificationChannel(
            CHANNEL_MEDICATION,
            "Medication & Priority Reminders",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Clear, reliable reminders for medications and priority care tasks."
        }

        val overlayChannel = NotificationChannel(
            CHANNEL_OVERLAY,
            "Floating Companion",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Shown while your optional floating NudgePal bubble is visible."
            setShowBadge(false)
        }

        val monitorChannel = NotificationChannel(
            CHANNEL_MONITOR,
            "Session Awareness Monitor",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Persistent status while optional selected-app session awareness is running."
            setShowBadge(false)
        }

        nm.createNotificationChannel(coachingChannel)
        nm.createNotificationChannel(medicationChannel)
        nm.createNotificationChannel(overlayChannel)
        nm.createNotificationChannel(monitorChannel)
    }

    fun showCoachingNudge(candidate: NudgeCandidate, logId: Long): Boolean {
        if (!hasNotificationPermission()) return false
        ensureChannels()

        val notificationId = (candidate.packageName.hashCode() * 31 + candidate.level.code) and 0x7FFFFFFF
        val openIntent = PendingIntent.getActivity(
            context,
            notificationId,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val deleteIntent = actionPendingIntent(
            action = ACTION_DISMISSED,
            requestCode = notificationId + 400,
            logId = logId,
            packageName = candidate.packageName,
            notificationId = notificationId
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_COACHING)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(candidate.title)
            .setContentText(candidate.message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(candidate.message))
            .setContentIntent(openIntent)
            .setDeleteIntent(deleteIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setOnlyAlertOnce(true)

        builder.addAction(
            0,
            "I'm done",
            actionPendingIntent(ACTION_DONE, notificationId + 1, logId, candidate.packageName, notificationId)
        )
        if (candidate.level != NudgeLevel.WARNING_70) {
            builder.addAction(
                0,
                "5 more min",
                actionPendingIntent(ACTION_EXTEND_5M, notificationId + 2, logId, candidate.packageName, notificationId)
            )
        }
        builder.addAction(
            0,
            "Remind later",
            actionPendingIntent(ACTION_SNOOZE, notificationId + 3, logId, candidate.packageName, notificationId)
        )

        return try {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun showReminderNotification(
        reminderId: Long,
        title: String,
        body: String,
        isMedication: Boolean,
        isPriority: Boolean
    ): Boolean {
        if (!hasNotificationPermission()) return false
        ensureChannels()

        val notificationId = (20_000 + (reminderId and 0xFFFF)).toInt()
        val channelId = if (isMedication || isPriority) CHANNEL_MEDICATION else CHANNEL_COACHING
        val openIntent = PendingIntent.getActivity(
            context,
            notificationId,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_ROUTE, ROUTE_SCHEDULE)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val doneIntent = reminderActionPendingIntent(
            action = ReminderAlarmReceiver.ACTION_REMINDER_DONE,
            requestCode = notificationId + 1000,
            reminderId = reminderId,
            notificationId = notificationId
        )
        val snoozeIntent = reminderActionPendingIntent(
            action = ReminderAlarmReceiver.ACTION_REMINDER_SNOOZE,
            requestCode = notificationId + 2000,
            reminderId = reminderId,
            notificationId = notificationId
        )

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(openIntent)
            .setAutoCancel(true)
            .setPriority(
                if (isMedication || isPriority) NotificationCompat.PRIORITY_HIGH
                else NotificationCompat.PRIORITY_DEFAULT
            )
            .setCategory(
                if (isMedication) NotificationCompat.CATEGORY_REMINDER
                else NotificationCompat.CATEGORY_EVENT
            )
            .addAction(0, if (isMedication) "Mark Taken" else "Mark Done", doneIntent)
            .addAction(0, "Snooze", snoozeIntent)

        return try {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun showSessionAwarenessNotification(
        packageName: String,
        appName: String,
        message: String,
        logId: Long
    ): Boolean {
        if (!hasNotificationPermission()) return false
        ensureChannels()

        val notificationId = (45_000 + (packageName.hashCode() and 0x0FFF))
        val openIntent = PendingIntent.getActivity(
            context,
            notificationId,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val deleteIntent = actionPendingIntent(
            action = ACTION_DISMISSED,
            requestCode = notificationId + 400,
            logId = logId,
            packageName = packageName,
            notificationId = notificationId
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_COACHING)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Quick check-in · $appName")
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setContentIntent(openIntent)
            .setDeleteIntent(deleteIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setOnlyAlertOnce(true)
            .addAction(
                0,
                "Short breath",
                actionPendingIntent(ACTION_DONE, notificationId + 1, logId, packageName, notificationId)
            )
            .addAction(
                0,
                "Not now",
                actionPendingIntent(ACTION_SNOOZE, notificationId + 2, logId, packageName, notificationId)
            )

        return try {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun cancelNotification(notificationId: Int) {
        NotificationManagerCompat.from(context).cancel(notificationId)
    }

    private fun reminderActionPendingIntent(
        action: String,
        requestCode: Int,
        reminderId: Long,
        notificationId: Int
    ): PendingIntent {
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            this.action = action
            putExtra(ReminderAlarmReceiver.EXTRA_REMINDER_ID, reminderId)
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun actionPendingIntent(
        action: String,
        requestCode: Int,
        logId: Long,
        packageName: String,
        notificationId: Int
    ): PendingIntent {
        val intent = Intent(context, NudgeActionReceiver::class.java).apply {
            this.action = action
            putExtra(EXTRA_LOG_ID, logId)
            putExtra(EXTRA_PACKAGE_NAME, packageName)
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
