package com.example.domain.model

enum class ThemePreference(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class CompanionPersonality(
    val displayName: String,
    val tagline: String,
    val sampleLine: String
) {
    CHEERFUL_BUDDY(
        displayName = "Cheerful Buddy",
        tagline = "Upbeat, warm, celebrates tiny wins",
        sampleLine = "Hi boss! Ready for a good day?"
    ),
    CALM_COACH(
        displayName = "Calm Coach",
        tagline = "Grounded, thoughtful, asks open questions",
        sampleLine = "Take a slow breath. What matters most to you today?"
    ),
    FUNNY_FRIEND(
        displayName = "Funny Friend",
        tagline = "Light humor, never sarcastic on rough days",
        sampleLine = "Hey chief, what's the plan before autopilot takes the wheel?"
    )
}

enum class CompanionMood(val label: String, val note: String) {
    HAPPY("Happy", "Enjoying your steady progress"),
    RELAXED("Relaxed", "Calm, unhurried pace today"),
    SLEEPY("Sleepy", "Quiet wind-down hours"),
    ENCOURAGING("Encouraging", "Rooting for your next small step")
}

enum class ReminderCategory(val label: String) {
    MEDICATION("Medication"),
    STUDY("Study"),
    WORK("Work"),
    EXERCISE("Exercise"),
    WATER("Water"),
    MEALS("Meals"),
    APPOINTMENTS("Appointments"),
    PERSONAL("Personal"),
    CUSTOM("Custom")
}

enum class RepeatRule(val label: String) {
    ONCE("Once"),
    DAILY("Daily"),
    WEEKLY("Weekly"),
    SELECTED_DAYS("Selected Days"),
    CUSTOM_DAYS("Custom Interval")
}

enum class TaperPace(
    val label: String,
    val weeklyReductionPercent: Int,
    val summary: String
) {
    RELAXED("Relaxed", 5, "About 5% lighter each week"),
    STEADY("Steady", 10, "About 10% lighter each week"),
    AMBITIOUS("Ambitious", 15, "About 15% lighter each week")
}

enum class NudgeIntensity(val label: String, val description: String) {
    CHILL("Chill", "Quiet mirror and rare gentle check-ins"),
    BALANCED("Balanced", "Heads-up at 70% and friendly break nudges"),
    GUIDED("Guided", "More frequent reflections while staying optional")
}

enum class AppCategory(val label: String) {
    SOCIAL("Social"),
    VIDEO("Video"),
    PRODUCTIVITY("Productivity"),
    MESSAGING("Messaging"),
    WELLNESS("Wellness"),
    NEWS("News & Reading"),
    OTHER("Other")
}

enum class ScrollNeed(val label: String, val iconHint: String) {
    BOREDOM("Boredom", "sparkle"),
    STRESS("Stress", "breath"),
    LONELINESS("Loneliness", "chat"),
    TIREDNESS("Tiredness", "water"),
    HABIT("Autopilot", "puzzle")
}

enum class NudgeLevel(val code: Int, val label: String) {
    WARNING_70(1, "70% Heads-Up"),
    LIMIT_100(2, "Limit Reached"),
    REPEATED_OVERUSE(3, "Gentle Check-in"),
    LONG_SESSION(4, "Long Session")
}

enum class NudgeResponse(val label: String) {
    SENT("Sent"),
    DONE("I'm done"),
    EXTEND_5M("5 more min"),
    SNOOZED("Remind later"),
    DISMISSED("Dismissed")
}

enum class HistoryRange(val label: String, val days: Int) {
    DAY("Day", 1),
    WEEK("Week", 7),
    MONTH("Month", 30)
}

enum class MessageCategory {
    GREETING,
    MORNING_GREETING,
    EVENING_GREETING,
    SCREEN_TIME_WARNING,
    LIMIT_REACHED,
    LONG_SESSION,
    POSITIVE_PROGRESS,
    MISSED_GOAL,
    COMEBACK,
    REFLECTIVE_QUESTION,
    MEDICATION_WORDING,
    REPLACEMENT_SUGGESTION
}

data class TaperAdaptationResult(
    val action: String, // "STEP_DOWN", "HOLD", "EASE", "PAUSED", "MAINTAIN"
    val nextGoalMinutes: Int,
    val daysAchieved: Int,
    val daysMissed: Int,
    val message: String
)

data class ProgressReport(
    val weeklyAvgMinutes: Int,
    val monthlyAvgMinutes: Int,
    val bestWeekAvgMinutes: Int,
    val bestWeekLabel: String,
    val cumulativeMinutesReduced: Int,
    val totalDaysAchieved: Int,
    val achievements: List<String>
)

data class ReplacementActivity(
    val id: String,
    val need: ScrollNeed,
    val title: String,
    val durationLabel: String,
    val description: String
)

data class HourlyUsagePoint(
    val hourLabel: String,
    val minutes: Int
)

data class TaperWeekPlan(
    val weekLabel: String,
    val targetMinutes: Int,
    val isCurrent: Boolean = false
)

data class EnvironmentExperiment(
    val id: String,
    val title: String,
    val description: String,
    val impactNote: String
)

data class CompanionMessage(
    val id: String,
    val fromCompanion: Boolean,
    val text: String,
    val tag: String? = null
)

data class AppUsageOverview(
    val packageName: String,
    val appName: String,
    val usageDurationMillis: Long,
    val launchCount: Int,
    val dailyLimitMillis: Long,
    val currentGoalMillis: Long,
    val taperEnabled: Boolean,
    val monitoringEnabled: Boolean,
    val curiousPauseEnabled: Boolean,
    val weeklyMinutes: List<Int>,
    val category: AppCategory = AppCategory.OTHER,
    val accentHex: Long = 0xFF2A8C82
) {
    val usedMinutesToday: Int
        get() = (usageDurationMillis / 60_000L).toInt()

    val dailyLimitMinutes: Int
        get() = (dailyLimitMillis / 60_000L).toInt().coerceAtLeast(10)

    val effectiveGoalMinutes: Int
        get() = (currentGoalMillis / 60_000L).toInt().coerceAtLeast(10)

    val ratio: Float
        get() = usedMinutesToday.toFloat() / dailyLimitMinutes.toFloat()
}

data class UserPreferences(
    val userName: String = "Friend",
    val dailyGoalMinutes: Int = 210,
    val baselineDailyMinutes: Int = 210,
    val targetUsageMinutes: Int = 150,
    val statedWhy: String = "I want more calm focus and restful evenings.",
    val themePreference: ThemePreference = ThemePreference.LIGHT,
    val personality: CompanionPersonality = CompanionPersonality.CALM_COACH,
    val mood: CompanionMood = CompanionMood.RELAXED,
    val taperPace: TaperPace = TaperPace.STEADY,
    val taperPaused: Boolean = false,
    val maintainMode: Boolean = false,
    val nudgeIntensity: NudgeIntensity = NudgeIntensity.BALANCED,
    val warningPercent: Int = 70,
    val longSessionWarningMinutes: Int = 25,
    val snoozeDurationMinutes: Int = 10,
    val maxNudgesPerHour: Int = 2,
    val maxNudgesPerDay: Int = 6,
    val coachingPausedToday: Boolean = false,
    val pausedDate: String = "",
    val backoffUntilMillis: Long = 0L,
    val notificationsEnabled: Boolean = true,
    val medicationAlertsPriority: Boolean = true,
    val quietHoursEnabled: Boolean = true,
    val quietHoursStart: String = "22:00",
    val quietHoursEnd: String = "07:30",
    val floatingBubbleEnabled: Boolean = false,
    val bubbleEdgeRight: Boolean = true,
    val bubbleYFraction: Float = 0.42f,
    val localOnlyPrivacyEnabled: Boolean = true,
    val onboardingCompleted: Boolean = false,
    val activeExperimentIds: Set<String> = emptySet(),
    val sessionMonitorEnabled: Boolean = false,
    val lastProcessedEventMillis: Long = 0L,
    val aiCompanionEnabled: Boolean = false,
    val aiShareGoalContext: Boolean = false
)

sealed interface AiCompanionState {
    data object Idle : AiCompanionState
    data object Loading : AiCompanionState
    data class Streaming(val text: String, val usedFallback: Boolean = false) : AiCompanionState
    data class Success(val text: String, val usedFallback: Boolean = false) : AiCompanionState
    data class Offline(val fallbackText: String) : AiCompanionState
    data class Error(val message: String, val canRetry: Boolean = true) : AiCompanionState
}
