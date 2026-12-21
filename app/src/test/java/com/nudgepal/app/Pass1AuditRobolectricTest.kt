package com.nudgepal.app

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.nudgepal.app.data.entity.Reminder
import com.nudgepal.app.domain.companion.ReminderType
import com.nudgepal.app.domain.nudge.NudgeRuntimeState
import com.nudgepal.app.domain.taper.WeeklyTaperWorker
import com.nudgepal.app.domain.usage.DailyStatWorker
import com.nudgepal.app.receiver.ExactAlarmStateReceiver
import com.nudgepal.app.util.NotificationHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Pass1AuditRobolectricTest {

    @Test
    fun notificationHelperCreatesDedicatedMedicationChannel() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val helper = NotificationHelper(context)
        helper.ensureChannels()

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val medChannel = nm.getNotificationChannel(NotificationHelper.CHANNEL_MEDICATION)
        val remChannel = nm.getNotificationChannel(NotificationHelper.CHANNEL_REMINDERS)

        assertNotNull(medChannel)
        assertNotNull(remChannel)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, medChannel.importance)
        assertFalse(medChannel.id == remChannel.id)
    }

    @Test
    fun runtimeStateIsolatesGlobalFromPerAppAndTracksReminderFired() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val state = NudgeRuntimeState(context)
        state.clearAll()

        val now = System.currentTimeMillis()
        state.recordNudgeSent("com.example.feed", level = 2, nowMillis = now)
        state.recordGlobalNudgeSent(level = 1, nowMillis = now)
        state.addExtraMinutes("com.example.feed", 5, nowMillis = now)
        state.addGlobalExtraMinutes(10, nowMillis = now)

        assertEquals(2, state.getLastLevelSent("com.example.feed", now))
        assertEquals(1, state.getGlobalLastLevelSent(now))
        assertEquals(5, state.getExtraMinutes("com.example.feed", now))
        assertEquals(10, state.getGlobalExtraMinutes(now))

        assertFalse(state.hasReminderFired(7L, "2026-12-20", "08:30"))
        state.recordReminderFired(7L, "2026-12-20", "08:30")
        assertTrue(state.hasReminderFired(7L, "2026-12-20", "08:30"))
        assertFalse(state.hasReminderFired(7L, "2026-12-20", "20:00"))
    }

    @Test
    fun failedNotificationDeliveryReturnsFalseWhenNotificationsDisabled() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        shadowOf(nm).setNotificationsEnabled(false)

        val helper = NotificationHelper(context)
        assertFalse(helper.hasNotificationPermission())
        assertFalse(
            helper.showReminderNotification(
                reminderId = 42L,
                title = "Medication",
                body = "Time for your Medication",
                isMedication = true
            )
        )
        assertFalse(
            helper.showNudgeNotification(
                packageName = NudgeRuntimeState.GLOBAL_DAILY_PKG,
                level = 1,
                messageId = "test_msg",
                logId = 1L,
                body = "Gentle check-in"
            )
        )
    }

    @Test
    fun cancelAllWorkersAndExactAlarmReceiverRunSafely() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        DailyStatWorker.cancelAll(context)
        WeeklyTaperWorker.cancelAll(context)

        val receiver = ExactAlarmStateReceiver()
        receiver.onReceive(
            context,
            Intent(AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED)
        )

        val med = Reminder(
            id = 1L,
            title = "Evening Med",
            type = ReminderType.MEDICATION.key,
            timeOfDay = "20:00",
            repeatDays = Reminder.ALL_DAYS_MASK,
            oneTimeDate = null,
            notes = "",
            priority = false,
            enabled = true
        )
        assertTrue(com.nudgepal.app.domain.reminder.ReminderScheduler.requiresExactTiming(med))
    }
}
