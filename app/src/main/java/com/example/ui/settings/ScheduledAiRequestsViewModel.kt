package com.example.ui.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.ScheduledAiRequestEntity
import com.example.data.local.ScheduledAiResultEntity
import com.example.data.local.SecureConfigStore
import com.example.data.repository.RemainderrRepository
import com.example.notifications.ScheduledAiCoordinator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

data class WeeklyAiDigestGroup(
    val weekLabel: String,
    val results: List<ScheduledAiResultEntity>,
)

data class ScheduledAiUiState(
    val requests: List<ScheduledAiRequestEntity> = emptyList(),
    val weeklyDigests: List<WeeklyAiDigestGroup> = emptyList(),
    val weeklyRunsUsed: Int = 0,
    val maxWeeklyRuns: Int = SecureConfigStore.MAX_SCHEDULED_AI_RUNS_PER_WEEK,
    val maxRequests: Int = SecureConfigStore.MAX_SCHEDULED_AI_REQUESTS,
    val isRunning: Boolean = false,
    val runningRequestId: String? = null,
    val statusMessage: String? = null,
    val isStatusError: Boolean = false,
    val isGeminiKeyConfigured: Boolean = false,
    val activeModelId: String = SecureConfigStore.DEFAULT_GEMINI_MODEL_ID,
)

