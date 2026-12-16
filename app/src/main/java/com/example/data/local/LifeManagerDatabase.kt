package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        TaskEntity::class,
        HabitEntity::class,
        HabitCompletionEntity::class,
        HabitMissedResolutionEntity::class,
        FolderEntity::class,
        TextCardEntity::class,
        SurveyEntity::class,
        SurveyQuestionEntity::class,
        SurveyResponseEntity::class,
        SurveyAnswerEntity::class,
        SyncTombstoneEntity::class,
        GoalPlanEntity::class,
        GoalTaskEntity::class,
        GoalCheckEntity::class,
        ChecklistEntity::class,
        TimerSessionEntity::class,
        TrashItemEntity::class,
        RecurrenceSkipEntity::class
    ],
    version = 19,
    exportSchema = false
)
abstract class LifeManagerDatabase : RoomDatabase() {

    abstract fun taskDao(): TaskDao
    abstract fun habitDao(): HabitDao
    abstract fun folderDao(): FolderDao
    abstract fun textCardDao(): TextCardDao
    abstract fun surveyDao(): SurveyDao
    abstract fun syncTombstoneDao(): SyncTombstoneDao
    abstract fun goalDao(): GoalDao
    abstract fun checklistDao(): ChecklistDao
    abstract fun timerSessionDao(): TimerSessionDao

    /** The places in a series he deleted on their own, so they are not filled back in. */
    abstract fun recurrenceSkipDao(): RecurrenceSkipDao

    /** Local-only trash for the Files page. Never synced. */
    abstract fun trashDao(): TrashDao

