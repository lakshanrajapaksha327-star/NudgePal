package com.nudgepal.app.data.repository

import com.nudgepal.app.data.dao.ReminderDao
import com.nudgepal.app.data.entity.Reminder
import kotlinx.coroutines.flow.Flow

class ReminderRepository(
    private val reminderDao: ReminderDao
) {
    fun observeAll(): Flow<List<Reminder>> = reminderDao.observeAll()

    suspend fun getAll(): List<Reminder> = reminderDao.getAll()

    suspend fun getById(id: Long): Reminder? = reminderDao.getById(id)

    suspend fun getEnabled(): List<Reminder> = reminderDao.getEnabled()

    suspend fun upsert(reminder: Reminder): Long = reminderDao.upsert(reminder)

    suspend fun markCompleted(id: Long, dateKey: String) {
        reminderDao.markCompleted(id, dateKey)
    }

    suspend fun setEnabled(id: Long, enabled: Boolean) {
        reminderDao.setEnabled(id, enabled)
    }

    suspend fun deleteById(id: Long) {
        reminderDao.deleteById(id)
    }
}
