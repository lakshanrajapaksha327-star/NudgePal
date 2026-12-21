package com.nudgepal.app.ui.screens.plan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nudgepal.app.data.datastore.UserPreferencesStore
import com.nudgepal.app.data.datastore.UserSettings
import com.nudgepal.app.data.entity.AppLimit
import com.nudgepal.app.data.entity.DailyStat
import com.nudgepal.app.data.repository.AppLimitRepository
import com.nudgepal.app.data.repository.DailyStatRepository
import com.nudgepal.app.domain.companion.NudgeIntensity
import com.nudgepal.app.domain.companion.TaperPace
import com.nudgepal.app.domain.taper.TaperEvaluation
import com.nudgepal.app.domain.taper.TaperPlanner
import com.nudgepal.app.domain.usage.UsageRepository
import com.nudgepal.app.util.TimeFormatters
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PlanUiState(
    val settings: UserSettings = UserSettings(),
    val appLimits: List<AppLimit> = emptyList(),
    val installedApps: List<UsageRepository.InstalledAppInfo> = emptyList(),
    val taperEvaluation: TaperEvaluation = TaperPlanner.evaluate(
        stats = emptyList(),
        fallbackBaselineMinutes = UserSettings.DEFAULT_BASELINE_MINUTES,
        currentGoalMinutes = UserSettings.DEFAULT_DAILY_GOAL_MINUTES,
        targetMinutes = UserSettings.DEFAULT_TARGET_MINUTES,
        pace = TaperPace.STEADY,
        taperPaused = false
    ),
    val isLoadingApps: Boolean = false
) {
    val isNudgesPausedToday: Boolean
        get() = settings.nudgesPausedDate == TimeFormatters.todayDateKey()
}

class PlanViewModel(
    private val preferencesStore: UserPreferencesStore,
    private val appLimitRepository: AppLimitRepository,
    private val dailyStatRepository: DailyStatRepository,
    private val usageRepository: UsageRepository
) : ViewModel() {

    private val installedApps = MutableStateFlow<List<UsageRepository.InstalledAppInfo>>(emptyList())
    private val loadingApps = MutableStateFlow(false)

    val uiState: StateFlow<PlanUiState> = combine(
        preferencesStore.settingsFlow,
        appLimitRepository.observeAll(),
        dailyStatRepository.observeRecentStats(60),
        installedApps,
        loadingApps
    ) { settings: UserSettings, limits: List<AppLimit>, stats: List<DailyStat>, apps, loading ->
        val evaluation = TaperPlanner.evaluate(
            stats = stats,
            fallbackBaselineMinutes = settings.baselineDailyMinutes,
            currentGoalMinutes = settings.dailyGoalMinutes,
            targetMinutes = settings.taperTargetMinutes,
            pace = settings.taperPace,
            taperPaused = settings.taperPaused
        )
        PlanUiState(
            settings = settings,
            appLimits = limits,
            installedApps = apps,
            taperEvaluation = evaluation,
            isLoadingApps = loading
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = PlanUiState()
    )

    fun loadInstalledApps() {
        if (installedApps.value.isNotEmpty() || loadingApps.value) return
        viewModelScope.launch {
            loadingApps.value = true
            try {
                installedApps.value = usageRepository.getInstalledLaunchableApps()
            } finally {
                loadingApps.value = false
            }
        }
    }

    fun setDailyGoalMinutes(minutes: Int) {
        viewModelScope.launch { preferencesStore.setDailyGoalMinutes(minutes) }
    }

    fun setMonitoringEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setMonitoringEnabled(enabled) }
    }

    fun setPauseNudgesToday(paused: Boolean) {
        viewModelScope.launch {
            preferencesStore.setNudgesPausedDate(if (paused) TimeFormatters.todayDateKey() else "")
        }
    }

    fun upsertAppLimit(
        packageName: String,
        appName: String,
        dailyLimitMin: Int,
        taperEnabled: Boolean = true,
        pauseEnabled: Boolean = true
    ) {
        val safe = dailyLimitMin.coerceIn(5, 360)
        viewModelScope.launch {
            appLimitRepository.upsert(
                AppLimit(
                    packageName = packageName,
                    appName = appName,
                    dailyLimitMin = safe,
                    currentGoalMin = safe,
                    taperEnabled = taperEnabled,
                    pauseEnabled = pauseEnabled
                )
            )
        }
    }

    fun toggleAppPause(limit: AppLimit, enabled: Boolean) {
        viewModelScope.launch {
            appLimitRepository.upsert(limit.copy(pauseEnabled = enabled))
        }
    }

    fun toggleAppTaper(limit: AppLimit, enabled: Boolean) {
        viewModelScope.launch {
            appLimitRepository.upsert(limit.copy(taperEnabled = enabled))
        }
    }

    fun deleteAppLimit(packageName: String) {
        viewModelScope.launch {
            appLimitRepository.deleteByPackage(packageName)
        }
    }

    fun setTaperPace(pace: TaperPace) {
        viewModelScope.launch { preferencesStore.setTaperPace(pace) }
    }

    fun setTaperTargetMinutes(minutes: Int) {
        viewModelScope.launch { preferencesStore.setTaperTargetMinutes(minutes) }
    }

    fun setSmartAutoTaper(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setSmartAutoTaper(enabled) }
    }

    fun setWeekendLooser(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setWeekendLooser(enabled) }
    }

    fun setTaperPaused(paused: Boolean) {
        viewModelScope.launch { preferencesStore.setTaperPaused(paused) }
    }

    fun setRecoveryMode(mode: NudgeIntensity) {
        viewModelScope.launch { preferencesStore.setRecoveryMode(mode) }
    }

    fun acceptWeeklyProposal() {
        viewModelScope.launch { preferencesStore.acceptPendingWeeklyProposal() }
    }

    fun dismissWeeklyProposal() {
        viewModelScope.launch { preferencesStore.dismissPendingWeeklyProposal() }
    }

    fun seedDebugThreeWeeks(onDone: () -> Unit) {
        viewModelScope.launch {
            dailyStatRepository.seedDebugThreeWeeks()
            preferencesStore.setBaselineDailyMinutes(275)
            preferencesStore.setDailyGoalMinutes(225)
            preferencesStore.setTaperTargetMinutes(120)
            onDone()
        }
    }

    companion object {
        fun factory(
            preferencesStore: UserPreferencesStore,
            appLimitRepository: AppLimitRepository,
            dailyStatRepository: DailyStatRepository,
            usageRepository: UsageRepository
        ): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return PlanViewModel(
                        preferencesStore,
                        appLimitRepository,
                        dailyStatRepository,
                        usageRepository
                    ) as T
                }
            }
        }
    }
}
