package com.example.platform

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.example.data.local.ReminderEntity
import com.example.domain.model.RepeatRule
import java.util.Calendar
import java.util.TimeZone

/**
 * Schedules real Android alarms for reminders using AlarmManager and unique PendingIntents.
 * Uses exact alarms only when explicitly requested AND permitted by the user/system;
 * gracefully falls back to inexact allow-while-idle alarms otherwise.
 */
class ReminderScheduler(private val context: Context) {

    private val alarmManager: AlarmManager?
        get() = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager

    fun canScheduleExactAlarms(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager?.canScheduleExactAlarms() ?: false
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

    fun scheduleReminder(reminder: ReminderEntity, nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (!reminder.isEnabled || reminder.id <= 0L) {
            cancelReminder(reminder.id)
            return false
        }
        val triggerAt = calculateNextTriggerMillis(reminder, nowMillis) ?: run {
            cancelReminder(reminder.id)
            return false
        }
        return scheduleAt(
            reminderId = reminder.id,
            triggerAtMillis = triggerAt,
            exactRequested = reminder.exactTimeRequested,
            requestCode = requestCodeFor(reminder.id)
        )
    }

    fun scheduleSnooze(
        reminder: ReminderEntity,
        snoozeMinutes: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (!reminder.isEnabled || reminder.id <= 0L) return false
        val safeMins = snoozeMinutes.coerceIn(1, 180)
        val triggerAt = nowMillis + safeMins * 60_000L
        return scheduleAt(
            reminderId = reminder.id,
            triggerAtMillis = triggerAt,
            exactRequested = reminder.exactTimeRequested,
            requestCode = snoozeRequestCodeFor(reminder.id)
        )
    }

    fun cancelReminder(reminderId: Long) {
        if (reminderId <= 0L) return
        val am = alarmManager ?: return
        am.cancel(buildPendingIntent(reminderId, requestCodeFor(reminderId), isSnooze = false))
        am.cancel(buildPendingIntent(reminderId, snoozeRequestCodeFor(reminderId), isSnooze = true))
    }

    fun rescheduleAll(reminders: List<ReminderEntity>, nowMillis: Long = System.currentTimeMillis()) {
        for (reminder in reminders) {
            if (reminder.isEnabled) {
                scheduleReminder(reminder, nowMillis)
            } else {
                cancelReminder(reminder.id)
            }
        }
    }

    private fun scheduleAt(
        reminderId: Long,
        triggerAtMillis: Long,
        exactRequested: Boolean,
        requestCode: Int
    ): Boolean {
        val am = alarmManager ?: return false
        val pendingIntent = buildPendingIntent(
            reminderId = reminderId,
            requestCode = requestCode,
            isSnooze = requestCode == snoozeRequestCodeFor(reminderId)
        )
        return try {
            if (exactRequested && canScheduleExactAlarms()) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            }
            true
        } catch (_: SecurityException) {
            runCatching {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            }.isSuccess
        }
    }

