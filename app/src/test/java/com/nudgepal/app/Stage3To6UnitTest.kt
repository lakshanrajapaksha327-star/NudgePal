package com.nudgepal.app

import com.nudgepal.app.data.entity.AppLimit
import com.nudgepal.app.data.entity.DailyStat
import com.nudgepal.app.data.entity.NudgeLog
import com.nudgepal.app.data.entity.Reminder
import com.nudgepal.app.data.repository.DailyStatRepository
import com.nudgepal.app.domain.companion.CompanionMessages
import com.nudgepal.app.domain.companion.CompanionPersonality
import com.nudgepal.app.domain.companion.NudgeIntensity
import com.nudgepal.app.domain.companion.TaperPace
import com.nudgepal.app.domain.nudge.GovernorBlockReason
import com.nudgepal.app.domain.nudge.GovernorInput
import com.nudgepal.app.domain.nudge.NudgeDecision
import com.nudgepal.app.domain.nudge.NudgeDecisionInput
import com.nudgepal.app.domain.nudge.NudgeEngine
import com.nudgepal.app.domain.nudge.NudgeGovernor
import com.nudgepal.app.domain.reminder.ReminderScheduler
import com.nudgepal.app.domain.taper.TaperAction
import com.nudgepal.app.domain.taper.TaperPlanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class Stage3To6UnitTest {

    private val noonMillis: Long = ZonedDateTime.of(2026, 12, 20, 12, 0, 0, 0, ZoneId.systemDefault())
        .toInstant().toEpochMilli()

    private fun baseGov(
        now: Long = noonMillis,
        quietStart: String = "22:00",
        quietEnd: String = "07:00",
        pausedDate: String = "",
        maxHour: Int = 2,
        maxDay: Int = 6,
        backoffUntil: Long = 0L,
        inCall: Boolean = false,
        isMedication: Boolean = false,
        logs: List<NudgeLog> = emptyList()
    ) = GovernorInput(
        nowMillis = now,
        todayDateKey = "2026-12-20",
        quietStart = quietStart,
        quietEnd = quietEnd,
        nudgesPausedDate = pausedDate,
        maxPerHour = maxHour,
        maxPerDay = maxDay,
        backoffUntilMillis = backoffUntil,
        isInCall = inCall,
        isMedicationReminder = isMedication,
        recentLogs = logs
    )

    // --- NudgeGovernor ---

    @Test
    fun governorBlocksDuringActiveCallQuietHoursPauseAndCaps() {
        assertEquals(GovernorBlockReason.ACTIVE_CALL, NudgeGovernor.evaluate(baseGov(inCall = true)))
        assertEquals(GovernorBlockReason.PAUSED_FOR_TODAY, NudgeGovernor.evaluate(baseGov(pausedDate = "2026-12-20")))
        assertEquals(GovernorBlockReason.BACKOFF_ACTIVE, NudgeGovernor.evaluate(baseGov(backoffUntil = noonMillis + 10_000L)))

        val nightMillis = ZonedDateTime.of(2026, 12, 20, 23, 30, 0, 0, ZoneId.systemDefault())
            .toInstant().toEpochMilli()
        assertEquals(GovernorBlockReason.QUIET_HOURS, NudgeGovernor.evaluate(baseGov(now = nightMillis)))

        val twoThisHour = listOf(
            NudgeLog(1, noonMillis - 10 * 60_000L, "a", 1, "m1", NudgeLog.RESPONSE_SENT),
            NudgeLog(2, noonMillis - 20 * 60_000L, "b", 1, "m2", NudgeLog.RESPONSE_SENT)
        )
        assertEquals(GovernorBlockReason.HOURLY_CAP_REACHED, NudgeGovernor.evaluate(baseGov(logs = twoThisHour)))

        val sixToday = (1..6).map { i ->
            NudgeLog(i.toLong(), noonMillis - i * 45 * 60_000L, "a", 1, "m$i", NudgeLog.RESPONSE_SENT)
        }
        assertEquals(GovernorBlockReason.DAILY_CAP_REACHED, NudgeGovernor.evaluate(baseGov(maxHour = 10, logs = sixToday)))
    }

    @Test
    fun governorAlwaysAllowsMedicationReminders() {
        val result = NudgeGovernor.evaluate(
            baseGov(
                pausedDate = "2026-12-20",
                inCall = true,
                backoffUntil = noonMillis + 60_000L,
                isMedication = true
            )
        )
        assertEquals(GovernorBlockReason.ALLOWED, result)
    }

    @Test
    fun governorTriggersThreeHourBackoffAfterThreeConsecutiveDismissals() {
        val dismissed = listOf(
            NudgeLog(3, noonMillis - 1000, "a", 2, "m1", NudgeLog.RESPONSE_DISMISSED),
            NudgeLog(2, noonMillis - 2000, "a", 1, "m2", NudgeLog.RESPONSE_DISMISSED),
            NudgeLog(1, noonMillis - 3000, "a", 1, "m3", NudgeLog.RESPONSE_DISMISSED)
        )
        assertEquals(noonMillis + NudgeGovernor.THREE_HOURS_MILLIS, NudgeGovernor.computeBackoffAfterDismissal(dismissed, noonMillis))

        val mixed = listOf(
            NudgeLog(3, noonMillis - 1000, "a", 2, "m1", NudgeLog.RESPONSE_DISMISSED),
            NudgeLog(2, noonMillis - 2000, "a", 1, "m2", NudgeLog.RESPONSE_FOLLOWED),
            NudgeLog(1, noonMillis - 3000, "a", 1, "m3", NudgeLog.RESPONSE_DISMISSED)
        )
        assertNull(NudgeGovernor.computeBackoffAfterDismissal(mixed, noonMillis))
    }

    // --- NudgeEngine ---

    @Test
    fun nudgeEngineRespectsThresholdsAndIntensity() {
        val limit = AppLimit("com.example.social", "Social", 60, 60, true, true)

        val l1 = NudgeEngine.decide(
            NudgeDecisionInput(
                limit = limit,
                usedMinutesToday = 42, // 70%
                extraMinutesGranted = 0,
                snoozedUntilMillis = 0L,
                lastLevelSentToday = 0,
                lastNudgeAtMillis = 0L,
                reopenedAfterLevel2 = false,
                intensity = NudgeIntensity.BALANCED,
                personality = CompanionPersonality.CALM_COACH,
                nickname = "Chief",
                whyText = "better sleep",
                governorInput = baseGov(),
                historicalLogs = emptyList()
            )
        )
        assertTrue(l1 is NudgeDecision.SendNudge && l1.level == 1)

        val l2 = NudgeEngine.decide(
            NudgeDecisionInput(
                limit = limit,
                usedMinutesToday = 60, // 100%
                extraMinutesGranted = 0,
                snoozedUntilMillis = 0L,
                lastLevelSentToday = 1,
                lastNudgeAtMillis = noonMillis - 20 * 60_000L,
                reopenedAfterLevel2 = false,
                intensity = NudgeIntensity.BALANCED,
                personality = CompanionPersonality.CHEERFUL_BUDDY,
                nickname = "Chief",
                whyText = "better sleep",
                governorInput = baseGov(),
                historicalLogs = emptyList()
            )
        )
        assertTrue(l2 is NudgeDecision.SendNudge && l2.level == 2)

        val chillL3 = NudgeEngine.decide(
            NudgeDecisionInput(
                limit = limit,
                usedMinutesToday = 80, // >120%
                extraMinutesGranted = 0,
                snoozedUntilMillis = 0L,
                lastLevelSentToday = 2,
                lastNudgeAtMillis = noonMillis - 20 * 60_000L,
                reopenedAfterLevel2 = true,
                intensity = NudgeIntensity.CHILL,
                personality = CompanionPersonality.PLAYFUL_FRIEND,
                nickname = "Chief",
                whyText = "better sleep",
                governorInput = baseGov(),
                historicalLogs = emptyList()
            )
        )
        assertTrue(chillL3 is NudgeDecision.DoNotNudge)

        val balancedL3 = NudgeEngine.decide(
            NudgeDecisionInput(
                limit = limit,
                usedMinutesToday = 80,
                extraMinutesGranted = 0,
                snoozedUntilMillis = 0L,
                lastLevelSentToday = 2,
                lastNudgeAtMillis = noonMillis - 20 * 60_000L,
                reopenedAfterLevel2 = true,
                intensity = NudgeIntensity.BALANCED,
                personality = CompanionPersonality.PLAYFUL_FRIEND,
                nickname = "Chief",
                whyText = "better sleep",
                governorInput = baseGov(),
                historicalLogs = emptyList()
            )
        )
        assertTrue(balancedL3 is NudgeDecision.SendNudge && balancedL3.level == 3)
    }

    // --- CompanionMessages ---

    @Test
    fun companionMessagesHasAtLeastFourUniqueVariantsPerPersonalityAndLevel() {
        for (personality in CompanionPersonality.entries) {
            for (level in 1..3) {
                val variants = CompanionMessages.variantsFor(personality, level)
                assertTrue("Expected >=4 variants for $personality L$level", variants.size >= 4)
                assertEquals(variants.size, variants.map { it.id }.toSet().size)
            }
        }
        val q1 = CompanionMessages.pickReflectiveQuestion(previousIndex = 2, seed = 2L)
        assertNotEquals(2, q1.first)
    }

    // --- TaperPlanner ---

    @Test
    fun taperPlannerStepDownHoldEaseAndPausedRules() {
        val today = LocalDate.of(2026, 12, 20)
        val fiveMet = (0 until 7).map { offset ->
            DailyStat("2026-12-${14 + offset}", totalMin = 180, pickups = 20, perAppJson = "[]", goalMet = offset < 5)
        }
        val stepDown = TaperPlanner.evaluate(
            stats = fiveMet,
            fallbackBaselineMinutes = 200,
            currentGoalMinutes = 200,
            targetMinutes = 120,
            pace = TaperPace.STEADY,
            taperPaused = false,
            today = today
        )
        assertEquals(TaperAction.STEP_DOWN, stepDown.action)
        assertTrue(stepDown.proposedNextGoalMinutes < 200)
        assertTrue(stepDown.proposedNextGoalMinutes >= 120)

        val paused = TaperPlanner.evaluate(
            stats = fiveMet,
            fallbackBaselineMinutes = 200,
            currentGoalMinutes = 200,
            targetMinutes = 120,
            pace = TaperPace.STEADY,
            taperPaused = true,
            today = today
        )
        assertEquals(TaperAction.PAUSED, paused.action)
        assertEquals(200, paused.proposedNextGoalMinutes)

        val fourMissed = (0 until 7).map { offset ->
            DailyStat("2026-12-${14 + offset}", totalMin = 220, pickups = 30, perAppJson = "[]", goalMet = offset < 2)
        }
        val ease = TaperPlanner.evaluate(
            stats = fourMissed,
            fallbackBaselineMinutes = 250,
            currentGoalMinutes = 180,
            targetMinutes = 120,
            pace = TaperPace.STEADY,
            taperPaused = false,
            today = today
        )
        assertEquals(TaperAction.EASE_UP, ease.action)
        assertTrue(ease.proposedNextGoalMinutes > 180)

        val saturday = LocalDate.of(2026, 12, 19)
        assertEquals(DayOfWeek.SATURDAY, saturday.dayOfWeek)
        assertEquals(230, TaperPlanner.effectiveGoalForDate(200, saturday, weekendLooser = true))
        assertEquals(200, TaperPlanner.effectiveGoalForDate(200, saturday, weekendLooser = false))
    }

    // --- ReminderScheduler ---

    @Test
    fun reminderSchedulerCalculatesNextRepeatAndOneTimeTrigger() {
        val now = ZonedDateTime.of(2026, 12, 20, 10, 0, 0, 0, ZoneId.systemDefault()) // Sunday
        val daily = Reminder(1, "Water", "HABIT", "11:30", Reminder.ALL_DAYS_MASK)
        val dailyTrigger = ReminderScheduler.computeNextTriggerMillis(daily, now)
        assertNotNull(dailyTrigger)
        assertTrue(dailyTrigger!! > now.toInstant().toEpochMilli())

        val pastOneTime = Reminder(2, "Doctor", "TASK", "08:00", 0, oneTimeDate = "2026-12-20")
        assertNull(ReminderScheduler.computeNextTriggerMillis(pastOneTime, now))

        val futureOneTime = Reminder(3, "Doctor", "TASK", "15:00", 0, oneTimeDate = "2026-12-22")
        assertNotNull(ReminderScheduler.computeNextTriggerMillis(futureOneTime, now))
    }

    // --- ConsistencySummary ---

    @Test
    fun consistencySummaryNeverResetsProgress() {
        val today = LocalDate.of(2026, 12, 20)
        val stats = listOf(
            DailyStat("2026-12-01", 150, 20, "[]", goalMet = true),
            DailyStat("2026-12-02", 150, 20, "[]", goalMet = true),
            DailyStat("2026-12-03", 150, 20, "[]", goalMet = true),
            DailyStat("2026-12-20", 300, 40, "[]", goalMet = false)
        )
        val summary = DailyStatRepository.computeConsistencySummary(stats, today)
        assertEquals(0, summary.streakDays)
        assertEquals(3, summary.bestWeekDays)
        assertEquals(3, summary.daysUnderGoalThisMonth)
    }
}
