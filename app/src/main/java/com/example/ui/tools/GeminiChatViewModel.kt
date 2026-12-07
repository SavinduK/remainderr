package com.example.ui.tools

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

data class GeminiChatUiState(
    val messages: List<GeminiChatMessageEntity> = emptyList(),
    val inputText: String = "",
    val isSending: Boolean = false,
    val webSearchEnabled: Boolean = false,
    val errorMessage: String? = null,
    val hasApiKey: Boolean = false,
    val modelId: String = SecureConfigStore.DEFAULT_GEMINI_MODEL_ID,
    val todayIso: String = LocalDate.now().toString(),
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
        val today = LocalDate.now(ZoneId.systemDefault()).toString()
        _uiState.update {
            it.copy(
                hasApiKey = hasKey,
                modelId = model,
                todayIso = today,
            )
        }
    }

    fun onInputChanged(value: String) {
        _uiState.update { it.copy(inputText = value, errorMessage = null) }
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
        if (prompt.isBlank()) return

        _uiState.update {
            it.copy(
                inputText = if (overridePrompt == null) "" else it.inputText,
                isSending = true,
                errorMessage = null,
            )
        }

        viewModelScope.launch {
            val result = geminiChatManager.askQuestion(
                question = prompt,
                enableWebSearch = current.webSearchEnabled,
            )
            result.onSuccess {
                _uiState.update { it.copy(isSending = false) }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        inputText = if (it.inputText.isBlank()) prompt else it.inputText,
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