class ScheduledAiRequestsViewModel(
    private val appContext: Context,
    private val repository: RemainderrRepository,
    private val secureConfigStore: SecureConfigStore,
) : ViewModel() {

    private val isRunning = MutableStateFlow(false)
    private val runningRequestId = MutableStateFlow<String?>(null)
    private val statusMessage = MutableStateFlow<String?>(null)
    private val isStatusError = MutableStateFlow(false)
    private val refreshTick = MutableStateFlow(0)

    private val opStateFlow = combine(
        isRunning,
        runningRequestId,
        statusMessage,
        isStatusError,
        refreshTick,
    ) { running, reqId, msg, isErr, _ ->
        OpState(
            isRunning = running,
            runningRequestId = reqId,
            statusMessage = msg,
            isStatusError = isErr,
        )
    }

    val uiState: StateFlow<ScheduledAiUiState> = combine(
        repository.scheduledAiRequests,
        repository.scheduledAiResults,
        opStateFlow,
    ) { requests, results, op ->
        val grouped = results
            .sortedByDescending { it.createdAt }
            .groupBy { it.weekLabel }
            .entries
            .sortedByDescending { entry -> entry.value.maxOfOrNull { it.createdAt } ?: 0L }
            .map { (weekLabel, items) ->
                WeeklyAiDigestGroup(weekLabel = weekLabel, results = items)
            }

        ScheduledAiUiState(
            requests = requests,
            weeklyDigests = grouped,
            weeklyRunsUsed = secureConfigStore.getScheduledAiRunTimestampsLast7Days().size,
            maxWeeklyRuns = SecureConfigStore.MAX_SCHEDULED_AI_RUNS_PER_WEEK,
            maxRequests = SecureConfigStore.MAX_SCHEDULED_AI_REQUESTS,
            isRunning = op.isRunning,
            runningRequestId = op.runningRequestId,
            statusMessage = op.statusMessage,
            isStatusError = op.isStatusError,
            isGeminiKeyConfigured = secureConfigStore.getGeminiApiKey().isNotBlank(),
            activeModelId = secureConfigStore.getGeminiModelId(),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ScheduledAiUiState(
            weeklyRunsUsed = secureConfigStore.getScheduledAiRunTimestampsLast7Days().size,
            isGeminiKeyConfigured = secureConfigStore.getGeminiApiKey().isNotBlank(),
            activeModelId = secureConfigStore.getGeminiModelId(),
        ),
    )

    fun refreshConfig() {
        refreshTick.value += 1
    }

    fun dismissStatus() {
        statusMessage.value = null
        isStatusError.value = false
    }

    fun addRequest(queryPrompt: String, frequency: String) {
        val clean = queryPrompt.trim()
        if (clean.isEmpty()) {
            setStatus("Enter a search request prompt first.", isError = true)
            return
        }
        viewModelScope.launch {
            val current = repository.getScheduledAiRequestsOnce()
            if (current.size >= SecureConfigStore.MAX_SCHEDULED_AI_REQUESTS) {
                setStatus(
                    "Limit reached: up to ${SecureConfigStore.MAX_SCHEDULED_AI_REQUESTS} scheduled requests allowed.",
                    isError = true,
                )
                return@launch
            }
            val normalizedFreq = if (frequency == ScheduledAiRequestEntity.FREQ_MONTHLY) {
                ScheduledAiRequestEntity.FREQ_MONTHLY
            } else {
                ScheduledAiRequestEntity.FREQ_WEEKLY
            }
            val now = System.currentTimeMillis()
            val entity = ScheduledAiRequestEntity(
                id = "sched_req_${UUID.randomUUID()}",
                queryPrompt = clean,
                frequency = normalizedFreq,
                isEnabled = true,
                lastRunAt = 0L,
                nextRunAt = now,
                createdAt = now,
            )
            repository.saveScheduledAiRequest(entity)
            refreshTick.value += 1
            setStatus("Scheduled search added.", isError = false)
        }
    }

    fun updateRequest(
        existing: ScheduledAiRequestEntity,
        queryPrompt: String,
        frequency: String,
    ) {
        val clean = queryPrompt.trim()
        if (clean.isEmpty()) {
            setStatus("Enter a search request prompt first.", isError = true)
            return
        }
        viewModelScope.launch {
            val normalizedFreq = if (frequency == ScheduledAiRequestEntity.FREQ_MONTHLY) {
                ScheduledAiRequestEntity.FREQ_MONTHLY
            } else {
                ScheduledAiRequestEntity.FREQ_WEEKLY
            }
            val updated = existing.copy(
                queryPrompt = clean,
                frequency = normalizedFreq,
            )
            repository.saveScheduledAiRequest(updated)
            refreshTick.value += 1
            setStatus("Scheduled search updated.", isError = false)
        }
    }

    fun toggleRequestEnabled(request: ScheduledAiRequestEntity) {
        viewModelScope.launch {
            repository.toggleScheduledAiRequestEnabled(request.id, request.isEnabled)
        }
    }

    fun deleteRequest(id: String) {
        viewModelScope.launch {
            repository.deleteScheduledAiRequest(id)
            setStatus("Scheduled search removed.", isError = false)
        }
    }

    fun runNow(requestId: String) {
        if (isRunning.value) return
        viewModelScope.launch {
            isRunning.value = true
            runningRequestId.value = requestId
            try {
                val res = ScheduledAiCoordinator.runSingleRequestNow(appContext, requestId)
                res.onSuccess {
                    setStatus("Digest generated & saved locally.", isError = false)
                }.onFailure { err ->
                    setStatus(err.message ?: "Failed to run scheduled search.", isError = true)
                }
            } finally {
                isRunning.value = false
                runningRequestId.value = null
                refreshTick.value += 1
            }
        }
    }

    fun runDueNow() {
        if (isRunning.value) return
        viewModelScope.launch {
            if (secureConfigStore.getGeminiApiKey().isBlank()) {
                setStatus("Save a Gemini API key in AI Config first.", isError = true)
                return@launch
            }
            isRunning.value = true
            runningRequestId.value = null
            try {
                val count = ScheduledAiCoordinator.runDueRequestsIfNeeded(appContext)
                if (count > 0) {
                    setStatus("Completed $count due scheduled digest(s).", isError = false)
                } else {
                    setStatus("No due requests right now or weekly run limit reached.", isError = false)
                }
            } finally {
                isRunning.value = false
                refreshTick.value += 1
            }
        }
    }

    fun deleteResult(id: String) {
        viewModelScope.launch {
            repository.deleteScheduledAiResult(id)
        }
    }

    fun clearAllResults() {
        viewModelScope.launch {
            repository.clearAllScheduledAiResults()
            setStatus("Saved digests cleared.", isError = false)
        }
    }

    private fun setStatus(message: String, isError: Boolean) {
        statusMessage.value = message
        isStatusError.value = isError
    }

    private data class OpState(
        val isRunning: Boolean,
        val runningRequestId: String?,
        val statusMessage: String?,
        val isStatusError: Boolean,
    )

    class Factory(
        private val appContext: Context,
        private val repository: RemainderrRepository,
        private val secureConfigStore: SecureConfigStore,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ScheduledAiRequestsViewModel(
                appContext.applicationContext,
                repository,
                secureConfigStore,
            ) as T
        }
    }
}
