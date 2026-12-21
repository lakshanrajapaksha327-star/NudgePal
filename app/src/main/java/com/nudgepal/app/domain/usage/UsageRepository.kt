package com.nudgepal.app.domain.usage

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Process
import android.provider.Settings
import com.nudgepal.app.data.entity.DailyStat
import com.nudgepal.app.util.TimeFormatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class UsageRepository(
    private val context: Context
) {
    private val cacheLock = Any()
    private var cachedSnapshot: TodayUsageSnapshot? = null
    private var cachedAtMillis: Long = 0L

    fun hasUsageAccess(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun usageAccessSettingsIntent(): Intent {
        return Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
    }

    suspend fun getTodayUsage(forceRefresh: Boolean = false): UsageLoadResult = withContext(Dispatchers.IO) {
        if (!hasUsageAccess()) {
            synchronized(cacheLock) {
                cachedSnapshot = null
                cachedAtMillis = 0L
            }
            return@withContext UsageLoadResult.PermissionDenied
        }

        val now = System.currentTimeMillis()
        val today = java.time.Instant.ofEpochMilli(now).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
        val todayKey = TimeFormatters.dateKey(today)
        if (!forceRefresh) {
            synchronized(cacheLock) {
                val cached = cachedSnapshot
                if (cached != null && (now - cachedAtMillis) < CACHE_TTL_MILLIS &&
                    cached.dateKey == todayKey
                ) {
                    return@withContext if (cached.hasData) UsageLoadResult.Success(cached) else UsageLoadResult.NoDataYet
                }
            }
        }

        val dayStart = TimeFormatters.startOfDayMillis(today)
        val result = queryUsageForWindow(
            dateKey = todayKey,
            dayStart = dayStart,
            windowEnd = now,
            isFinalized = false
        )
        if (result is UsageLoadResult.Success) {
            synchronized(cacheLock) {
                cachedSnapshot = result.snapshot
                cachedAtMillis = now
            }
        } else if (result is UsageLoadResult.NoDataYet) {
            synchronized(cacheLock) {
                cachedSnapshot = TodayUsageSnapshot(
                    dateKey = todayKey,
                    totalMinutes = 0,
                    totalDurationMillis = 0L,
                    pickups = 0,
                    pickupsAreScreenInteractive = false,
                    apps = emptyList(),
                    capturedAtMillis = now,
                    screenInteractiveDurationMillis = 0L,
                    isFinalized = false
                )
                cachedAtMillis = now
            }
        }
        result
    }

    suspend fun getUsageForDate(
        date: java.time.LocalDate,
        isFinalized: Boolean
    ): UsageLoadResult = withContext(Dispatchers.IO) {
        if (!hasUsageAccess()) return@withContext UsageLoadResult.PermissionDenied
        val dayStart = TimeFormatters.startOfDayMillis(date)
        val dayEnd = TimeFormatters.endOfDayMillis(date)
        val now = System.currentTimeMillis()
        val windowEnd = minOf(dayEnd, now)
        if (windowEnd <= dayStart) return@withContext UsageLoadResult.NoDataYet
        queryUsageForWindow(
            dateKey = TimeFormatters.dateKey(date),
            dayStart = dayStart,
            windowEnd = windowEnd,
            isFinalized = isFinalized
        )
    }

    private fun queryUsageForWindow(
        dateKey: String,
        dayStart: Long,
        windowEnd: Long,
        isFinalized: Boolean
    ): UsageLoadResult {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return UsageLoadResult.Error("Usage service unavailable on this device.")

        // Query a 2-hour buffer before midnight so sessions crossing midnight are clamped accurately.
        val queryStart = (dayStart - MIDNIGHT_LOOKBACK_MS).coerceAtLeast(0L)
        val rawEvents = try {
            val usageEvents = usm.queryEvents(queryStart, windowEnd)
            val buffer = mutableListOf<UsageSessionCalculator.RawUsageEvent>()
            val event = UsageEvents.Event()
            while (usageEvents.hasNextEvent()) {
                usageEvents.getNextEvent(event)
                val kind = mapEventType(event.eventType) ?: continue
                buffer.add(
                    UsageSessionCalculator.RawUsageEvent(
                        packageName = event.packageName,
                        timestampMillis = event.timeStamp,
                        kind = kind
                    )
                )
            }
            buffer
        } catch (e: SecurityException) {
            return UsageLoadResult.PermissionDenied
        } catch (e: Exception) {
            return UsageLoadResult.Error(e.localizedMessage ?: "Unable to read usage events.")
        }

        val excluded = buildExcludedPackages()
        val aggregated = UsageSessionCalculator.aggregate(
            events = rawEvents,
            dayStartMillis = dayStart,
            nowMillis = windowEnd,
            excludedPackages = excluded
        )

        val launcherMetadata = loadLauncherAppMetadata()
        val resolvedApps = aggregated.apps.map { item ->
            val meta = launcherMetadata[item.packageName]
            AppUsageItem(
                packageName = item.packageName,
                appName = meta?.label ?: fallbackAppName(item.packageName),
                durationMillis = item.durationMillis,
                openCount = item.openCount,
                icon = meta?.icon
            )
        }

        val snapshot = TodayUsageSnapshot(
            dateKey = dateKey,
            totalMinutes = aggregated.totalMinutes,
            totalDurationMillis = aggregated.totalDurationMillis,
            pickups = aggregated.pickups,
            pickupsAreScreenInteractive = aggregated.pickupsAreScreenInteractive,
            apps = resolvedApps,
            capturedAtMillis = windowEnd,
            screenInteractiveDurationMillis = aggregated.screenInteractiveDurationMillis,
            isFinalized = isFinalized
        )

        return if (snapshot.hasData) UsageLoadResult.Success(snapshot) else UsageLoadResult.NoDataYet
    }

    fun toDailyStatEntity(
        snapshot: TodayUsageSnapshot,
        dailyGoalMinutes: Int,
        isFinalized: Boolean = snapshot.isFinalized
    ): DailyStat {
        val array = JSONArray()
        snapshot.apps.forEach { app ->
            array.put(
                JSONObject().apply {
                    put("pkg", app.packageName)
                    put("name", app.appName)
                    put("min", app.usedMinutes)
                    put("opens", app.openCount)
                }
            )
        }
        return DailyStat(
            date = snapshot.dateKey,
            totalMin = snapshot.totalMinutes,
            pickups = snapshot.pickups,
            perAppJson = array.toString(),
            goalMet = snapshot.totalMinutes <= dailyGoalMinutes,
            isFinalized = isFinalized,
            screenInteractiveMillis = snapshot.screenInteractiveDurationMillis
        )
    }

    private fun mapEventType(eventType: Int): UsageSessionCalculator.RawEventKind? {
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                eventType == UsageEvents.Event.ACTIVITY_RESUMED ->
                UsageSessionCalculator.RawEventKind.MOVE_TO_FOREGROUND
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                eventType == UsageEvents.Event.ACTIVITY_PAUSED ->
                UsageSessionCalculator.RawEventKind.MOVE_TO_BACKGROUND
            eventType == @Suppress("DEPRECATION") UsageEvents.Event.MOVE_TO_FOREGROUND ->
                UsageSessionCalculator.RawEventKind.MOVE_TO_FOREGROUND
            eventType == @Suppress("DEPRECATION") UsageEvents.Event.MOVE_TO_BACKGROUND ->
                UsageSessionCalculator.RawEventKind.MOVE_TO_BACKGROUND
            eventType == UsageEvents.Event.SCREEN_INTERACTIVE ->
                UsageSessionCalculator.RawEventKind.SCREEN_INTERACTIVE
            eventType == UsageEvents.Event.SCREEN_NON_INTERACTIVE ->
                UsageSessionCalculator.RawEventKind.SCREEN_NON_INTERACTIVE
            else -> null
        }
    }

    private fun buildExcludedPackages(): Set<String> {
        val excluded = mutableSetOf(
            context.packageName,
            "com.android.systemui",
            "android",
            "com.google.android.apps.nexuslauncher",
            "com.android.launcher",
            "com.android.launcher3"
        )
        val homeIntent = Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_HOME) }
        val homeResolve = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.resolveActivity(homeIntent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
        }
        homeResolve?.activityInfo?.packageName?.let { excluded.add(it) }
        return excluded
    }

    private data class LauncherMeta(val label: String, val icon: Drawable?)

    private fun loadLauncherAppMetadata(): Map<String, LauncherMeta> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) }
        val resolves = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }
        val map = mutableMapOf<String, LauncherMeta>()
        for (info in resolves) {
            val pkg = info.activityInfo?.packageName ?: continue
            if (pkg in map) continue
            val label = runCatching { info.loadLabel(pm).toString() }.getOrNull()
                ?.takeIf { it.isNotBlank() } ?: fallbackAppName(pkg)
            val icon = runCatching { info.loadIcon(pm) }.getOrNull()
            map[pkg] = LauncherMeta(label = label, icon = icon)
        }
        return map
    }

    private fun fallbackAppName(packageName: String): String {
        val last = packageName.substringAfterLast('.')
        return last.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
    }

    data class InstalledAppInfo(
        val packageName: String,
        val appName: String,
        val icon: Drawable?
    )

    suspend fun getInstalledLaunchableApps(): List<InstalledAppInfo> = withContext(Dispatchers.IO) {
        loadLauncherAppMetadata()
            .filterKeys { it != context.packageName }
            .map { (pkg, meta) ->
                InstalledAppInfo(
                    packageName = pkg,
                    appName = meta.label,
                    icon = meta.icon
                )
            }
            .sortedBy { it.appName.lowercase() }
    }

    fun getAppName(packageName: String): String {
        val pm = context.packageManager
        return runCatching {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(packageName, 0)
            }
            pm.getApplicationLabel(info).toString()
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: fallbackAppName(packageName)
    }

    companion object {
        const val CACHE_TTL_MILLIS = 30_000L
        const val MIDNIGHT_LOOKBACK_MS = 2L * 60L * 60L * 1000L
    }
}
