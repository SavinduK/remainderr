package com.example.ui.notes

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.local.NoteEntity
import com.example.data.repository.RemainderrRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.util.UUID

enum class NotesTab { ALL, CATEGORIES }

data class NotesUiState(
    val allNotes: List<NoteEntity> = emptyList(),
    val filteredNotes: List<NoteEntity> = emptyList(),
    val categories: List<String> = emptyList(),
    val activeTab: NotesTab = NotesTab.ALL,
    val selectedCategory: String? = null,
    val searchQuery: String = "",
    val isImporting: Boolean = false,
    val statusMessage: String? = null,
)

class NotesViewModel(
    private val repository: RemainderrRepository,
) : ViewModel() {

    private val activeTab = MutableStateFlow(NotesTab.ALL)
    private val selectedCategory = MutableStateFlow<String?>(null)
    private val searchQuery = MutableStateFlow("")
    private val isImporting = MutableStateFlow(false)
    private val statusMessage = MutableStateFlow<String?>(null)

    init {
        viewModelScope.launch {
            repository.ensureDefaultCategories()
        }
    }

    private val filterParamsFlow = combine(
        activeTab,
        selectedCategory,
        searchQuery,
    ) { tab, selCat, query ->
        FilterParams(tab = tab, selectedCategory = selCat, searchQuery = query)
    }

    val uiState: StateFlow<NotesUiState> = combine(
        repository.notes,
        repository.categories,
        filterParamsFlow,
        isImporting,
        statusMessage,
    ) { notes, categories, params, importing, message ->
        val filtered = notes
            .filter { note ->
                val matchesTab = when (params.tab) {
                    NotesTab.ALL -> !note.isCompleted
                    NotesTab.CATEGORIES -> params.selectedCategory != null && note.category == params.selectedCategory
                }
                val q = params.searchQuery.trim().lowercase()
                val matchesSearch = q.isEmpty() ||
                    note.title.lowercase().contains(q) ||
                    note.content.lowercase().contains(q)
                matchesTab && matchesSearch
            }
            .sortedByDescending {
                runCatching { Instant.parse(it.createdAt).toEpochMilli() }.getOrDefault(0L)
            }

        NotesUiState(
            allNotes = notes,
            filteredNotes = filtered,
            categories = categories,
            activeTab = params.tab,
            selectedCategory = params.selectedCategory,
            searchQuery = params.searchQuery,
            isImporting = importing,
            statusMessage = message,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = NotesUiState(),
    )

    fun setTab(tab: NotesTab) {
        activeTab.value = tab
        if (tab != NotesTab.CATEGORIES) {
            selectedCategory.value = null
        }
    }

    fun selectCategory(category: String?) {
        selectedCategory.value = category
    }

    fun setSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun setNoteCategory(noteId: String, category: String) {
        viewModelScope.launch { repository.setNoteCategory(noteId, category) }
    }

    fun toggleNoteCompleted(noteId: String, currentCompleted: Boolean) {
        viewModelScope.launch { repository.toggleNoteCompleted(noteId, currentCompleted) }
    }

    fun toggleNoteCheckboxLine(note: NoteEntity, lineIndex: Int) {
        val displayBody = when {
            note.content.isNotBlank() && note.title.isNotBlank() && note.title != "Untitled Note" ->
                "${note.title}\n${note.content}"
            note.content.isNotBlank() -> note.content
            note.title != "Untitled Note" -> note.title
            else -> ""
        }
        val updatedBody = toggleMarkdownCheckboxAtLine(displayBody, lineIndex)
        if (updatedBody == displayBody) return
        viewModelScope.launch {
            repository.saveNote(
                note.copy(
                    title = "",
                    content = updatedBody,
                ),
            )
        }
    }

    fun deleteNote(noteId: String) {
        viewModelScope.launch { repository.deleteNote(noteId) }
    }

    fun addCategory(name: String, onResult: (Result<String>) -> Unit = {}) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            onResult(Result.failure(IllegalArgumentException("Enter a category name.")))
            return
        }
        val exists = uiState.value.categories.any { it.equals(trimmed, ignoreCase = true) }
        if (exists) {
            val err = IllegalArgumentException("A category named \"$trimmed\" already exists.")
            statusMessage.value = err.message
            onResult(Result.failure(err))
            return
        }
        viewModelScope.launch {
            repository.addCategory(trimmed)
            onResult(Result.success(trimmed))
        }
    }

    fun renameCategory(
        oldName: String,
        newName: String,
        onResult: (Result<String>) -> Unit = {},
    ) {
        viewModelScope.launch {
            val result = repository.renameCategory(oldName, newName)
            result.onSuccess { renamed ->
                if (selectedCategory.value.equals(oldName, ignoreCase = true)) {
                    selectedCategory.value = renamed
                }
            }.onFailure { err ->
                statusMessage.value = err.message ?: "Could not rename category."
            }
            onResult(result)
        }
    }

    fun deleteCategory(name: String) {
        if (name.equals(RemainderrRepository.OTHER_CATEGORY, ignoreCase = true)) return
        if (selectedCategory.value == name) {
            selectedCategory.value = null
        }
        viewModelScope.launch { repository.deleteCategory(name) }
    }

    suspend fun getNoteById(id: String): NoteEntity? = repository.getNoteById(id)

    fun saveNote(
        existingId: String?,
        content: String,
        isCompleted: Boolean? = null,
        initialCategory: String? = null,
        onDone: () -> Unit,
    ) {
        if (content.isBlank()) {
            onDone()
            return
        }
        viewModelScope.launch {
            val existing = existingId?.let { repository.getNoteById(it) }
            val resolvedCategory = existing?.category?.trim()?.takeIf { it.isNotEmpty() }
                ?: initialCategory?.trim()?.takeIf { it.isNotEmpty() }
                ?: RemainderrRepository.OTHER_CATEGORY
            val entity = NoteEntity(
                id = existingId ?: System.currentTimeMillis().toString(),
                title = "",
                content = content,
                createdAt = Instant.now().toString(),
                isFavorite = existing?.isFavorite ?: false,
                isCompleted = isCompleted ?: existing?.isCompleted ?: false,
                category = resolvedCategory,
            )
            repository.saveNote(entity)
            onDone()
        }
    }

    fun clearStatusMessage() {
        statusMessage.value = null
    }

    fun importTextFiles(context: Context, uris: List<Uri>) {
        if (uris.isEmpty() || isImporting.value) return
        val appContext = context.applicationContext
        val targetCategory = if (activeTab.value == NotesTab.CATEGORIES) {
            selectedCategory.value?.trim()?.takeIf { it.isNotEmpty() }
                ?: RemainderrRepository.OTHER_CATEGORY
        } else {
            RemainderrRepository.OTHER_CATEGORY
        }

        isImporting.value = true
        viewModelScope.launch {
            val resultMessage = withContext(Dispatchers.IO) {
                var importedCount = 0
                var skippedCount = 0
                val baseTime = Instant.now()

                uris.forEachIndexed { index, uri ->
                    val rawText = runCatching {
                        appContext.contentResolver.openInputStream(uri)
                            ?.bufferedReader(Charsets.UTF_8)
                            ?.use { it.readText() }
                    }.getOrNull()

                    val cleaned = rawText
                        ?.removePrefix("\uFEFF")
                        ?.replace("\r\n", "\n")
                        ?.trimEnd()

                    if (cleaned.isNullOrBlank() || cleaned.contains('\u0000')) {
                        skippedCount++
                    } else {
                        val entity = NoteEntity(
                            id = UUID.randomUUID().toString(),
                            title = "",
                            content = cleaned,
                            createdAt = baseTime.plusMillis(index.toLong()).toString(),
                            isFavorite = false,
                            isCompleted = false,
                            category = targetCategory,
                        )
                        repository.saveNote(entity)
                        importedCount++
                    }
                }

                when {
                    importedCount > 0 && skippedCount == 0 ->
                        "Imported $importedCount ${if (importedCount == 1) "note" else "notes"}"
                    importedCount > 0 ->
                        "Imported $importedCount ${if (importedCount == 1) "note" else "notes"} ($skippedCount skipped)"
                    else ->
                        "Could not import selected file(s)"
                }
            }
            isImporting.value = false
            statusMessage.value = resultMessage
        }
    }

    fun exportNoteToTxt(
        context: Context,
        note: NoteEntity,
        onShareIntentReady: (Intent) -> Unit,
    ) {
        val appContext = context.applicationContext
        viewModelScope.launch {
            val intentResult = withContext(Dispatchers.IO) {
                runCatching {
                    val fullText = resolveNoteFullText(note)
                    val baseName = buildSafeTxtFileName(fullText)
                    val exportDir = File(appContext.cacheDir, "note_exports").apply { mkdirs() }
                    exportDir.listFiles()?.forEach { old ->
                        if (old.isFile && System.currentTimeMillis() - old.lastModified() > 60 * 60 * 1000L) {
                            old.delete()
                        }
                    }
                    val outFile = File(exportDir, "$baseName.txt")
                    outFile.writeText(fullText, Charsets.UTF_8)

                    val uri = FileProvider.getUriForFile(
                        appContext,
                        "${appContext.packageName}.fileprovider",
                        outFile,
                    )
                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        putExtra(Intent.EXTRA_SUBJECT, baseName)
                        clipData = ClipData.newRawUri(outFile.name, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    Intent.createChooser(
                        sendIntent,
                        appContext.getString(R.string.share_note_chooser_title),
                    )
                }
            }

            intentResult.fold(
                onSuccess = { chooserIntent -> onShareIntentReady(chooserIntent) },
                onFailure = { statusMessage.value = "Unable to export note as .txt" },
            )
        }
    }

    private fun resolveNoteFullText(note: NoteEntity): String = when {
        note.content.isNotBlank() && note.title.isNotBlank() && note.title != "Untitled Note" ->
            "${note.title}\n${note.content}"
        note.content.isNotBlank() -> note.content
        note.title.isNotBlank() && note.title != "Untitled Note" -> note.title
        else -> ""
    }

    private fun buildSafeTxtFileName(text: String): String {
        val firstLine = text.lineSequence()
            .map { line ->
                line.trim()
                    .replace(Regex("""^#{1,6}\s*"""), "")
                    .replace(Regex("""^[-*+]\s*(\[[ xX]])?\s*"""), "")
                    .replace(Regex("""[*_`~]"""), "")
                    .trim()
            }
            .firstOrNull { it.isNotEmpty() }
            .orEmpty()

        val sanitized = firstLine
            .replace(Regex("""[^A-Za-z0-9._ -]"""), " ")
            .trim()
            .replace(Regex("""\s+"""), "_")
            .take(40)
            .trim('_', '.', '-')

        return sanitized.ifEmpty { "note" }
    }

    private data class FilterParams(
        val tab: NotesTab,
        val selectedCategory: String?,
        val searchQuery: String,
    )

    class Factory(
        private val repository: RemainderrRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return NotesViewModel(repository) as T
        }
    }
}
