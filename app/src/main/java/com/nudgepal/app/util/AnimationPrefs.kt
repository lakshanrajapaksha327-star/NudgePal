package com.nudgepal.app.util

import android.content.Context
import android.provider.Settings

/**
 * Checks the Android system "Remove animations" accessibility preference.
 */
object AnimationPrefs {
    fun areAnimationsEnabled(context: Context): Boolean {
        val scale = runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            )
        }.getOrDefault(1f)
        return scale > 0f
    }
}
