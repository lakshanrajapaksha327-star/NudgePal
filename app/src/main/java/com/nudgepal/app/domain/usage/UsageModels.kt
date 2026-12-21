package com.nudgepal.app.domain.usage

import android.graphics.drawable.Drawable

data class AppUsageItem(
    val packageName: String,
    val appName: String,
    val durationMillis: Long,
    val openCount: Int,
    val icon: Drawable? = null
) {
    val usedMinutes: Int
        get() = (durationMillis / 60_000L).toInt()
}

data class TodayUsageSnapshot(
    val dateKey: String,
    val totalMinutes: Int,
    val totalDurationMillis: Long,
    val pickups: Int,
    val pickupsAreScreenInteractive: Boolean,
    val apps: List<AppUsageItem>,
    val capturedAtMillis: Long,
    val screenInteractiveDurationMillis: Long = 0L,
    val isFinalized: Boolean = false
) {
    val hasData: Boolean
        get() = totalDurationMillis >= 1_000L || apps.isNotEmpty()
}

sealed interface UsageLoadResult {
    data object PermissionDenied : UsageLoadResult
    data object NoDataYet : UsageLoadResult
    data class Success(val snapshot: TodayUsageSnapshot) : UsageLoadResult
    data class Error(val message: String) : UsageLoadResult
}
