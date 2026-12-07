package com.example.ui.tools

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.GeminiChatMessageEntity
import com.example.data.local.SecureConfigStore
import com.example.data.remote.GeminiChatManager
import com.example.data.repository.RemainderrRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

enum class GeminiChatTab {
    ALL,
    CATEGORIES,
}

data class GeminiChatUiState(
    val messages: List<GeminiChatMessageEntity> = emptyList(),
    val inputText: String = "",
    val selectedImageUri: Uri? = null,
    val isSending: Boolean = false,
    val webSearchEnabled: Boolean = false,
    val errorMessage: String? = null,
    val hasApiKey: Boolean = false,
    val modelId: String = SecureConfigStore.DEFAULT_GEMINI_MODEL_ID,
    val todayIso: String = LocalDate.now().toString(),
    val categories: List<String> = SecureConfigStore.DEFAULT_CHAT_CATEGORIES,
    val activeTab: GeminiChatTab = GeminiChatTab.ALL,
    val selectedCategoryFilter: String? = null,
) {
    val hasTodayMessages: Boolean
        get() = messages.any { it.dayIso == todayIso }
}

class GeminiChatViewModel(
    private val repository: RemainderrRepository,
    private val secureConfigStore: SecureConfigStore,
    private val geminiChatManager: GeminiChatManager,
) : ViewModel() {

    private val _uiState = MutableStateFlow(GeminiChatUiState())
    val uiState: StateFlow<GeminiChatUiState> = _uiState.asStateFlow()

    init {
        refreshConfig()
        viewModelScope.launch {
            repository.geminiChatMessages.collect { list ->
                val today = LocalDate.now(ZoneId.systemDefault()).toString()
                _uiState.update {
                    it.copy(
                        messages = list,
                        todayIso = today,
                    )
                }
            }
        }
    }

    fun refreshConfig() {
        val hasKey = secureConfigStore.getGeminiApiKey().isNotBlank()
        val model = secureConfigStore.getGeminiModelId()
        val categories = secureConfigStore.getChatCategories()
        val today = LocalDate.now(ZoneId.systemDefault()).toString()
        _uiState.update { state ->
            val validFilter = state.selectedCategoryFilter?.takeIf { filter ->
                categories.any { it.equals(filter, ignoreCase = true) }
            }
            state.copy(
                hasApiKey = hasKey,
                modelId = model,
                categories = categories,
                selectedCategoryFilter = validFilter,
                todayIso = today,
            )
        }
    }

    fun setTab(tab: GeminiChatTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun selectCategoryFilter(category: String?) {
        _uiState.update { it.copy(selectedCategoryFilter = category) }
    }

    fun onInputChanged(value: String) {
        _uiState.update { it.copy(inputText = value, errorMessage = null) }
    }

    fun onImageSelected(uri: Uri?) {
        _uiState.update { it.copy(selectedImageUri = uri, errorMessage = null) }
    }

    fun toggleWebSearch() {
        _uiState.update { it.copy(webSearchEnabled = !it.webSearchEnabled) }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun sendPrompt(overridePrompt: String? = null) {
        val current = _uiState.value
        if (current.isSending) return
        val prompt = (overridePrompt ?: current.inputText).trim()
        val imageUri = if (overridePrompt == null) current.selectedImageUri else null
        if (prompt.isBlank() && imageUri == null) return

        _uiState.update {
            it.copy(
                inputText = if (overridePrompt == null) "" else it.inputText,
                selectedImageUri = if (overridePrompt == null) null else it.selectedImageUri,
                isSending = true,
                errorMessage = null,
            )
        }

        viewModelScope.launch {
            val result = geminiChatManager.askQuestion(
                question = prompt,
                enableWebSearch = current.webSearchEnabled,
                imageUri = imageUri,
            )
            result.onSuccess {
                _uiState.update { it.copy(isSending = false) }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        inputText = if (it.inputText.isBlank()) prompt else it.inputText,
                        selectedImageUri = if (it.selectedImageUri == null) imageUri else it.selectedImageUri,
                        isSending = false,
                        errorMessage = err.message ?: "Failed to get Gemini response.",
                    )
                }
            }
        }
    }

    fun deleteMessage(id: String) {
        viewModelScope.launch {
            repository.deleteGeminiChatMessage(id)
        }
    }

    fun deleteTurnMessages(ids: List<String>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            ids.forEach { repository.deleteGeminiChatMessage(it) }
        }
    }

    fun clearTodayMessages() {
        val today = LocalDate.now(ZoneId.systemDefault()).toString()
        viewModelScope.launch {
            repository.deleteGeminiChatDay(today)
        }
    }

    class Factory(
        private val repository: RemainderrRepository,
        private val secureConfigStore: SecureConfigStore,
        private val geminiChatManager: GeminiChatManager,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return GeminiChatViewModel(repository, secureConfigStore, geminiChatManager) as T
        }
    }
}
