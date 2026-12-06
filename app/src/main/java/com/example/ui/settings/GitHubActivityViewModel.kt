package com.example.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.GitHubCommitEntity
import com.example.data.local.GitHubDailySummaryEntity
import com.example.data.local.SecureConfigStore
import com.example.data.remote.GitHubActivityManager
import com.example.data.repository.RemainderrRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class GitHubActivityUiState(
    val hasPatConfigured: Boolean = false,
    val username: String = "",
    val hasGeminiKey: Boolean = false,
    val activeGeminiModelId: String = SecureConfigStore.DEFAULT_GEMINI_MODEL_ID,
    val lastSyncedAt: Long = 0L,
    val isFetching: Boolean = false,
    val isSummarizing: Boolean = false,
    val statusMessage: String? = null,
    val isStatusError: Boolean = false,
    val commits: List<GitHubCommitEntity> = emptyList(),
    val summaries: List<GitHubDailySummaryEntity> = emptyList(),
) {
    val unsummarizedCount: Int
        get() = commits.count { !it.isSummarized }
}

private data class GitHubInternalState(
    val hasPatConfigured: Boolean = false,
    val username: String = "",
    val hasGeminiKey: Boolean = false,
    val activeGeminiModelId: String = SecureConfigStore.DEFAULT_GEMINI_MODEL_ID,
    val lastSyncedAt: Long = 0L,
    val isFetching: Boolean = false,
    val isSummarizing: Boolean = false,
    val statusMessage: String? = null,
    val isStatusError: Boolean = false,
)

