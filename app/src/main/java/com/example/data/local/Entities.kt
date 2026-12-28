package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey val id: String,
    val title: String,
    val description: String,
    val completed: Boolean,
    val date: String,
    val startTime: String? = null,
    val endTime: String? = null,
    val createdDate: String? = null,
    val isPinned: Boolean = false,
    val isHeaderPinned: Boolean = false,
    val isImported: Boolean = false,
    val isAutoUpdating: Boolean = false,
    val autoUpdateSeriesId: String = "",
)

@Serializable
@Entity(tableName = "transactions")
data class TransactionEntity(
    @PrimaryKey val id: String,
    val title: String,
    val amount: Double,
    val category: String,
    val date: String,
)

@Serializable
@Entity(tableName = "credit_cards")
data class CreditCardEntity(
    @PrimaryKey val id: String,
    val bankName: String,
    val cardNumber: String,
    val expiry: String,
    val type: String,
    val cardHolder: String,
    val color: String,
)

@Serializable
@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey val id: String,
    val title: String,
    val content: String,
    val createdAt: String,
    val isFavorite: Boolean = false,
    val isCompleted: Boolean = false,
    val category: String? = null,
)

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey val name: String,
    val sortOrder: Int = 0,
)

@Serializable
@Entity(tableName = "passwords")
data class PasswordEntity(
    @PrimaryKey val id: String,
    val site: String,
    val username: String,
    val password: String,
)

