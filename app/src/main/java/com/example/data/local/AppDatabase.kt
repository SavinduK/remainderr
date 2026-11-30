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
    ],
    version = 5,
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

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "remainderr_db",
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
