package com.nudgepal.app.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.nudgepal.app.data.entity.NudgeLog
import kotlinx.coroutines.flow.Flow

@Dao
interface NudgeLogDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: NudgeLog): Long

    @Query("UPDATE nudge_logs SET userResponse = :response WHERE id = :id")
    suspend fun updateResponse(id: Long, response: String)

    @Query("DELETE FROM nudge_logs WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT * FROM nudge_logs WHERE timestamp >= :sinceMillis ORDER BY timestamp DESC")
    suspend fun getSince(sinceMillis: Long): List<NudgeLog>

    @Query("SELECT * FROM nudge_logs ORDER BY timestamp DESC LIMIT :limit")
    suspend fun getRecent(limit: Int = 100): List<NudgeLog>

    @Query("SELECT * FROM nudge_logs ORDER BY timestamp DESC LIMIT :limit")
    fun observeRecent(limit: Int = 50): Flow<List<NudgeLog>>
}
