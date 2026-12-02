package com.example.ui.settings

import android.app.Activity
import android.content.Intent
import android.content.IntentSender
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.EmailBatchSummaryEntity
import com.example.data.local.SecureConfigStore
import com.example.data.local.TrackedEmailMessageEntity
import com.example.data.local.TrackedEmailRuleEntity
import com.example.data.remote.GmailTrackingManager
import com.example.data.repository.RemainderrRepository
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

enum class GmailAction {
    CONNECT,
    FETCH_EMAILS,
}

private data class EmailTrackingOpState(
    val connectedEmail: String = "",
    val lastSyncAt: Long = 0L,
    val activeGeminiModelId: String = SecureConfigStore.DEFAULT_GEMINI_MODEL_ID,
    val isGeminiKeyConfigured: Boolean = false,
    val isFetchingEmails: Boolean = false,
    val isSummarizing: Boolean = false,
    val pendingAction: GmailAction? = null,
    val pendingResolution: IntentSender? = null,
    val statusMessage: String? = null,
    val isStatusError: Boolean = false,
)

data class EmailTrackingUiState(
    val rules: List<TrackedEmailRuleEntity> = emptyList(),
    val emails: List<TrackedEmailMessageEntity> = emptyList(),
    val summaries: List<EmailBatchSummaryEntity> = emptyList(),
    val connectedEmail: String = "",
    val lastSyncAt: Long = 0L,
    val activeGeminiModelId: String = SecureConfigStore.DEFAULT_GEMINI_MODEL_ID,
    val isGeminiKeyConfigured: Boolean = false,
    val isFetchingEmails: Boolean = false,
    val isSummarizing: Boolean = false,
    val pendingResolution: IntentSender? = null,
    val statusMessage: String? = null,
    val isStatusError: Boolean = false,
) {
    val isConnected: Boolean
        get() = connectedEmail.isNotBlank()
}

