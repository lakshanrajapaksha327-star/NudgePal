package com.nudgepal.app

import com.nudgepal.app.data.datastore.UserSettings
import com.nudgepal.app.data.entity.AppLimit
import com.nudgepal.app.data.entity.DailyStat
import com.nudgepal.app.data.entity.NudgeLog
import com.nudgepal.app.data.entity.PauseLog
import com.nudgepal.app.data.entity.Reminder
import com.nudgepal.app.util.DataExporter
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DataExporterRobolectricTest {

    @Test
    fun dataExporterProducesValidPortableJson() {
        val json = DataExporter.buildJsonString(
            settings = UserSettings(nickname = "Sam", whyText = "More reading"),
            stats = listOf(DailyStat("2026-12-20", 120, 24, "[]", true)),
            limits = listOf(AppLimit("com.example.app", "Feed", 45, 40)),
            reminders = listOf(Reminder(1, "Vitamins", "MEDICATION", "08:30")),
            nudgeLogs = listOf(NudgeLog(1, 1234L, "com.example.app", 1, "cc_softHeadsUp_0", "followed")),
            pauseLogs = listOf(PauseLog(1, 1234L, "2026-12-20", "com.example.app", "breather", "Need a stretch"))
        )
        assertTrue(json.contains("\"NudgePal\""))
        assertTrue(json.contains("\"dailyStats\""))
        assertTrue(json.contains("\"appLimits\""))
        assertTrue(json.contains("\"reminders\""))
        assertTrue(json.contains("\"nudgeLogs\""))
        assertTrue(json.contains("\"pauseLogs\""))
        assertTrue(json.contains("More reading"))
    }
}
