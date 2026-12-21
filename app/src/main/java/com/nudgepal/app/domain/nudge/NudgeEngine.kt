package com.nudgepal.app.domain.nudge

import com.nudgepal.app.data.entity.AppLimit
import com.nudgepal.app.data.entity.NudgeLog
import com.nudgepal.app.domain.companion.CompanionBrain
import com.nudgepal.app.domain.companion.CompanionContext
import com.nudgepal.app.domain.companion.CompanionMessages
import com.nudgepal.app.domain.companion.CompanionMood
import com.nudgepal.app.domain.companion.CompanionPersonality
import com.nudgepal.app.domain.companion.MessageCategory
import com.nudgepal.app.domain.companion.NudgeIntensity
import com.nudgepal.app.domain.companion.NudgeMessageVariant
import com.nudgepal.app.util.TimeFormatters

data class NudgeDecisionInput(
    val limit: AppLimit,
    val usedMinutesToday: Int,
    val extraMinutesGranted: Int,
    val snoozedUntilMillis: Long,
    val lastLevelSentToday: Int,
    val lastNudgeAtMillis: Long,
    val reopenedAfterLevel2: Boolean,
    val intensity: NudgeIntensity,
    val personality: CompanionPersonality,
    val nickname: String,
    val whyText: String,
    val governorInput: GovernorInput,
    val historicalLogs: List<NudgeLog>,
    val streakDays: Int = 0,
    val timeSaved: String = "0m",
    val lastUsedIds: List<String> = emptyList(),
    val mood: CompanionMood = CompanionMood.Happy,
    val effectiveLimitMinutes: Int? = null
)

data class GlobalDailyNudgeInput(
    val dailyGoalMinutes: Int,
    val totalUsedMinutesToday: Int,
    val extraMinutesGranted: Int,
    val snoozedUntilMillis: Long,
    val lastLevelSentToday: Int,
    val lastNudgeAtMillis: Long,
    val intensity: NudgeIntensity,
    val personality: CompanionPersonality,
    val nickname: String,
    val whyText: String,
    val governorInput: GovernorInput,
    val historicalLogs: List<NudgeLog>,
    val streakDays: Int = 0,
    val timeSaved: String = "0m",
    val lastUsedIds: List<String> = emptyList(),
    val mood: CompanionMood = CompanionMood.Happy
)

sealed interface NudgeDecision {
    data class DoNotNudge(val reason: String) : NudgeDecision
    data class SendNudge(
        val level: Int,
        val messageId: String,
        val messageText: String,
        val snoozeMinutes: Int,
        val replacementSuggestion: String? = null
    ) : NudgeDecision
}

/**
 * Pure Kotlin nudge engine powered by CompanionBrain.
 * - Level 1 at 70% of limit: soft heads-up.
 * - Level 2 at 100%: friendly choice notification.
 * - Level 3 at >= 120% or reopened after L2: playful pause suggestion + 1 replacement activity (skipped on Chill).
 * Also evaluates overall daily total goal independently via [decideGlobalDaily].
 */
object NudgeEngine {

    private const val MIN_GAP_BETWEEN_APP_NUDGES_MS = 10L * 60L * 1000L

    fun decide(input: NudgeDecisionInput): NudgeDecision {
        val gov = NudgeGovernor.evaluate(input.governorInput)
        if (gov != GovernorBlockReason.ALLOWED) {
            return NudgeDecision.DoNotNudge(gov.name)
        }
        if (input.snoozedUntilMillis > input.governorInput.nowMillis) {
            return NudgeDecision.DoNotNudge("SNOOZED")
        }

        val baseLimit = input.effectiveLimitMinutes
            ?: if (input.limit.taperEnabled) input.limit.currentGoalMin else input.limit.dailyLimitMin
        val effectiveLimit = baseLimit.coerceAtLeast(1) + input.extraMinutesGranted.coerceAtLeast(0)
        val ratio = input.usedMinutesToday.toFloat() / effectiveLimit.toFloat()

        val candidateLevel = when {
            ratio >= 1.20f || (input.reopenedAfterLevel2 && ratio >= 1.0f) -> {
                if (input.intensity == NudgeIntensity.CHILL) 0 else 3
            }
            ratio >= 1.0f && input.lastLevelSentToday < 2 -> 2
            ratio >= 0.70f && input.lastLevelSentToday < 1 -> 1
            else -> 0
        }

        if (candidateLevel == 0) {
            return NudgeDecision.DoNotNudge("BELOW_THRESHOLD_OR_ALREADY_SENT")
        }

        val cooldown = if (input.intensity == NudgeIntensity.FIRM) 5L * 60L * 1000L else MIN_GAP_BETWEEN_APP_NUDGES_MS
        if (input.lastNudgeAtMillis > 0L && (input.governorInput.nowMillis - input.lastNudgeAtMillis) < cooldown) {
            return NudgeDecision.DoNotNudge("APP_COOLDOWN")
        }

        val remaining = (effectiveLimit - input.usedMinutesToday).coerceAtLeast(0)
        val category = when (candidateLevel) {
            1 -> MessageCategory.SOFT_HEADS_UP
            2 -> MessageCategory.LIMIT_REACHED
            else -> {
                val bucket = CompanionBrain.timeBucketFor(input.governorInput.nowMillis)
                if (bucket == com.nudgepal.app.domain.companion.TimeOfDayBucket.LATE_NIGHT) {
                    MessageCategory.LATE_NIGHT
                } else {
                    MessageCategory.LONG_SESSION
                }
            }
        }

        val brainContext = CompanionContext(
            personality = input.personality,
            nickname = input.nickname,
            appName = input.limit.appName,
            minutesLeft = remaining,
            streakDays = input.streakDays,
            whyText = input.whyText,
            timeSaved = input.timeSaved,
            mood = input.mood,
            nowMillis = input.governorInput.nowMillis,
            lastUsedIds = input.lastUsedIds,
            historicalLogs = input.historicalLogs
        )

        val picked = CompanionBrain.pick(category, brainContext)
        val replacement = if (candidateLevel == 3) {
            CompanionBrain.pickSingleReplacement(brainContext, seed = input.governorInput.nowMillis + 7L).text
        } else {
            null
        }
        val finalText = if (replacement != null) "${picked.text} $replacement" else picked.text

        return NudgeDecision.SendNudge(
            level = candidateLevel,
            messageId = picked.id,
            messageText = finalText,
            snoozeMinutes = input.intensity.snoozeMinutes,
            replacementSuggestion = replacement
        )
    }

