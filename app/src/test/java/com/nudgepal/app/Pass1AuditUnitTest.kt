package com.nudgepal.app

import com.nudgepal.app.data.entity.AppLimit
import com.nudgepal.app.data.entity.DailyStat
import com.nudgepal.app.data.entity.NudgeLog
import com.nudgepal.app.data.entity.Reminder
import com.nudgepal.app.data.repository.DailyStatRepository
import com.nudgepal.app.domain.companion.CompanionPersonality
import com.nudgepal.app.domain.companion.NudgeIntensity
import com.nudgepal.app.domain.companion.ReminderType
import com.nudgepal.app.domain.companion.TaperPace
import com.nudgepal.app.domain.nudge.GlobalDailyNudgeInput
import com.nudgepal.app.domain.nudge.GovernorInput
import com.nudgepal.app.domain.nudge.NudgeDecision
import com.nudgepal.app.domain.nudge.NudgeDecisionInput
import com.nudgepal.app.domain.nudge.NudgeEngine
import com.nudgepal.app.domain.reminder.ReminderScheduler
import com.nudgepal.app.domain.taper.TaperAction
import com.nudgepal.app.domain.taper.TaperPlanner
import com.nudgepal.app.domain.usage.UsageSessionCalculator
import com.nudgepal.app.util.TimeFormatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

class Pass1AuditUnitTest {

    private val noonMillis: Long = LocalDateTime.of(2026, 12, 16, 12, 0) // Wednesday
        .atZone(ZoneId.systemDefault())
        .toInstant()
        .toEpochMilli()

    private fun allowedGov(
        nowMillis: Long = noonMillis,
        logs: List<NudgeLog> = emptyList(),
        pausedDate: String = "",
        quietStart: String = "22:00",
        quietEnd: String = "07:00"
    ) = GovernorInput(
        nowMillis = nowMillis,
        todayDateKey = TimeFormatters.todayDateKey(nowMillis),
        quietStart = quietStart,
        quietEnd = quietEnd,
        nudgesPausedDate = pausedDate,
        maxPerHour = 2,
        maxPerDay = 6,
        backoffUntilMillis = 0L,
        isInCall = false,
        isMedicationReminder = false,
        recentLogs = logs
    )

    @Test
    fun globalDailyThresholdsFireAt70And100PercentOnceEach() {
        val below = NudgeEngine.decideGlobalDaily(
            GlobalDailyNudgeInput(
                dailyGoalMinutes = 100,
                totalUsedMinutesToday = 69,
                extraMinutesGranted = 0,
                snoozedUntilMillis = 0L,
                lastLevelSentToday = 0,
                lastNudgeAtMillis = 0L,
                intensity = NudgeIntensity.BALANCED,
                personality = CompanionPersonality.CALM_COACH,
                nickname = "Chief",
                whyText = "better sleep",
                governorInput = allowedGov(),
                historicalLogs = emptyList()
            )
        )
        assertTrue(below is NudgeDecision.DoNotNudge)

        val l1 = NudgeEngine.decideGlobalDaily(
            GlobalDailyNudgeInput(
                dailyGoalMinutes = 100,
                totalUsedMinutesToday = 70,
                extraMinutesGranted = 0,
                snoozedUntilMillis = 0L,
                lastLevelSentToday = 0,
                lastNudgeAtMillis = 0L,
                intensity = NudgeIntensity.BALANCED,
                personality = CompanionPersonality.CALM_COACH,
                nickname = "Chief",
                whyText = "better sleep",
                governorInput = allowedGov(),
                historicalLogs = emptyList()
            )
        )
        assertTrue(l1 is NudgeDecision.SendNudge && l1.level == 1)

        val l1Duplicate = NudgeEngine.decideGlobalDaily(
            GlobalDailyNudgeInput(
                dailyGoalMinutes = 100,
                totalUsedMinutesToday = 85,
                extraMinutesGranted = 0,
                snoozedUntilMillis = 0L,
                lastLevelSentToday = 1,
                lastNudgeAtMillis = noonMillis - 30 * 60_000L,
                intensity = NudgeIntensity.BALANCED,
                personality = CompanionPersonality.CALM_COACH,
                nickname = "Chief",
                whyText = "better sleep",
                governorInput = allowedGov(),
                historicalLogs = emptyList()
            )
        )
        assertTrue(l1Duplicate is NudgeDecision.DoNotNudge)

        val l2 = NudgeEngine.decideGlobalDaily(
            GlobalDailyNudgeInput(
                dailyGoalMinutes = 100,
                totalUsedMinutesToday = 100,
                extraMinutesGranted = 0,
                snoozedUntilMillis = 0L,
                lastLevelSentToday = 1,
                lastNudgeAtMillis = noonMillis - 30 * 60_000L,
                intensity = NudgeIntensity.BALANCED,
                personality = CompanionPersonality.CALM_COACH,
                nickname = "Chief",
                whyText = "better sleep",
                governorInput = allowedGov(),
                historicalLogs = emptyList()
            )
        )
        assertTrue(l2 is NudgeDecision.SendNudge && l2.level == 2)

        val l2Duplicate = NudgeEngine.decideGlobalDaily(
            GlobalDailyNudgeInput(
                dailyGoalMinutes = 100,
                totalUsedMinutesToday = 140,
                extraMinutesGranted = 0,
                snoozedUntilMillis = 0L,
                lastLevelSentToday = 2,
                lastNudgeAtMillis = noonMillis - 30 * 60_000L,
                intensity = NudgeIntensity.BALANCED,
                personality = CompanionPersonality.CALM_COACH,
                nickname = "Chief",
                whyText = "better sleep",
                governorInput = allowedGov(),
                historicalLogs = emptyList()
            )
        )
        assertTrue(l2Duplicate is NudgeDecision.DoNotNudge)
    }

