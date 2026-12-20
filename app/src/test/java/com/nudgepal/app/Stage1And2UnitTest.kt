package com.nudgepal.app

import com.nudgepal.app.data.entity.DailyStat
import com.nudgepal.app.data.repository.DailyStatRepository
import com.nudgepal.app.domain.companion.CompanionMessages
import com.nudgepal.app.domain.companion.CompanionMood
import com.nudgepal.app.domain.usage.UsageSessionCalculator
import com.nudgepal.app.domain.usage.UsageSessionCalculator.RawEventKind
import com.nudgepal.app.domain.usage.UsageSessionCalculator.RawUsageEvent
import com.nudgepal.app.util.TimeFormatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class Stage1And2UnitTest {

    @Test
    fun aggregate_computesForegroundDurationsExcludesLauncherAndHandlesScreenOff() {
        val dayStart = 1_000_000L
        val events = listOf(
            RawUsageEvent(null, dayStart + 1_000L, RawEventKind.SCREEN_INTERACTIVE),
            // Launcher should be ignored.
            RawUsageEvent("com.android.launcher3", dayStart + 2_000L, RawEventKind.MOVE_TO_FOREGROUND),
            // Social app open for 5 minutes.
            RawUsageEvent("com.social.app", dayStart + 10_000L, RawEventKind.MOVE_TO_FOREGROUND),
            RawUsageEvent("com.social.app", dayStart + 310_000L, RawEventKind.MOVE_TO_BACKGROUND),
            // Self package ignored.
            RawUsageEvent("com.aistudio.nudgepal.kwrzmp", dayStart + 320_000L, RawEventKind.MOVE_TO_FOREGROUND),
            RawUsageEvent("com.aistudio.nudgepal.kwrzmp", dayStart + 380_000L, RawEventKind.MOVE_TO_BACKGROUND),
            // Second pickup & video app open for 2 minutes then screen turns off.
            RawUsageEvent(null, dayStart + 400_000L, RawEventKind.SCREEN_INTERACTIVE),
            RawUsageEvent("com.video.app", dayStart + 401_000L, RawEventKind.MOVE_TO_FOREGROUND),
            RawUsageEvent(null, dayStart + 521_000L, RawEventKind.SCREEN_NON_INTERACTIVE)
        )

        val result = UsageSessionCalculator.aggregate(
            events = events,
            dayStartMillis = dayStart,
            nowMillis = dayStart + 900_000L,
            excludedPackages = setOf("com.android.launcher3", "com.aistudio.nudgepal.kwrzmp")
        )

        assertEquals(2, result.apps.size)
        assertEquals("com.social.app", result.apps[0].packageName)
        assertEquals(300_000L, result.apps[0].durationMillis)
        assertEquals(1, result.apps[0].openCount)
        assertEquals("com.video.app", result.apps[1].packageName)
        assertEquals(120_000L, result.apps[1].durationMillis)
        assertEquals(7, result.totalMinutes)
        assertTrue(result.pickupsAreScreenInteractive)
        assertEquals(2, result.pickups)
    }

    @Test
    fun aggregate_fallsBackToAppOpensWhenNoScreenInteractiveEvents() {
        val dayStart = 1_000_000L
        val events = listOf(
            RawUsageEvent("com.read.app", dayStart + 1_000L, RawEventKind.MOVE_TO_FOREGROUND),
            RawUsageEvent("com.read.app", dayStart + 61_000L, RawEventKind.MOVE_TO_BACKGROUND),
            RawUsageEvent("com.read.app", dayStart + 120_000L, RawEventKind.MOVE_TO_FOREGROUND),
            RawUsageEvent("com.read.app", dayStart + 240_000L, RawEventKind.MOVE_TO_BACKGROUND)
        )

        val result = UsageSessionCalculator.aggregate(
            events = events,
            dayStartMillis = dayStart,
            nowMillis = dayStart + 300_000L,
            excludedPackages = emptySet()
        )

        assertFalse(result.pickupsAreScreenInteractive)
        assertEquals(2, result.pickups)
        assertEquals(3, result.totalMinutes)
    }

    @Test
    fun computeGoalStreak_countsConsecutiveDaysUnderGoal() {
        val stats = listOf(
            DailyStat("2026-12-20", 120, 20, "[]", goalMet = true),
            DailyStat("2026-12-19", 210, 30, "[]", goalMet = true),
            DailyStat("2026-12-18", 240, 25, "[]", goalMet = true),
            DailyStat("2026-12-17", 310, 42, "[]", goalMet = false),
            DailyStat("2026-12-16", 150, 18, "[]", goalMet = true)
        )

        assertEquals(3, DailyStatRepository.computeGoalStreak(stats))
        assertEquals(0, DailyStatRepository.computeGoalStreak(emptyList()))
    }

    @Test
    fun timeFormatters_handlesDurationsAndOvernightQuietHours() {
        assertEquals("4h 15m", TimeFormatters.formatDurationMinutes(255))
        assertEquals("2h", TimeFormatters.formatDurationMinutes(120))
        assertEquals("38m", TimeFormatters.formatDurationMinutes(38))
        assertEquals("<1m", TimeFormatters.formatDurationMillis(15_000L))

        val zone = ZoneId.of("UTC")
        val lateNight = LocalDateTime.of(2026, 12, 20, 23, 15).atZone(zone).toInstant().toEpochMilli()
        val earlyMorning = LocalDateTime.of(2026, 12, 20, 6, 30).atZone(zone).toInstant().toEpochMilli()
        val afternoon = LocalDateTime.of(2026, 12, 20, 14, 0).atZone(zone).toInstant().toEpochMilli()

        assertTrue(TimeFormatters.isQuietHoursNow("22:00", "07:00", lateNight, zone))
        assertTrue(TimeFormatters.isQuietHoursNow("22:00", "07:00", earlyMorning, zone))
        assertFalse(TimeFormatters.isQuietHoursNow("22:00", "07:00", afternoon, zone))
    }

    @Test
    fun companionMood_reflectsUsageAndQuietHours() {
        assertEquals(CompanionMood.Sleepy, CompanionMessages.moodForUsage(10, 255, isQuietHours = true, hasUsageData = true))
        assertEquals(CompanionMood.Happy, CompanionMessages.moodForUsage(0, 255, isQuietHours = false, hasUsageData = false))
        assertEquals(CompanionMood.Celebrating, CompanionMessages.moodForUsage(100, 255, isQuietHours = false, hasUsageData = true))
        assertEquals(CompanionMood.Happy, CompanionMessages.moodForUsage(200, 255, isQuietHours = false, hasUsageData = true))
        assertEquals(CompanionMood.Worried, CompanionMessages.moodForUsage(250, 255, isQuietHours = false, hasUsageData = true))
    }
}
