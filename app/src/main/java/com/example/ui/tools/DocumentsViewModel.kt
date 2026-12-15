package com.example.ui.tools

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.DocumentFolderEntity
import com.example.data.local.DocumentVaultStore
import com.example.data.local.VaultDocumentEntity
import com.example.data.repository.RemainderrRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

data class DocumentFolderUiItem(
    val folder: DocumentFolderEntity,
    val directDocCount: Int,
    val directFolderCount: Int,
    val recursiveDocCount: Int,
    val recursiveSizeBytes: Long,
)

data class VaultDocumentUiItem(
    val document: VaultDocumentEntity,
    val folderPathLabel: String,
    val savedPercent: Int,
    val localExists: Boolean,
)

data class MoveFolderOption(
    val folderId: String?,
    val label: String,
    val depth: Int,
)

data class DocumentsUiState(
    val currentFolderId: String? = null,
    val currentFolderName: String? = null,
    val breadcrumbs: List<DocumentFolderEntity> = emptyList(),
    val childFolders: List<DocumentFolderUiItem> = emptyList(),
    val documents: List<VaultDocumentUiItem> = emptyList(),
    val moveFolderOptions: List<MoveFolderOption> = listOf(MoveFolderOption(null, "Documents (Root)", 0)),
    val searchQuery: String = "",
    val totalDocumentsCount: Int = 0,
    val totalFoldersCount: Int = 0,
    val totalOriginalBytes: Long = 0L,
    val totalCompressedBytes: Long = 0L,
    val totalSavedBytes: Long = 0L,
    val isImporting: Boolean = false,
    val importDoneCount: Int = 0,
    val importTotalCount: Int = 0,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val previewDocument: VaultDocumentEntity? = null,
    val pdfPreviewPages: List<Bitmap> = emptyList(),
    val isLoadingPreview: Boolean = false,
)

