package com.nudgepal.app.data.repository

import com.nudgepal.app.data.dao.PauseLogDao
import com.nudgepal.app.data.entity.PauseLog
import kotlinx.coroutines.flow.Flow

class PauseLogRepository(
    private val pauseLogDao: PauseLogDao
) {
    fun observeCountForDate(dateKey: String): Flow<Int> = pauseLogDao.observeCountForDate(dateKey)

    suspend fun getCountForDate(dateKey: String): Int = pauseLogDao.getCountForDate(dateKey)

    fun observeRecent(limit: Int = 50): Flow<List<PauseLog>> = pauseLogDao.observeRecent(limit)

    suspend fun insert(log: PauseLog): Long = pauseLogDao.insert(log)
}
