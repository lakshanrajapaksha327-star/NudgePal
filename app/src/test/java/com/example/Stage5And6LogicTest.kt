package com.example

import com.example.data.local.DailyStatEntity
import com.example.data.local.ReminderEntity
import com.example.domain.engine.CompanionEngine
import com.example.domain.engine.ProgressCalculator
import com.example.domain.engine.ReplacementActivityEngine
import com.example.domain.engine.TaperPlanner
import com.example.domain.model.CompanionMood
import com.example.domain.model.CompanionPersonality
import com.example.domain.model.MessageCategory
import com.example.domain.model.ReminderCategory
import com.example.domain.model.RepeatRule
import com.example.domain.model.TaperPace
import com.example.platform.ReminderScheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class Stage5And6LogicTest {

    private val utc: TimeZone = TimeZone.getTimeZone("UTC")

    private fun utcMillis(year: Int, monthZero: Int, day: Int, hour: Int, minute: Int): Long {
        return Calendar.getInstance(utc).apply {
            set(year, monthZero, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun reminderScheduler_disabledReturnsNull() {
        val now = utcMillis(2026, Calendar.DECEMBER, 20, 8, 0)
        val reminder = ReminderEntity(
            id = 1,
            title = "Water",
            scheduledTime = "09:00",
            isEnabled = false
        )
        assertNull(ReminderScheduler.calculateNextTriggerMillis(reminder, now, utc))
    }

    @Test
    fun reminderScheduler_onceFutureAndPast() {
        val now = utcMillis(2026, Calendar.DECEMBER, 20, 8, 0)
        val future = ReminderEntity(
            id = 2,
            title = "Appointment",
            category = ReminderCategory.APPOINTMENTS.name,
            scheduledDate = "2026-12-21",
            scheduledTime = "10:30",
            repeatRule = RepeatRule.ONCE.name
        )
        val past = future.copy(scheduledDate = "2026-12-19")

        assertEquals(
            utcMillis(2026, Calendar.DECEMBER, 21, 10, 30),
            ReminderScheduler.calculateNextTriggerMillis(future, now, utc)
        )
        assertNull(ReminderScheduler.calculateNextTriggerMillis(past, now, utc))
    }

    @Test
    fun reminderScheduler_dailyRollsToNextDayWhenTimePassed() {
        val now = utcMillis(2026, Calendar.DECEMBER, 20, 10, 0)
        val reminder = ReminderEntity(
            id = 3,
            title = "Medication",
            category = ReminderCategory.MEDICATION.name,
            scheduledTime = "09:15",
            repeatRule = RepeatRule.DAILY.name
        )
        assertEquals(
            utcMillis(2026, Calendar.DECEMBER, 21, 9, 15),
            ReminderScheduler.calculateNextTriggerMillis(reminder, now, utc)
        )
    }

    @Test
    fun reminderScheduler_weeklyAdvancesSevenDaysFromPastAnchor() {
        val now = utcMillis(2026, Calendar.DECEMBER, 20, 12, 0)
        val reminder = ReminderEntity(
            id = 4,
            title = "Weekly check-in",
            scheduledDate = "2026-12-13",
            scheduledTime = "10:00",
            repeatRule = RepeatRule.WEEKLY.name
        )
        // Dec 13 -> Dec 20 10:00 (already past 12:00) -> Dec 27 10:00
        assertEquals(
            utcMillis(2026, Calendar.DECEMBER, 27, 10, 0),
            ReminderScheduler.calculateNextTriggerMillis(reminder, now, utc)
        )
    }

    @Test
    fun reminderScheduler_selectedWeekdaysPicksNextMatchingDay() {
        // Dec 20, 2026 is a Sunday
        val now = utcMillis(2026, Calendar.DECEMBER, 20, 12, 0)
        val reminder = ReminderEntity(
            id = 5,
            title = "Study block",
            category = ReminderCategory.STUDY.name,
            scheduledTime = "18:00",
            repeatRule = RepeatRule.SELECTED_DAYS.name,
            selectedDays = "MON,WED,FRI"
        )
        assertEquals(
            utcMillis(2026, Calendar.DECEMBER, 21, 18, 0), // Monday
            ReminderScheduler.calculateNextTriggerMillis(reminder, now, utc)
        )
    }

    @Test
    fun reminderScheduler_customIntervalStepsCorrectly() {
        val now = utcMillis(2026, Calendar.DECEMBER, 20, 8, 0)
        val reminder = ReminderEntity(
            id = 6,
            title = "Refill",
            scheduledDate = "2026-12-17",
            scheduledTime = "09:00",
            repeatRule = RepeatRule.CUSTOM_DAYS.name,
            customIntervalDays = 2
        )
        // Anchored Dec 17 09:00, every 2 days: Dec 19 (past), Dec 21 (next)
        assertEquals(
            utcMillis(2026, Calendar.DECEMBER, 21, 9, 0),
            ReminderScheduler.calculateNextTriggerMillis(reminder, now, utc)
        )
    }

    @Test
    fun taperPlanner_stepsDownWhenFiveOfSevenDaysAchievedAndRespectsFloor() {
        val stats = (1..7).map { day ->
            DailyStatEntity(
                date = "2026-12-1$day",
                totalAppUsageMillis = 150 * 60_000L,
                deviceInteractiveMillis = 180 * 60_000L,
                dailyGoalMillis = 200 * 60_000L,
                goalAchieved = day <= 5
            )
        }
        val result = TaperPlanner.evaluateWeeklyAdaptation(
            recentDays = stats,
            currentGoalMinutes = 200,
            finalTargetMinutes = 190,
            pace = TaperPace.STEADY,
            taperPaused = false,
            maintainMode = false
        )
        assertEquals("STEP_DOWN", result.action)
        assertEquals(190, result.nextGoalMinutes) // clamped to final target floor
        assertEquals(5, result.daysAchieved)
    }

    @Test
    fun taperPlanner_holdsOrEasesWhenFourOrMoreMissedAndSupportsPauseAndMaintain() {
        val stats = (1..7).map { day ->
            DailyStatEntity(
                date = "2026-12-1$day",
                totalAppUsageMillis = 260 * 60_000L,
                deviceInteractiveMillis = 280 * 60_000L,
                dailyGoalMillis = 200 * 60_000L,
                goalAchieved = day == 1
            )
        }
        val ease = TaperPlanner.evaluateWeeklyAdaptation(stats, 200, 120, TaperPace.STEADY, false, false)
        assertEquals("EASE", ease.action)
        assertTrue(ease.nextGoalMinutes > 200)

        val paused = TaperPlanner.evaluateWeeklyAdaptation(stats, 200, 120, TaperPace.STEADY, true, false)
        assertEquals("PAUSED", paused.action)
        assertEquals(200, paused.nextGoalMinutes)

        val maintain = TaperPlanner.evaluateWeeklyAdaptation(stats, 120, 120, TaperPace.STEADY, false, true)
        assertEquals("MAINTAIN", maintain.action)
        assertEquals(120, maintain.nextGoalMinutes)
    }

    @Test
    fun companionEngine_supportsAllCategoriesPersonalitiesAndDirectMedicationText() {
        for (category in MessageCategory.entries) {
            for (personality in CompanionPersonality.entries) {
                val msg = CompanionEngine.message(category, personality, seed = 1)
                assertNotNull(msg)
                assertTrue(msg.isNotBlank())
                if (category == MessageCategory.MEDICATION_WORDING) {
                    assertEquals("It's time for your scheduled medication.", msg)
                }
            }
        }
        assertEquals(CompanionMood.HAPPY, CompanionEngine.moodForProgress(0.5f, false))
        assertEquals(CompanionMood.RELAXED, CompanionEngine.moodForProgress(0.85f, false))
        assertEquals(CompanionMood.ENCOURAGING, CompanionEngine.moodForProgress(1.2f, false))
        assertEquals(CompanionMood.SLEEPY, CompanionEngine.moodForProgress(0.5f, true))
        assertEquals(7, ReplacementActivityEngine.activities.size)
    }

    @Test
    fun progressCalculator_computesCumulativeReductionWithoutResetting() {
        val stats = listOf(
            DailyStatEntity(date = "2026-12-20", totalAppUsageMillis = 150 * 60_000L, deviceInteractiveMillis = 0L, dailyGoalMillis = 180 * 60_000L, goalAchieved = true),
            DailyStatEntity(date = "2026-12-19", totalAppUsageMillis = 240 * 60_000L, deviceInteractiveMillis = 0L, dailyGoalMillis = 180 * 60_000L, goalAchieved = false),
            DailyStatEntity(date = "2026-12-18", totalAppUsageMillis = 160 * 60_000L, deviceInteractiveMillis = 0L, dailyGoalMillis = 180 * 60_000L, goalAchieved = true)
        )
        val report = ProgressCalculator.buildReport(stats, baselineMinutes = 210)
        // Savings: (210-150) + max(0, 210-240) + (210-160) = 60 + 0 + 50 = 110
        assertEquals(110, report.cumulativeMinutesReduced)
        assertEquals(2, report.totalDaysAchieved)
        assertTrue(report.achievements.any { it.contains("1 cumulative hour") })
    }
}
