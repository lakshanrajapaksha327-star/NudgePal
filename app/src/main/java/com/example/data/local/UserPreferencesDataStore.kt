package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.CompanionMood
import com.example.domain.model.CompanionPersonality
import com.example.domain.model.NudgeIntensity
import com.example.domain.model.TaperPace
import com.example.domain.model.ThemePreference
import com.example.domain.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.nudgePalDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "nudgepal_preferences"
)

class UserPreferencesDataStore(private val context: Context) {

    private object Keys {
        val USER_NAME = stringPreferencesKey("user_name")
        val DAILY_GOAL_MINUTES = intPreferencesKey("daily_goal_minutes")
        val BASELINE_MINUTES = intPreferencesKey("baseline_minutes")
        val TARGET_USAGE_MINUTES = intPreferencesKey("target_usage_minutes")
        val STATED_WHY = stringPreferencesKey("stated_why")
        val THEME_PREF = stringPreferencesKey("theme_pref")
        val PERSONALITY = stringPreferencesKey("companion_personality")
        val MOOD = stringPreferencesKey("companion_mood")
        val TAPER_PACE = stringPreferencesKey("taper_pace")
        val TAPER_PAUSED = booleanPreferencesKey("taper_paused")
        val MAINTAIN_MODE = booleanPreferencesKey("maintain_mode")
        val NUDGE_INTENSITY = stringPreferencesKey("nudge_intensity")
        val WARNING_PERCENT = intPreferencesKey("warning_percent")
        val LONG_SESSION_MINUTES = intPreferencesKey("long_session_minutes")
        val SNOOZE_DURATION_MINUTES = intPreferencesKey("snooze_duration_minutes")
        val MAX_NUDGES_PER_HOUR = intPreferencesKey("max_nudges_per_hour")
        val MAX_NUDGES_PER_DAY = intPreferencesKey("max_nudges_per_day")
        val COACHING_PAUSED = booleanPreferencesKey("coaching_paused_today")
        val PAUSED_DATE = stringPreferencesKey("paused_date")
        val BACKOFF_UNTIL_MILLIS = longPreferencesKey("backoff_until_millis")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val MED_PRIORITY = booleanPreferencesKey("medication_alerts_priority")
        val QUIET_HOURS_ENABLED = booleanPreferencesKey("quiet_hours_enabled")
        val QUIET_HOURS_START = stringPreferencesKey("quiet_hours_start")
        val QUIET_HOURS_END = stringPreferencesKey("quiet_hours_end")
        val FLOATING_BUBBLE_ENABLED = booleanPreferencesKey("floating_bubble_enabled")
        val BUBBLE_EDGE_RIGHT = booleanPreferencesKey("bubble_edge_right")
        val BUBBLE_Y_FRACTION = floatPreferencesKey("bubble_y_fraction")
        val LOCAL_ONLY_PRIVACY = booleanPreferencesKey("local_only_privacy")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val ACTIVE_EXPERIMENTS = stringSetPreferencesKey("active_experiments")
        val SESSION_MONITOR_ENABLED = booleanPreferencesKey("session_monitor_enabled")
        val LAST_PROCESSED_EVENT_MILLIS = longPreferencesKey("last_processed_event_millis")
        val AI_COMPANION_ENABLED = booleanPreferencesKey("ai_companion_enabled")
        val AI_SHARE_GOAL_CONTEXT = booleanPreferencesKey("ai_share_goal_context")
    }

