package com.nudgepal.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.nudgepal.app.data.dao.AppLimitDao
import com.nudgepal.app.data.dao.DailyStatDao
import com.nudgepal.app.data.dao.NudgeLogDao
import com.nudgepal.app.data.dao.PauseLogDao
import com.nudgepal.app.data.dao.ReminderDao
import com.nudgepal.app.data.entity.AppLimit
import com.nudgepal.app.data.entity.DailyStat
import com.nudgepal.app.data.entity.NudgeLog
import com.nudgepal.app.data.entity.PauseLog
import com.nudgepal.app.data.entity.Reminder

@Database(
    entities = [
        DailyStat::class,
        AppLimit::class,
        NudgeLog::class,
        Reminder::class,
        PauseLog::class
    ],
    version = 3,
    exportSchema = false
)
abstract class NudgePalDatabase : RoomDatabase() {
    abstract fun dailyStatDao(): DailyStatDao
    abstract fun appLimitDao(): AppLimitDao
    abstract fun nudgeLogDao(): NudgeLogDao
    abstract fun reminderDao(): ReminderDao
    abstract fun pauseLogDao(): PauseLogDao

    companion object {
        private const val DB_NAME = "nudgepal_local.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `app_limits` (
                        `packageName` TEXT NOT NULL,
                        `appName` TEXT NOT NULL,
                        `dailyLimitMin` INTEGER NOT NULL,
                        `currentGoalMin` INTEGER NOT NULL,
                        `taperEnabled` INTEGER NOT NULL,
                        `pauseEnabled` INTEGER NOT NULL,
                        PRIMARY KEY(`packageName`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `nudge_logs` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `timestamp` INTEGER NOT NULL,
                        `packageName` TEXT NOT NULL,
                        `level` INTEGER NOT NULL,
                        `messageId` TEXT NOT NULL,
                        `userResponse` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `reminders` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `type` TEXT NOT NULL,
                        `timeOfDay` TEXT NOT NULL,
                        `repeatDays` INTEGER NOT NULL,
                        `oneTimeDate` TEXT,
                        `priority` INTEGER NOT NULL,
                        `enabled` INTEGER NOT NULL,
                        `lastCompletedDate` TEXT,
                        `notes` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `pause_logs` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `timestamp` INTEGER NOT NULL,
                        `dateKey` TEXT NOT NULL,
                        `packageName` TEXT NOT NULL,
                        `outcome` TEXT NOT NULL,
                        `reflectionText` TEXT NOT NULL,
                        `questionIndex` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `daily_stats` ADD COLUMN `isFinalized` INTEGER NOT NULL DEFAULT 1"
                )
                db.execSQL(
                    "ALTER TABLE `daily_stats` ADD COLUMN `screenInteractiveMillis` INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        @Volatile
        private var instance: NudgePalDatabase? = null

        fun getInstance(context: Context): NudgePalDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    NudgePalDatabase::class.java,
                    DB_NAME
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
