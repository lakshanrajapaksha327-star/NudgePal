package com.nudgepal.app.service

import android.app.KeyguardManager
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.R
import com.nudgepal.app.MainActivity
import com.nudgepal.app.NudgePalApplication
import com.nudgepal.app.domain.companion.CompanionMessages
import com.nudgepal.app.domain.companion.CompanionMood
import com.nudgepal.app.domain.usage.AppUsageItem
import com.nudgepal.app.domain.usage.UsageLoadResult
import com.nudgepal.app.ui.components.CompanionAvatar
import com.nudgepal.app.ui.components.GlassCard
import com.nudgepal.app.ui.theme.NudgeColors
import com.nudgepal.app.ui.theme.NudgePalTheme
import com.nudgepal.app.util.NotificationHelper
import com.nudgepal.app.util.TimeFormatters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Optional floating companion bubble using TYPE_APPLICATION_OVERLAY (specialUse FGS).
 * Draggable, snaps to nearest edge (~40% off-screen), fades to 50% opacity after 3s idle,
 * expands into a compact glass panel on tap, persists position in DataStore, and hides on lockscreen.
 */
class BubbleService : Service(), LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val savedStateRegistryController = SavedStateRegistryController.create(this)
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry get() = savedStateRegistryController.savedStateRegistry

    private var windowManager: WindowManager? = null
    private var composeView: ComposeView? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    private var isExpanded by mutableStateOf(false)
    private var isKeyguardHidden by mutableStateOf(false)
    private var bubbleAlpha by mutableFloatStateOf(1f)
    private var lastInteractionAt by mutableStateOf(System.currentTimeMillis())

    private var mood by mutableStateOf(CompanionMood.Happy)
    private var usedMinutes by mutableStateOf(0)
    private var goalMinutes by mutableStateOf(255)
    private var topApps by mutableStateOf<List<AppUsageItem>>(emptyList())
    private var nextReminderText by mutableStateOf<String?>(null)
    private var edgeRight by mutableStateOf(true)
    private var yFraction by mutableStateOf(0.45f)

    private val lockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> updateVisibility(hidden = true)
                Intent.ACTION_USER_PRESENT -> updateVisibility(hidden = false)
                Intent.ACTION_SCREEN_ON -> {
                    val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
                    updateVisibility(hidden = km?.isKeyguardLocked == true)
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        savedStateRegistryController.performAttach()
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.currentState = Lifecycle.State.CREATED

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        ContextCompat.registerReceiver(this, lockReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelfAndDisable()
            return START_NOT_STICKY
        }

        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }

        val app = application as NudgePalApplication
        app.appContainer.notificationHelper.ensureChannels()
        val started = runCatching {
            startForegroundSafely(buildNotification())
            true
        }.getOrDefault(false)
        if (!started) {
            stopSelf()
            return START_NOT_STICKY
        }

        lifecycleRegistry.currentState = Lifecycle.State.STARTED
        lifecycleRegistry.currentState = Lifecycle.State.RESUMED

        if (composeView == null) {
            serviceScope.launch {
                val settings = app.appContainer.preferencesStore.settingsFlow.first()
                edgeRight = settings.bubbleEdgeRight
                yFraction = settings.bubbleYFraction
                goalMinutes = settings.dailyGoalMinutes
                attachBubbleView()
                refreshData(app)
            }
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
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, BubbleService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, NotificationHelper.CHANNEL_MONITOR)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(getString(R.string.bubble_notif_title))
            .setContentText(getString(R.string.bubble_notif_body))
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, getString(R.string.action_close), stopIntent)
            .build()
    }

    private fun attachBubbleView() {
        val wm = getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return
        windowManager = wm

        val metrics = resources.displayMetrics
        val bubblePx = (BUBBLE_SIZE_DP * metrics.density).toInt()
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = if (edgeRight) metrics.widthPixels - (bubblePx * 0.6f).toInt() else -(bubblePx * 0.4f).toInt()
            y = (metrics.heightPixels * yFraction).toInt().coerceIn(100, metrics.heightPixels - bubblePx - 100)
        }
        layoutParams = params

        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@BubbleService)
            setViewTreeViewModelStoreOwner(this@BubbleService)
            setViewTreeSavedStateRegistryOwner(this@BubbleService)
            setContent {
                NudgePalTheme {
                    LaunchedEffect(lastInteractionAt, isExpanded) {
                        bubbleAlpha = 1f
                        if (!isExpanded) {
                            delay(3_000L)
                            bubbleAlpha = 0.50f
                        }
                    }

                    if (!isKeyguardHidden) {
                        if (isExpanded) {
                            BubbleExpandedPanel(
                                usedMinutes = usedMinutes,
                                goalMinutes = goalMinutes,
                                topApps = topApps,
                                nextReminder = nextReminderText,
                                mood = mood,
                                onClose = {
                                    isExpanded = false
                                    lastInteractionAt = System.currentTimeMillis()
                                    snapToEdge(edgeRight, save = false)
                                }
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(BUBBLE_SIZE_DP.dp)
                                    .alpha(bubbleAlpha)
                                    .clip(CircleShape)
                                    .background(NudgeColors.BackgroundMid.copy(alpha = 0.90f))
                                    .clickable {
                                        lastInteractionAt = System.currentTimeMillis()
                                        isExpanded = true
                                        centerPanelForReadability()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                CompanionAvatar(size = 48.dp, mood = mood)
                            }
                        }
                    }
                }
            }
        }

        attachDragListener(view, bubblePx)
        composeView = view
        runCatching { wm.addView(view, params) }

        val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        updateVisibility(hidden = km?.isKeyguardLocked == true)
    }

    private fun attachDragListener(view: ComposeView, bubblePx: Int) {
        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        var dragging = false

        view.setOnTouchListener { _, event ->
            if (isExpanded) return@setOnTouchListener false
            val params = layoutParams ?: return@setOnTouchListener false
            val metrics = resources.displayMetrics
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    dragging = false
                    lastInteractionAt = System.currentTimeMillis()
                    bubbleAlpha = 1f
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - touchX
                    val dy = event.rawY - touchY
                    if (abs(dx) > 10 || abs(dy) > 10) {
                        dragging = true
                        params.x = (startX + dx).toInt()
                        params.y = (startY + dy).toInt().coerceIn(80, metrics.heightPixels - bubblePx - 80)
                        runCatching { windowManager?.updateViewLayout(view, params) }
                        true
                    } else {
                        false
                    }
                }
                MotionEvent.ACTION_UP -> {
                    if (dragging) {
                        val onRight = (params.x + bubblePx / 2) >= (metrics.widthPixels / 2)
                        edgeRight = onRight
                        yFraction = (params.y.toFloat() / metrics.heightPixels.coerceAtLeast(1).toFloat()).coerceIn(0.10f, 0.85f)
                        snapToEdge(onRight, save = true)
                        lastInteractionAt = System.currentTimeMillis()
                        true
                    } else {
                        false
                    }
                }
                else -> false
            }
        }
    }

    private fun snapToEdge(toRight: Boolean, save: Boolean) {
        val view = composeView ?: return
        val params = layoutParams ?: return
        val metrics = resources.displayMetrics
        val bubblePx = (BUBBLE_SIZE_DP * metrics.density).toInt()
        // Peek ~40% off-screen on the chosen edge.
        params.x = if (toRight) metrics.widthPixels - (bubblePx * 0.6f).toInt() else -(bubblePx * 0.4f).toInt()
        params.y = (metrics.heightPixels * yFraction).toInt().coerceIn(80, metrics.heightPixels - bubblePx - 80)
        runCatching { windowManager?.updateViewLayout(view, params) }

        if (save) {
            val app = application as NudgePalApplication
            serviceScope.launch {
                app.appContainer.preferencesStore.saveBubblePosition(toRight, yFraction)
            }
        }
    }

    private fun centerPanelForReadability() {
        val view = composeView ?: return
        val params = layoutParams ?: return
        val metrics = resources.displayMetrics
        val panelWidthPx = (248 * metrics.density).toInt()
        params.x = ((metrics.widthPixels - panelWidthPx) / 2).coerceAtLeast(16)
        params.y = (metrics.heightPixels * 0.25f).toInt().coerceAtLeast(120)
        runCatching { windowManager?.updateViewLayout(view, params) }
    }

    private fun updateVisibility(hidden: Boolean) {
        isKeyguardHidden = hidden
        if (hidden && isExpanded) {
            isExpanded = false
        }
    }

    private fun refreshData(app: NudgePalApplication) {
        serviceScope.launch {
            while (true) {
                if (!Settings.canDrawOverlays(this@BubbleService)) {
                    stopSelfAndDisable()
                    break
                }
                runCatching {
                    val settings = app.appContainer.preferencesStore.settingsFlow.first()
                    goalMinutes = com.nudgepal.app.domain.taper.TaperPlanner.effectiveGoalForDate(
                        baseGoalMinutes = settings.dailyGoalMinutes,
                        date = java.time.LocalDate.now(),
                        weekendLooser = settings.weekendLooser
                    )
                    val usage = app.appContainer.usageRepository.getTodayUsage(forceRefresh = false)
                    val snapshot = (usage as? UsageLoadResult.Success)?.snapshot
                    usedMinutes = snapshot?.totalMinutes ?: 0
                    topApps = snapshot?.apps?.take(3).orEmpty()
                    val isQuiet = TimeFormatters.isQuietHoursNow(settings.quietStart, settings.quietEnd)
                    mood = CompanionMessages.moodForUsage(usedMinutes, goalMinutes, isQuiet, snapshot != null)

                    val todayKey = TimeFormatters.todayDateKey()
                    val upcoming = app.appContainer.reminderRepository.getEnabled()
                        .firstOrNull { it.lastCompletedDate != todayKey }
                    nextReminderText = upcoming?.let { "${it.timeOfDay} · ${it.title}" }
                }
                delay(30_000L)
            }
        }
    }

    private fun stopSelfAndDisable() {
        val app = application as NudgePalApplication
        serviceScope.launch {
            app.appContainer.preferencesStore.setBubbleEnabled(false)
            stopSelf()
        }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(lockReceiver) }
        composeView?.let { v -> runCatching { windowManager?.removeView(v) } }
        composeView = null
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
        store.clear()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val NOTIF_ID = 40_002
        private const val BUBBLE_SIZE_DP = 56
        private const val ACTION_STOP = "com.nudgepal.app.action.STOP_BUBBLE"

        fun start(context: Context): Boolean {
            if (!Settings.canDrawOverlays(context)) return false
            return runCatching {
                ContextCompat.startForegroundService(context, Intent(context, BubbleService::class.java))
                true
            }.getOrDefault(false)
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, BubbleService::class.java)) }
        }
    }
}

