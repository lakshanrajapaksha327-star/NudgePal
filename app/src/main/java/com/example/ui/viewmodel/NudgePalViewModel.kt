package com.example.ui.viewmodel

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.ai.AiStreamEvent
import com.example.data.ai.CompanionAiClient
import com.example.data.local.AppLimitEntity
import com.example.data.local.AppUsageEntity
import com.example.data.local.DailyStatEntity
import com.example.data.local.NudgeLogEntity
import com.example.data.local.ReflectionEntryEntity
import com.example.data.local.ReminderEntity
import com.example.data.repository.NudgePalRepository
import com.example.data.repository.SaveReminderResult
import com.example.data.repository.UsageSyncState
import com.example.domain.engine.CompanionEngine
import com.example.domain.engine.ProgressCalculator
import com.example.domain.engine.TaperPlanner
import com.example.domain.model.AiCompanionState
import com.example.domain.model.AppCategory
import com.example.domain.model.AppUsageOverview
import com.example.domain.model.CompanionMessage
import com.example.domain.model.CompanionMood
import com.example.domain.model.CompanionPersonality
import com.example.domain.model.HourlyUsagePoint
import com.example.domain.model.NudgeIntensity
import com.example.domain.model.NudgeResponse
import com.example.domain.model.ProgressReport
import com.example.domain.model.TaperAdaptationResult
import com.example.domain.model.TaperPace
import com.example.domain.model.ThemePreference
import com.example.domain.model.UserPreferences
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class NudgePalUiState(
    val isLoading: Boolean = true,
    val hasUsageAccess: Boolean = false,
    val syncState: UsageSyncState = UsageSyncState.Idle,
    val preferences: UserPreferences = UserPreferences(),
    val apps: List<AppUsageOverview> = emptyList(),
    val reminders: List<ReminderEntity> = emptyList(),
    val dailyStatsHistory: List<DailyStatEntity> = emptyList(),
    val nudgeLogs: List<NudgeLogEntity> = emptyList(),
    val reflections: List<ReflectionEntryEntity> = emptyList(),
    val hourlyBreakdown: List<HourlyUsagePoint> = emptyList(),
    val conversation: List<CompanionMessage> = emptyList(),
    val currentReflectionIndex: Int = 0,
    val aiState: AiCompanionState = AiCompanionState.Idle
) {
    val todayStat: DailyStatEntity?
        get() = dailyStatsHistory.maxByOrNull { it.date }

    val totalForegroundUsageMillis: Long
        get() = todayStat?.totalAppUsageMillis ?: apps.sumOf { it.usageDurationMillis }

    val totalMinutesToday: Int
        get() = (totalForegroundUsageMillis / 60_000L).toInt()

    val deviceInteractiveMinutesToday: Int
        get() = ((todayStat?.deviceInteractiveMillis ?: 0L) / 60_000L).toInt()

    val totalOpensToday: Int
        get() = apps.sumOf { it.launchCount }

    val topFiveApps: List<AppUsageOverview>
        get() = apps.sortedByDescending { it.usageDurationMillis }.take(5)

    val nextUpcomingReminder: ReminderEntity?
        get() = reminders.firstOrNull { it.isEnabled && !it.isCompletedToday }

    val completedCareTasks: Int
        get() = reminders.count { it.isCompletedToday }

    val totalActiveCareTasks: Int
        get() = reminders.count { it.isEnabled }

    val daysUnderGoalThisWeek: Int
        get() = dailyStatsHistory.take(7).count { it.goalAchieved }

    val weeklyAverageMinutes: Int
        get() {
            val recent = dailyStatsHistory.take(7)
            if (recent.isEmpty()) return 0
            return (recent.sumOf { it.totalAppUsageMillis } / recent.size / 60_000L).toInt()
        }

    val progressReport: ProgressReport
        get() = ProgressCalculator.buildReport(
            allStats = dailyStatsHistory,
            baselineMinutes = preferences.baselineDailyMinutes
        )

    val taperAdaptation: TaperAdaptationResult
        get() = TaperPlanner.evaluateWeeklyAdaptation(
            recentDays = dailyStatsHistory,
            currentGoalMinutes = preferences.dailyGoalMinutes,
            finalTargetMinutes = preferences.targetUsageMinutes,
            pace = preferences.taperPace,
            taperPaused = preferences.taperPaused,
            maintainMode = preferences.maintainMode
        )

    val activeMood: CompanionMood
        get() {
            if (preferences.coachingPausedToday) return CompanionMood.SLEEPY
            val ratio = totalMinutesToday.toFloat() / preferences.dailyGoalMinutes.coerceAtLeast(1)
            return if (!hasUsageAccess) preferences.mood
            else CompanionEngine.moodForProgress(ratio, false)
        }
}

