package com.nudgepal.app.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.nudgepal.app.data.entity.PauseLog
import kotlinx.coroutines.flow.Flow

@Dao
interface PauseLogDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: PauseLog): Long

    @Query("SELECT COUNT(*) FROM pause_logs WHERE dateKey = :dateKey")
    fun observeCountForDate(dateKey: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM pause_logs WHERE dateKey = :dateKey")
    suspend fun getCountForDate(dateKey: String): Int

    @Query("SELECT * FROM pause_logs ORDER BY timestamp DESC LIMIT :limit")
    fun observeRecent(limit: Int = 50): Flow<List<PauseLog>>
}
