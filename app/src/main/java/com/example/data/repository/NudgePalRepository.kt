package com.example.data.repository

import com.example.data.local.AppLimitDao
import com.example.data.local.AppLimitEntity
import com.example.data.local.AppUsageDao
import com.example.data.local.AppUsageEntity
import com.example.data.local.CompanionSettingsDao
import com.example.data.local.CompanionSettingsEntity
import com.example.data.local.DailyStatDao
import com.example.data.local.DailyStatEntity
import com.example.data.local.GoalProfileDao
import com.example.data.local.GoalProfileEntity
import com.example.data.local.NudgeLogDao
import com.example.data.local.NudgeLogEntity
import com.example.data.local.ReflectionDao
import com.example.data.local.ReflectionEntryEntity
import com.example.data.local.ReminderDao
import com.example.data.local.ReminderEntity
import com.example.data.local.TaperProgressDao
import com.example.data.local.TaperProgressEntity
import com.example.data.local.UserPreferencesDataStore
import com.example.domain.engine.NudgeEngine
import com.example.domain.engine.NudgeGovernor
import com.example.domain.model.CompanionMood
import com.example.domain.model.CompanionPersonality
import com.example.domain.model.HourlyUsagePoint
import com.example.domain.model.NudgeIntensity
import com.example.domain.model.NudgeResponse
import com.example.domain.model.TaperPace
import com.example.domain.model.ThemePreference
import com.example.domain.model.UserPreferences
import com.example.platform.NudgeNotificationHelper
import com.example.platform.ReminderScheduler
import com.example.platform.UsageSessionAggregator
import com.example.platform.UsageTracker
import com.example.platform.UsageTrackerResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.withContext

sealed interface SaveReminderResult {
    data object Saved : SaveReminderResult
    data object Duplicate : SaveReminderResult
    data object InvalidInput : SaveReminderResult
}

sealed interface UsageSyncState {
    data object Idle : UsageSyncState
    data object Syncing : UsageSyncState
    data object PermissionRequired : UsageSyncState
    data class Synced(val timestampMillis: Long, val appCount: Int, val nudgesSent: Int) : UsageSyncState
    data class Error(val message: String) : UsageSyncState
}

