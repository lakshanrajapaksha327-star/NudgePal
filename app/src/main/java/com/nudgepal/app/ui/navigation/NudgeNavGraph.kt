package com.nudgepal.app.ui.navigation

import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.nudgepal.app.AppContainer
import com.nudgepal.app.data.datastore.UserSettings
import com.nudgepal.app.service.BubbleService
import com.nudgepal.app.service.MonitorService
import com.nudgepal.app.ui.components.FloatingNavBar
import com.nudgepal.app.ui.components.NudgeBackground
import com.nudgepal.app.ui.components.NudgeDestination
import com.nudgepal.app.ui.screens.home.HomeScreen
import com.nudgepal.app.ui.screens.home.HomeViewModel
import com.nudgepal.app.ui.screens.onboarding.OnboardingScreen
import com.nudgepal.app.ui.screens.onboarding.OnboardingViewModel
import com.nudgepal.app.ui.screens.permission.OverlayPermissionScreen
import com.nudgepal.app.ui.screens.permission.UsagePermissionScreen
import com.nudgepal.app.ui.screens.permission.openOverlayPermissionSettings
import com.nudgepal.app.ui.screens.plan.PlanScreen
import com.nudgepal.app.ui.screens.plan.PlanViewModel
import com.nudgepal.app.ui.screens.profile.ProfileScreen
import com.nudgepal.app.ui.screens.profile.ProfileViewModel
import com.nudgepal.app.ui.screens.rhythm.RhythmScreen
import com.nudgepal.app.ui.screens.rhythm.RhythmViewModel
import com.nudgepal.app.ui.screens.trust.AboutDataScreen
import com.nudgepal.app.ui.screens.trust.BatteryHelpScreen
import com.nudgepal.app.util.DataExporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

private object Routes {
    const val ONBOARDING = "onboarding"
    const val USAGE_PERMISSION = "usage_permission"
    const val OVERLAY_PERMISSION = "overlay_permission"
    const val ABOUT_DATA = "about_data"
    const val BATTERY_HELP = "battery_help"
}

@Composable
fun NudgePalRoot(
    appContainer: AppContainer,
    resumeTickFlow: StateFlow<Long>,
    openTabFlow: StateFlow<String?>,
    onOpenTabConsumed: () -> Unit
) {
    val settingsNullable by appContainer.preferencesStore.settingsFlow
        .collectAsStateWithLifecycle(initialValue = null)

    val loadedSettings = settingsNullable
    if (loadedSettings == null) {
        NudgeBackground {}
        return
    }

    NudgePalNavHost(
        appContainer = appContainer,
        initialSettings = loadedSettings,
        resumeTickFlow = resumeTickFlow,
        openTabFlow = openTabFlow,
        onOpenTabConsumed = onOpenTabConsumed
    )
}

