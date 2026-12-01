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

    @Query("UPDATE notes SET category = NULL WHERE category = :category")
    suspend fun clearCategoryFromNotes(category: String)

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

    @Query("SELECT * FROM academic_updates ORDER BY receivedAt DESC LIMIT :limit")
    suspend fun getRecentOnce(limit: Int = 150): List<AcademicUpdateEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(update: AcademicUpdateEntity)

    @Query("UPDATE academic_updates SET isRead = 1 WHERE id = :id")
    suspend fun markRead(id: String)

    @Query("UPDATE academic_updates SET isRead = 1")
    suspend fun markAllRead()

    @Query("DELETE FROM academic_updates WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM academic_updates")
    suspend fun deleteAll()
}
