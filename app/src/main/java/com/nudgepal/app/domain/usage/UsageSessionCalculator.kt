package com.nudgepal.app.domain.usage

/**
 * Pure, JVM-testable aggregator for Android UsageEvents.
 * Handles:
 * - Sessions that started before [dayStartMillis] (crossing midnight) without losing their in-day slice.
 * - Distinct tracking of foreground app usage duration vs actual device screen-interactive duration.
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
        val apps: List<AggregatedApp>,
        val screenInteractiveDurationMillis: Long = 0L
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
                apps = emptyList(),
                screenInteractiveDurationMillis = 0L
            )
        }

        // Keep pre-midnight events up to nowMillis so ongoing foreground/screen sessions carry across midnight.
        val sorted = events
            .filter { it.timestampMillis <= nowMillis }
            .sortedBy { it.timestampMillis }

        val durationByPkg = mutableMapOf<String, Long>()
        val opensByPkg = mutableMapOf<String, Int>()
        var screenInteractiveCount = 0
        var activePkg: String? = null
        var activeStartMillis = 0L
        var screenOn = false
        var screenOnStartMillis = 0L
        var totalScreenInteractiveMillis = 0L

        fun closeActiveSession(endMillis: Long) {
            val pkg = activePkg ?: return
            val clampedStart = maxOf(activeStartMillis, dayStartMillis)
            val clampedEnd = minOf(endMillis, nowMillis)
            val elapsed = (clampedEnd - clampedStart).coerceAtLeast(0L)
            if (elapsed >= MIN_MEANINGFUL_SESSION_MS && pkg !in excludedPackages) {
                durationByPkg[pkg] = (durationByPkg[pkg] ?: 0L) + elapsed
                // Count a midnight-carried session as at least 1 open in today's window if not yet counted.
                if ((opensByPkg[pkg] ?: 0) == 0) {
                    opensByPkg[pkg] = 1
                }
            }
            activePkg = null
            activeStartMillis = 0L
        }

        fun closeScreenSession(endMillis: Long) {
            if (!screenOn) return
            val clampedStart = maxOf(screenOnStartMillis, dayStartMillis)
            val clampedEnd = minOf(endMillis, nowMillis)
            val elapsed = (clampedEnd - clampedStart).coerceAtLeast(0L)
            totalScreenInteractiveMillis += elapsed
            screenOn = false
            screenOnStartMillis = 0L
        }

        for (event in sorted) {
            val inDayWindow = event.timestampMillis >= dayStartMillis
            when (event.kind) {
                RawEventKind.SCREEN_INTERACTIVE -> {
                    if (inDayWindow) {
                        screenInteractiveCount++
                    }
                    if (!screenOn) {
                        screenOn = true
                        screenOnStartMillis = event.timestampMillis
                    }
                }
                RawEventKind.SCREEN_NON_INTERACTIVE -> {
                    closeActiveSession(event.timestampMillis)
                    closeScreenSession(event.timestampMillis)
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
                        if (inDayWindow) {
                            opensByPkg[pkg] = (opensByPkg[pkg] ?: 0) + 1
                        }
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

        // If an app or screen is still active at query end (nowMillis), count up to nowMillis.
        if (activePkg != null) {
            closeActiveSession(nowMillis)
        }
        if (screenOn) {
            closeScreenSession(nowMillis)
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
            apps = apps,
            screenInteractiveDurationMillis = totalScreenInteractiveMillis
        )
    }
}
