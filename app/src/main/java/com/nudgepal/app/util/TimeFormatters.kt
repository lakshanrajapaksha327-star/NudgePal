package com.nudgepal.app.util

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object TimeFormatters {
    private val dateKeyFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)

    fun formatDurationMinutes(totalMinutes: Int): String {
        val safe = totalMinutes.coerceAtLeast(0)
        val hours = safe / 60
        val minutes = safe % 60
        return when {
            hours > 0 && minutes > 0 -> "${hours}h ${minutes}m"
            hours > 0 -> "${hours}h"
            else -> "${minutes}m"
        }
    }

    fun formatDurationMillis(millis: Long): String {
        val safeMillis = millis.coerceAtLeast(0L)
        val totalMinutes = (safeMillis / 60_000L).toInt()
        return if (totalMinutes == 0 && safeMillis > 0L) {
            "<1m"
        } else {
            formatDurationMinutes(totalMinutes)
        }
    }

    fun formatHourMinute(hour: Int, minute: Int): String {
        val h = hour.coerceIn(0, 23)
        val m = minute.coerceIn(0, 59)
        return String.format(Locale.US, "%02d:%02d", h, m)
    }

    fun parseHourMinute(value: String, fallbackHour: Int, fallbackMinute: Int): Pair<Int, Int> {
        val parts = value.split(":")
        if (parts.size != 2) return fallbackHour to fallbackMinute
        val h = parts[0].toIntOrNull()?.takeIf { it in 0..23 } ?: return fallbackHour to fallbackMinute
        val m = parts[1].toIntOrNull()?.takeIf { it in 0..59 } ?: return fallbackHour to fallbackMinute
        return h to m
    }

    fun dateKey(date: LocalDate): String = date.format(dateKeyFormatter)

    fun todayDateKey(nowMillis: Long = System.currentTimeMillis(), zoneId: ZoneId = ZoneId.systemDefault()): String {
        return Instant.ofEpochMilli(nowMillis)
            .atZone(zoneId)
            .toLocalDate()
            .format(dateKeyFormatter)
    }

    fun startOfDayMillis(date: LocalDate, zoneId: ZoneId = ZoneId.systemDefault()): Long {
        return date.atStartOfDay(zoneId).toInstant().toEpochMilli()
    }

    fun endOfDayMillis(date: LocalDate, zoneId: ZoneId = ZoneId.systemDefault()): Long {
        return date.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli() - 1L
    }

    fun startOfLocalDayMillis(
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val date = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        return date.atStartOfDay(zoneId).toInstant().toEpochMilli()
    }

    fun isQuietHoursNow(
        startHm: String,
        endHm: String,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Boolean {
        val (sh, sm) = parseHourMinute(startHm, 22, 0)
        val (eh, em) = parseHourMinute(endHm, 7, 0)
        val now = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalTime()
        val start = LocalTime.of(sh, sm)
        val end = LocalTime.of(eh, em)
        return if (!start.isAfter(end)) {
            !now.isBefore(start) && now.isBefore(end)
        } else {
            !now.isBefore(start) || now.isBefore(end)
        }
    }

    fun localDateFromKey(key: String): LocalDate? {
        return runCatching { LocalDate.parse(key, dateKeyFormatter) }.getOrNull()
    }
}