    /**
     * Evaluates overall daily goal independently of per-app limits.
     * Fires Level 1 once at >=70% and Level 2 once at >=100%, honoring NudgeGovernor,
     * quiet hours, daily/hourly caps, backoff, and Pause Nudges for Today.
     */
    fun decideGlobalDaily(input: GlobalDailyNudgeInput): NudgeDecision {
        val gov = NudgeGovernor.evaluate(input.governorInput)
        if (gov != GovernorBlockReason.ALLOWED) {
            return NudgeDecision.DoNotNudge(gov.name)
        }
        if (input.snoozedUntilMillis > input.governorInput.nowMillis) {
            return NudgeDecision.DoNotNudge("SNOOZED")
        }

        val effectiveGoal = input.dailyGoalMinutes.coerceAtLeast(15) + input.extraMinutesGranted.coerceAtLeast(0)
        val ratio = input.totalUsedMinutesToday.toFloat() / effectiveGoal.toFloat()

        val candidateLevel = when {
            ratio >= 1.0f && input.lastLevelSentToday < 2 -> 2
            ratio >= 0.70f && input.lastLevelSentToday < 1 -> 1
            else -> 0
        }
        if (candidateLevel == 0) {
            return NudgeDecision.DoNotNudge("BELOW_THRESHOLD_OR_ALREADY_SENT")
        }

        val cooldown = if (input.intensity == NudgeIntensity.FIRM) 5L * 60L * 1000L else MIN_GAP_BETWEEN_APP_NUDGES_MS
        if (input.lastNudgeAtMillis > 0L && (input.governorInput.nowMillis - input.lastNudgeAtMillis) < cooldown) {
            return NudgeDecision.DoNotNudge("GLOBAL_COOLDOWN")
        }

        val remaining = (effectiveGoal - input.totalUsedMinutesToday).coerceAtLeast(0)
        val category = if (candidateLevel == 1) MessageCategory.SOFT_HEADS_UP else MessageCategory.LIMIT_REACHED
        val brainContext = CompanionContext(
            personality = input.personality,
            nickname = input.nickname,
            appName = "your daily goal",
            minutesLeft = remaining,
            streakDays = input.streakDays,
            whyText = input.whyText,
            timeSaved = input.timeSaved,
            mood = input.mood,
            nowMillis = input.governorInput.nowMillis,
            lastUsedIds = input.lastUsedIds,
            historicalLogs = input.historicalLogs
        )
        val picked = CompanionBrain.pick(category, brainContext)
        return NudgeDecision.SendNudge(
            level = candidateLevel,
            messageId = picked.id,
            messageText = picked.text,
            snoozeMinutes = input.intensity.snoozeMinutes
        )
    }

    fun selectBestVariant(
        variants: List<NudgeMessageVariant>,
        logs: List<NudgeLog>,
        nowMillis: Long
    ): NudgeMessageVariant {
        if (variants.size <= 1) return variants.first()
        val dayStart = TimeFormatters.startOfLocalDayMillis(nowMillis)
        val sentTodayIds = logs.filter { it.timestamp >= dayStart }.map { it.messageId }.toSet()
        val pool = variants.filterNot { it.id in sentTodayIds }.ifEmpty { variants }
        return pool.maxByOrNull { CompanionBrain.scoreVariant(it.id, logs) } ?: pool.first()
    }
}
