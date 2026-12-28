package com.example.data.remote

import android.accounts.Account
import android.app.Activity
import android.content.Context
import android.util.Patterns
import com.example.data.local.AcademicSummaryEntity
import com.example.data.local.CreditCardEntity
import com.example.data.local.DailyAppUsageEntity
import com.example.data.local.DiaryEntryJson
import com.example.data.local.DiaryEntryModel
import com.example.data.local.DiaryFileStore
import com.example.data.local.DiaryPlace
import com.example.data.local.DiaryQaItem
import com.example.data.local.DocumentFolderEntity
import com.example.data.local.DocumentVaultStore
import com.example.data.local.EmailBatchSummaryEntity
import com.example.data.local.ExamRegistrationEntity
import com.example.data.local.ExamResultEntity
import com.example.data.local.ExamStreamEntity
import com.example.data.local.ExamSubjectMarkEntity
import com.example.data.local.ExamYearConfigEntity
import com.example.data.local.GeminiChatMessageEntity
import com.example.data.local.GitHubDailySummaryEntity
import com.example.data.local.NoteEntity
import com.example.data.local.PasswordEntity
import com.example.data.local.PlannedPlace
import com.example.data.local.SecureConfigStore
import com.example.data.local.SyncTombstoneStore
import com.example.data.local.SyncTombstonesPayload
import com.example.data.local.TaskEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.VaultDocumentEntity
import com.example.data.repository.RemainderrRepository
import com.example.widget.AppUsageItem
import com.example.widget.AppUsageStatsHelper
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.time.Instant
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@Serializable
data class NotesSyncPayload(
    val notes: List<NoteEntity> = emptyList(),
    val categories: List<String> = emptyList(),
)

@Serializable
data class TransactionsSyncPayload(
    val transactions: List<TransactionEntity> = emptyList(),
    val creditCards: List<CreditCardEntity> = emptyList(),
)

@Serializable
data class ExamsSyncPayload(
    val registrations: List<ExamRegistrationEntity> = emptyList(),
    val streams: List<ExamStreamEntity> = emptyList(),
    val results: List<ExamResultEntity> = emptyList(),
    val subjectMarks: List<ExamSubjectMarkEntity> = emptyList(),
    val yearConfigs: List<ExamYearConfigEntity> = emptyList(),
)

@Serializable
data class GeminiChatSyncPayload(
    val messages: List<GeminiChatMessageEntity> = emptyList(),
    val categories: List<String> = emptyList(),
)

@Serializable
data class DocumentsSyncPayload(
    val folders: List<DocumentFolderEntity> = emptyList(),
    val documents: List<VaultDocumentEntity> = emptyList(),
)

// --- COMPACT DRIVE SYNC DTOs (MINIMAL SPACE USAGE ON GOOGLE DRIVE) ---

@Serializable
private data class CompactNoteDto(
    val id: String,
    val t: String = "",
    val c: String = "",
    val ca: String = "",
    val fav: Boolean = false,
    val dn: Boolean = false,
    val cat: String? = null,
)

@Serializable
private data class CompactNotesPayload(
    val n: List<CompactNoteDto> = emptyList(),
    val cat: List<String> = emptyList(),
)

@Serializable
private data class CompactTaskDto(
    val id: String,
    val t: String,
    val d: String = "",
    val ok: Boolean = false,
    val dt: String,
    val st: String? = null,
    val et: String? = null,
    val p: Boolean = false,
    val hp: Boolean = false,
    val imp: Boolean = false,
    val au: Boolean = false,
    val aus: String = "",
)

@Serializable
private data class CompactTransactionDto(
    val id: String,
    val t: String,
    val a: Double,
    val c: String,
    val d: String,
)

@Serializable
private data class CompactCreditCardDto(
    val id: String,
    val bn: String,
    val num: String,
    val exp: String,
    val tp: String,
    val h: String,
    val col: String,
)

@Serializable
private data class CompactTransactionsPayload(
    val tx: List<CompactTransactionDto> = emptyList(),
    val cc: List<CompactCreditCardDto> = emptyList(),
)

@Serializable
private data class CompactPasswordDto(
    val id: String,
    val s: String,
    val u: String,
    val p: String,
)

@Serializable
private data class CompactExamRegDto(
    val id: String,
    val s: String,
    val n: String,
    val d: String,
    val reg: Boolean = false,
    val dn: Boolean = false,
    val u: Long = 0L,
)

@Serializable
private data class CompactExamStreamDto(
    val id: String,
    val n: String,
    val o: Int = 0,
    val u: Long = 0L,
)

@Serializable
private data class CompactExamResultDto(
    val id: String,
    val sid: String,
    val n: String,
    val trm: String,
    val y: Int,
    val f: Double,
    val tt: Double,
    val u: Long = 0L,
)

@Serializable
private data class CompactExamMarkDto(
    val id: String,
    val rid: String,
    val n: String,
    val m: Double,
    val tt: Double,
    val f: Double,
    val o: Int = 0,
    val u: Long = 0L,
)

@Serializable
private data class CompactExamYearDto(
    val y: Int,
    val tot: Int,
    val u: Long = 0L,
)

@Serializable
private data class CompactExamsPayload(
    val r: List<CompactExamRegDto> = emptyList(),
    val s: List<CompactExamStreamDto> = emptyList(),
    val res: List<CompactExamResultDto> = emptyList(),
    val m: List<CompactExamMarkDto> = emptyList(),
    val yc: List<CompactExamYearDto> = emptyList(),
)

@Serializable
private data class CompactAcademicSummaryDto(
    val id: String,
    val ws: Long,
    val we: Long,
    val g: String = "",
    val cnt: Int = 0,
    val txt: String,
    val man: Boolean = false,
    val c: Long = 0L,
)

@Serializable
private data class CompactEmailSummaryDto(
    val id: String,
    val bs: Long,
    val be: Long,
    val lbl: String = "",
    val cnt: Int = 0,
    val txt: String,
    val c: Long = 0L,
)

@Serializable
private data class CompactGitHubSummaryDto(
    val id: String,
    val d: String,
    val cnt: Int = 0,
    val r: String = "",
    val txt: String,
    val c: Long = 0L,
)

@Serializable
private data class CompactGeminiChatMsgDto(
    val id: String,
    val d: String,
    val r: String,
    val txt: String,
    val cat: String = "",
    val c: Long = 0L,
)

@Serializable
private data class CompactGeminiChatPayload(
    val m: List<CompactGeminiChatMsgDto> = emptyList(),
    val cat: List<String> = emptyList(),
)

@Serializable
private data class CompactUsageAppDto(
    val p: String,
    val n: String,
    val ms: Long,
    val s: Int = 0,
)

@Serializable
private data class CompactSub15mDto(
    val n: String = "",
    val ms: Long,
    val s: Int = 0,
)

@Serializable
private data class CompactUsageDayDto(
    val d: String,
    val dev: String,
    val u: Long = 0L,
    val a: List<CompactUsageAppDto> = emptyList(),
    val sub: CompactSub15mDto? = null,
)

@Serializable
private data class CompactAppUsagePayload(
    val devs: Map<String, String> = emptyMap(),
    val days: List<CompactUsageDayDto> = emptyList(),
)

@Serializable
private data class CompactDocFolderDto(
    val id: String,
    val n: String,
    val pid: String? = null,
    val c: Long = 0L,
    val u: Long = 0L,
)

@Serializable
private data class CompactVaultDocDto(
    val id: String,
    val fid: String? = null,
    val t: String,
    val fn: String,
    val mt: String,
    val os: Long = 0L,
    val cs: Long = 0L,
    val pg: Int = 1,
    val md5: String = "",
    val did: String = "",
    val c: Long = 0L,
    val u: Long = 0L,
)

@Serializable
private data class CompactDocumentsPayload(
    val f: List<CompactDocFolderDto> = emptyList(),
    val d: List<CompactVaultDocDto> = emptyList(),
)

@Serializable
private data class CompactDiaryEntryDto(
    val id: Long,
    val t: String = "",
    val txt: String = "",
    val d: String,
    val imgs: List<String> = emptyList(),
    val sum: String = "",
    val qa: List<DiaryQaItem> = emptyList(),
    val raw: String = "",
    val gem: Boolean = false,
    val pl: List<DiaryPlace> = emptyList(),
    val dfid: String = "",
    val tfid: String = "",
    val ifids: Map<String, String> = emptyMap(),
    val ds: Long = 0L,
    val u: Long = 0L,
)

@Serializable
private data class CompactDiaryPayload(
    val e: List<CompactDiaryEntryDto> = emptyList(),
)

data class DriveSyncSummary(
    val email: String,
    val folderId: String,
    val notesCount: Int,
    val tasksCount: Int,
    val transactionsCount: Int,
    val passwordsCount: Int,
    val examsCount: Int,
    val academicSummariesCount: Int = 0,
    val emailSummariesCount: Int = 0,
    val gitHubSummariesCount: Int = 0,
    val geminiChatCount: Int = 0,
    val appUsageDaysCount: Int = 0,
    val documentsCount: Int = 0,
    val diaryEntriesCount: Int = 0,
    val uploadedFilesCount: Int = 0,
    val skippedFilesCount: Int = 0,
    val syncedAt: Long,
)

private data class RemoteDriveFile(
    val id: String,
    val name: String,
    val md5Checksum: String?,
    val mimeType: String? = null,
)

private data class RemoteFileContent(
    val file: RemoteDriveFile,
    val text: String,
)

