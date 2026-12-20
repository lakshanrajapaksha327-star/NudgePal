package com.nudgepal.app.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "reminders")
data class Reminder(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val title: String,
    val type: String,
    val timeOfDay: String,
    val repeatDays: Int = ALL_DAYS_MASK,
    val oneTimeDate: String? = null,
    val priority: Boolean = false,
    val enabled: Boolean = true,
    val lastCompletedDate: String? = null,
    val notes: String = ""
) {
    companion object {
        const val DAY_MON = 1 shl 0
        const val DAY_TUE = 1 shl 1
        const val DAY_WED = 1 shl 2
        const val DAY_THU = 1 shl 3
        const val DAY_FRI = 1 shl 4
        const val DAY_SAT = 1 shl 5
        const val DAY_SUN = 1 shl 6
        const val ALL_DAYS_MASK = DAY_MON or DAY_TUE or DAY_WED or DAY_THU or DAY_FRI or DAY_SAT or DAY_SUN
    }
}
