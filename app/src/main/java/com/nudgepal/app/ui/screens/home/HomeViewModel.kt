package com.nudgepal.app.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nudgepal.app.data.datastore.UserPreferencesStore
import com.nudgepal.app.data.datastore.UserSettings
import com.nudgepal.app.data.entity.AppLimit
import com.nudgepal.app.data.repository.AppLimitRepository
import com.nudgepal.app.data.repository.ConsistencySummary
import com.nudgepal.app.data.repository.DailyStatRepository
import com.nudgepal.app.data.repository.PauseLogRepository
import com.nudgepal.app.data.repository.ReminderRepository
import com.nudgepal.app.domain.companion.CompanionBrain
import com.nudgepal.app.domain.companion.CompanionContext
import com.nudgepal.app.domain.companion.GentleHelpEvaluator
import com.nudgepal.app.domain.companion.MessageCategory
import com.nudgepal.app.domain.nudge.NudgeRuntimeState
import com.nudgepal.app.domain.usage.AppUsageItem
import com.nudgepal.app.domain.usage.TodayUsageSnapshot
import com.nudgepal.app.domain.usage.UsageLoadResult
import com.nudgepal.app.domain.usage.UsageRepository
import com.nudgepal.app.util.TimeFormatters
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface HomeUsageState {
    data object Loading : HomeUsageState
    data object PermissionRequired : HomeUsageState
    data object NoDataYet : HomeUsageState
    data class Loaded(val snapshot: TodayUsageSnapshot) : HomeUsageState
    data class Error(val message: String) : HomeUsageState
}

data class HomeUiState(
    val settings: UserSettings = UserSettings(),
    val usageState: HomeUsageState = HomeUsageState.Loading,
    val consistency: ConsistencySummary = ConsistencySummary(),
    val pausesToday: Int = 0,
    val completedTasksToday: Int = 0,
    val totalTasksToday: Int = 0,
    val limitsByPackage: Map<String, AppLimit> = emptyMap(),
    val companionGreeting: String = "",
    val isMonitorLikelyKilled: Boolean = false,
    val showGentleHelp: Boolean = false,
    val isRefreshing: Boolean = false
) {
    val streakDays: Int get() = consistency.streakDays
    val topThreeApps: List<AppUsageItem>
        get() = (usageState as? HomeUsageState.Loaded)?.snapshot?.apps?.take(3).orEmpty()
}

private data class HomeLiveCounts(
    val consistency: ConsistencySummary,
    val pausesToday: Int,
    val completedTasks: Int,
    val totalTasks: Int,
    val limitsByPkg: Map<String, AppLimit>,
    val showGentleHelp: Boolean
)

private data class HomeMetaState(
    val greeting: String,
    val monitorKilled: Boolean,
    val gentleHelpDismissed: Boolean,
    val refreshing: Boolean
)

