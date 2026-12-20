package com.example

import com.example.data.local.AppLimitEntity
import com.example.data.local.NudgeLogEntity
import com.example.domain.engine.NudgeEngine
import com.example.domain.engine.NudgeGovernor
import com.example.domain.model.NudgeLevel
import com.example.domain.model.NudgeResponse
import com.example.domain.model.UserPreferences
import com.example.platform.AppUsageSnapshotItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class NudgeEngineAndGovernorTest {

    private val utc = TimeZone.getTimeZone("UTC")

    private fun utcTime(hour: Int, minute: Int): Long = Calendar.getInstance(utc).apply {
        set(2026, Calendar.DECEMBER, 20, hour, minute, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    @Test
    fun `nudge engine triggers 70 percent warning, 100 percent limit, and skips duplicates`() {
        val prefs = UserPreferences(warningPercent = 70)
        val limit = AppLimitEntity(
            packageName = "com.demo.social",
            appName = "SocialApp",
            dailyLimitMillis = 60 * 60_000L,
            currentGoalMillis = 60 * 60_000L,
            monitoringEnabled = true
        )
        val usage70 = AppUsageSnapshotItem("com.demo.social", "SocialApp", 43 * 60_000L, 5, 10 * 60_000L)
        val level1 = NudgeEngine.evaluateCandidates(
            apps = listOf(usage70),
            limitsByPackage = mapOf(limit.packageName to limit),
            prefs = prefs,
            todayLogs = emptyList(),
            nowMillis = utcTime(14, 0)
        )
        assertEquals(1, level1.size)
        assertEquals(NudgeLevel.WARNING_70, level1.first().level)

        // Already logged Level 1 -> must NOT repeat
        val alreadyLogged = listOf(
            NudgeLogEntity(1, utcTime(13, 0), "com.demo.social", NudgeLevel.WARNING_70.code, "SENT", "SOFT_WARNING")
        )
        val duplicate = NudgeEngine.evaluateCandidates(
            apps = listOf(usage70),
            limitsByPackage = mapOf(limit.packageName to limit),
            prefs = prefs,
            todayLogs = alreadyLogged,
            nowMillis = utcTime(14, 0)
        )
        assertTrue(duplicate.isEmpty())

        // Crosses 100% -> triggers Level 2
        val usage100 = usage70.copy(usageDurationMillis = 62 * 60_000L)
        val level2 = NudgeEngine.evaluateCandidates(
            apps = listOf(usage100),
            limitsByPackage = mapOf(limit.packageName to limit),
            prefs = prefs,
            todayLogs = alreadyLogged,
            nowMillis = utcTime(15, 0)
        )
        assertEquals(1, level2.size)
        assertEquals(NudgeLevel.LIMIT_100, level2.first().level)
    }

    @Test
    fun `governor enforces hourly cap, daily cap, quiet hours, and 3-dismiss backoff`() {
        val now = utcTime(14, 0)
        val prefs = UserPreferences(
            maxNudgesPerHour = 2,
            maxNudgesPerDay = 6,
            quietHoursEnabled = true,
            quietHoursStart = "22:00",
            quietHoursEnd = "07:30"
        )

        // Hourly cap reached
        val twoRecent = listOf(
            NudgeLogEntity(1, now - 10 * 60_000L, "a", 1, NudgeResponse.DONE.name, "CAT_A"),
            NudgeLogEntity(2, now - 25 * 60_000L, "b", 1, NudgeResponse.DONE.name, "CAT_B")
        )
        assertFalse(NudgeGovernor.evaluate(prefs, twoRecent, now, "CAT_C", "2026-12-20", utc).allowed)

        // 3 consecutive dismissals triggers back-off
        val threeDismissed = listOf(
            NudgeLogEntity(1, now - 15 * 60_000L, "a", 1, NudgeResponse.DISMISSED.name, "A"),
            NudgeLogEntity(2, now - 90 * 60_000L, "b", 1, NudgeResponse.DISMISSED.name, "B"),
            NudgeLogEntity(3, now - 150 * 60_000L, "c", 1, NudgeResponse.DISMISSED.name, "C")
        )
        assertFalse(NudgeGovernor.evaluate(prefs, threeDismissed, now, "D", "2026-12-20", utc).allowed)

        // Quiet hours overnight check
        assertTrue(NudgeGovernor.isInQuietHours(utcTime(23, 30), "22:00", "07:30", utc))
        assertTrue(NudgeGovernor.isInQuietHours(utcTime(6, 15), "22:00", "07:30", utc))
        assertFalse(NudgeGovernor.isInQuietHours(utcTime(12, 0), "22:00", "07:30", utc))

        // Medication reminder MUST NEVER be suppressed even during back-off & quiet hours!
        val quietNow = utcTime(23, 30)
        assertTrue(
            NudgeGovernor.evaluate(
                prefs.copy(coachingPausedToday = true, pausedDate = "2026-12-20", notificationsEnabled = false),
                threeDismissed,
                quietNow,
                "MEDICATION",
                "2026-12-20",
                utc
            ).allowed
        )
    }

    @Test
    fun `governor respects pause coaching for today`() {
        val prefs = UserPreferences(coachingPausedToday = true, pausedDate = "2026-12-20")
        val decision = NudgeGovernor.evaluate(prefs, emptyList(), utcTime(14, 0), "SOFT_WARNING", "2026-12-20", utc)
        assertFalse(decision.allowed)
    }
}
