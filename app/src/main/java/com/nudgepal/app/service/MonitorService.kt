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
        app.appContainer.notificationHelper.ensureChannels()
        startForegroundSafely(buildNotification())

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
                if (!container.usageRepository.hasUsageAccess()) continue

                runCatching {
                    tickOnce(container)
                }
            }
        }
    }

    private suspend fun tickOnce(container: com.nudgepal.app.AppContainer) {
        val now = System.currentTimeMillis()
        container.nudgeRuntimeState.recordMonitorHeartbeat(now)
        val todayKey = TimeFormatters.todayDateKey(now)
        if (inMemoryDateKey != todayKey) {
            inMemoryMinutes.clear()
            inMemoryDateKey = todayKey
        }

        val limits = container.appLimitRepository.getAll()
        if (limits.isEmpty()) return
        val limitsByPkg = limits.associateBy { it.packageName }

        // Incremental UsageEvents read to catch newly foregrounded apps cleanly.
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return
        val queryStart = lastEventTimeMillis.coerceAtLeast(now - 60_000L)
        var newlyOpenedPkg: String? = null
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
            if (isResumed && ev.packageName != null) {
                if (ev.packageName != currentForegroundPkg) {
                    currentForegroundPkg = ev.packageName
                    newlyOpenedPkg = ev.packageName
                }
            }
        }

        val activePkg = currentForegroundPkg ?: return
        if (activePkg == packageName) return
        val limit = limitsByPkg[activePkg] ?: return

        // Update cached daily minutes from UsageRepository snapshot (cached 30s internally).
        val snapshotResult = container.usageRepository.getTodayUsage(forceRefresh = false)
        val appMinutes = when (snapshotResult) {
            is com.nudgepal.app.domain.usage.UsageLoadResult.Success -> {
                snapshotResult.snapshot.apps.firstOrNull { it.packageName == activePkg }?.usedMinutes ?: 0
            }
            else -> inMemoryMinutes[activePkg] ?: 0
        }
        inMemoryMinutes[activePkg] = appMinutes
        container.nudgeRuntimeState.updateTodayAppMinutes(activePkg, appMinutes, now)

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

        // Optional Curious Pause on fresh app open (10s per-app cooldown, respects governor/quiet hours).
        val canDraw = Settings.canDrawOverlays(this)
        val lastPauseAt = container.nudgeRuntimeState.getLastPauseShownAt(activePkg)
        val snoozedUntil = container.nudgeRuntimeState.getSnoozedUntil(activePkg, now)
        if (newlyOpenedPkg == activePkg &&
            limit.pauseEnabled &&
            canDraw &&
            snoozedUntil <= now &&
            (now - lastPauseAt) >= PAUSE_COOLDOWN_MS &&
            NudgeGovernor.evaluate(govInput) == GovernorBlockReason.ALLOWED
        ) {
            container.nudgeRuntimeState.recordPauseShown(activePkg, now)
            val pauseIntent = Intent(this, CuriousPauseActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(CuriousPauseActivity.EXTRA_PACKAGE_NAME, activePkg)
                putExtra(CuriousPauseActivity.EXTRA_APP_NAME, limit.appName)
                putExtra(CuriousPauseActivity.EXTRA_USED_MINUTES, appMinutes)
                putExtra(CuriousPauseActivity.EXTRA_IS_SCROLLING, appMinutes >= 5)
            }
            startActivity(pauseIntent)
            return
        }

        // Evaluate NudgeEngine rules (L1 / L2 / L3).
        val recentIds = container.nudgeRuntimeState.getRecentMessageIds()
        val isQuietNow = TimeFormatters.isQuietHoursNow(settings.quietStart, settings.quietEnd, now)
        val liveMood = com.nudgepal.app.domain.companion.CompanionMessages.moodForUsage(
            totalMinutes = appMinutes,
            dailyGoalMinutes = limit.currentGoalMin,
            isQuietHours = isQuietNow,
            hasUsageData = true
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
                mood = liveMood
            )
        )

        if (decision is NudgeDecision.SendNudge) {
            container.nudgeRuntimeState.saveRecentMessageIds(
                com.nudgepal.app.domain.companion.CompanionBrain.appendRecentId(recentIds, decision.messageId)
            )
            val logId = container.nudgeLogRepository.insert(
                NudgeLog(
                    timestamp = now,
                    packageName = activePkg,
                    level = decision.level,
                    messageId = decision.messageId,
                    userResponse = NudgeLog.RESPONSE_SENT
                )
            )
            container.nudgeRuntimeState.recordNudgeSent(activePkg, decision.level, now)
            container.notificationHelper.showNudgeNotification(
                packageName = activePkg,
                level = decision.level,
                messageId = decision.messageId,
                logId = logId,
                body = decision.messageText
            )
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
        private const val PAUSE_COOLDOWN_MS = 10_000L
        private const val ACTION_STOP = "com.nudgepal.app.action.STOP_MONITOR"

        fun start(context: Context) {
            val intent = Intent(context, MonitorService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, MonitorService::class.java))
        }
    }
}