class NudgePalRepository(
    private val appUsageDao: AppUsageDao,
    private val dailyStatDao: DailyStatDao,
    private val appLimitDao: AppLimitDao,
    private val reminderDao: ReminderDao,
    private val nudgeLogDao: NudgeLogDao,
    private val goalProfileDao: GoalProfileDao,
    private val taperProgressDao: TaperProgressDao,
    private val companionSettingsDao: CompanionSettingsDao,
    private val reflectionDao: ReflectionDao,
    private val prefsStore: UserPreferencesDataStore,
    private val usageTracker: UsageTracker,
    private val notificationHelper: NudgeNotificationHelper,
    private val reminderScheduler: ReminderScheduler
) {
    private val _hourlyBreakdown = MutableStateFlow<List<HourlyUsagePoint>>(emptyList())
    val hourlyBreakdownFlow: StateFlow<List<HourlyUsagePoint>> = _hourlyBreakdown.asStateFlow()

    private val _syncState = MutableStateFlow<UsageSyncState>(UsageSyncState.Idle)
    val syncStateFlow: StateFlow<UsageSyncState> = _syncState.asStateFlow()

    private val _hasUsageAccess = MutableStateFlow(usageTracker.hasUsageAccess())
    val hasUsageAccessFlow: StateFlow<Boolean> = _hasUsageAccess.asStateFlow()

    val todayKey: String
        get() = UsageSessionAggregator.formatLocalDateKey(System.currentTimeMillis())

    private val currentDateKeyState = MutableStateFlow(todayKey)

    val preferencesFlow: Flow<UserPreferences> = prefsStore.preferencesFlow
    @OptIn(ExperimentalCoroutinesApi::class)
    val todayAppUsageFlow: Flow<List<AppUsageEntity>> = currentDateKeyState.flatMapLatest { dateKey ->
        appUsageDao.observeByDate(dateKey)
    }
    val allRecentUsageFlow: Flow<List<AppUsageEntity>> = appUsageDao.observeSince(dateKeyDaysAgo(30))
    val recentDailyStatsFlow: Flow<List<DailyStatEntity>> = dailyStatDao.observeRecent(30)
    val appLimitsFlow: Flow<List<AppLimitEntity>> = appLimitDao.observeAll()
    val remindersFlow: Flow<List<ReminderEntity>> = reminderDao.observeAll()
    val nudgeLogsFlow: Flow<List<NudgeLogEntity>> = nudgeLogDao.observeRecent(40)
    val goalProfileFlow: Flow<GoalProfileEntity?> = goalProfileDao.observe()
    val taperProgressFlow: Flow<List<TaperProgressEntity>> = taperProgressDao.observeRecent()
    val companionSettingsFlow: Flow<CompanionSettingsEntity?> = companionSettingsDao.observe()
    val reflectionsFlow: Flow<List<ReflectionEntryEntity>> = reflectionDao.observeAll()

    fun usageAccessSettingsIntent() = usageTracker.usageAccessSettingsIntent()
    fun hasNotificationPermission() = notificationHelper.hasNotificationPermission()
    fun canScheduleExactAlarms() = reminderScheduler.canScheduleExactAlarms()
    fun exactAlarmSettingsIntent() = reminderScheduler.exactAlarmSettingsIntent()

    suspend fun rescheduleAllReminders() {
        reminderScheduler.rescheduleAll(reminderDao.getAll())
    }

    suspend fun ensureDefaults() {
        val prefs = prefsStore.preferencesFlow.first()
        if (goalProfileDao.get() == null) {
            goalProfileDao.upsert(
                GoalProfileEntity(
                    id = 1,
                    personalReason = prefs.statedWhy,
                    dailyGoalMillis = prefs.dailyGoalMinutes * 60_000L,
                    reductionPace = prefs.taperPace.name,
                    baselineStartDate = todayKey,
                    targetUsageMillis = (prefs.dailyGoalMinutes * 0.8f).toLong() * 60_000L
                )
            )
        }
        if (companionSettingsDao.get() == null) {
            companionSettingsDao.upsert(
                CompanionSettingsEntity(
                    id = 1,
                    personality = prefs.personality.name,
                    notificationTone = "Supportive",
                    companionEnabled = !prefs.coachingPausedToday,
                    messageIntensity = prefs.nudgeIntensity.name
                )
            )
        }
        // Reset daily pause flag automatically if the local date rolled over
        if (prefs.coachingPausedToday && prefs.pausedDate.isNotEmpty() && prefs.pausedDate != todayKey) {
            prefsStore.updateCoachingPaused(false, "")
        }
    }

    /**
     * Refreshes real Android usage data on-device, saves daily + per-app snapshots in Room,
     * and evaluates Stage 4 limit thresholds through NudgeEngine & NudgeGovernor.
     */
    suspend fun refreshRealUsageAndEvaluateNudges(): UsageSyncState = withContext(Dispatchers.IO) {
        currentDateKeyState.value = todayKey
        val granted = usageTracker.hasUsageAccess()
        _hasUsageAccess.value = granted
        if (!granted) {
            val state = UsageSyncState.PermissionRequired
            _syncState.value = state
            return@withContext state
        }

        _syncState.value = UsageSyncState.Syncing
        val now = System.currentTimeMillis()
        when (val result = usageTracker.collectTodayUsage(now)) {
            UsageTrackerResult.PermissionRequired -> {
                _hasUsageAccess.value = false
                UsageSyncState.PermissionRequired.also { _syncState.value = it }
            }
            is UsageTrackerResult.Error -> {
                UsageSyncState.Error(result.message).also { _syncState.value = it }
            }
            is UsageTrackerResult.Success -> {
                val snap = result.snapshot
                val prefs = prefsStore.preferencesFlow.first()
                _hourlyBreakdown.value = snap.hourlyBreakdown

                // Replace today's snapshot atomically with latest real UsageEvents aggregation
                appUsageDao.deleteForDate(snap.dateKey)
                val entities = snap.apps.map { item ->
                    AppUsageEntity(
                        date = snap.dateKey,
                        packageName = item.packageName,
                        appName = item.appName,
                        usageDurationMillis = item.usageDurationMillis,
                        launchCount = item.launchCount
                    )
                }
                if (entities.isNotEmpty()) {
                    appUsageDao.upsertAll(entities)
                }

                val goalMillis = prefs.dailyGoalMinutes * 60_000L
                val achieved = snap.totalAppUsageMillis <= goalMillis
                dailyStatDao.upsert(
                    DailyStatEntity(
                        date = snap.dateKey,
                        totalAppUsageMillis = snap.totalAppUsageMillis,
                        deviceInteractiveMillis = snap.deviceInteractiveMillis,
                        dailyGoalMillis = goalMillis,
                        goalAchieved = achieved
                    )
                )

                // Track taper progress snapshot for today
                taperProgressDao.upsert(
                    TaperProgressEntity(
                        date = snap.dateKey,
                        previousGoal = prefs.baselineDailyMinutes * 60_000L,
                        currentGoal = goalMillis,
                        achievementStatus = if (achieved) "ACHIEVED" else "IN_PROGRESS"
                    )
                )

                // Evaluate Stage 4 nudges against user-configured app limits
                val limits = appLimitDao.getAll().associateBy { it.packageName }
                val dayStart = NudgeGovernor.localDayStartMillis(now)
                val todayLogs = nudgeLogDao.getSince(dayStart)
                val candidates = NudgeEngine.evaluateCandidates(
                    apps = snap.apps,
                    limitsByPackage = limits,
                    prefs = prefs,
                    todayLogs = todayLogs,
                    nowMillis = now
                )

                var sentCount = 0
                val mutableLogs = todayLogs.toMutableList()
                for (candidate in candidates) {
                    val decision = NudgeGovernor.evaluate(
                        prefs = prefs,
                        recentLogs = mutableLogs,
                        nowMillis = now,
                        proposedCategory = candidate.messageCategory,
                        todayDateKey = snap.dateKey
                    )
                    if (!decision.allowed) break

                    val logId = nudgeLogDao.insert(
                        NudgeLogEntity(
                            timestamp = now,
                            packageName = candidate.packageName,
                            nudgeLevel = candidate.level.code,
                            response = NudgeResponse.SENT.name,
                            messageCategory = candidate.messageCategory
                        )
                    )
                    val posted = notificationHelper.showCoachingNudge(candidate, logId)
                    if (posted) {
                        sentCount++
                        mutableLogs.add(
                            NudgeLogEntity(
                                id = logId,
                                timestamp = now,
                                packageName = candidate.packageName,
                                nudgeLevel = candidate.level.code,
                                response = NudgeResponse.SENT.name,
                                messageCategory = candidate.messageCategory
                            )
                        )
                    } else {
                        // Roll back log if notification permission is denied so it can retry once granted
                        nudgeLogDao.updateResponse(logId, "PERMISSION_SKIPPED")
                    }
                }

                UsageSyncState.Synced(
                    timestampMillis = snap.capturedAtMillis,
                    appCount = snap.apps.size,
                    nudgesSent = sentCount
                ).also { _syncState.value = it }
            }
        }
    }

    suspend fun setAppLimit(
        packageName: String,
        appName: String,
        dailyLimitMinutes: Int,
        monitoringEnabled: Boolean? = null,
        curiousPauseEnabled: Boolean? = null,
        taperEnabled: Boolean? = null
    ) {
        val clampedMillis = dailyLimitMinutes.coerceIn(10, 480) * 60_000L
        val existing = appLimitDao.getByPackage(packageName)
        appLimitDao.upsert(
            AppLimitEntity(
                id = existing?.id ?: 0,
                packageName = packageName,
                appName = appName,
                dailyLimitMillis = clampedMillis,
                currentGoalMillis = clampedMillis,
                taperEnabled = taperEnabled ?: existing?.taperEnabled ?: false,
                monitoringEnabled = monitoringEnabled ?: existing?.monitoringEnabled ?: true,
                curiousPauseEnabled = curiousPauseEnabled ?: existing?.curiousPauseEnabled ?: false
            )
        )
    }

    suspend fun toggleAppMonitoring(packageName: String, appName: String, enabled: Boolean) {
        val existing = appLimitDao.getByPackage(packageName)
        val defaultLimit = 60L * 60_000L
        appLimitDao.upsert(
            AppLimitEntity(
                id = existing?.id ?: 0,
                packageName = packageName,
                appName = appName,
                dailyLimitMillis = existing?.dailyLimitMillis ?: defaultLimit,
                currentGoalMillis = existing?.currentGoalMillis ?: defaultLimit,
                taperEnabled = existing?.taperEnabled ?: false,
                monitoringEnabled = enabled,
                curiousPauseEnabled = existing?.curiousPauseEnabled ?: false
            )
        )
    }

    suspend fun toggleAppCuriousPause(packageName: String, appName: String, enabled: Boolean) {
        val existing = appLimitDao.getByPackage(packageName)
        val defaultLimit = 60L * 60_000L
        appLimitDao.upsert(
            AppLimitEntity(
                id = existing?.id ?: 0,
                packageName = packageName,
                appName = appName,
                dailyLimitMillis = existing?.dailyLimitMillis ?: defaultLimit,
                currentGoalMillis = existing?.currentGoalMillis ?: defaultLimit,
                taperEnabled = existing?.taperEnabled ?: false,
                monitoringEnabled = existing?.monitoringEnabled ?: true,
                curiousPauseEnabled = enabled
            )
        )
    }

    suspend fun saveReminder(reminder: ReminderEntity): SaveReminderResult {
        val cleanTitle = reminder.title.trim()
        if (cleanTitle.isBlank()) return SaveReminderResult.InvalidInput
        val normalized = reminder.copy(
            title = cleanTitle,
            description = reminder.description.trim()
        )
        val saved = if (normalized.id == 0L) {
            val dup = reminderDao.findDuplicate(
                title = normalized.title,
                scheduledTime = normalized.scheduledTime,
                category = normalized.category
            )
            if (dup != null) return SaveReminderResult.Duplicate
            val newId = reminderDao.insert(normalized)
            normalized.copy(id = newId)
        } else {
            reminderDao.update(normalized)
            normalized
        }
        reminderScheduler.scheduleReminder(saved)
        return SaveReminderResult.Saved
    }

    suspend fun deleteReminder(reminder: ReminderEntity) {
        reminderScheduler.cancelReminder(reminder.id)
        reminderDao.delete(reminder)
    }

    suspend fun toggleReminderEnabled(reminder: ReminderEntity, enabled: Boolean) {
        val updated = reminder.copy(isEnabled = enabled)
        reminderDao.update(updated)
        if (enabled) {
            reminderScheduler.scheduleReminder(updated)
        } else {
            reminderScheduler.cancelReminder(updated.id)
        }
    }

    suspend fun markReminderDone(reminder: ReminderEntity, done: Boolean, timeLabel: String?) {
        val updated = reminder.copy(
            isCompletedToday = done,
            completedAtLabel = if (done) timeLabel else null,
            snoozeMinutes = if (done) 0 else reminder.snoozeMinutes
        )
        reminderDao.update(updated)
        if (done) {
            reminderScheduler.cancelReminder(updated.id)
            if (updated.repeatRuleEnum != com.example.domain.model.RepeatRule.ONCE && updated.isEnabled) {
                reminderScheduler.scheduleReminder(updated, System.currentTimeMillis() + 61_000L)
            }
        } else if (updated.isEnabled) {
            reminderScheduler.scheduleReminder(updated)
        }
    }

    suspend fun snoozeReminder(reminder: ReminderEntity, extraMinutes: Int) {
        val safeExtra = extraMinutes.coerceIn(1, 60)
        val updated = reminder.copy(
            snoozeMinutes = (reminder.snoozeMinutes + safeExtra).coerceAtMost(180),
            isCompletedToday = false,
            completedAtLabel = null
        )
        reminderDao.update(updated)
        reminderScheduler.scheduleSnooze(updated, safeExtra)
    }

    suspend fun logManualNudgeResponse(packageName: String, level: Int, response: NudgeResponse, category: String) {
        nudgeLogDao.insert(
            NudgeLogEntity(
                timestamp = System.currentTimeMillis(),
                packageName = packageName,
                nudgeLevel = level,
                response = response.name,
                messageCategory = category
            )
        )
    }

    suspend fun saveReflection(prompt: String, answer: String, dateLabel: String) {
        if (answer.isBlank()) return
        reflectionDao.insert(
            ReflectionEntryEntity(
                prompt = prompt,
                answer = answer.trim(),
                dateLabel = dateLabel
            )
        )
    }

    suspend fun deleteReflection(id: Long) = reflectionDao.deleteById(id)

    suspend fun updateUserName(name: String) = prefsStore.updateUserName(name)

    suspend fun updateDailyGoal(minutes: Int) {
        val safe = minutes.coerceIn(30, 720)
        prefsStore.updateDailyGoal(safe)
        val existing = goalProfileDao.get()
        goalProfileDao.upsert(
            (existing ?: GoalProfileEntity(
                id = 1,
                personalReason = "I want more calm focus and restful evenings.",
                dailyGoalMillis = safe * 60_000L,
                reductionPace = TaperPace.STEADY.name,
                baselineStartDate = todayKey,
                targetUsageMillis = safe * 60_000L
            )).copy(dailyGoalMillis = safe * 60_000L)
        )
    }

    suspend fun updateStatedWhy(why: String) {
        prefsStore.updateStatedWhy(why)
        val existing = goalProfileDao.get()
        if (existing != null) {
            goalProfileDao.upsert(existing.copy(personalReason = why.trim()))
        }
    }

    suspend fun updateTheme(theme: ThemePreference) = prefsStore.updateTheme(theme)

    suspend fun updatePersonality(personality: CompanionPersonality) {
        prefsStore.updatePersonality(personality)
        val existing = companionSettingsDao.get()
        companionSettingsDao.upsert(
            (existing ?: CompanionSettingsEntity(1, personality.name, "Supportive", true, NudgeIntensity.BALANCED.name))
                .copy(personality = personality.name)
        )
    }

    suspend fun updateMood(mood: CompanionMood) = prefsStore.updateMood(mood)

    suspend fun updateTaperPace(pace: TaperPace) {
        prefsStore.updateTaperPace(pace)
        val existing = goalProfileDao.get()
        if (existing != null) {
            goalProfileDao.upsert(existing.copy(reductionPace = pace.name))
        }
    }

    suspend fun updateNudgeIntensity(intensity: NudgeIntensity) {
        prefsStore.updateNudgeIntensity(intensity)
        val existing = companionSettingsDao.get()
        if (existing != null) {
            companionSettingsDao.upsert(existing.copy(messageIntensity = intensity.name))
        }
    }

    suspend fun updateWarningPercent(percent: Int) = prefsStore.updateWarningPercent(percent)
    suspend fun updateLongSessionMinutes(minutes: Int) = prefsStore.updateLongSessionMinutes(minutes)
    suspend fun updateSnoozeDurationMinutes(minutes: Int) = prefsStore.updateSnoozeDurationMinutes(minutes)
    suspend fun updateMaxNudgesPerHour(count: Int) = prefsStore.updateMaxNudgesPerHour(count)
    suspend fun updateMaxNudgesPerDay(count: Int) = prefsStore.updateMaxNudgesPerDay(count)

    suspend fun updateCoachingPaused(paused: Boolean) {
        prefsStore.updateCoachingPaused(paused, todayKey)
        val existing = companionSettingsDao.get()
        if (existing != null) {
            companionSettingsDao.upsert(existing.copy(companionEnabled = !paused))
        }
    }

    suspend fun updateNotificationsEnabled(enabled: Boolean) = prefsStore.updateNotificationsEnabled(enabled)
    suspend fun updateMedicationPriority(enabled: Boolean) = prefsStore.updateMedicationPriority(enabled)
    suspend fun updateQuietHours(enabled: Boolean, start: String? = null, end: String? = null) =
        prefsStore.updateQuietHours(enabled, start, end)
    suspend fun updateTargetUsage(minutes: Int) {
        val safe = minutes.coerceIn(30, 720)
        prefsStore.updateTargetUsage(safe)
        val existing = goalProfileDao.get()
        if (existing != null) {
            goalProfileDao.upsert(existing.copy(targetUsageMillis = safe * 60_000L))
        }
    }

    suspend fun updateTaperPaused(paused: Boolean) = prefsStore.updateTaperPaused(paused)
    suspend fun updateMaintainMode(maintain: Boolean) = prefsStore.updateMaintainMode(maintain)
    suspend fun updateFloatingBubbleEnabled(enabled: Boolean) = prefsStore.updateFloatingBubbleEnabled(enabled)
    suspend fun updateBubblePosition(edgeRight: Boolean, yFraction: Float) =
        prefsStore.updateBubblePosition(edgeRight, yFraction)
    suspend fun updateLocalOnlyPrivacy(enabled: Boolean) = prefsStore.updateLocalOnlyPrivacy(enabled)
    suspend fun updateOnboardingCompleted(completed: Boolean) = prefsStore.updateOnboardingCompleted(completed)
    suspend fun toggleExperiment(id: String) = prefsStore.toggleExperiment(id)
    suspend fun updateSessionMonitorEnabled(enabled: Boolean) = prefsStore.updateSessionMonitorEnabled(enabled)
    suspend fun updateAiCompanionEnabled(enabled: Boolean) = prefsStore.updateAiCompanionEnabled(enabled)
    suspend fun updateAiShareGoalContext(share: Boolean) = prefsStore.updateAiShareGoalContext(share)

    suspend fun deleteAllLocalData() {
        reminderDao.getAll().forEach { reminderScheduler.cancelReminder(it.id) }
        appUsageDao.clearAll()
        dailyStatDao.clearAll()
        appLimitDao.clearAll()
        reminderDao.clearAll()
        nudgeLogDao.clearAll()
        goalProfileDao.clearAll()
        taperProgressDao.clearAll()
        companionSettingsDao.clearAll()
        reflectionDao.clearAll()
        prefsStore.clearAll()
        _hourlyBreakdown.value = emptyList()
        ensureDefaults()
    }

    private fun dateKeyDaysAgo(days: Int): String {
        val millis = System.currentTimeMillis() - (days.toLong() * 24L * 60L * 60L * 1000L)
        return UsageSessionAggregator.formatLocalDateKey(millis)
    }
}
