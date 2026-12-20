package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.model.ReminderCategory
import com.example.domain.model.RepeatRule

@Entity(
    tableName = "app_usage",
    indices = [Index(value = ["date", "packageName"], unique = true)]
)
data class AppUsageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: String, // YYYY-MM-DD local date
    val packageName: String,
    val appName: String,
    val usageDurationMillis: Long,
    val launchCount: Int
)

@Entity(
    tableName = "daily_stats",
    indices = [Index(value = ["date"], unique = true)]
)
data class DailyStatEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: String, // YYYY-MM-DD local date
    val totalAppUsageMillis: Long,
    val deviceInteractiveMillis: Long,
    val dailyGoalMillis: Long,
    val goalAchieved: Boolean
)

@Entity(
    tableName = "app_limits",
    indices = [Index(value = ["packageName"], unique = true)]
)
data class AppLimitEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val appName: String,
    val dailyLimitMillis: Long,
    val currentGoalMillis: Long,
    val taperEnabled: Boolean = false,
    val monitoringEnabled: Boolean = true,
    val curiousPauseEnabled: Boolean = false
)

@Entity(tableName = "reminders")
data class ReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val description: String = "",
    val category: String = ReminderCategory.PERSONAL.name,
    val scheduledTime: String = "09:00", // 24-hour HH:mm
    val scheduledDate: String = "", // optional YYYY-MM-DD anchor date
    val repeatRule: String = RepeatRule.DAILY.name,
    val selectedDays: String = "", // e.g., "MON,TUE,WED"
    val customIntervalDays: Int = 1,
    val priority: Boolean = false,
    val isEnabled: Boolean = true,
    val exactTimeRequested: Boolean = false,
    val isCompletedToday: Boolean = false,
    val completedAtLabel: String? = null,
    val snoozeMinutes: Int = 0
) {
    val categoryEnum: ReminderCategory
        get() = runCatching { ReminderCategory.valueOf(category) }.getOrDefault(ReminderCategory.PERSONAL)

    val repeatRuleEnum: RepeatRule
        get() = runCatching { RepeatRule.valueOf(repeatRule) }.getOrDefault(RepeatRule.DAILY)

    val timeHour: Int
        get() = scheduledTime.substringBefore(":").toIntOrNull()?.coerceIn(0, 23) ?: 9

    val timeMinute: Int
        get() = scheduledTime.substringAfter(":", "0").toIntOrNull()?.coerceIn(0, 59) ?: 0

    val formattedTime: String
        get() {
            val totalMins = (timeHour * 60 + timeMinute + snoozeMinutes).mod(24 * 60)
            val h = totalMins / 60
            val m = totalMins % 60
            val period = if (h >= 12) "PM" else "AM"
            val hour12 = when {
                h == 0 -> 12
                h > 12 -> h - 12
                else -> h
            }
            return "$hour12:${m.toString().padStart(2, '0')} $period"
        }

    val sortMinutes: Int
        get() = (timeHour * 60 + timeMinute + snoozeMinutes).mod(24 * 60)
}

@Entity(
    tableName = "nudge_logs",
    indices = [Index(value = ["timestamp"]), Index(value = ["packageName", "nudgeLevel"])]
)
data class NudgeLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long,
    val packageName: String,
    val nudgeLevel: Int,
    val response: String,
    val messageCategory: String
)

@Entity(tableName = "goal_profile")
data class GoalProfileEntity(
    @PrimaryKey val id: Int = 1,
    val personalReason: String,
    val dailyGoalMillis: Long,
    val reductionPace: String,
    val baselineStartDate: String,
    val targetUsageMillis: Long
)

@Entity(
    tableName = "taper_progress",
    indices = [Index(value = ["date"], unique = true)]
)
data class TaperProgressEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: String,
    val previousGoal: Long,
    val currentGoal: Long,
    val achievementStatus: String
)

@Entity(tableName = "companion_settings")
data class CompanionSettingsEntity(
    @PrimaryKey val id: Int = 1,
    val personality: String,
    val notificationTone: String,
    val companionEnabled: Boolean,
    val messageIntensity: String
)

@Entity(tableName = "reflections")
data class ReflectionEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val prompt: String,
    val answer: String,
    val dateLabel: String,
    val timestampMillis: Long = System.currentTimeMillis()
)
