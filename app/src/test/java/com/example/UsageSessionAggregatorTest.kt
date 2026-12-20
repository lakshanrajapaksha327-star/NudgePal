package com.example

import com.example.platform.RawUsageEvent
import com.example.platform.UsageSessionAggregator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class UsageSessionAggregatorTest {

    private val utc = TimeZone.getTimeZone("UTC")
    private val dayStart = 1_700_006_400_000L // exact UTC midnight

    @Test
    fun `multiple activities in same app session do not double count duration or launches`() {
        val events = listOf(
            RawUsageEvent("com.social.demo", UsageSessionAggregator.EVENT_SCREEN_INTERACTIVE, dayStart + 10_000),
            RawUsageEvent("com.social.demo", UsageSessionAggregator.EVENT_ACTIVITY_RESUMED, dayStart + 20_000),
            // Second activity in same app resumed while first is active
            RawUsageEvent("com.social.demo", UsageSessionAggregator.EVENT_ACTIVITY_RESUMED, dayStart + 80_000),
            RawUsageEvent("com.social.demo", UsageSessionAggregator.EVENT_ACTIVITY_PAUSED, dayStart + 140_000),
            RawUsageEvent("com.social.demo", UsageSessionAggregator.EVENT_SCREEN_NON_INTERACTIVE, dayStart + 200_000)
        )

        val snapshot = UsageSessionAggregator.aggregate(
            events = events,
            dayStartMillis = dayStart,
            nowMillis = dayStart + 300_000,
            timeZone = utc
        )

        assertEquals(1, snapshot.apps.size)
        assertEquals(120_000L, snapshot.apps[0].usageDurationMillis)
        assertEquals(1, snapshot.apps[0].launchCount)
        // Device interactive time (190s) is tracked separately from app foreground usage (120s)
        assertEquals(190_000L, snapshot.deviceInteractiveMillis)
        assertEquals(120_000L, snapshot.totalAppUsageMillis)
    }

    @Test
    fun `switching apps closes previous session and sorts top apps descending`() {
        val events = listOf(
            RawUsageEvent("com.app.short", UsageSessionAggregator.EVENT_ACTIVITY_RESUMED, dayStart + 0),
            RawUsageEvent("com.app.long", UsageSessionAggregator.EVENT_ACTIVITY_RESUMED, dayStart + 60_000),
            RawUsageEvent("com.app.long", UsageSessionAggregator.EVENT_ACTIVITY_PAUSED, dayStart + 240_000)
        )

        val snapshot = UsageSessionAggregator.aggregate(
            events = events,
            dayStartMillis = dayStart,
            nowMillis = dayStart + 300_000,
            timeZone = utc
        )

        assertEquals(2, snapshot.apps.size)
        assertEquals("com.app.long", snapshot.apps[0].packageName)
        assertEquals(180_000L, snapshot.apps[0].usageDurationMillis)
        assertEquals("com.app.short", snapshot.apps[1].packageName)
        assertEquals(60_000L, snapshot.apps[1].usageDurationMillis)
    }

    @Test
    fun `excluded package is omitted from foreground app total`() {
        val events = listOf(
            RawUsageEvent("com.self.nudgepal", UsageSessionAggregator.EVENT_ACTIVITY_RESUMED, dayStart + 0),
            RawUsageEvent("com.self.nudgepal", UsageSessionAggregator.EVENT_ACTIVITY_PAUSED, dayStart + 120_000)
        )
        val snapshot = UsageSessionAggregator.aggregate(
            events = events,
            dayStartMillis = dayStart,
            nowMillis = dayStart + 180_000,
            excludedPackages = setOf("com.self.nudgepal"),
            timeZone = utc
        )
        assertTrue(snapshot.apps.isEmpty())
        assertEquals(0L, snapshot.totalAppUsageMillis)
    }

    @Test
    fun `empty events produce zero stats without fabricating data`() {
        val snapshot = UsageSessionAggregator.aggregate(
            events = emptyList(),
            dayStartMillis = dayStart,
            nowMillis = dayStart + 100_000,
            timeZone = utc
        )
        assertTrue(snapshot.apps.isEmpty())
        assertEquals(0L, snapshot.totalAppUsageMillis)
        assertEquals(0L, snapshot.deviceInteractiveMillis)
    }
}
