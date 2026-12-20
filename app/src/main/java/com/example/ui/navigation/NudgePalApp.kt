package com.example.ui.navigation

import android.net.Uri
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.compose.runtime.LaunchedEffect
import com.example.data.repository.SaveReminderResult
import com.example.domain.model.NudgeResponse
import com.example.platform.AndroidUsageTracker
import com.example.platform.AppSessionMonitorService
import com.example.platform.OverlayService
import com.example.ui.screens.AppDetailScreen
import com.example.ui.screens.AppsScreen
import com.example.ui.screens.CompanionScreen
import com.example.ui.screens.CuriousPausePreviewDialog
import com.example.ui.screens.InsightsScreen
import com.example.ui.screens.ScheduleScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TodayScreen
import com.example.ui.viewmodel.NudgePalViewModel
import kotlinx.coroutines.launch

object NudgeRoutes {
    const val TODAY = "today"
    const val APPS = "apps"
    const val APP_DETAIL = "app_detail/{packageName}"
    const val SCHEDULE = "schedule"
    const val INSIGHTS = "insights"
    const val COMPANION = "companion"
    const val SETTINGS = "settings"

    fun appDetail(packageName: String): String = "app_detail/${Uri.encode(packageName)}"
}

private data class TopLevelDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val topLevelDestinations = listOf(
    TopLevelDestination(NudgeRoutes.TODAY, "Today", Icons.Filled.Home, Icons.Outlined.Home, "nav_today"),
    TopLevelDestination(NudgeRoutes.APPS, "Apps", Icons.Filled.Apps, Icons.Outlined.Apps, "nav_apps"),
    TopLevelDestination(NudgeRoutes.SCHEDULE, "Schedule", Icons.Filled.CalendarMonth, Icons.Outlined.CalendarMonth, "nav_schedule"),
    TopLevelDestination(NudgeRoutes.INSIGHTS, "Insights", Icons.Filled.BarChart, Icons.Outlined.BarChart, "nav_insights"),
    TopLevelDestination(NudgeRoutes.SETTINGS, "Settings", Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings")
)

@Composable
fun NudgePalApp(
    viewModel: NudgePalViewModel,
    openRouteRequest: String? = null,
    onRouteRequestConsumed: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: NudgeRoutes.TODAY
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var showPausePreview by remember { mutableStateOf(false) }
    var canScheduleExactAlarms by remember { mutableStateOf(viewModel.canScheduleExactAlarms()) }
    var canDrawOverlays by remember { mutableStateOf(OverlayService.canDrawOverlays(context)) }

    val latestPrefs by rememberUpdatedState(state.preferences)

    // Re-check usage, exact alarms, and overlay permissions whenever returning from Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshUsageOnResumeOrManual()
                canScheduleExactAlarms = viewModel.canScheduleExactAlarms()
                canDrawOverlays = OverlayService.canDrawOverlays(context)
                val hasUsageNow = AndroidUsageTracker(context).hasUsageAccess()
                if (!canDrawOverlays && latestPrefs.floatingBubbleEnabled) {
                    OverlayService.stop(context)
                    viewModel.toggleFloatingBubble(false)
                }
                if (!hasUsageNow && latestPrefs.sessionMonitorEnabled) {
                    AppSessionMonitorService.stop(context)
                    viewModel.toggleSessionMonitor(false)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val showTopLevelChrome = currentRoute in topLevelDestinations.map { it.route }

    fun navigateTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    LaunchedEffect(openRouteRequest) {
        if (!openRouteRequest.isNullOrBlank()) {
            navigateTopLevel(openRouteRequest)
            onRouteRequestConsumed()
        }
    }

    fun showToast(message: String) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    fun openUsageAccessSettings() {
        runCatching {
            context.startActivity(viewModel.usageAccessSettingsIntent())
        }.onFailure {
            showToast("Open Android Settings → Usage Access to enable tracking.")
        }
    }

    fun openExactAlarmSettings() {
        runCatching {
            context.startActivity(viewModel.exactAlarmSettingsIntent())
        }.onFailure {
            showToast("Open Android Settings → Alarms & reminders to allow exact timing.")
        }
    }

    fun openOverlaySettings() {
        runCatching {
            context.startActivity(OverlayService.overlaySettingsIntent(context))
        }.onFailure {
            showToast("Open Android Settings → Display over other apps to enable the bubble.")
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 700.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (showTopLevelChrome && !useRail) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp
                    ) {
                        topLevelDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label, maxLines = 1) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                ),
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showTopLevelChrome && useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        topLevelDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = NudgeRoutes.TODAY,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(NudgeRoutes.TODAY) {
                        TodayScreen(
                            state = state,
                            onOpenCompanion = { navController.navigate(NudgeRoutes.COMPANION) },
                            onOpenApps = { navigateTopLevel(NudgeRoutes.APPS) },
                            onOpenAppDetail = { pkg -> navController.navigate(NudgeRoutes.appDetail(pkg)) },
                            onOpenSchedule = { navigateTopLevel(NudgeRoutes.SCHEDULE) },
                            onOpenInsights = { navigateTopLevel(NudgeRoutes.INSIGHTS) },
                            onOpenPausePreview = { showPausePreview = true },
                            onEnableUsageAccess = ::openUsageAccessSettings,
                            onRefreshUsage = {
                                viewModel.refreshUsageOnResumeOrManual()
                                showToast("Checking real device usage...")
                            },
                            onUpdateDailyGoal = { minutes ->
                                viewModel.updateDailyGoal(minutes)
                                showToast("Daily goal updated.")
                            },
                            onCompleteNextReminder = {
                                state.nextUpcomingReminder?.let {
                                    viewModel.toggleReminderDone(it)
                                    showToast("Marked \"${it.title}\" done.")
                                }
                            },
                            onTogglePauseCoaching = {
                                val next = !state.preferences.coachingPausedToday
                                viewModel.toggleCoachingPaused(next)
                                showToast(
                                    if (next) "Coaching paused for today."
                                    else "Coaching resumed."
                                )
                            }
                        )
                    }

                    composable(NudgeRoutes.APPS) {
                        AppsScreen(
                            state = state,
                            onOpenAppDetail = { pkg -> navController.navigate(NudgeRoutes.appDetail(pkg)) },
                            onEnableUsageAccess = ::openUsageAccessSettings,
                            onRefreshUsage = {
                                viewModel.refreshUsageOnResumeOrManual()
                                showToast("Refreshed usage stats.")
                            }
                        )
                    }

                    composable(
                        route = NudgeRoutes.APP_DETAIL,
                        arguments = listOf(navArgument("packageName") { type = NavType.StringType })
                    ) { entry ->
                        val pkg = entry.arguments?.getString("packageName").orEmpty()
                        val app = state.apps.firstOrNull { it.packageName == pkg }
                        if (app != null) {
                            AppDetailScreen(
                                app = app,
                                warningPercent = state.preferences.warningPercent,
                                onBack = { navController.popBackStack() },
                                onUpdateLimit = { mins ->
                                    viewModel.updateAppLimit(app.packageName, app.appName, mins)
                                    showToast("Saved ${app.appName} limit.")
                                },
                                onToggleMonitoring = { enabled ->
                                    viewModel.toggleAppMonitoring(app.packageName, app.appName, enabled)
                                },
                                onToggleCuriousPause = { enabled ->
                                    viewModel.toggleAppCuriousPause(app.packageName, app.appName, enabled)
                                },
                                onPreviewPause = { showPausePreview = true }
                            )
                        } else {
                            AppsScreen(
                                state = state,
                                onOpenAppDetail = { id -> navController.navigate(NudgeRoutes.appDetail(id)) },
                                onEnableUsageAccess = ::openUsageAccessSettings,
                                onRefreshUsage = { viewModel.refreshUsageOnResumeOrManual() }
                            )
                        }
                    }

                    composable(NudgeRoutes.SCHEDULE) {
                        ScheduleScreen(
                            state = state,
                            canScheduleExactAlarms = canScheduleExactAlarms,
                            onRequestExactAlarmAccess = ::openExactAlarmSettings,
                            onSaveReminder = { reminder ->
                                viewModel.saveReminder(reminder) { result ->
                                    when (result) {
                                        SaveReminderResult.Saved -> showToast("Reminder saved and scheduled.")
                                        SaveReminderResult.Duplicate -> showToast("A matching reminder already exists at that time.")
                                        SaveReminderResult.InvalidInput -> showToast("Please enter a reminder title.")
                                    }
                                }
                            },
                            onDeleteReminder = { reminder ->
                                viewModel.deleteReminder(reminder)
                                showToast("Reminder removed.")
                            },
                            onToggleDone = { reminder -> viewModel.toggleReminderDone(reminder) },
                            onSnooze = { reminder ->
                                viewModel.snoozeReminder(reminder)
                                showToast("Snoozed \"${reminder.title}\" by ${state.preferences.snoozeDurationMinutes} min.")
                            },
                            onToggleEnabled = { reminder, enabled ->
                                viewModel.toggleReminderEnabled(reminder, enabled)
                            }
                        )
                    }

                    composable(NudgeRoutes.INSIGHTS) {
                        InsightsScreen(
                            state = state,
                            onSelectTaperPace = { pace ->
                                viewModel.updateTaperPace(pace)
                                showToast("Taper pace set to ${pace.label}.")
                            },
                            onApplySuggestedGoal = { mins ->
                                viewModel.updateDailyGoal(mins)
                                showToast("Daily goal updated.")
                            },
                            onUpdateTargetUsage = { mins ->
                                viewModel.updateTargetUsage(mins)
                                showToast("Final target updated.")
                            },
                            onToggleTaperPaused = { paused ->
                                viewModel.toggleTaperPaused(paused)
                                showToast(if (paused) "Taper paused." else "Taper resumed.")
                            },
                            onToggleMaintainMode = { maintain ->
                                viewModel.toggleMaintainMode(maintain)
                                showToast(if (maintain) "Maintain mode on." else "Maintain mode off.")
                            },
                            onToggleExperiment = { expId -> viewModel.toggleExperiment(expId) },
                            onOpenAppDetail = { pkg -> navController.navigate(NudgeRoutes.appDetail(pkg)) },
                            onEnableUsageAccess = ::openUsageAccessSettings,
                            onRefreshUsage = { viewModel.refreshUsageOnResumeOrManual() }
                        )
                    }

                    composable(NudgeRoutes.COMPANION) {
                        CompanionScreen(
                            state = state,
                            onBack = { navController.popBackStack() },
                            onSelectPersonality = { p -> viewModel.updatePersonality(p) },
                            onSelectMood = { m -> viewModel.updateMood(m) },
                            onSendPrompt = { text -> viewModel.sendCompanionPrompt(text) },
                            onToggleAiCompanion = { enabled ->
                                viewModel.toggleAiCompanion(enabled)
                                showToast(
                                    if (enabled) "Optional AI Companion enabled."
                                    else "AI Companion off — using offline replies."
                                )
                            },
                            onToggleAiShareGoal = { share -> viewModel.toggleAiShareGoalContext(share) },
                            onRetryAi = { viewModel.retryLastAiPrompt() },
                            onUseOfflineFallback = { viewModel.useOfflineFallbackForLastPrompt() },
                            onCycleReflection = { viewModel.cycleReflectionQuestion() },
                            onSaveReflection = { prompt, answer ->
                                viewModel.saveReflection(prompt, answer)
                                showToast("Reflection saved on device.")
                            },
                            onDeleteReflection = { id -> viewModel.deleteReflection(id) },
                            onUpdateWhy = { why ->
                                viewModel.updateStatedWhy(why)
                                showToast("Your \"why\" is saved.")
                            },
                            onOpenPausePreview = { showPausePreview = true }
                        )
                    }

                    composable(NudgeRoutes.SETTINGS) {
                        SettingsScreen(
                            state = state,
                            hasNotificationPermission = viewModel.hasNotificationPermission(),
                            canScheduleExactAlarms = canScheduleExactAlarms,
                            canDrawOverlays = canDrawOverlays,
                            onEnableUsageAccess = ::openUsageAccessSettings,
                            onRequestExactAlarmAccess = ::openExactAlarmSettings,
                            onRequestOverlayAccess = ::openOverlaySettings,
                            onUpdateUserName = { name -> viewModel.updateUserName(name) },
                            onUpdateDailyGoal = { mins -> viewModel.updateDailyGoal(mins) },
                            onUpdateTheme = { theme -> viewModel.updateTheme(theme) },
                            onUpdatePersonality = { p -> viewModel.updatePersonality(p) },
                            onUpdateIntensity = { i -> viewModel.updateNudgeIntensity(i) },
                            onUpdateWarningPercent = { p -> viewModel.updateWarningPercent(p) },
                            onUpdateLongSessionMinutes = { m -> viewModel.updateLongSessionMinutes(m) },
                            onUpdateSnoozeDuration = { m -> viewModel.updateSnoozeDuration(m) },
                            onUpdateMaxNudgesPerHour = { c -> viewModel.updateMaxNudgesPerHour(c) },
                            onUpdateMaxNudgesPerDay = { c -> viewModel.updateMaxNudgesPerDay(c) },
                            onToggleCoachingPaused = { paused -> viewModel.toggleCoachingPaused(paused) },
                            onToggleNotifications = { en -> viewModel.toggleNotifications(en) },
                            onToggleMedPriority = { en -> viewModel.toggleMedicationPriority(en) },
                            onToggleQuietHours = { en -> viewModel.toggleQuietHours(en) },
                            onToggleFloatingBubble = { en ->
                                if (en) {
                                    if (!OverlayService.canDrawOverlays(context)) {
                                        showToast("Grant Overlay Access first to show the floating bubble.")
                                        openOverlaySettings()
                                    } else {
                                        viewModel.toggleFloatingBubble(true)
                                        val started = OverlayService.startIfPermitted(context)
                                        showToast(if (started) "Floating companion enabled." else "Unable to start floating bubble.")
                                    }
                                } else {
                                    viewModel.toggleFloatingBubble(false)
                                    OverlayService.stop(context)
                                    showToast("Floating companion hidden.")
                                }
                            },
                            onToggleSessionMonitor = { en ->
                                if (en) {
                                    if (!state.hasUsageAccess) {
                                        showToast("Grant Usage Access first to start session awareness.")
                                        openUsageAccessSettings()
                                    } else {
                                        viewModel.toggleSessionMonitor(true)
                                        val started = AppSessionMonitorService.startIfPermitted(context)
                                        showToast(
                                            if (started) "Session awareness started."
                                            else "Unable to start session awareness."
                                        )
                                    }
                                } else {
                                    viewModel.toggleSessionMonitor(false)
                                    AppSessionMonitorService.stop(context)
                                    showToast("Session awareness stopped.")
                                }
                            },
                            onToggleAiCompanion = { en ->
                                viewModel.toggleAiCompanion(en)
                                showToast(
                                    if (en) "Optional AI Companion enabled."
                                    else "AI Companion off — using offline replies."
                                )
                            },
                            onToggleLocalOnlyPrivacy = { en -> viewModel.toggleLocalOnlyPrivacy(en) },
                            onDeleteAllData = {
                                OverlayService.stop(context)
                                AppSessionMonitorService.stop(context)
                                viewModel.deleteAllLocalData()
                                showToast("All local data deleted.")
                            },
                            onOpenCompanion = { navController.navigate(NudgeRoutes.COMPANION) }
                        )
                    }
                }
            }
        }
    }

    if (showPausePreview) {
        CuriousPausePreviewDialog(
            userName = state.preferences.userName,
            statedWhy = state.preferences.statedWhy,
            onTakeBreather = {
                viewModel.logManualPauseResponse(NudgeResponse.DONE)
                showPausePreview = false
                showToast("Nice pause! Take 5 calm minutes for yourself.")
            },
            onSnooze = {
                viewModel.logManualPauseResponse(NudgeResponse.SNOOZED)
                showPausePreview = false
                showToast("Snoozed for ${state.preferences.snoozeDurationMinutes} minutes — your call.")
            },
            onContinue = {
                viewModel.logManualPauseResponse(NudgeResponse.DISMISSED)
                showPausePreview = false
            }
        )
    }
}
