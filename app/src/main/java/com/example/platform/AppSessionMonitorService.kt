package com.example.platform

import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.AppLimitEntity
import com.example.data.local.NudgeLogEntity
import com.example.data.local.NudgePalDatabase
import com.example.data.local.UserPreferencesDataStore
import com.example.domain.engine.NudgeGovernor
import com.example.domain.engine.TaperPlanner
import com.example.domain.model.NudgeIntensity
import com.example.domain.model.NudgeResponse
import com.example.domain.model.UserPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Pure, unit-testable evaluator for Stage 8 optional target-app session detection.
 * Enforces selected-app filtering, incremental watermark deduplication, late-event protection,
 * quiet hours, pause-today, and per-app cooldown rules.
 */
object SessionEventDetector {
    const val LATE_EVENT_THRESHOLD_MS = 20_000L
    const val FUTURE_SKEW_TOLERANCE_MS = 5_000L

    data class ForegroundAppEvent(
        val packageName: String,
        val timestampMillis: Long
    )

    data class TriggerDecision(
        val shouldTrigger: Boolean,
        val reason: String,
        val packageName: String,
        val isPauseExperience: Boolean,
        val usageMinutes: Int,
        val limitMinutes: Int
    )

    fun cooldownMillisFor(intensity: NudgeIntensity): Long = when (intensity) {
        NudgeIntensity.CHILL -> 60L * 60_000L
        NudgeIntensity.BALANCED -> 30L * 60_000L
        NudgeIntensity.GUIDED -> 15L * 60_000L
    }

    /**
     * Filters raw foreground events to user-selected packages newer than [lastProcessedEventMillis],
     * skips late/stale events (so delayed UsageEvents never trigger disruptive prompts),
     * and returns the updated monotonic watermark.
     */
    fun selectActionableEvents(
        events: List<ForegroundAppEvent>,
        selectedPackages: Set<String>,
        lastProcessedEventMillis: Long,
        nowMillis: Long
    ): Pair<List<ForegroundAppEvent>, Long> {
        var watermark = lastProcessedEventMillis
        if (events.isEmpty()) return emptyList<ForegroundAppEvent>() to watermark

        val actionable = mutableListOf<ForegroundAppEvent>()
        val sorted = events.sortedBy { it.timestampMillis }
        for (event in sorted) {
            if (event.timestampMillis <= lastProcessedEventMillis) continue
            if (event.timestampMillis > watermark && event.timestampMillis <= nowMillis + FUTURE_SKEW_TOLERANCE_MS) {
                watermark = event.timestampMillis
            }
            if (event.packageName !in selectedPackages) continue
            val ageMs = nowMillis - event.timestampMillis
            if (ageMs > LATE_EVENT_THRESHOLD_MS || ageMs < -FUTURE_SKEW_TOLERANCE_MS) continue
            actionable.add(event)
        }
        return actionable to watermark
    }

    fun evaluateTrigger(
        event: ForegroundAppEvent,
        limit: AppLimitEntity,
        usageDurationMillis: Long,
        prefs: UserPreferences,
        lastNudgeForAppMillis: Long?,
        nowMillis: Long,
        todayDateKey: String
    ): TriggerDecision {
        val usedMins = (usageDurationMillis / 60_000L).toInt()
        val limitMins = (limit.dailyLimitMillis / 60_000L).toInt().coerceAtLeast(10)

        if (!limit.monitoringEnabled && !limit.curiousPauseEnabled) {
            return TriggerDecision(false, "App not selected", event.packageName, false, usedMins, limitMins)
        }
        if (prefs.coachingPausedToday && (prefs.pausedDate.isEmpty() || prefs.pausedDate == todayDateKey)) {
            return TriggerDecision(false, "Coaching paused today", event.packageName, false, usedMins, limitMins)
        }
        if (prefs.quietHoursEnabled && NudgeGovernor.isInQuietHours(nowMillis, prefs.quietHoursStart, prefs.quietHoursEnd)) {
            return TriggerDecision(false, "Quiet hours active", event.packageName, false, usedMins, limitMins)
        }
        val ageMs = nowMillis - event.timestampMillis
        if (ageMs > LATE_EVENT_THRESHOLD_MS) {
            return TriggerDecision(false, "Late event skipped", event.packageName, false, usedMins, limitMins)
        }
        val cooldownMs = cooldownMillisFor(prefs.nudgeIntensity)
        if (lastNudgeForAppMillis != null && (nowMillis - lastNudgeForAppMillis) < cooldownMs) {
            return TriggerDecision(false, "Per-app cooldown active", event.packageName, false, usedMins, limitMins)
        }

        val thresholdRatio = prefs.warningPercent.coerceIn(40, 95) / 100f
        val usageRatio = usedMins.toFloat() / limitMins.toFloat()

        return when {
            limit.curiousPauseEnabled ->
                TriggerDecision(true, "Curious Pause enabled", event.packageName, true, usedMins, limitMins)
            limit.monitoringEnabled && usageRatio >= thresholdRatio ->
                TriggerDecision(true, "Approaching daily limit", event.packageName, false, usedMins, limitMins)
            else ->
                TriggerDecision(false, "Within limit and pause disabled", event.packageName, false, usedMins, limitMins)
        }
    }
}

