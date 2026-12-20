package com.nudgepal.app.domain.usage

/**
 * Pure, JVM-testable aggregator for Android UsageEvents.
 * Uses foreground/background transitions (ACTIVITY_RESUMED/PAUSED or MOVE_TO_FOREGROUND/BACKGROUND)
 * instead of UsageStatsManager.queryUsageStats daily buckets so numbers stay close to Digital Wellbeing.
 */
object UsageSessionCalculator {

    enum class RawEventKind {
        MOVE_TO_FOREGROUND,
        MOVE_TO_BACKGROUND,
        SCREEN_INTERACTIVE,
        SCREEN_NON_INTERACTIVE
    }

    data class RawUsageEvent(
        val packageName: String?,
        val timestampMillis: Long,
        val kind: RawEventKind
    )

    data class AggregatedApp(
        val packageName: String,
        val durationMillis: Long,
        val openCount: Int
    )

    data class AggregatedDay(
        val totalDurationMillis: Long,
        val totalMinutes: Int,
        val pickups: Int,
        val pickupsAreScreenInteractive: Boolean,
        val apps: List<AggregatedApp>
    )

    private const val MIN_MEANINGFUL_SESSION_MS = 1_000L

    fun aggregate(
        events: List<RawUsageEvent>,
        dayStartMillis: Long,
        nowMillis: Long,
        excludedPackages: Set<String>
    ): AggregatedDay {
        if (events.isEmpty() || nowMillis <= dayStartMillis) {
            return AggregatedDay(
                totalDurationMillis = 0L,
                totalMinutes = 0,
                pickups = 0,
                pickupsAreScreenInteractive = false,
                apps = emptyList()
            )
        }

        val sorted = events
            .filter { it.timestampMillis in dayStartMillis..nowMillis }
            .sortedBy { it.timestampMillis }

        val durationByPkg = mutableMapOf<String, Long>()
        val opensByPkg = mutableMapOf<String, Int>()
        var screenInteractiveCount = 0
        var activePkg: String? = null
        var activeStartMillis = 0L

        fun closeActiveSession(endMillis: Long) {
            val pkg = activePkg ?: return
            val elapsed = (endMillis - activeStartMillis).coerceAtLeast(0L)
            if (elapsed >= MIN_MEANINGFUL_SESSION_MS && pkg !in excludedPackages) {
                durationByPkg[pkg] = (durationByPkg[pkg] ?: 0L) + elapsed
            }
            activePkg = null
            activeStartMillis = 0L
        }

        for (event in sorted) {
            when (event.kind) {
                RawEventKind.SCREEN_INTERACTIVE -> {
                    screenInteractiveCount++
                }
                RawEventKind.SCREEN_NON_INTERACTIVE -> {
                    closeActiveSession(event.timestampMillis)
                }
                RawEventKind.MOVE_TO_FOREGROUND -> {
                    val pkg = event.packageName?.takeIf { it.isNotBlank() } ?: continue
                    if (pkg == activePkg) continue

                    // Switching directly to another app closes the previous active session.
                    if (activePkg != null) {
                        closeActiveSession(event.timestampMillis)
                    }

                    if (pkg in excludedPackages) {
                        activePkg = null
                        activeStartMillis = 0L
                    } else {
                        activePkg = pkg
                        activeStartMillis = event.timestampMillis
                        opensByPkg[pkg] = (opensByPkg[pkg] ?: 0) + 1
                    }
                }
                RawEventKind.MOVE_TO_BACKGROUND -> {
                    val pkg = event.packageName?.takeIf { it.isNotBlank() } ?: continue
                    if (pkg == activePkg) {
                        closeActiveSession(event.timestampMillis)
                    }
                }
            }
        }

        // If an app is still open at query time, count up to nowMillis.
        if (activePkg != null) {
            closeActiveSession(nowMillis)
        }

        val apps = durationByPkg.entries
            .map { (pkg, duration) ->
                AggregatedApp(
                    packageName = pkg,
                    durationMillis = duration,
                    openCount = opensByPkg[pkg] ?: 1
                )
            }
            .sortedByDescending { it.durationMillis }

        val totalMillis = apps.sumOf { it.durationMillis }
        val totalOpens = apps.sumOf { it.openCount }
        val useScreenInteractive = screenInteractiveCount > 0
        val pickups = if (useScreenInteractive) screenInteractiveCount else totalOpens

        return AggregatedDay(
            totalDurationMillis = totalMillis,
            totalMinutes = (totalMillis / 60_000L).toInt(),
            pickups = pickups,
            pickupsAreScreenInteractive = useScreenInteractive,
            apps = apps
        )
    }
}
