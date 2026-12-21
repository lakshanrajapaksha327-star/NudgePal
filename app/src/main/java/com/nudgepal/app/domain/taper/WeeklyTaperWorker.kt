package com.nudgepal.app.domain.taper

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.R
import com.nudgepal.app.NudgePalApplication
import com.nudgepal.app.util.NotificationHelper
import com.nudgepal.app.util.TimeFormatters
import kotlinx.coroutines.flow.first
import java.time.DayOfWeek
import java.time.Duration
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

/**
 * Weekly Sunday evening (19:00) worker that computes the next taper goal proposal
 * and posts ONE friendly weekly check-in notification using the user's "why".
 */
class WeeklyTaperWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? NudgePalApplication ?: return Result.success()
        val container = app.appContainer
        val settings = container.preferencesStore.settingsFlow.first()
        if (!settings.onboardingDone) return Result.success()
        val stats = container.dailyStatRepository.getRecentStats(60)
        val todayKey = TimeFormatters.todayDateKey()

        // Only send one weekly report per day key.
        if (settings.lastWeeklyReportDate == todayKey) return Result.success()

        val evaluation = TaperPlanner.evaluate(
            stats = stats,
            fallbackBaselineMinutes = settings.baselineDailyMinutes,
            currentGoalMinutes = settings.dailyGoalMinutes,
            targetMinutes = settings.taperTargetMinutes,
            pace = settings.taperPace,
            taperPaused = settings.taperPaused
        )

        val savedText = TimeFormatters.formatDurationMinutes(evaluation.savedMinutesThisMonth)
        val proposedText = TimeFormatters.formatDurationMinutes(evaluation.proposedNextGoalMinutes)
        val summary = applicationContext.getString(R.string.weekly_report_body, savedText, proposedText)

        if (settings.smartAutoTaper && evaluation.proposedNextGoalMinutes != settings.dailyGoalMinutes) {
            container.preferencesStore.setPendingWeeklyProposal(
                goalMin = evaluation.proposedNextGoalMinutes,
                summary = summary,
                reportDate = todayKey
            )
        }

        val whySnippet = settings.whyText.ifBlank { "" }
        val bodyWithWhy = if (whySnippet.isNotBlank()) {
            "$summary For \"$whySnippet\"."
        } else {
            summary
        }
        container.notificationHelper.showWeeklyReportNotification(bodyWithWhy)

        return Result.success()
    }

    companion object {
        const val UNIQUE_WORK_NAME = "nudgepal_weekly_taper_report"

        fun schedule(context: Context) {
            // Safe in Robolectric where WorkManager may not be initialized.
            val wm = runCatching { WorkManager.getInstance(context.applicationContext) }.getOrNull() ?: return
            val initialDelay = computeDelayUntilNextSundayEvening()
            val request = PeriodicWorkRequestBuilder<WeeklyTaperWorker>(7, TimeUnit.DAYS)
                .setInitialDelay(initialDelay.toMillis(), TimeUnit.MILLISECONDS)
                .build()
            wm.enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }

        fun cancelAll(context: Context) {
            val wm = runCatching { WorkManager.getInstance(context.applicationContext) }.getOrNull() ?: return
            wm.cancelUniqueWork(UNIQUE_WORK_NAME)
        }

        private fun computeDelayUntilNextSundayEvening(): Duration {
            val now = ZonedDateTime.now()
            var next = now.withHour(19).withMinute(0).withSecond(0).withNano(0)
            while (next.dayOfWeek != DayOfWeek.SUNDAY || !next.isAfter(now)) {
                next = next.plusDays(1)
            }
            return Duration.between(now, next)
        }
    }
}
