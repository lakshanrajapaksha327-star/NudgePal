package com.nudgepal.app.domain.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.nudgepal.app.data.entity.Reminder
import com.nudgepal.app.receiver.AlarmReceiver
import com.nudgepal.app.util.TimeFormatters
import java.time.DayOfWeek
import java.time.ZonedDateTime

/**
 * Schedules reminders via AlarmManager with exact alarms when permitted on API 31+,
 * and a clear inexact fallback otherwise. Never uses USE_EXACT_ALARM.
 */
class ReminderScheduler(private val context: Context) {

    private val alarmManager: AlarmManager?
        get() = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager

    fun canScheduleExactAlarms(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager?.canScheduleExactAlarms() == true
        } else {
            true
        }
    }

    fun exactAlarmSettingsIntent(): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.parse("package:${context.packageName}")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
        }
    }

    /**
     * Returns true if scheduled with exact timing, false if scheduled with inexact fallback or skipped.
     * Exact alarms are reserved strictly for priority or medication reminders.
     */
    fun schedule(reminder: Reminder, skipToday: Boolean = false): Boolean {
        val am = alarmManager ?: return false
        cancel(reminder.id)
        if (!reminder.enabled) return false

        val triggerMillis = computeNextTriggerMillis(
            reminder = reminder,
            now = ZonedDateTime.now(),
            skipToday = skipToday
        ) ?: return false
        val pending = pendingIntentFor(reminder.id)

        val wantsExact = requiresExactTiming(reminder)
        return if (wantsExact && canScheduleExactAlarms()) {
            runCatching {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pending)
                true
            }.getOrElse {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pending)
                false
            }
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pending)
            false
        }
    }

    fun snoozeTenMinutes(reminderId: Long, useExactIfAllowed: Boolean = false) {
        val am = alarmManager ?: return
        val triggerMillis = System.currentTimeMillis() + 10L * 60L * 1000L
        val pending = pendingIntentFor(reminderId, requestCodeOffset = 50_000)
        am.cancel(pending)
        if (useExactIfAllowed && canScheduleExactAlarms()) {
            runCatching {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pending)
            }.onFailure {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pending)
            }
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pending)
        }
    }

    fun cancel(reminderId: Long) {
        val am = alarmManager ?: return
        am.cancel(pendingIntentFor(reminderId))
        am.cancel(pendingIntentFor(reminderId, requestCodeOffset = 50_000))
    }

    private fun pendingIntentFor(reminderId: Long, requestCodeOffset: Int = 0): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_FIRE
            putExtra(AlarmReceiver.EXTRA_REMINDER_ID, reminderId)
        }
        val reqCode = requestCodeOffset + (reminderId and 0x7FFF).toInt()
        return PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        fun requiresExactTiming(reminder: Reminder): Boolean {
            return reminder.priority || reminder.type == com.nudgepal.app.domain.companion.ReminderType.MEDICATION.key
        }

        /**
         * Pure-Kotlin next-trigger calculator supporting one-time YYYY-MM-DD dates
         * and repeating weekday bitmasks (bit 0 = Monday .. bit 6 = Sunday).
         * When [skipToday] is true, today's occurrence is skipped (used after early completion).
         */
        fun computeNextTriggerMillis(
            reminder: Reminder,
            now: ZonedDateTime,
            skipToday: Boolean = false
        ): Long? {
            val (hour, minute) = TimeFormatters.parseHourMinute(reminder.timeOfDay, 9, 0)

            val oneTime = reminder.oneTimeDate?.takeIf { it.isNotBlank() }
                ?.let { TimeFormatters.localDateFromKey(it) }
            if (oneTime != null) {
                if (skipToday && oneTime == now.toLocalDate()) return null
                val target = oneTime.atTime(hour, minute).atZone(now.zone)
                return if (target.isAfter(now)) target.toInstant().toEpochMilli() else null
            }

            val mask = if (reminder.repeatDays == 0) Reminder.ALL_DAYS_MASK else reminder.repeatDays
            val startOffset = if (skipToday) 1 else 0
            for (dayOffset in startOffset..7) {
                val candidateDate = now.toLocalDate().plusDays(dayOffset.toLong())
                val bit = dayBitFor(candidateDate.dayOfWeek)
                if ((mask and bit) == 0) continue
                val candidate = candidateDate.atTime(hour, minute).atZone(now.zone)
                if (candidate.isAfter(now.plusSeconds(1))) {
                    return candidate.toInstant().toEpochMilli()
                }
            }
            return null
        }

        fun dayBitFor(dayOfWeek: DayOfWeek): Int = when (dayOfWeek) {
            DayOfWeek.MONDAY -> Reminder.DAY_MON
            DayOfWeek.TUESDAY -> Reminder.DAY_TUE
            DayOfWeek.WEDNESDAY -> Reminder.DAY_WED
            DayOfWeek.THURSDAY -> Reminder.DAY_THU
            DayOfWeek.FRIDAY -> Reminder.DAY_FRI
            DayOfWeek.SATURDAY -> Reminder.DAY_SAT
            DayOfWeek.SUNDAY -> Reminder.DAY_SUN
        }
    }
}