@Composable
private fun BubbleExpandedPanel(
    usedMinutes: Int,
    goalMinutes: Int,
    topApps: List<AppUsageItem>,
    nextReminder: String?,
    mood: CompanionMood,
    onClose: () -> Unit
) {
    GlassCard(
        modifier = Modifier.width(248.dp),
        fillColor = NudgeColors.BackgroundMid.copy(alpha = 0.96f),
        borderColor = NudgeColors.AccentLight.copy(alpha = 0.25f),
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CompanionAvatar(size = 34.dp, mood = mood)
                Text(
                    text = stringResource(R.string.bubble_panel_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = NudgeColors.TextPrimary
                )
            }
            IconButton(
                onClick = onClose,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.cd_close_panel),
                    tint = NudgeColors.TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Text(
            text = "${TimeFormatters.formatDurationMinutes(usedMinutes)} / ${TimeFormatters.formatDurationMinutes(goalMinutes)}",
            style = MaterialTheme.typography.titleLarge,
            color = NudgeColors.AccentLight
        )
        if (topApps.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.bubble_panel_top_apps),
                style = MaterialTheme.typography.labelSmall,
                color = NudgeColors.TextSecondary
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                topApps.forEach { app ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = app.appName,
                            style = MaterialTheme.typography.bodySmall,
                            color = NudgeColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = TimeFormatters.formatDurationMinutes(app.usedMinutes),
                            style = MaterialTheme.typography.bodySmall,
                            color = NudgeColors.AccentLight
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.bubble_panel_next_reminder),
            style = MaterialTheme.typography.labelSmall,
            color = NudgeColors.TextSecondary
        )
        Text(
            text = nextReminder ?: stringResource(R.string.bubble_panel_no_reminder),
            style = MaterialTheme.typography.bodySmall,
            color = NudgeColors.SuccessTeal,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
