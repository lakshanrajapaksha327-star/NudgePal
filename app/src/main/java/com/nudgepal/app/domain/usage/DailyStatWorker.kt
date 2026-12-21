package com.nudgepal.app.domain.usage

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.nudgepal.app.NudgePalApplication
import com.nudgepal.app.domain.taper.TaperPlanner
import com.nudgepal.app.util.TimeFormatters
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.util.concurrent.TimeUnit

class DailyStatWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? NudgePalApplication ?: return Result.success()
        val container = app.appContainer
        val settings = container.preferencesStore.settingsFlow.first()
        if (!settings.onboardingDone) return Result.success()

        val today = LocalDate.now()
        val yesterday = today.minusDays(1)
        val yesterdayKey = TimeFormatters.dateKey(yesterday)
        val existingYesterday = container.dailyStatRepository.getRecentStats(7)
            .firstOrNull { it.date == yesterdayKey }
        if (existingYesterday == null || !existingYesterday.isFinalized) {
            val yResult = container.usageRepository.getUsageForDate(yesterday, isFinalized = true)
            if (yResult is UsageLoadResult.Success) {
                val yGoal = TaperPlanner.effectiveGoalForDate(
                    baseGoalMinutes = settings.dailyGoalMinutes,
                    date = yesterday,
                    weekendLooser = settings.weekendLooser
                )
                container.dailyStatRepository.saveDailyStat(
                    container.usageRepository.toDailyStatEntity(
                        snapshot = yResult.snapshot,
                        dailyGoalMinutes = yGoal,
                        isFinalized = true
                    )
                )
            } else if (existingYesterday != null) {
                container.dailyStatRepository.saveDailyStat(existingYesterday.copy(isFinalized = true))
            }
        }

        return when (val result = container.usageRepository.getTodayUsage(forceRefresh = true)) {
            is UsageLoadResult.Success -> {
                val todayGoal = TaperPlanner.effectiveGoalForDate(
                    baseGoalMinutes = settings.dailyGoalMinutes,
                    date = today,
                    weekendLooser = settings.weekendLooser
                )
                val stat = container.usageRepository.toDailyStatEntity(
                    snapshot = result.snapshot,
                    dailyGoalMinutes = todayGoal,
                    isFinalized = false
                )
                container.dailyStatRepository.saveDailyStat(stat)
                Result.success()
            }
            UsageLoadResult.PermissionDenied, UsageLoadResult.NoDataYet -> Result.success()
            is UsageLoadResult.Error -> Result.retry()
        }
    }

    companion object {
        const val PERIODIC_WORK_NAME = "nudgepal_daily_stat_periodic"
        const val STARTUP_WORK_NAME = "nudgepal_daily_stat_startup"

        fun schedule(context: Context) {
            val wm = runCatching { WorkManager.getInstance(context) }.getOrNull() ?: return
            val periodic = PeriodicWorkRequestBuilder<DailyStatWorker>(6, TimeUnit.HOURS).build()
            wm.enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                periodic
            )
            val immediate = OneTimeWorkRequestBuilder<DailyStatWorker>().build()
            wm.enqueueUniqueWork(
                STARTUP_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                immediate
            )
        }

        fun cancelAll(context: Context) {
            val wm = runCatching { WorkManager.getInstance(context.applicationContext) }.getOrNull() ?: return
            wm.cancelUniqueWork(PERIODIC_WORK_NAME)
            wm.cancelUniqueWork(STARTUP_WORK_NAME)
        }
    }
}
