package com.nudgepal.app.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "nudge_logs")
data class NudgeLog(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val timestamp: Long,
    val packageName: String,
    val level: Int,
    val messageId: String,
    val userResponse: String
) {
    companion object {
        const val RESPONSE_SENT = "sent"
        const val RESPONSE_FOLLOWED = "followed"
        const val RESPONSE_SNOOZED = "snoozed"
        const val RESPONSE_DISMISSED = "dismissed"
    }
}
