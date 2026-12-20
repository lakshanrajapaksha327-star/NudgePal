package com.example.platform

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import android.provider.Settings
import com.example.domain.model.HourlyUsagePoint
import java.util.Calendar
import java.util.TimeZone

data class RawUsageEvent(
    val packageName: String,
    val eventType: Int,
    val timestampMillis: Long
)

data class AppUsageSnapshotItem(
    val packageName: String,
    val appName: String,
    val usageDurationMillis: Long,
    val launchCount: Int,
    val longestSessionMillis: Long
)

data class UsageDaySnapshot(
    val dateKey: String,
    val totalAppUsageMillis: Long,
    val deviceInteractiveMillis: Long,
    val apps: List<AppUsageSnapshotItem>,
    val hourlyBreakdown: List<HourlyUsagePoint>,
    val capturedAtMillis: Long
)

sealed interface UsageTrackerResult {
    data object PermissionRequired : UsageTrackerResult
    data class Success(val snapshot: UsageDaySnapshot) : UsageTrackerResult
    data class Error(val message: String) : UsageTrackerResult
}

interface UsageTracker {
    fun hasUsageAccess(): Boolean
    fun usageAccessSettingsIntent(): Intent
    fun collectTodayUsage(nowMillis: Long = System.currentTimeMillis()): UsageTrackerResult
}

/**
 * Pure Kotlin event-session aggregator that processes UsageEvents timestamps safely
 * without double-counting multiple activities within the same application session.
 * Also tracks device screen-interactive time separately from foreground app usage.
 */
object UsageSessionAggregator {
    // Stable Android UsageEvents.Event constants
    const val EVENT_ACTIVITY_RESUMED = 1 // Also MOVE_TO_FOREGROUND
    const val EVENT_ACTIVITY_PAUSED = 2  // Also MOVE_TO_BACKGROUND
    const val EVENT_SCREEN_INTERACTIVE = 15
    const val EVENT_SCREEN_NON_INTERACTIVE = 16
    const val EVENT_ACTIVITY_STOPPED = 23

    fun localStartOfDayMillis(nowMillis: Long, timeZone: TimeZone = TimeZone.getDefault()): Long {
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun formatLocalDateKey(timeMillis: Long, timeZone: TimeZone = TimeZone.getDefault()): String {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = timeMillis }
        val y = cal.get(Calendar.YEAR)
        val m = cal.get(Calendar.MONTH) + 1
        val d = cal.get(Calendar.DAY_OF_MONTH)
        return "%04d-%02d-%02d".format(y, m, d)
    }

    fun aggregate(
        events: List<RawUsageEvent>,
        dayStartMillis: Long,
        nowMillis: Long,
        excludedPackages: Set<String> = emptySet(),
        labelResolver: (String) -> String = { pkg -> pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() } },
        timeZone: TimeZone = TimeZone.getDefault()
    ): UsageDaySnapshot {
        val safeNow = maxOf(dayStartMillis, nowMillis)
        val sorted = events
            .filter { it.timestampMillis in dayStartMillis..safeNow }
            .sortedBy { it.timestampMillis }

        val durationByPkg = mutableMapOf<String, Long>()
        val launchesByPkg = mutableMapOf<String, Int>()
        val longestByPkg = mutableMapOf<String, Long>()
        val hourlyMillis = LongArray(24)

        var activePackage: String? = null
        var activeStartMillis: Long = 0L

        var screenInteractiveStart: Long? = null
        var deviceInteractiveTotal = 0L

        fun addHourly(start: Long, end: Long) {
            var cursor = start
            while (cursor < end) {
                val cal = Calendar.getInstance(timeZone).apply { timeInMillis = cursor }
                val hour = cal.get(Calendar.HOUR_OF_DAY).coerceIn(0, 23)
                cal.set(Calendar.MINUTE, 59)
                cal.set(Calendar.SECOND, 59)
                cal.set(Calendar.MILLISECOND, 999)
                val endOfHour = minOf(end, cal.timeInMillis + 1L)
                hourlyMillis[hour] += (endOfHour - cursor).coerceAtLeast(0L)
                cursor = endOfHour
            }
        }

        fun closeActiveSession(endMillis: Long) {
            val pkg = activePackage ?: return
            val clampedEnd = endMillis.coerceAtLeast(activeStartMillis)
            val delta = (clampedEnd - activeStartMillis).coerceAtLeast(0L)
            if (delta > 0L && pkg !in excludedPackages) {
                durationByPkg[pkg] = (durationByPkg[pkg] ?: 0L) + delta
                val prevLongest = longestByPkg[pkg] ?: 0L
                if (delta > prevLongest) longestByPkg[pkg] = delta
                addHourly(activeStartMillis, clampedEnd)
            }
            activePackage = null
            activeStartMillis = 0L
        }

        for (ev in sorted) {
            when (ev.eventType) {
                EVENT_SCREEN_INTERACTIVE -> {
                    if (screenInteractiveStart == null) {
                        screenInteractiveStart = ev.timestampMillis
                    }
                }
                EVENT_SCREEN_NON_INTERACTIVE -> {
                    screenInteractiveStart?.let { start ->
                        deviceInteractiveTotal += (ev.timestampMillis - start).coerceAtLeast(0L)
                        screenInteractiveStart = null
                    }
                    closeActiveSession(ev.timestampMillis)
                }
                EVENT_ACTIVITY_RESUMED -> {
                    val pkg = ev.packageName
                    if (pkg.isBlank()) continue
                    if (activePackage == pkg) {
                        // Multiple activities resumed within same app session — do NOT double-count or add launch!
                        continue
                    }
                    // Transitioning from another app to this app
                    if (activePackage != null) {
                        closeActiveSession(ev.timestampMillis)
                    }
                    activePackage = pkg
                    activeStartMillis = ev.timestampMillis
                    if (pkg !in excludedPackages) {
                        launchesByPkg[pkg] = (launchesByPkg[pkg] ?: 0) + 1
                    }
                    if (screenInteractiveStart == null) {
                        screenInteractiveStart = ev.timestampMillis
                    }
                }
                EVENT_ACTIVITY_PAUSED, EVENT_ACTIVITY_STOPPED -> {
                    if (activePackage == ev.packageName) {
                        closeActiveSession(ev.timestampMillis)
                    }
                }
            }
        }

        // Close any still-open foreground session / screen interval at safeNow
        if (activePackage != null) {
            closeActiveSession(safeNow)
        }
        screenInteractiveStart?.let { start ->
            deviceInteractiveTotal += (safeNow - start).coerceAtLeast(0L)
        }

        val items = durationByPkg.entries
            .filter { it.value >= 1_000L } // Ignore sub-second transient noise
            .sortedByDescending { it.value }
            .map { (pkg, dur) ->
                AppUsageSnapshotItem(
                    packageName = pkg,
                    appName = labelResolver(pkg),
                    usageDurationMillis = dur,
                    launchCount = (launchesByPkg[pkg] ?: 0).coerceAtLeast(1),
                    longestSessionMillis = longestByPkg[pkg] ?: dur
                )
            }

        val totalAppMillis = items.sumOf { it.usageDurationMillis }

        // Group into 8 readable 3-hour buckets for compact Daily Rhythm visualization
        val bucketLabels = listOf("12a", "3a", "6a", "9a", "12p", "3p", "6p", "9p")
        val hourlyPoints = bucketLabels.mapIndexed { idx, label ->
            val hStart = idx * 3
            val sumMillis = hourlyMillis[hStart] + hourlyMillis[hStart + 1] + hourlyMillis[hStart + 2]
            HourlyUsagePoint(label, (sumMillis / 60_000L).toInt())
        }

        return UsageDaySnapshot(
            dateKey = formatLocalDateKey(dayStartMillis, timeZone),
            totalAppUsageMillis = totalAppMillis,
            deviceInteractiveMillis = deviceInteractiveTotal,
            apps = items,
            hourlyBreakdown = hourlyPoints,
            capturedAtMillis = safeNow
        )
    }
}

