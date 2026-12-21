package com.nudgepal.app

import com.nudgepal.app.service.MonitorService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Stage9HardeningUnitTest {

    @Test
    fun pauseCooldownIsPerPackageAndAppADoesNotSuppressAppB() {
        val timestamps = mutableMapOf<String, Long>()
        val appA = "com.example.social"
        val appB = "com.example.video"
        val t0 = 100_000L

        assertTrue(MonitorService.isPauseCooldownElapsed(timestamps, appA, t0))
        assertTrue(MonitorService.isPauseCooldownElapsed(timestamps, appB, t0))

        MonitorService.recordPauseShownInMap(timestamps, appA, t0)

        // App A is suppressed during the 10s cooldown window.
        assertFalse(MonitorService.isPauseCooldownElapsed(timestamps, appA, t0 + 3_000L))
        // App B is NOT suppressed by App A's pause.
        assertTrue(MonitorService.isPauseCooldownElapsed(timestamps, appB, t0 + 3_000L))

        // Recording App B does not affect App A's cooldown timestamp.
        MonitorService.recordPauseShownInMap(timestamps, appB, t0 + 4_000L)
        assertEquals(t0, timestamps[appA])
        assertEquals(t0 + 4_000L, timestamps[appB])

        // App A becomes eligible again once its own cooldown expires, while App B is still cooling down.
        assertTrue(MonitorService.isPauseCooldownElapsed(timestamps, appA, t0 + MonitorService.PAUSE_COOLDOWN_MS))
        assertFalse(MonitorService.isPauseCooldownElapsed(timestamps, appB, t0 + MonitorService.PAUSE_COOLDOWN_MS))

        // App B becomes eligible once its own cooldown expires.
        assertTrue(MonitorService.isPauseCooldownElapsed(timestamps, appB, t0 + 4_000L + MonitorService.PAUSE_COOLDOWN_MS))
    }
}