    @Test
    fun appTaperEnabledAndDisabledUseCorrectBaseGoalAndWeekendAdjustment() {
        val wednesday = LocalDate.of(2026, 12, 16)
        val saturday = LocalDate.of(2026, 12, 19)

        val taperedLimit = AppLimit(
            packageName = "com.example.social",
            appName = "Social",
            dailyLimitMin = 60,
            currentGoalMin = 40,
            taperEnabled = true,
            pauseEnabled = true
        )
        val fixedLimit = taperedLimit.copy(taperEnabled = false)

        assertEquals(40, TaperPlanner.effectiveAppGoalMinutes(taperedLimit, wednesday, weekendLooser = true))
        assertEquals(46, TaperPlanner.effectiveAppGoalMinutes(taperedLimit, saturday, weekendLooser = true))
        assertEquals(60, TaperPlanner.effectiveAppGoalMinutes(fixedLimit, wednesday, weekendLooser = true))
        assertEquals(69, TaperPlanner.effectiveAppGoalMinutes(fixedLimit, saturday, weekendLooser = true))
        assertEquals(60, TaperPlanner.effectiveAppGoalMinutes(fixedLimit, saturday, weekendLooser = false))

        // Verify NudgeEngine honors taperEnabled=false (uses 60m, so 40m is 67% -> no nudge)
        val decisionFixed = NudgeEngine.decide(
            NudgeDecisionInput(
                limit = fixedLimit,
                usedMinutesToday = 40,
                extraMinutesGranted = 0,
                snoozedUntilMillis = 0L,
                lastLevelSentToday = 0,
                lastNudgeAtMillis = 0L,
                reopenedAfterLevel2 = false,
                intensity = NudgeIntensity.BALANCED,
                personality = CompanionPersonality.CALM_COACH,
                nickname = "Chief",
                whyText = "focus",
                governorInput = allowedGov(),
                historicalLogs = emptyList()
            )
        )
        assertTrue(decisionFixed is NudgeDecision.DoNotNudge)

        // Verify NudgeEngine honors taperEnabled=true (uses 40m, so 40m is 100% -> L2)
        val decisionTapered = NudgeEngine.decide(
            NudgeDecisionInput(
                limit = taperedLimit,
                usedMinutesToday = 40,
                extraMinutesGranted = 0,
                snoozedUntilMillis = 0L,
                lastLevelSentToday = 0,
                lastNudgeAtMillis = 0L,
                reopenedAfterLevel2 = false,
                intensity = NudgeIntensity.BALANCED,
                personality = CompanionPersonality.CALM_COACH,
                nickname = "Chief",
                whyText = "focus",
                governorInput = allowedGov(),
                historicalLogs = emptyList()
            )
        )
        assertTrue(decisionTapered is NudgeDecision.SendNudge && decisionTapered.level == 2)
    }

