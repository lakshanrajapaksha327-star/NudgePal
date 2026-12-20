package com.nudgepal.app.domain.nudge

import com.nudgepal.app.data.entity.NudgeLog
import com.nudgepal.app.util.TimeFormatters

enum class GovernorBlockReason {
    ALLOWED,
    PAUSED_FOR_TODAY,
    QUIET_HOURS,
    ACTIVE_CALL,
    BACKOFF_ACTIVE,
    HOURLY_CAP_REACHED,
    DAILY_CAP_REACHED
}

data class GovernorInput(
    val nowMillis: Long,
    val todayDateKey: String,
    val quietStart: String,
    val quietEnd: String,
    val nudgesPausedDate: String,
    val maxPerHour: Int,
    val maxPerDay: Int,
    val backoffUntilMillis: Long,
    val isInCall: Boolean,
    val isMedicationReminder: Boolean,
    val recentLogs: List<NudgeLog>
)

/**
 * Pure Kotlin anti-annoyance governor enforcing caps, quiet hours, active-call silence,
 * pause-for-today, and a 3-hour back-off after 3 consecutive dismissals.
 * Medication reminders bypass all caps and quiet hours.
 */
object NudgeGovernor {
    const val THREE_HOURS_MILLIS = 3L * 60L * 60L * 1000L
    const val ONE_HOUR_MILLIS = 60L * 60L * 1000L

    fun evaluate(input: GovernorInput): GovernorBlockReason {
        if (input.isMedicationReminder) return GovernorBlockReason.ALLOWED
        if (input.isInCall) return GovernorBlockReason.ACTIVE_CALL
        if (input.nudgesPausedDate == input.todayDateKey) return GovernorBlockReason.PAUSED_FOR_TODAY
        if (TimeFormatters.isQuietHoursNow(input.quietStart, input.quietEnd, input.nowMillis)) {
            return GovernorBlockReason.QUIET_HOURS
        }
        if (input.backoffUntilMillis > input.nowMillis) return GovernorBlockReason.BACKOFF_ACTIVE

        val dayStart = TimeFormatters.startOfLocalDayMillis(input.nowMillis)
        val hourStart = input.nowMillis - ONE_HOUR_MILLIS

        val sentToday = input.recentLogs.count { it.timestamp >= dayStart }
        if (sentToday >= input.maxPerDay.coerceAtLeast(1)) return GovernorBlockReason.DAILY_CAP_REACHED

        val sentLastHour = input.recentLogs.count { it.timestamp >= hourStart }
        if (sentLastHour >= input.maxPerHour.coerceAtLeast(1)) return GovernorBlockReason.HOURLY_CAP_REACHED

        return GovernorBlockReason.ALLOWED
    }

    /**
     * Checks the 3 most recent logs ordered newest-first; if all 3 were dismissed,
     * returns a new back-off deadline 3 hours from [nowMillis].
     */
    fun computeBackoffAfterDismissal(
        recentLogsNewestFirst: List<NudgeLog>,
        nowMillis: Long
    ): Long? {
        val responded = recentLogsNewestFirst
            .filter { it.userResponse != NudgeLog.RESPONSE_SENT }
            .take(3)
        if (responded.size < 3) return null
        val allDismissed = responded.all { it.userResponse == NudgeLog.RESPONSE_DISMISSED }
        return if (allDismissed) nowMillis + THREE_HOURS_MILLIS else null
    }
}
