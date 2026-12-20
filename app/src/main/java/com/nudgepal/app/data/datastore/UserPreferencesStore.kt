package com.nudgepal.app.data.datastore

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
import androidx.datastore.preferences.preferencesDataStore
import com.nudgepal.app.domain.companion.CompanionPersonality
import com.nudgepal.app.domain.companion.NudgeIntensity
import com.nudgepal.app.domain.companion.TaperPace
import com.nudgepal.app.domain.companion.WhyChoice
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.nudgePalPrefs: DataStore<Preferences> by preferencesDataStore(
    name = "nudgepal_prefs"
)

data class UserSettings(
    val onboardingDone: Boolean = false,
    val whyChoice: WhyChoice = WhyChoice.RESTFUL_SLEEP,
    val whyText: String = "",
    val nickname: String = "Chief",
    val personality: CompanionPersonality = CompanionPersonality.CALM_COACH,
    val intensity: NudgeIntensity = NudgeIntensity.BALANCED,
    val quietStart: String = "22:00",
    val quietEnd: String = "07:00",
    val dailyGoalMinutes: Int = DEFAULT_DAILY_GOAL_MINUTES,
    // Stage 3: Monitoring & Nudge Governor
    val monitoringEnabled: Boolean = false,
    val nudgesPausedDate: String = "",
    val maxNudgesPerHour: Int = 2,
    val maxNudgesPerDay: Int = 6,
    val backoffUntilMillis: Long = 0L,
    // Stage 5: Gradual Taper Plan
    val baselineDailyMinutes: Int = DEFAULT_BASELINE_MINUTES,
    val taperPace: TaperPace = TaperPace.STEADY,
    val taperTargetMinutes: Int = DEFAULT_TARGET_MINUTES,
    val smartAutoTaper: Boolean = true,
    val weekendLooser: Boolean = true,
    val taperPaused: Boolean = false,
    val recoveryMode: NudgeIntensity = NudgeIntensity.BALANCED,
    val pendingWeeklyGoalMin: Int = -1,
    val pendingWeeklySummary: String = "",
    val lastWeeklyReportDate: String = "",
    // Stage 6: Floating Bubble & Reflection
    val bubbleEnabled: Boolean = false,
    val bubbleEdgeRight: Boolean = true,
    val bubbleYFraction: Float = 0.45f,
    val lastReflectionIndex: Int = -1
) {
    val hasPendingWeeklyProposal: Boolean
        get() = pendingWeeklyGoalMin > 0

    companion object {
        const val DEFAULT_DAILY_GOAL_MINUTES = 255 // 4h 15m
        const val DEFAULT_BASELINE_MINUTES = 270 // 4h 30m
        const val DEFAULT_TARGET_MINUTES = 120 // 2h 00m
        const val MAX_WHY_LENGTH = 120
    }
}

class UserPreferencesStore(private val context: Context) {

    private object Keys {
        val ONBOARDING_DONE = booleanPreferencesKey("onboardingDone")
        val WHY_CHOICE = stringPreferencesKey("whyChoice")
        val WHY_TEXT = stringPreferencesKey("whyText")
        val NICKNAME = stringPreferencesKey("nickname")
        val PERSONALITY = stringPreferencesKey("personality")
        val INTENSITY = stringPreferencesKey("intensity")
        val QUIET_START = stringPreferencesKey("quietStart")
        val QUIET_END = stringPreferencesKey("quietEnd")
        val DAILY_GOAL_MINUTES = intPreferencesKey("dailyGoalMinutes")
        // Stage 3
        val MONITORING_ENABLED = booleanPreferencesKey("monitoringEnabled")
        val NUDGES_PAUSED_DATE = stringPreferencesKey("nudgesPausedDate")
        val MAX_NUDGES_PER_HOUR = intPreferencesKey("maxNudgesPerHour")
        val MAX_NUDGES_PER_DAY = intPreferencesKey("maxNudgesPerDay")
        val BACKOFF_UNTIL_MILLIS = longPreferencesKey("backoffUntilMillis")
        // Stage 5
        val BASELINE_DAILY_MINUTES = intPreferencesKey("baselineDailyMinutes")
        val TAPER_PACE = stringPreferencesKey("taperPace")
        val TAPER_TARGET_MINUTES = intPreferencesKey("taperTargetMinutes")
        val SMART_AUTO_TAPER = booleanPreferencesKey("smartAutoTaper")
        val WEEKEND_LOOSER = booleanPreferencesKey("weekendLooser")
        val TAPER_PAUSED = booleanPreferencesKey("taperPaused")
        val RECOVERY_MODE = stringPreferencesKey("recoveryMode")
        val PENDING_WEEKLY_GOAL_MIN = intPreferencesKey("pendingWeeklyGoalMin")
        val PENDING_WEEKLY_SUMMARY = stringPreferencesKey("pendingWeeklySummary")
        val LAST_WEEKLY_REPORT_DATE = stringPreferencesKey("lastWeeklyReportDate")
        // Stage 6
        val BUBBLE_ENABLED = booleanPreferencesKey("bubbleEnabled")
        val BUBBLE_EDGE_RIGHT = booleanPreferencesKey("bubbleEdgeRight")
        val BUBBLE_Y_FRACTION = floatPreferencesKey("bubbleYFraction")
        val LAST_REFLECTION_INDEX = intPreferencesKey("lastReflectionIndex")
    }