    companion object {
        @Volatile
        private var INSTANCE: LifeManagerDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `habits` (
                        `id` TEXT NOT NULL PRIMARY KEY,
                        `name` TEXT NOT NULL,
                        `description` TEXT NOT NULL DEFAULT '',
                        `isEveryDay` INTEGER NOT NULL DEFAULT 1,
                        `daysOfWeek` TEXT NOT NULL DEFAULT '1,2,3,4,5,6,7',
                        `notificationEnabled` INTEGER NOT NULL DEFAULT 0,
                        `notificationTime` TEXT,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `colorHex` INTEGER NOT NULL DEFAULT 4278217823,
                        `categoryIcon` TEXT NOT NULL DEFAULT 'check_circle',
                        `syncStatus` TEXT NOT NULL DEFAULT 'PENDING_SYNC'
                    )
                """.trimIndent())

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `habit_completions` (
                        `habitId` TEXT NOT NULL,
                        `dateTimestamp` INTEGER NOT NULL,
                        `completedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`habitId`, `dateTimestamp`)
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_habit_completions_habitId` ON `habit_completions` (`habitId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_habit_completions_dateTimestamp` ON `habit_completions` (`dateTimestamp`)")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `habit_missed_resolutions` (
                        `habitId` TEXT NOT NULL,
                        `dateTimestamp` INTEGER NOT NULL,
                        `resolution` TEXT NOT NULL DEFAULT 'BROKEN',
                        `resolvedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`habitId`, `dateTimestamp`)
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_habit_missed_resolutions_habitId` ON `habit_missed_resolutions` (`habitId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_habit_missed_resolutions_dateTimestamp` ON `habit_missed_resolutions` (`dateTimestamp`)")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `folders` (
                        `id` TEXT NOT NULL PRIMARY KEY,
                        `name` TEXT NOT NULL,
                        `description` TEXT NOT NULL DEFAULT '',
                        `colorHex` INTEGER NOT NULL DEFAULT 4278217823,
                        `iconName` TEXT NOT NULL DEFAULT 'folder',
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                """.trimIndent())

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `text_cards` (
                        `id` TEXT NOT NULL PRIMARY KEY,
                        `title` TEXT NOT NULL,
                        `content` TEXT NOT NULL,
                        `folderId` TEXT,
                        `isFavorite` INTEGER NOT NULL DEFAULT 0,
                        `isPasswordProtected` INTEGER NOT NULL DEFAULT 0,
                        `passwordHash` TEXT,
                        `tags` TEXT NOT NULL DEFAULT '',
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_text_cards_folderId` ON `text_cards` (`folderId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_text_cards_isFavorite` ON `text_cards` (`isFavorite`)")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `surveys` (
                        `id` TEXT NOT NULL PRIMARY KEY,
                        `name` TEXT NOT NULL,
                        `description` TEXT NOT NULL DEFAULT '',
                        `frequency` TEXT NOT NULL DEFAULT 'DAILY',
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                """.trimIndent())

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `survey_questions` (
                        `id` TEXT NOT NULL PRIMARY KEY,
                        `surveyId` TEXT NOT NULL,
                        `questionOrder` INTEGER NOT NULL,
                        `questionText` TEXT NOT NULL
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_survey_questions_surveyId` ON `survey_questions` (`surveyId`)")

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `survey_responses` (
                        `id` TEXT NOT NULL PRIMARY KEY,
                        `surveyId` TEXT NOT NULL,
                        `occurrenceNumber` INTEGER NOT NULL,
                        `occurrenceDate` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_survey_responses_surveyId` ON `survey_responses` (`surveyId`)")

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `survey_answers` (
                        `id` TEXT NOT NULL PRIMARY KEY,
                        `responseId` TEXT NOT NULL,
                        `questionId` TEXT NOT NULL,
                        `answerText` TEXT NOT NULL
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_survey_answers_responseId` ON `survey_answers` (`responseId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_survey_answers_questionId` ON `survey_answers` (`questionId`)")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `sync_tombstones` (
                        `id` TEXT NOT NULL PRIMARY KEY,
                        `entityType` TEXT NOT NULL,
                        `entityId` TEXT NOT NULL,
                        `extraId` TEXT,
                        `deletedAt` INTEGER NOT NULL
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_sync_tombstones_entityType` ON `sync_tombstones` (`entityType`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_sync_tombstones_entityId` ON `sync_tombstones` (`entityId`)")

                // Ensure folders table has syncStatus column if it was migrated from older versions
                val cursor = db.query("PRAGMA table_info(folders)")
                var hasSyncStatus = false
                while (cursor.moveToNext()) {
                    val nameIndex = cursor.getColumnIndex("name")
                    if (nameIndex != -1 && cursor.getString(nameIndex) == "syncStatus") {
                        hasSyncStatus = true
                        break
                    }
                }
                cursor.close()
                if (!hasSyncStatus) {
                    db.execSQL("ALTER TABLE `folders` ADD COLUMN `syncStatus` TEXT NOT NULL DEFAULT 'PENDING_SYNC'")
                }
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `goal_plans` (
                        `id` TEXT NOT NULL PRIMARY KEY,
                        `title` TEXT NOT NULL,
                        `totalWeeks` INTEGER NOT NULL,
                        `startDate` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                """.trimIndent())

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `goal_tasks` (
                        `id` TEXT NOT NULL PRIMARY KEY,
                        `planId` TEXT NOT NULL,
                        `weekNumber` INTEGER NOT NULL,
                        `title` TEXT NOT NULL,
                        `days` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_goal_tasks_planId` ON `goal_tasks` (`planId`)")

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `goal_checks` (
                        `taskId` TEXT NOT NULL,
                        `dayOffset` INTEGER NOT NULL,
                        `completedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`taskId`, `dayOffset`)
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_goal_checks_taskId` ON `goal_checks` (`taskId`)")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `habits` ADD COLUMN `sortOrder` INTEGER NOT NULL DEFAULT 0")
                // Keep the current visual order (newest first) as the initial custom order.
                db.execSQL(
                    """
                    UPDATE `habits` SET `sortOrder` = (
                        SELECT COUNT(*) FROM `habits` AS h2
                        WHERE h2.`createdAt` > `habits`.`createdAt`
                           OR (h2.`createdAt` = `habits`.`createdAt` AND h2.`id` < `habits`.`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `checklists` (
                        `id` TEXT NOT NULL PRIMARY KEY,
                        `title` TEXT NOT NULL,
                        `folderId` TEXT,
                        `isFavorite` INTEGER NOT NULL DEFAULT 0,
                        `itemsJson` TEXT NOT NULL DEFAULT '[]',
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_checklists_folderId` ON `checklists` (`folderId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_checklists_isFavorite` ON `checklists` (`isFavorite`)")
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `tasks` ADD COLUMN `recurrenceType` TEXT NOT NULL DEFAULT 'NONE'")
                db.execSQL("ALTER TABLE `tasks` ADD COLUMN `recurrenceDays` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `tasks` ADD COLUMN `seriesId` TEXT")
            }
        }

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `timer_sessions` (
                        `id` TEXT NOT NULL PRIMARY KEY,
                        `type` TEXT NOT NULL,
                        `goalMinutes` INTEGER NOT NULL,
                        `durationMs` INTEGER NOT NULL,
                        `startedAt` INTEGER NOT NULL,
                        `endedAt` INTEGER NOT NULL
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_timer_sessions_startedAt` ON `timer_sessions` (`startedAt`)")
            }
        }

        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Do not guess performance times from reminder times. Existing history stays intact.
                db.execSQL("ALTER TABLE `habits` ADD COLUMN `scheduledTime` TEXT")
            }
        }

        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // New lists ask for their type first; existing lists keep rating out of 10.
                db.execSQL("ALTER TABLE `checklists` ADD COLUMN `ratingMode` TEXT NOT NULL DEFAULT 'SCORE'")
                db.execSQL("ALTER TABLE `checklists` ADD COLUMN `ratingLabelsJson` TEXT NOT NULL DEFAULT '[]'")
            }
        }

        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Files deleted from the Files page are kept here instead of being erased.
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `trash_items` (
                        `id` TEXT NOT NULL PRIMARY KEY,
                        `name` TEXT NOT NULL,
                        `originalPath` TEXT NOT NULL,
                        `trashPath` TEXT NOT NULL,
                        `isDirectory` INTEGER NOT NULL DEFAULT 0,
                        `sizeBytes` INTEGER NOT NULL DEFAULT 0,
                        `deletedAt` INTEGER NOT NULL
                    )
                """.trimIndent())
            }
        }

        val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // A finished timer session now records how long it was paused and how often,
                // so the history can show rest against focus. Existing rows read as no rest.
                db.execSQL("ALTER TABLE `timer_sessions` ADD COLUMN `restMs` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `timer_sessions` ADD COLUMN `pauseCount` INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_17_18 = object : Migration(17, 18) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // An entry can carry a deadline of its own, which is what makes it late. Rows
                // that already exist keep the scheduled time as the only thing that matters.
                db.execSQL("ALTER TABLE `tasks` ADD COLUMN `deadlineAt` INTEGER")
            }
        }

        val MIGRATION_16_17 = object : Migration(16, 17) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // A calendar entry is now either a task to finish or an occasion to show.
                // Every row that already exists is a task, which is what it was.
                db.execSQL("ALTER TABLE `tasks` ADD COLUMN `kind` TEXT NOT NULL DEFAULT 'TASK'")
            }
        }

        val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // A task now knows how long it runs, so the day can be drawn as a timeline.
                // Existing tasks keep their time and take the default half hour.
                db.execSQL("ALTER TABLE `tasks` ADD COLUMN `durationMinutes` INTEGER NOT NULL DEFAULT 30")
            }
        }

        val MIGRATION_18_19 = object : Migration(18, 19) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // A repeating entry is now a series of real entries: one row per occurrence, each
                // with a place in the series, and a rule that says where the series stops.
                db.execSQL("ALTER TABLE `tasks` ADD COLUMN `recurrenceEnd` TEXT NOT NULL DEFAULT 'CONTINUOUS'")
                db.execSQL("ALTER TABLE `tasks` ADD COLUMN `recurrenceCount` INTEGER")
                db.execSQL("ALTER TABLE `tasks` ADD COLUMN `recurrenceUntil` INTEGER")
                db.execSQL("ALTER TABLE `tasks` ADD COLUMN `occurrenceIndex` INTEGER NOT NULL DEFAULT 0")
                // One occurrence he deleted on its own leaves its place behind here, so looking
                // ahead never puts it back.
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `recurrence_skips` (
                        `seriesId` TEXT NOT NULL,
                        `occurrenceIndex` INTEGER NOT NULL,
                        PRIMARY KEY(`seriesId`, `occurrenceIndex`)
                    )
                """.trimIndent())
            }
        }

        fun getDatabase(context: Context): LifeManagerDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    LifeManagerDatabase::class.java,
                    "life_manager.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17, MIGRATION_17_18, MIGRATION_18_19)
                    .build()
                INSTANCE = instance
                instance
            }
        }

        fun getInMemoryDatabase(context: Context): LifeManagerDatabase {
            return Room.inMemoryDatabaseBuilder(
                context.applicationContext,
                LifeManagerDatabase::class.java
            )
                .allowMainThreadQueries()
                .build()
        }
    }
}
