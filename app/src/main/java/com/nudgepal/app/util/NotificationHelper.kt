package com.nudgepal.app.util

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
import com.example.R
import com.nudgepal.app.MainActivity
import com.nudgepal.app.receiver.AlarmReceiver
import com.nudgepal.app.receiver.NudgeActionReceiver

class NotificationHelper(private val context: Context) {

    init {
        ensureChannels()
    }

    fun hasNotificationPermission(): Boolean {
        val managerEnabled = runCatching {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }.getOrDefault(false)
        if (!managerEnabled) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun ensureChannels() {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val monitor = NotificationChannel(
            CHANNEL_MONITOR,
            context.getString(R.string.channel_monitor_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.channel_monitor_desc)
            setShowBadge(false)
        }

        val nudges = NotificationChannel(
            CHANNEL_NUDGES,
            context.getString(R.string.channel_nudges_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.channel_nudges_desc)
            setShowBadge(false)
        }

        val reminders = NotificationChannel(
            CHANNEL_REMINDERS,
            context.getString(R.string.channel_reminders_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.channel_reminders_desc)
        }

        val medication = NotificationChannel(
            CHANNEL_MEDICATION,
            context.getString(R.string.channel_medication_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.channel_medication_desc)
        }

        val weekly = NotificationChannel(
            CHANNEL_WEEKLY,
            context.getString(R.string.channel_weekly_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.channel_weekly_desc)
            setShowBadge(false)
        }

        nm.createNotificationChannel(monitor)
        nm.createNotificationChannel(nudges)
        nm.createNotificationChannel(reminders)
        nm.createNotificationChannel(medication)
        nm.createNotificationChannel(weekly)
    }

    fun showNudgeNotification(
        packageName: String,
        level: Int,
        messageId: String,
        logId: Long,
        body: String
    ): Boolean {
        if (!hasNotificationPermission()) return false
        ensureChannels()

        val notifId = if (packageName == com.nudgepal.app.domain.nudge.NudgeRuntimeState.GLOBAL_DAILY_PKG) {
            15_000 + level
        } else {
            ((packageName.hashCode() * 31 + level) and 0x0FFF) + 10_000
        }
        val title = when (level) {
            1 -> context.getString(R.string.nudge_notif_title_l1)
            2 -> context.getString(R.string.nudge_notif_title_l2)
            else -> context.getString(R.string.nudge_notif_title_l3)
        }

        val openIntent = PendingIntent.getActivity(
            context,
            notifId,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_TAB, "plan")
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_NUDGES)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(openIntent)
            .setDeleteIntent(nudgeActionIntent(NudgeActionReceiver.ACTION_DISMISSED, notifId + 4, packageName, level, messageId, logId, notifId))
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)

        if (level >= 2) {
            builder.addAction(
                0,
                context.getString(R.string.nudge_action_5_more),
                nudgeActionIntent(NudgeActionReceiver.ACTION_EXTEND_5M, notifId + 1, packageName, level, messageId, logId, notifId)
            )
            builder.addAction(
                0,
                context.getString(R.string.nudge_action_done),
                nudgeActionIntent(NudgeActionReceiver.ACTION_DONE, notifId + 2, packageName, level, messageId, logId, notifId)
            )
            builder.addAction(
                0,
                context.getString(R.string.nudge_action_later),
                nudgeActionIntent(NudgeActionReceiver.ACTION_LATER, notifId + 3, packageName, level, messageId, logId, notifId)
            )
        } else {
            builder.addAction(
                0,
                context.getString(R.string.nudge_action_done),
                nudgeActionIntent(NudgeActionReceiver.ACTION_DONE, notifId + 2, packageName, level, messageId, logId, notifId)
            )
            builder.addAction(
                0,
                context.getString(R.string.nudge_action_later),
                nudgeActionIntent(NudgeActionReceiver.ACTION_LATER, notifId + 3, packageName, level, messageId, logId, notifId)
            )
        }

        return runCatching {
            NotificationManagerCompat.from(context).notify(notifId, builder.build())
            true
        }.getOrDefault(false)
    }

    fun showReminderNotification(
        reminderId: Long,
        title: String,
        body: String,
        isMedication: Boolean
    ): Boolean {
        if (!hasNotificationPermission()) return false
        ensureChannels()

        val notifId = 20_000 + (reminderId and 0x7FFF).toInt()
        val openIntent = PendingIntent.getActivity(
            context,
            notifId,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_TAB, "rhythm")
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val doneIntent = PendingIntent.getBroadcast(
            context,
            notifId + 1000,
            Intent(context, AlarmReceiver::class.java).apply {
                action = AlarmReceiver.ACTION_DONE
                putExtra(AlarmReceiver.EXTRA_REMINDER_ID, reminderId)
                putExtra(AlarmReceiver.EXTRA_NOTIF_ID, notifId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val snoozeIntent = PendingIntent.getBroadcast(
            context,
            notifId + 2000,
            Intent(context, AlarmReceiver::class.java).apply {
                action = AlarmReceiver.ACTION_SNOOZE_10M
                putExtra(AlarmReceiver.EXTRA_REMINDER_ID, reminderId)
                putExtra(AlarmReceiver.EXTRA_NOTIF_ID, notifId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val channelId = if (isMedication) CHANNEL_MEDICATION else CHANNEL_REMINDERS
        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(openIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(if (isMedication) NotificationCompat.CATEGORY_REMINDER else NotificationCompat.CATEGORY_EVENT)
            .addAction(0, context.getString(R.string.reminder_action_done), doneIntent)
            .addAction(0, context.getString(R.string.reminder_action_snooze), snoozeIntent)

        return runCatching {
            NotificationManagerCompat.from(context).notify(notifId, builder.build())
            true
        }.getOrDefault(false)
    }

    fun showWeeklyReportNotification(body: String): Boolean {
        if (!hasNotificationPermission()) return false
        ensureChannels()

        val notifId = 35_001
        val openIntent = PendingIntent.getActivity(
            context,
            notifId,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_TAB, "plan")
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_WEEKLY)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(context.getString(R.string.weekly_report_title))
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(openIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(notifId, notification)
            true
        }.getOrDefault(false)
    }

    fun cancel(notifId: Int) {
        NotificationManagerCompat.from(context).cancel(notifId)
    }

    private fun nudgeActionIntent(
        action: String,
        requestCode: Int,
        packageName: String,
        level: Int,
        messageId: String,
        logId: Long,
        notifId: Int
    ): PendingIntent {
        val intent = Intent(context, NudgeActionReceiver::class.java).apply {
            this.action = action
            putExtra(NudgeActionReceiver.EXTRA_PACKAGE_NAME, packageName)
            putExtra(NudgeActionReceiver.EXTRA_LEVEL, level)
            putExtra(NudgeActionReceiver.EXTRA_MESSAGE_ID, messageId)
            putExtra(NudgeActionReceiver.EXTRA_LOG_ID, logId)
            putExtra(NudgeActionReceiver.EXTRA_NOTIF_ID, notifId)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        const val CHANNEL_MONITOR = "nudgepal_monitor"
        const val CHANNEL_NUDGES = "nudgepal_nudges"
        const val CHANNEL_REMINDERS = "nudgepal_reminders"
        const val CHANNEL_MEDICATION = "nudgepal_medication"
        const val CHANNEL_WEEKLY = "nudgepal_weekly"
        const val EXTRA_OPEN_TAB = "extra_open_tab"
    }
}
