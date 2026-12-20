package com.nudgepal.app.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "pause_logs")
data class PauseLog(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val timestamp: Long,
    val dateKey: String,
    val packageName: String,
    val outcome: String,
    val reflectionText: String = "",
    val questionIndex: Int = -1
) {
    companion object {
        const val OUTCOME_BREATHER = "breather"
        const val OUTCOME_SNOOZED = "snoozed"
        const val OUTCOME_DONE = "done"
        const val OUTCOME_CONTINUED = "continued"
    }
}
