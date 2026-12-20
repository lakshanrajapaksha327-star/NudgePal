package com.nudgepal.app.util

import android.content.Context
import android.content.Intent
import com.nudgepal.app.AppContainer
import com.nudgepal.app.data.datastore.UserSettings
import com.nudgepal.app.data.entity.AppLimit
import com.nudgepal.app.data.entity.DailyStat
import com.nudgepal.app.data.entity.NudgeLog
import com.nudgepal.app.data.entity.PauseLog
import com.nudgepal.app.data.entity.Reminder
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject

/**
 * Exports all local NudgePal data to a portable JSON string using org.json (no extra libraries).
 */
object DataExporter {

    suspend fun exportJson(container: AppContainer): String {
        val settings = container.preferencesStore.settingsFlow.first()
        val stats = container.dailyStatRepository.getRecentStats(365)
        val limits = container.appLimitRepository.getAll()
        val reminders = container.reminderRepository.getAll()
        val nudgeLogs = container.nudgeLogRepository.getRecent(500)
        val pauseLogs = container.pauseLogRepository.observeRecent(500).first()
        return buildJsonString(settings, stats, limits, reminders, nudgeLogs, pauseLogs)
    }

    fun buildJsonString(
        settings: UserSettings,
        stats: List<DailyStat>,
        limits: List<AppLimit>,
        reminders: List<Reminder>,
        nudgeLogs: List<NudgeLog>,
        pauseLogs: List<PauseLog>
    ): String {
        val root = JSONObject()
        root.put("app", "NudgePal")
        root.put("exportedAtMillis", System.currentTimeMillis())

        root.put("settings", JSONObject().apply {
            put("nickname", settings.nickname)
            put("whyChoice", settings.whyChoice.key)
            put("whyText", settings.whyText)
            put("personality", settings.personality.key)
            put("intensity", settings.intensity.key)
            put("quietStart", settings.quietStart)
            put("quietEnd", settings.quietEnd)
            put("dailyGoalMinutes", settings.dailyGoalMinutes)
            put("taperPace", settings.taperPace.key)
            put("taperTargetMinutes", settings.taperTargetMinutes)
            put("smartAutoTaper", settings.smartAutoTaper)
            put("weekendLooser", settings.weekendLooser)
            put("taperPaused", settings.taperPaused)
        })

        root.put("dailyStats", JSONArray().apply {
            stats.forEach {
                put(JSONObject().apply {
                    put("date", it.date)
                    put("totalMin", it.totalMin)
                    put("pickups", it.pickups)
                    put("goalMet", it.goalMet)
                })
            }
        })

        root.put("appLimits", JSONArray().apply {
            limits.forEach {
                put(JSONObject().apply {
                    put("packageName", it.packageName)
                    put("appName", it.appName)
                    put("dailyLimitMin", it.dailyLimitMin)
                    put("currentGoalMin", it.currentGoalMin)
                    put("taperEnabled", it.taperEnabled)
                    put("pauseEnabled", it.pauseEnabled)
                })
            }
        })

        root.put("reminders", JSONArray().apply {
            reminders.forEach {
                put(JSONObject().apply {
                    put("id", it.id)
                    put("title", it.title)
                    put("type", it.type)
                    put("timeOfDay", it.timeOfDay)
                    put("repeatDays", it.repeatDays)
                    put("oneTimeDate", it.oneTimeDate ?: "")
                    put("priority", it.priority)
                    put("enabled", it.enabled)
                    put("notes", it.notes)
                })
            }
        })

        root.put("nudgeLogs", JSONArray().apply {
            nudgeLogs.forEach {
                put(JSONObject().apply {
                    put("timestamp", it.timestamp)
                    put("packageName", it.packageName)
                    put("level", it.level)
                    put("messageId", it.messageId)
                    put("userResponse", it.userResponse)
                })
            }
        })

        root.put("pauseLogs", JSONArray().apply {
            pauseLogs.forEach {
                put(JSONObject().apply {
                    put("timestamp", it.timestamp)
                    put("dateKey", it.dateKey)
                    put("packageName", it.packageName)
                    put("outcome", it.outcome)
                    put("reflectionText", it.reflectionText)
                })
            }
        })

        return root.toString(2)
    }

    fun shareJson(context: Context, json: String, subject: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, json)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val chooser = Intent.createChooser(intent, subject).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        runCatching { context.startActivity(chooser) }
    }
}