    val preferencesFlow: Flow<UserPreferences> = context.nudgePalDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { prefs ->
            UserPreferences(
                userName = prefs[Keys.USER_NAME] ?: "Friend",
                dailyGoalMinutes = (prefs[Keys.DAILY_GOAL_MINUTES] ?: 210).coerceIn(30, 720),
                baselineDailyMinutes = (prefs[Keys.BASELINE_MINUTES] ?: 210).coerceIn(30, 720),
                targetUsageMinutes = (prefs[Keys.TARGET_USAGE_MINUTES] ?: 150).coerceIn(30, 720),
                statedWhy = prefs[Keys.STATED_WHY] ?: "I want more calm focus and restful evenings.",
                themePreference = prefs[Keys.THEME_PREF]
                    ?.let { runCatching { ThemePreference.valueOf(it) }.getOrNull() }
                    ?: ThemePreference.LIGHT,
                personality = prefs[Keys.PERSONALITY]
                    ?.let { runCatching { CompanionPersonality.valueOf(it) }.getOrNull() }
                    ?: CompanionPersonality.CALM_COACH,
                mood = prefs[Keys.MOOD]
                    ?.let { runCatching { CompanionMood.valueOf(it) }.getOrNull() }
                    ?: CompanionMood.RELAXED,
                taperPace = prefs[Keys.TAPER_PACE]
                    ?.let { runCatching { TaperPace.valueOf(it) }.getOrNull() }
                    ?: TaperPace.STEADY,
                taperPaused = prefs[Keys.TAPER_PAUSED] ?: false,
                maintainMode = prefs[Keys.MAINTAIN_MODE] ?: false,
                nudgeIntensity = prefs[Keys.NUDGE_INTENSITY]
                    ?.let { runCatching { NudgeIntensity.valueOf(it) }.getOrNull() }
                    ?: NudgeIntensity.BALANCED,
                warningPercent = (prefs[Keys.WARNING_PERCENT] ?: 70).coerceIn(40, 95),
                longSessionWarningMinutes = (prefs[Keys.LONG_SESSION_MINUTES] ?: 25).coerceIn(10, 90),
                snoozeDurationMinutes = (prefs[Keys.SNOOZE_DURATION_MINUTES] ?: 10).coerceIn(5, 60),
                maxNudgesPerHour = (prefs[Keys.MAX_NUDGES_PER_HOUR] ?: 2).coerceIn(1, 6),
                maxNudgesPerDay = (prefs[Keys.MAX_NUDGES_PER_DAY] ?: 6).coerceIn(1, 20),
                coachingPausedToday = prefs[Keys.COACHING_PAUSED] ?: false,
                pausedDate = prefs[Keys.PAUSED_DATE] ?: "",
                backoffUntilMillis = prefs[Keys.BACKOFF_UNTIL_MILLIS] ?: 0L,
                notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
                medicationAlertsPriority = prefs[Keys.MED_PRIORITY] ?: true,
                quietHoursEnabled = prefs[Keys.QUIET_HOURS_ENABLED] ?: true,
                quietHoursStart = prefs[Keys.QUIET_HOURS_START] ?: "22:00",
                quietHoursEnd = prefs[Keys.QUIET_HOURS_END] ?: "07:30",
                floatingBubbleEnabled = prefs[Keys.FLOATING_BUBBLE_ENABLED] ?: false,
                bubbleEdgeRight = prefs[Keys.BUBBLE_EDGE_RIGHT] ?: true,
                bubbleYFraction = (prefs[Keys.BUBBLE_Y_FRACTION] ?: 0.42f).coerceIn(0.12f, 0.85f),
                localOnlyPrivacyEnabled = prefs[Keys.LOCAL_ONLY_PRIVACY] ?: true,
                onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
                activeExperimentIds = prefs[Keys.ACTIVE_EXPERIMENTS] ?: emptySet(),
                sessionMonitorEnabled = prefs[Keys.SESSION_MONITOR_ENABLED] ?: false,
                lastProcessedEventMillis = prefs[Keys.LAST_PROCESSED_EVENT_MILLIS] ?: 0L,
                aiCompanionEnabled = prefs[Keys.AI_COMPANION_ENABLED] ?: false,
                aiShareGoalContext = prefs[Keys.AI_SHARE_GOAL_CONTEXT] ?: false
            )
        }

    suspend fun updateUserName(name: String) {
        context.nudgePalDataStore.edit { it[Keys.USER_NAME] = name.trim().ifEmpty { "Friend" } }
    }

    suspend fun updateDailyGoal(minutes: Int) {
        context.nudgePalDataStore.edit { it[Keys.DAILY_GOAL_MINUTES] = minutes.coerceIn(30, 720) }
    }

    suspend fun updateBaseline(minutes: Int) {
        context.nudgePalDataStore.edit { it[Keys.BASELINE_MINUTES] = minutes.coerceIn(30, 720) }
    }

    suspend fun updateTargetUsage(minutes: Int) {
        context.nudgePalDataStore.edit { it[Keys.TARGET_USAGE_MINUTES] = minutes.coerceIn(30, 720) }
    }

    suspend fun updateStatedWhy(why: String) {
        context.nudgePalDataStore.edit { it[Keys.STATED_WHY] = why.trim() }
    }

    suspend fun updateTheme(theme: ThemePreference) {
        context.nudgePalDataStore.edit { it[Keys.THEME_PREF] = theme.name }
    }

    suspend fun updatePersonality(personality: CompanionPersonality) {
        context.nudgePalDataStore.edit { it[Keys.PERSONALITY] = personality.name }
    }

    suspend fun updateMood(mood: CompanionMood) {
        context.nudgePalDataStore.edit { it[Keys.MOOD] = mood.name }
    }

    suspend fun updateTaperPace(pace: TaperPace) {
        context.nudgePalDataStore.edit { it[Keys.TAPER_PACE] = pace.name }
    }

    suspend fun updateTaperPaused(paused: Boolean) {
        context.nudgePalDataStore.edit { it[Keys.TAPER_PAUSED] = paused }
    }

