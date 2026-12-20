package com.example.domain.engine

import com.example.data.local.AppLimitEntity
import com.example.data.local.NudgeLogEntity
import com.example.domain.model.CompanionPersonality
import com.example.domain.model.NudgeLevel
import com.example.domain.model.UserPreferences
import com.example.platform.AppUsageSnapshotItem

data class NudgeCandidate(
    val packageName: String,
    val appName: String,
    val level: NudgeLevel,
    val title: String,
    val message: String,
    val messageCategory: String
)

/**
 * Evaluates real per-app foreground usage against user-configured limits and
 * produces autonomy-supportive nudge candidates without duplicating thresholds.
 */
object NudgeEngine {

    fun evaluateCandidates(
        apps: List<AppUsageSnapshotItem>,
        limitsByPackage: Map<String, AppLimitEntity>,
        prefs: UserPreferences,
        todayLogs: List<NudgeLogEntity>,
        nowMillis: Long
    ): List<NudgeCandidate> {
        val result = mutableListOf<NudgeCandidate>()

        for (app in apps) {
            val limit = limitsByPackage[app.packageName] ?: continue
            if (!limit.monitoringEnabled) continue
            val goalMillis = limit.currentGoalMillis.coerceAtLeast(60_000L)
            val usageRatio = app.usageDurationMillis.toFloat() / goalMillis.toFloat()
            val warningRatio = prefs.warningPercent.coerceIn(40, 95) / 100f

            val level = when {
                usageRatio >= 1.25f -> NudgeLevel.REPEATED_OVERUSE
                usageRatio >= 1.0f -> NudgeLevel.LIMIT_100
                usageRatio >= warningRatio -> NudgeLevel.WARNING_70
                app.longestSessionMillis >= prefs.longSessionWarningMinutes * 60_000L -> NudgeLevel.LONG_SESSION
                else -> null
            } ?: continue

            val alreadySent = todayLogs.any {
                it.packageName == app.packageName &&
                    it.nudgeLevel == level.code &&
                    !it.messageCategory.equals("MEDICATION", ignoreCase = true)
            }
            if (alreadySent) continue

            result.add(
                buildCandidate(
                    app = app,
                    level = level,
                    warningPercent = prefs.warningPercent,
                    personality = prefs.personality,
                    statedWhy = prefs.statedWhy
                )
            )
        }

        // Prioritize higher urgency levels first (Limit 100% / Repeated overuse before 70%)
        return result.sortedByDescending {
            when (it.level) {
                NudgeLevel.REPEATED_OVERUSE -> 4
                NudgeLevel.LIMIT_100 -> 3
                NudgeLevel.LONG_SESSION -> 2
                NudgeLevel.WARNING_70 -> 1
            }
        }
    }

    private fun buildCandidate(
        app: AppUsageSnapshotItem,
        level: NudgeLevel,
        warningPercent: Int,
        personality: CompanionPersonality,
        statedWhy: String
    ): NudgeCandidate {
        val usedMins = (app.usageDurationMillis / 60_000L).toInt()
        val (title, body, category) = when (level) {
            NudgeLevel.WARNING_70 -> {
                val msg = when (personality) {
                    CompanionPersonality.CHEERFUL_BUDDY ->
                        "Hey chief! You've used $warningPercent% of your ${app.appName} time today. You're doing great!"
                    CompanionPersonality.CALM_COACH ->
                        "Heads-up: you're around $warningPercent% of your ${app.appName} goal (${TaperPlanner.formatDuration(usedMins)}). Want to wrap up soon?"
                    CompanionPersonality.FUNNY_FRIEND ->
                        "Friendly pit-stop! ${app.appName} hit $warningPercent% of today's budget. Still steering?"
                }
                Triple("${app.appName} · $warningPercent% heads-up", msg, "SOFT_WARNING")
            }
            NudgeLevel.LIMIT_100 -> Triple(
                "${app.appName} · Goal reached",
                "You reached the goal you picked. Want a short break?",
                "LIMIT_REACHED"
            )
            NudgeLevel.REPEATED_OVERUSE -> {
                val tip = ReplacementActivityEngine.activities.first().title
                Triple(
                    "Quick check-in on ${app.appName}",
                    "That's been a longer stretch on ${app.appName}. Remember: \"$statedWhy\" Try a quick \"$tip\" or keep going — your call.",
                    "OVERUSE_CHECKIN"
                )
            }
            NudgeLevel.LONG_SESSION -> Triple(
                "Long session on ${app.appName}",
                "You've been in ${app.appName} for a steady stretch. Ready for a quick water or stretch break?",
                "LONG_SESSION"
            )
        }
        return NudgeCandidate(
            packageName = app.packageName,
            appName = app.appName,
            level = level,
            title = title,
            message = body,
            messageCategory = category
        )
    }
}
