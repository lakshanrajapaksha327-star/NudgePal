package com.nudgepal.app.domain.nudge

import android.content.Context
import com.nudgepal.app.util.TimeFormatters

/**
 * Lightweight on-device runtime state shared between MonitorService, NudgeActionReceiver,
 * HomeViewModel, and CuriousPauseActivity for snoozes, 5-min extensions, pause cooldowns,
 * companion recent-5 history, Home greeting cooldown, and MonitorService heartbeat detection.
 */
class NudgeRuntimeState(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun ensureDateReset(todayKey: String) {
        val storedDay = prefs.getString(KEY_DATE, "")
        if (storedDay != todayKey) {
            val lastHeartbeat = prefs.getLong(KEY_MONITOR_HEARTBEAT, 0L)
            val lastGreeting = prefs.getLong(KEY_LAST_GREETING_AT, 0L)
            val lastGreetingText = prefs.getString(KEY_LAST_GREETING_TEXT, "") ?: ""
            val recentIds = prefs.getString(KEY_RECENT_MSG_IDS, "") ?: ""
            prefs.edit()
                .clear()
                .putString(KEY_DATE, todayKey)
                .putLong(KEY_MONITOR_HEARTBEAT, lastHeartbeat)
                .putLong(KEY_LAST_GREETING_AT, lastGreeting)
                .putString(KEY_LAST_GREETING_TEXT, lastGreetingText)
                .putString(KEY_RECENT_MSG_IDS, recentIds)
                .apply()
        }
    }

    fun getExtraMinutes(packageName: String, nowMillis: Long = System.currentTimeMillis()): Int {
        ensureDateReset(TimeFormatters.todayDateKey(nowMillis))
        return prefs.getInt("extra_$packageName", 0)
    }

    fun addExtraMinutes(packageName: String, minutes: Int, nowMillis: Long = System.currentTimeMillis()) {
        ensureDateReset(TimeFormatters.todayDateKey(nowMillis))
        val current = prefs.getInt("extra_$packageName", 0)
        prefs.edit().putInt("extra_$packageName", current + minutes).apply()
    }

    fun getSnoozedUntil(packageName: String, nowMillis: Long = System.currentTimeMillis()): Long {
        ensureDateReset(TimeFormatters.todayDateKey(nowMillis))
        return prefs.getLong("snooze_$packageName", 0L)
    }

    fun setSnoozedForMinutes(packageName: String, minutes: Int, nowMillis: Long = System.currentTimeMillis()) {
        ensureDateReset(TimeFormatters.todayDateKey(nowMillis))
        prefs.edit().putLong("snooze_$packageName", nowMillis + minutes * 60_000L).apply()
    }

    fun getLastLevelSent(packageName: String, nowMillis: Long = System.currentTimeMillis()): Int {
        ensureDateReset(TimeFormatters.todayDateKey(nowMillis))
        return prefs.getInt("level_$packageName", 0)
    }

    fun getLastNudgeTime(packageName: String, nowMillis: Long = System.currentTimeMillis()): Long {
        ensureDateReset(TimeFormatters.todayDateKey(nowMillis))
        return prefs.getLong("nudge_at_$packageName", 0L)
    }

    fun recordNudgeSent(packageName: String, level: Int, nowMillis: Long = System.currentTimeMillis()) {
        ensureDateReset(TimeFormatters.todayDateKey(nowMillis))
        prefs.edit()
            .putInt("level_$packageName", level)
            .putLong("nudge_at_$packageName", nowMillis)
            .apply()
    }

    fun getLastPauseShownAt(packageName: String): Long {
        return prefs.getLong("pause_at_$packageName", 0L)
    }

    fun recordPauseShown(packageName: String, nowMillis: Long = System.currentTimeMillis()) {
        prefs.edit().putLong("pause_at_$packageName", nowMillis).apply()
    }

    fun isReopenAfterLevel2(packageName: String, nowMillis: Long = System.currentTimeMillis()): Boolean {
        ensureDateReset(TimeFormatters.todayDateKey(nowMillis))
        return prefs.getInt("level_$packageName", 0) >= 2
    }

    fun updateTodayAppMinutes(packageName: String, minutes: Int, nowMillis: Long = System.currentTimeMillis()) {
        ensureDateReset(TimeFormatters.todayDateKey(nowMillis))
        prefs.edit().putInt("min_$packageName", minutes.coerceAtLeast(0)).apply()
    }

    fun getTodayAppMinutes(packageName: String, nowMillis: Long = System.currentTimeMillis()): Int {
        ensureDateReset(TimeFormatters.todayDateKey(nowMillis))
        return prefs.getInt("min_$packageName", 0)
    }

    // --- Pass 1: Separate global daily goal nudge state ---

    fun getGlobalLastLevelSent(nowMillis: Long = System.currentTimeMillis()): Int {
        ensureDateReset(TimeFormatters.todayDateKey(nowMillis))
        return prefs.getInt(KEY_GLOBAL_LEVEL, 0)
    }

    fun getGlobalLastNudgeTime(nowMillis: Long = System.currentTimeMillis()): Long {
        ensureDateReset(TimeFormatters.todayDateKey(nowMillis))
        return prefs.getLong(KEY_GLOBAL_NUDGE_AT, 0L)
    }

    fun recordGlobalNudgeSent(level: Int, nowMillis: Long = System.currentTimeMillis()) {
        ensureDateReset(TimeFormatters.todayDateKey(nowMillis))
        prefs.edit()
            .putInt(KEY_GLOBAL_LEVEL, level)
            .putLong(KEY_GLOBAL_NUDGE_AT, nowMillis)
            .apply()
    }

    fun getGlobalSnoozedUntil(nowMillis: Long = System.currentTimeMillis()): Long {
        ensureDateReset(TimeFormatters.todayDateKey(nowMillis))
        return prefs.getLong(KEY_GLOBAL_SNOOZE, 0L)
    }

    fun setGlobalSnoozedForMinutes(minutes: Int, nowMillis: Long = System.currentTimeMillis()) {
        ensureDateReset(TimeFormatters.todayDateKey(nowMillis))
        prefs.edit().putLong(KEY_GLOBAL_SNOOZE, nowMillis + minutes * 60_000L).apply()
    }

    fun getGlobalExtraMinutes(nowMillis: Long = System.currentTimeMillis()): Int {
        ensureDateReset(TimeFormatters.todayDateKey(nowMillis))
        return prefs.getInt(KEY_GLOBAL_EXTRA, 0)
    }

    fun addGlobalExtraMinutes(minutes: Int, nowMillis: Long = System.currentTimeMillis()) {
        ensureDateReset(TimeFormatters.todayDateKey(nowMillis))
        val current = prefs.getInt(KEY_GLOBAL_EXTRA, 0)
        prefs.edit().putInt(KEY_GLOBAL_EXTRA, current + minutes).apply()
    }

    // --- Pass 1: Prevent duplicate reminder notifications on alarm retry ---

    fun hasReminderFired(reminderId: Long, dateKey: String, timeOfDay: String): Boolean {
        ensureDateReset(dateKey)
        return prefs.getBoolean("rem_fired_${reminderId}_$timeOfDay", false)
    }

    fun recordReminderFired(reminderId: Long, dateKey: String, timeOfDay: String) {
        ensureDateReset(dateKey)
        prefs.edit().putBoolean("rem_fired_${reminderId}_$timeOfDay", true).apply()
    }

    // --- Stage 7: CompanionBrain history & Home greeting cooldown ---

    fun getRecentMessageIds(): List<String> {
        val raw = prefs.getString(KEY_RECENT_MSG_IDS, "").orEmpty()
        return raw.split(",").filter { it.isNotBlank() }
    }

    fun saveRecentMessageIds(ids: List<String>) {
        prefs.edit().putString(KEY_RECENT_MSG_IDS, ids.takeLast(5).joinToString(",")).apply()
    }

    fun getLastHomeGreetingAt(): Long = prefs.getLong(KEY_LAST_GREETING_AT, 0L)

    fun getLastHomeGreetingText(): String = prefs.getString(KEY_LAST_GREETING_TEXT, "").orEmpty()

    fun saveHomeGreeting(text: String, nowMillis: Long = System.currentTimeMillis()) {
        prefs.edit()
            .putLong(KEY_LAST_GREETING_AT, nowMillis)
            .putString(KEY_LAST_GREETING_TEXT, text)
            .apply()
    }

    // --- Stage 8: MonitorService heartbeat detection ---

    fun recordMonitorHeartbeat(nowMillis: Long = System.currentTimeMillis()) {
        prefs.edit().putLong(KEY_MONITOR_HEARTBEAT, nowMillis).apply()
    }

    fun getLastMonitorHeartbeat(): Long = prefs.getLong(KEY_MONITOR_HEARTBEAT, 0L)

    fun clearAll() {
        prefs.edit().clear().apply()
    }

    companion object {
        private const val PREFS_NAME = "nudgepal_runtime_state"
        private const val KEY_DATE = "state_date"
        private const val KEY_GLOBAL_LEVEL = "global_level"
        private const val KEY_GLOBAL_NUDGE_AT = "global_nudge_at"
        private const val KEY_GLOBAL_SNOOZE = "global_snooze_until"
        private const val KEY_GLOBAL_EXTRA = "global_extra_min"
        private const val KEY_RECENT_MSG_IDS = "recent_msg_ids"
        private const val KEY_LAST_GREETING_AT = "last_home_greeting_at"
        private const val KEY_LAST_GREETING_TEXT = "last_home_greeting_text"
        private const val KEY_MONITOR_HEARTBEAT = "monitor_heartbeat_at"
        const val MONITOR_STALE_MS = 3L * 60L * 1000L
        const val GLOBAL_DAILY_PKG = "__global_daily__"
    }
}
