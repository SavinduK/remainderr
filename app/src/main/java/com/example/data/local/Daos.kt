package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks")
    fun observeAll(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks")
    suspend fun getAllOnce(): List<TaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(task: TaskEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(tasks: List<TaskEntity>)

    @Query("UPDATE tasks SET completed = :completed WHERE id = :id")
    suspend fun updateCompleted(id: String, completed: Boolean)

    @Query("UPDATE tasks SET isPinned = :isPinned WHERE id = :id")
    suspend fun updatePinned(id: String, isPinned: Boolean)

    @Query("UPDATE tasks SET isHeaderPinned = 0 WHERE isHeaderPinned = 1")
    suspend fun clearAllHeaderPinned()

    @Query("UPDATE tasks SET isHeaderPinned = :isHeaderPinned WHERE id = :id")
    suspend fun updateHeaderPinned(id: String, isHeaderPinned: Boolean)

    @Query("SELECT * FROM tasks WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): TaskEntity?

    @Query("UPDATE tasks SET isAutoUpdating = :isAutoUpdating WHERE autoUpdateSeriesId = :seriesId OR id = :seriesId")
    suspend fun updateAutoUpdatingForSeries(seriesId: String, isAutoUpdating: Boolean)

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM tasks")
    suspend fun deleteAll()
}

@Dao
interface TransactionDao {
    @Query("SELECT * FROM transactions ORDER BY date DESC")
    fun observeAll(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions ORDER BY date DESC")
    suspend fun getAllOnce(): List<TransactionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(tx: TransactionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(txs: List<TransactionEntity>)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM transactions")
    suspend fun deleteAll()
}

@Dao
interface CreditCardDao {
    @Query("SELECT * FROM credit_cards")
    fun observeAll(): Flow<List<CreditCardEntity>>

    @Query("SELECT * FROM credit_cards")
    suspend fun getAllOnce(): List<CreditCardEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(card: CreditCardEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(cards: List<CreditCardEntity>)

    @Query("DELETE FROM credit_cards WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM credit_cards")
    suspend fun deleteAll()
}

@Dao
interface NoteDao {
    @Query("SELECT * FROM notes")
    fun observeAll(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes")
    suspend fun getAllOnce(): List<NoteEntity>

    @Query("SELECT * FROM notes WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): NoteEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(note: NoteEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(notes: List<NoteEntity>)

    @Query("UPDATE notes SET category = :category WHERE id = :id")
    suspend fun updateCategory(id: String, category: String?)

    @Query("UPDATE notes SET isCompleted = :completed WHERE id = :id")
    suspend fun updateCompleted(id: String, completed: Boolean)

    @Query("UPDATE notes SET category = NULL WHERE category = :category")
    suspend fun clearCategoryFromNotes(category: String)

    @Query("UPDATE notes SET category = :fallback WHERE category IS NULL OR trim(category) = ''")
    suspend fun assignCategoryToUngrouped(fallback: String)

    @Query("UPDATE notes SET category = :fallback WHERE category = :deletedCategory")
    suspend fun reassignCategoryNotes(deletedCategory: String, fallback: String)

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM notes")
    suspend fun deleteAll()
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories ORDER BY sortOrder ASC")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY sortOrder ASC")
    suspend fun getAllOnce(): List<CategoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(category: CategoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(categories: List<CategoryEntity>)

    @Query("DELETE FROM categories WHERE name = :name")
    suspend fun deleteByName(name: String)

    @Query("DELETE FROM categories")
    suspend fun deleteAll()
}

@Dao
interface PasswordDao {
    @Query("SELECT * FROM passwords")
    fun observeAll(): Flow<List<PasswordEntity>>

    @Query("SELECT * FROM passwords")
    suspend fun getAllOnce(): List<PasswordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: PasswordEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entries: List<PasswordEntity>)

    @Query("DELETE FROM passwords WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM passwords")
    suspend fun deleteAll()
}

@Dao
interface ExamRegistrationDao {
    @Query("SELECT * FROM exam_registrations ORDER BY examDate DESC")
    fun observeAll(): Flow<List<ExamRegistrationEntity>>

    @Query("SELECT * FROM exam_registrations ORDER BY examDate DESC")
    suspend fun getAllOnce(): List<ExamRegistrationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: ExamRegistrationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<ExamRegistrationEntity>)

    @Query("UPDATE exam_registrations SET isRegistered = :isRegistered, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateRegistered(id: String, isRegistered: Boolean, updatedAt: Long)

    @Query("UPDATE exam_registrations SET isCompleted = :isCompleted, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateCompleted(id: String, isCompleted: Boolean, updatedAt: Long)

    @Query("DELETE FROM exam_registrations WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM exam_registrations")
    suspend fun deleteAll()
}

@Dao
interface ExamStreamDao {
    @Query("SELECT * FROM exam_streams ORDER BY sortOrder ASC, name ASC")
    fun observeAll(): Flow<List<ExamStreamEntity>>

    @Query("SELECT * FROM exam_streams ORDER BY sortOrder ASC, name ASC")
    suspend fun getAllOnce(): List<ExamStreamEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(stream: ExamStreamEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(streams: List<ExamStreamEntity>)

    @Query("DELETE FROM exam_streams WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM exam_streams")
    suspend fun deleteAll()
}

@Dao
interface ExamResultDao {
    @Query("SELECT * FROM exam_results ORDER BY year DESC, updatedAt DESC")
    fun observeAll(): Flow<List<ExamResultEntity>>

    @Query("SELECT * FROM exam_results ORDER BY year DESC, updatedAt DESC")
    suspend fun getAllOnce(): List<ExamResultEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(result: ExamResultEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(results: List<ExamResultEntity>)

    @Query("DELETE FROM exam_results WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM exam_results WHERE streamId = :streamId")
    suspend fun deleteByStreamId(streamId: String)

    @Query("DELETE FROM exam_results")
    suspend fun deleteAll()
}

@Dao
interface ExamSubjectMarkDao {
    @Query("SELECT * FROM exam_subject_marks ORDER BY sortOrder ASC")
    fun observeAll(): Flow<List<ExamSubjectMarkEntity>>

    @Query("SELECT * FROM exam_subject_marks ORDER BY sortOrder ASC")
    suspend fun getAllOnce(): List<ExamSubjectMarkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(marks: List<ExamSubjectMarkEntity>)

    @Query("DELETE FROM exam_subject_marks WHERE examResultId = :examResultId")
    suspend fun deleteByExamResultId(examResultId: String)

    @Query("DELETE FROM exam_subject_marks WHERE examResultId IN (SELECT id FROM exam_results WHERE streamId = :streamId)")
    suspend fun deleteByStreamId(streamId: String)

    @Query("DELETE FROM exam_subject_marks")
    suspend fun deleteAll()
}

@Dao
interface ExamYearConfigDao {
    @Query("SELECT * FROM exam_year_configs ORDER BY year DESC")
    fun observeAll(): Flow<List<ExamYearConfigEntity>>

    @Query("SELECT * FROM exam_year_configs ORDER BY year DESC")
    suspend fun getAllOnce(): List<ExamYearConfigEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(config: ExamYearConfigEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(configs: List<ExamYearConfigEntity>)

    @Query("DELETE FROM exam_year_configs WHERE year = :year")
    suspend fun deleteByYear(year: Int)

    @Query("DELETE FROM exam_year_configs")
    suspend fun deleteAll()
}

@Dao
interface TrackedUpdateRuleDao {
    @Query("SELECT * FROM tracked_update_rules ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<TrackedUpdateRuleEntity>>

    @Query("SELECT * FROM tracked_update_rules ORDER BY createdAt DESC")
    suspend fun getAllOnce(): List<TrackedUpdateRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(rule: TrackedUpdateRuleEntity)

    @Query("UPDATE tracked_update_rules SET isEnabled = :isEnabled WHERE id = :id")
    suspend fun updateEnabled(id: String, isEnabled: Boolean)

    @Query("DELETE FROM tracked_update_rules WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface AcademicUpdateDao {
    @Query("SELECT * FROM academic_updates ORDER BY receivedAt DESC")
    fun observeAll(): Flow<List<AcademicUpdateEntity>>

    @Query("SELECT * FROM academic_updates WHERE sourceType = :sourceType ORDER BY receivedAt DESC")
    fun observeBySourceType(sourceType: String): Flow<List<AcademicUpdateEntity>>

    @Query("SELECT * FROM academic_updates ORDER BY receivedAt DESC")
    suspend fun getAllOnce(): List<AcademicUpdateEntity>

    @Query("SELECT * FROM academic_updates WHERE sourceType = :sourceType ORDER BY receivedAt DESC")
    suspend fun getAllBySourceTypeOnce(sourceType: String): List<AcademicUpdateEntity>

    @Query("SELECT * FROM academic_updates WHERE sourceType = :sourceType ORDER BY receivedAt DESC LIMIT :limit")
    suspend fun getRecentBySourceTypeOnce(sourceType: String, limit: Int = 200): List<AcademicUpdateEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(update: AcademicUpdateEntity)

    @Query("UPDATE academic_updates SET isRead = 1 WHERE id = :id")
    suspend fun markRead(id: String)

    @Query("UPDATE academic_updates SET isRead = 1")
    suspend fun markAllRead()

    @Query("DELETE FROM academic_updates WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM academic_updates WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("DELETE FROM academic_updates WHERE sourceType = :sourceType")
    suspend fun deleteBySourceType(sourceType: String)

    @Query("DELETE FROM academic_updates WHERE receivedAt < :cutoffMillis")
    suspend fun deleteOlderThan(cutoffMillis: Long): Int

    @Query("DELETE FROM academic_updates")
    suspend fun deleteAll()
}

@Dao
interface AcademicSummaryDao {
    @Query("SELECT * FROM academic_summaries ORDER BY windowEndMillis DESC, createdAt DESC")
    fun observeAll(): Flow<List<AcademicSummaryEntity>>

    @Query("SELECT * FROM academic_summaries ORDER BY windowEndMillis DESC, createdAt DESC")
    suspend fun getAllOnce(): List<AcademicSummaryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(summary: AcademicSummaryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(summaries: List<AcademicSummaryEntity>)

    @Query("DELETE FROM academic_summaries WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM academic_summaries")
    suspend fun deleteAll()
}

@Dao
interface TrackedEmailRuleDao {
    @Query("SELECT * FROM tracked_email_rules ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<TrackedEmailRuleEntity>>

    @Query("SELECT * FROM tracked_email_rules ORDER BY createdAt DESC")
    suspend fun getAllOnce(): List<TrackedEmailRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(rule: TrackedEmailRuleEntity)

    @Query("UPDATE tracked_email_rules SET isEnabled = :isEnabled WHERE id = :id")
    suspend fun updateEnabled(id: String, isEnabled: Boolean)

    @Query("DELETE FROM tracked_email_rules WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM tracked_email_rules")
    suspend fun deleteAll()
}

@Dao
interface TrackedEmailMessageDao {
    @Query("SELECT * FROM tracked_emails ORDER BY receivedAt DESC")
    fun observeAll(): Flow<List<TrackedEmailMessageEntity>>

    @Query("SELECT * FROM tracked_emails ORDER BY receivedAt DESC")
    suspend fun getAllOnce(): List<TrackedEmailMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(messages: List<TrackedEmailMessageEntity>)

    @Query("UPDATE tracked_emails SET isSummarized = 1 WHERE id IN (:ids)")
    suspend fun markSummarized(ids: List<String>)

    @Query("UPDATE tracked_emails SET isSummarized = 0")
    suspend fun resetAllSummarized()

    @Query("DELETE FROM tracked_emails WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM tracked_emails WHERE ruleEmail = :ruleEmail")
    suspend fun deleteByRuleEmail(ruleEmail: String)

    @Query("DELETE FROM tracked_emails")
    suspend fun deleteAll()
}

@Dao
interface EmailBatchSummaryDao {
    @Query("SELECT * FROM email_batch_summaries ORDER BY batchEndMillis DESC, createdAt DESC")
    fun observeAll(): Flow<List<EmailBatchSummaryEntity>>

    @Query("SELECT * FROM email_batch_summaries ORDER BY batchEndMillis DESC, createdAt DESC")
    suspend fun getAllOnce(): List<EmailBatchSummaryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(summary: EmailBatchSummaryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(summaries: List<EmailBatchSummaryEntity>)

    @Query("DELETE FROM email_batch_summaries WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM email_batch_summaries")
    suspend fun deleteAll()
}

@Dao
interface DetectedExamRegistrationDao {
    @Query("SELECT * FROM detected_exam_registrations ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<DetectedExamRegistrationEntity>>

    @Query("SELECT * FROM detected_exam_registrations ORDER BY createdAt DESC")
    suspend fun getAllOnce(): List<DetectedExamRegistrationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<DetectedExamRegistrationEntity>)

    @Query("UPDATE detected_exam_registrations SET isAddedToExams = :added WHERE id = :id")
    suspend fun markAdded(id: String, added: Boolean = true)

    @Query("DELETE FROM detected_exam_registrations WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM detected_exam_registrations")
    suspend fun deleteAll()
}

@Dao
interface ScheduledAiRequestDao {
    @Query("SELECT * FROM scheduled_ai_requests ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<ScheduledAiRequestEntity>>

    @Query("SELECT * FROM scheduled_ai_requests ORDER BY createdAt DESC")
    suspend fun getAllOnce(): List<ScheduledAiRequestEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(request: ScheduledAiRequestEntity)

    @Query("UPDATE scheduled_ai_requests SET isEnabled = :isEnabled WHERE id = :id")
    suspend fun updateEnabled(id: String, isEnabled: Boolean)

    @Query("UPDATE scheduled_ai_requests SET lastRunAt = :lastRunAt, nextRunAt = :nextRunAt WHERE id = :id")
    suspend fun updateRunSchedule(id: String, lastRunAt: Long, nextRunAt: Long)

    @Query("DELETE FROM scheduled_ai_requests WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface ScheduledAiResultDao {
    @Query("SELECT * FROM scheduled_ai_results ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<ScheduledAiResultEntity>>

    @Query("SELECT * FROM scheduled_ai_results ORDER BY createdAt DESC")
    suspend fun getAllOnce(): List<ScheduledAiResultEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(result: ScheduledAiResultEntity)

    @Query("DELETE FROM scheduled_ai_results WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM scheduled_ai_results WHERE requestId = :requestId")
    suspend fun deleteByRequestId(requestId: String)

    @Query("DELETE FROM scheduled_ai_results")
    suspend fun deleteAll()
}

@Dao
interface GitHubCommitDao {
    @Query("SELECT * FROM github_commits ORDER BY committedAt DESC")
    fun observeAll(): Flow<List<GitHubCommitEntity>>

    @Query("SELECT * FROM github_commits ORDER BY committedAt DESC")
    suspend fun getAllOnce(): List<GitHubCommitEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(commits: List<GitHubCommitEntity>)

    @Query("UPDATE github_commits SET isSummarized = 1 WHERE id IN (:ids)")
    suspend fun markSummarized(ids: List<String>)

    @Query("UPDATE github_commits SET isSummarized = 0")
    suspend fun resetAllSummarized()

    @Query("DELETE FROM github_commits WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM github_commits")
    suspend fun deleteAll()
}

@Dao
interface GitHubDailySummaryDao {
    @Query("SELECT * FROM github_daily_summaries ORDER BY dayIso DESC, createdAt DESC")
    fun observeAll(): Flow<List<GitHubDailySummaryEntity>>

    @Query("SELECT * FROM github_daily_summaries ORDER BY dayIso DESC, createdAt DESC")
    suspend fun getAllOnce(): List<GitHubDailySummaryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(summary: GitHubDailySummaryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(summaries: List<GitHubDailySummaryEntity>)

    @Query("DELETE FROM github_daily_summaries WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM github_daily_summaries")
    suspend fun deleteAll()
}

@Dao
interface GeminiChatMessageDao {
    @Query("SELECT * FROM gemini_chat_messages ORDER BY createdAt ASC")
    fun observeAll(): Flow<List<GeminiChatMessageEntity>>

    @Query("SELECT * FROM gemini_chat_messages WHERE dayIso = :dayIso ORDER BY createdAt ASC")
    fun observeByDay(dayIso: String): Flow<List<GeminiChatMessageEntity>>

    @Query("SELECT * FROM gemini_chat_messages WHERE dayIso = :dayIso ORDER BY createdAt ASC")
    suspend fun getByDayOnce(dayIso: String): List<GeminiChatMessageEntity>

    @Query("SELECT * FROM gemini_chat_messages ORDER BY createdAt ASC")
    suspend fun getAllOnce(): List<GeminiChatMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(message: GeminiChatMessageEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(messages: List<GeminiChatMessageEntity>)

    @Query("SELECT * FROM gemini_chat_messages WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): GeminiChatMessageEntity?

    @Query("UPDATE gemini_chat_messages SET category = :fallback WHERE category = :oldCategory")
    suspend fun reassignCategory(oldCategory: String, fallback: String)

    @Query("DELETE FROM gemini_chat_messages WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM gemini_chat_messages WHERE dayIso = :dayIso")
    suspend fun deleteByDay(dayIso: String)

    @Query("DELETE FROM gemini_chat_messages")
    suspend fun deleteAll()
}

@Dao
interface DailyAppUsageDao {
    @Query("SELECT * FROM daily_app_usage ORDER BY dayIso DESC, durationMillis DESC")
    fun observeAll(): Flow<List<DailyAppUsageEntity>>

    @Query("SELECT * FROM daily_app_usage WHERE dayIso = :dayIso ORDER BY durationMillis DESC")
    fun observeByDay(dayIso: String): Flow<List<DailyAppUsageEntity>>

    @Query("SELECT * FROM daily_app_usage ORDER BY dayIso DESC, durationMillis DESC")
    suspend fun getAllOnce(): List<DailyAppUsageEntity>

    @Query("SELECT * FROM daily_app_usage WHERE dayIso = :dayIso ORDER BY durationMillis DESC")
    suspend fun getByDayOnce(dayIso: String): List<DailyAppUsageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<DailyAppUsageEntity>)

    @Query("DELETE FROM daily_app_usage WHERE dayIso = :dayIso")
    suspend fun deleteByDay(dayIso: String)

    @Query("DELETE FROM daily_app_usage WHERE dayIso = :dayIso AND (deviceId = :deviceId OR deviceId = '')")
    suspend fun deleteByDayForDevice(dayIso: String, deviceId: String)

    @Query("DELETE FROM daily_app_usage")
    suspend fun deleteAll()
}

@Dao
interface DocumentFolderDao {
    @Query("SELECT * FROM document_folders ORDER BY name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<DocumentFolderEntity>>

    @Query("SELECT * FROM document_folders ORDER BY name COLLATE NOCASE ASC")
    suspend fun getAllOnce(): List<DocumentFolderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(folder: DocumentFolderEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(folders: List<DocumentFolderEntity>)

    @Query("DELETE FROM document_folders WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("DELETE FROM document_folders")
    suspend fun deleteAll()
}

@Dao
interface VaultDocumentDao {
    @Query("SELECT * FROM vault_documents ORDER BY updatedAt DESC, createdAt DESC")
    fun observeAll(): Flow<List<VaultDocumentEntity>>

    @Query("SELECT * FROM vault_documents ORDER BY updatedAt DESC, createdAt DESC")
    suspend fun getAllOnce(): List<VaultDocumentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(doc: VaultDocumentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(docs: List<VaultDocumentEntity>)

    @Query("DELETE FROM vault_documents WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM vault_documents WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("DELETE FROM vault_documents")
    suspend fun deleteAll()
}



