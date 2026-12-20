package com.example.domain.engine

import com.example.data.local.DailyStatEntity
import com.example.domain.model.CompanionMood
import com.example.domain.model.CompanionPersonality
import com.example.domain.model.EnvironmentExperiment
import com.example.domain.model.MessageCategory
import com.example.domain.model.ProgressReport
import com.example.domain.model.ReplacementActivity
import com.example.domain.model.ScrollNeed
import com.example.domain.model.TaperAdaptationResult
import com.example.domain.model.TaperPace
import com.example.domain.model.TaperWeekPlan
import java.util.Calendar
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Adaptive gradual taper planner:
 * - Supports 7-day baseline measurement OR immediate user-selected goal.
 * - Three paces: Relaxed (~5%/wk), Steady (~10%/wk), Ambitious (~15%/wk).
 * - Steps down when >= 5 of 7 days meet goal; holds/eases if >= 4 missed.
 * - Never reduces below user's final target and supports Pause / Maintain modes.
 */
object TaperPlanner {
    fun buildPlan(
        baselineMinutes: Int,
        goalFloorMinutes: Int,
        pace: TaperPace,
        weeks: Int = 6
    ): List<TaperWeekPlan> {
        val factor = 1.0 - (pace.weeklyReductionPercent / 100.0)
        val safeFloor = max(30, minOf(goalFloorMinutes, baselineMinutes))
        var current = baselineMinutes.toDouble()
        return List(weeks) { index ->
            val label = when (index) {
                0 -> "W1 Base"
                2 -> "W3 Now"
                weeks - 1 -> "W$weeks Goal"
                else -> "W${index + 1}"
            }
            val minutes = if (index == 0) {
                baselineMinutes
            } else {
                current = max(safeFloor.toDouble(), current * factor)
                ((current / 5.0).roundToInt() * 5).coerceAtLeast(safeFloor)
            }
            TaperWeekPlan(
                weekLabel = label,
                targetMinutes = minutes,
                isCurrent = index == 2
            )
        }
    }

    fun evaluateWeeklyAdaptation(
        recentDays: List<DailyStatEntity>,
        currentGoalMinutes: Int,
        finalTargetMinutes: Int,
        pace: TaperPace,
        taperPaused: Boolean,
        maintainMode: Boolean
    ): TaperAdaptationResult {
        val window = recentDays.take(7)
        val achieved = window.count { it.goalAchieved }
        val missed = window.size - achieved

        if (taperPaused) {
            return TaperAdaptationResult(
                action = "PAUSED",
                nextGoalMinutes = currentGoalMinutes,
                daysAchieved = achieved,
                daysMissed = missed,
                message = "Tapering is paused right now. Stay comfortable and resume whenever you choose."
            )
        }

        if (maintainMode || currentGoalMinutes <= finalTargetMinutes) {
            return TaperAdaptationResult(
                action = "MAINTAIN",
                nextGoalMinutes = finalTargetMinutes.coerceAtLeast(30),
                daysAchieved = achieved,
                daysMissed = missed,
                message = "You reached your target! Maintain mode keeps your habit steady without pushing lower."
            )
        }

        if (window.size < 7) {
            return TaperAdaptationResult(
                action = "HOLD",
                nextGoalMinutes = currentGoalMinutes,
                daysAchieved = achieved,
                daysMissed = missed,
                message = "Building your 7-day baseline (${window.size}/7 days). You can still edit your goal anytime."
            )
        }

        return when {
            achieved >= 5 -> {
                val factor = 1.0 - (pace.weeklyReductionPercent / 100.0)
                val stepped = (((currentGoalMinutes * factor) / 5.0).roundToInt() * 5)
                    .coerceAtLeast(finalTargetMinutes)
                TaperAdaptationResult(
                    action = "STEP_DOWN",
                    nextGoalMinutes = stepped,
                    daysAchieved = achieved,
                    daysMissed = missed,
                    message = "Nice consistency ($achieved/7 days)! Ready to ease your daily goal down to ${formatDuration(stepped)}?"
                )
            }
            missed >= 4 -> {
                // Hold or ease slightly — never punish
                val eased = if (missed >= 6) {
                    currentGoalMinutes + 10
                } else {
                    currentGoalMinutes
                }
                TaperAdaptationResult(
                    action = if (eased > currentGoalMinutes) "EASE" else "HOLD",
                    nextGoalMinutes = eased,
                    daysAchieved = achieved,
                    daysMissed = missed,
                    message = "Tough week happens. Holding or easing your target protects momentum without pressure."
                )
            }
            else -> TaperAdaptationResult(
                action = "HOLD",
                nextGoalMinutes = currentGoalMinutes,
                daysAchieved = achieved,
                daysMissed = missed,
                message = "Solid week ($achieved/7 days). Keeping your current target steady for another week."
            )
        }
    }