class EmailTrackingViewModel(
    private val repository: RemainderrRepository,
    private val secureConfigStore: SecureConfigStore,
    private val gmailTrackingManager: GmailTrackingManager,
) : ViewModel() {

    private val opState = MutableStateFlow(
        EmailTrackingOpState(
            connectedEmail = secureConfigStore.getGmailEmail(),
            lastSyncAt = secureConfigStore.getLastEmailSyncAt(),
            activeGeminiModelId = secureConfigStore.getGeminiModelId(),
            isGeminiKeyConfigured = secureConfigStore.getGeminiApiKey().isNotBlank(),
        ),
    )

    val uiState: StateFlow<EmailTrackingUiState> = combine(
        repository.trackedEmailRules,
        repository.trackedEmails,
        repository.emailBatchSummaries,
        opState,
    ) { rules, emails, summaries, op ->
        EmailTrackingUiState(
            rules = rules,
            emails = emails,
            summaries = summaries,
            connectedEmail = op.connectedEmail,
            lastSyncAt = op.lastSyncAt,
            activeGeminiModelId = op.activeGeminiModelId,
            isGeminiKeyConfigured = op.isGeminiKeyConfigured,
            isFetchingEmails = op.isFetchingEmails,
            isSummarizing = op.isSummarizing,
            pendingResolution = op.pendingResolution,
            statusMessage = op.statusMessage,
            isStatusError = op.isStatusError,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = EmailTrackingUiState(
            connectedEmail = secureConfigStore.getGmailEmail(),
            lastSyncAt = secureConfigStore.getLastEmailSyncAt(),
            activeGeminiModelId = secureConfigStore.getGeminiModelId(),
            isGeminiKeyConfigured = secureConfigStore.getGeminiApiKey().isNotBlank(),
        ),
    )

    fun refreshConfigSnapshot() {
        opState.update {
            it.copy(
                connectedEmail = secureConfigStore.getGmailEmail(),
                lastSyncAt = secureConfigStore.getLastEmailSyncAt(),
                activeGeminiModelId = secureConfigStore.getGeminiModelId(),
                isGeminiKeyConfigured = secureConfigStore.getGeminiApiKey().isNotBlank(),
            )
        }
    }

    fun addTrackedEmail(emailRaw: String, labelRaw: String): Boolean {
        val cleanEmail = emailRaw.trim().lowercase(Locale.US)
        if (!GmailTrackingManager.isValidEmail(cleanEmail)) {
            opState.update {
                it.copy(
                    statusMessage = "Enter a valid email address.",
                    isStatusError = true,
                )
            }
            return false
        }
        val duplicate = uiState.value.rules.any {
            it.emailAddress.equals(cleanEmail, ignoreCase = true)
        }
        if (duplicate) {
            opState.update {
                it.copy(
                    statusMessage = "$cleanEmail is already tracked.",
                    isStatusError = false,
                )
            }
            return true
        }

        viewModelScope.launch {
            repository.saveTrackedEmailRule(
                TrackedEmailRuleEntity(
                    id = UUID.randomUUID().toString(),
                    emailAddress = cleanEmail,
                    label = labelRaw.trim(),
                    isEnabled = true,
                ),
            )
            opState.update {
                it.copy(
                    statusMessage = "Added tracked email: $cleanEmail",
                    isStatusError = false,
                )
            }
        }
        return true
    }

    fun toggleTrackedEmail(rule: TrackedEmailRuleEntity) {
        viewModelScope.launch {
            repository.toggleTrackedEmailRule(rule.id, rule.isEnabled)
        }
    }

    fun deleteTrackedEmailRule(ruleId: String) {
        viewModelScope.launch {
            repository.deleteTrackedEmailRule(ruleId)
        }
    }

    fun deleteStoredEmail(emailId: String) {
        viewModelScope.launch {
            repository.deleteTrackedEmail(emailId)
        }
    }

    fun clearAllStoredEmails() {
        viewModelScope.launch {
            repository.clearAllTrackedEmails()
            opState.update {
                it.copy(
                    statusMessage = "Cleared stored email data.",
                    isStatusError = false,
                )
            }
        }
    }

    fun deleteSummary(summaryId: String) {
        viewModelScope.launch {
            repository.deleteEmailBatchSummary(summaryId)
        }
    }

    fun clearAllSummaries() {
        viewModelScope.launch {
            repository.clearAllEmailBatchSummaries()
            opState.update {
                it.copy(
                    statusMessage = "Cleared email summaries.",
                    isStatusError = false,
                )
            }
        }
    }

    fun startGmailAction(activity: Activity, action: GmailAction) {
        if (opState.value.isFetchingEmails || opState.value.isSummarizing) return
        opState.update {
            it.copy(
                isFetchingEmails = true,
                pendingAction = action,
                statusMessage = null,
                isStatusError = false,
            )
        }
        viewModelScope.launch {
            val authResult = runCatching { gmailTrackingManager.requestAuthorization(activity) }
            authResult.onSuccess { result ->
                if (result.hasResolution() && result.pendingIntent != null) {
                    opState.update {
                        it.copy(
                            isFetchingEmails = false,
                            pendingResolution = result.pendingIntent!!.intentSender,
                        )
                    }
                } else {
                    val token = result.accessToken
                    if (!token.isNullOrBlank()) {
                        executeGmailAction(token, action)
                    } else {
                        opState.update {
                            it.copy(
                                isFetchingEmails = false,
                                pendingAction = null,
                                statusMessage = "Unable to obtain Gmail access token.",
                                isStatusError = true,
                            )
                        }
                    }
                }
            }.onFailure { err ->
                opState.update {
                    it.copy(
                        isFetchingEmails = false,
                        pendingAction = null,
                        statusMessage = err.message ?: "Gmail authorization failed.",
                        isStatusError = true,
                    )
                }
            }
        }
    }

    fun consumeResolution() {
        opState.update { it.copy(pendingResolution = null) }
    }

    fun handleAuthorizationIntentResult(activity: Activity, resultCode: Int, data: Intent?) {
        val action = opState.value.pendingAction ?: GmailAction.FETCH_EMAILS
        if (data == null && resultCode != Activity.RESULT_OK) {
            opState.update {
                it.copy(
                    isFetchingEmails = false,
                    pendingAction = null,
                    statusMessage = "Gmail sign-in was canceled.",
                    isStatusError = true,
                )
            }
            return
        }

        opState.update { it.copy(isFetchingEmails = true) }
        viewModelScope.launch {
            val result = runCatching {
                gmailTrackingManager.getAuthorizationResultFromIntent(activity, data)
            }
            result.onSuccess { authResult ->
                val token = authResult.accessToken
                if (!token.isNullOrBlank()) {
                    executeGmailAction(token, action)
                } else {
                    opState.update {
                        it.copy(
                            isFetchingEmails = false,
                            pendingAction = null,
                            statusMessage = "Gmail sign-in did not return an access token.",
                            isStatusError = true,
                        )
                    }
                }
            }.onFailure { err ->
                val message = when (err) {
                    is ApiException -> when (err.statusCode) {
                        CommonStatusCodes.CANCELED -> "Gmail sign-in was canceled."
                        CommonStatusCodes.NETWORK_ERROR -> "Network error during Gmail sign-in."
                        else -> "Gmail authorization failed (code ${err.statusCode})."
                    }
                    else -> err.message ?: "Could not complete Gmail sign-in."
                }
                opState.update {
                    it.copy(
                        isFetchingEmails = false,
                        pendingAction = null,
                        statusMessage = message,
                        isStatusError = true,
                    )
                }
            }
        }
    }

    private suspend fun executeGmailAction(accessToken: String, action: GmailAction) {
        when (action) {
            GmailAction.CONNECT -> {
                val res = gmailTrackingManager.refreshAccountInfo(accessToken)
                res.onSuccess { email ->
                    opState.update {
                        it.copy(
                            connectedEmail = email.ifBlank { secureConfigStore.getGmailEmail() },
                            isFetchingEmails = false,
                            pendingAction = null,
                            statusMessage = "Connected Gmail${if (email.isNotBlank()) " as $email" else ""}.",
                            isStatusError = false,
                        )
                    }
                }.onFailure { err ->
                    opState.update {
                        it.copy(
                            isFetchingEmails = false,
                            pendingAction = null,
                            statusMessage = err.message ?: "Failed to read Gmail account info.",
                            isStatusError = true,
                        )
                    }
                }
            }

            GmailAction.FETCH_EMAILS -> {
                val res = gmailTrackingManager.fetchEmailsForTrackedRules(accessToken)
                res.onSuccess { fetchRes ->
                    opState.update {
                        it.copy(
                            connectedEmail = fetchRes.connectedEmail,
                            lastSyncAt = fetchRes.syncedAt,
                            isFetchingEmails = false,
                            pendingAction = null,
                            statusMessage = if (fetchRes.newlyStoredCount > 0) {
                                "Fetched ${fetchRes.newlyStoredCount} new email(s) (${fetchRes.totalStoredCount} stored)."
                            } else {
                                "Up to date (${fetchRes.totalStoredCount} stored email(s))."
                            },
                            isStatusError = false,
                        )
                    }
                }.onFailure { err ->
                    opState.update {
                        it.copy(
                            isFetchingEmails = false,
                            pendingAction = null,
                            statusMessage = err.message ?: "Failed to fetch emails from Gmail.",
                            isStatusError = true,
                        )
                    }
                }
            }
        }
    }

    fun disconnectGmail() {
        gmailTrackingManager.disconnect()
        opState.update {
            it.copy(
                connectedEmail = "",
                lastSyncAt = 0L,
                pendingAction = null,
                statusMessage = "Gmail account disconnected.",
                isStatusError = false,
            )
        }
    }

    fun summarize14DayBatches() {
        if (opState.value.isSummarizing || opState.value.isFetchingEmails) return
        opState.update {
            it.copy(
                isSummarizing = true,
                statusMessage = null,
                isStatusError = false,
            )
        }
        viewModelScope.launch {
            val res = gmailTrackingManager.summarizeIn14DayBatches()
            res.onSuccess { summaryRes ->
                opState.update {
                    it.copy(
                        isSummarizing = false,
                        statusMessage = "Generated ${summaryRes.batchesGenerated} 14-day summary batch(es) from ${summaryRes.totalEmailsProcessed} email(s) using ${summaryRes.modelId}.",
                        isStatusError = false,
                    )
                }
            }.onFailure { err ->
                opState.update {
                    it.copy(
                        isSummarizing = false,
                        statusMessage = err.message ?: "Failed to summarize email batches.",
                        isStatusError = true,
                    )
                }
            }
        }
    }

    fun dismissStatus() {
        opState.update { it.copy(statusMessage = null, isStatusError = false) }
    }

    class Factory(
        private val repository: RemainderrRepository,
        private val secureConfigStore: SecureConfigStore,
        private val gmailTrackingManager: GmailTrackingManager,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return EmailTrackingViewModel(repository, secureConfigStore, gmailTrackingManager) as T
        }
    }
}
