package com.example.domain.engine

import com.example.data.local.NudgeLogEntity
import com.example.domain.model.NudgeLevel
import com.example.domain.model.NudgeResponse
import com.example.domain.model.UserPreferences
import java.util.Calendar
import java.util.TimeZone

data class GovernorDecision(
    val allowed: Boolean,
    val reason: String
)

/**
 * Enforces anti-annoyance and user-autonomy guardrails across all habit-coaching nudges.
 * Medication reminders are NEVER suppressed by coaching caps or dismissal back-off.
 */
object NudgeGovernor {
    const val BACKOFF_DURATION_MILLIS = 2L * 60L * 60L * 1000L // 2 hours
    const val DISMISS_BACKOFF_THRESHOLD = 3

    fun evaluate(
        prefs: UserPreferences,
        recentLogs: List<NudgeLogEntity>,
        nowMillis: Long,
        proposedCategory: String,
        todayDateKey: String,
        timeZone: TimeZone = TimeZone.getDefault()
    ): GovernorDecision {
        // Never suppress safety/medication reminders!
        if (proposedCategory.equals("MEDICATION", ignoreCase = true)) {
            return GovernorDecision(true, "Medication reminders are always allowed.")
        }

        if (!prefs.notificationsEnabled) {
            return GovernorDecision(false, "Notifications are paused by the user.")
        }

        if (prefs.coachingPausedToday && (prefs.pausedDate.isEmpty() || prefs.pausedDate == todayDateKey)) {
            return GovernorDecision(false, "Screen-time coaching is paused for today.")
        }

        if (prefs.quietHoursEnabled && isInQuietHours(nowMillis, prefs.quietHoursStart, prefs.quietHoursEnd, timeZone)) {
            return GovernorDecision(false, "Quiet hours are active.")
        }

        if (prefs.backoffUntilMillis > nowMillis) {
            return GovernorDecision(false, "Temporarily backing off after consecutive dismissals.")
        }

        val coachingLogs = recentLogs
            .filter { !it.messageCategory.equals("MEDICATION", ignoreCase = true) }
            .sortedByDescending { it.timestamp }

        // Check 3 consecutive dismissals back-off
        val responses = coachingLogs.filter { it.response != NudgeResponse.SENT.name }
        if (responses.size >= DISMISS_BACKOFF_THRESHOLD &&
            responses.take(DISMISS_BACKOFF_THRESHOLD).all { it.response == NudgeResponse.DISMISSED.name }
        ) {
            val latestDismissTime = responses.first().timestamp
            if (nowMillis - latestDismissTime < BACKOFF_DURATION_MILLIS) {
                return GovernorDecision(false, "Backing off after 3 consecutive dismissed nudges.")
            }
        }

        // Max per hour cap
        val oneHourAgo = nowMillis - (60L * 60L * 1000L)
        val sentLastHour = coachingLogs.count { it.timestamp >= oneHourAgo }
        if (sentLastHour >= prefs.maxNudgesPerHour) {
            return GovernorDecision(false, "Hourly nudge limit (${prefs.maxNudgesPerHour}) reached.")
        }

        // Max per day cap
        val dayStart = localDayStartMillis(nowMillis, timeZone)
        val sentToday = coachingLogs.count { it.timestamp >= dayStart }
        if (sentToday >= prefs.maxNudgesPerDay) {
            return GovernorDecision(false, "Daily nudge limit (${prefs.maxNudgesPerDay}) reached.")
        }

        // Avoid repeating the exact same message category back-to-back
        val latestSent = coachingLogs.firstOrNull()
        if (latestSent != null &&
            latestSent.messageCategory == proposedCategory &&
            nowMillis - latestSent.timestamp < (30L * 60L * 1000L)
        ) {
            return GovernorDecision(false, "Skipping repeated message category within 30 minutes.")
        }

        return GovernorDecision(true, "Allowed within user guardrails.")
    }

    fun isInQuietHours(
        nowMillis: Long,
        startHm: String,
        endHm: String,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Boolean {
        val startMins = parseMinutes(startHm) ?: return false
        val endMins = parseMinutes(endHm) ?: return false
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = nowMillis }
        val currentMins = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        return if (startMins <= endMins) {
            currentMins in startMins until endMins
        } else {
            // Overnight range, e.g. 22:00 -> 07:30
            currentMins >= startMins || currentMins < endMins
        }
    }

    fun localDayStartMillis(nowMillis: Long, timeZone: TimeZone = TimeZone.getDefault()): Long {
        return Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun parseMinutes(hm: String): Int? {
        val parts = hm.split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull()?.takeIf { it in 0..23 } ?: return null
        val m = parts[1].toIntOrNull()?.takeIf { it in 0..59 } ?: return null
        return h * 60 + m
    }
}