    fun formatDuration(totalMinutes: Int): String {
        val clamped = max(0, totalMinutes)
        val hours = clamped / 60
        val mins = clamped % 60
        return when {
            hours == 0 -> "${mins}m"
            mins == 0 -> "${hours}h"
            else -> "${hours}h ${mins}m"
        }
    }
}

/**
 * Offline rule-based companion voice with categorized library across
 * Cheerful Buddy, Calm Coach, and Funny Friend personalities.
 */
object CompanionEngine {

    private val library: Map<MessageCategory, Map<CompanionPersonality, List<String>>> = mapOf(
        MessageCategory.GREETING to mapOf(
            CompanionPersonality.CHEERFUL_BUDDY to listOf(
                "Hi boss! Ready for a good day?",
                "Hey there! Glad to be on your side today."
            ),
            CompanionPersonality.CALM_COACH to listOf(
                "Good to see you. What matters most today?",
                "Welcome back. Take things one calm choice at a time."
            ),
            CompanionPersonality.FUNNY_FRIEND to listOf(
                "Hey chief, what's the plan today?",
                "Back again! Autopilot is nervously watching us."
            )
        ),
        MessageCategory.MORNING_GREETING to mapOf(
            CompanionPersonality.CHEERFUL_BUDDY to listOf(
                "Good morning! A calm start sets the whole tone.",
                "Morning, boss! Let's enjoy a few easy wins today."
            ),
            CompanionPersonality.CALM_COACH to listOf(
                "Good morning. How would you like your energy to feel tonight?",
                "A fresh morning — keep things simple and kind to yourself."
            ),
            CompanionPersonality.FUNNY_FRIEND to listOf(
                "Morning chief! Coffee first, endless scrolling never.",
                "Rise and shine! Your thumb gets the morning off today."
            )
        ),
        MessageCategory.EVENING_GREETING to mapOf(
            CompanionPersonality.CHEERFUL_BUDDY to listOf(
                "Evening! Winding down gently helps tomorrow feel brighter.",
                "Cozy evening ahead — nice work making it through the day."
            ),
            CompanionPersonality.CALM_COACH to listOf(
                "Quiet evening check-in. Would putting the phone aside early feel restful?",
                "Tomorrow-you would love a calm wind-down tonight."
            ),
            CompanionPersonality.FUNNY_FRIEND to listOf(
                "Evening! Your pillow misses you more than any feed does.",
                "Bedtime mode is calling. The memes will survive till morning."
            )
        ),
        MessageCategory.SCREEN_TIME_WARNING to mapOf(
            CompanionPersonality.CHEERFUL_BUDDY to listOf("Heads-up! You're getting close to today's app goal — doing great."),
            CompanionPersonality.CALM_COACH to listOf("Just a gentle mirror: you are approaching your chosen limit."),
            CompanionPersonality.FUNNY_FRIEND to listOf("Friendly pit-stop! Fuel tank is around 70% used.")
        ),
        MessageCategory.LIMIT_REACHED to mapOf(
            CompanionPersonality.CHEERFUL_BUDDY to listOf("You reached the goal you picked. Want a short break?"),
            CompanionPersonality.CALM_COACH to listOf("Goal reached — pause for a moment and choose what's next."),
            CompanionPersonality.FUNNY_FRIEND to listOf("Ding! Time budget complete. Take 5 more or call it a win?")
        ),
        MessageCategory.LONG_SESSION to mapOf(
            CompanionPersonality.CHEERFUL_BUDDY to listOf("That was a long scroll. Fancy a little break?"),
            CompanionPersonality.CALM_COACH to listOf("You've been here a steady stretch. How's your energy right now?"),
            CompanionPersonality.FUNNY_FRIEND to listOf("Quick stretch break before your neck files a complaint?")
        ),
        MessageCategory.POSITIVE_PROGRESS to mapOf(
            CompanionPersonality.CHEERFUL_BUDDY to listOf("Nice work! You stayed under your goal."),
            CompanionPersonality.CALM_COACH to listOf("You honored your own boundary today. That was all you."),
            CompanionPersonality.FUNNY_FRIEND to listOf("Under goal and looking unstoppable. High five!")
        ),
        MessageCategory.MISSED_GOAL to mapOf(
            CompanionPersonality.CHEERFUL_BUDDY to listOf("No worries at all — every day is a fresh start."),
            CompanionPersonality.CALM_COACH to listOf("A fuller phone day happens. Progress stays with you."),
            CompanionPersonality.FUNNY_FRIEND to listOf("Plot twist: tough days count as practice, never failure.")
        ),
        MessageCategory.COMEBACK to mapOf(
            CompanionPersonality.CHEERFUL_BUDDY to listOf("Rough day happens. Tomorrow is another chance."),
            CompanionPersonality.CALM_COACH to listOf("Glad you checked back in. What tiny step feels doable today?"),
            CompanionPersonality.FUNNY_FRIEND to listOf("Reset button pressed — welcome back to the winning side!")
        ),
        MessageCategory.REFLECTIVE_QUESTION to mapOf(
            CompanionPersonality.CHEERFUL_BUDDY to reflectionQuestions(),
            CompanionPersonality.CALM_COACH to reflectionQuestions(),
            CompanionPersonality.FUNNY_FRIEND to reflectionQuestions()
        ),
        MessageCategory.MEDICATION_WORDING to mapOf(
            CompanionPersonality.CHEERFUL_BUDDY to listOf("It's time for your scheduled medication."),
            CompanionPersonality.CALM_COACH to listOf("It's time for your scheduled medication."),
            CompanionPersonality.FUNNY_FRIEND to listOf("It's time for your scheduled medication.")
        ),
        MessageCategory.REPLACEMENT_SUGGESTION to mapOf(
            CompanionPersonality.CHEERFUL_BUDDY to listOf("How about a quick stretch or glass of water?"),
            CompanionPersonality.CALM_COACH to listOf("Try stepping away for 3 calm breaths or a short walk."),
            CompanionPersonality.FUNNY_FRIEND to listOf("Swap 3 minutes of scrolling for water and a hallway lap.")
        )
    )