class NudgePalViewModel(
    private val repository: NudgePalRepository,
    private val aiClient: CompanionAiClient? = null
) : ViewModel() {

    private val conversationState = MutableStateFlow(
        listOf(
            CompanionMessage(
                id = "welcome_1",
                fromCompanion = true,
                text = "Hey there! Your usage logs, reminders, and reflections stay on your phone by default."
            ),
            CompanionMessage(
                id = "welcome_2",
                fromCompanion = true,
                text = "How are you feeling about your phone habits today? Pick a quick prompt below or share a thought.",
                tag = "Check-in"
            )
        )
    )

    private val reflectionIndexState = MutableStateFlow(0)
    private val aiStateFlow = MutableStateFlow<AiCompanionState>(AiCompanionState.Idle)
    private var aiRequestJob: Job? = null
    private var lastAiPrompt: String? = null

    init {
        viewModelScope.launch {
            repository.ensureDefaults()
            repository.refreshRealUsageAndEvaluateNudges()
        }
    }

    private val primaryDataFlow = combine(
        repository.preferencesFlow,
        repository.todayAppUsageFlow,
        repository.appLimitsFlow,
        repository.remindersFlow,
        repository.recentDailyStatsFlow
    ) { prefs, todayUsage, limits, reminders, stats ->
        PrimaryData(prefs, todayUsage, limits, reminders, stats)
    }

    private val allHistoryFlow = combine(
        repository.allRecentUsageFlow,
        repository.nudgeLogsFlow,
        repository.reflectionsFlow,
        repository.hourlyBreakdownFlow
    ) { allUsage, logs, reflections, hourly ->
        SecondaryData(allUsage, logs, reflections, hourly)
    }

    private val statusFlow = combine(
        repository.hasUsageAccessFlow,
        repository.syncStateFlow,
        conversationState,
        reflectionIndexState,
        aiStateFlow
    ) { access, sync, convo, refIdx, aiState ->
        StatusData(access, sync, convo, refIdx, aiState)
    }

    val uiState: StateFlow<NudgePalUiState> = combine(
        primaryDataFlow,
        allHistoryFlow,
        statusFlow
    ) { primary, secondary, status ->
        val limitsByPkg = primary.limits.associateBy { it.packageName }
        val historyByPkg = secondary.allUsage.groupBy { it.packageName }

        val mergedApps = buildMergedAppList(
            todayUsage = primary.todayUsage,
            limitsByPkg = limitsByPkg,
            historyByPkg = historyByPkg
        )

        NudgePalUiState(
            isLoading = false,
            hasUsageAccess = status.hasUsageAccess,
            syncState = status.syncState,
            preferences = primary.prefs,
            apps = mergedApps,
            reminders = primary.reminders,
            dailyStatsHistory = primary.stats,
            nudgeLogs = secondary.logs,
            reflections = secondary.reflections,
            hourlyBreakdown = secondary.hourly,
            conversation = status.convo,
            currentReflectionIndex = status.refIdx,
            aiState = status.aiState
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = NudgePalUiState(hasUsageAccess = repository.hasUsageAccessFlow.value)
    )

    private fun buildMergedAppList(
        todayUsage: List<AppUsageEntity>,
        limitsByPkg: Map<String, AppLimitEntity>,
        historyByPkg: Map<String, List<AppUsageEntity>>
    ): List<AppUsageOverview> {
        val defaultLimitMillis = 60L * 60_000L
        val allPackages = (todayUsage.map { it.packageName } + limitsByPkg.keys).toSet()
        val usageByPkg = todayUsage.associateBy { it.packageName }

        return allPackages.map { pkg ->
            val usage = usageByPkg[pkg]
            val limit = limitsByPkg[pkg]
            val appName = usage?.appName ?: limit?.appName ?: pkg.substringAfterLast('.')
            val weekly = (historyByPkg[pkg].orEmpty())
                .sortedBy { it.date }
                .takeLast(7)
                .map { (it.usageDurationMillis / 60_000L).toInt() }

            AppUsageOverview(
                packageName = pkg,
                appName = appName,
                usageDurationMillis = usage?.usageDurationMillis ?: 0L,
                launchCount = usage?.launchCount ?: 0,
                dailyLimitMillis = limit?.dailyLimitMillis ?: defaultLimitMillis,
                currentGoalMillis = limit?.currentGoalMillis ?: defaultLimitMillis,
                taperEnabled = limit?.taperEnabled ?: false,
                monitoringEnabled = limit?.monitoringEnabled ?: false,
                curiousPauseEnabled = limit?.curiousPauseEnabled ?: false,
                weeklyMinutes = weekly,
                category = inferCategory(pkg, appName),
                accentHex = accentForPackage(pkg)
            )
        }.sortedByDescending { it.usageDurationMillis }
    }

    private fun inferCategory(pkg: String, name: String): AppCategory {
        val s = "$pkg $name".lowercase()
        return when {
            listOf("instagram", "tiktok", "facebook", "snapchat", "twitter", "reddit", "threads", "social").any { s.contains(it) } ->
                AppCategory.SOCIAL
            listOf("youtube", "netflix", "twitch", "video", "disney", "plex", "hulu").any { s.contains(it) } ->
                AppCategory.VIDEO
            listOf("whatsapp", "telegram", "messenger", "signal", "chat", "message", "sms").any { s.contains(it) } ->
                AppCategory.MESSAGING
            listOf("news", "medium", "kindle", "pocket", "reader", "brief").any { s.contains(it) } ->
                AppCategory.NEWS
            listOf("docs", "sheets", "calendar", "notion", "slack", "mail", "gmail", "note", "work").any { s.contains(it) } ->
                AppCategory.PRODUCTIVITY
            listOf("calm", "headspace", "medit", "health", "fitness", "sleep").any { s.contains(it) } ->
                AppCategory.WELLNESS
            else -> AppCategory.OTHER
        }
    }

    private fun accentForPackage(pkg: String): Long {
        val palette = listOf(
            0xFF2A8C82,
            0xFF52719B,
            0xFFDC7654,
            0xFF4F9D8C,
            0xFF7B8FA8,
            0xFFC89B54
        )
        return palette[(pkg.hashCode() and 0x7FFFFFFF) % palette.size]
    }

    fun usageAccessSettingsIntent(): Intent = repository.usageAccessSettingsIntent()
    fun hasNotificationPermission(): Boolean = repository.hasNotificationPermission()
    fun canScheduleExactAlarms(): Boolean = repository.canScheduleExactAlarms()
    fun exactAlarmSettingsIntent(): Intent = repository.exactAlarmSettingsIntent()

    fun refreshUsageOnResumeOrManual() {
        viewModelScope.launch {
            repository.refreshRealUsageAndEvaluateNudges()
        }
    }

    fun updateAppLimit(packageName: String, appName: String, minutes: Int) {
        viewModelScope.launch {
            repository.setAppLimit(packageName, appName, minutes, monitoringEnabled = true)
        }
    }

    fun toggleAppMonitoring(packageName: String, appName: String, enabled: Boolean) {
        viewModelScope.launch { repository.toggleAppMonitoring(packageName, appName, enabled) }
    }

    fun toggleAppCuriousPause(packageName: String, appName: String, enabled: Boolean) {
        viewModelScope.launch { repository.toggleAppCuriousPause(packageName, appName, enabled) }
    }

    fun saveReminder(reminder: ReminderEntity, onResult: (SaveReminderResult) -> Unit) {
        viewModelScope.launch {
            val result = repository.saveReminder(reminder)
            onResult(result)
        }
    }

    fun deleteReminder(reminder: ReminderEntity) {
        viewModelScope.launch { repository.deleteReminder(reminder) }
    }

    fun toggleReminderEnabled(reminder: ReminderEntity, enabled: Boolean) {
        viewModelScope.launch { repository.toggleReminderEnabled(reminder, enabled) }
    }

    fun toggleReminderDone(reminder: ReminderEntity) {
        val nowLabel = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date())
        viewModelScope.launch {
            repository.markReminderDone(reminder, !reminder.isCompletedToday, nowLabel)
        }
    }

    fun snoozeReminder(reminder: ReminderEntity, minutes: Int? = null) {
        val snooze = minutes ?: uiState.value.preferences.snoozeDurationMinutes
        viewModelScope.launch { repository.snoozeReminder(reminder, snooze) }
    }

    fun logManualPauseResponse(response: NudgeResponse) {
        viewModelScope.launch {
            repository.logManualNudgeResponse("manual_preview", 3, response, "PAUSE_PREVIEW")
        }
    }

    fun sendCompanionPrompt(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val prefs = uiState.value.preferences
        val stamp = System.currentTimeMillis()
        val priorHistory = conversationState.value

        conversationState.update { current ->
            current + CompanionMessage("u_$stamp", false, clean)
        }

        if (!prefs.aiCompanionEnabled || aiClient == null) {
            appendOfflineCompanionReply(clean, prefs)
            return
        }

        lastAiPrompt = clean
        aiRequestJob?.cancel()
        val optionalContext = if (prefs.aiShareGoalContext) {
            "Daily screen-time goal: ${prefs.dailyGoalMinutes} min. Stated why: ${prefs.statedWhy}"
        } else {
            null
        }

        aiRequestJob = viewModelScope.launch {
            aiClient.streamReply(
                userMessage = clean,
                history = priorHistory,
                personality = prefs.personality,
                optionalGoalContext = optionalContext
            ).collect { event ->
                when (event) {
                    AiStreamEvent.Loading -> {
                        aiStateFlow.value = AiCompanionState.Loading
                    }
                    is AiStreamEvent.Chunk -> {
                        aiStateFlow.value = AiCompanionState.Streaming(
                            text = event.accumulatedText,
                            usedFallback = event.usedFallback
                        )
                    }
                    is AiStreamEvent.Completed -> {
                        val tag = if (event.usedFallback) {
                            "${prefs.personality.displayName} · Gemini Lite"
                        } else {
                            "${prefs.personality.displayName} · Gemini"
                        }
                        conversationState.update { current ->
                            current + CompanionMessage("ai_${System.currentTimeMillis()}", true, event.fullText, tag = tag)
                        }
                        aiStateFlow.value = AiCompanionState.Success(
                            text = event.fullText,
                            usedFallback = event.usedFallback
                        )
                    }
                    AiStreamEvent.Offline -> {
                        val fallback = CompanionEngine.quickReplyResponse(clean, prefs.statedWhy, prefs.personality)
                        aiStateFlow.value = AiCompanionState.Offline(fallbackText = fallback)
                    }
                    is AiStreamEvent.Error -> {
                        aiStateFlow.value = AiCompanionState.Error(message = event.message, canRetry = true)
                    }
                }
            }
        }
    }

    fun retryLastAiPrompt() {
        val prompt = lastAiPrompt ?: return
        val prefs = uiState.value.preferences
        val client = aiClient ?: return
        if (!prefs.aiCompanionEnabled) return

        aiRequestJob?.cancel()
        val historyWithoutRetry = conversationState.value
        val optionalContext = if (prefs.aiShareGoalContext) {
            "Daily screen-time goal: ${prefs.dailyGoalMinutes} min. Stated why: ${prefs.statedWhy}"
        } else {
            null
        }

        aiRequestJob = viewModelScope.launch {
            client.streamReply(
                userMessage = prompt,
                history = historyWithoutRetry.dropLastWhile { !it.fromCompanion && it.text == prompt },
                personality = prefs.personality,
                optionalGoalContext = optionalContext
            ).collect { event ->
                when (event) {
                    AiStreamEvent.Loading -> aiStateFlow.value = AiCompanionState.Loading
                    is AiStreamEvent.Chunk -> aiStateFlow.value = AiCompanionState.Streaming(event.accumulatedText, event.usedFallback)
                    is AiStreamEvent.Completed -> {
                        val tag = if (event.usedFallback) {
                            "${prefs.personality.displayName} · Gemini Lite"
                        } else {
                            "${prefs.personality.displayName} · Gemini"
                        }
                        conversationState.update { current ->
                            current + CompanionMessage("ai_${System.currentTimeMillis()}", true, event.fullText, tag = tag)
                        }
                        aiStateFlow.value = AiCompanionState.Success(event.fullText, event.usedFallback)
                    }
                    AiStreamEvent.Offline -> {
                        val fallback = CompanionEngine.quickReplyResponse(prompt, prefs.statedWhy, prefs.personality)
                        aiStateFlow.value = AiCompanionState.Offline(fallback)
                    }
                    is AiStreamEvent.Error -> aiStateFlow.value = AiCompanionState.Error(event.message, true)
                }
            }
        }
    }

    fun useOfflineFallbackForLastPrompt() {
        val prefs = uiState.value.preferences
        val prompt = lastAiPrompt
            ?: conversationState.value.lastOrNull { !it.fromCompanion }?.text
            ?: return
        aiRequestJob?.cancel()
        appendOfflineCompanionReply(prompt, prefs)
        aiStateFlow.value = AiCompanionState.Idle
    }

    fun dismissAiStatus() {
        if (aiStateFlow.value !is AiCompanionState.Loading && aiStateFlow.value !is AiCompanionState.Streaming) {
            aiStateFlow.value = AiCompanionState.Idle
        }
    }

    private fun appendOfflineCompanionReply(prompt: String, prefs: UserPreferences) {
        val reply = CompanionEngine.quickReplyResponse(prompt, prefs.statedWhy, prefs.personality)
        val stamp = System.currentTimeMillis()
        conversationState.update { current ->
            current + CompanionMessage("c_${stamp + 1}", true, reply, tag = "${prefs.personality.displayName} · Offline")
        }
    }

    fun cycleReflectionQuestion() {
        val total = CompanionEngine.reflectionQuestions().size
        reflectionIndexState.update { (it + 1) % total }
    }

    fun saveReflection(prompt: String, answer: String) {
        val dateLabel = SimpleDateFormat("MMM d", Locale.getDefault()).format(Date())
        viewModelScope.launch { repository.saveReflection(prompt, answer, dateLabel) }
    }

    fun deleteReflection(id: Long) {
        viewModelScope.launch { repository.deleteReflection(id) }
    }

    fun updateUserName(name: String) = viewModelScope.launch { repository.updateUserName(name) }
    fun updateDailyGoal(minutes: Int) = viewModelScope.launch { repository.updateDailyGoal(minutes) }
    fun updateTargetUsage(minutes: Int) = viewModelScope.launch { repository.updateTargetUsage(minutes) }
    fun toggleTaperPaused(paused: Boolean) = viewModelScope.launch { repository.updateTaperPaused(paused) }
    fun toggleMaintainMode(maintain: Boolean) = viewModelScope.launch { repository.updateMaintainMode(maintain) }
    fun updateStatedWhy(why: String) = viewModelScope.launch { repository.updateStatedWhy(why) }
    fun updateTheme(theme: ThemePreference) = viewModelScope.launch { repository.updateTheme(theme) }
    fun updatePersonality(p: CompanionPersonality) = viewModelScope.launch { repository.updatePersonality(p) }
    fun updateMood(m: CompanionMood) = viewModelScope.launch { repository.updateMood(m) }
    fun updateTaperPace(pace: TaperPace) = viewModelScope.launch { repository.updateTaperPace(pace) }
    fun updateNudgeIntensity(i: NudgeIntensity) = viewModelScope.launch { repository.updateNudgeIntensity(i) }
    fun updateWarningPercent(percent: Int) = viewModelScope.launch { repository.updateWarningPercent(percent) }
    fun updateLongSessionMinutes(mins: Int) = viewModelScope.launch { repository.updateLongSessionMinutes(mins) }
    fun updateSnoozeDuration(mins: Int) = viewModelScope.launch { repository.updateSnoozeDurationMinutes(mins) }
    fun updateMaxNudgesPerHour(count: Int) = viewModelScope.launch { repository.updateMaxNudgesPerHour(count) }
    fun updateMaxNudgesPerDay(count: Int) = viewModelScope.launch { repository.updateMaxNudgesPerDay(count) }
    fun toggleCoachingPaused(paused: Boolean) = viewModelScope.launch { repository.updateCoachingPaused(paused) }
    fun toggleNotifications(enabled: Boolean) = viewModelScope.launch { repository.updateNotificationsEnabled(enabled) }
    fun toggleMedicationPriority(enabled: Boolean) = viewModelScope.launch { repository.updateMedicationPriority(enabled) }
    fun toggleQuietHours(enabled: Boolean) = viewModelScope.launch { repository.updateQuietHours(enabled) }
    fun toggleFloatingBubble(enabled: Boolean) = viewModelScope.launch { repository.updateFloatingBubbleEnabled(enabled) }
    fun toggleLocalOnlyPrivacy(enabled: Boolean) = viewModelScope.launch { repository.updateLocalOnlyPrivacy(enabled) }
    fun toggleSessionMonitor(enabled: Boolean) = viewModelScope.launch { repository.updateSessionMonitorEnabled(enabled) }
    fun toggleAiCompanion(enabled: Boolean) = viewModelScope.launch {
        repository.updateAiCompanionEnabled(enabled)
        if (!enabled) {
            aiRequestJob?.cancel()
            aiStateFlow.value = AiCompanionState.Idle
        }
    }
    fun toggleAiShareGoalContext(share: Boolean) = viewModelScope.launch { repository.updateAiShareGoalContext(share) }
    fun markOnboardingCompleted() = viewModelScope.launch { repository.updateOnboardingCompleted(true) }
    fun toggleExperiment(id: String) = viewModelScope.launch { repository.toggleExperiment(id) }
    fun deleteAllLocalData() = viewModelScope.launch {
        aiRequestJob?.cancel()
        aiStateFlow.value = AiCompanionState.Idle
        repository.deleteAllLocalData()
    }

    private data class PrimaryData(
        val prefs: UserPreferences,
        val todayUsage: List<AppUsageEntity>,
        val limits: List<AppLimitEntity>,
        val reminders: List<ReminderEntity>,
        val stats: List<DailyStatEntity>
    )

    private data class SecondaryData(
        val allUsage: List<AppUsageEntity>,
        val logs: List<NudgeLogEntity>,
        val reflections: List<ReflectionEntryEntity>,
        val hourly: List<HourlyUsagePoint>
    )

    private data class StatusData(
        val hasUsageAccess: Boolean,
        val syncState: UsageSyncState,
        val convo: List<CompanionMessage>,
        val refIdx: Int,
        val aiState: AiCompanionState
    )

    companion object {
        fun factory(
            repository: NudgePalRepository,
            aiClient: CompanionAiClient? = null
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    if (modelClass.isAssignableFrom(NudgePalViewModel::class.java)) {
                        return NudgePalViewModel(repository, aiClient) as T
                    }
                    throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
                }
            }
    }
}
