package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        AppUsageEntity::class,
        DailyStatEntity::class,
        AppLimitEntity::class,
        ReminderEntity::class,
        NudgeLogEntity::class,
        GoalProfileEntity::class,
        TaperProgressEntity::class,
        CompanionSettingsEntity::class,
        ReflectionEntryEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class NudgePalDatabase : RoomDatabase() {
    abstract fun appUsageDao(): AppUsageDao
    abstract fun dailyStatDao(): DailyStatDao
    abstract fun appLimitDao(): AppLimitDao
    abstract fun reminderDao(): ReminderDao
    abstract fun nudgeLogDao(): NudgeLogDao
    abstract fun goalProfileDao(): GoalProfileDao
    abstract fun taperProgressDao(): TaperProgressDao
    abstract fun companionSettingsDao(): CompanionSettingsDao
    abstract fun reflectionDao(): ReflectionDao

    companion object {
        @Volatile
        private var INSTANCE: NudgePalDatabase? = null

        /**
         * Safe migration from Stage 1 (v1) to Stage 2 (v2).
         * Preserves user reflections, drops obsolete Stage 1 sample usage tables,
         * and creates the full Stage 2 local schema cleanly.
         */
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS app_usage")
                db.execSQL("DROP TABLE IF EXISTS daily_usage_history")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `app_usage` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `date` TEXT NOT NULL,
                        `packageName` TEXT NOT NULL,
                        `appName` TEXT NOT NULL,
                        `usageDurationMillis` INTEGER NOT NULL,
                        `launchCount` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_app_usage_date_packageName` ON `app_usage` (`date`, `packageName`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `daily_stats` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `date` TEXT NOT NULL,
                        `totalAppUsageMillis` INTEGER NOT NULL,
                        `deviceInteractiveMillis` INTEGER NOT NULL,
                        `dailyGoalMillis` INTEGER NOT NULL,
                        `goalAchieved` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_daily_stats_date` ON `daily_stats` (`date`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `app_limits` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `packageName` TEXT NOT NULL,
                        `appName` TEXT NOT NULL,
                        `dailyLimitMillis` INTEGER NOT NULL,
                        `currentGoalMillis` INTEGER NOT NULL,
                        `taperEnabled` INTEGER NOT NULL,
                        `monitoringEnabled` INTEGER NOT NULL,
                        `curiousPauseEnabled` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_app_limits_packageName` ON `app_limits` (`packageName`)")

                db.execSQL("DROP TABLE IF EXISTS reminders")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `reminders` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `scheduledTime` TEXT NOT NULL,
                        `repeatRule` TEXT NOT NULL,
                        `selectedDays` TEXT NOT NULL,
                        `priority` INTEGER NOT NULL,
                        `isEnabled` INTEGER NOT NULL,
                        `exactTimeRequested` INTEGER NOT NULL,
                        `isCompletedToday` INTEGER NOT NULL,
                        `completedAtLabel` TEXT,
                        `snoozeMinutes` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `nudge_logs` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `timestamp` INTEGER NOT NULL,
                        `packageName` TEXT NOT NULL,
                        `nudgeLevel` INTEGER NOT NULL,
                        `response` TEXT NOT NULL,
                        `messageCategory` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_nudge_logs_timestamp` ON `nudge_logs` (`timestamp`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_nudge_logs_packageName_nudgeLevel` ON `nudge_logs` (`packageName`, `nudgeLevel`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `goal_profile` (
                        `id` INTEGER NOT NULL,
                        `personalReason` TEXT NOT NULL,
                        `dailyGoalMillis` INTEGER NOT NULL,
                        `reductionPace` TEXT NOT NULL,
                        `baselineStartDate` TEXT NOT NULL,
                        `targetUsageMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `taper_progress` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `date` TEXT NOT NULL,
                        `previousGoal` INTEGER NOT NULL,
                        `currentGoal` INTEGER NOT NULL,
                        `achievementStatus` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_taper_progress_date` ON `taper_progress` (`date`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `companion_settings` (
                        `id` INTEGER NOT NULL,
                        `personality` TEXT NOT NULL,
                        `notificationTone` TEXT NOT NULL,
                        `companionEnabled` INTEGER NOT NULL,
                        `messageIntensity` TEXT NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `reminders` ADD COLUMN `scheduledDate` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `reminders` ADD COLUMN `customIntervalDays` INTEGER NOT NULL DEFAULT 1")
            }
        }

        fun getInstance(context: Context): NudgePalDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    NudgePalDatabase::class.java,
                    "nudgepal_local.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
