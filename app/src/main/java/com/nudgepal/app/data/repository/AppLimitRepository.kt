package com.nudgepal.app.data.repository

import com.nudgepal.app.data.dao.AppLimitDao
import com.nudgepal.app.data.entity.AppLimit
import kotlinx.coroutines.flow.Flow

class AppLimitRepository(
    private val appLimitDao: AppLimitDao
) {
    fun observeAll(): Flow<List<AppLimit>> = appLimitDao.observeAll()

    suspend fun getAll(): List<AppLimit> = appLimitDao.getAll()

    suspend fun getByPackage(packageName: String): AppLimit? = appLimitDao.getByPackage(packageName)

    suspend fun upsert(limit: AppLimit) {
        appLimitDao.upsert(limit)
    }

    suspend fun deleteByPackage(packageName: String) {
        appLimitDao.deleteByPackage(packageName)
    }
}
