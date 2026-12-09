package com.example.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.glance.appwidget.updateAll
import androidx.room.withTransaction
import com.example.data.local.AcademicSummaryEntity
import com.example.data.local.AcademicUpdateEntity
import com.example.data.local.AppDatabase
import com.example.data.local.CategoryEntity
import com.example.data.local.CreditCardEntity
import com.example.data.local.DetectedExamRegistrationEntity
import com.example.data.local.EmailBatchSummaryEntity
import com.example.data.local.ExamRegistrationEntity
import com.example.data.local.ExamResultEntity
import com.example.data.local.ExamStreamEntity
import com.example.data.local.ExamSubjectMarkEntity
import com.example.data.local.ExamYearConfigEntity
import com.example.data.local.GeminiChatMessageEntity
import com.example.data.local.GitHubCommitEntity
import com.example.data.local.GitHubDailySummaryEntity
import com.example.data.local.NoteEntity
import com.example.data.local.PasswordEntity
import com.example.data.local.ScheduledAiRequestEntity
import com.example.data.local.ScheduledAiResultEntity
import com.example.data.local.TaskEntity
import com.example.data.local.TrackedEmailMessageEntity
import com.example.data.local.TrackedEmailRuleEntity
import com.example.data.local.TrackedUpdateRuleEntity
import com.example.data.local.TransactionEntity
import com.example.widget.GeminiChatWidget
import com.example.widget.RemainderrWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class RemainderrRepository(
    private val context: Context,
    private val db: AppDatabase,
) {
    companion object {
        const val OTHER_CATEGORY = "Other"
        val defaultNoteCategories = listOf("Work", "Personal", "Ideas", "To-Do", OTHER_CATEGORY)
    }

    // --- TASKS ---
    val tasks: Flow<List<TaskEntity>> = db.taskDao().observeAll()

    suspend fun getTasksOnce(): List<TaskEntity> = db.taskDao().getAllOnce()

    suspend fun addTask(task: TaskEntity) {
        if (task.isHeaderPinned) {
            db.withTransaction {
                db.taskDao().clearAllHeaderPinned()
                db.taskDao().insert(task)
            }
        } else {
            db.taskDao().insert(task)
        }
        refreshWidget()
    }

    suspend fun updateTask(task: TaskEntity) {
        if (task.isHeaderPinned) {
            db.withTransaction {
                db.taskDao().clearAllHeaderPinned()
                db.taskDao().insert(task)
            }
        } else {
            db.taskDao().insert(task)
        }
        refreshWidget()
    }

    suspend fun addTasks(tasks: List<TaskEntity>) {
        if (tasks.isEmpty()) return
        db.withTransaction {
            val normalized = normalizeSingleHeaderPinned(tasks)
            if (normalized.any { it.isHeaderPinned }) {
                db.taskDao().clearAllHeaderPinned()
            }
            db.taskDao().insertAll(normalized)
        }
        refreshWidget()
    }

    suspend fun toggleTaskCompleted(id: String, currentCompleted: Boolean) {
        db.taskDao().updateCompleted(id, !currentCompleted)
        refreshWidget()
    }

    suspend fun toggleTaskPinned(id: String, currentPinned: Boolean) {
        db.taskDao().updatePinned(id, !currentPinned)
        refreshWidget()
    }

    suspend fun setTaskHeaderPinned(id: String, enable: Boolean) {
        db.withTransaction {
            db.taskDao().clearAllHeaderPinned()
            if (enable) {
                db.taskDao().updateHeaderPinned(id, true)
            }
        }
        refreshWidget()
    }

    suspend fun deleteTask(id: String) {
        db.taskDao().deleteById(id)
        refreshWidget()
    }

    suspend fun replaceTasks(tasks: List<TaskEntity>) {
        val normalized = normalizeSingleHeaderPinned(tasks)
        db.withTransaction {
            db.taskDao().deleteAll()
            if (normalized.isNotEmpty()) db.taskDao().insertAll(normalized)
        }
        refreshWidget()
    }

    private fun normalizeSingleHeaderPinned(tasks: List<TaskEntity>): List<TaskEntity> {
        var foundHeader = false
        return tasks.map { task ->
            if (task.isHeaderPinned) {
                if (!foundHeader) {
                    foundHeader = true
                    task
                } else {
                    task.copy(isHeaderPinned = false)
                }
            } else {
                task
            }
        }
    }

    suspend fun refreshWidget() {
        runCatching { RemainderrWidget().updateAll(context) }
    }

    // --- TRANSACTIONS & CREDIT CARDS ---
    val transactions: Flow<List<TransactionEntity>> = db.transactionDao().observeAll()
    val creditCards: Flow<List<CreditCardEntity>> = db.creditCardDao().observeAll()

    suspend fun getTransactionsOnce(): List<TransactionEntity> = db.transactionDao().getAllOnce()

    suspend fun getCreditCardsOnce(): List<CreditCardEntity> = db.creditCardDao().getAllOnce()

    suspend fun addTransaction(tx: TransactionEntity) {
        db.transactionDao().insert(tx)
    }

    suspend fun deleteTransaction(id: String) {
        db.transactionDao().deleteById(id)
    }

    suspend fun addCreditCard(card: CreditCardEntity) {
        db.creditCardDao().insert(card)
    }

    suspend fun deleteCreditCard(id: String) {
        db.creditCardDao().deleteById(id)
    }

    suspend fun replaceTransactionsAndCards(
        transactions: List<TransactionEntity>,
        cards: List<CreditCardEntity>?,
    ) {
        db.withTransaction {
            db.transactionDao().deleteAll()
            if (transactions.isNotEmpty()) db.transactionDao().insertAll(transactions)
            if (cards != null) {
                db.creditCardDao().deleteAll()
                if (cards.isNotEmpty()) db.creditCardDao().insertAll(cards)
            }
        }
    }

    // --- NOTES & CATEGORIES ---
    val notes: Flow<List<NoteEntity>> = db.noteDao().observeAll()
    val categories: Flow<List<String>> = db.categoryDao().observeAll().map { list -> list.map { it.name } }

    suspend fun getNotesOnce(): List<NoteEntity> = db.noteDao().getAllOnce()

    suspend fun getCategoriesOnce(): List<String> = db.categoryDao().getAllOnce().map { it.name }

    suspend fun ensureDefaultCategories() {
        db.withTransaction {
            val existing = db.categoryDao().getAllOnce()
            if (existing.isEmpty()) {
                db.categoryDao().insertAll(
                    defaultNoteCategories.mapIndexed { index, name ->
                        CategoryEntity(name = name, sortOrder = index)
                    },
                )
            } else if (existing.none { it.name.equals(OTHER_CATEGORY, ignoreCase = true) }) {
                val maxOrder = (existing.maxOfOrNull { it.sortOrder } ?: -1) + 1
                db.categoryDao().insert(CategoryEntity(name = OTHER_CATEGORY, sortOrder = maxOrder))
            }
            db.noteDao().assignCategoryToUngrouped(OTHER_CATEGORY)
        }
    }

    suspend fun getNoteById(id: String): NoteEntity? = db.noteDao().getById(id)

    suspend fun saveNote(note: NoteEntity) {
        val resolvedCategory = note.category?.trim()?.takeIf { it.isNotEmpty() } ?: OTHER_CATEGORY
        db.noteDao().insert(note.copy(category = resolvedCategory))
    }

    suspend fun setNoteCategory(noteId: String, category: String) {
        val resolved = category.trim().ifEmpty { OTHER_CATEGORY }
        db.noteDao().updateCategory(noteId, resolved)
    }

    suspend fun toggleNoteCompleted(noteId: String, currentCompleted: Boolean) {
        db.noteDao().updateCompleted(noteId, !currentCompleted)
    }

    suspend fun deleteNote(id: String) {
        db.noteDao().deleteById(id)
    }

    suspend fun addCategory(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        val current = db.categoryDao().getAllOnce()
        if (current.none { it.name.equals(trimmed, ignoreCase = true) }) {
            val nextOrder = (current.maxOfOrNull { it.sortOrder } ?: -1) + 1
            db.categoryDao().insert(CategoryEntity(name = trimmed, sortOrder = nextOrder))
        }
    }

    suspend fun deleteCategory(name: String) {
        if (name.equals(OTHER_CATEGORY, ignoreCase = true)) return
        db.withTransaction {
            val current = db.categoryDao().getAllOnce()
            val otherName = current.firstOrNull { it.name.equals(OTHER_CATEGORY, ignoreCase = true) }?.name
                ?: OTHER_CATEGORY.also {
                    val nextOrder = (current.maxOfOrNull { c -> c.sortOrder } ?: -1) + 1
                    db.categoryDao().insert(CategoryEntity(name = it, sortOrder = nextOrder))
                }
            db.categoryDao().deleteByName(name)
            db.noteDao().reassignCategoryNotes(name, otherName)
        }
    }

    suspend fun replaceNotesAndCategories(notes: List<NoteEntity>, categories: List<String>) {
        val normalizedCategories = buildList<String> {
            categories.map { it.trim() }.filter { it.isNotEmpty() }.forEach { cat ->
                if (none { it.equals(cat, ignoreCase = true) }) add(cat)
            }
            if (none { it.equals(OTHER_CATEGORY, ignoreCase = true) }) add(OTHER_CATEGORY)
        }
        val otherCatName = normalizedCategories.firstOrNull { it.equals(OTHER_CATEGORY, ignoreCase = true) }
            ?: OTHER_CATEGORY
        val normalizedNotes = notes.map { note ->
            val cat = note.category?.trim()?.takeIf { it.isNotEmpty() } ?: otherCatName
            note.copy(category = cat)
        }
        db.withTransaction {
            db.noteDao().deleteAll()
            if (normalizedNotes.isNotEmpty()) db.noteDao().insertAll(normalizedNotes)
            db.categoryDao().deleteAll()
            db.categoryDao().insertAll(
                normalizedCategories.mapIndexed { index, name ->
                    CategoryEntity(name = name, sortOrder = index)
                },
            )
        }
    }

    // --- PASSWORDS ---
    val passwords: Flow<List<PasswordEntity>> = db.passwordDao().observeAll()

    suspend fun getPasswordsOnce(): List<PasswordEntity> = db.passwordDao().getAllOnce()

    suspend fun addPassword(entry: PasswordEntity) {
        db.passwordDao().insert(entry)
    }

    suspend fun updatePassword(entry: PasswordEntity) {
        db.passwordDao().insert(entry)
    }

    suspend fun deletePassword(id: String) {
        db.passwordDao().deleteById(id)
    }

    suspend fun replacePasswords(passwords: List<PasswordEntity>) {
        db.withTransaction {
            db.passwordDao().deleteAll()
            if (passwords.isNotEmpty()) db.passwordDao().insertAll(passwords)
        }
    }

    // --- EXAMS ---
    val examRegistrations: Flow<List<ExamRegistrationEntity>> = db.examRegistrationDao().observeAll()
    val examStreams: Flow<List<ExamStreamEntity>> = db.examStreamDao().observeAll()
    val examResults: Flow<List<ExamResultEntity>> = db.examResultDao().observeAll()
    val examSubjectMarks: Flow<List<ExamSubjectMarkEntity>> = db.examSubjectMarkDao().observeAll()
    val examYearConfigs: Flow<List<ExamYearConfigEntity>> = db.examYearConfigDao().observeAll()

    suspend fun getExamRegistrationsOnce(): List<ExamRegistrationEntity> = db.examRegistrationDao().getAllOnce()
    suspend fun getExamStreamsOnce(): List<ExamStreamEntity> = db.examStreamDao().getAllOnce()
    suspend fun getExamResultsOnce(): List<ExamResultEntity> = db.examResultDao().getAllOnce()
    suspend fun getExamSubjectMarksOnce(): List<ExamSubjectMarkEntity> = db.examSubjectMarkDao().getAllOnce()
    suspend fun getExamYearConfigsOnce(): List<ExamYearConfigEntity> = db.examYearConfigDao().getAllOnce()

    suspend fun saveExamYearConfig(year: Int, totalExams: Int?) {
        if (totalExams == null || totalExams <= 0) {
            db.examYearConfigDao().deleteByYear(year)
        } else {
            db.examYearConfigDao().insert(
                ExamYearConfigEntity(
                    year = year,
                    totalExams = totalExams,
                    updatedAt = System.currentTimeMillis(),
                ),
            )
        }
    }

    suspend fun saveExamRegistration(item: ExamRegistrationEntity) {
        db.examRegistrationDao().insert(item)
        refreshWidget()
    }

    suspend fun toggleExamRegistered(id: String, current: Boolean) {
        db.examRegistrationDao().updateRegistered(id, !current, System.currentTimeMillis())
        refreshWidget()
    }

    suspend fun toggleExamCompleted(id: String, current: Boolean) {
        db.examRegistrationDao().updateCompleted(id, !current, System.currentTimeMillis())
        refreshWidget()
    }

    suspend fun deleteExamRegistration(id: String) {
        val current = db.examRegistrationDao().getAllOnce().firstOrNull { it.id == id }
        db.examRegistrationDao().deleteById(id)
        current?.receiptPath?.let { path ->
            withContext(Dispatchers.IO) {
                runCatching { File(path).delete() }
            }
        }
        refreshWidget()
    }

    suspend fun saveExamStream(stream: ExamStreamEntity) {
        db.examStreamDao().insert(stream)
    }

    suspend fun deleteExamStream(streamId: String) {
        db.withTransaction {
            db.examSubjectMarkDao().deleteByStreamId(streamId)
            db.examResultDao().deleteByStreamId(streamId)
            db.examStreamDao().deleteById(streamId)
        }
    }

    suspend fun saveExamResultWithSubjects(
        result: ExamResultEntity,
        subjects: List<ExamSubjectMarkEntity>,
    ) {
        db.withTransaction {
            db.examResultDao().insert(result)
            db.examSubjectMarkDao().deleteByExamResultId(result.id)
            if (subjects.isNotEmpty()) {
                db.examSubjectMarkDao().insertAll(subjects)
            }
        }
    }

    suspend fun deleteExamResult(resultId: String) {
        db.withTransaction {
            db.examSubjectMarkDao().deleteByExamResultId(resultId)
            db.examResultDao().deleteById(resultId)
        }
    }

    suspend fun replaceExamsData(
        registrations: List<ExamRegistrationEntity>,
        streams: List<ExamStreamEntity>,
        results: List<ExamResultEntity>,
        subjectMarks: List<ExamSubjectMarkEntity>,
        yearConfigs: List<ExamYearConfigEntity> = emptyList(),
    ) {
        db.withTransaction {
            db.examRegistrationDao().deleteAll()
            if (registrations.isNotEmpty()) db.examRegistrationDao().insertAll(registrations)
            db.examStreamDao().deleteAll()
            if (streams.isNotEmpty()) db.examStreamDao().insertAll(streams)
            db.examResultDao().deleteAll()
            if (results.isNotEmpty()) db.examResultDao().insertAll(results)
            db.examSubjectMarkDao().deleteAll()
            if (subjectMarks.isNotEmpty()) db.examSubjectMarkDao().insertAll(subjectMarks)
            db.examYearConfigDao().deleteAll()
            if (yearConfigs.isNotEmpty()) db.examYearConfigDao().insertAll(yearConfigs)
        }
        refreshWidget()
    }

    suspend fun saveReceiptFromUri(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.filesDir, "exam_receipts").apply { mkdirs() }
            val dest = File(dir, "receipt_${UUID.randomUUID()}.jpg")
            context.contentResolver.openInputStream(uri)?.use { input ->
                dest.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: return@withContext null
            if (dest.exists() && dest.length() > 0L) dest.absolutePath else null
        }.getOrNull()
    }

    fun deleteReceiptFile(path: String?) {
        if (path.isNullOrBlank()) return
        runCatching {
            val file = File(path)
            if (file.absolutePath.startsWith(File(context.filesDir, "exam_receipts").absolutePath)) {
                file.delete()
            }
        }
    }

    // --- ACADEMIC UPDATES & SUMMARIES (DEVICE-LOCAL ONLY, NEVER SYNCED TO DRIVE) ---
    val trackedUpdateRules: Flow<List<TrackedUpdateRuleEntity>> = db.trackedUpdateRuleDao().observeAll()
    val academicUpdates: Flow<List<AcademicUpdateEntity>> = db.academicUpdateDao().observeAll()
    val trackedGroupUpdates: Flow<List<AcademicUpdateEntity>> =
        db.academicUpdateDao().observeBySourceType(TrackedUpdateRuleEntity.RULE_TYPE_GROUP)
    val appWideUpdates: Flow<List<AcademicUpdateEntity>> =
        db.academicUpdateDao().observeBySourceType(TrackedUpdateRuleEntity.RULE_TYPE_APP)
    val academicSummaries: Flow<List<AcademicSummaryEntity>> = db.academicSummaryDao().observeAll()

    suspend fun saveTrackedUpdateRule(rule: TrackedUpdateRuleEntity) {
        db.trackedUpdateRuleDao().insert(rule)
    }

    suspend fun toggleTrackedUpdateRule(id: String, currentEnabled: Boolean) {
        db.trackedUpdateRuleDao().updateEnabled(id, !currentEnabled)
    }

    suspend fun deleteTrackedUpdateRule(id: String) {
        db.trackedUpdateRuleDao().deleteById(id)
    }

    suspend fun deleteAcademicUpdate(id: String) {
        db.academicUpdateDao().deleteById(id)
    }

    suspend fun clearAcademicUpdatesBySourceType(sourceType: String) {
        db.academicUpdateDao().deleteBySourceType(sourceType)
    }

    suspend fun clearAllAcademicUpdates() {
        db.academicUpdateDao().deleteAll()
    }

    suspend fun pruneExpiredNotificationsOlderThan(cutoffMillis: Long): Int {
        return db.academicUpdateDao().deleteOlderThan(cutoffMillis)
    }

    suspend fun removeDuplicateNotifications(): Int {
        val all = db.academicUpdateDao().getAllOnce()
        val duplicateIds = com.example.notifications.NotificationDuplicateDetector.findDuplicateIds(all)
        if (duplicateIds.isNotEmpty()) {
            duplicateIds.chunked(200).forEach { chunk ->
                db.academicUpdateDao().deleteByIds(chunk)
            }
        }
        return duplicateIds.size
    }

    suspend fun getTrackedGroupUpdatesOnce(): List<AcademicUpdateEntity> {
        return db.academicUpdateDao().getAllBySourceTypeOnce(TrackedUpdateRuleEntity.RULE_TYPE_GROUP)
    }

    suspend fun getAcademicSummariesOnce(): List<AcademicSummaryEntity> {
        return db.academicSummaryDao().getAllOnce()
    }

    suspend fun saveAcademicSummary(summary: AcademicSummaryEntity) {
        db.academicSummaryDao().insert(summary)
        refreshWidget()
    }

    suspend fun saveAcademicSummaries(summaries: List<AcademicSummaryEntity>) {
        if (summaries.isEmpty()) return
        db.academicSummaryDao().insertAll(summaries)
        refreshWidget()
    }

    suspend fun deleteAcademicSummary(id: String) {
        db.academicSummaryDao().deleteById(id)
        refreshWidget()
    }

    suspend fun clearAllAcademicSummaries() {
        db.academicSummaryDao().deleteAll()
        refreshWidget()
    }

    suspend fun replaceAcademicSummaries(summaries: List<AcademicSummaryEntity>) {
        db.withTransaction {
            db.academicSummaryDao().deleteAll()
            if (summaries.isNotEmpty()) db.academicSummaryDao().insertAll(summaries)
        }
        refreshWidget()
    }

    // --- EMAIL TRACKING & 14-DAY SUMMARIES (DEVICE-LOCAL ONLY, NEVER SYNCED TO DRIVE) ---
    val trackedEmailRules: Flow<List<TrackedEmailRuleEntity>> = db.trackedEmailRuleDao().observeAll()
    val trackedEmails: Flow<List<TrackedEmailMessageEntity>> = db.trackedEmailMessageDao().observeAll()
    val emailBatchSummaries: Flow<List<EmailBatchSummaryEntity>> = db.emailBatchSummaryDao().observeAll()

    suspend fun getTrackedEmailRulesOnce(): List<TrackedEmailRuleEntity> =
        db.trackedEmailRuleDao().getAllOnce()

    suspend fun saveTrackedEmailRule(rule: TrackedEmailRuleEntity) {
        db.trackedEmailRuleDao().insert(rule)
    }

    suspend fun toggleTrackedEmailRule(id: String, currentEnabled: Boolean) {
        db.trackedEmailRuleDao().updateEnabled(id, !currentEnabled)
    }

    suspend fun deleteTrackedEmailRule(id: String) {
        db.trackedEmailRuleDao().deleteById(id)
    }

    suspend fun getTrackedEmailsOnce(): List<TrackedEmailMessageEntity> =
        db.trackedEmailMessageDao().getAllOnce()

    suspend fun saveTrackedEmails(messages: List<TrackedEmailMessageEntity>) {
        if (messages.isEmpty()) return
        db.trackedEmailMessageDao().insertAll(messages)
    }

    suspend fun markTrackedEmailsSummarized(ids: List<String>) {
        if (ids.isEmpty()) return
        ids.chunked(200).forEach { chunk ->
            db.trackedEmailMessageDao().markSummarized(chunk)
        }
    }

    suspend fun deleteTrackedEmail(id: String) {
        db.trackedEmailMessageDao().deleteById(id)
    }

    suspend fun clearAllTrackedEmails() {
        db.trackedEmailMessageDao().deleteAll()
    }

    suspend fun getEmailBatchSummariesOnce(): List<EmailBatchSummaryEntity> =
        db.emailBatchSummaryDao().getAllOnce()

    suspend fun saveEmailBatchSummary(summary: EmailBatchSummaryEntity) {
        db.emailBatchSummaryDao().insert(summary)
        refreshWidget()
    }

    suspend fun saveEmailBatchSummaries(summaries: List<EmailBatchSummaryEntity>) {
        if (summaries.isEmpty()) return
        db.emailBatchSummaryDao().insertAll(summaries)
        refreshWidget()
    }

    suspend fun deleteEmailBatchSummary(id: String) {
        db.emailBatchSummaryDao().deleteById(id)
        refreshWidget()
    }

    suspend fun clearAllEmailBatchSummaries() {
        db.withTransaction {
            db.emailBatchSummaryDao().deleteAll()
            db.trackedEmailMessageDao().resetAllSummarized()
        }
        refreshWidget()
    }

    suspend fun replaceEmailBatchSummaries(summaries: List<EmailBatchSummaryEntity>) {
        db.withTransaction {
            db.emailBatchSummaryDao().deleteAll()
            if (summaries.isNotEmpty()) db.emailBatchSummaryDao().insertAll(summaries)
        }
        refreshWidget()
    }

    // --- DETECTED EXAM REGISTRATIONS FROM WHATSAPP (DEVICE-LOCAL) ---
    val detectedExamRegistrations: Flow<List<DetectedExamRegistrationEntity>> =
        db.detectedExamRegistrationDao().observeAll()

    suspend fun getDetectedExamRegistrationsOnce(): List<DetectedExamRegistrationEntity> =
        db.detectedExamRegistrationDao().getAllOnce()

    suspend fun saveDetectedExamRegistrations(items: List<DetectedExamRegistrationEntity>) {
        if (items.isEmpty()) return
        db.detectedExamRegistrationDao().insertAll(items)
    }

    suspend fun markDetectedExamRegistrationAdded(id: String, added: Boolean = true) {
        db.detectedExamRegistrationDao().markAdded(id, added)
    }

    suspend fun deleteDetectedExamRegistration(id: String) {
        db.detectedExamRegistrationDao().deleteById(id)
    }

    // --- SCHEDULED AI REQUESTS & RESULTS (DEVICE-LOCAL) ---
    val scheduledAiRequests: Flow<List<ScheduledAiRequestEntity>> =
        db.scheduledAiRequestDao().observeAll()
    val scheduledAiResults: Flow<List<ScheduledAiResultEntity>> =
        db.scheduledAiResultDao().observeAll()

    suspend fun getScheduledAiRequestsOnce(): List<ScheduledAiRequestEntity> =
        db.scheduledAiRequestDao().getAllOnce()

    suspend fun saveScheduledAiRequest(request: ScheduledAiRequestEntity) {
        db.scheduledAiRequestDao().insert(request)
    }

    suspend fun toggleScheduledAiRequestEnabled(id: String, currentEnabled: Boolean) {
        db.scheduledAiRequestDao().updateEnabled(id, !currentEnabled)
    }

    suspend fun updateScheduledAiRequestRun(id: String, lastRunAt: Long, nextRunAt: Long) {
        db.scheduledAiRequestDao().updateRunSchedule(id, lastRunAt, nextRunAt)
    }

    suspend fun deleteScheduledAiRequest(id: String) {
        db.withTransaction {
            db.scheduledAiRequestDao().deleteById(id)
            db.scheduledAiResultDao().deleteByRequestId(id)
        }
        refreshWidget()
    }

    suspend fun getScheduledAiResultsOnce(): List<ScheduledAiResultEntity> =
        db.scheduledAiResultDao().getAllOnce()

    suspend fun saveScheduledAiResult(result: ScheduledAiResultEntity) {
        db.scheduledAiResultDao().insert(result)
        refreshWidget()
    }

    suspend fun deleteScheduledAiResult(id: String) {
        db.scheduledAiResultDao().deleteById(id)
        refreshWidget()
    }

    suspend fun clearAllScheduledAiResults() {
        db.scheduledAiResultDao().deleteAll()
        refreshWidget()
    }

    // --- GITHUB REPO COMMITS & DAILY SUMMARIES (DEVICE-LOCAL) ---
    val gitHubCommits: Flow<List<GitHubCommitEntity>> = db.gitHubCommitDao().observeAll()
    val gitHubDailySummaries: Flow<List<GitHubDailySummaryEntity>> = db.gitHubDailySummaryDao().observeAll()

    suspend fun getGitHubCommitsOnce(): List<GitHubCommitEntity> =
        db.gitHubCommitDao().getAllOnce()

    suspend fun saveGitHubCommits(commits: List<GitHubCommitEntity>) {
        if (commits.isEmpty()) return
        db.gitHubCommitDao().insertAll(commits)
        refreshWidget()
    }

    suspend fun markGitHubCommitsSummarized(ids: List<String>) {
        if (ids.isEmpty()) return
        ids.chunked(200).forEach { chunk ->
            db.gitHubCommitDao().markSummarized(chunk)
        }
    }

    suspend fun deleteGitHubCommit(id: String) {
        db.gitHubCommitDao().deleteById(id)
        refreshWidget()
    }

    suspend fun clearAllGitHubCommits() {
        db.gitHubCommitDao().deleteAll()
        refreshWidget()
    }

    suspend fun getGitHubDailySummariesOnce(): List<GitHubDailySummaryEntity> =
        db.gitHubDailySummaryDao().getAllOnce()

    suspend fun saveGitHubDailySummary(summary: GitHubDailySummaryEntity) {
        db.gitHubDailySummaryDao().insert(summary)
        refreshWidget()
    }

    suspend fun deleteGitHubDailySummary(id: String) {
        db.gitHubDailySummaryDao().deleteById(id)
        refreshWidget()
    }

    suspend fun clearAllGitHubDailySummaries() {
        db.withTransaction {
            db.gitHubDailySummaryDao().deleteAll()
            db.gitHubCommitDao().resetAllSummarized()
        }
        refreshWidget()
    }

    suspend fun replaceGitHubDailySummaries(summaries: List<GitHubDailySummaryEntity>) {
        db.withTransaction {
            db.gitHubDailySummaryDao().deleteAll()
            if (summaries.isNotEmpty()) db.gitHubDailySummaryDao().insertAll(summaries)
        }
        refreshWidget()
    }

    // --- GEMINI FOCUSED CHAT (DEVICE-LOCAL) ---
    val geminiChatMessages: Flow<List<GeminiChatMessageEntity>> =
        db.geminiChatMessageDao().observeAll()

    fun observeGeminiChatMessagesForDay(dayIso: String): Flow<List<GeminiChatMessageEntity>> =
        db.geminiChatMessageDao().observeByDay(dayIso)

    suspend fun getGeminiChatMessagesForDayOnce(dayIso: String): List<GeminiChatMessageEntity> =
        db.geminiChatMessageDao().getByDayOnce(dayIso)

    suspend fun getGeminiChatMessagesOnce(): List<GeminiChatMessageEntity> =
        db.geminiChatMessageDao().getAllOnce()

    suspend fun replaceGeminiChatMessages(messages: List<GeminiChatMessageEntity>) {
        db.withTransaction {
            db.geminiChatMessageDao().deleteAll()
            if (messages.isNotEmpty()) db.geminiChatMessageDao().insertAll(messages)
        }
        refreshChatWidget()
    }

    suspend fun saveGeminiChatMessage(message: GeminiChatMessageEntity) {
        db.geminiChatMessageDao().insert(message)
        refreshChatWidget()
    }

    suspend fun saveGeminiChatMessages(messages: List<GeminiChatMessageEntity>) {
        if (messages.isEmpty()) return
        db.geminiChatMessageDao().insertAll(messages)
        refreshChatWidget()
    }

    suspend fun deleteGeminiChatMessage(id: String) {
        val existing = db.geminiChatMessageDao().getById(id)
        db.geminiChatMessageDao().deleteById(id)
        deleteChatImageFile(existing?.imagePath)
        refreshChatWidget()
    }

    suspend fun deleteGeminiChatDay(dayIso: String) {
        val dayMsgs = db.geminiChatMessageDao().getByDayOnce(dayIso)
        db.geminiChatMessageDao().deleteByDay(dayIso)
        dayMsgs.forEach { deleteChatImageFile(it.imagePath) }
        refreshChatWidget()
    }

    suspend fun reassignGeminiChatCategory(oldCategory: String, fallbackCategory: String) {
        db.geminiChatMessageDao().reassignCategory(oldCategory, fallbackCategory)
        refreshChatWidget()
    }

    suspend fun clearAllGeminiChatMessages() {
        val all = db.geminiChatMessageDao().getAllOnce()
        db.geminiChatMessageDao().deleteAll()
        all.forEach { deleteChatImageFile(it.imagePath) }
        refreshChatWidget()
    }

    suspend fun saveChatImageFromUri(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.filesDir, "gemini_chat_images").apply { mkdirs() }
            val dest = File(dir, "chat_img_${UUID.randomUUID()}.jpg")
            val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return@withContext null
            val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size)
            if (decoded != null) {
                val maxDim = 1280
                val scale = minOf(1f, maxDim.toFloat() / maxOf(decoded.width, decoded.height).toFloat())
                val targetW = (decoded.width * scale).toInt().coerceAtLeast(1)
                val targetH = (decoded.height * scale).toInt().coerceAtLeast(1)
                val finalBmp = if (scale < 1f) {
                    Bitmap.createScaledBitmap(decoded, targetW, targetH, true).also {
                        if (it != decoded) decoded.recycle()
                    }
                } else {
                    decoded
                }
                dest.outputStream().use { out ->
                    finalBmp.compress(Bitmap.CompressFormat.JPEG, 85, out)
                }
                finalBmp.recycle()
            } else {
                dest.outputStream().use { out -> out.write(rawBytes) }
            }
            if (dest.exists() && dest.length() > 0L) dest.absolutePath else null
        }.getOrNull()
    }

    fun deleteChatImageFile(path: String?) {
        if (path.isNullOrBlank()) return
        runCatching {
            val file = File(path)
            val chatDir = File(context.filesDir, "gemini_chat_images").absolutePath
            if (file.absolutePath.startsWith(chatDir)) {
                file.delete()
            }
        }
    }

    suspend fun refreshChatWidget() {
        runCatching { GeminiChatWidget().updateAll(context) }
    }
}

