package com.example.ui.notes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.NoteEntity
import com.example.data.local.SecureConfigStore
import com.example.data.repository.RemainderrRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant

enum class NotesTab { ALL, CATEGORIES }

data class NotesUiState(
    val allNotes: List<NoteEntity> = emptyList(),
    val filteredNotes: List<NoteEntity> = emptyList(),
    val categories: List<String> = emptyList(),
    val activeTab: NotesTab = NotesTab.ALL,
    val selectedCategory: String? = null,
    val searchQuery: String = "",
    val hideCompletedNotes: Boolean = false,
)

class NotesViewModel(
    private val repository: RemainderrRepository,
    private val secureConfigStore: SecureConfigStore,
) : ViewModel() {

    private val activeTab = MutableStateFlow(NotesTab.ALL)
    private val selectedCategory = MutableStateFlow<String?>(null)
    private val searchQuery = MutableStateFlow("")

    init {
        viewModelScope.launch {
            repository.ensureDefaultCategories()
        }
    }

    private val filterParamsFlow = combine(
        activeTab,
        selectedCategory,
        searchQuery,
        secureConfigStore.hideCompletedNotesFlow,
    ) { tab, selCat, query, hideCompleted ->
        FilterParams(tab = tab, selectedCategory = selCat, searchQuery = query, hideCompleted = hideCompleted)
    }

    val uiState: StateFlow<NotesUiState> = combine(
        repository.notes,
        repository.categories,
        filterParamsFlow,
    ) { notes, categories, params ->
        val filtered = notes
            .filter { note ->
                val matchesTab = when (params.tab) {
                    NotesTab.ALL -> !params.hideCompleted || !note.isCompleted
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
            hideCompletedNotes = params.hideCompleted,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = NotesUiState(
            hideCompletedNotes = secureConfigStore.isHideCompletedNotes(),
        ),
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

    fun deleteNote(noteId: String) {
        viewModelScope.launch { repository.deleteNote(noteId) }
    }

    fun addCategory(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch { repository.addCategory(trimmed) }
    }

    fun deleteCategory(name: String) {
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
        onDone: () -> Unit,
    ) {
        if (content.isBlank()) {
            onDone()
            return
        }
        viewModelScope.launch {
            val existing = existingId?.let { repository.getNoteById(it) }
            val entity = NoteEntity(
                id = existingId ?: System.currentTimeMillis().toString(),
                title = "",
                content = content,
                createdAt = Instant.now().toString(),
                isFavorite = existing?.isFavorite ?: false,
                isCompleted = isCompleted ?: existing?.isCompleted ?: false,
                category = existing?.category,
            )
            repository.saveNote(entity)
            onDone()
        }
    }

    private data class FilterParams(
        val tab: NotesTab,
        val selectedCategory: String?,
        val searchQuery: String,
        val hideCompleted: Boolean,
    )

    class Factory(
        private val repository: RemainderrRepository,
        private val secureConfigStore: SecureConfigStore,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return NotesViewModel(repository, secureConfigStore) as T
        }
    }
}
