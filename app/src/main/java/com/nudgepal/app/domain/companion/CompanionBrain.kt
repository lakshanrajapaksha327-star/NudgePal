package com.nudgepal.app.domain.companion

import com.nudgepal.app.data.entity.NudgeLog
import java.time.Instant
import java.time.ZoneId

data class CompanionContext(
    val personality: CompanionPersonality,
    val nickname: String,
    val appName: String = "",
    val minutesLeft: Int = 0,
    val streakDays: Int = 0,
    val whyText: String = "",
    val timeSaved: String = "0m",
    val mood: CompanionMood = CompanionMood.Happy,
    val nowMillis: Long = System.currentTimeMillis(),
    val lastUsedIds: List<String> = emptyList(),
    val historicalLogs: List<NudgeLog> = emptyList()
)

data class SelectedCompanionMessage(
    val id: String,
    val category: MessageCategory,
    val text: String
)

/**
 * Pure Kotlin companion brain selecting varied, autonomy-supportive messages using:
 * - time of day
 * - streak & mood
 * - last 5 shown message IDs (avoid repeats)
 * - NudgeLog response history (favor "followed" or "snoozed" over "dismissed")
 */
object CompanionBrain {

    const val GREETING_COOLDOWN_MILLIS = 3L * 60L * 60L * 1000L
    const val RECENT_HISTORY_LIMIT = 5

    fun timeBucketFor(
        nowMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): TimeOfDayBucket {
        val hour = Instant.ofEpochMilli(nowMillis).atZone(zoneId).hour
        return when (hour) {
            in 5..11 -> TimeOfDayBucket.MORNING
            in 12..17 -> TimeOfDayBucket.AFTERNOON
            in 18..21 -> TimeOfDayBucket.EVENING
            else -> TimeOfDayBucket.LATE_NIGHT
        }
    }

    fun shouldShowHomeGreeting(lastGreetingAtMillis: Long, nowMillis: Long): Boolean {
        if (lastGreetingAtMillis <= 0L) return true
        return (nowMillis - lastGreetingAtMillis) >= GREETING_COOLDOWN_MILLIS
    }

    fun pick(
        category: MessageCategory,
        context: CompanionContext,
        zoneId: ZoneId = ZoneId.systemDefault(),
        seed: Long = context.nowMillis
    ): SelectedCompanionMessage {
        val bucket = if (category == MessageCategory.GREETING) timeBucketFor(context.nowMillis, zoneId) else null
        val candidates = CompanionMessages.variantsFor(context.personality, category, bucket)
        val avoid = context.lastUsedIds.takeLast(RECENT_HISTORY_LIMIT).toSet()
        val fresh = candidates.filterNot { it.id in avoid }.ifEmpty { candidates }

        val chosen = if (context.historicalLogs.isNotEmpty()) {
            val ranked = fresh.sortedByDescending { variant -> scoreVariant(variant.id, context.historicalLogs) }
            val topScore = scoreVariant(ranked.first().id, context.historicalLogs)
            val topTie = ranked.filter { scoreVariant(it.id, context.historicalLogs) >= topScore - 0.05 }
            topTie[((seed and 0x7FFFFFFFL) % topTie.size).toInt()]
        } else {
            fresh[((seed and 0x7FFFFFFFL) % fresh.size).toInt()]
        }

        val text = if (category == MessageCategory.MEDICATION_REMINDER) {
            CompanionMessages.format(
                variant = chosen,
                nickname = context.nickname,
                appName = context.appName.ifBlank { "medication" }
            )
        } else {
            CompanionMessages.format(
                variant = chosen,
                nickname = context.nickname,
                appName = context.appName,
                minutesLeft = context.minutesLeft,
                streakDays = context.streakDays,
                whyText = context.whyText,
                timeSaved = context.timeSaved
            )
        }

        return SelectedCompanionMessage(
            id = chosen.id,
            category = category,
            text = text
        )
    }

    fun pickSingleReplacement(context: CompanionContext, seed: Long = context.nowMillis): SelectedCompanionMessage {
        return pick(MessageCategory.REPLACEMENT_SUGGESTION, context, seed = seed)
    }

    /**
     * Scores a message variant using response history:
     * favors "followed" (1.0) and "snoozed" (0.6) over "dismissed" (-0.4).
     */
    fun scoreVariant(messageId: String, logs: List<NudgeLog>): Double {
        val relevant = logs.filter { it.messageId == messageId && it.userResponse != NudgeLog.RESPONSE_SENT }
        if (relevant.isEmpty()) return 0.55 // slight curiosity bonus for untested variants
        val sum = relevant.sumOf { log ->
            when (log.userResponse) {
                NudgeLog.RESPONSE_FOLLOWED -> 1.0
                NudgeLog.RESPONSE_SNOOZED -> 0.6
                NudgeLog.RESPONSE_DISMISSED -> -0.4
                else -> 0.0
            }
        }
        return (sum + 0.5) / (relevant.size.toDouble() + 1.0)
    }

    fun appendRecentId(current: List<String>, newId: String): List<String> {
        return (current.filterNot { it == newId } + newId).takeLast(RECENT_HISTORY_LIMIT)
    }
}
