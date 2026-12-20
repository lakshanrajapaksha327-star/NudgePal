package com.example.di

import android.content.Context
import com.example.data.ai.CompanionAiClient
import com.example.data.ai.GeminiCompanionService
import com.example.data.local.NudgePalDatabase
import com.example.data.local.UserPreferencesDataStore
import com.example.data.repository.NudgePalRepository
import com.example.platform.AndroidUsageTracker
import com.example.platform.NudgeNotificationHelper
import com.example.platform.ReminderScheduler
import com.example.platform.UsageTracker

interface AppContainer {
    val repository: NudgePalRepository
    val aiClient: CompanionAiClient
}

class DefaultAppContainer(context: Context) : AppContainer {
    private val appContext = context.applicationContext
    private val database: NudgePalDatabase by lazy { NudgePalDatabase.getInstance(appContext) }
    private val prefsStore: UserPreferencesDataStore by lazy { UserPreferencesDataStore(appContext) }
    private val usageTracker: UsageTracker by lazy { AndroidUsageTracker(appContext) }
    private val notificationHelper: NudgeNotificationHelper by lazy { NudgeNotificationHelper(appContext) }
    private val reminderScheduler: ReminderScheduler by lazy { ReminderScheduler(appContext) }

    override val aiClient: CompanionAiClient by lazy {
        GeminiCompanionService(appContext)
    }

    override val repository: NudgePalRepository by lazy {
        NudgePalRepository(
            appUsageDao = database.appUsageDao(),
            dailyStatDao = database.dailyStatDao(),
            appLimitDao = database.appLimitDao(),
            reminderDao = database.reminderDao(),
            nudgeLogDao = database.nudgeLogDao(),
            goalProfileDao = database.goalProfileDao(),
            taperProgressDao = database.taperProgressDao(),
            companionSettingsDao = database.companionSettingsDao(),
            reflectionDao = database.reflectionDao(),
            prefsStore = prefsStore,
            usageTracker = usageTracker,
            notificationHelper = notificationHelper,
            reminderScheduler = reminderScheduler
        )
    }
}
