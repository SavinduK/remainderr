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
    ],
    version = 7,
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
                    )
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
