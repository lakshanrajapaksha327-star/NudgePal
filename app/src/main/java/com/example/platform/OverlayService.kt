package com.example.platform

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.AppUsageEntity
import com.example.data.local.NudgePalDatabase
import com.example.data.local.ReminderEntity
import com.example.data.local.UserPreferencesDataStore
import com.example.domain.engine.CompanionEngine
import com.example.domain.engine.TaperPlanner
import com.example.domain.model.UserPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Real Android WindowManager floating companion bubble.
 * - Requires user-granted SYSTEM_ALERT_WINDOW (Settings.canDrawOverlays).
 * - Tucks gently along the nearest screen edge (~38% visible when idle).
 * - Expands into a compact dashboard live-synced with Room & DataStore.
 * - Tears down cleanly in onDestroy() and handles permission revocation gracefully.
 */
class OverlayService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var windowManager: WindowManager
    private lateinit var prefsStore: UserPreferencesDataStore

    private var bubbleView: CompanionBubbleView? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var panelView: LinearLayout? = null
    private var panelParams: WindowManager.LayoutParams? = null
    private var isPanelExpanded = false
    private var breathAnimator: ObjectAnimator? = null
    private var snapAnimator: ValueAnimator? = null

    private var currentPrefs = UserPreferences()
    private var currentUsage: List<AppUsageEntity> = emptyList()
    private var currentReminders: List<ReminderEntity> = emptyList()

    private var greetingTextView: TextView? = null
    private var totalUsageTextView: TextView? = null
    private var goalProgressBar: ProgressBar? = null
    private var topAppsContainer: LinearLayout? = null
    private var nextReminderTextView: TextView? = null
    private var pauseButton: Button? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (!canDrawOverlays(this)) {
            stopSelf()
            return
        }
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        prefsStore = UserPreferencesDataStore(applicationContext)

        startForegroundSafely()
        createAndAttachBubble()
        observeLocalData()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_HIDE) {
            serviceScope.launch(Dispatchers.IO) {
                prefsStore.updateFloatingBubbleEnabled(false)
            }
            stopSelf()
            return START_NOT_STICKY
        }
        if (!canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (bubbleView == null) {
            startForegroundSafely()
            createAndAttachBubble()
            observeLocalData()
        }
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (!canDrawOverlays(this)) {
            stopSelf()
            return
        }
        collapsePanel()
        repositionBubbleToSavedEdge()
    }

    override fun onDestroy() {
        serviceScope.cancel()
        breathAnimator?.cancel()
        snapAnimator?.cancel()
        collapsePanel()
        bubbleView?.let { view ->
            runCatching { windowManager.removeView(view) }
        }
        bubbleView = null
        super.onDestroy()
    }

    private fun startForegroundSafely() {
        NudgeNotificationHelper(applicationContext).ensureChannels()

        val openAppIntent = PendingIntent.getActivity(
            this,
            30_001,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val hideIntent = PendingIntent.getService(
            this,
            30_002,
            Intent(this, OverlayService::class.java).apply { action = ACTION_HIDE },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, NudgeNotificationHelper.CHANNEL_OVERLAY)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("NudgePal companion is floating")
            .setContentText("Tap Hide anytime to tuck the bubble away.")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setContentIntent(openAppIntent)
            .addAction(0, "Hide", hideIntent)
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

    private fun observeLocalData() {
        val db = NudgePalDatabase.getInstance(applicationContext)
        val todayKey = UsageSessionAggregator.formatLocalDateKey(System.currentTimeMillis())

        serviceScope.launch {
            val initial = prefsStore.preferencesFlow.first()
            currentPrefs = initial
            repositionBubbleToSavedEdge()
        }

        serviceScope.launch {
            combine(
                prefsStore.preferencesFlow,
                db.appUsageDao().observeByDate(todayKey),
                db.reminderDao().observeAll()
            ) { prefs, usage, reminders ->
                Triple(prefs, usage, reminders)
            }.collect { (prefs, usage, reminders) ->
                if (!canDrawOverlays(this@OverlayService)) {
                    stopSelf()
                    return@collect
                }
                currentPrefs = prefs
                currentUsage = usage
                currentReminders = reminders
                if (!prefs.floatingBubbleEnabled) {
                    stopSelf()
                    return@collect
                }
                updatePanelContent()
            }
        }
    }

    private fun createAndAttachBubble() {
        val sizePx = dp(BUBBLE_SIZE_DP)
        val type = overlayWindowType()
        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = computeTuckedX(currentPrefs.bubbleEdgeRight, sizePx)
            y = computeClampedY(currentPrefs.bubbleYFraction, sizePx)
        }

        val view = CompanionBubbleView(this).apply {
            contentDescription = "NudgePal floating companion bubble"
        }

        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var moved = false

        view.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    snapAnimator?.cancel()
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - initialTouchX).roundToInt()
                    val dy = (event.rawY - initialTouchY).roundToInt()
                    if (abs(dx) > touchSlop || abs(dy) > touchSlop) {
                        moved = true
                    }
                    if (moved) {
                        params.x = initialX + dx
                        params.y = (initialY + dy).coerceIn(dp(24), screenHeight() - sizePx - dp(24))
                        runCatching { windowManager.updateViewLayout(view, params) }
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (!moved) {
                        if (isPanelExpanded) collapsePanel() else expandPanel()
                    } else {
                        val edgeRight = (params.x + sizePx / 2) > (screenWidth() / 2)
                        val yFraction = (params.y.toFloat() / screenHeight().coerceAtLeast(1).toFloat())
                            .coerceIn(0.12f, 0.85f)
                        snapBubbleTo(edgeRight, computeTuckedX(edgeRight, sizePx))
                        serviceScope.launch(Dispatchers.IO) {
                            prefsStore.updateBubblePosition(edgeRight, yFraction)
                        }
                    }
                    true
                }
                else -> false
            }
        }

        bubbleParams = params
        bubbleView = view
        runCatching {
            windowManager.addView(view, params)
            startPulseAnimation(view)
        }.onFailure {
            stopSelf()
        }
    }

    private fun startPulseAnimation(view: View) {
        breathAnimator?.cancel()
        breathAnimator = ObjectAnimator.ofPropertyValuesHolder(
            view,
            PropertyValuesHolder.ofFloat(View.SCALE_X, 0.96f, 1.03f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.96f, 1.03f)
        ).apply {
            duration = 2600L
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            start()
        }
    }

    private fun snapBubbleTo(edgeRight: Boolean, targetX: Int) {
        val view = bubbleView ?: return
        val params = bubbleParams ?: return
        snapAnimator?.cancel()
        snapAnimator = ValueAnimator.ofInt(params.x, targetX).apply {
            duration = 260L
            interpolator = OvershootInterpolator(0.8f)
            addUpdateListener { anim ->
                params.x = anim.animatedValue as Int
                runCatching { windowManager.updateViewLayout(view, params) }
            }
            start()
        }
        currentPrefs = currentPrefs.copy(bubbleEdgeRight = edgeRight)
    }

    private fun repositionBubbleToSavedEdge() {
        val view = bubbleView ?: return
        val params = bubbleParams ?: return
        val sizePx = dp(BUBBLE_SIZE_DP)
        params.x = computeTuckedX(currentPrefs.bubbleEdgeRight, sizePx)
        params.y = computeClampedY(currentPrefs.bubbleYFraction, sizePx)
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    private fun expandPanel() {
        if (isPanelExpanded || !canDrawOverlays(this)) return
        val panelWidth = (screenWidth() - dp(32)).coerceAtMost(dp(300))

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(16))
            background = GradientDrawable().apply {
                cornerRadius = dp(24).toFloat()
                setColor(Color.parseColor("#FFFCF7"))
                setStroke(dp(1), Color.parseColor("#E3DACD"))
            }
            elevation = dp(10).toFloat()
        }

        // Header Row: Greeting + Close button
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        greetingTextView = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#1E3234"))
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val closeBtn = TextView(this).apply {
            text = "✕"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setTextColor(Color.parseColor("#6B7774"))
            setPadding(dp(12), dp(8), dp(8), dp(8))
            contentDescription = "Collapse companion panel"
            setOnClickListener { collapsePanel() }
        }
        header.addView(greetingTextView)
        header.addView(closeBtn)
        card.addView(header)

        // Daily screen-time total vs goal
        totalUsageTextView = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTextColor(Color.parseColor("#2A8C82"))
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(8), 0, dp(4))
        }
        card.addView(totalUsageTextView)

        goalProgressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(8)
            ).apply { bottomMargin = dp(10) }
        }
        card.addView(goalProgressBar)

        // Top 3 apps container
        val appsLabel = TextView(this).apply {
            text = "Top apps today"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTextColor(Color.parseColor("#6B7774"))
            typeface = Typeface.DEFAULT_BOLD
        }
        card.addView(appsLabel)

        topAppsContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(4), 0, dp(8))
        }
        card.addView(topAppsContainer)

        // Next reminder
        nextReminderTextView = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(Color.parseColor("#394B49"))
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(Color.parseColor("#EEF5F3"))
            }
        }
        card.addView(nextReminderTextView)

        // Action Buttons Row 1: Schedule & Pause Coaching
        val row1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        }
        val scheduleBtn = buildPanelButton("Schedule", primary = true) {
            collapsePanel()
            openMainApp(NudgeNotificationHelper.ROUTE_SCHEDULE)
        }
        pauseButton = buildPanelButton("Pause", primary = false) {
            val todayKey = UsageSessionAggregator.formatLocalDateKey(System.currentTimeMillis())
            val next = !currentPrefs.coachingPausedToday
            serviceScope.launch(Dispatchers.IO) {
                prefsStore.updateCoachingPaused(next, todayKey)
            }
        }
        row1.addView(scheduleBtn, LinearLayout.LayoutParams(0, dp(44), 1f).apply { rightMargin = dp(6) })
        row1.addView(pauseButton, LinearLayout.LayoutParams(0, dp(44), 1f))
        card.addView(row1)

        // Action Buttons Row 2: Open App & Hide Bubble
        val row2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6) }
        }
        val openBtn = buildPanelButton("Open App", primary = false) {
            collapsePanel()
            openMainApp(null)
        }
        val hideBtn = buildPanelButton("Hide Bubble", primary = false) {
            serviceScope.launch(Dispatchers.IO) {
                prefsStore.updateFloatingBubbleEnabled(false)
            }
            stopSelf()
        }
        row2.addView(openBtn, LinearLayout.LayoutParams(0, dp(44), 1f).apply { rightMargin = dp(6) })
        row2.addView(hideBtn, LinearLayout.LayoutParams(0, dp(44), 1f))
        card.addView(row2)

        val params = WindowManager.LayoutParams(
            panelWidth,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
        }

        card.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_OUTSIDE) {
                collapsePanel()
                true
            } else {
                false
            }
        }

        panelView = card
        panelParams = params
        updatePanelContent()
        runCatching {
            windowManager.addView(card, params)
            isPanelExpanded = true
        }
    }

    private fun collapsePanel() {
        panelView?.let { view ->
            runCatching { windowManager.removeView(view) }
        }
        panelView = null
        panelParams = null
        isPanelExpanded = false
    }

    private fun updatePanelContent() {
        if (panelView == null) return

        val totalMinutes = (currentUsage.sumOf { it.usageDurationMillis } / 60_000L).toInt()
        val goalMinutes = currentPrefs.dailyGoalMinutes.coerceAtLeast(30)
        val pct = ((totalMinutes.toFloat() / goalMinutes.toFloat()) * 100f).roundToInt().coerceIn(0, 100)

        greetingTextView?.text = CompanionEngine.greeting(
            personality = currentPrefs.personality,
            userName = currentPrefs.userName,
            daysUnderGoal = 0,
            coachingPaused = currentPrefs.coachingPausedToday
        )
        totalUsageTextView?.text = "Today: ${TaperPlanner.formatDuration(totalMinutes)} / ${TaperPlanner.formatDuration(goalMinutes)}"
        goalProgressBar?.progress = pct

        topAppsContainer?.let { container ->
            container.removeAllViews()
            val top3 = currentUsage.sortedByDescending { it.usageDurationMillis }.take(3)
            if (top3.isEmpty()) {
                container.addView(TextView(this).apply {
                    text = "No foreground app usage recorded today."
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    setTextColor(Color.parseColor("#6B7774"))
                })
            } else {
                top3.forEach { app ->
                    val mins = (app.usageDurationMillis / 60_000L).toInt()
                    container.addView(TextView(this).apply {
                        text = "• ${app.appName}: ${TaperPlanner.formatDuration(mins)}"
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                        setTextColor(Color.parseColor("#1E3234"))
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    })
                }
            }
        }

        val next = currentReminders
            .filter { it.isEnabled && !it.isCompletedToday }
            .minByOrNull { it.sortMinutes }
        nextReminderTextView?.text = if (next != null) {
            "Next: ${next.title} (${next.formattedTime})"
        } else {
            "No upcoming reminders scheduled."
        }

        pauseButton?.text = if (currentPrefs.coachingPausedToday) "Resume" else "Pause"
    }

    private fun buildPanelButton(label: String, primary: Boolean, onClick: () -> Unit): Button {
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

    private fun openMainApp(route: String?) {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (route != null) {
                putExtra(NudgeNotificationHelper.EXTRA_OPEN_ROUTE, route)
            }
        }
        startActivity(intent)
    }

    /**
     * Computes X so ~38% of the bubble remains visibly peeking from the chosen screen edge.
     */
    private fun computeTuckedX(edgeRight: Boolean, sizePx: Int): Int {
        val visiblePx = (sizePx * VISIBLE_EDGE_FRACTION).roundToInt()
        return if (edgeRight) {
            screenWidth() - visiblePx
        } else {
            -(sizePx - visiblePx)
        }
    }

    private fun computeClampedY(yFraction: Float, sizePx: Int): Int {
        val raw = (screenHeight() * yFraction.coerceIn(0.12f, 0.85f)).roundToInt()
        return raw.coerceIn(dp(48), (screenHeight() - sizePx - dp(48)).coerceAtLeast(dp(48)))
    }

    private fun screenWidth(): Int = resources.displayMetrics.widthPixels
    private fun screenHeight(): Int = resources.displayMetrics.heightPixels

    private fun dp(value: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        value.toFloat(),
        resources.displayMetrics
    ).roundToInt()

    private fun overlayWindowType(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
    }

    /**
     * Lightweight native View matching NudgePal's cream & coral headphone pebble companion.
     */
    private class CompanionBubbleView(context: Context) : View(context) {
        private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val bandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            color = Color.parseColor("#DC7654")
        }
        private val cupPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#DC7654")
        }
        private val facePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E3234")
            style = Paint.Style.FILL
        }
        private val mouthPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E3234")
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.parseColor("#332A8C82")
        }
        private val rect = RectF()

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            val cx = w / 2f
            val cy = h / 2f

            canvas.drawCircle(cx, cy, w * 0.48f, ringPaint)

            val headW = w * 0.64f
            val headH = h * 0.58f
            val left = cx - headW / 2f
            val top = cy - headH / 2f + h * 0.03f

            bandPaint.strokeWidth = w * 0.06f
            rect.set(cx - headW * 0.55f, top - headH * 0.14f, cx + headW * 0.55f, top + headH * 0.80f)
            canvas.drawArc(rect, 190f, 160f, false, bandPaint)

            val cupW = w * 0.11f
            val cupH = h * 0.20f
            rect.set(left - cupW * 0.6f, cy - cupH * 0.3f, left + cupW * 0.4f, cy + cupH * 0.7f)
            canvas.drawRoundRect(rect, cupW / 2f, cupW / 2f, cupPaint)
            rect.set(left + headW - cupW * 0.4f, cy - cupH * 0.3f, left + headW + cupW * 0.6f, cy + cupH * 0.7f)
            canvas.drawRoundRect(rect, cupW / 2f, cupW / 2f, cupPaint)

            bodyPaint.shader = LinearGradient(
                0f, top, 0f, top + headH,
                Color.parseColor("#FFF8EC"),
                Color.parseColor("#F3E2CA"),
                Shader.TileMode.CLAMP
            )
            rect.set(left, top, left + headW, top + headH)
            canvas.drawRoundRect(rect, headW * 0.46f, headH * 0.50f, bodyPaint)

            val eyeY = top + headH * 0.45f
            val eyeDx = headW * 0.21f
            val eyeR = w * 0.042f
            canvas.drawCircle(cx - eyeDx, eyeY, eyeR, facePaint)
            canvas.drawCircle(cx + eyeDx, eyeY, eyeR, facePaint)

            mouthPaint.strokeWidth = w * 0.036f
            rect.set(cx - w * 0.08f, eyeY + h * 0.03f, cx + w * 0.08f, eyeY + h * 0.16f)
            canvas.drawArc(rect, 20f, 140f, false, mouthPaint)
        }
    }

    companion object {
        const val ACTION_HIDE = "com.example.nudgepal.ACTION_HIDE_OVERLAY"
        private const val FOREGROUND_NOTIFICATION_ID = 40_001
        private const val BUBBLE_SIZE_DP = 56
        private const val VISIBLE_EDGE_FRACTION = 0.38f

        fun canDrawOverlays(context: Context): Boolean = Settings.canDrawOverlays(context)

        fun overlaySettingsIntent(context: Context): Intent {
            return Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
                data = Uri.parse("package:${context.packageName}")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
        }

        fun startIfPermitted(context: Context): Boolean {
            if (!canDrawOverlays(context)) return false
            val intent = Intent(context, OverlayService::class.java)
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
                context.stopService(Intent(context, OverlayService::class.java))
            }
        }
    }
}