    @Test
    fun midnightCrossingSessionClampsToDayWindowAndSeparatesScreenInteractiveDuration() {
        val dayStart = TimeFormatters.startOfDayMillis(LocalDate.of(2026, 12, 16), ZoneId.of("UTC"))
        val now = dayStart + 60L * 60_000L // 01:00 UTC

        val events = listOf(
            // Screen turns on 15m before midnight, stays on until 00:30 UTC (30m inside today)
            UsageSessionCalculator.RawUsageEvent(null, dayStart - 15L * 60_000L, UsageSessionCalculator.RawEventKind.SCREEN_INTERACTIVE),
            // App opens 10m before midnight, closes at 00:20 UTC (20m inside today)
            UsageSessionCalculator.RawUsageEvent("com.example.reader", dayStart - 10L * 60_000L, UsageSessionCalculator.RawEventKind.MOVE_TO_FOREGROUND),
            UsageSessionCalculator.RawUsageEvent("com.example.reader", dayStart + 20L * 60_000L, UsageSessionCalculator.RawEventKind.MOVE_TO_BACKGROUND),
            UsageSessionCalculator.RawUsageEvent(null, dayStart + 30L * 60_000L, UsageSessionCalculator.RawEventKind.SCREEN_NON_INTERACTIVE)
        )

        val agg = UsageSessionCalculator.aggregate(events, dayStart, now, emptySet())
        assertEquals(20, agg.totalMinutes)
        assertEquals(20L * 60_000L, agg.totalDurationMillis)
        assertEquals(30L * 60_000L, agg.screenInteractiveDurationMillis)
        assertEquals(1, agg.apps.size)
        assertEquals(1, agg.apps.first().openCount)
    }

    @Test
    fun incompleteDaysAndMissingDatesNeverCountAsStreakOrTaperWins() {
        val statsWithGapAndIncomplete = listOf(
            DailyStat("2026-12-10", 120, 20, "[]", goalMet = true, isFinalized = true),
            DailyStat("2026-12-11", 120, 20, "[]", goalMet = true, isFinalized = true),
            // 2026-12-12 missing!
            DailyStat("2026-12-13", 120, 20, "[]", goalMet = true, isFinalized = true),
            DailyStat("2026-12-14", 120, 20, "[]", goalMet = true, isFinalized = true),
            DailyStat("2026-12-15", 120, 20, "[]", goalMet = true, isFinalized = true),
            // Incomplete today must not extend streak or trigger STEP_DOWN
            DailyStat("2026-12-16", 15, 3, "[]", goalMet = true, isFinalized = false)
        )

        assertEquals(3, DailyStatRepository.computeGoalStreak(statsWithGapAndIncomplete))

        val eval = TaperPlanner.evaluate(
            stats = statsWithGapAndIncomplete.take(4) + DailyStat("2026-12-16", 10, 2, "[]", goalMet = true, isFinalized = false),
            fallbackBaselineMinutes = 200,
            currentGoalMinutes = 180,
            targetMinutes = 120,
            pace = TaperPace.STEADY,
            taperPaused = false,
            today = LocalDate.of(2026, 12, 16)
        )
        // Only 4 finalized days met -> HOLD, NOT STEP_DOWN even though unfinalized day had goalMet=true
        assertEquals(4, eval.daysMetLast7)
        assertEquals(TaperAction.HOLD, eval.action)
    }

    @Test
    fun repeatingReminderSkipTodayAndOneTimeCompletionAndExactTimingRules() {
        val now = ZonedDateTime.of(2026, 12, 16, 8, 0, 0, 0, ZoneId.of("UTC")) // Wed 08:00
        val repeating = Reminder(
            id = 1L,
            title = "Water",
            type = ReminderType.BREAK.key,
            timeOfDay = "09:00",
            repeatDays = Reminder.ALL_DAYS_MASK,
            oneTimeDate = null,
            notes = "",
            priority = false,
            enabled = true
        )
        val normalTrigger = ReminderScheduler.computeNextTriggerMillis(repeating, now, skipToday = false)!!
        val skippedTrigger = ReminderScheduler.computeNextTriggerMillis(repeating, now, skipToday = true)!!
        assertEquals(
            ZonedDateTime.of(2026, 12, 16, 9, 0, 0, 0, ZoneId.of("UTC")).toInstant().toEpochMilli(),
            normalTrigger
        )
        assertEquals(
            ZonedDateTime.of(2026, 12, 17, 9, 0, 0, 0, ZoneId.of("UTC")).toInstant().toEpochMilli(),
            skippedTrigger
        )

        val oneTimeToday = repeating.copy(oneTimeDate = "2026-12-16")
        assertNull(ReminderScheduler.computeNextTriggerMillis(oneTimeToday, now, skipToday = true))

        val medReminder = repeating.copy(type = ReminderType.MEDICATION.key, priority = false)
        val priorityReminder = repeating.copy(type = ReminderType.TASK.key, priority = true)
        assertFalse(ReminderScheduler.requiresExactTiming(repeating))
        assertTrue(ReminderScheduler.requiresExactTiming(medReminder))
        assertTrue(ReminderScheduler.requiresExactTiming(priorityReminder))
    }
}
