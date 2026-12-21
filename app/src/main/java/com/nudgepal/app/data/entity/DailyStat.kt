package com.nudgepal.app.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "daily_stats")
data class DailyStat(
    @PrimaryKey
    val date: String,
    val totalMin: Int,
    val pickups: Int,
    val perAppJson: String,
    val goalMet: Boolean,
    val isFinalized: Boolean = true,
    val screenInteractiveMillis: Long = 0L
)
