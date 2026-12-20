package com.nudgepal.app.domain.companion

enum class WhyChoice(val key: String) {
    RESTFUL_SLEEP("restful_sleep"),
    FAMILY_FRIENDS("family_friends"),
    PROJECTS_READING("projects_reading"),
    PEACE_FOCUS("peace_focus"),
    OTHER("other");

    companion object {
        fun fromKey(key: String?): WhyChoice {
            return entries.firstOrNull { it.key == key } ?: RESTFUL_SLEEP
        }
    }
}

enum class CompanionPersonality(val key: String) {
    CHEERFUL_BUDDY("cheerful_buddy"),
    CALM_COACH("calm_coach"),
    PLAYFUL_FRIEND("playful_friend");

    companion object {
        fun fromKey(key: String?): CompanionPersonality {
            return entries.firstOrNull { it.key == key } ?: CALM_COACH
        }
    }
}

enum class NudgeIntensity(val key: String, val pauseWaitSeconds: Int, val snoozeMinutes: Int) {
    CHILL("chill", pauseWaitSeconds = 0, snoozeMinutes = 15),
    BALANCED("balanced", pauseWaitSeconds = 3, snoozeMinutes = 10),
    FIRM("firm", pauseWaitSeconds = 5, snoozeMinutes = 5);

    companion object {
        fun fromKey(key: String?): NudgeIntensity {
            return entries.firstOrNull { it.key == key } ?: BALANCED
        }
    }
}

enum class TaperPace(val key: String, val weeklyReductionPercent: Int) {
    RELAXED("relaxed", 5),
    STEADY("steady", 10),
    AMBITIOUS("ambitious", 15);

    companion object {
        fun fromKey(key: String?): TaperPace {
            return entries.firstOrNull { it.key == key } ?: STEADY
        }
    }
}

enum class ReminderType(val key: String) {
    MEDICATION("MEDICATION"),
    BREAK("BREAK"),
    HABIT("HABIT"),
    TASK("TASK"),
    WIND_DOWN("WIND_DOWN");

    companion object {
        fun fromKey(key: String?): ReminderType {
            return entries.firstOrNull { it.key == key } ?: TASK
        }
    }
}

enum class CompanionMood {
    Happy,
    Sleepy,
    Worried,
    Celebrating
}