    suspend fun updateMaintainMode(maintain: Boolean) {
        context.nudgePalDataStore.edit { it[Keys.MAINTAIN_MODE] = maintain }
    }

    suspend fun updateNudgeIntensity(intensity: NudgeIntensity) {
        context.nudgePalDataStore.edit { it[Keys.NUDGE_INTENSITY] = intensity.name }
    }

    suspend fun updateWarningPercent(percent: Int) {
        context.nudgePalDataStore.edit { it[Keys.WARNING_PERCENT] = percent.coerceIn(40, 95) }
    }

    suspend fun updateLongSessionMinutes(minutes: Int) {
        context.nudgePalDataStore.edit { it[Keys.LONG_SESSION_MINUTES] = minutes.coerceIn(10, 90) }
    }

    suspend fun updateSnoozeDurationMinutes(minutes: Int) {
        context.nudgePalDataStore.edit { it[Keys.SNOOZE_DURATION_MINUTES] = minutes.coerceIn(5, 60) }
    }

    suspend fun updateMaxNudgesPerHour(count: Int) {
        context.nudgePalDataStore.edit { it[Keys.MAX_NUDGES_PER_HOUR] = count.coerceIn(1, 6) }
    }

    suspend fun updateMaxNudgesPerDay(count: Int) {
        context.nudgePalDataStore.edit { it[Keys.MAX_NUDGES_PER_DAY] = count.coerceIn(1, 20) }
    }

    suspend fun updateCoachingPaused(paused: Boolean, dateIso: String) {
        context.nudgePalDataStore.edit {
            it[Keys.COACHING_PAUSED] = paused
            it[Keys.PAUSED_DATE] = if (paused) dateIso else ""
        }
    }

    suspend fun updateBackoffUntil(millis: Long) {
        context.nudgePalDataStore.edit { it[Keys.BACKOFF_UNTIL_MILLIS] = millis }
    }

    suspend fun updateNotificationsEnabled(enabled: Boolean) {
        context.nudgePalDataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
    }

    suspend fun updateMedicationPriority(enabled: Boolean) {
        context.nudgePalDataStore.edit { it[Keys.MED_PRIORITY] = enabled }
    }

    suspend fun updateQuietHours(enabled: Boolean, start: String? = null, end: String? = null) {
        context.nudgePalDataStore.edit {
            it[Keys.QUIET_HOURS_ENABLED] = enabled
            if (start != null) it[Keys.QUIET_HOURS_START] = start
            if (end != null) it[Keys.QUIET_HOURS_END] = end
        }
    }

    suspend fun updateFloatingBubbleEnabled(enabled: Boolean) {
        context.nudgePalDataStore.edit { it[Keys.FLOATING_BUBBLE_ENABLED] = enabled }
    }

    suspend fun updateBubblePosition(edgeRight: Boolean, yFraction: Float) {
        context.nudgePalDataStore.edit {
            it[Keys.BUBBLE_EDGE_RIGHT] = edgeRight
            it[Keys.BUBBLE_Y_FRACTION] = yFraction.coerceIn(0.12f, 0.85f)
        }
    }

    suspend fun updateLocalOnlyPrivacy(enabled: Boolean) {
        context.nudgePalDataStore.edit { it[Keys.LOCAL_ONLY_PRIVACY] = enabled }
    }

    suspend fun updateOnboardingCompleted(completed: Boolean) {
        context.nudgePalDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun toggleExperiment(experimentId: String) {
        context.nudgePalDataStore.edit { prefs ->
            val current = prefs[Keys.ACTIVE_EXPERIMENTS] ?: emptySet()
            prefs[Keys.ACTIVE_EXPERIMENTS] = if (experimentId in current) {
                current - experimentId
            } else {
                current + experimentId
            }
        }
    }

    suspend fun updateSessionMonitorEnabled(enabled: Boolean) {
        context.nudgePalDataStore.edit { it[Keys.SESSION_MONITOR_ENABLED] = enabled }
    }

    suspend fun updateLastProcessedEventMillis(millis: Long) {
        context.nudgePalDataStore.edit { it[Keys.LAST_PROCESSED_EVENT_MILLIS] = millis }
    }

    suspend fun updateAiCompanionEnabled(enabled: Boolean) {
        context.nudgePalDataStore.edit { it[Keys.AI_COMPANION_ENABLED] = enabled }
    }

    suspend fun updateAiShareGoalContext(share: Boolean) {
        context.nudgePalDataStore.edit { it[Keys.AI_SHARE_GOAL_CONTEXT] = share }
    }

    suspend fun clearAll() {
        context.nudgePalDataStore.edit { it.clear() }
    }
}