class DocumentsViewModel(
    private val repository: RemainderrRepository,
) : ViewModel() {

    private data class ActionState(
        val isImporting: Boolean = false,
        val importDoneCount: Int = 0,
        val importTotalCount: Int = 0,
        val statusMessage: String? = null,
        val errorMessage: String? = null,
        val previewDocument: VaultDocumentEntity? = null,
        val pdfPreviewPages: List<Bitmap> = emptyList(),
        val isLoadingPreview: Boolean = false,
    )

    private val currentFolderIdFlow = MutableStateFlow<String?>(null)
    private val searchQueryFlow = MutableStateFlow("")
    private val actionStateFlow = MutableStateFlow(ActionState())

    val uiState: StateFlow<DocumentsUiState> = combine(
        repository.documentFolders,
        repository.vaultDocuments,
        currentFolderIdFlow,
        searchQueryFlow,
        actionStateFlow,
    ) { folders, docs, rawCurrentFolderId, searchQuery, action ->
        val folderById = folders.associateBy { it.id }
        val activeFolderId = rawCurrentFolderId?.takeIf { folderById.containsKey(it) }
        if (activeFolderId != rawCurrentFolderId) {
            currentFolderIdFlow.value = activeFolderId
        }

        // Build breadcrumbs from root -> activeFolderId (cycle-guarded)
        val breadcrumbs = buildList {
            var cursor = activeFolderId
            val visited = mutableSetOf<String>()
            while (cursor != null && visited.add(cursor)) {
                val folder = folderById[cursor] ?: break
                add(folder)
                cursor = folder.parentId
            }
        }.reversed()

        val folderPathCache = mutableMapOf<String, String>()
        fun resolveFolderPath(folderId: String?): String {
            if (folderId == null) return "Documents"
            folderPathCache[folderId]?.let { return it }
            val parts = mutableListOf<String>()
            var cursor: String? = folderId
            val visited = mutableSetOf<String>()
            while (cursor != null && visited.add(cursor)) {
                val folder = folderById[cursor] ?: break
                parts.add(folder.name)
                cursor = folder.parentId
            }
            val built = if (parts.isEmpty()) "Documents" else parts.reversed().joinToString(" / ")
            folderPathCache[folderId] = built
            return built
        }

        val childFoldersMap = folders.groupBy { it.parentId }
        val docsByFolder = docs.groupBy { it.folderId }

        fun computeSubtreeStats(folderId: String): Pair<Int, Long> {
            val queue = ArrayDeque<String>()
            val visited = mutableSetOf<String>()
            queue.add(folderId)
            var docCount = 0
            var sizeBytes = 0L
            while (queue.isNotEmpty()) {
                val id = queue.removeFirst()
                if (!visited.add(id)) continue
                val directDocs = docsByFolder[id].orEmpty()
                docCount += directDocs.size
                sizeBytes += directDocs.sumOf { it.compressedSizeBytes }
                childFoldersMap[id].orEmpty().forEach { child ->
                    queue.addLast(child.id)
                }
            }
            return docCount to sizeBytes
        }

        val normalizedQuery = searchQuery.trim().lowercase(Locale.US)
        val visibleFoldersRaw = if (normalizedQuery.isEmpty()) {
            folders.filter { it.parentId == activeFolderId }
        } else {
            folders.filter { it.name.lowercase(Locale.US).contains(normalizedQuery) }
        }

        val visibleFolders = visibleFoldersRaw
            .sortedBy { it.name.lowercase(Locale.US) }
            .map { folder ->
                val directDocs = docsByFolder[folder.id].orEmpty()
                val directSubfolders = childFoldersMap[folder.id].orEmpty()
                val (recursiveDocs, recursiveSize) = computeSubtreeStats(folder.id)
                DocumentFolderUiItem(
                    folder = folder,
                    directDocCount = directDocs.size,
                    directFolderCount = directSubfolders.size,
                    recursiveDocCount = recursiveDocs,
                    recursiveSizeBytes = recursiveSize,
                )
            }

        val visibleDocsRaw = if (normalizedQuery.isEmpty()) {
            docs.filter { it.folderId == activeFolderId }
        } else {
            docs.filter { doc ->
                val pathLabel = resolveFolderPath(doc.folderId)
                doc.title.lowercase(Locale.US).contains(normalizedQuery) ||
                    doc.fileName.lowercase(Locale.US).contains(normalizedQuery) ||
                    doc.mimeType.lowercase(Locale.US).contains(normalizedQuery) ||
                    pathLabel.lowercase(Locale.US).contains(normalizedQuery)
            }
        }

        val visibleDocs = visibleDocsRaw
            .sortedByDescending { it.createdAt }
            .map { doc ->
                val savedPct = if (doc.originalSizeBytes > 0L && doc.compressedSizeBytes < doc.originalSizeBytes) {
                    (((doc.originalSizeBytes - doc.compressedSizeBytes) * 100.0) / doc.originalSizeBytes).toInt()
                        .coerceIn(0, 99)
                } else {
                    0
                }
                VaultDocumentUiItem(
                    document = doc,
                    folderPathLabel = resolveFolderPath(doc.folderId),
                    savedPercent = savedPct,
                    localExists = doc.localPath.isNotBlank() && File(doc.localPath).exists(),
                )
            }

        val moveOptions = buildList {
            add(MoveFolderOption(folderId = null, label = "Documents (Root)", depth = 0))
            val visited = mutableSetOf<String>()
            fun walk(parentId: String?, depth: Int) {
                childFoldersMap[parentId].orEmpty()
                    .sortedBy { it.name.lowercase(Locale.US) }
                    .forEach { child ->
                        if (visited.add(child.id)) {
                            add(MoveFolderOption(folderId = child.id, label = child.name, depth = depth))
                            walk(child.id, depth + 1)
                        }
                    }
            }
            walk(null, 1)
        }

        val totalOrig = docs.sumOf { it.originalSizeBytes }
        val totalComp = docs.sumOf { it.compressedSizeBytes }
        val totalSaved = (totalOrig - totalComp).coerceAtLeast(0L)

        DocumentsUiState(
            currentFolderId = activeFolderId,
            currentFolderName = activeFolderId?.let { folderById[it]?.name },
            breadcrumbs = breadcrumbs,
            childFolders = visibleFolders,
            documents = visibleDocs,
            moveFolderOptions = moveOptions,
            searchQuery = searchQuery,
            totalDocumentsCount = docs.size,
            totalFoldersCount = folders.size,
            totalOriginalBytes = totalOrig,
            totalCompressedBytes = totalComp,
            totalSavedBytes = totalSaved,
            isImporting = action.isImporting,
            importDoneCount = action.importDoneCount,
            importTotalCount = action.importTotalCount,
            statusMessage = action.statusMessage,
            errorMessage = action.errorMessage,
            previewDocument = action.previewDocument,
            pdfPreviewPages = action.pdfPreviewPages,
            isLoadingPreview = action.isLoadingPreview,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DocumentsUiState(),
    )

    fun openFolder(folderId: String?) {
        currentFolderIdFlow.value = folderId
        clearMessages()
    }

    fun navigateUp() {
        val currentId = currentFolderIdFlow.value ?: return
        val parentId = uiState.value.breadcrumbs
            .firstOrNull { it.id == currentId }
            ?.parentId
        currentFolderIdFlow.value = parentId
        clearMessages()
    }

    fun updateSearchQuery(query: String) {
        searchQueryFlow.value = query
    }

    fun clearMessages() {
        actionStateFlow.value = actionStateFlow.value.copy(
            statusMessage = null,
            errorMessage = null,
        )
    }

    fun createFolder(name: String) {
        viewModelScope.launch {
            val result = repository.createDocumentFolder(
                name = name,
                parentId = currentFolderIdFlow.value,
            )
            result.fold(
                onSuccess = { folder ->
                    actionStateFlow.value = actionStateFlow.value.copy(
                        statusMessage = "Created folder \"${folder.name}\".",
                        errorMessage = null,
                    )
                },
                onFailure = { err ->
                    actionStateFlow.value = actionStateFlow.value.copy(
                        errorMessage = err.message ?: "Failed to create folder.",
                        statusMessage = null,
                    )
                },
            )
        }
    }

    fun renameFolder(folderId: String, newName: String) {
        viewModelScope.launch {
            val result = repository.renameDocumentFolder(folderId, newName)
            result.fold(
                onSuccess = {
                    actionStateFlow.value = actionStateFlow.value.copy(
                        statusMessage = "Folder renamed.",
                        errorMessage = null,
                    )
                },
                onFailure = { err ->
                    actionStateFlow.value = actionStateFlow.value.copy(
                        errorMessage = err.message ?: "Failed to rename folder.",
                        statusMessage = null,
                    )
                },
            )
        }
    }

    fun deleteFolder(folderId: String) {
        viewModelScope.launch {
            val currentCrumbs = uiState.value.breadcrumbs
            val deletingIndex = currentCrumbs.indexOfFirst { it.id == folderId }
            val fallbackFolderId = if (deletingIndex > 0) {
                currentCrumbs[deletingIndex - 1].id
            } else if (deletingIndex == 0) {
                null
            } else {
                currentFolderIdFlow.value
            }

            repository.deleteDocumentFolderRecursive(folderId)
            if (deletingIndex >= 0) {
                currentFolderIdFlow.value = fallbackFolderId
            }
            actionStateFlow.value = actionStateFlow.value.copy(
                statusMessage = "Folder and its contents deleted.",
                errorMessage = null,
            )
        }
    }

    fun importUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val targetFolderId = currentFolderIdFlow.value
        viewModelScope.launch {
            actionStateFlow.value = actionStateFlow.value.copy(
                isImporting = true,
                importDoneCount = 0,
                importTotalCount = uris.size,
                statusMessage = null,
                errorMessage = null,
            )

            var successCount = 0
            var totalOriginal = 0L
            var totalCompressed = 0L
            var firstError: String? = null

            uris.forEachIndexed { index, uri ->
                val res = repository.importAndSaveDocument(uri, targetFolderId)
                res.fold(
                    onSuccess = { doc ->
                        successCount++
                        totalOriginal += doc.originalSizeBytes
                        totalCompressed += doc.compressedSizeBytes
                    },
                    onFailure = { err ->
                        if (firstError == null) {
                            firstError = err.message ?: "Unable to import selected file."
                        }
                    },
                )
                actionStateFlow.value = actionStateFlow.value.copy(
                    importDoneCount = index + 1,
                )
            }

            val statusMsg = if (successCount > 0) {
                val savedBytes = (totalOriginal - totalCompressed).coerceAtLeast(0L)
                val compStr = DocumentVaultStore.formatFileSize(totalCompressed)
                if (savedBytes > 1024L && totalOriginal > 0L) {
                    val pct = ((savedBytes * 100.0) / totalOriginal).toInt().coerceIn(1, 99)
                    val origStr = DocumentVaultStore.formatFileSize(totalOriginal)
                    "Saved $successCount ${if (successCount == 1) "file" else "files"} ($origStr → $compStr, -$pct%)"
                } else {
                    "Saved $successCount ${if (successCount == 1) "file" else "files"} ($compStr)"
                }
            } else {
                null
            }

            actionStateFlow.value = actionStateFlow.value.copy(
                isImporting = false,
                importDoneCount = 0,
                importTotalCount = 0,
                statusMessage = statusMsg,
                errorMessage = firstError,
            )
        }
    }

    fun renameDocument(docId: String, newTitle: String) {
        viewModelScope.launch {
            repository.renameVaultDocument(docId, newTitle)
            actionStateFlow.value = actionStateFlow.value.copy(
                statusMessage = "Document renamed.",
                errorMessage = null,
            )
        }
    }

    fun moveDocument(docId: String, targetFolderId: String?) {
        viewModelScope.launch {
            repository.moveVaultDocument(docId, targetFolderId)
            actionStateFlow.value = actionStateFlow.value.copy(
                statusMessage = "Document moved.",
                errorMessage = null,
            )
        }
    }

    fun deleteDocument(docId: String) {
        viewModelScope.launch {
            if (actionStateFlow.value.previewDocument?.id == docId) {
                closePreview()
            }
            repository.deleteVaultDocument(docId)
            actionStateFlow.value = actionStateFlow.value.copy(
                statusMessage = "Document deleted.",
                errorMessage = null,
            )
        }
    }

    fun openPreview(doc: VaultDocumentEntity) {
        val isPdf = doc.mimeType.equals("application/pdf", ignoreCase = true) ||
            doc.fileName.endsWith(".pdf", ignoreCase = true)
        actionStateFlow.value = actionStateFlow.value.copy(
            previewDocument = doc,
            pdfPreviewPages = emptyList(),
            isLoadingPreview = isPdf,
        )
        if (isPdf && doc.localPath.isNotBlank()) {
            viewModelScope.launch {
                val pages = repository.documentVaultStore.renderPdfPreviewPages(
                    filePath = doc.localPath,
                    maxPages = 16,
                    targetWidthPx = 1080,
                )
                if (actionStateFlow.value.previewDocument?.id == doc.id) {
                    actionStateFlow.value = actionStateFlow.value.copy(
                        pdfPreviewPages = pages,
                        isLoadingPreview = false,
                    )
                }
            }
        }
    }

    fun closePreview() {
        actionStateFlow.value = actionStateFlow.value.copy(
            previewDocument = null,
            pdfPreviewPages = emptyList(),
            isLoadingPreview = false,
        )
    }

    class Factory(
        private val repository: RemainderrRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            DocumentsViewModel(repository) as T
    }
}