    private fun buildPendingIntent(reminderId: Long, requestCode: Int, isSnooze: Boolean): PendingIntent {
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            action = ReminderAlarmReceiver.ACTION_REMINDER_TRIGGER
            putExtra(ReminderAlarmReceiver.EXTRA_REMINDER_ID, reminderId)
            putExtra(ReminderAlarmReceiver.EXTRA_IS_SNOOZE, isSnooze)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        private const val BASE_REQUEST_CODE = 10_000
        private const val SNOOZE_OFFSET = 50_000

        fun requestCodeFor(reminderId: Long): Int = BASE_REQUEST_CODE + (reminderId and 0x7FFF).toInt()
        fun snoozeRequestCodeFor(reminderId: Long): Int = BASE_REQUEST_CODE + SNOOZE_OFFSET + (reminderId and 0x7FFF).toInt()

        /**
         * Pure, unit-testable next trigger calculation supporting:
         * ONCE, DAILY, WEEKLY, SELECTED_DAYS ("MON,WED,FRI"), and CUSTOM_DAYS (every N days).
         * Returns null when disabled or when a one-time reminder is already in the past.
         */
        fun calculateNextTriggerMillis(
            reminder: ReminderEntity,
            nowMillis: Long,
            timeZone: TimeZone = TimeZone.getDefault()
        ): Long? {
            if (!reminder.isEnabled) return null

            val hour = reminder.timeHour
            val minute = reminder.timeMinute

            fun calendarAt(year: Int, monthZeroBased: Int, dayOfMonth: Int): Calendar {
                return Calendar.getInstance(timeZone).apply {
                    set(Calendar.YEAR, year)
                    set(Calendar.MONTH, monthZeroBased)
                    set(Calendar.DAY_OF_MONTH, dayOfMonth)
                    set(Calendar.HOUR_OF_DAY, hour)
                    set(Calendar.MINUTE, minute)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
            }

            val parsedAnchor = parseDateKey(reminder.scheduledDate, timeZone)

            return when (reminder.repeatRuleEnum) {
                RepeatRule.ONCE -> {
                    val cal = if (parsedAnchor != null) {
                        calendarAt(parsedAnchor.first, parsedAnchor.second, parsedAnchor.third)
                    } else {
                        Calendar.getInstance(timeZone).apply {
                            timeInMillis = nowMillis
                            set(Calendar.HOUR_OF_DAY, hour)
                            set(Calendar.MINUTE, minute)
                            set(Calendar.SECOND, 0)
                            set(Calendar.MILLISECOND, 0)
                        }
                    }
                    if (cal.timeInMillis > nowMillis) cal.timeInMillis else null
                }

                RepeatRule.DAILY -> {
                    val cal = Calendar.getInstance(timeZone).apply {
                        timeInMillis = nowMillis
                        set(Calendar.HOUR_OF_DAY, hour)
                        set(Calendar.MINUTE, minute)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }
                    if (cal.timeInMillis <= nowMillis) {
                        cal.add(Calendar.DAY_OF_YEAR, 1)
                    }
                    cal.timeInMillis
                }

                RepeatRule.WEEKLY -> {
                    val cal = if (parsedAnchor != null) {
                        calendarAt(parsedAnchor.first, parsedAnchor.second, parsedAnchor.third)
                    } else {
                        Calendar.getInstance(timeZone).apply {
                            timeInMillis = nowMillis
                            set(Calendar.HOUR_OF_DAY, hour)
                            set(Calendar.MINUTE, minute)
                            set(Calendar.SECOND, 0)
                            set(Calendar.MILLISECOND, 0)
                        }
                    }
                    while (cal.timeInMillis <= nowMillis) {
                        cal.add(Calendar.DAY_OF_YEAR, 7)
                    }
                    cal.timeInMillis
                }

                RepeatRule.SELECTED_DAYS -> {
                    val targetDays = parseSelectedDays(reminder.selectedDays)
                    if (targetDays.isEmpty()) {
                        // Fall back safely to daily if user left weekday selection empty
                        return calculateNextTriggerMillis(
                            reminder.copy(repeatRule = RepeatRule.DAILY.name),
                            nowMillis,
                            timeZone
                        )
                    }
                    val cal = Calendar.getInstance(timeZone).apply {
                        timeInMillis = nowMillis
                        set(Calendar.HOUR_OF_DAY, hour)
                        set(Calendar.MINUTE, minute)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }
                    for (offset in 0..7) {
                        val candidate = cal.clone() as Calendar
                        candidate.add(Calendar.DAY_OF_YEAR, offset)
                        if (candidate.get(Calendar.DAY_OF_WEEK) in targetDays &&
                            candidate.timeInMillis > nowMillis
                        ) {
                            return candidate.timeInMillis
                        }
                    }
                    null
                }

                RepeatRule.CUSTOM_DAYS -> {
                    val interval = reminder.customIntervalDays.coerceIn(1, 365)
                    val cal = if (parsedAnchor != null) {
                        calendarAt(parsedAnchor.first, parsedAnchor.second, parsedAnchor.third)
                    } else {
                        Calendar.getInstance(timeZone).apply {
                            timeInMillis = nowMillis
                            set(Calendar.HOUR_OF_DAY, hour)
                            set(Calendar.MINUTE, minute)
                            set(Calendar.SECOND, 0)
                            set(Calendar.MILLISECOND, 0)
                        }
                    }
                    // Jump efficiently to the first occurrence strictly after nowMillis
                    if (cal.timeInMillis <= nowMillis) {
                        val intervalMillis = interval * 86_400_000L
                        val steps = ((nowMillis - cal.timeInMillis) / intervalMillis).toInt()
                        if (steps > 0) {
                            cal.add(Calendar.DAY_OF_YEAR, steps * interval)
                        }
                        while (cal.timeInMillis <= nowMillis) {
                            cal.add(Calendar.DAY_OF_YEAR, interval)
                        }
                    }
                    cal.timeInMillis
                }
            }
        }

        private fun parseDateKey(dateKey: String, timeZone: TimeZone): Triple<Int, Int, Int>? {
            val trimmed = dateKey.trim()
            if (trimmed.length != 10) return null
            val parts = trimmed.split("-")
            if (parts.size != 3) return null
            val y = parts[0].toIntOrNull() ?: return null
            val m = parts[1].toIntOrNull() ?: return null
            val d = parts[2].toIntOrNull() ?: return null
            if (m !in 1..12 || d !in 1..31) return null
            // Validate calendar date lightly
            Calendar.getInstance(timeZone).apply {
                isLenient = false
                set(y, m - 1, d)
                runCatching { timeInMillis }.getOrNull() ?: return null
            }
            return Triple(y, m - 1, d)
        }

        private fun parseSelectedDays(csv: String): Set<Int> {
            return csv.split(",")
                .map { it.trim().uppercase() }
                .mapNotNull { token ->
                    when (token) {
                        "SUN", "SUNDAY" -> Calendar.SUNDAY
                        "MON", "MONDAY" -> Calendar.MONDAY
                        "TUE", "TUESDAY" -> Calendar.TUESDAY
                        "WED", "WEDNESDAY" -> Calendar.WEDNESDAY
                        "THU", "THURSDAY" -> Calendar.THURSDAY
                        "FRI", "FRIDAY" -> Calendar.FRIDAY
                        "SAT", "SATURDAY" -> Calendar.SATURDAY
                        else -> null
                    }
                }
                .toSet()
        }
    }
}
