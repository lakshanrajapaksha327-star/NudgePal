package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AppUsageDao {
    @Query("SELECT * FROM app_usage WHERE date = :date ORDER BY usageDurationMillis DESC")
    fun observeByDate(date: String): Flow<List<AppUsageEntity>>

    @Query("SELECT * FROM app_usage WHERE date >= :sinceDate ORDER BY date ASC")
    fun observeSince(sinceDate: String): Flow<List<AppUsageEntity>>

    @Query("SELECT * FROM app_usage WHERE packageName = :packageName ORDER BY date ASC")
    fun observeHistoryForPackage(packageName: String): Flow<List<AppUsageEntity>>

    @Query("SELECT * FROM app_usage WHERE date = :date AND packageName = :packageName LIMIT 1")
    suspend fun getForDateAndPackage(date: String, packageName: String): AppUsageEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entries: List<AppUsageEntity>)

    @Query("DELETE FROM app_usage WHERE date = :date")
    suspend fun deleteForDate(date: String)

    @Query("DELETE FROM app_usage")
    suspend fun clearAll()
}

@Dao
interface DailyStatDao {
    @Query("SELECT * FROM daily_stats WHERE date = :date LIMIT 1")
    fun observeByDate(date: String): Flow<DailyStatEntity?>

    @Query("SELECT * FROM daily_stats ORDER BY date DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<DailyStatEntity>>

    @Query("SELECT * FROM daily_stats WHERE date >= :sinceDate ORDER BY date ASC")
    fun observeSince(sinceDate: String): Flow<List<DailyStatEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(stat: DailyStatEntity)

    @Query("DELETE FROM daily_stats")
    suspend fun clearAll()
}

@Dao
interface AppLimitDao {
    @Query("SELECT * FROM app_limits ORDER BY appName ASC")
    fun observeAll(): Flow<List<AppLimitEntity>>

    @Query("SELECT * FROM app_limits")
    suspend fun getAll(): List<AppLimitEntity>

    @Query("SELECT * FROM app_limits WHERE packageName = :packageName LIMIT 1")
    suspend fun getByPackage(packageName: String): AppLimitEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(limit: AppLimitEntity)

    @Query("DELETE FROM app_limits WHERE packageName = :packageName")
    suspend fun deleteByPackage(packageName: String)

    @Query("DELETE FROM app_limits")
    suspend fun clearAll()
}

@Dao
interface ReminderDao {
    @Query("SELECT * FROM reminders ORDER BY scheduledTime ASC, id ASC")
    fun observeAll(): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders ORDER BY scheduledTime ASC, id ASC")
    suspend fun getAll(): List<ReminderEntity>

    @Query("SELECT * FROM reminders WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ReminderEntity?

    @Query("SELECT COUNT(*) FROM reminders")
    suspend fun count(): Int

    @Query(
        "SELECT * FROM reminders WHERE LOWER(title) = LOWER(:title) AND scheduledTime = :scheduledTime AND category = :category LIMIT 1"
    )
    suspend fun findDuplicate(title: String, scheduledTime: String, category: String): ReminderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(reminder: ReminderEntity): Long

    @Update
    suspend fun update(reminder: ReminderEntity)

    @Delete
    suspend fun delete(reminder: ReminderEntity)

    @Query("DELETE FROM reminders")
    suspend fun clearAll()
}

@Dao
interface NudgeLogDao {
    @Query("SELECT * FROM nudge_logs ORDER BY timestamp DESC LIMIT :limit")
    fun observeRecent(limit: Int = 50): Flow<List<NudgeLogEntity>>

    @Query("SELECT * FROM nudge_logs WHERE timestamp >= :sinceMillis ORDER BY timestamp DESC")
    suspend fun getSince(sinceMillis: Long): List<NudgeLogEntity>

    @Query(
        "SELECT COUNT(*) FROM nudge_logs WHERE timestamp >= :dayStartMillis AND packageName = :packageName AND nudgeLevel = :level AND messageCategory != 'MEDICATION'"
    )
    suspend fun countThresholdForDay(dayStartMillis: Long, packageName: String, level: Int): Int

    @Query(
        "SELECT * FROM nudge_logs WHERE messageCategory != 'MEDICATION' AND response != 'SENT' ORDER BY timestamp DESC LIMIT :limit"
    )
    suspend fun getRecentUserResponses(limit: Int = 5): List<NudgeLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: NudgeLogEntity): Long

    @Query("UPDATE nudge_logs SET response = :response WHERE id = :id")
    suspend fun updateResponse(id: Long, response: String)

    @Query("DELETE FROM nudge_logs")
    suspend fun clearAll()
}

@Dao
interface GoalProfileDao {
    @Query("SELECT * FROM goal_profile WHERE id = 1 LIMIT 1")
    fun observe(): Flow<GoalProfileEntity?>

    @Query("SELECT * FROM goal_profile WHERE id = 1 LIMIT 1")
    suspend fun get(): GoalProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: GoalProfileEntity)

    @Query("DELETE FROM goal_profile")
    suspend fun clearAll()
}

@Dao
interface TaperProgressDao {
    @Query("SELECT * FROM taper_progress ORDER BY date DESC LIMIT 30")
    fun observeRecent(): Flow<List<TaperProgressEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(progress: TaperProgressEntity)

    @Query("DELETE FROM taper_progress")
    suspend fun clearAll()
}

@Dao
interface CompanionSettingsDao {
    @Query("SELECT * FROM companion_settings WHERE id = 1 LIMIT 1")
    fun observe(): Flow<CompanionSettingsEntity?>

    @Query("SELECT * FROM companion_settings WHERE id = 1 LIMIT 1")
    suspend fun get(): CompanionSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(settings: CompanionSettingsEntity)

    @Query("DELETE FROM companion_settings")
    suspend fun clearAll()
}

@Dao
interface ReflectionDao {
    @Query("SELECT * FROM reflections ORDER BY timestampMillis DESC")
    fun observeAll(): Flow<List<ReflectionEntryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: ReflectionEntryEntity)

    @Query("DELETE FROM reflections WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM reflections")
    suspend fun clearAll()
}
