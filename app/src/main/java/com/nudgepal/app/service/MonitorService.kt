package com.nudgepal.app.service

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.nudgepal.app.MainActivity
import com.nudgepal.app.NudgePalApplication
import com.nudgepal.app.data.entity.NudgeLog
import com.nudgepal.app.domain.nudge.GovernorBlockReason
import com.nudgepal.app.domain.nudge.GovernorInput
import com.nudgepal.app.domain.nudge.NudgeDecision
import com.nudgepal.app.domain.nudge.NudgeDecisionInput
import com.nudgepal.app.domain.nudge.NudgeEngine
import com.nudgepal.app.domain.nudge.NudgeGovernor
import com.nudgepal.app.ui.screens.pause.CuriousPauseActivity
import com.nudgepal.app.util.NotificationHelper
import com.nudgepal.app.util.TimeFormatters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Optional foreground service (specialUse) that polls UsageEvents every 5 seconds while screen is on,
 * evaluates NudgeEngine + NudgeGovernor for user-selected limited apps, and triggers notifications
 * or the optional CuriousPauseActivity overlay. Never blocks an app.
 */
class MonitorService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var monitorJob: Job? = null
    private var lastEventTimeMillis: Long = 0L
    private var currentForegroundPkg: String? = null
    private var isScreenInteractive: Boolean = true
    private val inMemoryMinutes = mutableMapOf<String, Int>()
    private val lastPauseShownByPackage = mutableMapOf<String, Long>()
    private var inMemoryDateKey: String = ""

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> isScreenInteractive = false
                Intent.ACTION_SCREEN_ON -> isScreenInteractive = true
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        isScreenInteractive = pm?.isInteractive ?: true
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        ContextCompat.registerReceiver(this, screenReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopMonitoringAndSelf()
            return START_NOT_STICKY
        }

        val app = application as NudgePalApplication
        if (!app.appContainer.usageRepository.hasUsageAccess()) {
            stopMonitoringAndSelf()
            return START_NOT_STICKY
        }

        app.appContainer.notificationHelper.ensureChannels()
        val started = runCatching {
            startForegroundSafely(buildNotification())
            true
        }.getOrDefault(false)
        if (!started) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (monitorJob?.isActive != true) {
            lastEventTimeMillis = System.currentTimeMillis() - 10_000L
            startPollingLoop()
        }
        return START_STICKY
    }

    private fun startForegroundSafely(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(NotificationHelper.EXTRA_OPEN_TAB, "plan")
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, MonitorService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, NotificationHelper.CHANNEL_MONITOR)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(getString(R.string.monitor_notif_title))
            .setContentText(getString(R.string.monitor_notif_body))
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, getString(R.string.action_stop), stopIntent)
            .build()
    }

    private fun startPollingLoop() {
        val container = (application as NudgePalApplication).appContainer
        monitorJob = serviceScope.launch {
            while (isActive) {
                delay(POLL_INTERVAL_MS)
                if (!isScreenInteractive) continue
                if (!container.usageRepository.hasUsageAccess()) {
                    stopMonitoringAndSelf()
                    break
                }

                runCatching {
                    tickOnce(container)
                }
            }
        }
    }

    private suspend fun tickOnce(container: com.nudgepal.app.AppContainer) {
        val now = System.currentTimeMillis()
        container.nudgeRuntimeState.recordMonitorHeartbeat(now)
        val today = java.time.Instant.ofEpochMilli(now).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
        val todayKey = TimeFormatters.dateKey(today)
        if (inMemoryDateKey != todayKey) {
            inMemoryMinutes.clear()
            inMemoryDateKey = todayKey
        }

        val settings = container.preferencesStore.settingsFlow.first()
        val recentLogs = container.nudgeLogRepository.getRecent(60)
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val isInCall = audioManager?.mode == AudioManager.MODE_IN_CALL ||
            audioManager?.mode == AudioManager.MODE_IN_COMMUNICATION
        val govInput = GovernorInput(
            nowMillis = now,
            todayDateKey = todayKey,
            quietStart = settings.quietStart,
            quietEnd = settings.quietEnd,
            nudgesPausedDate = settings.nudgesPausedDate,
            maxPerHour = settings.maxNudgesPerHour,
            maxPerDay = settings.maxNudgesPerDay,
            backoffUntilMillis = settings.backoffUntilMillis,
            isInCall = isInCall,
            isMedicationReminder = false,
            recentLogs = recentLogs.filter { it.timestamp >= TimeFormatters.startOfLocalDayMillis(now) }
        )

        val snapshotResult = container.usageRepository.getTodayUsage(forceRefresh = false)
        val todaySnapshot = (snapshotResult as? com.nudgepal.app.domain.usage.UsageLoadResult.Success)?.snapshot

        val limits = container.appLimitRepository.getAll()
        val limitsByPkg = limits.associateBy { it.packageName }

        // Incremental UsageEvents read to catch newly foregrounded apps cleanly.
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
        var newlyOpenedPkg: String? = null
        if (usm != null && limitsByPkg.isNotEmpty()) {
            val queryStart = lastEventTimeMillis.coerceAtLeast(now - 60_000L)
            val events = usm.queryEvents(queryStart, now)
            val ev = UsageEvents.Event()
            while (events.hasNextEvent()) {
                events.getNextEvent(ev)
                if (ev.timeStamp > lastEventTimeMillis) lastEventTimeMillis = ev.timeStamp
                val isResumed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ev.eventType == UsageEvents.Event.ACTIVITY_RESUMED
                } else {
                    @Suppress("DEPRECATION")
                    ev.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND
                }
                if (isResumed && ev.packageName != null && ev.packageName != currentForegroundPkg) {
                    currentForegroundPkg = ev.packageName
                    newlyOpenedPkg = ev.packageName
                }
            }
        }

        val activePkg = currentForegroundPkg
        var sentAppNudgeThisTick = false

        if (activePkg != null && activePkg != packageName) {
            val limit = limitsByPkg[activePkg]
            if (limit != null) {
                val appMinutes = todaySnapshot?.apps
                    ?.firstOrNull { it.packageName == activePkg }?.usedMinutes
                    ?: inMemoryMinutes[activePkg]
                    ?: 0
                inMemoryMinutes[activePkg] = appMinutes
                container.nudgeRuntimeState.updateTodayAppMinutes(activePkg, appMinutes, now)

                val effectiveAppLimit = com.nudgepal.app.domain.taper.TaperPlanner.effectiveAppGoalMinutes(
                    limit = limit,
                    date = today,
                    weekendLooser = settings.weekendLooser
                )

                // Optional Curious Pause on fresh app open (10s per-app cooldown, respects governor/quiet hours).
                val canDraw = Settings.canDrawOverlays(this)
                val persistedPauseAt = container.nudgeRuntimeState.getLastPauseShownAt(activePkg)
                val inMemPauseAt = lastPauseShownByPackage[activePkg] ?: 0L
                if (persistedPauseAt > inMemPauseAt) {
                    lastPauseShownByPackage[activePkg] = persistedPauseAt
                }
                val snoozedUntil = container.nudgeRuntimeState.getSnoozedUntil(activePkg, now)
                if (newlyOpenedPkg == activePkg &&
                    limit.pauseEnabled &&
                    canDraw &&
                    snoozedUntil <= now &&
                    isPauseCooldownElapsed(lastPauseShownByPackage, activePkg, now, PAUSE_COOLDOWN_MS) &&
                    NudgeGovernor.evaluate(govInput) == GovernorBlockReason.ALLOWED
                ) {
                    recordPauseShownInMap(lastPauseShownByPackage, activePkg, now)
                    container.nudgeRuntimeState.recordPauseShown(activePkg, now)
                    val pauseIntent = Intent(this, CuriousPauseActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                        putExtra(CuriousPauseActivity.EXTRA_PACKAGE_NAME, activePkg)
                        putExtra(CuriousPauseActivity.EXTRA_APP_NAME, limit.appName)
                        putExtra(CuriousPauseActivity.EXTRA_USED_MINUTES, appMinutes)
                        putExtra(CuriousPauseActivity.EXTRA_IS_SCROLLING, appMinutes >= 5)
                    }
                    runCatching { startActivity(pauseIntent) }
                    return
                }

                // Evaluate per-app NudgeEngine rules (L1 / L2 / L3) using effective limit.
                val recentIds = container.nudgeRuntimeState.getRecentMessageIds()
                val isQuietNow = TimeFormatters.isQuietHoursNow(settings.quietStart, settings.quietEnd, now)
                val liveMood = com.nudgepal.app.domain.companion.CompanionMessages.moodForUsage(
                    totalMinutes = appMinutes,
                    dailyGoalMinutes = effectiveAppLimit,
                    isQuietHours = isQuietNow,
                    hasUsageData = todaySnapshot != null
                )
                val decision = NudgeEngine.decide(
                    NudgeDecisionInput(
                        limit = limit,
                        usedMinutesToday = appMinutes,
                        extraMinutesGranted = container.nudgeRuntimeState.getExtraMinutes(activePkg, now),
                        snoozedUntilMillis = snoozedUntil,
                        lastLevelSentToday = container.nudgeRuntimeState.getLastLevelSent(activePkg, now),
                        lastNudgeAtMillis = container.nudgeRuntimeState.getLastNudgeTime(activePkg, now),
                        reopenedAfterLevel2 = newlyOpenedPkg == activePkg &&
                            container.nudgeRuntimeState.isReopenAfterLevel2(activePkg, now),
                        intensity = settings.intensity,
                        personality = settings.personality,
                        nickname = settings.nickname,
                        whyText = settings.whyText,
                        governorInput = govInput,
                        historicalLogs = recentLogs,
                        lastUsedIds = recentIds,
                        mood = liveMood,
                        effectiveLimitMinutes = effectiveAppLimit
                    )
                )

                if (decision is NudgeDecision.SendNudge) {
                    val logId = container.nudgeLogRepository.insert(
                        NudgeLog(
                            timestamp = now,
                            packageName = activePkg,
                            level = decision.level,
                            messageId = decision.messageId,
                            userResponse = NudgeLog.RESPONSE_SENT
                        )
                    )
                    val posted = container.notificationHelper.showNudgeNotification(
                        packageName = activePkg,
                        level = decision.level,
                        messageId = decision.messageId,
                        logId = logId,
                        body = decision.messageText
                    )
                    if (posted) {
                        container.nudgeRuntimeState.saveRecentMessageIds(
                            com.nudgepal.app.domain.companion.CompanionBrain.appendRecentId(recentIds, decision.messageId)
                        )
                        container.nudgeRuntimeState.recordNudgeSent(activePkg, decision.level, now)
                        sentAppNudgeThisTick = true
                    } else {
                        // Roll back log entry if notification could not be posted so caps/state are not consumed.
                        container.nudgeLogRepository.deleteById(logId)
                    }
                }
            }
        }

        // Evaluate global daily goal independently, even when appLimits is empty.
        // Skip in the same tick as an app nudge to avoid back-to-back duplicate alerts.
        if (!sentAppNudgeThisTick && todaySnapshot != null) {
            val effectiveDailyGoal = com.nudgepal.app.domain.taper.TaperPlanner.effectiveGoalForDate(
                baseGoalMinutes = settings.dailyGoalMinutes,
                date = today,
                weekendLooser = settings.weekendLooser
            )
            val recentIds = container.nudgeRuntimeState.getRecentMessageIds()
            val isQuietNow = TimeFormatters.isQuietHoursNow(settings.quietStart, settings.quietEnd, now)
            val globalMood = com.nudgepal.app.domain.companion.CompanionMessages.moodForUsage(
                totalMinutes = todaySnapshot.totalMinutes,
                dailyGoalMinutes = effectiveDailyGoal,
                isQuietHours = isQuietNow,
                hasUsageData = true
            )
            val globalDecision = NudgeEngine.decideGlobalDaily(
                com.nudgepal.app.domain.nudge.GlobalDailyNudgeInput(
                    dailyGoalMinutes = effectiveDailyGoal,
                    totalUsedMinutesToday = todaySnapshot.totalMinutes,
                    extraMinutesGranted = container.nudgeRuntimeState.getGlobalExtraMinutes(now),
                    snoozedUntilMillis = container.nudgeRuntimeState.getGlobalSnoozedUntil(now),
                    lastLevelSentToday = container.nudgeRuntimeState.getGlobalLastLevelSent(now),
                    lastNudgeAtMillis = container.nudgeRuntimeState.getGlobalLastNudgeTime(now),
                    intensity = settings.intensity,
                    personality = settings.personality,
                    nickname = settings.nickname,
                    whyText = settings.whyText,
                    governorInput = govInput,
                    historicalLogs = recentLogs,
                    lastUsedIds = recentIds,
                    mood = globalMood
                )
            )
            if (globalDecision is NudgeDecision.SendNudge) {
                val globalPkg = com.nudgepal.app.domain.nudge.NudgeRuntimeState.GLOBAL_DAILY_PKG
                val logId = container.nudgeLogRepository.insert(
                    NudgeLog(
                        timestamp = now,
                        packageName = globalPkg,
                        level = globalDecision.level,
                        messageId = globalDecision.messageId,
                        userResponse = NudgeLog.RESPONSE_SENT
                    )
                )
                val posted = container.notificationHelper.showNudgeNotification(
                    packageName = globalPkg,
                    level = globalDecision.level,
                    messageId = globalDecision.messageId,
                    logId = logId,
                    body = globalDecision.messageText
                )
                if (posted) {
                    container.nudgeRuntimeState.saveRecentMessageIds(
                        com.nudgepal.app.domain.companion.CompanionBrain.appendRecentId(recentIds, globalDecision.messageId)
                    )
                    container.nudgeRuntimeState.recordGlobalNudgeSent(globalDecision.level, now)
                } else {
                    container.nudgeLogRepository.deleteById(logId)
                }
            }
        }
    }

    private fun stopMonitoringAndSelf() {
        val app = application as NudgePalApplication
        serviceScope.launch {
            app.appContainer.preferencesStore.setMonitoringEnabled(false)
            stopSelf()
        }
    }

    override fun onDestroy() {
        monitorJob?.cancel()
        serviceScope.cancel()
        runCatching { unregisterReceiver(screenReceiver) }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val NOTIF_ID = 40_001
        private const val POLL_INTERVAL_MS = 5_000L
        internal const val PAUSE_COOLDOWN_MS = 10_000L
        private const val ACTION_STOP = "com.nudgepal.app.action.STOP_MONITOR"

        internal fun isPauseCooldownElapsed(
            lastShownByPackage: Map<String, Long>,
            packageName: String,
            nowMillis: Long,
            cooldownMillis: Long = PAUSE_COOLDOWN_MS
        ): Boolean {
            val lastShownAt = lastShownByPackage[packageName] ?: 0L
            return (nowMillis - lastShownAt) >= cooldownMillis
        }

        internal fun recordPauseShownInMap(
            lastShownByPackage: MutableMap<String, Long>,
            packageName: String,
            nowMillis: Long
        ) {
            lastShownByPackage[packageName] = nowMillis
        }

        fun start(context: Context): Boolean {
            val app = context.applicationContext as? NudgePalApplication
            if (app != null && !app.appContainer.usageRepository.hasUsageAccess()) {
                return false
            }
            val intent = Intent(context, MonitorService::class.java)
            return runCatching {
                ContextCompat.startForegroundService(context, intent)
                true
            }.getOrDefault(false)
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, MonitorService::class.java)) }
        }
    }
}