class GitHubActivityViewModel(
    private val repository: RemainderrRepository,
    private val secureConfigStore: SecureConfigStore,
    private val gitHubActivityManager: GitHubActivityManager,
) : ViewModel() {

    private val internalState = MutableStateFlow(readConfigState())

    val uiState: StateFlow<GitHubActivityUiState> = combine(
        internalState,
        repository.gitHubCommits,
        repository.gitHubDailySummaries,
    ) { internal, commits, summaries ->
        GitHubActivityUiState(
            hasPatConfigured = internal.hasPatConfigured,
            username = internal.username,
            hasGeminiKey = internal.hasGeminiKey,
            activeGeminiModelId = internal.activeGeminiModelId,
            lastSyncedAt = internal.lastSyncedAt,
            isFetching = internal.isFetching,
            isSummarizing = internal.isSummarizing,
            statusMessage = internal.statusMessage,
            isStatusError = internal.isStatusError,
            commits = commits,
            summaries = summaries,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = GitHubActivityUiState(),
    )

    private fun readConfigState(): GitHubInternalState = GitHubInternalState(
        hasPatConfigured = secureConfigStore.getGitHubToken().isNotBlank(),
        username = secureConfigStore.getGitHubUsername(),
        hasGeminiKey = secureConfigStore.getGeminiApiKey().isNotBlank(),
        activeGeminiModelId = secureConfigStore.getGeminiModelId(),
        lastSyncedAt = secureConfigStore.getLastGitHubSyncAt(),
    )

    fun refreshConfigSnapshot() {
        val current = internalState.value
        internalState.value = current.copy(
            hasPatConfigured = secureConfigStore.getGitHubToken().isNotBlank(),
            username = secureConfigStore.getGitHubUsername(),
            hasGeminiKey = secureConfigStore.getGeminiApiKey().isNotBlank(),
            activeGeminiModelId = secureConfigStore.getGeminiModelId(),
            lastSyncedAt = secureConfigStore.getLastGitHubSyncAt(),
        )
    }

    fun dismissStatus() {
        internalState.update { it.copy(statusMessage = null, isStatusError = false) }
    }

    fun autoFetchCommitsSilently() {
        val token = secureConfigStore.getGitHubToken().trim()
        if (token.isEmpty()) return
        val current = internalState.value
        if (current.isFetching || current.isSummarizing) return

        val now = System.currentTimeMillis()
        val fifteenMinutesMs = 15L * 60L * 1000L
        val lastRunAt = maxOf(
            secureConfigStore.getLastGitHubSyncAt(),
            secureConfigStore.getLastAutoGitHubAttemptAt(),
        )
        if (now - lastRunAt < fifteenMinutesMs) return

        secureConfigStore.setLastAutoGitHubAttemptAt(now)
        val daysBack = if (secureConfigStore.getLastGitHubSyncAt() == 0L) {
            GitHubActivityManager.DEFAULT_SYNC_DAYS
        } else {
            GitHubActivityManager.AUTO_SYNC_DAYS
        }

        internalState.update { it.copy(isFetching = true) }
        viewModelScope.launch {
            val fetchRes = gitHubActivityManager.fetchRecentCommits(daysBack = daysBack)
            if (fetchRes.isSuccess) {
                val hasGemini = secureConfigStore.getGeminiApiKey().isNotBlank()
                if (hasGemini) {
                    gitHubActivityManager.summarizeUnsummarizedDays(forceRegenerateAll = false)
                }
                internalState.update {
                    it.copy(
                        isFetching = false,
                        hasPatConfigured = true,
                        username = secureConfigStore.getGitHubUsername(),
                        lastSyncedAt = secureConfigStore.getLastGitHubSyncAt(),
                    )
                }
            } else {
                internalState.update { it.copy(isFetching = false) }
            }
        }
    }

    fun fetchNow() {
        refreshConfigSnapshot()
        val current = internalState.value
        if (!current.hasPatConfigured) {
            internalState.update {
                it.copy(
                    statusMessage = "Add your GitHub Personal Access Token in Settings first.",
                    isStatusError = true,
                )
            }
            return
        }
        if (current.isFetching || current.isSummarizing) return

        internalState.update {
            it.copy(isFetching = true, statusMessage = null, isStatusError = false)
        }
        viewModelScope.launch {
            val res = gitHubActivityManager.fetchRecentCommits(daysBack = GitHubActivityManager.DEFAULT_SYNC_DAYS)
            res.onSuccess { fetched ->
                var summaryNote = ""
                var summaryErr: String? = null
                if (secureConfigStore.getGeminiApiKey().isNotBlank()) {
                    val sumRes = gitHubActivityManager.summarizeUnsummarizedDays(forceRegenerateAll = false)
                    sumRes.onSuccess { summarized ->
                        if (summarized.daysSummarized > 0) {
                            summaryNote = " Summarized ${summarized.daysSummarized} day(s)."
                        }
                    }.onFailure { err ->
                        summaryErr = err.message
                    }
                }
                val baseMsg = if (fetched.fetchedCommitsCount == 0) {
                    "Checked last ${fetched.daysScanned} days for @${fetched.username}. No new commits found."
                } else {
                    "Synced ${fetched.fetchedCommitsCount} commit(s) across ${fetched.activeReposCount} repo(s)."
                }
                internalState.update {
                    it.copy(
                        isFetching = false,
                        username = fetched.username,
                        lastSyncedAt = secureConfigStore.getLastGitHubSyncAt(),
                        statusMessage = if (summaryErr != null) "$baseMsg Summary note: $summaryErr" else "$baseMsg$summaryNote",
                        isStatusError = false,
                    )
                }
            }.onFailure { err ->
                internalState.update {
                    it.copy(
                        isFetching = false,
                        statusMessage = err.message ?: "Failed to fetch GitHub commits.",
                        isStatusError = true,
                    )
                }
            }
        }
    }

    fun summarizeCommitsNow() {
        refreshConfigSnapshot()
        val current = uiState.value
        if (current.isSummarizing || current.isFetching) return
        if (!current.hasGeminiKey) {
            internalState.update {
                it.copy(
                    statusMessage = "Save a Gemini API key in Settings -> AI Config first.",
                    isStatusError = true,
                )
            }
            return
        }
        if (current.commits.isEmpty()) {
            internalState.update {
                it.copy(
                    statusMessage = "Fetch GitHub commits first.",
                    isStatusError = false,
                )
            }
            return
        }

        val forceAll = current.unsummarizedCount == 0
        internalState.update {
            it.copy(isSummarizing = true, statusMessage = null, isStatusError = false)
        }
        viewModelScope.launch {
            val res = gitHubActivityManager.summarizeUnsummarizedDays(forceRegenerateAll = forceAll)
            res.onSuccess { result ->
                internalState.update {
                    it.copy(
                        isSummarizing = false,
                        statusMessage = if (result.daysSummarized > 0) {
                            "Generated daily summaries for ${result.daysSummarized} day(s) (${result.commitsSummarized} commits)."
                        } else {
                            "All daily GitHub summaries are up to date."
                        },
                        isStatusError = false,
                    )
                }
            }.onFailure { err ->
                internalState.update {
                    it.copy(
                        isSummarizing = false,
                        statusMessage = err.message ?: "Unable to summarize GitHub commits.",
                        isStatusError = true,
                    )
                }
            }
        }
    }

    fun deleteSummary(id: String) {
        viewModelScope.launch {
            repository.deleteGitHubDailySummary(id)
        }
    }

    fun deleteCommit(id: String) {
        viewModelScope.launch {
            repository.deleteGitHubCommit(id)
        }
    }

    fun clearAllSummaries() {
        viewModelScope.launch {
            repository.clearAllGitHubDailySummaries()
            internalState.update {
                it.copy(statusMessage = "Cleared all GitHub daily summaries.", isStatusError = false)
            }
        }
    }

    fun clearAllCommits() {
        viewModelScope.launch {
            repository.clearAllGitHubCommits()
            internalState.update {
                it.copy(statusMessage = "Cleared stored raw commit data.", isStatusError = false)
            }
        }
    }

    class Factory(
        private val repository: RemainderrRepository,
        private val secureConfigStore: SecureConfigStore,
        private val gitHubActivityManager: GitHubActivityManager,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return GitHubActivityViewModel(repository, secureConfigStore, gitHubActivityManager) as T
        }
    }
}
