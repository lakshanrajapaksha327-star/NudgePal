package com.nudgepal.app.domain.companion

import com.nudgepal.app.data.entity.DailyStat
import com.nudgepal.app.data.entity.PauseLog
import java.time.Instant
import java.time.ZoneId

/**
 * Pure Kotlin check for the Stage 8 "gentle help" card.
 * Only triggers when BOTH late-night phone use (or repeated over-goal days) AND negative
 * reflective answers recur across a week window. Never diagnoses or scares.
 */
object GentleHelpEvaluator {

    private val distressKeywords = listOf(
        "anxious", "hopeless", "can't stop", "cant stop", "stressed", "overwhelmed",
        "lonely", "depressed", "exhausted", "terrible", "awful", "hate myself",
        "miserable", "stuck", "empty", "tired of", "bad"
    )

    fun shouldShowGentleHelp(
        pauseLogs: List<PauseLog>,
        recentStats: List<DailyStat>,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Boolean {
        val sevenDaysAgo = nowMillis - 7L * 24L * 60L * 60L * 1000L
        val weekPauses = pauseLogs.filter { it.timestamp >= sevenDaysAgo }

        val lateNightDays = weekPauses
            .filter { log ->
                val hour = Instant.ofEpochMilli(log.timestamp).atZone(zoneId).hour
                hour >= 23 || hour < 5
            }
            .map { it.dateKey }
            .toSet()

        val negativeReflectionDays = weekPauses
            .filter { log -> containsNegativeReflection(log.reflectionText) }
            .map { it.dateKey }
            .toSet()

        val missedGoalDays = recentStats.sortedByDescending { it.date }.take(7).count { !it.goalMet }

        val repeatedLateNight = lateNightDays.size >= 3 || (lateNightDays.size >= 2 && missedGoalDays >= 4)
        val repeatedNegative = negativeReflectionDays.size >= 2

        return repeatedLateNight && repeatedNegative
    }

    fun containsNegativeReflection(text: String): Boolean {
        if (text.isBlank()) return false
        val lower = text.lowercase()
        return distressKeywords.any { lower.contains(it) }
    }
}