    fun message(
        category: MessageCategory,
        personality: CompanionPersonality,
        seed: Int = 0
    ): String {
        val options = library[category]?.get(personality).orEmpty()
        if (options.isEmpty()) return "Ready whenever you are."
        return options[(seed and 0x7FFFFFFF) % options.size]
    }

    fun greeting(
        personality: CompanionPersonality,
        userName: String,
        daysUnderGoal: Int,
        coachingPaused: Boolean,
        hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    ): String {
        if (coachingPaused) {
            return "Take the day at your own pace, $userName. Coaching is paused until tomorrow."
        }
        val category = when (hourOfDay) {
            in 5..11 -> MessageCategory.MORNING_GREETING
            in 19..23, in 0..4 -> MessageCategory.EVENING_GREETING
            else -> MessageCategory.GREETING
        }
        val base = message(category, personality, seed = daysUnderGoal)
        return if (daysUnderGoal > 0) "$base ($daysUnderGoal mindful day(s) logged.)" else base
    }

    fun dailyMotivation(
        personality: CompanionPersonality,
        remainingMinutes: Int,
        statedWhy: String
    ): String {
        return when {
            remainingMinutes >= 0 && personality == CompanionPersonality.CALM_COACH ->
                "Moving toward: \"$statedWhy\""
            remainingMinutes >= 0 ->
                message(MessageCategory.POSITIVE_PROGRESS, personality)
            else ->
                message(MessageCategory.COMEBACK, personality)
        }
    }

    fun moodForProgress(
        ratio: Float,
        coachingPaused: Boolean,
        isQuietOrLate: Boolean = false
    ): CompanionMood = when {
        coachingPaused || isQuietOrLate -> CompanionMood.SLEEPY
        ratio <= 0.70f -> CompanionMood.HAPPY
        ratio <= 1.0f -> CompanionMood.RELAXED
        else -> CompanionMood.ENCOURAGING
    }

    fun reflectionQuestions(): List<String> = listOf(
        "What would you like to do with an extra hour?",
        "How are you feeling after scrolling?",
        "What are you hoping to find right now?",
        "Would a little break help?",
        "Which evening habit leaves you most rested?"
    )

    fun quickReplyResponse(prompt: String, statedWhy: String, personality: CompanionPersonality): String {
        return when {
            prompt.contains("stressed", ignoreCase = true) ->
                "That makes total sense. Try a 60-second slow breath before deciding whether to scroll?"
            prompt.contains("bored", ignoreCase = true) ->
                message(MessageCategory.REPLACEMENT_SUGGESTION, personality)
            prompt.contains("tough day", ignoreCase = true) ->
                message(MessageCategory.COMEBACK, personality)
            prompt.contains("why", ignoreCase = true) ->
                "You told me: \"$statedWhy\" Does that still feel like your direction?"
            else ->
                "Thanks for pausing to check in. Noticing the urge is half the win."
        }
    }

