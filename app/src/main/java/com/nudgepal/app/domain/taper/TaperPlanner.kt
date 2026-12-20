package com.nudgepal.app.domain.taper

import com.nudgepal.app.data.entity.DailyStat
import com.nudgepal.app.domain.companion.TaperPace
import com.nudgepal.app.util.TimeFormatters
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.roundToInt

enum class TaperAction {
    STEP_DOWN,
    HOLD,
    EASE_UP,
    PAUSED,
    AT_TARGET
}

data class TaperWeekBar(
    val label: String,
    val minutes: Int,
    val isCurrentWeek: Boolean,
    val isTarget: Boolean
)

data class TaperEvaluation(
    val baselineMinutes: Int,
    val currentGoalMinutes: Int,
    val proposedNextGoalMinutes: Int,
    val weeklyStepMinutes: Int,
    val daysMetLast7: Int,
    val consecutiveMissedDays: Int,
    val action: TaperAction,
    val savedMinutesThisMonth: Int,
    val fiveWeekBars: List<TaperWeekBar>
)

/**
 * Pure Kotlin gradual taper planner.
 * Baseline = avg daily minutes over first 7 days (or last 7 when fewer exist).
 * Weekly rule:
 * - >= 5/7 days met -> step down by pace % (never below target)
 * - <= 3/7 days met -> hold steady
 * - 4+ consecutive missed days -> ease up 1 step
 */
object TaperPlanner {

    fun computeBaseline(stats: List<DailyStat>, fallbackMinutes: Int): Int {
        if (stats.isEmpty()) return fallbackMinutes.coerceAtLeast(30)
        val ascending = stats.sortedBy { it.date }
        val slice = ascending.take(7)
        val avg = slice.map { it.totalMin }.average()
        return avg.roundToInt().coerceAtLeast(30)
    }

    fun effectiveGoalForDate(
        baseGoalMinutes: Int,
        date: LocalDate,
        weekendLooser: Boolean
    ): Int {
        if (!weekendLooser) return baseGoalMinutes.coerceAtLeast(30)
        val isWeekend = date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY
        return if (isWeekend) {
            (baseGoalMinutes * 1.15f).roundToInt().coerceAtMost(720)
        } else {
            baseGoalMinutes.coerceAtLeast(30)
        }
    }

    fun evaluate(
        stats: List<DailyStat>,
        fallbackBaselineMinutes: Int,
        currentGoalMinutes: Int,
        targetMinutes: Int,
        pace: TaperPace,
        taperPaused: Boolean,
        today: LocalDate = LocalDate.now()
    ): TaperEvaluation {
        val baseline = computeBaseline(stats, fallbackBaselineMinutes)
        val safeTarget = targetMinutes.coerceIn(15, baseline.coerceAtLeast(30))
        val safeCurrent = currentGoalMinutes.coerceAtLeast(safeTarget)
        val stepMinutes = ((baseline * pace.weeklyReductionPercent) / 100f).roundToInt().coerceAtLeast(5)

        val recent7 = stats.sortedByDescending { it.date }.take(7)
        val daysMetLast7 = recent7.count { it.goalMet }

        // Count consecutive missed days starting from most recent recorded day.
        var consecutiveMissed = 0
        for (stat in recent7) {
            if (!stat.goalMet) consecutiveMissed++ else break
        }

        val (action, proposed) = when {
            taperPaused -> TaperAction.PAUSED to safeCurrent
            consecutiveMissed >= 4 -> TaperAction.EASE_UP to (safeCurrent + stepMinutes).coerceAtMost(baseline)
            safeCurrent <= safeTarget && daysMetLast7 >= 5 -> TaperAction.AT_TARGET to safeTarget
            daysMetLast7 >= 5 -> TaperAction.STEP_DOWN to (safeCurrent - stepMinutes).coerceAtLeast(safeTarget)
            daysMetLast7 <= 3 -> TaperAction.HOLD to safeCurrent
            else -> TaperAction.HOLD to safeCurrent
        }

        // Cumulative minutes saved vs baseline across days in the current calendar month.
        val savedThisMonth = stats.sumOf { stat ->
            val date = TimeFormatters.localDateFromKey(stat.date) ?: return@sumOf 0
            if (date.year == today.year && date.monthValue == today.monthValue) {
                (baseline - stat.totalMin).coerceAtLeast(0)
            } else {
                0
            }
        }

        // Build 5-week projection bar chart centered on current week (index 2).
        val bars = listOf(
            TaperWeekBar(
                label = "Wk 1",
                minutes = (safeCurrent + stepMinutes * 2).coerceAtMost(baseline.coerceAtLeast(safeCurrent + stepMinutes)),
                isCurrentWeek = false,
                isTarget = false
            ),
            TaperWeekBar(
                label = "Wk 2",
                minutes = (safeCurrent + stepMinutes).coerceAtMost(baseline.coerceAtLeast(safeCurrent)),
                isCurrentWeek = false,
                isTarget = false
            ),
            TaperWeekBar(
                label = "Now",
                minutes = safeCurrent,
                isCurrentWeek = true,
                isTarget = safeCurrent <= safeTarget
            ),
            TaperWeekBar(
                label = "Next",
                minutes = proposed,
                isCurrentWeek = false,
                isTarget = proposed <= safeTarget
            ),
            TaperWeekBar(
                label = "Goal",
                minutes = (proposed - stepMinutes).coerceAtLeast(safeTarget),
                isCurrentWeek = false,
                isTarget = true
            )
        )

        return TaperEvaluation(
            baselineMinutes = baseline,
            currentGoalMinutes = safeCurrent,
            proposedNextGoalMinutes = proposed,
            weeklyStepMinutes = stepMinutes,
            daysMetLast7 = daysMetLast7,
            consecutiveMissedDays = consecutiveMissed,
            action = action,
            savedMinutesThisMonth = savedThisMonth,
            fiveWeekBars = bars
        )
    }
}