@Composable
private fun NudgePalNavHost(
    appContainer: AppContainer,
    initialSettings: UserSettings,
    resumeTickFlow: StateFlow<Long>,
    openTabFlow: StateFlow<String?>,
    onOpenTabConsumed: () -> Unit
) {
    val navController = rememberNavController()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val resumeTick by resumeTickFlow.collectAsStateWithLifecycle()
    val openTab by openTabFlow.collectAsStateWithLifecycle()

    var hasUsageAccess by remember { mutableStateOf(appContainer.usageRepository.hasUsageAccess()) }
    var hasNotifPerm by remember { mutableStateOf(appContainer.notificationHelper.hasNotificationPermission()) }
    var hasExactAlarm by remember { mutableStateOf(appContainer.reminderScheduler.canScheduleExactAlarms()) }
    var hasOverlayPerm by remember { mutableStateOf(Settings.canDrawOverlays(context)) }

    val startDestination = if (initialSettings.onboardingDone) {
        NudgeDestination.HOME.route
    } else {
        Routes.ONBOARDING
    }

    val homeViewModel: HomeViewModel = viewModel(
        factory = HomeViewModel.factory(
            preferencesStore = appContainer.preferencesStore,
            usageRepository = appContainer.usageRepository,
            dailyStatRepository = appContainer.dailyStatRepository,
            pauseLogRepository = appContainer.pauseLogRepository,
            reminderRepository = appContainer.reminderRepository,
            appLimitRepository = appContainer.appLimitRepository,
            runtimeState = appContainer.nudgeRuntimeState
        )
    )
    val planViewModel: PlanViewModel = viewModel(
        factory = PlanViewModel.factory(
            preferencesStore = appContainer.preferencesStore,
            appLimitRepository = appContainer.appLimitRepository,
            dailyStatRepository = appContainer.dailyStatRepository,
            usageRepository = appContainer.usageRepository
        )
    )
    val rhythmViewModel: RhythmViewModel = viewModel(
        factory = RhythmViewModel.factory(
            reminderRepository = appContainer.reminderRepository,
            reminderScheduler = appContainer.reminderScheduler
        )
    )
    val profileViewModel: ProfileViewModel = viewModel(
        factory = ProfileViewModel.factory(appContainer.preferencesStore)
    )

    fun refreshPermissions() {
        hasUsageAccess = appContainer.usageRepository.hasUsageAccess()
        hasNotifPerm = appContainer.notificationHelper.hasNotificationPermission()
        hasExactAlarm = appContainer.reminderScheduler.canScheduleExactAlarms()
        hasOverlayPerm = Settings.canDrawOverlays(context)
        rhythmViewModel.refreshExactAlarmState()
    }

    LaunchedEffect(openTab) {
        val target = when (openTab) {
            "plan" -> NudgeDestination.PLAN.route
            "rhythm" -> NudgeDestination.RHYTHM.route
            "profile" -> NudgeDestination.PROFILE.route
            "home" -> NudgeDestination.HOME.route
            else -> null
        }
        if (target != null && initialSettings.onboardingDone) {
            navController.navigate(target) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
            onOpenTabConsumed()
        }
    }

    LaunchedEffect(resumeTick) {
        if (resumeTick > 0L) {
            refreshPermissions()
            homeViewModel.refreshUsage(forceRefresh = true, showIndicator = false)
            val currentRoute = navController.currentBackStackEntry?.destination?.route
            if (currentRoute == Routes.USAGE_PERMISSION && hasUsageAccess) {
                navController.navigate(NudgeDestination.HOME.route) {
                    popUpTo(Routes.USAGE_PERMISSION) { inclusive = true }
                    launchSingleTop = true
                }
            }
            if (currentRoute == Routes.OVERLAY_PERMISSION && hasOverlayPerm) {
                navController.popBackStack()
            }
        }
    }

    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                delay(60_000L)
                homeViewModel.refreshUsage(forceRefresh = true, showIndicator = false)
            }
        }
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: startDestination
    val mainTabRoutes = NudgeDestination.entries.map { it.route }.toSet()
    val showBottomBar = currentRoute in mainTabRoutes

    fun openUsageAccessSettings() {
        runCatching {
            context.startActivity(appContainer.usageRepository.usageAccessSettingsIntent())
        }.onFailure {
            Toast.makeText(
                context,
                context.getString(R.string.permission_usage_settings_missing),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    fun openExactAlarmSettings() {
        runCatching {
            context.startActivity(appContainer.reminderScheduler.exactAlarmSettingsIntent())
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = startDestination
        ) {
            composable(Routes.ONBOARDING) {
                val onboardingViewModel: OnboardingViewModel = viewModel(
                    factory = OnboardingViewModel.factory(appContainer.preferencesStore)
                )
                val onboardingState by onboardingViewModel.uiState.collectAsStateWithLifecycle()

                OnboardingScreen(
                    state = onboardingState,
                    onSelectWhyChoice = onboardingViewModel::selectWhyChoice,
                    onUpdateWhyText = onboardingViewModel::updateWhyText,
                    onSelectPersonality = onboardingViewModel::selectPersonality,
                    onUpdateNickname = onboardingViewModel::updateNickname,
                    onSelectIntensity = onboardingViewModel::selectIntensity,
                    onUpdateQuietStart = onboardingViewModel::updateQuietStart,
                    onUpdateQuietEnd = onboardingViewModel::updateQuietEnd,
                    onBack = { onboardingViewModel.goBack() },
                    onNext = { onboardingViewModel.goNext() },
                    onFinish = {
                        onboardingViewModel.completeOnboarding {
                            val next = if (appContainer.usageRepository.hasUsageAccess()) {
                                NudgeDestination.HOME.route
                            } else {
                                Routes.USAGE_PERMISSION
                            }
                            navController.navigate(next) {
                                popUpTo(Routes.ONBOARDING) { inclusive = true }
                                launchSingleTop = true
                            }
                        }
                    }
                )
            }

            composable(Routes.USAGE_PERMISSION) {
                UsagePermissionScreen(
                    onOpenSettings = ::openUsageAccessSettings,
                    onSkipForNow = {
                        navController.navigate(NudgeDestination.HOME.route) {
                            popUpTo(Routes.USAGE_PERMISSION) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                )
            }

            composable(Routes.OVERLAY_PERMISSION) {
                OverlayPermissionScreen(
                    onOpenSettings = { openOverlayPermissionSettings(context) },
                    onSkip = { navController.popBackStack() }
                )
            }

            composable(Routes.ABOUT_DATA) {
                AboutDataScreen(
                    onBack = { navController.popBackStack() },
                    onExportJson = {
                        val json = DataExporter.exportJson(appContainer)
                        DataExporter.shareJson(
                            context = context,
                            json = json,
                            subject = context.getString(R.string.about_export_subject)
                        )
                    },
                    onDeleteAllData = {
                        runCatching { MonitorService.stop(context) }
                        runCatching { BubbleService.stop(context) }
                        com.nudgepal.app.domain.usage.DailyStatWorker.cancelAll(context)
                        com.nudgepal.app.domain.taper.WeeklyTaperWorker.cancelAll(context)
                        val allReminders = appContainer.reminderRepository.getAll()
                        allReminders.forEach { appContainer.reminderScheduler.cancel(it.id) }
                        withContext(Dispatchers.IO) {
                            appContainer.database.clearAllTables()
                        }
                        appContainer.nudgeRuntimeState.clearAll()
                        appContainer.preferencesStore.clearAllData()
                        navController.navigate(Routes.ONBOARDING) {
                            popUpTo(0) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                )
            }

            composable(Routes.BATTERY_HELP) {
                BatteryHelpScreen(onBack = { navController.popBackStack() })
            }

            composable(NudgeDestination.HOME.route) {
                val homeState by homeViewModel.uiState.collectAsStateWithLifecycle()
                HomeScreen(
                    state = homeState,
                    onRefresh = { homeViewModel.refreshUsage(forceRefresh = true, showIndicator = true) },
                    onGrantUsageAccess = { navController.navigate(Routes.USAGE_PERMISSION) },
                    onRestartMonitor = {
                        val started = MonitorService.start(context)
                        if (started) {
                            homeViewModel.markMonitorRestarted()
                        } else if (!appContainer.usageRepository.hasUsageAccess()) {
                            navController.navigate(Routes.USAGE_PERMISSION)
                        } else {
                            Toast.makeText(
                                context,
                                context.getString(R.string.plan_monitoring_start_failed),
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    },
                    onOpenBatteryHelp = { navController.navigate(Routes.BATTERY_HELP) },
                    onDismissGentleHelp = homeViewModel::dismissGentleHelp
                )
            }

            composable(NudgeDestination.PLAN.route) {
                val planState by planViewModel.uiState.collectAsStateWithLifecycle()
                PlanScreen(
                    state = planState,
                    hasUsageAccess = hasUsageAccess,
                    hasNotificationPermission = hasNotifPerm,
                    onLoadInstalledApps = planViewModel::loadInstalledApps,
                    onSetDailyGoal = planViewModel::setDailyGoalMinutes,
                    onSetMonitoringEnabled = planViewModel::setMonitoringEnabled,
                    onSetPauseNudgesToday = planViewModel::setPauseNudgesToday,
                    onUpsertAppLimit = { pkg, name, min -> planViewModel.upsertAppLimit(pkg, name, min) },
                    onToggleAppPause = planViewModel::toggleAppPause,
                    onToggleAppTaper = planViewModel::toggleAppTaper,
                    onDeleteAppLimit = planViewModel::deleteAppLimit,
                    onSetTaperPace = planViewModel::setTaperPace,
                    onSetTaperTargetMinutes = planViewModel::setTaperTargetMinutes,
                    onSetSmartAutoTaper = planViewModel::setSmartAutoTaper,
                    onSetWeekendLooser = planViewModel::setWeekendLooser,
                    onSetTaperPaused = planViewModel::setTaperPaused,
                    onSetRecoveryMode = planViewModel::setRecoveryMode,
                    onAcceptProposal = planViewModel::acceptWeeklyProposal,
                    onDismissProposal = planViewModel::dismissWeeklyProposal,
                    onOpenUsagePermission = { navController.navigate(Routes.USAGE_PERMISSION) },
                    onOpenOverlayPermission = { navController.navigate(Routes.OVERLAY_PERMISSION) },
                    onSeedDebug = {
                        planViewModel.seedDebugThreeWeeks {
                            Toast.makeText(
                                context,
                                context.getString(R.string.plan_debug_seed_done),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                )
            }

            composable(NudgeDestination.RHYTHM.route) {
                val rhythmState by rhythmViewModel.uiState.collectAsStateWithLifecycle()
                RhythmScreen(
                    state = rhythmState,
                    onSelectFilter = rhythmViewModel::setFilter,
                    onSaveReminder = rhythmViewModel::saveReminder,
                    onMarkCompleted = rhythmViewModel::markCompletedToday,
                    onToggleEnabled = rhythmViewModel::toggleEnabled,
                    onDeleteReminder = rhythmViewModel::deleteReminder,
                    onUndoDelete = rhythmViewModel::undoDelete,
                    onOpenExactAlarmSettings = ::openExactAlarmSettings
                )
            }

            composable(NudgeDestination.PROFILE.route) {
                val profileState by profileViewModel.uiState.collectAsStateWithLifecycle()
                ProfileScreen(
                    state = profileState,
                    hasUsageAccess = hasUsageAccess,
                    hasNotificationPermission = hasNotifPerm,
                    hasExactAlarmPermission = hasExactAlarm,
                    hasOverlayPermission = hasOverlayPerm,
                    onSetPersonality = profileViewModel::setPersonality,
                    onSetIntensity = profileViewModel::setIntensity,
                    onSetNudgeCaps = profileViewModel::setNudgeCaps,
                    onSetQuietHours = profileViewModel::setQuietHours,
                    onSetPauseNudgesToday = profileViewModel::setPauseNudgesToday,
                    onSetMonitoringEnabled = profileViewModel::setMonitoringEnabled,
                    onSetBubbleEnabled = profileViewModel::setBubbleEnabled,
                    onSetNickname = profileViewModel::setNickname,
                    onOpenUsagePermission = { navController.navigate(Routes.USAGE_PERMISSION) },
                    onOpenOverlayPermission = { navController.navigate(Routes.OVERLAY_PERMISSION) },
                    onOpenExactAlarmSettings = ::openExactAlarmSettings,
                    onOpenAboutData = { navController.navigate(Routes.ABOUT_DATA) },
                    onOpenBatteryHelp = { navController.navigate(Routes.BATTERY_HELP) },
                    onPermissionStateChanged = ::refreshPermissions
                )
            }
        }

        if (showBottomBar) {
            FloatingNavBar(
                currentRoute = currentRoute,
                onNavigate = { destination ->
                    navController.navigate(destination.route) {
                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }
}