/**
 * Optional Stage 8 best-effort target-app session detection service using Android UsageEvents.
 *
 * Important platform limitations:
 * - UsageEvents is NOT a guaranteed pre-launch interception mechanism.
 * - Never blocks the user from using any app and never uses AccessibilityService.
 * - Starts only from explicit user action while NudgePal is visible, shows a persistent
 *   foreground notification with an immediate Stop button, pauses polling when the screen is off,
 *   and tracks only user-selected apps with incremental watermark persistence.
 */
class AppSessionMonitorService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var monitorJob: Job? = null
    private var autoDismissJob: Job? = null
    private var screenReceiverRegistered = false
    @Volatile
    private var isScreenInteractive = true

    private lateinit var prefsStore: UserPreferencesDataStore
    private lateinit var database: NudgePalDatabase
    private lateinit var notificationHelper: NudgeNotificationHelper
    private lateinit var windowManager: WindowManager

    private var awarenessOverlayView: LinearLayout? = null
    private var cachedLimits: List<AppLimitEntity> = emptyList()
    private val lastNudgeByPackage = mutableMapOf<String, Long>()
    private var lastWatermarkMillis = 0L

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> isScreenInteractive = false
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> isScreenInteractive = true
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        prefsStore = UserPreferencesDataStore(applicationContext)
        database = NudgePalDatabase.getInstance(applicationContext)
        notificationHelper = NudgeNotificationHelper(applicationContext)
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager

        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        isScreenInteractive = pm?.isInteractive ?: true

        registerScreenReceiver()
        startForegroundSafely()
        startMonitoringLoops()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            serviceScope.launch {
                prefsStore.updateSessionMonitorEnabled(false)
                stopSelf()
            }
            return START_NOT_STICKY
        }
        if (!AndroidUsageTracker(applicationContext).hasUsageAccess()) {
            serviceScope.launch {
                prefsStore.updateSessionMonitorEnabled(false)
                stopSelf()
            }
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        unregisterScreenReceiver()
        dismissOverlay()
        monitorJob?.cancel()
        autoDismissJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun registerScreenReceiver() {
        if (screenReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        ContextCompat.registerReceiver(
            this,
            screenReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        screenReceiverRegistered = true
    }

    private fun unregisterScreenReceiver() {
        if (!screenReceiverRegistered) return
        runCatching { unregisterReceiver(screenReceiver) }
        screenReceiverRegistered = false
    }

    private fun startForegroundSafely() {
        notificationHelper.ensureChannels()
        val openAppIntent = PendingIntent.getActivity(
            this,
            50_001,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            50_002,
            Intent(this, AppSessionMonitorService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, NudgeNotificationHelper.CHANNEL_MONITOR)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("NudgePal session awareness active")
            .setContentText("Watching only selected apps on-device. Best-effort via UsageEvents.")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setContentIntent(openAppIntent)
            .addAction(0, "Stop", stopIntent)
            .build()

        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        runCatching {
            ServiceCompat.startForeground(this, FOREGROUND_NOTIFICATION_ID, notification, fgsType)
        }
    }

    private fun startMonitoringLoops() {
        // Keep selected app limits cached without polling Room on every tick.
        serviceScope.launch {
            database.appLimitDao().observeAll().collect { limits ->
                cachedLimits = limits
            }
        }

        monitorJob?.cancel()
        monitorJob = serviceScope.launch {
            val initialPrefs = prefsStore.preferencesFlow.first()
            val nowStart = System.currentTimeMillis()
            // On first activation or after a long pause, start cleanly from "now" to avoid replaying stale history.
            lastWatermarkMillis = if (initialPrefs.lastProcessedEventMillis <= 0L ||
                (nowStart - initialPrefs.lastProcessedEventMillis) > 120_000L
            ) {
                nowStart.also { prefsStore.updateLastProcessedEventMillis(it) }
            } else {
                initialPrefs.lastProcessedEventMillis
            }

            while (isActive) {
                delay(POLL_INTERVAL_MS)

                val prefs = prefsStore.preferencesFlow.first()
                if (!prefs.sessionMonitorEnabled) {
                    stopSelf()
                    break
                }
                if (!AndroidUsageTracker(applicationContext).hasUsageAccess()) {
                    prefsStore.updateSessionMonitorEnabled(false)
                    stopSelf()
                    break
                }
                // Save battery: do not query UsageEvents while screen is off.
                if (!isScreenInteractive) continue

                val selectedLimits = cachedLimits.filter { it.monitoringEnabled || it.curiousPauseEnabled }
                if (selectedLimits.isEmpty()) continue

                pollOnce(prefs, selectedLimits)
            }
        }
    }

    private suspend fun pollOnce(prefs: UserPreferences, selectedLimits: List<AppLimitEntity>) {
        val now = System.currentTimeMillis()
        val startWindow = maxOf(lastWatermarkMillis + 1L, now - LOOKBACK_CAP_MS)
        if (startWindow >= now) return

        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return
        val events = runCatching { usm.queryEvents(startWindow, now) }.getOrNull() ?: return

        val rawForeground = mutableListOf<SessionEventDetector.ForegroundAppEvent>()
        val eventObj = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(eventObj)
            val pkg = eventObj.packageName ?: continue
            if (pkg == packageName) continue
            val isResume = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                eventObj.eventType == UsageEvents.Event.ACTIVITY_RESUMED
            } else {
                @Suppress("DEPRECATION")
                eventObj.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND
            }
            if (isResume) {
                rawForeground.add(
                    SessionEventDetector.ForegroundAppEvent(
                        packageName = pkg,
                        timestampMillis = eventObj.timeStamp
                    )
                )
            }
        }

        val limitsByPkg = selectedLimits.associateBy { it.packageName }
        val (actionable, newWatermark) = SessionEventDetector.selectActionableEvents(
            events = rawForeground,
            selectedPackages = limitsByPkg.keys,
            lastProcessedEventMillis = lastWatermarkMillis,
            nowMillis = now
        )

        if (newWatermark > lastWatermarkMillis) {
            lastWatermarkMillis = newWatermark
            prefsStore.updateLastProcessedEventMillis(newWatermark)
        }

        val latestEvent = actionable.lastOrNull() ?: return
        val limit = limitsByPkg[latestEvent.packageName] ?: return
        val todayKey = UsageSessionAggregator.formatLocalDateKey(now)
        val usageMillis = database.appUsageDao().observeByDate(todayKey).first()
            .firstOrNull { it.packageName == latestEvent.packageName }
            ?.usageDurationMillis ?: 0L

        val decision = SessionEventDetector.evaluateTrigger(
            event = latestEvent,
            limit = limit,
            usageDurationMillis = usageMillis,
            prefs = prefs,
            lastNudgeForAppMillis = lastNudgeByPackage[latestEvent.packageName],
            nowMillis = now,
            todayDateKey = todayKey
        )
        if (!decision.shouldTrigger) return

        lastNudgeByPackage[latestEvent.packageName] = now
        val category = if (decision.isPauseExperience) "SESSION_PAUSE" else "SESSION_CHECKIN"
        val logId = database.nudgeLogDao().insert(
            NudgeLogEntity(
                timestamp = now,
                packageName = limit.packageName,
                nudgeLevel = if (decision.isPauseExperience) 3 else 1,
                response = NudgeResponse.SENT.name,
                messageCategory = category
            )
        )

        val message = if (decision.isPauseExperience) {
            "Hey chief! What are we looking for today?"
        } else {
            "${limit.appName}: ${TaperPlanner.formatDuration(decision.usageMinutes)} of ${TaperPlanner.formatDuration(decision.limitMinutes)} today. Want a quick breath?"
        }

        if (Settings.canDrawOverlays(applicationContext)) {
            withContext(Dispatchers.Main.immediate) {
                showAwarenessOverlay(
                    appName = limit.appName,
                    promptMessage = message,
                    statedWhy = prefs.statedWhy,
                    logId = logId
                )
            }
        } else if (prefs.notificationsEnabled) {
            notificationHelper.showSessionAwarenessNotification(
                packageName = limit.packageName,
                appName = limit.appName,
                message = message,
                logId = logId
            )
        }
    }

    private fun showAwarenessOverlay(
        appName: String,
        promptMessage: String,
        statedWhy: String,
        logId: Long
    ) {
        dismissOverlay()
        if (!Settings.canDrawOverlays(this)) return

        val widthPx = (resources.displayMetrics.widthPixels - dp(32)).coerceAtMost(dp(340))
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(16))
            background = GradientDrawable().apply {
                cornerRadius = dp(24).toFloat()
                setColor(Color.parseColor("#FFFCF7"))
                setStroke(dp(1), Color.parseColor("#E3DACD"))
            }
            elevation = dp(12).toFloat()
        }

        val eyebrow = TextView(this).apply {
            text = "Gentle check-in · $appName"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#2A8C82"))
        }
        val title = TextView(this).apply {
            text = promptMessage
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#1E3234"))
            setPadding(0, dp(6), 0, dp(4))
        }
        val whyText = TextView(this).apply {
            text = "Your \"why\": \"$statedWhy\""
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(Color.parseColor("#5C6C69"))
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, 0, 0, dp(12))
        }

        val breathBtn = buildOverlayButton("Take a short breath", primary = true) {
            recordOverlayResponse(logId, NudgeResponse.DONE)
            dismissOverlay()
            val openApp = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            runCatching { startActivity(openApp) }
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        }
        val continueBtn = buildOverlayButton("Continue", primary = false) {
            recordOverlayResponse(logId, NudgeResponse.DISMISSED)
            dismissOverlay()
        }
        val notNowBtn = buildOverlayButton("Not now", primary = false) {
            recordOverlayResponse(logId, NudgeResponse.SNOOZED)
            dismissOverlay()
        }
        row.addView(continueBtn, LinearLayout.LayoutParams(0, dp(44), 1f).apply { rightMargin = dp(6) })
        row.addView(notNowBtn, LinearLayout.LayoutParams(0, dp(44), 1f))

        card.addView(eyebrow)
        card.addView(title)
        card.addView(whyText)
        card.addView(breathBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(46)))
        card.addView(row)

        val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            widthPx,
            WindowManager.LayoutParams.WRAP_CONTENT,
            windowType,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(72)
        }

        card.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_OUTSIDE) {
                recordOverlayResponse(logId, NudgeResponse.DISMISSED)
                dismissOverlay()
                true
            } else {
                false
            }
        }

        awarenessOverlayView = card
        runCatching {
            windowManager.addView(card, params)
            autoDismissJob?.cancel()
            autoDismissJob = serviceScope.launch {
                delay(AUTO_DISMISS_MS)
                withContext(Dispatchers.Main.immediate) { dismissOverlay() }
            }
        }.onFailure {
            awarenessOverlayView = null
        }
    }

    private fun buildOverlayButton(label: String, primary: Boolean, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label
            isAllCaps = false
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(if (primary) Color.WHITE else Color.parseColor("#1E3234"))
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(if (primary) Color.parseColor("#2A8C82") else Color.parseColor("#EDE7DC"))
            }
            setOnClickListener { onClick() }
        }
    }

    private fun recordOverlayResponse(logId: Long, response: NudgeResponse) {
        serviceScope.launch {
            database.nudgeLogDao().updateResponse(logId, response.name)
        }
    }

    private fun dismissOverlay() {
        autoDismissJob?.cancel()
        awarenessOverlayView?.let { view ->
            runCatching { windowManager.removeView(view) }
        }
        awarenessOverlayView = null
    }

    private fun dp(value: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        value.toFloat(),
        resources.displayMetrics
    ).roundToInt()

    companion object {
        const val ACTION_STOP = "com.example.nudgepal.ACTION_STOP_SESSION_MONITOR"
        private const val FOREGROUND_NOTIFICATION_ID = 50_001
        private const val POLL_INTERVAL_MS = 8_000L
        private const val LOOKBACK_CAP_MS = 60_000L
        private const val AUTO_DISMISS_MS = 25_000L

        fun startIfPermitted(context: Context): Boolean {
            if (!AndroidUsageTracker(context).hasUsageAccess()) return false
            val intent = Intent(context, AppSessionMonitorService::class.java)
            return runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
                true
            }.getOrDefault(false)
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, AppSessionMonitorService::class.java))
            }
        }
    }
}
