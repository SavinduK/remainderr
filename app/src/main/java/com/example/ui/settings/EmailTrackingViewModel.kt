package com.example.ui.settings

import android.app.Activity
import android.content.Intent
import android.content.IntentSender
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.EmailBatchSummaryEntity
import com.example.data.local.SecureConfigStore
import com.example.data.local.SignedInGmailAccount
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
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import java.util.UUID

enum class GmailAction {
    CONNECT,
    FETCH_EMAILS,
}

private data class EmailTrackingOpState(
    val signedInAccounts: List<SignedInGmailAccount> = emptyList(),
    val lastSyncAt: Long = 0L,
    val activeGeminiModelId: String = SecureConfigStore.DEFAULT_GEMINI_MODEL_ID,
    val isGeminiKeyConfigured: Boolean = false,
    val isFetchingEmails: Boolean = false,
    val isSummarizing: Boolean = false,
    val activeSyncAccount: String? = null,
    val pendingAction: GmailAction? = null,
    val pendingAccountEmail: String? = null,
    val pendingResolution: IntentSender? = null,
    val statusMessage: String? = null,
    val isStatusError: Boolean = false,
)

data class EmailTrackingUiState(
    val rules: List<TrackedEmailRuleEntity> = emptyList(),
    val emails: List<TrackedEmailMessageEntity> = emptyList(),
    val summaries: List<EmailBatchSummaryEntity> = emptyList(),
    val signedInAccounts: List<SignedInGmailAccount> = emptyList(),
    val lastSyncAt: Long = 0L,
    val activeGeminiModelId: String = SecureConfigStore.DEFAULT_GEMINI_MODEL_ID,
    val isGeminiKeyConfigured: Boolean = false,
    val isFetchingEmails: Boolean = false,
    val isSummarizing: Boolean = false,
    val activeSyncAccount: String? = null,
    val pendingResolution: IntentSender? = null,
    val statusMessage: String? = null,
    val isStatusError: Boolean = false,
) {
    val isConnected: Boolean
        get() = signedInAccounts.isNotEmpty()

    val unsummarizedCount: Int
        get() {
            val existingDayIds = summaries.map { it.id }.toSet()
            val zone = ZoneId.systemDefault()
            return emails.count { mail ->
                if (!mail.isSummarized) return@count true
                val mailDate = Instant.ofEpochMilli(mail.receivedAt).atZone(zone).toLocalDate()
                "email_day_$mailDate" !in existingDayIds
            }
        }
}