    val settingsFlow: Flow<UserSettings> = context.nudgePalPrefs.data
        .catch { err ->
            if (err is IOException) emit(emptyPreferences()) else throw err
        }
        .map { prefs ->
            UserSettings(
                onboardingDone = prefs[Keys.ONBOARDING_DONE] ?: false,
                whyChoice = WhyChoice.fromKey(prefs[Keys.WHY_CHOICE]),
                whyText = prefs[Keys.WHY_TEXT] ?: "",
                nickname = prefs[Keys.NICKNAME]?.takeIf { it.isNotBlank() } ?: "Chief",
                personality = CompanionPersonality.fromKey(prefs[Keys.PERSONALITY]),
                intensity = NudgeIntensity.fromKey(prefs[Keys.INTENSITY]),
                quietStart = prefs[Keys.QUIET_START] ?: "22:00",
                quietEnd = prefs[Keys.QUIET_END] ?: "07:00",
                dailyGoalMinutes = (prefs[Keys.DAILY_GOAL_MINUTES] ?: UserSettings.DEFAULT_DAILY_GOAL_MINUTES)
                    .coerceIn(30, 720),
                monitoringEnabled = prefs[Keys.MONITORING_ENABLED] ?: false,
                nudgesPausedDate = prefs[Keys.NUDGES_PAUSED_DATE] ?: "",
                maxNudgesPerHour = (prefs[Keys.MAX_NUDGES_PER_HOUR] ?: 2).coerceIn(1, 6),
                maxNudgesPerDay = (prefs[Keys.MAX_NUDGES_PER_DAY] ?: 6).coerceIn(1, 20),
                backoffUntilMillis = prefs[Keys.BACKOFF_UNTIL_MILLIS] ?: 0L,
                baselineDailyMinutes = (prefs[Keys.BASELINE_DAILY_MINUTES] ?: UserSettings.DEFAULT_BASELINE_MINUTES)
                    .coerceIn(30, 720),
                taperPace = TaperPace.fromKey(prefs[Keys.TAPER_PACE]),
                taperTargetMinutes = (prefs[Keys.TAPER_TARGET_MINUTES] ?: UserSettings.DEFAULT_TARGET_MINUTES)
                    .coerceIn(15, 480),
                smartAutoTaper = prefs[Keys.SMART_AUTO_TAPER] ?: true,
                weekendLooser = prefs[Keys.WEEKEND_LOOSER] ?: true,
                taperPaused = prefs[Keys.TAPER_PAUSED] ?: false,
                recoveryMode = NudgeIntensity.fromKey(prefs[Keys.RECOVERY_MODE]),
                pendingWeeklyGoalMin = prefs[Keys.PENDING_WEEKLY_GOAL_MIN] ?: -1,
                pendingWeeklySummary = prefs[Keys.PENDING_WEEKLY_SUMMARY] ?: "",
                lastWeeklyReportDate = prefs[Keys.LAST_WEEKLY_REPORT_DATE] ?: "",
                bubbleEnabled = prefs[Keys.BUBBLE_ENABLED] ?: false,
                bubbleEdgeRight = prefs[Keys.BUBBLE_EDGE_RIGHT] ?: true,
                bubbleYFraction = (prefs[Keys.BUBBLE_Y_FRACTION] ?: 0.45f).coerceIn(0.10f, 0.85f),
                lastReflectionIndex = prefs[Keys.LAST_REFLECTION_INDEX] ?: -1
            )
        }

    suspend fun saveOnboarding(
        whyChoice: WhyChoice,
        whyText: String,
        nickname: String,
        personality: CompanionPersonality,
        intensity: NudgeIntensity,
        quietStart: String,
        quietEnd: String
    ) {
        context.nudgePalPrefs.edit { prefs ->
            prefs[Keys.WHY_CHOICE] = whyChoice.key
            prefs[Keys.WHY_TEXT] = whyText.trim().take(UserSettings.MAX_WHY_LENGTH)
            prefs[Keys.NICKNAME] = nickname.trim().ifEmpty { "Chief" }.take(24)
            prefs[Keys.PERSONALITY] = personality.key
            prefs[Keys.INTENSITY] = intensity.key
            prefs[Keys.RECOVERY_MODE] = intensity.key
            prefs[Keys.QUIET_START] = quietStart
            prefs[Keys.QUIET_END] = quietEnd
            prefs[Keys.ONBOARDING_DONE] = true
        }
    }

    suspend fun setDailyGoalMinutes(minutes: Int) {
        context.nudgePalPrefs.edit { it[Keys.DAILY_GOAL_MINUTES] = minutes.coerceIn(30, 720) }
    }

