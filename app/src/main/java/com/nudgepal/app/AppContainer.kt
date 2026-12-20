package com.nudgepal.app

import android.content.Context
import com.nudgepal.app.data.datastore.UserPreferencesStore
import com.nudgepal.app.data.db.NudgePalDatabase
import com.nudgepal.app.data.repository.AppLimitRepository
import com.nudgepal.app.data.repository.DailyStatRepository
import com.nudgepal.app.data.repository.NudgeLogRepository
import com.nudgepal.app.data.repository.PauseLogRepository
import com.nudgepal.app.data.repository.ReminderRepository
import com.nudgepal.app.domain.nudge.NudgeRuntimeState
import com.nudgepal.app.domain.reminder.ReminderScheduler
import com.nudgepal.app.domain.usage.UsageRepository
import com.nudgepal.app.util.NotificationHelper

/**
 * Simple manual dependency container (no Hilt/Dagger) initialized in NudgePalApplication.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val preferencesStore: UserPreferencesStore by lazy {
        UserPreferencesStore(appContext)
    }

    val database: NudgePalDatabase by lazy {
        NudgePalDatabase.getInstance(appContext)
    }

    val dailyStatRepository: DailyStatRepository by lazy {
        DailyStatRepository(database.dailyStatDao())
    }

    val appLimitRepository: AppLimitRepository by lazy {
        AppLimitRepository(database.appLimitDao())
    }

    val nudgeLogRepository: NudgeLogRepository by lazy {
        NudgeLogRepository(database.nudgeLogDao())
    }

    val reminderRepository: ReminderRepository by lazy {
        ReminderRepository(database.reminderDao())
    }

    val pauseLogRepository: PauseLogRepository by lazy {
        PauseLogRepository(database.pauseLogDao())
    }

    val usageRepository: UsageRepository by lazy {
        UsageRepository(appContext)
    }

    val notificationHelper: NotificationHelper by lazy {
        NotificationHelper(appContext)
    }

    val reminderScheduler: ReminderScheduler by lazy {
        ReminderScheduler(appContext)
    }

    val nudgeRuntimeState: NudgeRuntimeState by lazy {
        NudgeRuntimeState(appContext)
    }
}