@Serializable
@Entity(tableName = "exam_registrations")
data class ExamRegistrationEntity(
    @PrimaryKey val id: String,
    val stream: String,
    val examName: String,
    val examDate: String,
    val isRegistered: Boolean = false,
    val isCompleted: Boolean = false,
    val receiptPath: String? = null,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Serializable
@Entity(tableName = "exam_streams")
data class ExamStreamEntity(
    @PrimaryKey val id: String,
    val name: String,
    val sortOrder: Int = 0,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Serializable
@Entity(tableName = "exam_results")
data class ExamResultEntity(
    @PrimaryKey val id: String,
    val streamId: String,
    val examName: String,
    val term: String,
    val year: Int,
    val totalOutOfFinal: Double,
    val totalOutOfThisTerm: Double,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Serializable
@Entity(tableName = "exam_subject_marks")
data class ExamSubjectMarkEntity(
    @PrimaryKey val id: String,
    val examResultId: String,
    val name: String,
    val marksObtained: Double,
    val outOfThisTerm: Double,
    val outOfFinal: Double,
    val sortOrder: Int = 0,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Serializable
@Entity(tableName = "exam_year_configs")
data class ExamYearConfigEntity(
    @PrimaryKey val year: Int,
    val totalExams: Int,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "tracked_update_rules")
data class TrackedUpdateRuleEntity(
    @PrimaryKey val id: String,
    val appName: String,
    val packageName: String,
    val groupName: String,
    val isEnabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val ruleType: String = RULE_TYPE_GROUP,
) {
    companion object {
        const val RULE_TYPE_GROUP = "GROUP"
        const val RULE_TYPE_APP = "APP"
    }
}

@Entity(tableName = "academic_updates")
data class AcademicUpdateEntity(
    @PrimaryKey val id: String,
    val ruleId: String,
    val appName: String,
    val packageName: String,
    val groupName: String,
    val notificationTitle: String,
    val body: String,
    val subText: String = "",
    val receivedAt: Long,
    val isRead: Boolean = false,
    val sourceType: String = TrackedUpdateRuleEntity.RULE_TYPE_GROUP,
)

@Serializable
@Entity(tableName = "academic_summaries")
data class AcademicSummaryEntity(
    @PrimaryKey val id: String,
    val windowStartMillis: Long,
    val windowEndMillis: Long,
    val groupSummary: String,
    val messageCount: Int,
    val summaryText: String,
    val isManual: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "tracked_email_rules")
data class TrackedEmailRuleEntity(
    @PrimaryKey val id: String,
    val emailAddress: String,
    val label: String = "",
    val isEnabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "tracked_emails")
data class TrackedEmailMessageEntity(
    @PrimaryKey val id: String,
    val ruleEmail: String,
    val sender: String,
    val recipient: String,
    val subject: String,
    val snippet: String,
    val bodyText: String,
    val receivedAt: Long,
    val fetchedAt: Long = System.currentTimeMillis(),
    val isSummarized: Boolean = false,
)

@Serializable
@Entity(tableName = "email_batch_summaries")
data class EmailBatchSummaryEntity(
    @PrimaryKey val id: String,
    val batchStartMillis: Long,
    val batchEndMillis: Long,
    val trackedEmailsLabel: String,
    val emailCount: Int,
    val summaryText: String,
    val modelId: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "detected_exam_registrations")
data class DetectedExamRegistrationEntity(
    @PrimaryKey val id: String,
    val examName: String,
    val stream: String = "",
    val examDate: String = "",
    val deadlineDate: String = "",
    val details: String = "",
    val sourceGroup: String = "",
    val sourceSummaryId: String = "",
    val isAddedToExams: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "scheduled_ai_requests")
data class ScheduledAiRequestEntity(
    @PrimaryKey val id: String,
    val queryPrompt: String,
    val frequency: String = FREQ_WEEKLY,
    val isEnabled: Boolean = true,
    val lastRunAt: Long = 0L,
    val nextRunAt: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
) {
    companion object {
        const val FREQ_WEEKLY = "WEEKLY"
        const val FREQ_MONTHLY = "MONTHLY"
    }
}

@Entity(tableName = "scheduled_ai_results")
data class ScheduledAiResultEntity(
    @PrimaryKey val id: String,
    val requestId: String,
    val queryPrompt: String,
    val frequency: String = ScheduledAiRequestEntity.FREQ_WEEKLY,
    val weekLabel: String,
    val summaryText: String,
    val modelId: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "github_commits")
data class GitHubCommitEntity(
    @PrimaryKey val id: String,
    val sha: String,
    val repoFullName: String,
    val author: String,
    val message: String,
    val committedAt: Long,
    val dayIso: String,
    val htmlUrl: String = "",
    val fetchedAt: Long = System.currentTimeMillis(),
    val isSummarized: Boolean = false,
)

@Serializable
@Entity(tableName = "github_daily_summaries")
data class GitHubDailySummaryEntity(
    @PrimaryKey val id: String,
    val dayIso: String,
    val commitCount: Int,
    val repoSummary: String,
    val summaryText: String,
    val modelId: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Serializable
@Entity(tableName = "gemini_chat_messages")
data class GeminiChatMessageEntity(
    @PrimaryKey val id: String,
    val dayIso: String,
    val role: String,
    val content: String,
    val modelId: String = "",
    val imagePath: String? = null,
    val category: String = "",
    val createdAt: Long = System.currentTimeMillis(),
) {
    companion object {
        const val ROLE_USER = "USER"
        const val ROLE_ASSISTANT = "ASSISTANT"
    }
}

@Serializable
@Entity(tableName = "daily_app_usage")
data class DailyAppUsageEntity(
    @PrimaryKey val id: String, // "$dayIso|$deviceId|$packageName"
    val dayIso: String,
    val packageName: String,
    val appName: String,
    val durationMillis: Long,
    val sessionCount: Int = 0,
    val colorInt: Int = 0,
    val updatedAt: Long = System.currentTimeMillis(),
    val deviceId: String = "",
    val deviceName: String = "",
)

@Serializable
@Entity(tableName = "document_folders")
data class DocumentFolderEntity(
    @PrimaryKey val id: String,
    val name: String,
    val parentId: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Serializable
@Entity(tableName = "vault_documents")
data class VaultDocumentEntity(
    @PrimaryKey val id: String,
    val folderId: String? = null,
    val title: String,
    val fileName: String,
    val mimeType: String,
    val localPath: String,
    val originalSizeBytes: Long,
    val compressedSizeBytes: Long,
    val pageCount: Int = 1,
    val fileMd5: String = "",
    val driveFileId: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)



