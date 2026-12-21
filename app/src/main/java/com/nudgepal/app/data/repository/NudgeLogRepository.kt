package com.nudgepal.app.data.repository

import com.nudgepal.app.data.dao.NudgeLogDao
import com.nudgepal.app.data.entity.NudgeLog
import kotlinx.coroutines.flow.Flow

class NudgeLogRepository(
    private val nudgeLogDao: NudgeLogDao
) {
    fun observeRecent(limit: Int = 50): Flow<List<NudgeLog>> = nudgeLogDao.observeRecent(limit)

    suspend fun insert(log: NudgeLog): Long = nudgeLogDao.insert(log)

    suspend fun updateResponse(id: Long, response: String) {
        nudgeLogDao.updateResponse(id, response)
    }

    suspend fun deleteById(id: Long) {
        nudgeLogDao.deleteById(id)
    }

    suspend fun getSince(sinceMillis: Long): List<NudgeLog> = nudgeLogDao.getSince(sinceMillis)

    suspend fun getRecent(limit: Int = 100): List<NudgeLog> = nudgeLogDao.getRecent(limit)
}