    suspend fun setBaselineDailyMinutes(minutes: Int) {
        context.nudgePalPrefs.edit { it[Keys.BASELINE_DAILY_MINUTES] = minutes.coerceIn(30, 720) }
    }

    suspend fun setMonitoringEnabled(enabled: Boolean) {
        context.nudgePalPrefs.edit { it[Keys.MONITORING_ENABLED] = enabled }
    }

    suspend fun setNudgesPausedDate(dateKey: String) {
        context.nudgePalPrefs.edit { it[Keys.NUDGES_PAUSED_DATE] = dateKey }
    }

    suspend fun setNudgeCaps(maxPerHour: Int, maxPerDay: Int) {
        context.nudgePalPrefs.edit {
            it[Keys.MAX_NUDGES_PER_HOUR] = maxPerHour.coerceIn(1, 6)
            it[Keys.MAX_NUDGES_PER_DAY] = maxPerDay.coerceIn(1, 20)
        }
    }

    suspend fun setQuietHours(start: String, end: String) {
        context.nudgePalPrefs.edit {
            it[Keys.QUIET_START] = start
            it[Keys.QUIET_END] = end
        }
    }

    suspend fun setBackoffUntil(millis: Long) {
        context.nudgePalPrefs.edit { it[Keys.BACKOFF_UNTIL_MILLIS] = millis }
    }

    suspend fun setPersonality(personality: CompanionPersonality) {
        context.nudgePalPrefs.edit { it[Keys.PERSONALITY] = personality.key }
    }

    suspend fun setIntensity(intensity: NudgeIntensity) {
        context.nudgePalPrefs.edit {
            it[Keys.INTENSITY] = intensity.key
            it[Keys.RECOVERY_MODE] = intensity.key
        }
    }

    suspend fun setTaperPace(pace: TaperPace) {
        context.nudgePalPrefs.edit { it[Keys.TAPER_PACE] = pace.key }
    }

    suspend fun setTaperTargetMinutes(minutes: Int) {
        context.nudgePalPrefs.edit { it[Keys.TAPER_TARGET_MINUTES] = minutes.coerceIn(15, 480) }
    }

    suspend fun setSmartAutoTaper(enabled: Boolean) {
        context.nudgePalPrefs.edit { it[Keys.SMART_AUTO_TAPER] = enabled }
    }

    suspend fun setWeekendLooser(enabled: Boolean) {
        context.nudgePalPrefs.edit { it[Keys.WEEKEND_LOOSER] = enabled }
    }

    suspend fun setTaperPaused(paused: Boolean) {
        context.nudgePalPrefs.edit { it[Keys.TAPER_PAUSED] = paused }
    }

    suspend fun setRecoveryMode(mode: NudgeIntensity) {
        context.nudgePalPrefs.edit {
            it[Keys.RECOVERY_MODE] = mode.key
            it[Keys.INTENSITY] = mode.key
        }
    }

    suspend fun setPendingWeeklyProposal(goalMin: Int, summary: String, reportDate: String) {
        context.nudgePalPrefs.edit {
            it[Keys.PENDING_WEEKLY_GOAL_MIN] = goalMin
            it[Keys.PENDING_WEEKLY_SUMMARY] = summary
            it[Keys.LAST_WEEKLY_REPORT_DATE] = reportDate
        }
    }

    suspend fun acceptPendingWeeklyProposal() {
        context.nudgePalPrefs.edit { prefs ->
            val proposed = prefs[Keys.PENDING_WEEKLY_GOAL_MIN] ?: -1
            if (proposed > 0) {
                prefs[Keys.DAILY_GOAL_MINUTES] = proposed.coerceIn(30, 720)
            }
            prefs[Keys.PENDING_WEEKLY_GOAL_MIN] = -1
            prefs[Keys.PENDING_WEEKLY_SUMMARY] = ""
        }
    }

    suspend fun dismissPendingWeeklyProposal() {
        context.nudgePalPrefs.edit { prefs ->
            prefs[Keys.PENDING_WEEKLY_GOAL_MIN] = -1
            prefs[Keys.PENDING_WEEKLY_SUMMARY] = ""
        }
    }

    suspend fun setBubbleEnabled(enabled: Boolean) {
        context.nudgePalPrefs.edit { it[Keys.BUBBLE_ENABLED] = enabled }
    }

    suspend fun saveBubblePosition(edgeRight: Boolean, yFraction: Float) {
        context.nudgePalPrefs.edit {
            it[Keys.BUBBLE_EDGE_RIGHT] = edgeRight
            it[Keys.BUBBLE_Y_FRACTION] = yFraction.coerceIn(0.10f, 0.85f)
        }
    }

    suspend fun setLastReflectionIndex(index: Int) {
        context.nudgePalPrefs.edit { it[Keys.LAST_REFLECTION_INDEX] = index }
    }

    suspend fun setNickname(nickname: String) {
        val cleaned = nickname.trim().ifEmpty { "Chief" }.take(24)
        context.nudgePalPrefs.edit { it[Keys.NICKNAME] = cleaned }
    }

    suspend fun clearAllData() {
        context.nudgePalPrefs.edit { it.clear() }
    }
}