class EmailTrackingViewModel(
    private val repository: RemainderrRepository,
    private val secureConfigStore: SecureConfigStore,
    private val gmailTrackingManager: GmailTrackingManager,
) : ViewModel() {

    private val opState = MutableStateFlow(
        EmailTrackingOpState(
            signedInAccounts = secureConfigStore.getGmailAccounts(),
            lastSyncAt = secureConfigStore.getLastEmailSyncAt(),
            activeGeminiModelId = secureConfigStore.getGeminiModelId(),
            isGeminiKeyConfigured = secureConfigStore.getGeminiApiKey().isNotBlank(),
        ),
    )

    private val pendingFetchQueue = mutableListOf<String>()
    private var batchNewCount = 0
    private var batchTotalStored = 0
    private val batchSyncedAccounts = mutableListOf<String>()
    private val batchErrors = mutableListOf<String>()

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
            signedInAccounts = op.signedInAccounts,
            lastSyncAt = op.lastSyncAt,
            activeGeminiModelId = op.activeGeminiModelId,
            isGeminiKeyConfigured = op.isGeminiKeyConfigured,
            isFetchingEmails = op.isFetchingEmails,
            isSummarizing = op.isSummarizing,
            activeSyncAccount = op.activeSyncAccount,
            pendingResolution = op.pendingResolution,
            statusMessage = op.statusMessage,
            isStatusError = op.isStatusError,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = EmailTrackingUiState(
            signedInAccounts = secureConfigStore.getGmailAccounts(),
            lastSyncAt = secureConfigStore.getLastEmailSyncAt(),
            activeGeminiModelId = secureConfigStore.getGeminiModelId(),
            isGeminiKeyConfigured = secureConfigStore.getGeminiApiKey().isNotBlank(),
        ),
    )

    init {
        if (!secureConfigStore.isEmailDailyV2Migrated()) {
            viewModelScope.launch {
                repository.clearAllEmailBatchSummaries()
                secureConfigStore.setEmailDailyV2Migrated(true)
            }
        }
    }

    fun refreshConfigSnapshot() {
        opState.update {
            it.copy(
                signedInAccounts = secureConfigStore.getGmailAccounts(),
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
                    statusMessage = "$cleanEmail is already in filters.",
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
                    statusMessage = "Added sender filter: $cleanEmail",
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

    fun toggleSignedInAccount(account: SignedInGmailAccount) {
        val updated = secureConfigStore.setGmailAccountEnabled(account.email, !account.isEnabled)
        opState.update { it.copy(signedInAccounts = updated) }
    }

    fun disconnectSignedInAccount(email: String) {
        val updated = gmailTrackingManager.disconnectAccount(email)
        opState.update {
            it.copy(
                signedInAccounts = updated,
                lastSyncAt = secureConfigStore.getLastEmailSyncAt(),
                statusMessage = "Removed $email from tracked accounts.",
                isStatusError = false,
            )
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

    fun connectPickedAccount(activity: Activity, accountEmail: String) {
        if (opState.value.isFetchingEmails || opState.value.isSummarizing) return
        val cleanEmail = accountEmail.trim()
        if (!GmailTrackingManager.isValidEmail(cleanEmail)) {
            opState.update {
                it.copy(
                    statusMessage = "Selected account does not have a valid email address.",
                    isStatusError = true,
                )
            }
            return
        }

        opState.update {
            it.copy(
                isFetchingEmails = true,
                activeSyncAccount = cleanEmail,
                pendingAction = GmailAction.CONNECT,
                pendingAccountEmail = cleanEmail,
                statusMessage = null,
                isStatusError = false,
            )
        }

        viewModelScope.launch {
            val authResult = runCatching {
                gmailTrackingManager.requestAuthorization(activity, cleanEmail)
            }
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
                        completeConnect(token, cleanEmail)
                    } else {
                        opState.update {
                            it.copy(
                                isFetchingEmails = false,
                                activeSyncAccount = null,
                                pendingAction = null,
                                pendingAccountEmail = null,
                                statusMessage = "Unable to obtain Gmail access token for $cleanEmail.",
                                isStatusError = true,
                            )
                        }
                    }
                }
            }.onFailure { err ->
                opState.update {
                    it.copy(
                        isFetchingEmails = false,
                        activeSyncAccount = null,
                        pendingAction = null,
                        pendingAccountEmail = null,
                        statusMessage = err.message ?: "Gmail authorization failed for $cleanEmail.",
                        isStatusError = true,
                    )
                }
            }
        }
    }

    fun autoFetchEmailsSilently(activity: Activity) {
        val current = opState.value
        if (current.isFetchingEmails || current.isSummarizing) return

        val enabledAccounts = secureConfigStore.getGmailAccounts()
            .filter { it.isEnabled }
            .map { it.email }
        if (enabledAccounts.isEmpty()) return

        val now = System.currentTimeMillis()
        val thirtyMinutesMillis = 30L * 60L * 1000L
        val lastRunAt = maxOf(
            secureConfigStore.getLastEmailSyncAt(),
            secureConfigStore.getLastAutoEmailAttemptAt(),
        )
        if (now - lastRunAt < thirtyMinutesMillis) return

        secureConfigStore.setLastAutoEmailAttemptAt(now)
        viewModelScope.launch {
            var syncedAny = false
            for (accountEmail in enabledAccounts) {
                val authResult = runCatching {
                    gmailTrackingManager.requestAuthorization(activity, accountEmail)
                }.getOrNull() ?: continue
                val token = authResult.accessToken
                if (!authResult.hasResolution() && !token.isNullOrBlank()) {
                    val fetchRes = runCatching {
                        gmailTrackingManager.fetchEmailsForAccount(token, accountEmail)
                    }.getOrNull()
                    if (fetchRes?.isSuccess == true) {
                        syncedAny = true
                    }
                }
            }
            if (syncedAny) {
                opState.update {
                    it.copy(
                        signedInAccounts = secureConfigStore.getGmailAccounts(),
                        lastSyncAt = secureConfigStore.getLastEmailSyncAt(),
                    )
                }
            }
        }
    }

    fun fetchEmailsAcrossEnabledAccounts(activity: Activity) {
        if (opState.value.isFetchingEmails || opState.value.isSummarizing) return
        val enabledAccounts = secureConfigStore.getGmailAccounts()
            .filter { it.isEnabled }
            .map { it.email }

        if (enabledAccounts.isEmpty()) {
            opState.update {
                it.copy(
                    statusMessage = "Sign in with and enable at least one Gmail account first.",
                    isStatusError = true,
                )
            }
            return
        }

        pendingFetchQueue.clear()
        pendingFetchQueue.addAll(enabledAccounts)
        batchNewCount = 0
        batchTotalStored = uiState.value.emails.size
        batchSyncedAccounts.clear()
        batchErrors.clear()

        viewModelScope.launch {
            processNextFetchAccount(activity)
        }
    }

    private suspend fun processNextFetchAccount(activity: Activity) {
        if (pendingFetchQueue.isEmpty()) {
            val msg = buildFetchBatchMessage()
            opState.update {
                it.copy(
                    signedInAccounts = secureConfigStore.getGmailAccounts(),
                    lastSyncAt = secureConfigStore.getLastEmailSyncAt(),
                    isFetchingEmails = false,
                    activeSyncAccount = null,
                    pendingAction = null,
                    pendingAccountEmail = null,
                    statusMessage = msg,
                    isStatusError = batchSyncedAccounts.isEmpty() && batchErrors.isNotEmpty(),
                )
            }
            return
        }

        val nextAccount = pendingFetchQueue.removeAt(0)
        opState.update {
            it.copy(
                isFetchingEmails = true,
                activeSyncAccount = nextAccount,
                pendingAction = GmailAction.FETCH_EMAILS,
                pendingAccountEmail = nextAccount,
                statusMessage = null,
                isStatusError = false,
            )
        }

        val authResult = runCatching {
            gmailTrackingManager.requestAuthorization(activity, nextAccount)
        }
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
                    executeFetchForAccount(token, nextAccount)
                    processNextFetchAccount(activity)
                } else {
                    batchErrors.add("$nextAccount: no access token")
                    processNextFetchAccount(activity)
                }
            }
        }.onFailure { err ->
            batchErrors.add("$nextAccount: ${err.message ?: "auth failed"}")
            processNextFetchAccount(activity)
        }
    }

    fun consumeResolution() {
        opState.update { it.copy(pendingResolution = null) }
    }

    fun handleAuthorizationIntentResult(activity: Activity, resultCode: Int, data: Intent?) {
        val action = opState.value.pendingAction ?: GmailAction.CONNECT
        val expectedEmail = opState.value.pendingAccountEmail

        if (data == null && resultCode != Activity.RESULT_OK) {
            if (action == GmailAction.FETCH_EMAILS) {
                expectedEmail?.let { batchErrors.add("$it: sign-in canceled") }
                viewModelScope.launch { processNextFetchAccount(activity) }
            } else {
                opState.update {
                    it.copy(
                        isFetchingEmails = false,
                        activeSyncAccount = null,
                        pendingAction = null,
                        pendingAccountEmail = null,
                        statusMessage = "Gmail sign-in was canceled.",
                        isStatusError = true,
                    )
                }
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
                    when (action) {
                        GmailAction.CONNECT -> completeConnect(token, expectedEmail)
                        GmailAction.FETCH_EMAILS -> {
                            executeFetchForAccount(token, expectedEmail)
                            processNextFetchAccount(activity)
                        }
                    }
                } else {
                    if (action == GmailAction.FETCH_EMAILS) {
                        expectedEmail?.let { batchErrors.add("$it: missing token") }
                        processNextFetchAccount(activity)
                    } else {
                        opState.update {
                            it.copy(
                                isFetchingEmails = false,
                                activeSyncAccount = null,
                                pendingAction = null,
                                pendingAccountEmail = null,
                                statusMessage = "Gmail sign-in did not return an access token.",
                                isStatusError = true,
                            )
                        }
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
                if (action == GmailAction.FETCH_EMAILS) {
                    batchErrors.add("${expectedEmail ?: "account"}: $message")
                    processNextFetchAccount(activity)
                } else {
                    opState.update {
                        it.copy(
                            isFetchingEmails = false,
                            activeSyncAccount = null,
                            pendingAction = null,
                            pendingAccountEmail = null,
                            statusMessage = message,
                            isStatusError = true,
                        )
                    }
                }
            }
        }
    }

    private suspend fun completeConnect(accessToken: String, expectedEmail: String?) {
        val res = gmailTrackingManager.refreshAccountInfo(accessToken, expectedEmail)
        res.onSuccess { email ->
            val updatedAccounts = secureConfigStore.getGmailAccounts()
            opState.update {
                it.copy(
                    signedInAccounts = updatedAccounts,
                    isFetchingEmails = false,
                    activeSyncAccount = null,
                    pendingAction = null,
                    pendingAccountEmail = null,
                    statusMessage = if (email.isNotBlank()) {
                        "Signed in as $email."
                    } else {
                        "Connected Gmail account."
                    },
                    isStatusError = false,
                )
            }
        }.onFailure { err ->
            opState.update {
                it.copy(
                    isFetchingEmails = false,
                    activeSyncAccount = null,
                    pendingAction = null,
                    pendingAccountEmail = null,
                    statusMessage = err.message ?: "Failed to read Gmail account info.",
                    isStatusError = true,
                )
            }
        }
    }

    private suspend fun executeFetchForAccount(accessToken: String, expectedEmail: String?) {
        val res = gmailTrackingManager.fetchEmailsForAccount(accessToken, expectedEmail)
        res.onSuccess { fetchRes ->
            batchNewCount += fetchRes.newlyStoredCount
            batchTotalStored = fetchRes.totalStoredCount
            batchSyncedAccounts.add(fetchRes.connectedEmail)
        }.onFailure { err ->
            val label = expectedEmail ?: "account"
            batchErrors.add("$label: ${err.message ?: "fetch failed"}")
        }
    }

    private fun buildFetchBatchMessage(): String {
        val syncedPart = if (batchSyncedAccounts.isNotEmpty()) {
            if (batchNewCount > 0) {
                "Synced ${batchSyncedAccounts.size} account(s): fetched $batchNewCount new email(s) ($batchTotalStored stored)."
            } else {
                "Synced ${batchSyncedAccounts.size} account(s): up to date ($batchTotalStored stored)."
            }
        } else {
            "No accounts synced."
        }
        return if (batchErrors.isEmpty()) {
            syncedPart
        } else {
            "$syncedPart Failed: ${batchErrors.joinToString("; ")}"
        }
    }

    fun reportUiError(message: String) {
        opState.update {
            it.copy(
                statusMessage = message,
                isStatusError = true,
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
                        statusMessage = "Updated ${summaryRes.batchesGenerated} email summary card(s) (${summaryRes.totalEmailsProcessed} email(s)).",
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
