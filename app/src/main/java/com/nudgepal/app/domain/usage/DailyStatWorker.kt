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
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

class DailyStatWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? NudgePalApplication ?: return Result.success()
        val container = app.appContainer
        val settings = container.preferencesStore.settingsFlow.first()

        return when (val result = container.usageRepository.getTodayUsage(forceRefresh = true)) {
            is UsageLoadResult.Success -> {
                val stat = container.usageRepository.toDailyStatEntity(
                    snapshot = result.snapshot,
                    dailyGoalMinutes = settings.dailyGoalMinutes
                )
                container.dailyStatRepository.saveDailyStat(stat)
                Result.success()
            }
            UsageLoadResult.PermissionDenied, UsageLoadResult.NoDataYet -> Result.success()
            is UsageLoadResult.Error -> Result.retry()
        }
    }

    companion object {
        private const val PERIODIC_WORK_NAME = "nudgepal_daily_stat_periodic"
        private const val STARTUP_WORK_NAME = "nudgepal_daily_stat_startup"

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
    }
}