class GoogleDriveSyncManager(
    private val context: Context,
    private val repository: RemainderrRepository,
    private val secureConfigStore: SecureConfigStore,
) {
    companion object {
        const val SYNC_FOLDER_NAME = "Remainderr Sync"
        private const val DOCS_ROOT_FOLDER_NAME = "Documents"
        private const val DIARY_ROOT_FOLDER_NAME = "Diary"
        private const val DRIVE_FOLDER_MIME = "application/vnd.google-apps.folder"
        private const val FILE_NOTES = "notes.json"
        private const val FILE_TASKS = "tasks.json"
        private const val FILE_IMPORTED_TASKS = "imported_tasks.json"
        private const val FILE_TRANSACTIONS = "transactions.json"
        private const val FILE_PASSWORDS = "passwords.json"
        private const val FILE_EXAMS = "exams.json"
        private const val FILE_ACADEMIC_SUMMARIES = "academic_summaries.json"
        private const val FILE_EMAIL_SUMMARIES = "email_summaries.json"
        private const val FILE_GITHUB_SUMMARIES = "github_summaries.json"
        private const val FILE_GEMINI_CHAT_SUMMARIES = "gemini_chat_summaries.json"
        private const val FILE_APP_USAGE = "daily_app_usage.json"
        private const val FILE_DOCUMENTS_MANIFEST = "documents_manifest.json"
        private const val FILE_DIARY_MANIFEST = "diary_manifest.json"
        private const val FILE_PLANNED_PLACES = "planned_places.json"
        private const val FILE_TOMBSTONES = "sync_tombstones.json"

        val REQUIRED_SCOPES: List<Scope> = listOf(
            Scope("https://www.googleapis.com/auth/drive.file"),
            Scope("https://www.googleapis.com/auth/userinfo.email"),
        )
    }

    private val tombstoneStore = SyncTombstoneStore(context)
    private val diaryFileStore = DiaryFileStore(context)

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = false
        encodeDefaults = false
    }

    suspend fun requestAuthorization(
        activity: Activity,
        accountEmail: String? = null,
    ): AuthorizationResult =
        suspendCancellableCoroutine { cont ->
            val builder = AuthorizationRequest.builder()
                .setRequestedScopes(REQUIRED_SCOPES)
            val resolvedEmail = accountEmail?.trim().orEmpty()
                .ifBlank { secureConfigStore.getDriveEmail().trim() }
            if (resolvedEmail.isNotBlank() && Patterns.EMAIL_ADDRESS.matcher(resolvedEmail).matches()) {
                builder.setAccount(Account(resolvedEmail, "com.google"))
            }
            val request = builder.build()
            Identity.getAuthorizationClient(activity)
                .authorize(request)
                .addOnSuccessListener { result ->
                    if (cont.isActive) cont.resume(result)
                }
                .addOnFailureListener { error ->
                    if (cont.isActive) cont.resumeWithException(error)
                }
        }

    fun getAuthorizationResultFromIntent(activity: Activity, data: android.content.Intent?): AuthorizationResult {
        return Identity.getAuthorizationClient(activity).getAuthorizationResultFromIntent(data)
    }

    suspend fun refreshAccountInfo(
        accessToken: String,
        expectedEmail: String? = null,
    ): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val email = fetchUserEmail(accessToken).trim()
                .ifBlank { expectedEmail?.trim().orEmpty() }
            if (email.isNotBlank()) secureConfigStore.setDriveEmail(email)
            val folderId = ensureSyncFolder(accessToken)
            email to folderId
        }
    }

    suspend fun syncAll(accessToken: String): Result<DriveSyncSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val enabledItems = secureConfigStore.getEnabledDriveSyncItems()
            if (enabledItems.isEmpty()) {
                throw IllegalStateException("No items selected for Google Drive sync. Open Drive Sync Items in Settings to choose what to sync.")
            }

            val email = fetchUserEmail(accessToken).also {
                if (it.isNotBlank()) secureConfigStore.setDriveEmail(it)
            }
            val folderId = ensureSyncFolder(accessToken)
            val remoteFiles = listSyncFolderFiles(accessToken, folderId)
            val cachedHashes = secureConfigStore.getDriveUploadedHashes()
            val updatedHashes = cachedHashes.toMutableMap()
            var uploadedFiles = 0
            var skippedFiles = 0

            fun isRemoteUnchanged(fileName: String, remoteFile: RemoteDriveFile?): Boolean {
                val remoteMd5 = remoteFile?.md5Checksum?.takeIf { it.isNotBlank() } ?: return false
                return cachedHashes[fileName]?.equals(remoteMd5, ignoreCase = true) == true
            }

            fun uploadIfNeeded(
                fileName: String,
                remoteFile: RemoteDriveFile?,
                payload: String,
                remoteText: String?,
            ) {
                val payloadMd5 = md5Hex(payload)
                val remoteMd5 = remoteFile?.md5Checksum
                val matchesRemote = remoteFile != null && (
                    remoteMd5?.equals(payloadMd5, ignoreCase = true) == true ||
                        (remoteMd5.isNullOrBlank() && remoteText == payload)
                    )
                if (matchesRemote) {
                    updatedHashes[fileName] = remoteMd5?.ifBlank { payloadMd5 } ?: payloadMd5
                    skippedFiles++
                } else {
                    val savedMd5 = upsertJsonFile(accessToken, folderId, fileName, payload, remoteFile?.id)
                    updatedHashes[fileName] = savedMd5 ?: payloadMd5
                    uploadedFiles++
                }
            }

            val remoteTombstonesFile = remoteFiles[FILE_TOMBSTONES]
            val remoteTombstonesText = if (remoteTombstonesFile != null &&
                !isRemoteUnchanged(FILE_TOMBSTONES, remoteTombstonesFile)
            ) {
                readFileTextById(accessToken, remoteTombstonesFile.id)
            } else {
                null
            }
            val remoteTombstonesPayload = remoteTombstonesText?.let { decodeTombstonesPayload(it) }
            val mergedTombstones = tombstoneStore.mergeWithRemote(remoteTombstonesPayload)

            // 1. Notes + Categories
            val localNotes = repository.getNotesOnce()
            val mergedNotes: List<NoteEntity> = if (SecureConfigStore.SYNC_KEY_NOTES in enabledItems) {
                val activeNoteDeletions = tombstoneStore.activeDeletedMap(
                    mergedTombstones,
                    SyncTombstoneStore.BUCKET_NOTES,
                )
                val activeNoteCatDeletions = tombstoneStore.activeDeletedMap(
                    mergedTombstones,
                    SyncTombstoneStore.BUCKET_NOTE_CATEGORIES,
                )
                val localCategories = repository.getCategoriesOnce().ifEmpty { RemainderrRepository.defaultNoteCategories }
                val hasLocalTombstoned = localNotes.any {
                    tombstoneStore.isDeleted(activeNoteDeletions, it.id, parseIsoEpochMillis(it.createdAt))
                } || localCategories.any { cat ->
                    !cat.equals(RemainderrRepository.OTHER_CATEGORY, ignoreCase = true) &&
                        SyncTombstoneStore.normalizeCategoryKey(cat) in activeNoteCatDeletions
                }
                val localNotesJson = encodeNotesPayload(localNotes, localCategories)
                val remoteNotesFile = remoteFiles[FILE_NOTES]
                if (!hasLocalTombstoned &&
                    isRemoteUnchanged(FILE_NOTES, remoteNotesFile) &&
                    remoteNotesFile?.md5Checksum?.equals(md5Hex(localNotesJson), ignoreCase = true) == true
                ) {
                    updatedHashes[FILE_NOTES] = remoteNotesFile.md5Checksum!!
                    skippedFiles++
                    localNotes
                } else {
                    val remoteNotesText = remoteNotesFile?.let { readFileTextById(accessToken, it.id) }
                    val remoteNotesPayload = remoteNotesText?.let { decodeNotesPayload(it) }
                    val filteredLocalNotes = localNotes.filterNot {
                        tombstoneStore.isDeleted(activeNoteDeletions, it.id, parseIsoEpochMillis(it.createdAt))
                    }
                    val filteredRemoteNotes = remoteNotesPayload?.notes.orEmpty().filterNot {
                        tombstoneStore.isDeleted(activeNoteDeletions, it.id, parseIsoEpochMillis(it.createdAt))
                    }
                    val merged = mergeById(filteredLocalNotes, filteredRemoteNotes) { a, b ->
                        val aTime = parseIsoEpochMillis(a.createdAt)
                        val bTime = parseIsoEpochMillis(b.createdAt)
                        if (bTime > aTime) b else a
                    }
                    val normalizedMergedNotes = merged.map { n ->
                        if (n.category.isNullOrBlank()) n.copy(category = RemainderrRepository.OTHER_CATEGORY) else n
                    }
                    val filteredLocalCats = localCategories.filter { cat ->
                        cat.equals(RemainderrRepository.OTHER_CATEGORY, ignoreCase = true) ||
                            SyncTombstoneStore.normalizeCategoryKey(cat) !in activeNoteCatDeletions
                    }
                    val filteredRemoteCats = remoteNotesPayload?.categories.orEmpty().filter { cat ->
                        cat.equals(RemainderrRepository.OTHER_CATEGORY, ignoreCase = true) ||
                            SyncTombstoneStore.normalizeCategoryKey(cat) !in activeNoteCatDeletions
                    }
                    val mergedCategories = (filteredLocalCats + filteredRemoteCats + listOf(RemainderrRepository.OTHER_CATEGORY))
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .distinct()
                        .ifEmpty { RemainderrRepository.defaultNoteCategories }
                    repository.replaceNotesAndCategories(normalizedMergedNotes, mergedCategories)
                    val mergedNotesJson = encodeNotesPayload(normalizedMergedNotes, mergedCategories)
                    uploadIfNeeded(FILE_NOTES, remoteNotesFile, mergedNotesJson, remoteNotesText)
                    normalizedMergedNotes
                }
            } else {
                localNotes
            }

            // 2. Tasks (pinned/header-pinned tasks + imported JSON schedule tasks sync to Google Drive)
            val localTasks = repository.getTasksOnce()
            val localPinnedTasks = localTasks.filter { it.isPinned || it.isHeaderPinned }
            val localImportedTasks = localTasks.filter { it.isImported }
            val mergedSyncedTasks: List<TaskEntity> = if (SecureConfigStore.SYNC_KEY_TASKS in enabledItems) {
                val activeTaskDeletions = tombstoneStore.activeDeletedMap(
                    mergedTombstones,
                    SyncTombstoneStore.BUCKET_TASKS,
                )
                val activeTaskUnpinned = tombstoneStore.activeDeletedMap(
                    mergedTombstones,
                    SyncTombstoneStore.BUCKET_TASKS_UNPINNED,
                )
                val hasPinnedTombstoned = localTasks.any { it.id in activeTaskDeletions } ||
                    localPinnedTasks.any { it.id in activeTaskUnpinned }
                val localPinnedJson = encodeTasks(localPinnedTasks)
                val remoteTasksFile = remoteFiles[FILE_TASKS]
                val resolvedPinned = if (!hasPinnedTombstoned &&
                    isRemoteUnchanged(FILE_TASKS, remoteTasksFile) &&
                    remoteTasksFile?.md5Checksum?.equals(md5Hex(localPinnedJson), ignoreCase = true) == true
                ) {
                    updatedHashes[FILE_TASKS] = remoteTasksFile.md5Checksum!!
                    skippedFiles++
                    localPinnedTasks
                } else {
                    val remoteTasksText = remoteTasksFile?.let { readFileTextById(accessToken, it.id) }
                    val remotePinnedTasks = remoteTasksText?.let { decodeTasks(it) }.orEmpty()
                        .filter { it.isPinned || it.isHeaderPinned }
                        .filterNot { it.id in activeTaskDeletions || it.id in activeTaskUnpinned }
                    val filteredLocalPinned = localPinnedTasks
                        .filterNot { it.id in activeTaskDeletions || it.id in activeTaskUnpinned }
                    val rawMerged = mergeById(filteredLocalPinned, remotePinnedTasks) { local, remote ->
                        local.copy(isImported = local.isImported || remote.isImported)
                    }
                    var seenHeader = false
                    val resolved = rawMerged.map { task ->
                        if (task.isHeaderPinned) {
                            if (!seenHeader) {
                                seenHeader = true
                                task
                            } else {
                                task.copy(isHeaderPinned = false)
                            }
                        } else {
                            task
                        }
                    }
                    uploadIfNeeded(FILE_TASKS, remoteTasksFile, encodeTasks(resolved), remoteTasksText)
                    resolved
                }

                val hasImportedTombstoned = localImportedTasks.any { it.id in activeTaskDeletions }
                val localImportedJson = encodeTasks(localImportedTasks, importedMode = true)
                val remoteImportedFile = remoteFiles[FILE_IMPORTED_TASKS]
                val resolvedImported = if (!hasImportedTombstoned &&
                    isRemoteUnchanged(FILE_IMPORTED_TASKS, remoteImportedFile) &&
                    remoteImportedFile?.md5Checksum?.equals(md5Hex(localImportedJson), ignoreCase = true) == true
                ) {
                    updatedHashes[FILE_IMPORTED_TASKS] = remoteImportedFile.md5Checksum!!
                    skippedFiles++
                    localImportedTasks
                } else {
                    val remoteImportedText = remoteImportedFile?.let { readFileTextById(accessToken, it.id) }
                    val remoteImportedTasks = remoteImportedText?.let {
                        decodeTasks(it, importedMode = true)
                    }.orEmpty().filterNot { it.id in activeTaskDeletions }
                    val filteredLocalImported = localImportedTasks
                        .filterNot { it.id in activeTaskDeletions }
                    val mergedImported = mergeById(filteredLocalImported, remoteImportedTasks) { local, _ ->
                        local.copy(isImported = true)
                    }.map { it.copy(isImported = true) }
                    uploadIfNeeded(
                        FILE_IMPORTED_TASKS,
                        remoteImportedFile,
                        encodeTasks(mergedImported, importedMode = true),
                        remoteImportedText,
                    )
                    mergedImported
                }

                val mergedSyncedMap = linkedMapOf<String, TaskEntity>()
                resolvedPinned.forEach { mergedSyncedMap[it.id] = it }
                resolvedImported.forEach { imp ->
                    val existing = mergedSyncedMap[imp.id]
                    mergedSyncedMap[imp.id] = if (existing == null) {
                        val effectiveImp = if (imp.id in activeTaskUnpinned) {
                            imp.copy(isPinned = false, isHeaderPinned = false, isImported = true)
                        } else {
                            imp
                        }
                        effectiveImp
                    } else {
                        existing.copy(isImported = true)
                    }
                }
                val mergedSyncedList = mergedSyncedMap.values.toList()
                val syncedIds = mergedSyncedList.map { it.id }.toSet()
                val localOtherTasks = localTasks.filter {
                    !it.isPinned && !it.isHeaderPinned && !it.isImported &&
                        it.id !in activeTaskDeletions && it.id !in syncedIds
                }
                repository.replaceTasks(localOtherTasks + mergedSyncedList)
                mergedSyncedList
            } else {
                (localPinnedTasks + localImportedTasks).distinctBy { it.id }
            }

            // 3. Transactions (+ Credit Cards)
            val localTxs = repository.getTransactionsOnce()
            val mergedTxs: List<TransactionEntity> = if (SecureConfigStore.SYNC_KEY_TRANSACTIONS in enabledItems) {
                val activeTxDeletions = tombstoneStore.activeDeletedMap(
                    mergedTombstones,
                    SyncTombstoneStore.BUCKET_TRANSACTIONS,
                )
                val activeCardDeletions = tombstoneStore.activeDeletedMap(
                    mergedTombstones,
                    SyncTombstoneStore.BUCKET_CREDIT_CARDS,
                )
                val localCards = repository.getCreditCardsOnce()
                val hasLocalTombstoned = localTxs.any { it.id in activeTxDeletions } ||
                    localCards.any { it.id in activeCardDeletions }
                val localTxJson = encodeTransactionsPayload(localTxs, localCards)
                val remoteTxFile = remoteFiles[FILE_TRANSACTIONS]
                if (!hasLocalTombstoned &&
                    isRemoteUnchanged(FILE_TRANSACTIONS, remoteTxFile) &&
                    remoteTxFile?.md5Checksum?.equals(md5Hex(localTxJson), ignoreCase = true) == true
                ) {
                    updatedHashes[FILE_TRANSACTIONS] = remoteTxFile.md5Checksum!!
                    skippedFiles++
                    localTxs
                } else {
                    val remoteTxText = remoteTxFile?.let { readFileTextById(accessToken, it.id) }
                    val remoteTxPayload = remoteTxText?.let { decodeTransactionsPayload(it) }
                    val filteredLocalTxs = localTxs.filterNot { it.id in activeTxDeletions }
                    val filteredRemoteTxs = remoteTxPayload?.transactions.orEmpty().filterNot { it.id in activeTxDeletions }
                    val filteredLocalCards = localCards.filterNot { it.id in activeCardDeletions }
                    val filteredRemoteCards = remoteTxPayload?.creditCards.orEmpty().filterNot { it.id in activeCardDeletions }
                    val merged = mergeById(filteredLocalTxs, filteredRemoteTxs) { _, b -> b }
                    val mergedCards = mergeById(filteredLocalCards, filteredRemoteCards) { _, b -> b }
                    repository.replaceTransactionsAndCards(merged, mergedCards)
                    val mergedTxJson = encodeTransactionsPayload(merged, mergedCards)
                    uploadIfNeeded(FILE_TRANSACTIONS, remoteTxFile, mergedTxJson, remoteTxText)
                    merged
                }
            } else {
                localTxs
            }

            // 4. Passwords
            val localPasswords = repository.getPasswordsOnce()
            val mergedPasswords: List<PasswordEntity> = if (SecureConfigStore.SYNC_KEY_PASSWORDS in enabledItems) {
                val activePassDeletions = tombstoneStore.activeDeletedMap(
                    mergedTombstones,
                    SyncTombstoneStore.BUCKET_PASSWORDS,
                )
                val hasLocalTombstoned = localPasswords.any { it.id in activePassDeletions }
                val localPasswordsJson = encodePasswords(localPasswords)
                val remotePasswordsFile = remoteFiles[FILE_PASSWORDS]
                if (!hasLocalTombstoned &&
                    isRemoteUnchanged(FILE_PASSWORDS, remotePasswordsFile) &&
                    remotePasswordsFile?.md5Checksum?.equals(md5Hex(localPasswordsJson), ignoreCase = true) == true
                ) {
                    updatedHashes[FILE_PASSWORDS] = remotePasswordsFile.md5Checksum!!
                    skippedFiles++
                    localPasswords
                } else {
                    val remotePasswordsText = remotePasswordsFile?.let { readFileTextById(accessToken, it.id) }
                    val remotePasswords = remotePasswordsText?.let { decodePasswords(it) }.orEmpty()
                        .filterNot { it.id in activePassDeletions }
                    val filteredLocalPasswords = localPasswords.filterNot { it.id in activePassDeletions }
                    val merged = mergeById(filteredLocalPasswords, remotePasswords) { _, b -> b }
                    repository.replacePasswords(merged)
                    uploadIfNeeded(FILE_PASSWORDS, remotePasswordsFile, encodePasswords(merged), remotePasswordsText)
                    merged
                }
            } else {
                localPasswords
            }

            // 5. Exams (registrations, streams, results, subject marks, year configs)
            val localRegs = repository.getExamRegistrationsOnce()
            val localResults = repository.getExamResultsOnce()
            val mergedRegs: List<ExamRegistrationEntity>
            val mergedResults: List<ExamResultEntity>
            if (SecureConfigStore.SYNC_KEY_EXAMS in enabledItems) {
                val activeRegDeletions = tombstoneStore.activeDeletedMap(
                    mergedTombstones,
                    SyncTombstoneStore.BUCKET_EXAM_REGISTRATIONS,
                )
                val activeStreamDeletions = tombstoneStore.activeDeletedMap(
                    mergedTombstones,
                    SyncTombstoneStore.BUCKET_EXAM_STREAMS,
                )
                val activeResultDeletions = tombstoneStore.activeDeletedMap(
                    mergedTombstones,
                    SyncTombstoneStore.BUCKET_EXAM_RESULTS,
                )
                val activeMarkDeletions = tombstoneStore.activeDeletedMap(
                    mergedTombstones,
                    SyncTombstoneStore.BUCKET_EXAM_SUBJECT_MARKS,
                )
                val activeYearConfigDeletions = tombstoneStore.activeDeletedMap(
                    mergedTombstones,
                    SyncTombstoneStore.BUCKET_EXAM_YEAR_CONFIGS,
                )
                val localStreams = repository.getExamStreamsOnce()
                val localMarks = repository.getExamSubjectMarksOnce()
                val localYearConfigs = repository.getExamYearConfigsOnce()
                val hasLocalTombstoned =
                    localRegs.any { tombstoneStore.isDeleted(activeRegDeletions, it.id, it.updatedAt) } ||
                        localStreams.any { tombstoneStore.isDeleted(activeStreamDeletions, it.id, it.updatedAt) } ||
                        localResults.any { tombstoneStore.isDeleted(activeResultDeletions, it.id, it.updatedAt) } ||
                        localMarks.any { tombstoneStore.isDeleted(activeMarkDeletions, it.id, it.updatedAt) } ||
                        localYearConfigs.any { tombstoneStore.isDeleted(activeYearConfigDeletions, "year_${it.year}", it.updatedAt) }
                val localExamsJson = encodeExamsPayload(
                    ExamsSyncPayload(
                        registrations = localRegs,
                        streams = localStreams,
                        results = localResults,
                        subjectMarks = localMarks,
                        yearConfigs = localYearConfigs,
                    ),
                )
                val remoteExamsFile = remoteFiles[FILE_EXAMS]
                if (!hasLocalTombstoned &&
                    isRemoteUnchanged(FILE_EXAMS, remoteExamsFile) &&
                    remoteExamsFile?.md5Checksum?.equals(md5Hex(localExamsJson), ignoreCase = true) == true
                ) {
                    mergedRegs = localRegs
                    mergedResults = localResults
                    updatedHashes[FILE_EXAMS] = remoteExamsFile.md5Checksum!!
                    skippedFiles++
                } else {
                    val remoteExamsText = remoteExamsFile?.let { readFileTextById(accessToken, it.id) }
                    val remoteExams = remoteExamsText?.let { decodeExamsPayload(it) }
                    mergedRegs = mergeById(
                        localRegs.filterNot { tombstoneStore.isDeleted(activeRegDeletions, it.id, it.updatedAt) },
                        remoteExams?.registrations.orEmpty().filterNot { tombstoneStore.isDeleted(activeRegDeletions, it.id, it.updatedAt) },
                    ) { a, b ->
                        val chosen = if (b.updatedAt > a.updatedAt) b else a
                        if (chosen.receiptPath.isNullOrBlank() && !a.receiptPath.isNullOrBlank()) {
                            chosen.copy(receiptPath = a.receiptPath)
                        } else {
                            chosen
                        }
                    }
                    val mergedStreams = mergeById(
                        localStreams.filterNot { tombstoneStore.isDeleted(activeStreamDeletions, it.id, it.updatedAt) },
                        remoteExams?.streams.orEmpty().filterNot { tombstoneStore.isDeleted(activeStreamDeletions, it.id, it.updatedAt) },
                    ) { a, b ->
                        if (b.updatedAt > a.updatedAt) b else a
                    }
                    mergedResults = mergeById(
                        localResults.filterNot { tombstoneStore.isDeleted(activeResultDeletions, it.id, it.updatedAt) },
                        remoteExams?.results.orEmpty().filterNot { tombstoneStore.isDeleted(activeResultDeletions, it.id, it.updatedAt) },
                    ) { a, b ->
                        if (b.updatedAt > a.updatedAt) b else a
                    }
                    val validResultIds = mergedResults.map { it.id }.toSet()
                    val mergedMarks = mergeById(
                        localMarks.filterNot { tombstoneStore.isDeleted(activeMarkDeletions, it.id, it.updatedAt) },
                        remoteExams?.subjectMarks.orEmpty().filterNot { tombstoneStore.isDeleted(activeMarkDeletions, it.id, it.updatedAt) },
                    ) { a, b ->
                        if (b.updatedAt > a.updatedAt) b else a
                    }.filter { it.examResultId in validResultIds }
                    val mergedYearConfigs = mergeById(
                        localYearConfigs.filterNot { tombstoneStore.isDeleted(activeYearConfigDeletions, "year_${it.year}", it.updatedAt) },
                        remoteExams?.yearConfigs.orEmpty().filterNot { tombstoneStore.isDeleted(activeYearConfigDeletions, "year_${it.year}", it.updatedAt) },
                    ) { a, b ->
                        if (b.updatedAt > a.updatedAt) b else a
                    }
                    repository.replaceExamsData(mergedRegs, mergedStreams, mergedResults, mergedMarks, mergedYearConfigs)
                    val mergedExamsJson = encodeExamsPayload(
                        ExamsSyncPayload(
                            registrations = mergedRegs,
                            streams = mergedStreams,
                            results = mergedResults,
                            subjectMarks = mergedMarks,
                            yearConfigs = mergedYearConfigs,
                        ),
                    )
                    uploadIfNeeded(FILE_EXAMS, remoteExamsFile, mergedExamsJson, remoteExamsText)
                }
            } else {
                mergedRegs = localRegs
                mergedResults = localResults
            }

            // 6. Exam Section Updates Summaries (notifications remain device-local)
            val localSummaries = repository.getAcademicSummariesOnce()
            val mergedSummaries: List<AcademicSummaryEntity> =
                if (SecureConfigStore.SYNC_KEY_ACADEMIC_SUMMARIES in enabledItems) {
                    val activeAcademicDeletions = tombstoneStore.activeDeletedMap(
                        mergedTombstones,
                        SyncTombstoneStore.BUCKET_ACADEMIC_SUMMARIES,
                    )
                    val hasLocalTombstoned = localSummaries.any {
                        tombstoneStore.isDeleted(activeAcademicDeletions, it.id, it.createdAt)
                    }
                    val localSummariesJson = encodeAcademicSummaries(localSummaries)
                    val remoteSummariesFile = remoteFiles[FILE_ACADEMIC_SUMMARIES]
                    if (!hasLocalTombstoned &&
                        isRemoteUnchanged(FILE_ACADEMIC_SUMMARIES, remoteSummariesFile) &&
                        remoteSummariesFile?.md5Checksum?.equals(md5Hex(localSummariesJson), ignoreCase = true) == true
                    ) {
                        updatedHashes[FILE_ACADEMIC_SUMMARIES] = remoteSummariesFile.md5Checksum!!
                        skippedFiles++
                        localSummaries
                    } else {
                        val remoteSummariesText = remoteSummariesFile?.let { readFileTextById(accessToken, it.id) }
                        val remoteSummaries = remoteSummariesText?.let { decodeAcademicSummaries(it) }.orEmpty()
                            .filterNot { tombstoneStore.isDeleted(activeAcademicDeletions, it.id, it.createdAt) }
                        val filteredLocalSummaries = localSummaries
                            .filterNot { tombstoneStore.isDeleted(activeAcademicDeletions, it.id, it.createdAt) }
                        val merged = mergeById(filteredLocalSummaries, remoteSummaries) { a, b ->
                            when {
                                b.createdAt > a.createdAt -> b
                                a.createdAt > b.createdAt -> a
                                b.summaryText.length > a.summaryText.length -> b
                                else -> a
                            }
                        }
                        repository.replaceAcademicSummaries(merged)
                        uploadIfNeeded(
                            FILE_ACADEMIC_SUMMARIES,
                            remoteSummariesFile,
                            encodeAcademicSummaries(merged),
                            remoteSummariesText,
                        )
                        merged
                    }
                } else {
                    localSummaries
                }

            // 7. Email Tracking Summaries (raw emails remain device-local)
            val localEmailSummaries = repository.getEmailBatchSummariesOnce()
            val mergedEmailSummaries: List<EmailBatchSummaryEntity> =
                if (SecureConfigStore.SYNC_KEY_EMAIL_SUMMARIES in enabledItems) {
                    val activeEmailDeletions = tombstoneStore.activeDeletedMap(
                        mergedTombstones,
                        SyncTombstoneStore.BUCKET_EMAIL_SUMMARIES,
                    )
                    val hasLocalTombstoned = localEmailSummaries.any {
                        tombstoneStore.isDeleted(activeEmailDeletions, it.id, it.createdAt)
                    }
                    val localEmailSummariesJson = encodeEmailSummaries(localEmailSummaries)
                    val remoteEmailSummariesFile = remoteFiles[FILE_EMAIL_SUMMARIES]
                    if (!hasLocalTombstoned &&
                        isRemoteUnchanged(FILE_EMAIL_SUMMARIES, remoteEmailSummariesFile) &&
                        remoteEmailSummariesFile?.md5Checksum?.equals(md5Hex(localEmailSummariesJson), ignoreCase = true) == true
                    ) {
                        updatedHashes[FILE_EMAIL_SUMMARIES] = remoteEmailSummariesFile.md5Checksum!!
                        skippedFiles++
                        localEmailSummaries
                    } else {
                        val remoteEmailSummariesText = remoteEmailSummariesFile?.let { readFileTextById(accessToken, it.id) }
                        val remoteEmailSummaries = remoteEmailSummariesText?.let { decodeEmailSummaries(it) }.orEmpty()
                            .filterNot { tombstoneStore.isDeleted(activeEmailDeletions, it.id, it.createdAt) }
                        val filteredLocalEmailSummaries = localEmailSummaries
                            .filterNot { tombstoneStore.isDeleted(activeEmailDeletions, it.id, it.createdAt) }
                        val merged = mergeById(filteredLocalEmailSummaries, remoteEmailSummaries) { a, b ->
                            when {
                                b.createdAt > a.createdAt -> b
                                a.createdAt > b.createdAt -> a
                                b.summaryText.length > a.summaryText.length -> b
                                else -> a
                            }
                        }
                        repository.replaceEmailBatchSummaries(merged)
                        uploadIfNeeded(
                            FILE_EMAIL_SUMMARIES,
                            remoteEmailSummariesFile,
                            encodeEmailSummaries(merged),
                            remoteEmailSummariesText,
                        )
                        merged
                    }
                } else {
                    localEmailSummaries
                }

            // 8. GitHub Activity Summaries (raw commits remain device-local)
            val localGitHubSummaries = repository.getGitHubDailySummariesOnce()
            val mergedGitHubSummaries: List<GitHubDailySummaryEntity> =
                if (SecureConfigStore.SYNC_KEY_GITHUB_SUMMARIES in enabledItems) {
                    val activeGitHubDeletions = tombstoneStore.activeDeletedMap(
                        mergedTombstones,
                        SyncTombstoneStore.BUCKET_GITHUB_SUMMARIES,
                    )
                    val hasLocalTombstoned = localGitHubSummaries.any {
                        tombstoneStore.isDeleted(activeGitHubDeletions, it.id, it.createdAt)
                    }
                    val localGitHubSummariesJson = encodeGitHubSummaries(localGitHubSummaries)
                    val remoteGitHubSummariesFile = remoteFiles[FILE_GITHUB_SUMMARIES]
                    if (!hasLocalTombstoned &&
                        isRemoteUnchanged(FILE_GITHUB_SUMMARIES, remoteGitHubSummariesFile) &&
                        remoteGitHubSummariesFile?.md5Checksum?.equals(md5Hex(localGitHubSummariesJson), ignoreCase = true) == true
                    ) {
                        updatedHashes[FILE_GITHUB_SUMMARIES] = remoteGitHubSummariesFile.md5Checksum!!
                        skippedFiles++
                        localGitHubSummaries
                    } else {
                        val remoteGitHubText = remoteGitHubSummariesFile?.let { readFileTextById(accessToken, it.id) }
                        val remoteGitHubSummaries = remoteGitHubText?.let { decodeGitHubSummaries(it) }.orEmpty()
                            .filterNot { tombstoneStore.isDeleted(activeGitHubDeletions, it.id, it.createdAt) }
                        val filteredLocalGitHubSummaries = localGitHubSummaries
                            .filterNot { tombstoneStore.isDeleted(activeGitHubDeletions, it.id, it.createdAt) }
                        val merged = mergeById(filteredLocalGitHubSummaries, remoteGitHubSummaries) { a, b ->
                            when {
                                b.createdAt > a.createdAt -> b
                                a.createdAt > b.createdAt -> a
                                b.summaryText.length > a.summaryText.length -> b
                                else -> a
                            }
                        }
                        repository.replaceGitHubDailySummaries(merged)
                        uploadIfNeeded(
                            FILE_GITHUB_SUMMARIES,
                            remoteGitHubSummariesFile,
                            encodeGitHubSummaries(merged),
                            remoteGitHubText,
                        )
                        merged
                    }
                } else {
                    localGitHubSummaries
                }

            // 9. AI Chat Summaries (Gemini Chat messages + categories)
            val localGeminiChat = repository.getGeminiChatMessagesOnce()
            val mergedGeminiChat: List<GeminiChatMessageEntity> =
                if (SecureConfigStore.SYNC_KEY_GEMINI_CHAT in enabledItems) {
                    val activeChatMsgDeletions = tombstoneStore.activeDeletedMap(
                        mergedTombstones,
                        SyncTombstoneStore.BUCKET_GEMINI_CHAT_MESSAGES,
                    )
                    val activeChatCatDeletions = tombstoneStore.activeDeletedMap(
                        mergedTombstones,
                        SyncTombstoneStore.BUCKET_GEMINI_CHAT_CATEGORIES,
                    )
                    val localChatCategories = secureConfigStore.getChatCategories()
                    val hasLocalTombstoned = localGeminiChat.any {
                        tombstoneStore.isDeleted(activeChatMsgDeletions, it.id, it.createdAt)
                    } || localChatCategories.any { cat ->
                        !cat.equals(SecureConfigStore.DEFAULT_CHAT_CATEGORY, ignoreCase = true) &&
                            SyncTombstoneStore.normalizeCategoryKey(cat) in activeChatCatDeletions
                    }
                    val localChatJson = encodeGeminiChatPayload(localGeminiChat, localChatCategories)
                    val remoteChatFile = remoteFiles[FILE_GEMINI_CHAT_SUMMARIES]
                    if (!hasLocalTombstoned &&
                        isRemoteUnchanged(FILE_GEMINI_CHAT_SUMMARIES, remoteChatFile) &&
                        remoteChatFile?.md5Checksum?.equals(md5Hex(localChatJson), ignoreCase = true) == true
                    ) {
                        updatedHashes[FILE_GEMINI_CHAT_SUMMARIES] = remoteChatFile.md5Checksum!!
                        skippedFiles++
                        localGeminiChat
                    } else {
                        val remoteChatText = remoteChatFile?.let { readFileTextById(accessToken, it.id) }
                        val remoteChatPayload = remoteChatText?.let { decodeGeminiChatPayload(it) }
                        val filteredLocalChat = localGeminiChat.filterNot {
                            tombstoneStore.isDeleted(activeChatMsgDeletions, it.id, it.createdAt)
                        }
                        val filteredRemoteChat = remoteChatPayload?.messages.orEmpty().filterNot {
                            tombstoneStore.isDeleted(activeChatMsgDeletions, it.id, it.createdAt)
                        }
                        val mergedMsgs = mergeById(filteredLocalChat, filteredRemoteChat) { a, b ->
                            val chosen = when {
                                b.createdAt > a.createdAt -> b
                                a.createdAt > b.createdAt -> a
                                b.content.length > a.content.length -> b
                                else -> a
                            }
                            if (chosen.imagePath.isNullOrBlank() && !a.imagePath.isNullOrBlank()) {
                                chosen.copy(imagePath = a.imagePath)
                            } else {
                                chosen
                            }
                        }.sortedBy { it.createdAt }
                        val filteredLocalChatCats = localChatCategories.filter { cat ->
                            cat.equals(SecureConfigStore.DEFAULT_CHAT_CATEGORY, ignoreCase = true) ||
                                SyncTombstoneStore.normalizeCategoryKey(cat) !in activeChatCatDeletions
                        }
                        val filteredRemoteChatCats = remoteChatPayload?.categories.orEmpty().filter { cat ->
                            cat.equals(SecureConfigStore.DEFAULT_CHAT_CATEGORY, ignoreCase = true) ||
                                SyncTombstoneStore.normalizeCategoryKey(cat) !in activeChatCatDeletions
                        }
                        val mergedChatCategories = secureConfigStore.saveChatCategories(
                            filteredLocalChatCats + filteredRemoteChatCats,
                        )
                        repository.replaceGeminiChatMessages(mergedMsgs)
                        val mergedChatJson = encodeGeminiChatPayload(mergedMsgs, mergedChatCategories)
                        uploadIfNeeded(
                            FILE_GEMINI_CHAT_SUMMARIES,
                            remoteChatFile,
                            mergedChatJson,
                            remoteChatText,
                        )
                        mergedMsgs
                    }
                } else {
                    localGeminiChat
                }

            // 10. Daily App Usage History (per-device ID, sub-15m compressed)
            if (SecureConfigStore.SYNC_KEY_APP_USAGE in enabledItems) {
                runCatching { repository.recordUsageFromDevice() }
            }
            val localAppUsage = repository.getDailyAppUsageOnce()
            val mergedAppUsage: List<DailyAppUsageEntity> =
                if (SecureConfigStore.SYNC_KEY_APP_USAGE in enabledItems) {
                    val localAppUsageJson = encodeDailyAppUsage(localAppUsage)
                    val remoteAppUsageFile = remoteFiles[FILE_APP_USAGE]
                    if (isRemoteUnchanged(FILE_APP_USAGE, remoteAppUsageFile) &&
                        remoteAppUsageFile?.md5Checksum?.equals(md5Hex(localAppUsageJson), ignoreCase = true) == true
                    ) {
                        updatedHashes[FILE_APP_USAGE] = remoteAppUsageFile.md5Checksum!!
                        skippedFiles++
                        localAppUsage
                    } else {
                        val remoteAppUsageText = remoteAppUsageFile?.let { readFileTextById(accessToken, it.id) }
                        val remoteAppUsage = remoteAppUsageText?.let { decodeDailyAppUsage(it) }.orEmpty()
                        val merged = mergeDailyAppUsageRecords(localAppUsage, remoteAppUsage)
                        repository.replaceDailyAppUsage(merged)
                        uploadIfNeeded(
                            FILE_APP_USAGE,
                            remoteAppUsageFile,
                            encodeDailyAppUsage(merged),
                            remoteAppUsageText,
                        )
                        merged
                    }
                } else {
                    localAppUsage
                }

            // 11. Document Vault (folders + compressed files preserving folder hierarchy in Drive/Documents)
            val localDocFolders = repository.getDocumentFoldersOnce()
            val localDocs = repository.getVaultDocumentsOnce()
            val mergedDocs: List<VaultDocumentEntity> =
                if (SecureConfigStore.SYNC_KEY_DOCUMENTS in enabledItems) {
                    val activeFolderDeletions = tombstoneStore.activeDeletedMap(
                        mergedTombstones,
                        SyncTombstoneStore.BUCKET_DOCUMENT_FOLDERS,
                    )
                    val activeDocDeletions = tombstoneStore.activeDeletedMap(
                        mergedTombstones,
                        SyncTombstoneStore.BUCKET_VAULT_DOCUMENTS,
                    )
                    val hasLocalTombstoned = localDocFolders.any {
                        tombstoneStore.isDeleted(activeFolderDeletions, it.id, it.updatedAt)
                    } || localDocs.any {
                        tombstoneStore.isDeleted(activeDocDeletions, it.id, it.updatedAt)
                    }
                    val allLocalBinariesReady = localDocs.all {
                        it.driveFileId.isNotBlank() && java.io.File(it.localPath).exists()
                    }
                    val localDocsJson = encodeDocumentsPayload(localDocFolders, localDocs)
                    val remoteDocsManifestFile = remoteFiles[FILE_DOCUMENTS_MANIFEST]
                    if (!hasLocalTombstoned &&
                        allLocalBinariesReady &&
                        isRemoteUnchanged(FILE_DOCUMENTS_MANIFEST, remoteDocsManifestFile) &&
                        remoteDocsManifestFile?.md5Checksum?.equals(md5Hex(localDocsJson), ignoreCase = true) == true
                    ) {
                        updatedHashes[FILE_DOCUMENTS_MANIFEST] = remoteDocsManifestFile.md5Checksum!!
                        skippedFiles++
                        localDocs
                    } else {
                        val remoteDocsText = remoteDocsManifestFile?.let { readFileTextById(accessToken, it.id) }
                        val remoteDocsPayload = remoteDocsText?.let { decodeDocumentsPayload(it) }

                        val filteredLocalFolders = localDocFolders.filterNot {
                            tombstoneStore.isDeleted(activeFolderDeletions, it.id, it.updatedAt)
                        }
                        val filteredRemoteFolders = remoteDocsPayload?.folders.orEmpty().filterNot {
                            tombstoneStore.isDeleted(activeFolderDeletions, it.id, it.updatedAt)
                        }
                        val mergedFoldersRaw = mergeById(filteredLocalFolders, filteredRemoteFolders) { a, b ->
                            if (b.updatedAt > a.updatedAt) b else a
                        }
                        val validFolderIds = mergedFoldersRaw.map { it.id }.toSet()
                        val mergedFolders = mergedFoldersRaw.map { folder ->
                            if (folder.parentId != null && folder.parentId !in validFolderIds) {
                                folder.copy(parentId = null)
                            } else {
                                folder
                            }
                        }

                        val filteredLocalDocs = localDocs.filterNot {
                            tombstoneStore.isDeleted(activeDocDeletions, it.id, it.updatedAt)
                        }
                        val filteredRemoteDocs = remoteDocsPayload?.documents.orEmpty().filterNot {
                            tombstoneStore.isDeleted(activeDocDeletions, it.id, it.updatedAt)
                        }
                        val mergedDocsRaw = mergeById(filteredLocalDocs, filteredRemoteDocs) { a, b ->
                            val chosen = if (b.updatedAt > a.updatedAt) b else a
                            val resolvedLocalPath = when {
                                java.io.File(chosen.localPath).exists() -> chosen.localPath
                                java.io.File(a.localPath).exists() -> a.localPath
                                else -> chosen.localPath
                            }
                            val resolvedDriveId = chosen.driveFileId.ifBlank { a.driveFileId }
                            chosen.copy(localPath = resolvedLocalPath, driveFileId = resolvedDriveId)
                        }.map { doc ->
                            if (doc.folderId != null && doc.folderId !in validFolderIds) {
                                doc.copy(folderId = null)
                            } else {
                                doc
                            }
                        }

                        // Trash remotely deleted documents & folders that were explicitly deleted locally
                        val docsRootDriveId = ensureChildFolder(accessToken, folderId, DOCS_ROOT_FOLDER_NAME)
                        remoteDocsPayload?.documents.orEmpty()
                            .filter { tombstoneStore.isDeleted(activeDocDeletions, it.id, it.updatedAt) }
                            .forEach { deletedDoc ->
                                if (deletedDoc.driveFileId.isNotBlank()) {
                                    runCatching { trashDriveFile(accessToken, deletedDoc.driveFileId) }
                                }
                            }
                        val activeFolderPaths = buildFolderPathKeys(mergedFolders)
                        val remoteFoldersMap = remoteDocsPayload?.folders.orEmpty().associateBy { it.id }
                        remoteDocsPayload?.folders.orEmpty()
                            .filter { tombstoneStore.isDeleted(activeFolderDeletions, it.id, it.updatedAt) }
                            .sortedByDescending { folderDepth(it.id, remoteFoldersMap) }
                            .forEach { deletedFolder ->
                                val pathSegments = folderPathSegments(deletedFolder.id, remoteFoldersMap)
                                val pathKey = pathSegments.joinToString("/") { it.lowercase() }
                                if (pathKey !in activeFolderPaths) {
                                    findRemoteFolderByPath(accessToken, docsRootDriveId, pathSegments)?.let { driveDirId ->
                                        runCatching { trashDriveFile(accessToken, driveDirId) }
                                    }
                                }
                            }

                        val syncedDocs = syncDocumentsFolderTreeAndFiles(
                            accessToken = accessToken,
                            syncFolderId = folderId,
                            folders = mergedFolders,
                            documents = mergedDocsRaw,
                            downloadMissingFromRemote = true,
                        )
                        repository.replaceDocumentsData(mergedFolders, syncedDocs)
                        val mergedDocsJson = encodeDocumentsPayload(mergedFolders, syncedDocs)
                        uploadIfNeeded(
                            FILE_DOCUMENTS_MANIFEST,
                            remoteDocsManifestFile,
                            mergedDocsJson,
                            remoteDocsText,
                        )
                        syncedDocs
                    }
                } else {
                    localDocs
                }

            // 12. Diary Entries (separate per-day folders with .txt entry & compressed .jpg photos)
            val localDiaryEntries = diaryFileStore.loadEntries()
            val mergedDiaryEntries: List<DiaryEntryModel> =
                if (SecureConfigStore.SYNC_KEY_DIARY in enabledItems) {
                    val activeDiaryDeletions = tombstoneStore.activeDeletedMap(
                        mergedTombstones,
                        SyncTombstoneStore.BUCKET_DIARY_ENTRIES,
                    )
                    val filteredLocalDiary = localDiaryEntries.filterNot {
                        tombstoneStore.isDeleted(activeDiaryDeletions, it.id.toString(), it.updatedAt)
                    }
                    val remoteDiaryManifestFile = remoteFiles[FILE_DIARY_MANIFEST]
                    val remoteDiaryText = remoteDiaryManifestFile?.let { readFileTextById(accessToken, it.id) }
                    val remoteDiaryEntries = remoteDiaryText?.let { decodeDiaryManifest(it) }.orEmpty()
                        .filterNot {
                            tombstoneStore.isDeleted(activeDiaryDeletions, it.id.toString(), it.updatedAt)
                        }

                    val diaryRootId = ensureChildFolder(accessToken, folderId, DIARY_ROOT_FOLDER_NAME)
                    val remoteById = remoteDiaryEntries.associateBy { it.id }
                    val localById = filteredLocalDiary.associateBy { it.id }
                    val allIds = (localById.keys + remoteById.keys).distinct()
                    val resultEntries = mutableListOf<DiaryEntryModel>()

                    for (entryId in allIds) {
                        val local = localById[entryId]
                        val remote = remoteById[entryId]
                        val chosen = when {
                            local == null && remote != null -> {
                                val dayDirId = remote.driveFolderId.takeIf { it.isNotBlank() }
                                    ?: ensureChildFolder(accessToken, diaryRootId, remote.date.take(10))
                                val dayChildren = listChildItems(accessToken, dayDirId)
                                val downloadedImgs = linkedMapOf<String, ByteArray>()
                                remote.images.forEach { fname ->
                                    val fid = remote.driveImageFileIds[fname]
                                        ?: dayChildren.firstOrNull { it.name == fname }?.id
                                    if (!fid.isNullOrBlank()) {
                                        runCatching { downloadBinaryFile(accessToken, fid) }.getOrNull()?.let { bytes ->
                                            if (bytes.isNotEmpty()) downloadedImgs[fname] = bytes
                                        }
                                    }
                                }
                                diaryFileStore.upsertRestoredEntryFromDrive(remote, downloadedImgs)
                            }
                            local != null && remote == null -> {
                                syncSingleDiaryEntryInternal(accessToken, diaryRootId, local)
                            }
                            local != null && remote != null -> {
                                if (remote.updatedAt > local.updatedAt) {
                                    val dayDirId = remote.driveFolderId.takeIf { it.isNotBlank() }
                                        ?: ensureChildFolder(accessToken, diaryRootId, remote.date.take(10))
                                    val dayChildren = listChildItems(accessToken, dayDirId)
                                    val downloadedImgs = linkedMapOf<String, ByteArray>()
                                    remote.images.forEach { fname ->
                                        val fid = remote.driveImageFileIds[fname]
                                            ?: dayChildren.firstOrNull { it.name == fname }?.id
                                        if (!fid.isNullOrBlank()) {
                                            runCatching { downloadBinaryFile(accessToken, fid) }.getOrNull()?.let { bytes ->
                                                if (bytes.isNotEmpty()) downloadedImgs[fname] = bytes
                                            }
                                        }
                                    }
                                    diaryFileStore.upsertRestoredEntryFromDrive(remote, downloadedImgs)
                                } else {
                                    syncSingleDiaryEntryInternal(accessToken, diaryRootId, local)
                                }
                            }
                            else -> null
                        }
                        if (chosen != null) resultEntries.add(chosen)
                    }

                    val diaryManifestJson = encodeDiaryManifest(resultEntries)
                    uploadIfNeeded(
                        FILE_DIARY_MANIFEST,
                        remoteDiaryManifestFile,
                        diaryManifestJson,
                        remoteDiaryText,
                    )

                    // Sync planned places ("To Go") alongside diary
                    val localPlanned = diaryFileStore.loadPlannedPlaces()
                    val remotePlannedFile = remoteFiles[FILE_PLANNED_PLACES]
                    val remotePlannedText = remotePlannedFile?.let { readFileTextById(accessToken, it.id) }
                    val remotePlanned = remotePlannedText?.let { decodePlannedPlaces(it) }.orEmpty()
                    val mergedPlannedMap = linkedMapOf<String, PlannedPlace>()
                    localPlanned.forEach { mergedPlannedMap[it.id] = it }
                    remotePlanned.forEach { remotePlace ->
                        val existing = mergedPlannedMap[remotePlace.id]
                        if (existing == null || remotePlace.updatedAt > existing.updatedAt) {
                            mergedPlannedMap[remotePlace.id] = remotePlace
                        }
                    }
                    val mergedPlanned = mergedPlannedMap.values.sortedByDescending { it.updatedAt }
                    diaryFileStore.savePlannedPlaces(mergedPlanned)
                    val mergedPlannedJson = encodePlannedPlaces(mergedPlanned)
                    uploadIfNeeded(
                        FILE_PLANNED_PLACES,
                        remotePlannedFile,
                        mergedPlannedJson,
                        remotePlannedText,
                    )
                    resultEntries
                } else {
                    localDiaryEntries
                }

            if (mergedTombstones.deletions.isNotEmpty() ||
                mergedTombstones.revivals.isNotEmpty() ||
                remoteTombstonesFile != null
            ) {
                val tombstonesJson = json.encodeToString(mergedTombstones)
                val tombstonesMd5 = md5Hex(tombstonesJson)
                val remoteTombMd5 = remoteTombstonesFile?.md5Checksum
                val matchesRemoteTomb = remoteTombstonesFile != null && (
                    remoteTombMd5?.equals(tombstonesMd5, ignoreCase = true) == true ||
                        (remoteTombMd5.isNullOrBlank() && remoteTombstonesText == tombstonesJson)
                    )
                if (matchesRemoteTomb) {
                    updatedHashes[FILE_TOMBSTONES] = remoteTombMd5?.ifBlank { tombstonesMd5 } ?: tombstonesMd5
                } else {
                    val savedMd5 = upsertJsonFile(
                        accessToken,
                        folderId,
                        FILE_TOMBSTONES,
                        tombstonesJson,
                        remoteTombstonesFile?.id,
                    )
                    updatedHashes[FILE_TOMBSTONES] = savedMd5 ?: tombstonesMd5
                }
            }

            val now = System.currentTimeMillis()
            secureConfigStore.setDriveUploadedHashes(updatedHashes)
            secureConfigStore.setLastSyncedAt(now)

            DriveSyncSummary(
                email = email.ifBlank { secureConfigStore.getDriveEmail() },
                folderId = folderId,
                notesCount = mergedNotes.size,
                tasksCount = mergedSyncedTasks.size,
                transactionsCount = mergedTxs.size,
                passwordsCount = mergedPasswords.size,
                examsCount = mergedRegs.size + mergedResults.size,
                academicSummariesCount = mergedSummaries.size,
                emailSummariesCount = mergedEmailSummaries.size,
                gitHubSummariesCount = mergedGitHubSummaries.size,
                geminiChatCount = mergedGeminiChat.size,
                appUsageDaysCount = mergedAppUsage.map { it.dayIso }.distinct().size,
                documentsCount = mergedDocs.size,
                diaryEntriesCount = mergedDiaryEntries.size,
                uploadedFilesCount = uploadedFiles,
                skippedFilesCount = skippedFiles,
                syncedAt = now,
            )
        }
    }

    suspend fun uploadAll(accessToken: String): Result<DriveSyncSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val enabledItems = secureConfigStore.getEnabledDriveSyncItems()
            if (enabledItems.isEmpty()) {
                throw IllegalStateException("No items selected for Google Drive sync. Open Drive Sync Items in Settings to choose what to sync.")
            }

            val email = fetchUserEmail(accessToken).also {
                if (it.isNotBlank()) secureConfigStore.setDriveEmail(it)
            }
            val folderId = ensureSyncFolder(accessToken)
            val remoteFiles = listSyncFolderFiles(accessToken, folderId)
            val cachedHashes = secureConfigStore.getDriveUploadedHashes()
            val updatedHashes = cachedHashes.toMutableMap()
            var uploadedFiles = 0
            var skippedFiles = 0

            val notes = repository.getNotesOnce()
            val categories = repository.getCategoriesOnce().ifEmpty { RemainderrRepository.defaultNoteCategories }
            val allTasks = repository.getTasksOnce()
            val pinnedTasks = allTasks.filter { it.isPinned || it.isHeaderPinned }
            val importedTasks = allTasks.filter { it.isImported }
            val txs = repository.getTransactionsOnce()
            val cards = repository.getCreditCardsOnce()
            val passwords = repository.getPasswordsOnce()
            val regs = repository.getExamRegistrationsOnce()
            val streams = repository.getExamStreamsOnce()
            val results = repository.getExamResultsOnce()
            val marks = repository.getExamSubjectMarksOnce()
            val yearConfigs = repository.getExamYearConfigsOnce()
            val summaries = repository.getAcademicSummariesOnce()
            val emailSummaries = repository.getEmailBatchSummariesOnce()
            if (SecureConfigStore.SYNC_KEY_APP_USAGE in enabledItems) {
                runCatching { repository.recordUsageFromDevice() }
            }
            val gitHubSummaries = repository.getGitHubDailySummariesOnce()
            val geminiChatMessages = repository.getGeminiChatMessagesOnce()
            val geminiChatCategories = secureConfigStore.getChatCategories()
            val appUsageRecords = repository.getDailyAppUsageOnce()
            val rawDocFolders = repository.getDocumentFoldersOnce()
            val rawDocs = repository.getVaultDocumentsOnce()
            val uploadedDocs = if (SecureConfigStore.SYNC_KEY_DOCUMENTS in enabledItems) {
                val synced = syncDocumentsFolderTreeAndFiles(
                    accessToken = accessToken,
                    syncFolderId = folderId,
                    folders = rawDocFolders,
                    documents = rawDocs,
                    downloadMissingFromRemote = false,
                )
                repository.replaceDocumentsData(rawDocFolders, synced)
                synced
            } else {
                rawDocs
            }

            val rawDiaryEntries = diaryFileStore.loadEntries()
            val uploadedDiaryEntries = if (SecureConfigStore.SYNC_KEY_DIARY in enabledItems) {
                val diaryRootId = ensureChildFolder(accessToken, folderId, DIARY_ROOT_FOLDER_NAME)
                rawDiaryEntries.map { entry ->
                    syncSingleDiaryEntryInternal(accessToken, diaryRootId, entry)
                }
            } else {
                rawDiaryEntries
            }

            val payloads = buildList {
                if (SecureConfigStore.SYNC_KEY_NOTES in enabledItems) {
                    add(FILE_NOTES to encodeNotesPayload(notes, categories))
                }
                if (SecureConfigStore.SYNC_KEY_TASKS in enabledItems) {
                    add(FILE_TASKS to encodeTasks(pinnedTasks))
                    add(FILE_IMPORTED_TASKS to encodeTasks(importedTasks, importedMode = true))
                }
                if (SecureConfigStore.SYNC_KEY_TRANSACTIONS in enabledItems) {
                    add(FILE_TRANSACTIONS to encodeTransactionsPayload(txs, cards))
                }
                if (SecureConfigStore.SYNC_KEY_PASSWORDS in enabledItems) {
                    add(FILE_PASSWORDS to encodePasswords(passwords))
                }
                if (SecureConfigStore.SYNC_KEY_EXAMS in enabledItems) {
                    add(
                        FILE_EXAMS to encodeExamsPayload(
                            ExamsSyncPayload(
                                registrations = regs,
                                streams = streams,
                                results = results,
                                subjectMarks = marks,
                                yearConfigs = yearConfigs,
                            ),
                        ),
                    )
                }
                if (SecureConfigStore.SYNC_KEY_ACADEMIC_SUMMARIES in enabledItems) {
                    add(FILE_ACADEMIC_SUMMARIES to encodeAcademicSummaries(summaries))
                }
                if (SecureConfigStore.SYNC_KEY_EMAIL_SUMMARIES in enabledItems) {
                    add(FILE_EMAIL_SUMMARIES to encodeEmailSummaries(emailSummaries))
                }
                if (SecureConfigStore.SYNC_KEY_GITHUB_SUMMARIES in enabledItems) {
                    add(FILE_GITHUB_SUMMARIES to encodeGitHubSummaries(gitHubSummaries))
                }
                if (SecureConfigStore.SYNC_KEY_GEMINI_CHAT in enabledItems) {
                    add(
                        FILE_GEMINI_CHAT_SUMMARIES to encodeGeminiChatPayload(geminiChatMessages, geminiChatCategories),
                    )
                }
                if (SecureConfigStore.SYNC_KEY_APP_USAGE in enabledItems) {
                    add(FILE_APP_USAGE to encodeDailyAppUsage(appUsageRecords))
                }
                if (SecureConfigStore.SYNC_KEY_DOCUMENTS in enabledItems) {
                    add(
                        FILE_DOCUMENTS_MANIFEST to encodeDocumentsPayload(rawDocFolders, uploadedDocs),
                    )
                }
                if (SecureConfigStore.SYNC_KEY_DIARY in enabledItems) {
                    add(
                        FILE_DIARY_MANIFEST to encodeDiaryManifest(uploadedDiaryEntries),
                    )
                    val plannedPlaces = diaryFileStore.loadPlannedPlaces()
                    add(
                        FILE_PLANNED_PLACES to encodePlannedPlaces(plannedPlaces),
                    )
                }
            }

            for ((fileName, payload) in payloads) {
                val payloadMd5 = md5Hex(payload)
                val remoteFile = remoteFiles[fileName]
                val remoteMd5 = remoteFile?.md5Checksum
                val alreadyUploaded = remoteFile != null && (
                    remoteMd5?.equals(payloadMd5, ignoreCase = true) == true ||
                        (remoteMd5.isNullOrBlank() && cachedHashes[fileName] == payloadMd5)
                    )
                if (alreadyUploaded) {
                    updatedHashes[fileName] = remoteMd5?.ifBlank { payloadMd5 } ?: payloadMd5
                    skippedFiles++
                } else {
                    val savedMd5 = upsertJsonFile(accessToken, folderId, fileName, payload, remoteFile?.id)
                    updatedHashes[fileName] = savedMd5 ?: payloadMd5
                    uploadedFiles++
                }
            }

            val localTombstones = tombstoneStore.getSnapshot()
            val remoteTombstonesFile = remoteFiles[FILE_TOMBSTONES]
            if (localTombstones.deletions.isNotEmpty() ||
                localTombstones.revivals.isNotEmpty() ||
                remoteTombstonesFile != null
            ) {
                val tombstonesJson = json.encodeToString(localTombstones)
                val tombstonesMd5 = md5Hex(tombstonesJson)
                val remoteTombMd5 = remoteTombstonesFile?.md5Checksum
                val alreadyUploaded = remoteTombstonesFile != null && (
                    remoteTombMd5?.equals(tombstonesMd5, ignoreCase = true) == true ||
                        (remoteTombMd5.isNullOrBlank() && cachedHashes[FILE_TOMBSTONES] == tombstonesMd5)
                    )
                if (alreadyUploaded) {
                    updatedHashes[FILE_TOMBSTONES] = remoteTombMd5?.ifBlank { tombstonesMd5 } ?: tombstonesMd5
                } else {
                    val savedMd5 = upsertJsonFile(
                        accessToken,
                        folderId,
                        FILE_TOMBSTONES,
                        tombstonesJson,
                        remoteTombstonesFile?.id,
                    )
                    updatedHashes[FILE_TOMBSTONES] = savedMd5 ?: tombstonesMd5
                }
            }

            val now = System.currentTimeMillis()
            secureConfigStore.setDriveUploadedHashes(updatedHashes)
            secureConfigStore.setLastSyncedAt(now)

            DriveSyncSummary(
                email = email.ifBlank { secureConfigStore.getDriveEmail() },
                folderId = folderId,
                notesCount = notes.size,
                tasksCount = (pinnedTasks + importedTasks).distinctBy { it.id }.size,
                transactionsCount = txs.size,
                passwordsCount = passwords.size,
                examsCount = regs.size + results.size,
                academicSummariesCount = summaries.size,
                emailSummariesCount = emailSummaries.size,
                gitHubSummariesCount = gitHubSummaries.size,
                geminiChatCount = geminiChatMessages.size,
                appUsageDaysCount = appUsageRecords.map { it.dayIso }.distinct().size,
                documentsCount = uploadedDocs.size,
                diaryEntriesCount = uploadedDiaryEntries.size,
                uploadedFilesCount = uploadedFiles,
                skippedFilesCount = skippedFiles,
                syncedAt = now,
            )
        }
    }

    suspend fun restoreAll(accessToken: String): Result<DriveSyncSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val enabledItems = secureConfigStore.getEnabledDriveSyncItems()
            if (enabledItems.isEmpty()) {
                throw IllegalStateException("No items selected for Google Drive sync. Open Drive Sync Items in Settings to choose what to sync.")
            }

            val email = fetchUserEmail(accessToken).also {
                if (it.isNotBlank()) secureConfigStore.setDriveEmail(it)
            }
            val folderId = ensureSyncFolder(accessToken)
            val remoteFiles = listSyncFolderFiles(accessToken, folderId)
            val updatedHashes = secureConfigStore.getDriveUploadedHashes().toMutableMap()

            fun readRemoteIfEnabled(key: String, fileName: String): String? {
                if (key !in enabledItems) return null
                return remoteFiles[fileName]?.let { f ->
                    readFileTextById(accessToken, f.id).also { txt ->
                        updatedHashes[fileName] = f.md5Checksum?.takeIf { it.isNotBlank() } ?: md5Hex(txt)
                    }
                }
            }

            val notesText = readRemoteIfEnabled(SecureConfigStore.SYNC_KEY_NOTES, FILE_NOTES)
            val tasksText = readRemoteIfEnabled(SecureConfigStore.SYNC_KEY_TASKS, FILE_TASKS)
            val importedTasksText = readRemoteIfEnabled(SecureConfigStore.SYNC_KEY_TASKS, FILE_IMPORTED_TASKS)
            val txsText = readRemoteIfEnabled(SecureConfigStore.SYNC_KEY_TRANSACTIONS, FILE_TRANSACTIONS)
            val passwordsText = readRemoteIfEnabled(SecureConfigStore.SYNC_KEY_PASSWORDS, FILE_PASSWORDS)
            val examsText = readRemoteIfEnabled(SecureConfigStore.SYNC_KEY_EXAMS, FILE_EXAMS)
            val summariesText = readRemoteIfEnabled(SecureConfigStore.SYNC_KEY_ACADEMIC_SUMMARIES, FILE_ACADEMIC_SUMMARIES)
            val emailSummariesText = readRemoteIfEnabled(SecureConfigStore.SYNC_KEY_EMAIL_SUMMARIES, FILE_EMAIL_SUMMARIES)
            val gitHubSummariesText = readRemoteIfEnabled(SecureConfigStore.SYNC_KEY_GITHUB_SUMMARIES, FILE_GITHUB_SUMMARIES)
            val geminiChatText = readRemoteIfEnabled(SecureConfigStore.SYNC_KEY_GEMINI_CHAT, FILE_GEMINI_CHAT_SUMMARIES)
            val appUsageText = readRemoteIfEnabled(SecureConfigStore.SYNC_KEY_APP_USAGE, FILE_APP_USAGE)
            val documentsManifestText = readRemoteIfEnabled(SecureConfigStore.SYNC_KEY_DOCUMENTS, FILE_DOCUMENTS_MANIFEST)
            val diaryManifestText = readRemoteIfEnabled(SecureConfigStore.SYNC_KEY_DIARY, FILE_DIARY_MANIFEST)
            val plannedPlacesText = readRemoteIfEnabled(SecureConfigStore.SYNC_KEY_DIARY, FILE_PLANNED_PLACES)

            if (notesText == null && tasksText == null && importedTasksText == null && txsText == null &&
                passwordsText == null && examsText == null && summariesText == null &&
                emailSummariesText == null && gitHubSummariesText == null && geminiChatText == null &&
                appUsageText == null && documentsManifestText == null && diaryManifestText == null &&
                plannedPlacesText == null
            ) {
                throw IllegalStateException("No matching synced files found inside \"$SYNC_FOLDER_NAME\" on Google Drive.")
            }

            var notesCount = repository.getNotesOnce().size
            var tasksCount = repository.getTasksOnce().count { it.isPinned || it.isHeaderPinned || it.isImported }
            var txsCount = repository.getTransactionsOnce().size
            var passwordsCount = repository.getPasswordsOnce().size
            var examsCount = repository.getExamRegistrationsOnce().size + repository.getExamResultsOnce().size
            var summariesCount = repository.getAcademicSummariesOnce().size
            var emailSummariesCount = repository.getEmailBatchSummariesOnce().size
            var gitHubSummariesCount = repository.getGitHubDailySummariesOnce().size
            var geminiChatCount = repository.getGeminiChatMessagesOnce().size
            var appUsageDaysCount = repository.getDailyAppUsageOnce().map { it.dayIso }.distinct().size
            var documentsCount = repository.getVaultDocumentsOnce().size
            var diaryEntriesCount = diaryFileStore.loadEntries().size

            val restoredBucketIds = linkedMapOf<String, Collection<String>>()

            notesText?.let {
                val payload = decodeNotesPayload(it)
                repository.replaceNotesAndCategories(payload.notes, payload.categories)
                notesCount = payload.notes.size
                restoredBucketIds[SyncTombstoneStore.BUCKET_NOTES] = payload.notes.map { n -> n.id }
                restoredBucketIds[SyncTombstoneStore.BUCKET_NOTE_CATEGORIES] =
                    payload.categories.map { c -> SyncTombstoneStore.normalizeCategoryKey(c) }
            }
            if (tasksText != null || importedTasksText != null) {
                val remotePinned = tasksText?.let { txt ->
                    decodeTasks(txt).filter { t -> t.isPinned || t.isHeaderPinned }
                }.orEmpty()
                val remoteImported = importedTasksText?.let { txt ->
                    decodeTasks(txt, importedMode = true).map { t -> t.copy(isImported = true) }
                }.orEmpty()

                val syncedMap = linkedMapOf<String, TaskEntity>()
                remotePinned.forEach { syncedMap[it.id] = it }
                remoteImported.forEach { imp ->
                    val existing = syncedMap[imp.id]
                    syncedMap[imp.id] = if (existing == null) imp else existing.copy(isImported = true)
                }
                val syncedList = syncedMap.values.toList()
                val syncedIds = syncedList.map { it.id }.toSet()
                val localOther = repository.getTasksOnce().filter { t ->
                    !t.isPinned && !t.isHeaderPinned && !t.isImported && t.id !in syncedIds
                }
                repository.replaceTasks(localOther + syncedList)
                tasksCount = syncedList.size
                restoredBucketIds[SyncTombstoneStore.BUCKET_TASKS] = syncedIds
                val pinnedIds = syncedList.filter { it.isPinned || it.isHeaderPinned }.map { it.id }
                if (pinnedIds.isNotEmpty()) {
                    restoredBucketIds[SyncTombstoneStore.BUCKET_TASKS_UNPINNED] = pinnedIds
                }
            }
            txsText?.let {
                val payload = decodeTransactionsPayload(it)
                repository.replaceTransactionsAndCards(payload.transactions, payload.creditCards)
                txsCount = payload.transactions.size
                restoredBucketIds[SyncTombstoneStore.BUCKET_TRANSACTIONS] = payload.transactions.map { tx -> tx.id }
                restoredBucketIds[SyncTombstoneStore.BUCKET_CREDIT_CARDS] = payload.creditCards.map { c -> c.id }
            }
            passwordsText?.let {
                val passwords = decodePasswords(it)
                repository.replacePasswords(passwords)
                passwordsCount = passwords.size
                restoredBucketIds[SyncTombstoneStore.BUCKET_PASSWORDS] = passwords.map { p -> p.id }
            }
            examsText?.let {
                val payload = decodeExamsPayload(it)
                repository.replaceExamsData(
                    registrations = payload.registrations,
                    streams = payload.streams,
                    results = payload.results,
                    subjectMarks = payload.subjectMarks,
                    yearConfigs = payload.yearConfigs,
                )
                examsCount = payload.registrations.size + payload.results.size
                restoredBucketIds[SyncTombstoneStore.BUCKET_EXAM_REGISTRATIONS] = payload.registrations.map { r -> r.id }
                restoredBucketIds[SyncTombstoneStore.BUCKET_EXAM_STREAMS] = payload.streams.map { s -> s.id }
                restoredBucketIds[SyncTombstoneStore.BUCKET_EXAM_RESULTS] = payload.results.map { r -> r.id }
                restoredBucketIds[SyncTombstoneStore.BUCKET_EXAM_SUBJECT_MARKS] = payload.subjectMarks.map { m -> m.id }
                restoredBucketIds[SyncTombstoneStore.BUCKET_EXAM_YEAR_CONFIGS] = payload.yearConfigs.map { y -> "year_${y.year}" }
            }
            summariesText?.let {
                val summaries = decodeAcademicSummaries(it)
                repository.replaceAcademicSummaries(summaries)
                summariesCount = summaries.size
                restoredBucketIds[SyncTombstoneStore.BUCKET_ACADEMIC_SUMMARIES] = summaries.map { s -> s.id }
            }
            emailSummariesText?.let {
                val emailSummaries = decodeEmailSummaries(it)
                repository.replaceEmailBatchSummaries(emailSummaries)
                emailSummariesCount = emailSummaries.size
                restoredBucketIds[SyncTombstoneStore.BUCKET_EMAIL_SUMMARIES] = emailSummaries.map { s -> s.id }
            }
            gitHubSummariesText?.let {
                val gitHubSummaries = decodeGitHubSummaries(it)
                repository.replaceGitHubDailySummaries(gitHubSummaries)
                gitHubSummariesCount = gitHubSummaries.size
                restoredBucketIds[SyncTombstoneStore.BUCKET_GITHUB_SUMMARIES] = gitHubSummaries.map { s -> s.id }
            }
            geminiChatText?.let {
                val payload = decodeGeminiChatPayload(it)
                secureConfigStore.saveChatCategories(payload.categories)
                repository.replaceGeminiChatMessages(payload.messages.sortedBy { msg -> msg.createdAt })
                geminiChatCount = payload.messages.size
                restoredBucketIds[SyncTombstoneStore.BUCKET_GEMINI_CHAT_MESSAGES] = payload.messages.map { m -> m.id }
                restoredBucketIds[SyncTombstoneStore.BUCKET_GEMINI_CHAT_CATEGORIES] =
                    payload.categories.map { c -> SyncTombstoneStore.normalizeCategoryKey(c) }
            }
            appUsageText?.let {
                val usageRecords = decodeDailyAppUsage(it)
                repository.replaceDailyAppUsage(usageRecords)
                appUsageDaysCount = usageRecords.map { u -> u.dayIso }.distinct().size
            }
            documentsManifestText?.let {
                val payload = decodeDocumentsPayload(it)
                val restoredDocs = syncDocumentsFolderTreeAndFiles(
                    accessToken = accessToken,
                    syncFolderId = folderId,
                    folders = payload.folders,
                    documents = payload.documents,
                    downloadMissingFromRemote = true,
                )
                repository.replaceDocumentsData(payload.folders, restoredDocs)
                documentsCount = restoredDocs.size
                restoredBucketIds[SyncTombstoneStore.BUCKET_DOCUMENT_FOLDERS] = payload.folders.map { f -> f.id }
                restoredBucketIds[SyncTombstoneStore.BUCKET_VAULT_DOCUMENTS] = restoredDocs.map { d -> d.id }
            }
            diaryManifestText?.let {
                val remoteEntries = decodeDiaryManifest(it)
                val diaryRootId = ensureChildFolder(accessToken, folderId, DIARY_ROOT_FOLDER_NAME)
                val restoredDiaryIds = mutableListOf<String>()
                for (remote in remoteEntries) {
                    val dayDirId = remote.driveFolderId.takeIf { id -> id.isNotBlank() }
                        ?: ensureChildFolder(accessToken, diaryRootId, remote.date.take(10))
                    val dayChildren = listChildItems(accessToken, dayDirId)
                    val downloadedImgs = linkedMapOf<String, ByteArray>()
                    remote.images.forEach { fname ->
                        val fid = remote.driveImageFileIds[fname]
                            ?: dayChildren.firstOrNull { c -> c.name == fname }?.id
                        if (!fid.isNullOrBlank()) {
                            runCatching { downloadBinaryFile(accessToken, fid) }.getOrNull()?.let { bytes ->
                                if (bytes.isNotEmpty()) downloadedImgs[fname] = bytes
                            }
                        }
                    }
                    diaryFileStore.upsertRestoredEntryFromDrive(remote, downloadedImgs)
                    restoredDiaryIds.add(remote.id.toString())
                }
                diaryEntriesCount = restoredDiaryIds.size
                if (restoredDiaryIds.isNotEmpty()) {
                    restoredBucketIds[SyncTombstoneStore.BUCKET_DIARY_ENTRIES] = restoredDiaryIds
                }
            }
            plannedPlacesText?.let {
                val restoredPlanned = decodePlannedPlaces(it)
                diaryFileStore.savePlannedPlaces(restoredPlanned)
            }

            if (restoredBucketIds.isNotEmpty()) {
                tombstoneStore.markRestoredFromDrive(restoredBucketIds)
            }

            val now = System.currentTimeMillis()
            secureConfigStore.setDriveUploadedHashes(updatedHashes)
            secureConfigStore.setLastSyncedAt(now)

            DriveSyncSummary(
                email = email.ifBlank { secureConfigStore.getDriveEmail() },
                folderId = folderId,
                notesCount = notesCount,
                tasksCount = tasksCount,
                transactionsCount = txsCount,
                passwordsCount = passwordsCount,
                examsCount = examsCount,
                academicSummariesCount = summariesCount,
                emailSummariesCount = emailSummariesCount,
                gitHubSummariesCount = gitHubSummariesCount,
                geminiChatCount = geminiChatCount,
                appUsageDaysCount = appUsageDaysCount,
                documentsCount = documentsCount,
                diaryEntriesCount = diaryEntriesCount,
                syncedAt = now,
            )
        }
    }

    fun disconnect() {
        secureConfigStore.clearDriveSyncMetadata()
    }

    private fun encodeNotesPayload(notes: List<NoteEntity>, categories: List<String>): String {
        val compact = CompactNotesPayload(
            n = notes.map { note ->
                CompactNoteDto(
                    id = note.id,
                    t = note.title,
                    c = note.content,
                    ca = note.createdAt,
                    fav = note.isFavorite,
                    dn = note.isCompleted,
                    cat = note.category,
                )
            },
            cat = categories,
        )
        return json.encodeToString(compact)
    }

    private fun decodeNotesPayload(text: String): NotesSyncPayload {
        return runCatching {
            val elem = json.parseToJsonElement(text)
            when (elem) {
                is JsonObject -> {
                    if ("n" in elem || ("cat" in elem && "notes" !in elem)) {
                        val compact = json.decodeFromJsonElement<CompactNotesPayload>(elem)
                        NotesSyncPayload(
                            notes = compact.n.map { dto ->
                                NoteEntity(
                                    id = dto.id,
                                    title = dto.t,
                                    content = dto.c,
                                    createdAt = dto.ca,
                                    isFavorite = dto.fav,
                                    isCompleted = dto.dn,
                                    category = dto.cat,
                                )
                            },
                            categories = compact.cat.ifEmpty { RemainderrRepository.defaultNoteCategories },
                        )
                    } else {
                        json.decodeFromJsonElement<NotesSyncPayload>(elem)
                    }
                }
                is JsonArray -> {
                    val notes = json.decodeFromJsonElement<List<NoteEntity>>(elem)
                    NotesSyncPayload(notes = notes, categories = RemainderrRepository.defaultNoteCategories)
                }
                else -> NotesSyncPayload()
            }
        }.getOrDefault(NotesSyncPayload())
    }

    private fun encodeTasks(tasks: List<TaskEntity>, importedMode: Boolean = false): String {
        val compact = tasks.map { task ->
            CompactTaskDto(
                id = task.id,
                t = task.title,
                d = task.description,
                ok = task.completed,
                dt = task.date,
                st = task.startTime,
                et = task.endTime,
                p = task.isPinned,
                hp = task.isHeaderPinned,
                imp = if (importedMode) false else task.isImported,
                au = task.isAutoUpdating,
                aus = task.autoUpdateSeriesId,
            )
        }
        return json.encodeToString(compact)
    }

    private fun decodeTasks(text: String, importedMode: Boolean = false): List<TaskEntity> {
        return runCatching {
            val elem = json.parseToJsonElement(text)
            if (elem !is JsonArray || elem.isEmpty()) return@runCatching emptyList()
            val firstObj = elem.firstOrNull() as? JsonObject ?: return@runCatching emptyList()
            if ("t" in firstObj || "dt" in firstObj) {
                json.decodeFromJsonElement<List<CompactTaskDto>>(elem).map { dto ->
                    TaskEntity(
                        id = dto.id,
                        title = dto.t,
                        description = dto.d,
                        completed = dto.ok,
                        date = dto.dt,
                        startTime = dto.st,
                        endTime = dto.et,
                        createdDate = null,
                        isPinned = dto.p,
                        isHeaderPinned = dto.hp,
                        isImported = dto.imp || importedMode,
                        isAutoUpdating = dto.au,
                        autoUpdateSeriesId = dto.aus,
                    )
                }
            } else {
                json.decodeFromJsonElement<List<TaskEntity>>(elem).map { t ->
                    if (importedMode) t.copy(isImported = true) else t
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeTransactionsPayload(
        transactions: List<TransactionEntity>,
        creditCards: List<CreditCardEntity>,
    ): String {
        val compact = CompactTransactionsPayload(
            tx = transactions.map { tx ->
                CompactTransactionDto(id = tx.id, t = tx.title, a = tx.amount, c = tx.category, d = tx.date)
            },
            cc = creditCards.map { card ->
                CompactCreditCardDto(
                    id = card.id,
                    bn = card.bankName,
                    num = card.cardNumber,
                    exp = card.expiry,
                    tp = card.type,
                    h = card.cardHolder,
                    col = card.color,
                )
            },
        )
        return json.encodeToString(compact)
    }

    private fun decodeTransactionsPayload(text: String): TransactionsSyncPayload {
        return runCatching {
            val elem = json.parseToJsonElement(text)
            when (elem) {
                is JsonObject -> {
                    if ("tx" in elem || ("cc" in elem && "transactions" !in elem)) {
                        val compact = json.decodeFromJsonElement<CompactTransactionsPayload>(elem)
                        TransactionsSyncPayload(
                            transactions = compact.tx.map { dto ->
                                TransactionEntity(id = dto.id, title = dto.t, amount = dto.a, category = dto.c, date = dto.d)
                            },
                            creditCards = compact.cc.map { dto ->
                                CreditCardEntity(
                                    id = dto.id,
                                    bankName = dto.bn,
                                    cardNumber = dto.num,
                                    expiry = dto.exp,
                                    type = dto.tp,
                                    cardHolder = dto.h,
                                    color = dto.col,
                                )
                            },
                        )
                    } else {
                        json.decodeFromJsonElement<TransactionsSyncPayload>(elem)
                    }
                }
                is JsonArray -> {
                    val txs = json.decodeFromJsonElement<List<TransactionEntity>>(elem)
                    TransactionsSyncPayload(transactions = txs, creditCards = emptyList())
                }
                else -> TransactionsSyncPayload()
            }
        }.getOrDefault(TransactionsSyncPayload())
    }

    private fun encodePasswords(passwords: List<PasswordEntity>): String {
        return json.encodeToString(
            passwords.map { CompactPasswordDto(id = it.id, s = it.site, u = it.username, p = it.password) },
        )
    }

    private fun decodePasswords(text: String): List<PasswordEntity> {
        return runCatching {
            val elem = json.parseToJsonElement(text)
            if (elem !is JsonArray || elem.isEmpty()) return@runCatching emptyList()
            val firstObj = elem.firstOrNull() as? JsonObject ?: return@runCatching emptyList()
            if ("s" in firstObj && "site" !in firstObj) {
                json.decodeFromJsonElement<List<CompactPasswordDto>>(elem).map {
                    PasswordEntity(id = it.id, site = it.s, username = it.u, password = it.p)
                }
            } else {
                json.decodeFromJsonElement<List<PasswordEntity>>(elem)
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeExamsPayload(payload: ExamsSyncPayload): String {
        val compact = CompactExamsPayload(
            r = payload.registrations.map {
                CompactExamRegDto(
                    id = it.id,
                    s = it.stream,
                    n = it.examName,
                    d = it.examDate,
                    reg = it.isRegistered,
                    dn = it.isCompleted,
                    u = it.updatedAt,
                )
            },
            s = payload.streams.map {
                CompactExamStreamDto(id = it.id, n = it.name, o = it.sortOrder, u = it.updatedAt)
            },
            res = payload.results.map {
                CompactExamResultDto(
                    id = it.id,
                    sid = it.streamId,
                    n = it.examName,
                    trm = it.term,
                    y = it.year,
                    f = it.totalOutOfFinal,
                    tt = it.totalOutOfThisTerm,
                    u = it.updatedAt,
                )
            },
            m = payload.subjectMarks.map {
                CompactExamMarkDto(
                    id = it.id,
                    rid = it.examResultId,
                    n = it.name,
                    m = it.marksObtained,
                    tt = it.outOfThisTerm,
                    f = it.outOfFinal,
                    o = it.sortOrder,
                    u = it.updatedAt,
                )
            },
            yc = payload.yearConfigs.map {
                CompactExamYearDto(y = it.year, tot = it.totalExams, u = it.updatedAt)
            },
        )
        return json.encodeToString(compact)
    }

    private fun decodeExamsPayload(text: String): ExamsSyncPayload {
        return runCatching {
            val elem = json.parseToJsonElement(text)
            if (elem !is JsonObject) return@runCatching ExamsSyncPayload()
            val isLegacy = "registrations" in elem || "streams" in elem || "results" in elem || "subjectMarks" in elem
            if (!isLegacy && ("r" in elem || "s" in elem || "res" in elem || "m" in elem || "yc" in elem)) {
                val c = json.decodeFromJsonElement<CompactExamsPayload>(elem)
                ExamsSyncPayload(
                    registrations = c.r.map {
                        ExamRegistrationEntity(
                            id = it.id,
                            stream = it.s,
                            examName = it.n,
                            examDate = it.d,
                            isRegistered = it.reg,
                            isCompleted = it.dn,
                            receiptPath = null,
                            updatedAt = it.u,
                        )
                    },
                    streams = c.s.map {
                        ExamStreamEntity(id = it.id, name = it.n, sortOrder = it.o, updatedAt = it.u)
                    },
                    results = c.res.map {
                        ExamResultEntity(
                            id = it.id,
                            streamId = it.sid,
                            examName = it.n,
                            term = it.trm,
                            year = it.y,
                            totalOutOfFinal = it.f,
                            totalOutOfThisTerm = it.tt,
                            updatedAt = it.u,
                        )
                    },
                    subjectMarks = c.m.map {
                        ExamSubjectMarkEntity(
                            id = it.id,
                            examResultId = it.rid,
                            name = it.n,
                            marksObtained = it.m,
                            outOfThisTerm = it.tt,
                            outOfFinal = it.f,
                            sortOrder = it.o,
                            updatedAt = it.u,
                        )
                    },
                    yearConfigs = c.yc.map {
                        ExamYearConfigEntity(year = it.y, totalExams = it.tot, updatedAt = it.u)
                    },
                )
            } else {
                json.decodeFromJsonElement<ExamsSyncPayload>(elem)
            }
        }.getOrDefault(ExamsSyncPayload())
    }

    private fun encodeAcademicSummaries(items: List<AcademicSummaryEntity>): String {
        return json.encodeToString(
            items.map {
                CompactAcademicSummaryDto(
                    id = it.id,
                    ws = it.windowStartMillis,
                    we = it.windowEndMillis,
                    g = it.groupSummary,
                    cnt = it.messageCount,
                    txt = it.summaryText,
                    man = it.isManual,
                    c = it.createdAt,
                )
            },
        )
    }

    private fun decodeAcademicSummaries(text: String): List<AcademicSummaryEntity> {
        return runCatching {
            val elem = json.parseToJsonElement(text)
            if (elem !is JsonArray || elem.isEmpty()) return@runCatching emptyList()
            val firstObj = elem.firstOrNull() as? JsonObject ?: return@runCatching emptyList()
            if ("txt" in firstObj) {
                json.decodeFromJsonElement<List<CompactAcademicSummaryDto>>(elem).map {
                    AcademicSummaryEntity(
                        id = it.id,
                        windowStartMillis = it.ws,
                        windowEndMillis = it.we,
                        groupSummary = it.g,
                        messageCount = it.cnt,
                        summaryText = it.txt,
                        isManual = it.man,
                        createdAt = it.c,
                    )
                }
            } else {
                json.decodeFromJsonElement<List<AcademicSummaryEntity>>(elem)
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeEmailSummaries(items: List<EmailBatchSummaryEntity>): String {
        return json.encodeToString(
            items.map {
                CompactEmailSummaryDto(
                    id = it.id,
                    bs = it.batchStartMillis,
                    be = it.batchEndMillis,
                    lbl = it.trackedEmailsLabel,
                    cnt = it.emailCount,
                    txt = it.summaryText,
                    c = it.createdAt,
                )
            },
        )
    }

    private fun decodeEmailSummaries(text: String): List<EmailBatchSummaryEntity> {
        return runCatching {
            val elem = json.parseToJsonElement(text)
            if (elem !is JsonArray || elem.isEmpty()) return@runCatching emptyList()
            val firstObj = elem.firstOrNull() as? JsonObject ?: return@runCatching emptyList()
            if ("txt" in firstObj) {
                json.decodeFromJsonElement<List<CompactEmailSummaryDto>>(elem).map {
                    EmailBatchSummaryEntity(
                        id = it.id,
                        batchStartMillis = it.bs,
                        batchEndMillis = it.be,
                        trackedEmailsLabel = it.lbl,
                        emailCount = it.cnt,
                        summaryText = it.txt,
                        modelId = "",
                        createdAt = it.c,
                    )
                }
            } else {
                json.decodeFromJsonElement<List<EmailBatchSummaryEntity>>(elem)
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeGitHubSummaries(items: List<GitHubDailySummaryEntity>): String {
        return json.encodeToString(
            items.map {
                CompactGitHubSummaryDto(
                    id = it.id,
                    d = it.dayIso,
                    cnt = it.commitCount,
                    r = it.repoSummary,
                    txt = it.summaryText,
                    c = it.createdAt,
                )
            },
        )
    }

    private fun decodeGitHubSummaries(text: String): List<GitHubDailySummaryEntity> {
        return runCatching {
            val elem = json.parseToJsonElement(text)
            if (elem !is JsonArray || elem.isEmpty()) return@runCatching emptyList()
            val firstObj = elem.firstOrNull() as? JsonObject ?: return@runCatching emptyList()
            if ("txt" in firstObj) {
                json.decodeFromJsonElement<List<CompactGitHubSummaryDto>>(elem).map {
                    GitHubDailySummaryEntity(
                        id = it.id,
                        dayIso = it.d,
                        commitCount = it.cnt,
                        repoSummary = it.r,
                        summaryText = it.txt,
                        modelId = "",
                        createdAt = it.c,
                    )
                }
            } else {
                json.decodeFromJsonElement<List<GitHubDailySummaryEntity>>(elem)
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeGeminiChatPayload(
        messages: List<GeminiChatMessageEntity>,
        categories: List<String>,
    ): String {
        val compact = CompactGeminiChatPayload(
            m = messages.map {
                CompactGeminiChatMsgDto(
                    id = it.id,
                    d = it.dayIso,
                    r = it.role,
                    txt = it.content,
                    cat = it.category,
                    c = it.createdAt,
                )
            },
            cat = categories,
        )
        return json.encodeToString(compact)
    }

    private fun decodeGeminiChatPayload(text: String): GeminiChatSyncPayload {
        return runCatching {
            val elem = json.parseToJsonElement(text)
            when (elem) {
                is JsonObject -> {
                    if ("m" in elem || ("cat" in elem && "messages" !in elem)) {
                        val compact = json.decodeFromJsonElement<CompactGeminiChatPayload>(elem)
                        GeminiChatSyncPayload(
                            messages = compact.m.map { dto ->
                                GeminiChatMessageEntity(
                                    id = dto.id,
                                    dayIso = dto.d,
                                    role = dto.r,
                                    content = dto.txt,
                                    modelId = "",
                                    imagePath = null,
                                    category = dto.cat,
                                    createdAt = dto.c,
                                )
                            },
                            categories = compact.cat,
                        )
                    } else {
                        json.decodeFromJsonElement<GeminiChatSyncPayload>(elem)
                    }
                }
                is JsonArray -> {
                    val msgs = json.decodeFromJsonElement<List<GeminiChatMessageEntity>>(elem)
                    GeminiChatSyncPayload(messages = msgs, categories = emptyList())
                }
                else -> GeminiChatSyncPayload()
            }
        }.getOrDefault(GeminiChatSyncPayload())
    }

    private fun encodeDailyAppUsage(records: List<DailyAppUsageEntity>): String {
        val currentDevId = secureConfigStore.getOrCreateDeviceId()
        val currentDevName = secureConfigStore.getDeviceName()
        val devsMap = linkedMapOf<String, String>()
        val daysList = mutableListOf<CompactUsageDayDto>()

        val grouped = records
            .filter { it.durationMillis > 0L }
            .groupBy { entity ->
                val devId = entity.deviceId.ifBlank { currentDevId }
                entity.dayIso to devId
            }

        grouped.entries
            .sortedWith(compareByDescending<Map.Entry<Pair<String, String>, List<DailyAppUsageEntity>>> { it.key.first }.thenBy { it.key.second })
            .forEach { (key, rows) ->
                val (dayIso, devId) = key
                val devName = rows.firstNotNullOfOrNull { it.deviceName.takeIf { n -> n.isNotBlank() } }
                    ?: if (devId == currentDevId) currentDevName else "Device ${devId.take(6)}"
                devsMap[devId] = devName

                val compressed = AppUsageStatsHelper.compressUnder15mItems(
                    rows.map { r ->
                        AppUsageItem(
                            packageName = r.packageName,
                            appName = r.appName,
                            durationMillis = r.durationMillis,
                            colorInt = r.colorInt,
                            sessionCount = r.sessionCount,
                        )
                    },
                )
                val majorApps = compressed
                    .filter { it.packageName != AppUsageStatsHelper.COMPACT_UNDER_15M_PACKAGE }
                    .map { app ->
                        CompactUsageAppDto(
                            p = app.packageName,
                            n = app.appName,
                            ms = app.durationMillis,
                            s = app.sessionCount,
                        )
                    }
                val sub15m = compressed
                    .firstOrNull { it.packageName == AppUsageStatsHelper.COMPACT_UNDER_15M_PACKAGE }
                    ?.let { sub ->
                        CompactSub15mDto(
                            n = sub.appName,
                            ms = sub.durationMillis,
                            s = sub.sessionCount,
                        )
                    }

                if (majorApps.isNotEmpty() || sub15m != null) {
                    daysList.add(
                        CompactUsageDayDto(
                            d = dayIso,
                            dev = devId,
                            u = rows.maxOfOrNull { it.updatedAt } ?: System.currentTimeMillis(),
                            a = majorApps,
                            sub = sub15m,
                        ),
                    )
                }
            }

        return json.encodeToString(CompactAppUsagePayload(devs = devsMap, days = daysList))
    }

    private fun decodeDailyAppUsage(text: String): List<DailyAppUsageEntity> {
        val currentDevId = secureConfigStore.getOrCreateDeviceId()
        val currentDevName = secureConfigStore.getDeviceName()

        return runCatching {
            val elem = json.parseToJsonElement(text)
            when (elem) {
                is JsonObject -> {
                    val compact = json.decodeFromJsonElement<CompactAppUsagePayload>(elem)
                    val out = mutableListOf<DailyAppUsageEntity>()
                    compact.days.forEach { day ->
                        val devId = day.dev.ifBlank { currentDevId }
                        val devName = compact.devs[devId].orEmpty().ifBlank {
                            if (devId == currentDevId) currentDevName else "Device ${devId.take(6)}"
                        }
                        val rawItems = day.a.mapIndexed { idx, app ->
                            AppUsageItem(
                                packageName = app.p,
                                appName = app.n,
                                durationMillis = app.ms,
                                colorInt = AppUsageStatsHelper.colorForIndex(idx),
                                sessionCount = app.s,
                            )
                        } + listOfNotNull(
                            day.sub?.let { sub ->
                                AppUsageItem(
                                    packageName = AppUsageStatsHelper.COMPACT_UNDER_15M_PACKAGE,
                                    appName = sub.n,
                                    durationMillis = sub.ms,
                                    colorInt = AppUsageStatsHelper.OTHER_SLICE_COLOR,
                                    sessionCount = sub.s,
                                )
                            },
                        )
                        AppUsageStatsHelper.compressUnder15mItems(rawItems).forEach { item ->
                            out.add(
                                DailyAppUsageEntity(
                                    id = "${day.d}|$devId|${item.packageName}",
                                    dayIso = day.d,
                                    packageName = item.packageName,
                                    appName = item.appName,
                                    durationMillis = item.durationMillis,
                                    sessionCount = item.sessionCount,
                                    colorInt = item.colorInt,
                                    updatedAt = day.u,
                                    deviceId = devId,
                                    deviceName = devName,
                                ),
                            )
                        }
                    }
                    out
                }
                is JsonArray -> {
                    val legacy = json.decodeFromJsonElement<List<DailyAppUsageEntity>>(elem)
                    legacy.groupBy { r ->
                        r.dayIso to r.deviceId.ifBlank { currentDevId }
                    }.flatMap { (key, rows) ->
                        val (dayIso, devId) = key
                        val devName = rows.firstNotNullOfOrNull { it.deviceName.takeIf { n -> n.isNotBlank() } }
                            ?: if (devId == currentDevId) currentDevName else "Device ${devId.take(6)}"
                        val updatedAt = rows.maxOfOrNull { it.updatedAt } ?: System.currentTimeMillis()
                        val compressed = AppUsageStatsHelper.compressUnder15mItems(
                            rows.map { r ->
                                AppUsageItem(
                                    packageName = r.packageName,
                                    appName = r.appName,
                                    durationMillis = r.durationMillis,
                                    colorInt = r.colorInt,
                                    sessionCount = r.sessionCount,
                                )
                            },
                        )
                        compressed.map { item ->
                            DailyAppUsageEntity(
                                id = "$dayIso|$devId|${item.packageName}",
                                dayIso = dayIso,
                                packageName = item.packageName,
                                appName = item.appName,
                                durationMillis = item.durationMillis,
                                sessionCount = item.sessionCount,
                                colorInt = item.colorInt,
                                updatedAt = updatedAt,
                                deviceId = devId,
                                deviceName = devName,
                            )
                        }
                    }
                }
                else -> emptyList()
            }
        }.getOrDefault(emptyList())
    }

    private fun mergeDailyAppUsageRecords(
        local: List<DailyAppUsageEntity>,
        remote: List<DailyAppUsageEntity>,
    ): List<DailyAppUsageEntity> {
        val currentDevId = secureConfigStore.getOrCreateDeviceId()
        val currentDevName = secureConfigStore.getDeviceName()

        fun normalizeGroupKey(r: DailyAppUsageEntity): Pair<String, String> =
            r.dayIso to r.deviceId.ifBlank { currentDevId }

        val localByDayDev = local.filter { it.durationMillis > 0L }.groupBy(::normalizeGroupKey)
        val remoteByDayDev = remote.filter { it.durationMillis > 0L }.groupBy(::normalizeGroupKey)
        val allKeys = (localByDayDev.keys + remoteByDayDev.keys).toSet()

        val result = mutableListOf<DailyAppUsageEntity>()
        allKeys.forEach { key ->
            val (dayIso, devId) = key
            val lRows = localByDayDev[key].orEmpty()
            val rRows = remoteByDayDev[key].orEmpty()
            val mergedRaw = mergeById(
                lRows.map { it.copy(id = "$dayIso|$devId|${it.packageName}", deviceId = devId) },
                rRows.map { it.copy(id = "$dayIso|$devId|${it.packageName}", deviceId = devId) },
            ) { a, b ->
                when {
                    a.packageName == AppUsageStatsHelper.COMPACT_UNDER_15M_PACKAGE -> {
                        val picked = if (b.updatedAt > a.updatedAt) b else a
                        val combinedNames = listOf(a.appName, b.appName)
                            .flatMap { it.split(",") }
                            .map { it.trim() }
                            .filter { it.isNotEmpty() }
                            .distinctBy { it.lowercase() }
                            .joinToString(", ")
                        picked.copy(
                            appName = combinedNames.ifBlank { picked.appName },
                            durationMillis = maxOf(a.durationMillis, b.durationMillis),
                            sessionCount = maxOf(a.sessionCount, b.sessionCount),
                        )
                    }
                    b.durationMillis > a.durationMillis -> b
                    a.durationMillis > b.durationMillis -> a
                    b.updatedAt > a.updatedAt -> b
                    else -> a
                }
            }
            val devName = mergedRaw.firstNotNullOfOrNull { it.deviceName.takeIf { n -> n.isNotBlank() } }
                ?: if (devId == currentDevId) currentDevName else "Device ${devId.take(6)}"
            val maxUpdatedAt = mergedRaw.maxOfOrNull { it.updatedAt } ?: System.currentTimeMillis()
            val compressed = AppUsageStatsHelper.compressUnder15mItems(
                mergedRaw.map { r ->
                    AppUsageItem(
                        packageName = r.packageName,
                        appName = r.appName,
                        durationMillis = r.durationMillis,
                        colorInt = r.colorInt,
                        sessionCount = r.sessionCount,
                    )
                },
            )
            compressed.forEach { item ->
                result.add(
                    DailyAppUsageEntity(
                        id = "$dayIso|$devId|${item.packageName}",
                        dayIso = dayIso,
                        packageName = item.packageName,
                        appName = item.appName,
                        durationMillis = item.durationMillis,
                        sessionCount = item.sessionCount,
                        colorInt = item.colorInt,
                        updatedAt = maxUpdatedAt,
                        deviceId = devId,
                        deviceName = devName,
                    ),
                )
            }
        }
        return result.sortedWith(
            compareByDescending<DailyAppUsageEntity> { it.dayIso }
                .thenBy { it.deviceId }
                .thenByDescending { it.durationMillis },
        )
    }

    private fun encodeDocumentsPayload(
        folders: List<DocumentFolderEntity>,
        documents: List<VaultDocumentEntity>,
    ): String {
        val compact = CompactDocumentsPayload(
            f = folders.map {
                CompactDocFolderDto(id = it.id, n = it.name, pid = it.parentId, c = it.createdAt, u = it.updatedAt)
            },
            d = documents.map {
                CompactVaultDocDto(
                    id = it.id,
                    fid = it.folderId,
                    t = it.title,
                    fn = it.fileName,
                    mt = it.mimeType,
                    os = it.originalSizeBytes,
                    cs = it.compressedSizeBytes,
                    pg = it.pageCount,
                    md5 = it.fileMd5,
                    did = it.driveFileId,
                    c = it.createdAt,
                    u = it.updatedAt,
                )
            },
        )
        return json.encodeToString(compact)
    }

    private fun decodeDocumentsPayload(text: String): DocumentsSyncPayload {
        return runCatching {
            val elem = json.parseToJsonElement(text)
            if (elem !is JsonObject) return@runCatching DocumentsSyncPayload()
            val isLegacy = "folders" in elem || "documents" in elem
            if (!isLegacy && ("f" in elem || "d" in elem)) {
                val compact = json.decodeFromJsonElement<CompactDocumentsPayload>(elem)
                DocumentsSyncPayload(
                    folders = compact.f.map {
                        DocumentFolderEntity(id = it.id, name = it.n, parentId = it.pid, createdAt = it.c, updatedAt = it.u)
                    },
                    documents = compact.d.map {
                        VaultDocumentEntity(
                            id = it.id,
                            folderId = it.fid,
                            title = it.t,
                            fileName = it.fn,
                            mimeType = it.mt,
                            localPath = "",
                            originalSizeBytes = it.os,
                            compressedSizeBytes = it.cs,
                            pageCount = it.pg,
                            fileMd5 = it.md5,
                            driveFileId = it.did,
                            createdAt = it.c,
                            updatedAt = it.u,
                        )
                    },
                )
            } else {
                json.decodeFromJsonElement<DocumentsSyncPayload>(elem)
            }
        }.getOrDefault(DocumentsSyncPayload())
    }

    private fun decodeTombstonesPayload(text: String): SyncTombstonesPayload {
        return runCatching { json.decodeFromString<SyncTombstonesPayload>(text) }
            .getOrDefault(SyncTombstonesPayload())
    }

    private fun parseIsoEpochMillis(iso: String): Long {
        return runCatching { Instant.parse(iso).toEpochMilli() }.getOrDefault(0L)
    }

    private fun <T : Any> mergeById(
        local: List<T>,
        remote: List<T>,
        resolveConflict: (T, T) -> T,
    ): List<T> {
        val map = linkedMapOf<String, T>()
        local.forEach { map[itemIdOf(it)] = it }
        remote.forEach { r ->
            val key = itemIdOf(r)
            val existing = map[key]
            map[key] = if (existing == null) r else resolveConflict(existing, r)
        }
        return map.values.toList()
    }

    private fun itemIdOf(item: Any): String = when (item) {
        is NoteEntity -> item.id
        is TaskEntity -> item.id
        is TransactionEntity -> item.id
        is CreditCardEntity -> item.id
        is PasswordEntity -> item.id
        is ExamRegistrationEntity -> item.id
        is ExamStreamEntity -> item.id
        is ExamResultEntity -> item.id
        is ExamSubjectMarkEntity -> item.id
        is ExamYearConfigEntity -> "year_${item.year}"
        is AcademicSummaryEntity -> item.id
        is EmailBatchSummaryEntity -> item.id
        is GitHubDailySummaryEntity -> item.id
        is GeminiChatMessageEntity -> item.id
        is DailyAppUsageEntity -> item.id
        is DocumentFolderEntity -> item.id
        is VaultDocumentEntity -> item.id
        else -> item.hashCode().toString()
    }

    private fun fetchUserEmail(accessToken: String): String {
        val url = URL("https://www.googleapis.com/oauth2/v2/userinfo")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 15_000
            setRequestProperty("Authorization", "Bearer $accessToken")
        }
        val code = conn.responseCode
        val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
            ?.bufferedReader()?.use { it.readText() }.orEmpty()
        conn.disconnect()
        if (code !in 200..299) return ""
        return runCatching {
            json.parseToJsonElement(body).jsonObject["email"]?.jsonPrimitive?.contentOrNull.orEmpty()
        }.getOrDefault("")
    }

    private fun ensureSyncFolder(accessToken: String): String {
        val cached = secureConfigStore.getDriveFolderId()
        if (cached.isNotBlank() && isFolderActive(accessToken, cached)) {
            return cached
        }

        val query = "name = '$SYNC_FOLDER_NAME' and mimeType = 'application/vnd.google-apps.folder' and trashed = false"
        val searchUrl = URL(
            "https://www.googleapis.com/drive/v3/files?q=${URLEncoder.encode(query, "UTF-8")}&fields=files(id,name)&spaces=drive",
        )
        val searchResp = executeGet(searchUrl, accessToken)
        val existingId = runCatching {
            json.parseToJsonElement(searchResp).jsonObject["files"]
                ?.jsonArray?.firstOrNull()?.jsonObject?.get("id")?.jsonPrimitive?.contentOrNull
        }.getOrNull()

        if (!existingId.isNullOrBlank()) {
            secureConfigStore.setDriveFolderId(existingId)
            return existingId
        }

        val createUrl = URL("https://www.googleapis.com/drive/v3/files?fields=id")
        val metadataJson = buildJsonObject {
            put("name", SYNC_FOLDER_NAME)
            put("mimeType", "application/vnd.google-apps.folder")
        }.toString()
        val createResp = executeJsonRequest(createUrl, "POST", accessToken, metadataJson)
        val createdId = json.parseToJsonElement(createResp).jsonObject["id"]?.jsonPrimitive?.contentOrNull
            ?: throw IllegalStateException("Could not create Google Drive folder \"$SYNC_FOLDER_NAME\".")
        secureConfigStore.setDriveFolderId(createdId)
        return createdId
    }

    private fun isFolderActive(accessToken: String, folderId: String): Boolean {
        return runCatching {
            val url = URL("https://www.googleapis.com/drive/v3/files/$folderId?fields=id,trashed")
            val body = executeGet(url, accessToken)
            val obj = json.parseToJsonElement(body).jsonObject
            val trashed = obj["trashed"]?.jsonPrimitive?.contentOrNull?.toBooleanStrictOrNull() ?: false
            !trashed && obj["id"] != null
        }.getOrDefault(false)
    }

    private fun listSyncFolderFiles(accessToken: String, folderId: String): Map<String, RemoteDriveFile> {
        val query = "'$folderId' in parents and trashed = false"
        val url = URL(
            "https://www.googleapis.com/drive/v3/files?q=${URLEncoder.encode(query, "UTF-8")}&fields=files(id,name,md5Checksum)&pageSize=100",
        )
        val resp = executeGet(url, accessToken)
        val files = runCatching {
            json.parseToJsonElement(resp).jsonObject["files"]?.jsonArray
        }.getOrNull() ?: return emptyMap()

        val result = linkedMapOf<String, RemoteDriveFile>()
        for (elem in files) {
            val obj = elem.jsonObject
            val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: continue
            val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: continue
            val md5 = obj["md5Checksum"]?.jsonPrimitive?.contentOrNull
            if (!result.containsKey(name)) {
                result[name] = RemoteDriveFile(id = id, name = name, md5Checksum = md5)
            }
        }
        return result
    }

    private fun findFileId(accessToken: String, folderId: String, fileName: String): String? {
        val query = "'$folderId' in parents and name = '$fileName' and trashed = false"
        val url = URL(
            "https://www.googleapis.com/drive/v3/files?q=${URLEncoder.encode(query, "UTF-8")}&fields=files(id,name,md5Checksum)",
        )
        val resp = executeGet(url, accessToken)
        return runCatching {
            json.parseToJsonElement(resp).jsonObject["files"]
                ?.jsonArray?.firstOrNull()?.jsonObject?.get("id")?.jsonPrimitive?.contentOrNull
        }.getOrNull()
    }

    private fun readFileTextById(accessToken: String, fileId: String): String {
        val url = URL("https://www.googleapis.com/drive/v3/files/$fileId?alt=media")
        return executeGet(url, accessToken)
    }

    private fun upsertJsonFile(
        accessToken: String,
        folderId: String,
        fileName: String,
        content: String,
        knownExistingId: String? = null,
    ): String? {
        val existingId = knownExistingId ?: findFileId(accessToken, folderId, fileName)
        if (existingId != null) {
            val url = URL("https://www.googleapis.com/upload/drive/v3/files/$existingId?uploadType=media&fields=id,md5Checksum")
            val resp = executeJsonRequest(url, "PATCH", accessToken, content)
            return runCatching {
                json.parseToJsonElement(resp).jsonObject["md5Checksum"]?.jsonPrimitive?.contentOrNull
            }.getOrNull()
        } else {
            val boundary = "remainderr_${UUID.randomUUID()}"
            val metadata = buildJsonObject {
                put("name", fileName)
                put("parents", kotlinx.serialization.json.buildJsonArray {
                    add(kotlinx.serialization.json.JsonPrimitive(folderId))
                })
                put("mimeType", "application/json")
            }.toString()

            val body = buildString {
                append("--").append(boundary).append("\r\n")
                append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
                append(metadata).append("\r\n")
                append("--").append(boundary).append("\r\n")
                append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
                append(content).append("\r\n")
                append("--").append(boundary).append("--")
            }

            val url = URL("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,md5Checksum")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 20_000
                readTimeout = 30_000
                doOutput = true
                setRequestProperty("Authorization", "Bearer $accessToken")
                setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
            }
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val resp = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            conn.disconnect()
            if (code !in 200..299) {
                throw IllegalStateException("Google Drive upload failed ($code): ${extractDriveError(resp)}")
            }
            return runCatching {
                json.parseToJsonElement(resp).jsonObject["md5Checksum"]?.jsonPrimitive?.contentOrNull
            }.getOrNull()
        }
    }

    private fun md5Hex(content: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(content.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun executeGet(url: URL, accessToken: String): String {
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 20_000
            readTimeout = 30_000
            setRequestProperty("Authorization", "Bearer $accessToken")
        }
        val code = conn.responseCode
        val resp = (if (code in 200..299) conn.inputStream else conn.errorStream)
            ?.bufferedReader()?.use { it.readText() }.orEmpty()
        conn.disconnect()
        if (code !in 200..299) {
            throw IllegalStateException("Google Drive request failed ($code): ${extractDriveError(resp)}")
        }
        return resp
    }

    private fun executeJsonRequest(url: URL, method: String, accessToken: String, payload: String): String {
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 20_000
            readTimeout = 30_000
            doOutput = true
            setRequestProperty("Authorization", "Bearer $accessToken")
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        }
        conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        val resp = (if (code in 200..299) conn.inputStream else conn.errorStream)
            ?.bufferedReader()?.use { it.readText() }.orEmpty()
        conn.disconnect()
        if (code !in 200..299) {
            throw IllegalStateException("Google Drive request failed ($code): ${extractDriveError(resp)}")
        }
        return resp
    }

    private fun extractDriveError(raw: String): String {
        return runCatching {
            json.parseToJsonElement(raw).jsonObject["error"]?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull
        }.getOrNull() ?: raw.ifBlank { "Unknown Drive API error" }
    }

    // --- DOCUMENT VAULT FOLDER-PRESERVING DRIVE HELPERS ---

    private fun escapeDriveQuery(value: String): String =
        value.replace("\\", "\\\\").replace("'", "\\'")

    private fun ensureChildFolder(
        accessToken: String,
        parentFolderId: String,
        folderName: String,
    ): String {
        val query = "'$parentFolderId' in parents and name = '${escapeDriveQuery(folderName)}' and mimeType = '$DRIVE_FOLDER_MIME' and trashed = false"
        val searchUrl = URL(
            "https://www.googleapis.com/drive/v3/files?q=${URLEncoder.encode(query, "UTF-8")}&fields=files(id,name)&spaces=drive",
        )
        val searchResp = executeGet(searchUrl, accessToken)
        val existingId = runCatching {
            json.parseToJsonElement(searchResp).jsonObject["files"]
                ?.jsonArray?.firstOrNull()?.jsonObject?.get("id")?.jsonPrimitive?.contentOrNull
        }.getOrNull()
        if (!existingId.isNullOrBlank()) return existingId

        val createUrl = URL("https://www.googleapis.com/drive/v3/files?fields=id")
        val metadataJson = buildJsonObject {
            put("name", folderName)
            put("mimeType", DRIVE_FOLDER_MIME)
            put("parents", kotlinx.serialization.json.buildJsonArray {
                add(kotlinx.serialization.json.JsonPrimitive(parentFolderId))
            })
        }.toString()
        val createResp = executeJsonRequest(createUrl, "POST", accessToken, metadataJson)
        return json.parseToJsonElement(createResp).jsonObject["id"]?.jsonPrimitive?.contentOrNull
            ?: throw IllegalStateException("Could not create Drive folder \"$folderName\".")
    }

    private fun listChildItems(
        accessToken: String,
        parentFolderId: String,
    ): List<RemoteDriveFile> {
        val query = "'$parentFolderId' in parents and trashed = false"
        val url = URL(
            "https://www.googleapis.com/drive/v3/files?q=${URLEncoder.encode(query, "UTF-8")}&fields=files(id,name,mimeType,md5Checksum)&pageSize=200",
        )
        val resp = executeGet(url, accessToken)
        val files = runCatching {
            json.parseToJsonElement(resp).jsonObject["files"]?.jsonArray
        }.getOrNull() ?: return emptyList()

        return files.mapNotNull { elem ->
            val obj = elem.jsonObject
            val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val md5 = obj["md5Checksum"]?.jsonPrimitive?.contentOrNull
            val mime = obj["mimeType"]?.jsonPrimitive?.contentOrNull
            RemoteDriveFile(id = id, name = name, md5Checksum = md5, mimeType = mime)
        }
    }

    private fun upsertBinaryFile(
        accessToken: String,
        parentFolderId: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        knownExistingId: String? = null,
    ): RemoteDriveFile {
        if (!knownExistingId.isNullOrBlank()) {
            val url = URL("https://www.googleapis.com/upload/drive/v3/files/$knownExistingId?uploadType=media&fields=id,name,md5Checksum")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "PATCH"
                connectTimeout = 20_000
                readTimeout = 45_000
                doOutput = true
                setRequestProperty("Authorization", "Bearer $accessToken")
                setRequestProperty("Content-Type", mimeType)
            }
            conn.outputStream.use { it.write(bytes) }
            val code = conn.responseCode
            val resp = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            conn.disconnect()
            if (code !in 200..299) {
                throw IllegalStateException("Google Drive file update failed ($code): ${extractDriveError(resp)}")
            }
            val obj = json.parseToJsonElement(resp).jsonObject
            return RemoteDriveFile(
                id = obj["id"]?.jsonPrimitive?.contentOrNull ?: knownExistingId,
                name = obj["name"]?.jsonPrimitive?.contentOrNull ?: fileName,
                md5Checksum = obj["md5Checksum"]?.jsonPrimitive?.contentOrNull,
                mimeType = mimeType,
            )
        }

        val boundary = "remainderr_bin_${UUID.randomUUID()}"
        val metadata = buildJsonObject {
            put("name", fileName)
            put("parents", kotlinx.serialization.json.buildJsonArray {
                add(kotlinx.serialization.json.JsonPrimitive(parentFolderId))
            })
            put("mimeType", mimeType)
        }.toString()

        val preamble = buildString {
            append("--").append(boundary).append("\r\n")
            append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
            append(metadata).append("\r\n")
            append("--").append(boundary).append("\r\n")
            append("Content-Type: ").append(mimeType).append("\r\n\r\n")
        }.toByteArray(Charsets.UTF_8)
        val epilogue = "\r\n--$boundary--".toByteArray(Charsets.UTF_8)

        val url = URL("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,name,md5Checksum")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 45_000
            doOutput = true
            setRequestProperty("Authorization", "Bearer $accessToken")
            setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
        }
        conn.outputStream.use { out ->
            out.write(preamble)
            out.write(bytes)
            out.write(epilogue)
        }
        val code = conn.responseCode
        val resp = (if (code in 200..299) conn.inputStream else conn.errorStream)
            ?.bufferedReader()?.use { it.readText() }.orEmpty()
        conn.disconnect()
        if (code !in 200..299) {
            throw IllegalStateException("Google Drive file upload failed ($code): ${extractDriveError(resp)}")
        }
        val obj = json.parseToJsonElement(resp).jsonObject
        val uploadedId = obj["id"]?.jsonPrimitive?.contentOrNull
            ?: throw IllegalStateException("Google Drive upload succeeded without file ID.")
        return RemoteDriveFile(
            id = uploadedId,
            name = obj["name"]?.jsonPrimitive?.contentOrNull ?: fileName,
            md5Checksum = obj["md5Checksum"]?.jsonPrimitive?.contentOrNull,
            mimeType = mimeType,
        )
    }

    private fun downloadBinaryFile(accessToken: String, fileId: String): ByteArray {
        val url = URL("https://www.googleapis.com/drive/v3/files/$fileId?alt=media")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 20_000
            readTimeout = 45_000
            setRequestProperty("Authorization", "Bearer $accessToken")
        }
        val code = conn.responseCode
        val bytes = if (code in 200..299) {
            conn.inputStream.use { it.readBytes() }
        } else {
            val err = conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
            conn.disconnect()
            throw IllegalStateException("Google Drive download failed ($code): ${extractDriveError(err)}")
        }
        conn.disconnect()
        return bytes
    }

    private fun trashDriveFile(accessToken: String, fileId: String) {
        val url = URL("https://www.googleapis.com/drive/v3/files/$fileId")
        val payload = buildJsonObject { put("trashed", true) }.toString()
        executeJsonRequest(url, "PATCH", accessToken, payload)
    }

    private fun findRemoteFolderByPath(
        accessToken: String,
        docsRootDriveId: String,
        segments: List<String>,
    ): String? {
        if (segments.isEmpty()) return null
        var currentParent = docsRootDriveId
        for (segment in segments) {
            val query = "'$currentParent' in parents and name = '${escapeDriveQuery(segment)}' and mimeType = '$DRIVE_FOLDER_MIME' and trashed = false"
            val url = URL(
                "https://www.googleapis.com/drive/v3/files?q=${URLEncoder.encode(query, "UTF-8")}&fields=files(id)&spaces=drive",
            )
            val resp = executeGet(url, accessToken)
            val foundId = runCatching {
                json.parseToJsonElement(resp).jsonObject["files"]
                    ?.jsonArray?.firstOrNull()?.jsonObject?.get("id")?.jsonPrimitive?.contentOrNull
            }.getOrNull() ?: return null
            currentParent = foundId
        }
        return currentParent
    }

    private fun folderDepth(folderId: String, byId: Map<String, DocumentFolderEntity>): Int {
        var depth = 0
        var cur: String? = folderId
        val seen = mutableSetOf<String>()
        while (cur != null && seen.add(cur)) {
            depth++
            cur = byId[cur]?.parentId
        }
        return depth
    }

    private fun folderPathSegments(folderId: String, byId: Map<String, DocumentFolderEntity>): List<String> {
        val segments = mutableListOf<String>()
        var cur: String? = folderId
        val seen = mutableSetOf<String>()
        while (cur != null && seen.add(cur)) {
            val f = byId[cur] ?: break
            segments.add(0, f.name)
            cur = f.parentId
        }
        return segments
    }

    private fun buildFolderPathKeys(folders: List<DocumentFolderEntity>): Set<String> {
        val byId = folders.associateBy { it.id }
        return folders.map { folder ->
            folderPathSegments(folder.id, byId).joinToString("/") { it.lowercase() }
        }.toSet()
    }

    private suspend fun syncDocumentsFolderTreeAndFiles(
        accessToken: String,
        syncFolderId: String,
        folders: List<DocumentFolderEntity>,
        documents: List<VaultDocumentEntity>,
        downloadMissingFromRemote: Boolean,
    ): List<VaultDocumentEntity> {
        val docsRootDriveId = ensureChildFolder(accessToken, syncFolderId, DOCS_ROOT_FOLDER_NAME)
        val folderById = folders.associateBy { it.id }
        val driveIdByLocalFolderId = mutableMapOf<String, String>()

        // Order topologically by depth so parents are always created in Drive before children
        val orderedFolders = folders.sortedWith(
            compareBy<DocumentFolderEntity> { folderDepth(it.id, folderById) }
                .thenBy { it.name.lowercase() },
        )
        for (folder in orderedFolders) {
            val parentDriveId = folder.parentId
                ?.let { driveIdByLocalFolderId[it] }
                ?: docsRootDriveId
            driveIdByLocalFolderId[folder.id] = ensureChildFolder(accessToken, parentDriveId, folder.name)
        }

        val remoteChildrenCache = mutableMapOf<String, MutableList<RemoteDriveFile>>()
        fun childrenIn(driveFolderId: String): MutableList<RemoteDriveFile> {
            return remoteChildrenCache.getOrPut(driveFolderId) {
                listChildItems(accessToken, driveFolderId)
                    .filter { it.mimeType != DRIVE_FOLDER_MIME }
                    .toMutableList()
            }
        }

        return documents.map { doc ->
            val targetDriveFolderId = doc.folderId
                ?.let { driveIdByLocalFolderId[it] }
                ?: docsRootDriveId
            val children = childrenIn(targetDriveFolderId)
            val matchById = doc.driveFileId.takeIf { it.isNotBlank() }?.let { id ->
                children.firstOrNull { it.id == id }
            }
            val matchByName = children.firstOrNull { it.name == doc.fileName }
            val existingRemote = matchById ?: matchByName

            val localFile = java.io.File(doc.localPath)
            if (localFile.exists() && localFile.length() > 0L) {
                val localBytes = localFile.readBytes()
                val localMd5 = doc.fileMd5.ifBlank { DocumentVaultStore.md5Hex(localBytes) }
                if (existingRemote != null && existingRemote.md5Checksum?.equals(localMd5, ignoreCase = true) == true) {
                    doc.copy(
                        fileMd5 = localMd5,
                        driveFileId = existingRemote.id,
                    )
                } else {
                    val uploaded = upsertBinaryFile(
                        accessToken = accessToken,
                        parentFolderId = targetDriveFolderId,
                        fileName = doc.fileName,
                        mimeType = doc.mimeType,
                        bytes = localBytes,
                        knownExistingId = existingRemote?.id,
                    )
                    if (doc.driveFileId.isNotBlank() && doc.driveFileId != uploaded.id) {
                        // Document moved to a different Drive folder: remove old copy cleanly
                        runCatching { trashDriveFile(accessToken, doc.driveFileId) }
                    }
                    children.removeAll { it.id == uploaded.id || it.name == doc.fileName }
                    children.add(uploaded)
                    doc.copy(
                        fileMd5 = uploaded.md5Checksum ?: localMd5,
                        driveFileId = uploaded.id,
                    )
                }
            } else if (downloadMissingFromRemote) {
                val downloadId = existingRemote?.id ?: doc.driveFileId.takeIf { it.isNotBlank() }
                if (downloadId != null) {
                    val downloaded = runCatching { downloadBinaryFile(accessToken, downloadId) }.getOrNull()
                    if (downloaded != null && downloaded.isNotEmpty()) {
                        val (savedPath, savedMd5) = repository.documentVaultStore.saveDownloadedBytes(
                            docId = doc.id,
                            preferredFileName = doc.fileName,
                            bytes = downloaded,
                        )
                        doc.copy(
                            localPath = savedPath,
                            fileMd5 = savedMd5,
                            compressedSizeBytes = downloaded.size.toLong(),
                            driveFileId = downloadId,
                        )
                    } else {
                        doc
                    }
                } else {
                    doc
                }
            } else {
                doc
            }
        }
    }

    // --- DIARY SEPARATE PER-DAY DRIVE EXPORT & SYNC (.txt + compressed .jpg files) ---

    suspend fun saveDiaryEntryToDrive(
        accessToken: String,
        entry: DiaryEntryModel,
    ): Result<DiaryEntryModel> = withContext(Dispatchers.IO) {
        runCatching {
            val email = fetchUserEmail(accessToken).trim()
            if (email.isNotBlank()) secureConfigStore.setDriveEmail(email)
            val rootFolderId = ensureSyncFolder(accessToken)
            val diaryRootId = ensureChildFolder(accessToken, rootFolderId, DIARY_ROOT_FOLDER_NAME)
            val updatedEntry = syncSingleDiaryEntryInternal(accessToken, diaryRootId, entry)

            // Keep compact diary_manifest.json updated with this entry so multi-device restore sees it too
            val allEntries = diaryFileStore.loadEntries()
            val remoteManifestId = findFileId(accessToken, rootFolderId, FILE_DIARY_MANIFEST)
            upsertJsonFile(
                accessToken = accessToken,
                folderId = rootFolderId,
                fileName = FILE_DIARY_MANIFEST,
                content = encodeDiaryManifest(allEntries),
                knownExistingId = remoteManifestId,
            )
            updatedEntry
        }
    }

    private suspend fun syncSingleDiaryEntryInternal(
        accessToken: String,
        diaryRootId: String,
        entry: DiaryEntryModel,
    ): DiaryEntryModel {
        val dayFolderName = entry.dayIso
        val dayFolderId = ensureChildFolder(accessToken, diaryRootId, dayFolderName)
        val existingRemoteFiles = listChildItems(accessToken, dayFolderId)
            .filter { it.mimeType != DRIVE_FOLDER_MIME }

        // 1. Separate Text File for the day/entry (text/plain)
        val textTitleBase = DiaryFileStore.sanitizeDriveFileBaseName(entry.title, "diary")
        val textFileName = "${textTitleBase}_${entry.id}.txt"
        val plainTextBytes = DiaryFileStore.formatEntryAsPlainText(entry).toByteArray(Charsets.UTF_8)
        val textMd5 = DiaryFileStore.md5Hex(plainTextBytes)

        val existingTextRemote = entry.driveTextFileId.takeIf { it.isNotBlank() }?.let { id ->
            existingRemoteFiles.firstOrNull { it.id == id }
        } ?: existingRemoteFiles.firstOrNull { it.name == textFileName }

        val textFileId = if (existingTextRemote != null &&
            existingTextRemote.md5Checksum?.equals(textMd5, ignoreCase = true) == true
        ) {
            existingTextRemote.id
        } else {
            val uploadedText = upsertBinaryFile(
                accessToken = accessToken,
                parentFolderId = dayFolderId,
                fileName = textFileName,
                mimeType = "text/plain; charset=UTF-8",
                bytes = plainTextBytes,
                knownExistingId = existingTextRemote?.id,
            )
            uploadedText.id
        }

        // 2. Separate compressed JPEG image files for the day
        val updatedImageIds = linkedMapOf<String, String>()
        entry.imagePaths.forEach { localPath ->
            val file = java.io.File(localPath)
            if (!file.exists() || file.length() <= 0L) return@forEach
            val fileName = file.name
            val bytes = file.readBytes()
            val localMd5 = DiaryFileStore.md5Hex(bytes)

            val existingImgRemote = entry.driveImageFileIds[fileName]?.takeIf { it.isNotBlank() }?.let { id ->
                existingRemoteFiles.firstOrNull { it.id == id }
            } ?: existingRemoteFiles.firstOrNull { it.name == fileName }

            val remoteId = if (existingImgRemote != null &&
                existingImgRemote.md5Checksum?.equals(localMd5, ignoreCase = true) == true
            ) {
                existingImgRemote.id
            } else {
                val uploadedImg = upsertBinaryFile(
                    accessToken = accessToken,
                    parentFolderId = dayFolderId,
                    fileName = fileName,
                    mimeType = "image/jpeg",
                    bytes = bytes,
                    knownExistingId = existingImgRemote?.id,
                )
                uploadedImg.id
            }
            updatedImageIds[fileName] = remoteId
        }

        val now = System.currentTimeMillis()
        return diaryFileStore.updateDriveSyncMetadata(
            folderPath = entry.folderPath,
            driveSyncedAt = now,
            driveFolderId = dayFolderId,
            driveTextFileId = textFileId,
            driveImageFileIds = updatedImageIds,
        ) ?: entry.copy(
            driveSyncedAt = now,
            driveFolderId = dayFolderId,
            driveTextFileId = textFileId,
            driveImageFileIds = updatedImageIds,
        )
    }

    private fun encodeDiaryManifest(entries: List<DiaryEntryModel>): String {
        val compact = CompactDiaryPayload(
            e = entries.map { entry ->
                CompactDiaryEntryDto(
                    id = entry.id,
                    t = entry.title,
                    txt = entry.text,
                    d = entry.dateIso,
                    imgs = entry.imagePaths.map { java.io.File(it).name },
                    sum = entry.summarySection,
                    qa = entry.qaItems,
                    raw = entry.rawNotes,
                    gem = entry.compiledWithGemini,
                    pl = entry.places,
                    dfid = entry.driveFolderId,
                    tfid = entry.driveTextFileId,
                    ifids = entry.driveImageFileIds,
                    ds = entry.driveSyncedAt,
                    u = entry.updatedAt,
                )
            },
        )
        return json.encodeToString(compact)
    }

    private fun decodeDiaryManifest(text: String): List<DiaryEntryJson> {
        return runCatching {
            val payload = json.decodeFromString<CompactDiaryPayload>(text)
            payload.e.map { dto ->
                DiaryEntryJson(
                    id = dto.id,
                    title = dto.t,
                    text = dto.txt,
                    date = dto.d,
                    images = dto.imgs,
                    summarySection = dto.sum,
                    qaItems = dto.qa,
                    rawNotes = dto.raw,
                    compiledWithGemini = dto.gem,
                    places = dto.pl,
                    driveSyncedAt = dto.ds,
                    driveFolderId = dto.dfid,
                    driveTextFileId = dto.tfid,
                    driveImageFileIds = dto.ifids,
                    updatedAt = dto.u,
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun encodePlannedPlaces(places: List<PlannedPlace>): String {
        return json.encodeToString(places)
    }

    private fun decodePlannedPlaces(text: String): List<PlannedPlace> {
        return runCatching {
            json.decodeFromString<List<PlannedPlace>>(text)
        }.getOrDefault(emptyList())
    }
}