class HomeViewModel(
    private val preferencesStore: UserPreferencesStore,
    private val usageRepository: UsageRepository,
    private val dailyStatRepository: DailyStatRepository,
    private val pauseLogRepository: PauseLogRepository,
    private val reminderRepository: ReminderRepository,
    private val appLimitRepository: AppLimitRepository,
    private val runtimeState: NudgeRuntimeState
) : ViewModel() {

    private val usageState = MutableStateFlow<HomeUsageState>(HomeUsageState.Loading)
    private val refreshingState = MutableStateFlow(false)
    private val greetingState = MutableStateFlow(runtimeState.getLastHomeGreetingText())
    private val monitorKilledState = MutableStateFlow(false)
    private val gentleHelpDismissedState = MutableStateFlow(false)
    private val todayKey = TimeFormatters.todayDateKey()

    private val liveCountsFlow = combine(
        dailyStatRepository.observeConsistencySummary(),
        pauseLogRepository.observeCountForDate(todayKey),
        reminderRepository.observeAll(),
        appLimitRepository.observeAll(),
        pauseLogRepository.observeRecent(50),
        dailyStatRepository.observeRecentStats(14)
    ) { values: Array<Any> ->
        @Suppress("UNCHECKED_CAST")
        val consistency = values[0] as ConsistencySummary
        val pauses = values[1] as Int
        @Suppress("UNCHECKED_CAST")
        val reminders = values[2] as List<com.nudgepal.app.data.entity.Reminder>
        @Suppress("UNCHECKED_CAST")
        val limits = values[3] as List<AppLimit>
        @Suppress("UNCHECKED_CAST")
        val recentPauses = values[4] as List<com.nudgepal.app.data.entity.PauseLog>
        @Suppress("UNCHECKED_CAST")
        val recentStats = values[5] as List<com.nudgepal.app.data.entity.DailyStat>

        val enabled = reminders.filter { it.enabled }
        val completed = enabled.count { it.lastCompletedDate == todayKey }
        val needsGentleHelp = GentleHelpEvaluator.shouldShowGentleHelp(recentPauses, recentStats)

        HomeLiveCounts(
            consistency = consistency,
            pausesToday = pauses,
            completedTasks = completed,
            totalTasks = enabled.size,
            limitsByPkg = limits.associateBy { it.packageName },
            showGentleHelp = needsGentleHelp
        )
    }

    private val metaFlow = combine(
        greetingState,
        monitorKilledState,
        gentleHelpDismissedState,
        refreshingState
    ) { greeting, killed, dismissed, refreshing ->
        HomeMetaState(greeting, killed, dismissed, refreshing)
    }

    val uiState: StateFlow<HomeUiState> = combine(
        preferencesStore.settingsFlow,
        usageState,
        liveCountsFlow,
        metaFlow
    ) { settings, usage, counts, meta ->
        HomeUiState(
            settings = settings,
            usageState = usage,
            consistency = counts.consistency,
            pausesToday = counts.pausesToday,
            completedTasksToday = counts.completedTasks,
            totalTasksToday = counts.totalTasks,
            limitsByPackage = counts.limitsByPkg,
            companionGreeting = meta.greeting,
            isMonitorLikelyKilled = meta.monitorKilled && settings.monitoringEnabled,
            showGentleHelp = counts.showGentleHelp && !meta.gentleHelpDismissed,
            isRefreshing = meta.refreshing
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState()
    )

    init {
        refreshUsage(forceRefresh = true, showIndicator = false)
        refreshCompanionCheckIn()
    }

    fun dismissGentleHelp() {
        gentleHelpDismissedState.value = true
    }

    fun checkMonitorHeartbeat() {
        viewModelScope.launch {
            val settings = preferencesStore.settingsFlow.first()
            val lastBeat = runtimeState.getLastMonitorHeartbeat()
            val now = System.currentTimeMillis()
            monitorKilledState.value = settings.monitoringEnabled &&
                lastBeat > 0L &&
                (now - lastBeat) > NudgeRuntimeState.MONITOR_STALE_MS
        }
    }

    fun markMonitorRestarted() {
        runtimeState.recordMonitorHeartbeat()
        monitorKilledState.value = false
    }

    private fun refreshCompanionCheckIn() {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val settings = preferencesStore.settingsFlow.first()
            if (CompanionBrain.shouldShowHomeGreeting(runtimeState.getLastHomeGreetingAt(), now)) {
                val recentIds = runtimeState.getRecentMessageIds()
                val streak = dailyStatRepository.observeStreakDays().first()
                val picked = CompanionBrain.pick(
                    category = MessageCategory.GREETING,
                    context = CompanionContext(
                        personality = settings.personality,
                        nickname = settings.nickname,
                        streakDays = streak,
                        whyText = settings.whyText,
                        nowMillis = now,
                        lastUsedIds = recentIds
                    )
                )
                runtimeState.saveRecentMessageIds(CompanionBrain.appendRecentId(recentIds, picked.id))
                runtimeState.saveHomeGreeting(picked.text, now)
                greetingState.value = picked.text
            } else {
                greetingState.value = runtimeState.getLastHomeGreetingText()
            }
            checkMonitorHeartbeat()
        }
    }

    fun refreshUsage(forceRefresh: Boolean = true, showIndicator: Boolean = false) {
        viewModelScope.launch {
            if (showIndicator) refreshingState.value = true
            try {
                checkMonitorHeartbeat()
                when (val result = usageRepository.getTodayUsage(forceRefresh = forceRefresh)) {
                    UsageLoadResult.PermissionDenied -> {
                        usageState.value = HomeUsageState.PermissionRequired
                    }
                    UsageLoadResult.NoDataYet -> {
                        usageState.value = HomeUsageState.NoDataYet
                    }
                    is UsageLoadResult.Success -> {
                        usageState.value = HomeUsageState.Loaded(result.snapshot)
                        val settings = preferencesStore.settingsFlow.first()
                        val effectiveGoal = com.nudgepal.app.domain.taper.TaperPlanner.effectiveGoalForDate(
                            baseGoalMinutes = settings.dailyGoalMinutes,
                            date = java.time.LocalDate.now(),
                            weekendLooser = settings.weekendLooser
                        )
                        val stat = usageRepository.toDailyStatEntity(
                            snapshot = result.snapshot,
                            dailyGoalMinutes = effectiveGoal,
                            isFinalized = false
                        )
                        dailyStatRepository.saveDailyStat(stat)
                    }
                    is UsageLoadResult.Error -> {
                        usageState.value = HomeUsageState.Error(result.message)
                    }
                }
            } finally {
                if (showIndicator) refreshingState.value = false
            }
        }
    }

    companion object {
        fun factory(
            preferencesStore: UserPreferencesStore,
            usageRepository: UsageRepository,
            dailyStatRepository: DailyStatRepository,
            pauseLogRepository: PauseLogRepository,
            reminderRepository: ReminderRepository,
            appLimitRepository: AppLimitRepository,
            runtimeState: NudgeRuntimeState
        ): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return HomeViewModel(
                        preferencesStore,
                        usageRepository,
                        dailyStatRepository,
                        pauseLogRepository,
                        reminderRepository,
                        appLimitRepository,
                        runtimeState
                    ) as T
                }
            }
        }
    }
}
