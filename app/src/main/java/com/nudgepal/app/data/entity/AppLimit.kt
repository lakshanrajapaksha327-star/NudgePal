package com.nudgepal.app.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "app_limits")
data class AppLimit(
    @PrimaryKey
    val packageName: String,
    val appName: String,
    val dailyLimitMin: Int,
    val currentGoalMin: Int,
    val taperEnabled: Boolean = true,
    val pauseEnabled: Boolean = true
)
