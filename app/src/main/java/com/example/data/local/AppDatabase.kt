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
        TransactionEntity::class,
        CreditCardEntity::class,
        NoteEntity::class,
        CategoryEntity::class,
        PasswordEntity::class,
        ExamRegistrationEntity::class,
        ExamStreamEntity::class,
        ExamResultEntity::class,
        ExamSubjectMarkEntity::class,
        ExamYearConfigEntity::class,
        TrackedUpdateRuleEntity::class,
        AcademicUpdateEntity::class,
        AcademicSummaryEntity::class,
        TrackedEmailRuleEntity::class,
        TrackedEmailMessageEntity::class,
        EmailBatchSummaryEntity::class,
        DetectedExamRegistrationEntity::class,
        ScheduledAiRequestEntity::class,
        ScheduledAiResultEntity::class,
        GitHubCommitEntity::class,
        GitHubDailySummaryEntity::class,
        GeminiChatMessageEntity::class,
        DailyAppUsageEntity::class,
        DocumentFolderEntity::class,
        VaultDocumentEntity::class,
    ],
    version = 17,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun taskDao(): TaskDao
    abstract fun transactionDao(): TransactionDao
    abstract fun creditCardDao(): CreditCardDao
    abstract fun noteDao(): NoteDao
    abstract fun categoryDao(): CategoryDao
    abstract fun passwordDao(): PasswordDao
    abstract fun examRegistrationDao(): ExamRegistrationDao
    abstract fun examStreamDao(): ExamStreamDao
    abstract fun examResultDao(): ExamResultDao
    abstract fun examSubjectMarkDao(): ExamSubjectMarkDao
    abstract fun examYearConfigDao(): ExamYearConfigDao
    abstract fun trackedUpdateRuleDao(): TrackedUpdateRuleDao
    abstract fun academicUpdateDao(): AcademicUpdateDao
    abstract fun academicSummaryDao(): AcademicSummaryDao
    abstract fun trackedEmailRuleDao(): TrackedEmailRuleDao
    abstract fun trackedEmailMessageDao(): TrackedEmailMessageDao
    abstract fun emailBatchSummaryDao(): EmailBatchSummaryDao
    abstract fun detectedExamRegistrationDao(): DetectedExamRegistrationDao
    abstract fun scheduledAiRequestDao(): ScheduledAiRequestDao
    abstract fun scheduledAiResultDao(): ScheduledAiResultDao
    abstract fun gitHubCommitDao(): GitHubCommitDao
    abstract fun gitHubDailySummaryDao(): GitHubDailySummaryDao
    abstract fun geminiChatMessageDao(): GeminiChatMessageDao
    abstract fun dailyAppUsageDao(): DailyAppUsageDao
    abstract fun documentFolderDao(): DocumentFolderDao
    abstract fun vaultDocumentDao(): VaultDocumentDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS checklist_items")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `exam_registrations` (
                        `id` TEXT NOT NULL,
                        `stream` TEXT NOT NULL,
                        `examName` TEXT NOT NULL,
                        `examDate` TEXT NOT NULL,
                        `isRegistered` INTEGER NOT NULL,
                        `isCompleted` INTEGER NOT NULL,
                        `receiptPath` TEXT,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `exam_streams` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `sortOrder` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `exam_results` (
                        `id` TEXT NOT NULL,
                        `streamId` TEXT NOT NULL,
                        `examName` TEXT NOT NULL,
                        `term` TEXT NOT NULL,
                        `year` INTEGER NOT NULL,
                        `totalOutOfFinal` REAL NOT NULL,
                        `totalOutOfThisTerm` REAL NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `exam_subject_marks` (
                        `id` TEXT NOT NULL,
                        `examResultId` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `marksObtained` REAL NOT NULL,
                        `outOfThisTerm` REAL NOT NULL,
                        `outOfFinal` REAL NOT NULL,
                        `sortOrder` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `exam_year_configs` (
                        `year` INTEGER NOT NULL,
                        `totalExams` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`year`)
                    )
                    """.trimIndent(),
                )
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `tasks` ADD COLUMN `isPinned` INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `tracked_update_rules` (
                        `id` TEXT NOT NULL,
                        `appName` TEXT NOT NULL,
                        `packageName` TEXT NOT NULL,
                        `groupName` TEXT NOT NULL,
                        `isEnabled` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `academic_updates` (
                        `id` TEXT NOT NULL,
                        `ruleId` TEXT NOT NULL,
                        `appName` TEXT NOT NULL,
                        `packageName` TEXT NOT NULL,
                        `groupName` TEXT NOT NULL,
                        `notificationTitle` TEXT NOT NULL,
                        `body` TEXT NOT NULL,
                        `subText` TEXT NOT NULL,
                        `receivedAt` INTEGER NOT NULL,
                        `isRead` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `tracked_update_rules` ADD COLUMN `ruleType` TEXT NOT NULL DEFAULT 'GROUP'")
                db.execSQL("ALTER TABLE `academic_updates` ADD COLUMN `sourceType` TEXT NOT NULL DEFAULT 'GROUP'")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `academic_summaries` (
                        `id` TEXT NOT NULL,
                        `windowStartMillis` INTEGER NOT NULL,
                        `windowEndMillis` INTEGER NOT NULL,
                        `groupSummary` TEXT NOT NULL,
                        `messageCount` INTEGER NOT NULL,
                        `summaryText` TEXT NOT NULL,
                        `isManual` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
            }
        }

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `tracked_email_rules` (
                        `id` TEXT NOT NULL,
                        `emailAddress` TEXT NOT NULL,
                        `label` TEXT NOT NULL,
                        `isEnabled` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `tracked_emails` (
                        `id` TEXT NOT NULL,
                        `ruleEmail` TEXT NOT NULL,
                        `sender` TEXT NOT NULL,
                        `recipient` TEXT NOT NULL,
                        `subject` TEXT NOT NULL,
                        `snippet` TEXT NOT NULL,
                        `bodyText` TEXT NOT NULL,
                        `receivedAt` INTEGER NOT NULL,
                        `fetchedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `email_batch_summaries` (
                        `id` TEXT NOT NULL,
                        `batchStartMillis` INTEGER NOT NULL,
                        `batchEndMillis` INTEGER NOT NULL,
                        `trackedEmailsLabel` TEXT NOT NULL,
                        `emailCount` INTEGER NOT NULL,
                        `summaryText` TEXT NOT NULL,
                        `modelId` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
            }
        }

        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `tracked_emails` ADD COLUMN `isSummarized` INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `detected_exam_registrations` (
                        `id` TEXT NOT NULL,
                        `examName` TEXT NOT NULL,
                        `stream` TEXT NOT NULL,
                        `examDate` TEXT NOT NULL,
                        `deadlineDate` TEXT NOT NULL,
                        `details` TEXT NOT NULL,
                        `sourceGroup` TEXT NOT NULL,
                        `sourceSummaryId` TEXT NOT NULL,
                        `isAddedToExams` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `scheduled_ai_requests` (
                        `id` TEXT NOT NULL,
                        `queryPrompt` TEXT NOT NULL,
                        `frequency` TEXT NOT NULL,
                        `isEnabled` INTEGER NOT NULL,
                        `lastRunAt` INTEGER NOT NULL,
                        `nextRunAt` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `scheduled_ai_results` (
                        `id` TEXT NOT NULL,
                        `requestId` TEXT NOT NULL,
                        `queryPrompt` TEXT NOT NULL,
                        `frequency` TEXT NOT NULL,
                        `weekLabel` TEXT NOT NULL,
                        `summaryText` TEXT NOT NULL,
                        `modelId` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
            }
        }

        private val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `tasks` ADD COLUMN `isHeaderPinned` INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `github_commits` (
                        `id` TEXT NOT NULL,
                        `sha` TEXT NOT NULL,
                        `repoFullName` TEXT NOT NULL,
                        `author` TEXT NOT NULL,
                        `message` TEXT NOT NULL,
                        `committedAt` INTEGER NOT NULL,
                        `dayIso` TEXT NOT NULL,
                        `htmlUrl` TEXT NOT NULL,
                        `fetchedAt` INTEGER NOT NULL,
                        `isSummarized` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `github_daily_summaries` (
                        `id` TEXT NOT NULL,
                        `dayIso` TEXT NOT NULL,
                        `commitCount` INTEGER NOT NULL,
                        `repoSummary` TEXT NOT NULL,
                        `summaryText` TEXT NOT NULL,
                        `modelId` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
            }
        }

        private val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `gemini_chat_messages` (
                        `id` TEXT NOT NULL,
                        `dayIso` TEXT NOT NULL,
                        `role` TEXT NOT NULL,
                        `content` TEXT NOT NULL,
                        `modelId` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
            }
        }

        private val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `gemini_chat_messages` ADD COLUMN `imagePath` TEXT")
                db.execSQL("ALTER TABLE `gemini_chat_messages` ADD COLUMN `category` TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `daily_app_usage` (
                        `id` TEXT NOT NULL,
                        `dayIso` TEXT NOT NULL,
                        `packageName` TEXT NOT NULL,
                        `appName` TEXT NOT NULL,
                        `durationMillis` INTEGER NOT NULL,
                        `sessionCount` INTEGER NOT NULL,
                        `colorInt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
            }
        }

        private val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `document_folders` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `parentId` TEXT,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `vault_documents` (
                        `id` TEXT NOT NULL,
                        `folderId` TEXT,
                        `title` TEXT NOT NULL,
                        `fileName` TEXT NOT NULL,
                        `mimeType` TEXT NOT NULL,
                        `localPath` TEXT NOT NULL,
                        `originalSizeBytes` INTEGER NOT NULL,
                        `compressedSizeBytes` INTEGER NOT NULL,
                        `pageCount` INTEGER NOT NULL,
                        `fileMd5` TEXT NOT NULL,
                        `driveFileId` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
            }
        }

        private val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `tasks` ADD COLUMN `isImported` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE `tasks` SET `isImported` = 1 WHERE `id` LIKE 'import_%'")
                db.execSQL("ALTER TABLE `daily_app_usage` ADD COLUMN `deviceId` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `daily_app_usage` ADD COLUMN `deviceName` TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_16_17 = object : Migration(16, 17) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `tasks` ADD COLUMN `isAutoUpdating` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `tasks` ADD COLUMN `autoUpdateSeriesId` TEXT NOT NULL DEFAULT ''")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "remainderr_db",
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7,
                        MIGRATION_7_8,
                        MIGRATION_8_9,
                        MIGRATION_9_10,
                        MIGRATION_10_11,
                        MIGRATION_11_12,
                        MIGRATION_12_13,
                        MIGRATION_13_14,
                        MIGRATION_14_15,
                        MIGRATION_15_16,
                        MIGRATION_16_17,
                    )
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