class AndroidUsageTracker(private val context: Context) : UsageTracker {

    private val excludedSelfPackage = setOf(context.packageName)

    override fun hasUsageAccess(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
            ?: return false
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
        return if (mode == AppOpsManager.MODE_DEFAULT) {
            context.checkCallingOrSelfPermission(android.Manifest.permission.PACKAGE_USAGE_STATS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            mode == AppOpsManager.MODE_ALLOWED
        }
    }

    override fun usageAccessSettingsIntent(): Intent =
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    override fun collectTodayUsage(nowMillis: Long): UsageTrackerResult {
        if (!hasUsageAccess()) {
            return UsageTrackerResult.PermissionRequired
        }
        return try {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
                ?: return UsageTrackerResult.Error("UsageStatsManager is unavailable on this device.")

            val dayStart = UsageSessionAggregator.localStartOfDayMillis(nowMillis)
            val usageEvents = usm.queryEvents(dayStart, nowMillis)
            val rawEvents = mutableListOf<RawUsageEvent>()
            val event = UsageEvents.Event()
            while (usageEvents != null && usageEvents.hasNextEvent()) {
                usageEvents.getNextEvent(event)
                val pkg = event.packageName.orEmpty()
                rawEvents.add(
                    RawUsageEvent(
                        packageName = pkg,
                        eventType = event.eventType,
                        timestampMillis = event.timeStamp
                    )
                )
            }

            val aggregated = UsageSessionAggregator.aggregate(
                events = rawEvents,
                dayStartMillis = dayStart,
                nowMillis = nowMillis,
                excludedPackages = excludedSelfPackage,
                labelResolver = ::resolveAppLabel
            )

            // Fallback to INTERVAL_DAILY stats only if UsageEvents returned zero apps
            val finalSnapshot = if (aggregated.apps.isEmpty()) {
                val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, dayStart, nowMillis)
                    .orEmpty()
                    .filter { it.packageName !in excludedSelfPackage && it.totalTimeInForeground >= 1_000L }
                    .sortedByDescending { it.totalTimeInForeground }
                if (stats.isEmpty()) {
                    aggregated
                } else {
                    val mapped = stats.map { st ->
                        AppUsageSnapshotItem(
                            packageName = st.packageName,
                            appName = resolveAppLabel(st.packageName),
                            usageDurationMillis = st.totalTimeInForeground,
                            launchCount = 0, // UsageStats does not expose reliable launch counts without events
                            longestSessionMillis = st.totalTimeInForeground
                        )
                    }
                    aggregated.copy(
                        totalAppUsageMillis = mapped.sumOf { it.usageDurationMillis },
                        apps = mapped
                    )
                }
            } else {
                aggregated
            }

            UsageTrackerResult.Success(finalSnapshot)
        } catch (e: SecurityException) {
            UsageTrackerResult.PermissionRequired
        } catch (e: Exception) {
            UsageTrackerResult.Error(e.message ?: "Could not read device usage right now.")
        }
    }

    private fun resolveAppLabel(packageName: String): String {
        return try {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(packageName, 0)
            }
            pm.getApplicationLabel(info).toString().ifBlank { fallbackLabel(packageName) }
        } catch (_: Exception) {
            fallbackLabel(packageName)
        }
    }

    private fun fallbackLabel(packageName: String): String {
        val tail = packageName.substringAfterLast('.')
        return tail.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
            .ifBlank { packageName }
    }
}
