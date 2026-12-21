package com.nudgepal.app.data.repository

import com.nudgepal.app.data.dao.DailyStatDao
import com.nudgepal.app.data.entity.DailyStat
import com.nudgepal.app.util.TimeFormatters
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.WeekFields
import java.util.Locale

data class ConsistencySummary(
    val streakDays: Int = 0,
    val bestWeekDays: Int = 0,
    val daysUnderGoalThisMonth: Int = 0
)

class DailyStatRepository(
    private val dailyStatDao: DailyStatDao
) {
    fun observeRecentStats(limit: Int = 60): Flow<List<DailyStat>> =
        dailyStatDao.observeRecent(limit)

    suspend fun getRecentStats(limit: Int = 60): List<DailyStat> =
        dailyStatDao.getRecent(limit)

    fun observeStreakDays(): Flow<Int> = dailyStatDao.observeRecent(60).map { stats ->
        computeGoalStreak(stats)
    }

    fun observeConsistencySummary(): Flow<ConsistencySummary> = dailyStatDao.observeRecent(90).map { stats ->
        computeConsistencySummary(stats)
    }

    suspend fun saveDailyStat(stat: DailyStat) {
        dailyStatDao.upsert(stat)
    }

    /**
     * Debug-only helper to seed 21 days of realistic local taper history.
     */
    suspend fun seedDebugThreeWeeks(today: LocalDate = LocalDate.now()) {
        val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)
        // Baseline ~275 min tapering down gently toward ~215 min with 2 tough days so adaptation is visible.
        val sampleMinutes = listOf(
            280, 265, 290, 270, 255, 285, 275, // Week -3 (baseline ~274)
            245, 240, 260, 238, 235, 250, 242, // Week -2 (stepped down, 6/7 met)
            225, 218, 232, 215, 248, 212, 208  // Week -1 (mostly met)
        )
        sampleMinutes.forEachIndexed { index, mins ->
            val daysAgo = (sampleMinutes.size - 1) - index
            val date = today.minusDays(daysAgo.toLong())
            val goalForWeek = when {
                index < 7 -> 275
                index < 14 -> 250
                else -> 225
            }
            dailyStatDao.upsert(
                DailyStat(
                    date = date.format(formatter),
                    totalMin = mins,
                    pickups = 28 + (index % 14),
                    perAppJson = "[]",
                    goalMet = mins <= goalForWeek,
                    isFinalized = daysAgo > 0
                )
            )
        }
    }

    companion object {
        private val dateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)

        /**
         * Counts consecutive finalized days under goal ending at the most recent finalized day.
         * Incomplete days and missing calendar dates never count as wins.
         */
        fun computeGoalStreak(stats: List<DailyStat>): Int {
            val finalized = stats.filter { it.isFinalized }
            if (finalized.isEmpty()) return 0
            val byDate = finalized.associateBy { it.date }
            val sortedDates = byDate.keys.mapNotNull { TimeFormatters.localDateFromKey(it) }.sortedDescending()
            val latest = sortedDates.firstOrNull() ?: return 0

            var streak = 0
            var cursor = latest
            while (true) {
                val stat = byDate[cursor.format(dateFormatter)] ?: break
                if (!stat.goalMet) break
                streak++
                cursor = cursor.minusDays(1)
            }
            return streak
        }

        /**
         * Computes non-shaming streak & consistency stats from finalized days only.
         * Missing dates and incomplete days never count as wins.
         */
        fun computeConsistencySummary(
            stats: List<DailyStat>,
            today: LocalDate = LocalDate.now()
        ): ConsistencySummary {
            val finalized = stats.filter { it.isFinalized }
            if (finalized.isEmpty()) return ConsistencySummary()
            val streak = computeGoalStreak(finalized)
            val weekFields = WeekFields.ISO

            val byIsoWeek = mutableMapOf<Pair<Int, Int>, Int>()
            var monthCount = 0

            finalized.forEach { stat ->
                if (!stat.goalMet) return@forEach
                val date = TimeFormatters.localDateFromKey(stat.date) ?: return@forEach
                val weekKey = date.get(weekFields.weekBasedYear()) to date.get(weekFields.weekOfWeekBasedYear())
                byIsoWeek[weekKey] = (byIsoWeek[weekKey] ?: 0) + 1
                if (date.year == today.year && date.monthValue == today.monthValue) {
                    monthCount++
                }
            }

            val bestWeek = (byIsoWeek.values.maxOrNull() ?: 0).coerceAtMost(7)
            return ConsistencySummary(
                streakDays = streak,
                bestWeekDays = bestWeek,
                daysUnderGoalThisMonth = monthCount
            )
        }
    }
}