    val quickPrompts = listOf(
        "I feel a bit stressed",
        "Just opening out of boredom",
        "Had a tough day today",
        "Remind me of my why"
    )
}

object ReplacementActivityEngine {
    val activities: List<ReplacementActivity> = listOf(
        ReplacementActivity("rep_walk", ScrollNeed.BOREDOM, "Short walk", "4 min", "Step into another room or outside briefly — urges fade fast."),
        ReplacementActivity("rep_water", ScrollNeed.TIREDNESS, "Drink water", "1 min", "Grab a cool glass of water and rest your eyes for 20 seconds."),
        ReplacementActivity("rep_stretch", ScrollNeed.STRESS, "Stretch", "2 min", "Unclench your jaw and gently roll your shoulders and neck."),
        ReplacementActivity("rep_read", ScrollNeed.HABIT, "Read a few pages", "5 min", "Swap the autopilot tap for a real book or saved article."),
        ReplacementActivity("rep_study", ScrollNeed.HABIT, "Study for 10 minutes", "10 min", "Tackle one tiny section while momentum is warm."),
        ReplacementActivity("rep_friend", ScrollNeed.LONELINESS, "Contact a friend", "3 min", "Send a quick hello or voice note instead of passive scrolling."),
        ReplacementActivity("rep_breath", ScrollNeed.STRESS, "Short breathing exercise", "90 sec", "Inhale 4, hold 7, exhale slowly for 8 to let tension settle.")
    )

    val environmentExperiments: List<EnvironmentExperiment> = listOf(
        EnvironmentExperiment("exp_charger", "Charge away from bed", "Place your charger across the room for 3 nights.", "Supports restful sleep"),
        EnvironmentExperiment("exp_homescreen", "Move top app off Home", "Tuck your most-opened app into a folder on page 2.", "Adds gentle awareness"),
        EnvironmentExperiment("exp_grayscale", "Evening grayscale", "Try Android Bedtime mode or grayscale after 9:30 PM.", "Reduces visual pull"),
        EnvironmentExperiment("exp_batch", "Batch non-urgent pings", "Check group chats twice a day instead of every buzz.", "Fewer habit cues")
    )
}

object ProgressCalculator {
    fun buildReport(
        allStats: List<DailyStatEntity>,
        baselineMinutes: Int
    ): ProgressReport {
        val sortedDesc = allStats.sortedByDescending { it.date }
        val week = sortedDesc.take(7)
        val month = sortedDesc.take(30)

        val weeklyAvg = if (week.isEmpty()) 0 else (week.sumOf { it.totalAppUsageMillis } / week.size / 60_000L).toInt()
        val monthlyAvg = if (month.isEmpty()) 0 else (month.sumOf { it.totalAppUsageMillis } / month.size / 60_000L).toInt()

        // Find best 7-day chunk (lowest average usage)
        val chunked = sortedDesc.chunked(7).filter { it.isNotEmpty() }
        var bestAvg = weeklyAvg
        var bestLabel = "Current week"
        chunked.forEachIndexed { idx, chunk ->
            val avg = (chunk.sumOf { it.totalAppUsageMillis } / chunk.size / 60_000L).toInt()
            if (idx == 0 || avg < bestAvg) {
                bestAvg = avg
                bestLabel = if (idx == 0) "This week" else "Week -${idx}"
            }
        }

        // Cumulative time reduced vs. baseline (never negative/punitive)
        val cumulativeReduced = sortedDesc.sumOf { stat ->
            val usedMins = (stat.totalAppUsageMillis / 60_000L).toInt()
            (baselineMinutes - usedMins).coerceAtLeast(0)
        }

        val totalAchieved = sortedDesc.count { it.goalAchieved }
        val achievements = buildList {
            if (totalAchieved >= 1) add("First mindful goal day reached")
            if (totalAchieved >= 3) add("3+ days honoring your own boundary")
            if (totalAchieved >= 7) add("Full week of balanced screen time")
            if (cumulativeReduced >= 60) add("Saved over 1 cumulative hour vs. baseline")
            if (cumulativeReduced >= 300) add("Saved over 5 cumulative hours!")
        }

        return ProgressReport(
            weeklyAvgMinutes = weeklyAvg,
            monthlyAvgMinutes = monthlyAvg,
            bestWeekAvgMinutes = bestAvg,
            bestWeekLabel = bestLabel,
            cumulativeMinutesReduced = cumulativeReduced,
            totalDaysAchieved = totalAchieved,
            achievements = achievements
        )
    }
}
