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
import com.example.data.local.DailyAppUsageEntity
import com.example.data.local.DetectedExamRegistrationEntity
import com.example.data.local.DocumentFolderEntity
import com.example.data.local.DocumentVaultStore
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
import com.example.data.local.SecureConfigStore
import com.example.data.local.SyncTombstoneStore
import com.example.data.local.TaskEntity
import com.example.data.local.TrackedEmailMessageEntity
import com.example.data.local.TrackedEmailRuleEntity
import com.example.data.local.TrackedUpdateRuleEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.VaultDocumentEntity
import com.example.widget.AppUsageStatsHelper
import com.example.widget.DeviceUsageWidget
import com.example.widget.RemainderrWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

class RemainderrRepository(
    private val context: Context,
    private val db: AppDatabase,
) {
    private val tombstoneStore = SyncTombstoneStore(context)
    private val configStore = SecureConfigStore(context)
    val documentVaultStore = DocumentVaultStore(context)

    companion object {
        const val OTHER_CATEGORY = "Other"
        val defaultNoteCategories = listOf("Work", "Personal", "Ideas", "To-Do", OTHER_CATEGORY)
    }

    // --- TASKS ---
    val tasks: Flow<List<TaskEntity>> = db.taskDao().observeAll()

    suspend fun getTasksOnce(): List<TaskEntity> = db.taskDao().getAllOnce()

    suspend fun addTask(task: TaskEntity) {
        val normalized = if (task.isAutoUpdating && task.autoUpdateSeriesId.isBlank()) {
            task.copy(autoUpdateSeriesId = task.id)
        } else {
            task
        }
        if (normalized.isHeaderPinned) {
            val prevHeaders = db.taskDao().getAllOnce().filter { it.isHeaderPinned && !it.isPinned && it.id != normalized.id }
            db.withTransaction {
                db.taskDao().clearAllHeaderPinned()
                db.taskDao().insert(normalized)
            }
            prevHeaders.forEach { tombstoneStore.recordDeletion(SyncTombstoneStore.BUCKET_TASKS_UNPINNED, it.id) }
        } else {
            db.taskDao().insert(normalized)
        }
        tombstoneStore.recordRevival(SyncTombstoneStore.BUCKET_TASKS, normalized.id)
        if (normalized.isPinned || normalized.isHeaderPinned) {
            tombstoneStore.recordRevival(SyncTombstoneStore.BUCKET_TASKS_UNPINNED, normalized.id)
        }
        if (normalized.isAutoUpdating) {
            ensureAutoUpdatingTasksForDate(shouldRefreshWidget = false)
        }
        refreshWidget()
    }

    suspend fun updateTask(task: TaskEntity) {
        val allBefore = db.taskDao().getAllOnce()
        val prev = allBefore.firstOrNull { it.id == task.id }
        val seriesKey = task.autoUpdateSeriesId.ifBlank { prev?.autoUpdateSeriesId.orEmpty() }.ifBlank { task.id }
        val normalized = when {
            task.isAutoUpdating -> task.copy(autoUpdateSeriesId = seriesKey)
            prev?.isAutoUpdating == true -> task.copy(isAutoUpdating = false, autoUpdateSeriesId = seriesKey)
            else -> task
        }
        if (normalized.isHeaderPinned) {
            val prevHeaders = allBefore.filter { it.isHeaderPinned && !it.isPinned && it.id != normalized.id }
            db.withTransaction {
                db.taskDao().clearAllHeaderPinned()
                db.taskDao().insert(normalized)
                if (!normalized.isAutoUpdating && prev?.isAutoUpdating == true) {
                    db.taskDao().updateAutoUpdatingForSeries(seriesKey, false)
                }
            }
            prevHeaders.forEach { tombstoneStore.recordDeletion(SyncTombstoneStore.BUCKET_TASKS_UNPINNED, it.id) }
        } else {
            db.withTransaction {
                db.taskDao().insert(normalized)
                if (!normalized.isAutoUpdating && prev?.isAutoUpdating == true) {
                    db.taskDao().updateAutoUpdatingForSeries(seriesKey, false)
                }
            }
        }
        tombstoneStore.recordRevival(SyncTombstoneStore.BUCKET_TASKS, normalized.id)
        if (normalized.isPinned || normalized.isHeaderPinned) {
            tombstoneStore.recordRevival(SyncTombstoneStore.BUCKET_TASKS_UNPINNED, normalized.id)
        } else if (prev != null && (prev.isPinned || prev.isHeaderPinned)) {
            tombstoneStore.recordDeletion(SyncTombstoneStore.BUCKET_TASKS_UNPINNED, normalized.id)
        }
        if (normalized.isAutoUpdating) {
            ensureAutoUpdatingTasksForDate(shouldRefreshWidget = false)
        }
        refreshWidget()
    }

    suspend fun ensureAutoUpdatingTasksForDate(
        targetDate: LocalDate = LocalDate.now(),
        shouldRefreshWidget: Boolean = true,
    ): Int = withContext(Dispatchers.IO) {
        val zone = ZoneId.systemDefault()
        val allTasks = db.taskDao().getAllOnce()
        val autoTasks = allTasks.filter { it.isAutoUpdating }
        if (autoTasks.isEmpty()) return@withContext 0

        val existingIds = allTasks.mapTo(mutableSetOf()) { it.id }
        val activeDeletions = tombstoneStore.activeDeletedMap(
            tombstoneStore.getSnapshot(),
            SyncTombstoneStore.BUCKET_TASKS,
        )
        val checkboxResetRegex = Regex("^(\\s*-\\s*)\\[[xX]\\]", RegexOption.MULTILINE)
        val groupedBySeries = autoTasks.groupBy { it.autoUpdateSeriesId.ifBlank { it.id } }

        val toInsert = mutableListOf<TaskEntity>()
        val headerClearIds = mutableListOf<String>()
        val targetDateIso = targetDate.atStartOfDay(zone).toInstant().toString()
        val createdNowIso = Instant.now().toString()

        for ((seriesKey, seriesTasks) in groupedBySeries) {
            val hasTodayTask = seriesTasks.any { task ->
                parseTaskDate(task.date, zone) == targetDate
            }
            if (hasTodayTask) continue

            val template = seriesTasks
                .mapNotNull { task ->
                    val taskDate = parseTaskDate(task.date, zone) ?: return@mapNotNull null
                    if (taskDate.isBefore(targetDate)) task to taskDate else null
                }
                .maxWithOrNull(compareBy({ it.second }, { it.first.createdDate.orEmpty() }))
                ?.first
                ?: continue

            val newId = "auto_${seriesKey}_$targetDate"
            if (newId in existingIds || newId in activeDeletions) continue

            val shiftedStart = template.startTime?.let { iso ->
                runCatching {
                    val time = Instant.parse(iso).atZone(zone).toLocalTime()
                    targetDate.atTime(time).atZone(zone).toInstant().toString()
                }.getOrNull()
            }
            val shiftedEnd = template.endTime?.let { iso ->
                runCatching {
                    val time = Instant.parse(iso).atZone(zone).toLocalTime()
                    targetDate.atTime(time).atZone(zone).toInstant().toString()
                }.getOrNull()
            }
            val resetDescription = checkboxResetRegex.replace(template.description, "$1[ ]")
            val shouldTransferHeader = template.isHeaderPinned &&
                allTasks.none { it.isHeaderPinned && it.id != template.id }

            if (shouldTransferHeader) {
                headerClearIds.add(template.id)
            }

            toInsert.add(
                TaskEntity(
                    id = newId,
                    title = template.title,
                    description = resetDescription,
                    completed = false,
                    date = targetDateIso,
                    startTime = shiftedStart,
                    endTime = shiftedEnd,
                    createdDate = createdNowIso,
                    isPinned = template.isPinned,
                    isHeaderPinned = shouldTransferHeader,
                    isImported = false,
                    isAutoUpdating = true,
                    autoUpdateSeriesId = seriesKey,
                ),
            )
            existingIds.add(newId)
        }

        if (toInsert.isNotEmpty()) {
            db.withTransaction {
                headerClearIds.forEach { oldId ->
                    db.taskDao().updateHeaderPinned(oldId, false)
                }
                db.taskDao().insertAll(toInsert)
            }
            tombstoneStore.recordRevivals(SyncTombstoneStore.BUCKET_TASKS, toInsert.map { it.id })
            val pinnedIds = toInsert.filter { it.isPinned || it.isHeaderPinned }.map { it.id }
            if (pinnedIds.isNotEmpty()) {
                tombstoneStore.recordRevivals(SyncTombstoneStore.BUCKET_TASKS_UNPINNED, pinnedIds)
            }
            if (shouldRefreshWidget) {
                refreshWidget()
            }
        }
        toInsert.size
    }

    private fun parseTaskDate(iso: String, zone: ZoneId): LocalDate? {
        return runCatching { Instant.parse(iso).atZone(zone).toLocalDate() }.getOrNull()
            ?: runCatching { LocalDate.parse(iso.take(10)) }.getOrNull()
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
        tombstoneStore.recordRevivals(SyncTombstoneStore.BUCKET_TASKS, tasks.map { it.id })
        val pinnedIds = tasks.filter { it.isPinned || it.isHeaderPinned }.map { it.id }
        if (pinnedIds.isNotEmpty()) {
            tombstoneStore.recordRevivals(SyncTombstoneStore.BUCKET_TASKS_UNPINNED, pinnedIds)
        }
        refreshWidget()
    }

    suspend fun toggleTaskCompleted(id: String, currentCompleted: Boolean) {
        db.taskDao().updateCompleted(id, !currentCompleted)
        refreshWidget()
    }

    suspend fun toggleTaskPinned(id: String, currentPinned: Boolean) {
        val nextPinned = !currentPinned
        val existing = db.taskDao().getAllOnce().firstOrNull { it.id == id }
        db.taskDao().updatePinned(id, nextPinned)
        if (nextPinned) {
            tombstoneStore.recordRevival(SyncTombstoneStore.BUCKET_TASKS_UNPINNED, id)
        } else if (existing != null && !existing.isHeaderPinned) {
            tombstoneStore.recordDeletion(SyncTombstoneStore.BUCKET_TASKS_UNPINNED, id)
        }
        refreshWidget()
    }

    suspend fun setTaskHeaderPinned(id: String, enable: Boolean) {
        val allBefore = db.taskDao().getAllOnce()
        db.withTransaction {
            db.taskDao().clearAllHeaderPinned()
            if (enable) {
                db.taskDao().updateHeaderPinned(id, true)
            }
        }
        allBefore
            .filter { it.isHeaderPinned && !it.isPinned && (!enable || it.id != id) }
            .forEach { tombstoneStore.recordDeletion(SyncTombstoneStore.BUCKET_TASKS_UNPINNED, it.id) }
        if (enable) {
            tombstoneStore.recordRevival(SyncTombstoneStore.BUCKET_TASKS_UNPINNED, id)
        }
        refreshWidget()
    }

    suspend fun deleteTask(id: String) {
        db.taskDao().deleteById(id)
        tombstoneStore.recordDeletion(SyncTombstoneStore.BUCKET_TASKS, id)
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

    suspend fun eraseAllTasks() {
        val existingIds = db.taskDao().getAllOnce().map { it.id }
        db.taskDao().deleteAll()
        if (existingIds.isNotEmpty()) {
            tombstoneStore.recordDeletions(SyncTombstoneStore.BUCKET_TASKS, existingIds)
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
        tombstoneStore.recordRevival(SyncTombstoneStore.BUCKET_TRANSACTIONS, tx.id)
    }

    suspend fun deleteTransaction(id: String) {
        db.transactionDao().deleteById(id)
        tombstoneStore.recordDeletion(SyncTombstoneStore.BUCKET_TRANSACTIONS, id)
    }

    suspend fun addCreditCard(card: CreditCardEntity) {
        db.creditCardDao().insert(card)
        tombstoneStore.recordRevival(SyncTombstoneStore.BUCKET_CREDIT_CARDS, card.id)
    }

    suspend fun deleteCreditCard(id: String) {
        db.creditCardDao().deleteById(id)
        tombstoneStore.recordDeletion(SyncTombstoneStore.BUCKET_CREDIT_CARDS, id)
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
        tombstoneStore.recordRevival(SyncTombstoneStore.BUCKET_NOTES, note.id)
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
        tombstoneStore.recordDeletion(SyncTombstoneStore.BUCKET_NOTES, id)
    }

    suspend fun addCategory(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        val current = db.categoryDao().getAllOnce()
        if (current.none { it.name.equals(trimmed, ignoreCase = true) }) {
            val nextOrder = (current.maxOfOrNull { it.sortOrder } ?: -1) + 1
            db.categoryDao().insert(CategoryEntity(name = trimmed, sortOrder = nextOrder))
        }
        tombstoneStore.recordRevival(
            SyncTombstoneStore.BUCKET_NOTE_CATEGORIES,
            SyncTombstoneStore.normalizeCategoryKey(trimmed),
        )
    }

    suspend fun renameCategory(oldName: String, newName: String): Result<String> {
        val oldTrimmed = oldName.trim()
        val newTrimmed = newName.trim()
        if (oldTrimmed.isEmpty() || newTrimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Category name cannot be empty."))
        }
        if (oldTrimmed.equals(OTHER_CATEGORY, ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("\"$OTHER_CATEGORY\" cannot be renamed."))
        }
        if (newTrimmed.equals(OTHER_CATEGORY, ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("\"$OTHER_CATEGORY\" is reserved."))
        }
        if (oldTrimmed == newTrimmed) {
            return Result.success(newTrimmed)
        }

        var existingName: String? = null
        var duplicateFound = false
        var notFound = false
        db.withTransaction {
            val current = db.categoryDao().getAllOnce()
            val target = current.firstOrNull { it.name.equals(oldTrimmed, ignoreCase = true) }
            if (target == null) {
                notFound = true
                return@withTransaction
            }
            existingName = target.name
            val conflicts = current.any {
                !it.name.equals(target.name, ignoreCase = true) &&
                    it.name.equals(newTrimmed, ignoreCase = true)
            }
            if (conflicts) {
                duplicateFound = true
                return@withTransaction
            }
            db.categoryDao().deleteByName(target.name)
            db.categoryDao().insert(CategoryEntity(name = newTrimmed, sortOrder = target.sortOrder))
            db.noteDao().reassignCategoryNotes(target.name, newTrimmed)
        }

        if (notFound) {
            return Result.failure(IllegalStateException("Category not found."))
        }
        if (duplicateFound) {
            return Result.failure(IllegalArgumentException("A category named \"$newTrimmed\" already exists."))
        }

        val resolvedOld = existingName ?: oldTrimmed
        val oldKey = SyncTombstoneStore.normalizeCategoryKey(resolvedOld)
        val newKey = SyncTombstoneStore.normalizeCategoryKey(newTrimmed)
        if (oldKey != newKey) {
            tombstoneStore.recordDeletion(SyncTombstoneStore.BUCKET_NOTE_CATEGORIES, oldKey)
        }
        tombstoneStore.recordRevival(SyncTombstoneStore.BUCKET_NOTE_CATEGORIES, newKey)
        return Result.success(newTrimmed)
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
        tombstoneStore.recordDeletion(
            SyncTombstoneStore.BUCKET_NOTE_CATEGORIES,
            SyncTombstoneStore.normalizeCategoryKey(name),
        )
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
        tombstoneStore.recordRevival(SyncTombstoneStore.BUCKET_PASSWORDS, entry.id)
    }

    suspend fun updatePassword(entry: PasswordEntity) {
        db.passwordDao().insert(entry)
        tombstoneStore.recordRevival(SyncTombstoneStore.BUCKET_PASSWORDS, entry.id)
    }

    suspend fun deletePassword(id: String) {
        db.passwordDao().deleteById(id)
        tombstoneStore.recordDeletion(SyncTombstoneStore.BUCKET_PASSWORDS, id)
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
        val key = "year_$year"
        if (totalExams == null || totalExams <= 0) {
            db.examYearConfigDao().deleteByYear(year)
            tombstoneStore.recordDeletion(SyncTombstoneStore.BUCKET_EXAM_YEAR_CONFIGS, key)
        } else {
            db.examYearConfigDao().insert(
                ExamYearConfigEntity(
                    year = year,
                    totalExams = totalExams,
                    updatedAt = System.currentTimeMillis(),
                ),
            )
            tombstoneStore.recordRevival(SyncTombstoneStore.BUCKET_EXAM_YEAR_CONFIGS, key)
        }
    }

    suspend fun saveExamRegistration(item: ExamRegistrationEntity) {
        db.examRegistrationDao().insert(item)
        tombstoneStore.recordRevival(SyncTombstoneStore.BUCKET_EXAM_REGISTRATIONS, item.id)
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
        tombstoneStore.recordDeletion(SyncTombstoneStore.BUCKET_EXAM_REGISTRATIONS, id)
        current?.receiptPath?.let { path ->
            withContext(Dispatchers.IO) {
                runCatching { File(path).delete() }
            }
        }
        refreshWidget()
    }

    suspend fun saveExamStream(stream: ExamStreamEntity) {
        db.examStreamDao().insert(stream)
        tombstoneStore.recordRevival(SyncTombstoneStore.BUCKET_EXAM_STREAMS, stream.id)
    }

    suspend fun deleteExamStream(streamId: String) {
        val resultIds = db.examResultDao().getAllOnce()
            .filter { it.streamId == streamId }
            .map { it.id }
        val resultIdSet = resultIds.toSet()
        val markIds = db.examSubjectMarkDao().getAllOnce()
            .filter { it.examResultId in resultIdSet }
            .map { it.id }
        db.withTransaction {
            db.examSubjectMarkDao().deleteByStreamId(streamId)
            db.examResultDao().deleteByStreamId(streamId)
            db.examStreamDao().deleteById(streamId)
        }
        tombstoneStore.recordDeletion(SyncTombstoneStore.BUCKET_EXAM_STREAMS, streamId)
        tombstoneStore.recordDeletions(SyncTombstoneStore.BUCKET_EXAM_RESULTS, resultIds)
        tombstoneStore.recordDeletions(SyncTombstoneStore.BUCKET_EXAM_SUBJECT_MARKS, markIds)
    }

    suspend fun saveExamResultWithSubjects(
        result: ExamResultEntity,
        subjects: List<ExamSubjectMarkEntity>,
    ) {
        val existingMarkIds = db.examSubjectMarkDao().getAllOnce()
            .filter { it.examResultId == result.id }
            .map { it.id }
            .toSet()
        val newMarkIds = subjects.map { it.id }.toSet()
        val removedMarkIds = existingMarkIds - newMarkIds
        db.withTransaction {
            db.examResultDao().insert(result)
            db.examSubjectMarkDao().deleteByExamResultId(result.id)
            if (subjects.isNotEmpty()) {
                db.examSubjectMarkDao().insertAll(subjects)
            }
        }
        tombstoneStore.recordRevival(SyncTombstoneStore.BUCKET_EXAM_RESULTS, result.id)
        if (newMarkIds.isNotEmpty()) {
            tombstoneStore.recordRevivals(SyncTombstoneStore.BUCKET_EXAM_SUBJECT_MARKS, newMarkIds)
        }
        if (removedMarkIds.isNotEmpty()) {
            tombstoneStore.recordDeletions(SyncTombstoneStore.BUCKET_EXAM_SUBJECT_MARKS, removedMarkIds)
        }
    }

    suspend fun deleteExamResult(resultId: String) {
        val markIds = db.examSubjectMarkDao().getAllOnce()
            .filter { it.examResultId == resultId }
            .map { it.id }
        db.withTransaction {
            db.examSubjectMarkDao().deleteByExamResultId(resultId)
            db.examResultDao().deleteById(resultId)
        }
        tombstoneStore.recordDeletion(SyncTombstoneStore.BUCKET_EXAM_RESULTS, resultId)
        tombstoneStore.recordDeletions(SyncTombstoneStore.BUCKET_EXAM_SUBJECT_MARKS, markIds)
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
        tombstoneStore.recordRevival(SyncTombstoneStore.BUCKET_ACADEMIC_SUMMARIES, summary.id)
        refreshWidget()
    }

    suspend fun saveAcademicSummaries(summaries: List<AcademicSummaryEntity>) {
        if (summaries.isEmpty()) return
        db.academicSummaryDao().insertAll(summaries)
        tombstoneStore.recordRevivals(
            SyncTombstoneStore.BUCKET_ACADEMIC_SUMMARIES,
            summaries.map { it.id },
        )
        refreshWidget()
    }

    suspend fun deleteAcademicSummary(id: String) {
        db.academicSummaryDao().deleteById(id)
        tombstoneStore.recordDeletion(SyncTombstoneStore.BUCKET_ACADEMIC_SUMMARIES, id)
        refreshWidget()
    }

    suspend fun clearAllAcademicSummaries() {
        val allIds = db.academicSummaryDao().getAllOnce().map { it.id }
        db.academicSummaryDao().deleteAll()
        tombstoneStore.recordDeletions(SyncTombstoneStore.BUCKET_ACADEMIC_SUMMARIES, allIds)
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
        tombstoneStore.recordRevival(SyncTombstoneStore.BUCKET_EMAIL_SUMMARIES, summary.id)
        refreshWidget()
    }

    suspend fun saveEmailBatchSummaries(summaries: List<EmailBatchSummaryEntity>) {
        if (summaries.isEmpty()) return
        db.emailBatchSummaryDao().insertAll(summaries)
        tombstoneStore.recordRevivals(
            SyncTombstoneStore.BUCKET_EMAIL_SUMMARIES,
            summaries.map { it.id },
        )
        refreshWidget()
    }

    suspend fun deleteEmailBatchSummary(id: String) {
        db.emailBatchSummaryDao().deleteById(id)
        tombstoneStore.recordDeletion(SyncTombstoneStore.BUCKET_EMAIL_SUMMARIES, id)
        refreshWidget()
    }

    suspend fun clearAllEmailBatchSummaries() {
        val allIds = db.emailBatchSummaryDao().getAllOnce().map { it.id }
        db.withTransaction {
            db.emailBatchSummaryDao().deleteAll()
            db.trackedEmailMessageDao().resetAllSummarized()
        }
        tombstoneStore.recordDeletions(SyncTombstoneStore.BUCKET_EMAIL_SUMMARIES, allIds)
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
        tombstoneStore.recordRevival(SyncTombstoneStore.BUCKET_GITHUB_SUMMARIES, summary.id)
        refreshWidget()
    }

    suspend fun deleteGitHubDailySummary(id: String) {
        db.gitHubDailySummaryDao().deleteById(id)
        tombstoneStore.recordDeletion(SyncTombstoneStore.BUCKET_GITHUB_SUMMARIES, id)
        refreshWidget()
    }

    suspend fun clearAllGitHubDailySummaries() {
        val allIds = db.gitHubDailySummaryDao().getAllOnce().map { it.id }
        db.withTransaction {
            db.gitHubDailySummaryDao().deleteAll()
            db.gitHubCommitDao().resetAllSummarized()
        }
        tombstoneStore.recordDeletions(SyncTombstoneStore.BUCKET_GITHUB_SUMMARIES, allIds)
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
    }

    suspend fun saveGeminiChatMessage(message: GeminiChatMessageEntity) {
        db.geminiChatMessageDao().insert(message)
        tombstoneStore.recordRevival(SyncTombstoneStore.BUCKET_GEMINI_CHAT_MESSAGES, message.id)
    }

    suspend fun saveGeminiChatMessages(messages: List<GeminiChatMessageEntity>) {
        if (messages.isEmpty()) return
        db.geminiChatMessageDao().insertAll(messages)
        tombstoneStore.recordRevivals(
            SyncTombstoneStore.BUCKET_GEMINI_CHAT_MESSAGES,
            messages.map { it.id },
        )
    }

    suspend fun deleteGeminiChatMessage(id: String) {
        val existing = db.geminiChatMessageDao().getById(id)
        db.geminiChatMessageDao().deleteById(id)
        tombstoneStore.recordDeletion(SyncTombstoneStore.BUCKET_GEMINI_CHAT_MESSAGES, id)
        deleteChatImageFile(existing?.imagePath)
    }

    suspend fun deleteGeminiChatDay(dayIso: String) {
        val dayMsgs = db.geminiChatMessageDao().getByDayOnce(dayIso)
        db.geminiChatMessageDao().deleteByDay(dayIso)
        tombstoneStore.recordDeletions(
            SyncTombstoneStore.BUCKET_GEMINI_CHAT_MESSAGES,
            dayMsgs.map { it.id },
        )
        dayMsgs.forEach { deleteChatImageFile(it.imagePath) }
    }

    suspend fun reassignGeminiChatCategory(oldCategory: String, fallbackCategory: String) {
        db.geminiChatMessageDao().reassignCategory(oldCategory, fallbackCategory)
    }

    suspend fun clearAllGeminiChatMessages() {
        val all = db.geminiChatMessageDao().getAllOnce()
        db.geminiChatMessageDao().deleteAll()
        tombstoneStore.recordDeletions(
            SyncTombstoneStore.BUCKET_GEMINI_CHAT_MESSAGES,
            all.map { it.id },
        )
        all.forEach { deleteChatImageFile(it.imagePath) }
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

    suspend fun refreshAppUsageWidget() {
        runCatching { DeviceUsageWidget().updateAll(context) }
        runCatching { RemainderrWidget().updateAll(context) }
    }

    // --- DAILY APP USAGE HISTORY (SYNCED TO GOOGLE DRIVE) ---
    val dailyAppUsage: Flow<List<DailyAppUsageEntity>> = db.dailyAppUsageDao().observeAll()

    fun observeDailyAppUsageForDay(dayIso: String): Flow<List<DailyAppUsageEntity>> =
        db.dailyAppUsageDao().observeByDay(dayIso)

    suspend fun getDailyAppUsageOnce(): List<DailyAppUsageEntity> =
        db.dailyAppUsageDao().getAllOnce()

    suspend fun replaceDailyAppUsage(items: List<DailyAppUsageEntity>) {
        db.withTransaction {
            db.dailyAppUsageDao().deleteAll()
            if (items.isNotEmpty()) {
                db.dailyAppUsageDao().insertAll(items)
            }
        }
        refreshAppUsageWidget()
    }

    suspend fun recordUsageFromDevice(daysBack: Int = 7): Boolean = withContext(Dispatchers.IO) {
        val currentDeviceId = configStore.getOrCreateDeviceId()
        val currentDeviceName = configStore.getDeviceName()

        // Adopt any legacy rows that lack a deviceId
        val allExisting = db.dailyAppUsageDao().getAllOnce()
        val legacyRows = allExisting.filter { it.deviceId.isBlank() }
        if (legacyRows.isNotEmpty()) {
            db.withTransaction {
                legacyRows.groupBy { it.dayIso }.forEach { (dayIso, dayRows) ->
                    val existingForDev = allExisting.filter { it.dayIso == dayIso && it.deviceId == currentDeviceId }
                    db.dailyAppUsageDao().deleteByDayForDevice(dayIso, currentDeviceId)
                    if (existingForDev.isEmpty()) {
                        val adopted = AppUsageStatsHelper.compressUnder15mItems(
                            dayRows.map {
                                com.example.widget.AppUsageItem(
                                    packageName = it.packageName,
                                    appName = it.appName,
                                    durationMillis = it.durationMillis,
                                    colorInt = it.colorInt,
                                    sessionCount = it.sessionCount,
                                )
                            },
                        ).map { item ->
                            DailyAppUsageEntity(
                                id = "$dayIso|$currentDeviceId|${item.packageName}",
                                dayIso = dayIso,
                                packageName = item.packageName,
                                appName = item.appName,
                                durationMillis = item.durationMillis,
                                sessionCount = item.sessionCount,
                                colorInt = item.colorInt,
                                updatedAt = dayRows.maxOfOrNull { it.updatedAt } ?: System.currentTimeMillis(),
                                deviceId = currentDeviceId,
                                deviceName = currentDeviceName,
                            )
                        }
                        if (adopted.isNotEmpty()) db.dailyAppUsageDao().insertAll(adopted)
                    } else {
                        db.dailyAppUsageDao().insertAll(existingForDev)
                    }
                }
            }
        }

        if (!AppUsageStatsHelper.hasUsageStatsPermission(context)) {
            return@withContext false
        }
        val todayIso = LocalDate.now().toString()
        val computedByDate = AppUsageStatsHelper.loadRecentDaysUsage(context, daysBack = daysBack)
        if (computedByDate.isEmpty()) return@withContext false

        var anyChanged = false
        db.withTransaction {
            computedByDate.forEach { (date, result) ->
                val dayIso = date.toString()
                val compressedItems = AppUsageStatsHelper.compressUnder15mItems(result.items)
                val computedTotal = compressedItems.sumOf { it.durationMillis }
                if (compressedItems.isEmpty() || computedTotal <= 0L) return@forEach

                val existingForDayThisDevice = db.dailyAppUsageDao().getByDayOnce(dayIso)
                    .filter { it.deviceId == currentDeviceId || it.deviceId.isBlank() }
                val existingTotal = existingForDayThisDevice.sumOf { it.durationMillis }
                val shouldWrite = when {
                    dayIso == todayIso -> true
                    existingForDayThisDevice.isEmpty() -> true
                    computedTotal >= existingTotal -> true
                    else -> false
                }

                if (shouldWrite) {
                    val freshEntities = compressedItems.map { item ->
                        DailyAppUsageEntity(
                            id = "$dayIso|$currentDeviceId|${item.packageName}",
                            dayIso = dayIso,
                            packageName = item.packageName,
                            appName = item.appName,
                            durationMillis = item.durationMillis,
                            sessionCount = item.sessionCount,
                            colorInt = item.colorInt,
                            updatedAt = result.updatedAtMillis,
                            deviceId = currentDeviceId,
                            deviceName = currentDeviceName,
                        )
                    }
                    db.dailyAppUsageDao().deleteByDayForDevice(dayIso, currentDeviceId)
                    db.dailyAppUsageDao().insertAll(freshEntities)
                    anyChanged = true
                }
            }
        }
        if (anyChanged) {
            refreshAppUsageWidget()
        }
        true
    }

    // --- DOCUMENT VAULT (FOLDERS + COMPRESSED DOCUMENTS, SYNCED TO DRIVE) ---
    val documentFolders: Flow<List<DocumentFolderEntity>> = db.documentFolderDao().observeAll()
    val vaultDocuments: Flow<List<VaultDocumentEntity>> = db.vaultDocumentDao().observeAll()

    suspend fun getDocumentFoldersOnce(): List<DocumentFolderEntity> =
        db.documentFolderDao().getAllOnce()

    suspend fun getVaultDocumentsOnce(): List<VaultDocumentEntity> =
        db.vaultDocumentDao().getAllOnce()

    suspend fun createDocumentFolder(name: String, parentId: String?): Result<DocumentFolderEntity> {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) {
            return Result.failure(IllegalArgumentException("Folder name cannot be empty."))
        }
        val existing = db.documentFolderDao().getAllOnce()
        val duplicate = existing.any {
            it.parentId == parentId && it.name.equals(cleanName, ignoreCase = true)
        }
        if (duplicate) {
            return Result.failure(IllegalStateException("A folder named \"$cleanName\" already exists here."))
        }
        val now = System.currentTimeMillis()
        val folder = DocumentFolderEntity(
            id = UUID.randomUUID().toString(),
            name = cleanName,
            parentId = parentId,
            createdAt = now,
            updatedAt = now,
        )
        db.documentFolderDao().insert(folder)
        tombstoneStore.recordRevival(SyncTombstoneStore.BUCKET_DOCUMENT_FOLDERS, folder.id, now)
        return Result.success(folder)
    }

    suspend fun renameDocumentFolder(folderId: String, newName: String): Result<Unit> {
        val cleanName = newName.trim()
        if (cleanName.isEmpty()) {
            return Result.failure(IllegalArgumentException("Folder name cannot be empty."))
        }
        val all = db.documentFolderDao().getAllOnce()
        val target = all.firstOrNull { it.id == folderId }
            ?: return Result.failure(IllegalStateException("Folder not found."))
        val duplicate = all.any {
            it.id != folderId && it.parentId == target.parentId && it.name.equals(cleanName, ignoreCase = true)
        }
        if (duplicate) {
            return Result.failure(IllegalStateException("A folder named \"$cleanName\" already exists here."))
        }
        val now = System.currentTimeMillis()
        db.documentFolderDao().insert(target.copy(name = cleanName, updatedAt = now))
        tombstoneStore.recordRevival(SyncTombstoneStore.BUCKET_DOCUMENT_FOLDERS, folderId, now)
        return Result.success(Unit)
    }

    suspend fun deleteDocumentFolderRecursive(folderId: String) {
        val allFolders = db.documentFolderDao().getAllOnce()
        val allDocs = db.vaultDocumentDao().getAllOnce()

        val foldersToDelete = linkedSetOf<String>()
        val queue = ArrayDeque<String>()
        queue.add(folderId)
        while (queue.isNotEmpty()) {
            val currentId = queue.removeFirst()
            if (foldersToDelete.add(currentId)) {
                allFolders
                    .filter { it.parentId == currentId }
                    .forEach { queue.addLast(it.id) }
            }
        }

        val docsToDelete = allDocs.filter { it.folderId != null && it.folderId in foldersToDelete }
        val now = System.currentTimeMillis()
        db.withTransaction {
            if (docsToDelete.isNotEmpty()) {
                docsToDelete.map { it.id }.chunked(200).forEach { chunk ->
                    db.vaultDocumentDao().deleteByIds(chunk)
                }
            }
            if (foldersToDelete.isNotEmpty()) {
                foldersToDelete.toList().chunked(200).forEach { chunk ->
                    db.documentFolderDao().deleteByIds(chunk)
                }
            }
        }

        docsToDelete.forEach { doc ->
            documentVaultStore.deleteLocalFile(doc.localPath)
        }
        tombstoneStore.recordDeletions(SyncTombstoneStore.BUCKET_DOCUMENT_FOLDERS, foldersToDelete, now)
        if (docsToDelete.isNotEmpty()) {
            tombstoneStore.recordDeletions(
                SyncTombstoneStore.BUCKET_VAULT_DOCUMENTS,
                docsToDelete.map { it.id },
                now,
            )
        }
    }

    suspend fun importAndSaveDocument(uri: Uri, folderId: String?): Result<VaultDocumentEntity> {
        val result = documentVaultStore.importAndCompress(uri, folderId)
        return result.onSuccess { doc ->
            db.vaultDocumentDao().insert(doc)
            tombstoneStore.recordRevival(SyncTombstoneStore.BUCKET_VAULT_DOCUMENTS, doc.id, doc.updatedAt)
        }
    }

    suspend fun renameVaultDocument(docId: String, newTitle: String) {
        val clean = newTitle.trim()
        if (clean.isEmpty()) return
        val existing = db.vaultDocumentDao().getAllOnce().firstOrNull { it.id == docId } ?: return
        val now = System.currentTimeMillis()
        db.vaultDocumentDao().insert(existing.copy(title = clean, updatedAt = now))
        tombstoneStore.recordRevival(SyncTombstoneStore.BUCKET_VAULT_DOCUMENTS, docId, now)
    }

    suspend fun moveVaultDocument(docId: String, targetFolderId: String?) {
        val existing = db.vaultDocumentDao().getAllOnce().firstOrNull { it.id == docId } ?: return
        if (existing.folderId == targetFolderId) return
        val now = System.currentTimeMillis()
        db.vaultDocumentDao().insert(existing.copy(folderId = targetFolderId, updatedAt = now))
        tombstoneStore.recordRevival(SyncTombstoneStore.BUCKET_VAULT_DOCUMENTS, docId, now)
    }

    suspend fun deleteVaultDocument(docId: String) {
        val existing = db.vaultDocumentDao().getAllOnce().firstOrNull { it.id == docId }
        db.vaultDocumentDao().deleteById(docId)
        existing?.let { documentVaultStore.deleteLocalFile(it.localPath) }
        tombstoneStore.recordDeletion(SyncTombstoneStore.BUCKET_VAULT_DOCUMENTS, docId)
    }

    suspend fun replaceDocumentsData(
        folders: List<DocumentFolderEntity>,
        documents: List<VaultDocumentEntity>,
    ) {
        val activePaths = documents.map { it.localPath }.toSet()
        val oldDocs = db.vaultDocumentDao().getAllOnce()
        db.withTransaction {
            db.documentFolderDao().deleteAll()
            if (folders.isNotEmpty()) db.documentFolderDao().insertAll(folders)
            db.vaultDocumentDao().deleteAll()
            if (documents.isNotEmpty()) db.vaultDocumentDao().insertAll(documents)
        }
        oldDocs.forEach { old ->
            if (old.localPath !in activePaths) {
                documentVaultStore.deleteLocalFile(old.localPath)
            }
        }
    }

    fun recordDiaryDeletion(entryId: Long) {
        tombstoneStore.recordDeletion(SyncTombstoneStore.BUCKET_DIARY_ENTRIES, entryId.toString())
    }

    fun recordDiaryRevival(entryId: Long) {
        tombstoneStore.recordRevival(SyncTombstoneStore.BUCKET_DIARY_ENTRIES, entryId.toString())
    }
}



