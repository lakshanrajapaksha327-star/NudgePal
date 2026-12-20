package com.example

import com.example.data.local.AppLimitEntity
import com.example.domain.engine.NudgeGovernor
import com.example.domain.model.NudgeIntensity
import com.example.domain.model.UserPreferences
import com.example.platform.SessionEventDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class Stage8AndAuditTest {

    @Test
    fun selectActionableEvents_filtersOnlySelectedAppsAndAdvancesWatermark() {
        val now = 1_700_000_000_000L
        val events = listOf(
            SessionEventDetector.ForegroundAppEvent("com.example.unselected", now - 2_000L),
            SessionEventDetector.ForegroundAppEvent("com.example.social", now - 5_000L),
            SessionEventDetector.ForegroundAppEvent("com.example.social", now - 1_000L)
        )

        val (selected, watermark) = SessionEventDetector.selectActionableEvents(
            events = events,
            selectedPackages = setOf("com.example.social"),
            lastProcessedEventMillis = now - 10_000L,
            nowMillis = now
        )

        assertEquals(2, selected.size)
        assertTrue(selected.all { it.packageName == "com.example.social" })
        assertEquals(now - 1_000L, watermark)

        // Replaying the same batch with the updated watermark yields zero events (no double-counting).
        val (replayed, watermarkAfter) = SessionEventDetector.selectActionableEvents(
            events = events,
            selectedPackages = setOf("com.example.social"),
            lastProcessedEventMillis = watermark,
            nowMillis = now + 500L
        )
        assertTrue(replayed.isEmpty())
        assertEquals(watermark, watermarkAfter)
    }

    @Test
    fun selectActionableEvents_skipsLateStaleEvents() {
        val now = 1_700_000_000_000L
        val staleTs = now - (SessionEventDetector.LATE_EVENT_THRESHOLD_MS + 5_000L)
        val events = listOf(
            SessionEventDetector.ForegroundAppEvent("com.example.social", staleTs)
        )

        val (actionable, watermark) = SessionEventDetector.selectActionableEvents(
            events = events,
            selectedPackages = setOf("com.example.social"),
            lastProcessedEventMillis = 0L,
            nowMillis = now
        )

        assertTrue(actionable.isEmpty())
        // Watermark still advances so stale event isn't re-inspected on future polls.
        assertEquals(staleTs, watermark)
    }

    @Test
    fun evaluateTrigger_respectsQuietHoursAndCooldownAndPauseToday() {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 14)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val afternoon = cal.timeInMillis
        val event = SessionEventDetector.ForegroundAppEvent("com.example.social", afternoon - 2_000L)
        val limit = AppLimitEntity(
            packageName = "com.example.social",
            appName = "Social",
            dailyLimitMillis = 60L * 60_000L,
            currentGoalMillis = 60L * 60_000L,
            taperEnabled = false,
            monitoringEnabled = true,
            curiousPauseEnabled = true
        )
        val prefs = UserPreferences(
            quietHoursEnabled = true,
            quietHoursStart = "22:00",
            quietHoursEnd = "07:30",
            nudgeIntensity = NudgeIntensity.BALANCED,
            coachingPausedToday = false
        )

        // Allowed in afternoon without recent nudge.
        val allowed = SessionEventDetector.evaluateTrigger(
            event = event,
            limit = limit,
            usageDurationMillis = 15L * 60_000L,
            prefs = prefs,
            lastNudgeForAppMillis = null,
            nowMillis = afternoon,
            todayDateKey = "2026-12-20"
        )
        assertTrue(allowed.shouldTrigger)
        assertTrue(allowed.isPauseExperience)

        // Suppressed during 30m per-app cooldown.
        val cooldown = SessionEventDetector.evaluateTrigger(
            event = event,
            limit = limit,
            usageDurationMillis = 15L * 60_000L,
            prefs = prefs,
            lastNudgeForAppMillis = afternoon - 5L * 60_000L,
            nowMillis = afternoon,
            todayDateKey = "2026-12-20"
        )
        assertFalse(cooldown.shouldTrigger)

        // Suppressed when coaching paused today.
        val paused = SessionEventDetector.evaluateTrigger(
            event = event,
            limit = limit,
            usageDurationMillis = 15L * 60_000L,
            prefs = prefs.copy(coachingPausedToday = true, pausedDate = "2026-12-20"),
            lastNudgeForAppMillis = null,
            nowMillis = afternoon,
            todayDateKey = "2026-12-20"
        )
        assertFalse(paused.shouldTrigger)

        // Suppressed during quiet hours (23:15).
        val night = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 15)
        }.timeInMillis
        val quiet = SessionEventDetector.evaluateTrigger(
            event = event.copy(timestampMillis = night - 2_000L),
            limit = limit,
            usageDurationMillis = 45L * 60_000L,
            prefs = prefs,
            lastNudgeForAppMillis = null,
            nowMillis = night,
            todayDateKey = "2026-12-20"
        )
        assertFalse(quiet.shouldTrigger)
    }

    @Test
    fun medicationReminder_stillNeverSuppressedDuringQuietHoursOrPause() {
        val night = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 30)
        }.timeInMillis
        val prefs = UserPreferences(
            quietHoursEnabled = true,
            quietHoursStart = "22:00",
            quietHoursEnd = "07:30",
            coachingPausedToday = true,
            pausedDate = "2026-12-20",
            notificationsEnabled = false
        )
        val decision = NudgeGovernor.evaluate(
            prefs = prefs,
            recentLogs = emptyList(),
            nowMillis = night,
            proposedCategory = "MEDICATION",
            todayDateKey = "2026-12-20"
        )
        assertTrue(decision.allowed)
    }
}
