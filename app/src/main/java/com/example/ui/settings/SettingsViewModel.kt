package com.example.ui.settings

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.DiaryEntryModel
import com.example.data.local.DiaryFileStore
import com.example.data.local.SecureConfigStore
import com.example.data.remote.GitHubActivityManager
import com.example.data.remote.GoogleDriveSyncManager
import com.example.data.repository.RemainderrRepository
import com.example.notifications.GeminiModelOption
import com.example.notifications.GeminiNotificationSummarizer
import com.example.widget.AppUsageSnapshot
import com.example.widget.AppUsageStatsHelper
import com.example.widget.DeviceTotalUsageItem
import com.example.widget.DeviceUsageWidgetReceiver
import com.example.widget.RemainderrWidgetReceiver
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

enum class DriveAction {
    CONNECT,
    SYNC,
    UPLOAD,
    RESTORE,
}

enum class WidgetCardKind {
    OVERVIEW,
    DEVICE_USAGE,
}

data class SettingsUiState(
    val connectedEmail: String = "",
    val folderName: String = GoogleDriveSyncManager.SYNC_FOLDER_NAME,
    val lastSyncedAt: Long = 0L,
    val isSyncing: Boolean = false,
    val pendingAction: DriveAction? = null,
    val pendingResolution: IntentSender? = null,
    val restoreConfirmVisible: Boolean = false,
    val alertTitle: String? = null,
    val alertMessage: String? = null,
    val geminiApiKeyInput: String = "",
    val isGeminiKeySaved: Boolean = false,
    val selectedGeminiModelId: String = SecureConfigStore.DEFAULT_GEMINI_MODEL_ID,
    val availableGeminiModels: List<GeminiModelOption> = GeminiNotificationSummarizer.defaultMiniModels25,
    val isLoadingGeminiModels: Boolean = false,
    val geminiStatusMessage: String? = null,
    val gitHubTokenInput: String = "",
    val gitHubUsername: String = "",
    val isGitHubTokenSaved: Boolean = false,
    val isVerifyingGitHub: Boolean = false,
    val gitHubStatusMessage: String? = null,
    val isGitHubStatusError: Boolean = false,
    val widgetOptionalTabs: List<String> = SecureConfigStore.DEFAULT_WIDGET_OPTIONAL_TABS,
    val chatCategories: List<String> = SecureConfigStore.DEFAULT_CHAT_CATEGORIES,
    val newChatCategoryInput: String = "",
    val enabledDriveSyncItems: Set<String> = SecureConfigStore.ALL_DRIVE_SYNC_KEYS.toSet(),
    val overviewWidgetCount: Int = 0,
    val deviceUsageWidgetCount: Int = 0,
    val canPinWidgets: Boolean = false,
    val appUsageSnapshot: AppUsageSnapshot = AppUsageSnapshot(),
    val deviceUsageTotals: List<DeviceTotalUsageItem> = emptyList(),
    val isRefreshingWidgets: Boolean = false,
    val diaryTotalCount: Int = 0,
    val diaryPendingSyncCount: Int = 0,
    val diaryPendingCompileCount: Int = 0,
) {
    val isConnected: Boolean
        get() = connectedEmail.isNotBlank()
}

class SettingsViewModel(
    private val googleDriveSyncManager: GoogleDriveSyncManager,
    private val secureConfigStore: SecureConfigStore,
    private val repository: RemainderrRepository,
    private val gitHubActivityManager: GitHubActivityManager,
    private val diaryStore: DiaryFileStore,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    private var lastAutoSyncAttemptAt: Long = 0L
    private var pendingAccountEmail: String? = null

    init {
        refreshSyncMetadata()
        refreshDiarySyncStatus()
    }

    fun refreshDiarySyncStatus() {
        viewModelScope.launch {
            val entries = runCatching { diaryStore.loadEntries() }.getOrDefault(emptyList())
            val pendingSync = entries.count { it.driveSyncPending }
            val pendingCompile = entries.count {
                it.compileStatus == DiaryEntryModel.COMPILE_PENDING ||
                    it.compileStatus == DiaryEntryModel.COMPILE_FAILED
            }
            _uiState.update {
                it.copy(
                    diaryTotalCount = entries.size,
                    diaryPendingSyncCount = pendingSync,
                    diaryPendingCompileCount = pendingCompile,
                )
            }
        }
    }

    private fun refreshSyncMetadata() {
        val savedGeminiKey = secureConfigStore.getGeminiApiKey()
        val savedModelId = secureConfigStore.getGeminiModelId()
        val savedGitHubToken = secureConfigStore.getGitHubToken()
        val savedGitHubUser = secureConfigStore.getGitHubUsername()
        _uiState.update {
            it.copy(
                connectedEmail = secureConfigStore.getDriveEmail(),
                lastSyncedAt = secureConfigStore.getLastSyncedAt(),
                geminiApiKeyInput = savedGeminiKey,
                isGeminiKeySaved = savedGeminiKey.isNotBlank(),
                selectedGeminiModelId = savedModelId,
                gitHubUsername = savedGitHubUser,
                isGitHubTokenSaved = savedGitHubToken.isNotBlank(),
                widgetOptionalTabs = secureConfigStore.getWidgetOptionalTabs(),
                chatCategories = secureConfigStore.getChatCategories(),
                enabledDriveSyncItems = secureConfigStore.getEnabledDriveSyncItems(),
            )
        }
    }

    fun autoSyncOnWifi(activity: Activity) {
        val current = _uiState.value
        if (!current.isConnected || current.isSyncing) return
        val now = System.currentTimeMillis()
        if (now - lastAutoSyncAttemptAt < 30_000L) return
        lastAutoSyncAttemptAt = now

        _uiState.update { it.copy(isSyncing = true) }
        viewModelScope.launch {
            val authResult = runCatching { googleDriveSyncManager.requestAuthorization(activity) }
            val result = authResult.getOrNull()
            val token = if (result != null && !result.hasResolution()) result.accessToken else null
            if (!token.isNullOrBlank()) {
                val syncResult = googleDriveSyncManager.syncAll(token)
                syncResult.onSuccess { summary ->
                    repository.refreshWidget()
                    refreshDiarySyncStatus()
                    _uiState.update {
                        it.copy(
                            connectedEmail = summary.email,
                            lastSyncedAt = summary.syncedAt,
                            chatCategories = secureConfigStore.getChatCategories(),
                            isSyncing = false,
                        )
                    }
                }.onFailure {
                    _uiState.update { it.copy(isSyncing = false) }
                }
            } else {
                _uiState.update { it.copy(isSyncing = false) }
            }
        }
    }

    fun startDriveAction(
        activity: Activity,
        action: DriveAction,
        accountEmail: String? = null,
    ) {
        if (_uiState.value.isSyncing) return
        val targetEmail = accountEmail?.trim()?.takeIf { it.isNotBlank() }
        pendingAccountEmail = targetEmail
        _uiState.update {
            it.copy(
                isSyncing = true,
                pendingAction = action,
                restoreConfirmVisible = false,
            )
        }
        viewModelScope.launch {
            val authResult = runCatching {
                googleDriveSyncManager.requestAuthorization(activity, targetEmail)
            }
            authResult.onSuccess { result ->
                if (result.hasResolution() && result.pendingIntent != null) {
                    _uiState.update {
                        it.copy(
                            isSyncing = false,
                            pendingResolution = result.pendingIntent!!.intentSender,
                        )
                    }
                } else {
                    val token = result.accessToken
                    if (!token.isNullOrBlank()) {
                        executeDriveAction(token, action)
                    } else {
                        pendingAccountEmail = null
                        _uiState.update {
                            it.copy(
                                isSyncing = false,
                                pendingAction = null,
                                alertTitle = "Google Drive",
                                alertMessage = "Unable to obtain Google Drive access token.",
                            )
                        }
                    }
                }
            }.onFailure { err ->
                pendingAccountEmail = null
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        pendingAction = null,
                        alertTitle = "Authorization Error",
                        alertMessage = err.message ?: "Google Drive authorization failed.",
                    )
                }
            }
        }
    }

    fun consumeResolution() {
        _uiState.update { it.copy(pendingResolution = null) }
    }

    fun handleAuthorizationIntentResult(activity: Activity, resultCode: Int, data: Intent?) {
        val action = _uiState.value.pendingAction ?: DriveAction.SYNC
        if (data == null && resultCode != Activity.RESULT_OK) {
            pendingAccountEmail = null
            _uiState.update {
                it.copy(
                    isSyncing = false,
                    pendingAction = null,
                    alertTitle = "Google Drive",
                    alertMessage = "Google Drive sign-in was canceled.",
                )
            }
            return
        }

        _uiState.update { it.copy(isSyncing = true) }
        viewModelScope.launch {
            val result = runCatching {
                googleDriveSyncManager.getAuthorizationResultFromIntent(activity, data)
            }
            result.onSuccess { authResult ->
                val token = authResult.accessToken
                if (!token.isNullOrBlank()) {
                    executeDriveAction(token, action)
                } else if (resultCode != Activity.RESULT_OK) {
                    _uiState.update {
                        it.copy(
                            isSyncing = false,
                            pendingAction = null,
                            alertTitle = "Google Drive",
                            alertMessage = "Google Drive sign-in was canceled.",
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            isSyncing = false,
                            pendingAction = null,
                            alertTitle = "Google Drive",
                            alertMessage = "Authorization succeeded, but no access token was returned.",
                        )
                    }
                }
            }.onFailure { err ->
                val message = when (err) {
                    is ApiException -> when (err.statusCode) {
                        CommonStatusCodes.CANCELED -> "Google Drive sign-in was canceled."
                        CommonStatusCodes.DEVELOPER_ERROR ->
                            "Android app signing certificate is not registered for Google Sign-In (DEVELOPER_ERROR)."
                        CommonStatusCodes.NETWORK_ERROR ->
                            "Network error during Google Drive sign-in. Please check your connection."
                        else -> "Google Drive authorization failed (code ${err.statusCode})."
                    }
                    else -> err.message ?: "Could not complete Google Drive sign-in."
                }
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        pendingAction = null,
                        alertTitle = "Authorization Error",
                        alertMessage = message,
                    )
                }
            }
        }
    }

    private suspend fun executeDriveAction(accessToken: String, action: DriveAction) {
        val expectedEmail = pendingAccountEmail
        pendingAccountEmail = null
        when (action) {
            DriveAction.CONNECT -> {
                val res = googleDriveSyncManager.refreshAccountInfo(accessToken, expectedEmail)
                res.onSuccess { (email, _) ->
                    _uiState.update {
                        it.copy(
                            connectedEmail = email.ifBlank { secureConfigStore.getDriveEmail() },
                            lastSyncedAt = secureConfigStore.getLastSyncedAt(),
                            isSyncing = false,
                            pendingAction = null,
                            alertTitle = "Google Drive Connected",
                            alertMessage = "Connected${if (email.isNotBlank()) " as $email" else ""}. Sync folder \"${GoogleDriveSyncManager.SYNC_FOLDER_NAME}\" is ready.",
                        )
                    }
                }.onFailure { err ->
                    onDriveFailure(err)
                }
            }

            DriveAction.SYNC -> {
                val res = googleDriveSyncManager.syncAll(accessToken)
                res.onSuccess { summary ->
                    repository.refreshWidget()
                    refreshDiarySyncStatus()
                    val diffDetail = buildString {
                        if (summary.uploadedFilesCount > 0) {
                            append("Uploaded ${summary.uploadedFilesCount} changed file(s)")
                            if (summary.skippedFilesCount > 0) {
                                append("; ${summary.skippedFilesCount} already up to date.")
                            } else {
                                append(".")
                            }
                        } else {
                            append("All ${summary.skippedFilesCount} file(s) already up to date (0 uploaded).")
                        }
                    }
                    _uiState.update {
                        it.copy(
                            connectedEmail = summary.email,
                            lastSyncedAt = summary.syncedAt,
                            chatCategories = secureConfigStore.getChatCategories(),
                            isSyncing = false,
                            pendingAction = null,
                            alertTitle = "Sync Complete",
                            alertMessage = "$diffDetail\n\nTotals: ${summary.notesCount} notes, ${summary.tasksCount} tasks, ${summary.transactionsCount} transactions, ${summary.passwordsCount} passwords, ${summary.examsCount} exams, ${summary.academicSummariesCount} message summaries, ${summary.emailSummariesCount} email summaries, ${summary.gitHubSummariesCount} GitHub summaries, ${summary.geminiChatCount} AI chat summaries, ${summary.appUsageDaysCount} usage days, ${summary.documentsCount} documents, ${summary.diaryEntriesCount} diary entries.",
                        )
                    }
                }.onFailure { err ->
                    onDriveFailure(err)
                }
            }

            DriveAction.UPLOAD -> {
                val res = googleDriveSyncManager.uploadAll(accessToken)
                res.onSuccess { summary ->
                    refreshDiarySyncStatus()
                    val diffDetail = if (summary.uploadedFilesCount > 0) {
                        "Uploaded ${summary.uploadedFilesCount} new/updated file(s); ${summary.skippedFilesCount} already up to date."
                    } else {
                        "All ${summary.skippedFilesCount} file(s) already up to date (0 uploaded)."
                    }
                    _uiState.update {
                        it.copy(
                            connectedEmail = summary.email,
                            lastSyncedAt = summary.syncedAt,
                            isSyncing = false,
                            pendingAction = null,
                            alertTitle = "Upload Complete",
                            alertMessage = diffDetail,
                        )
                    }
                }.onFailure { err ->
                    onDriveFailure(err)
                }
            }

            DriveAction.RESTORE -> {
                val res = googleDriveSyncManager.restoreAll(accessToken)
                res.onSuccess { summary ->
                    repository.refreshWidget()
                    refreshDiarySyncStatus()
                    _uiState.update {
                        it.copy(
                            connectedEmail = summary.email,
                            lastSyncedAt = summary.syncedAt,
                            chatCategories = secureConfigStore.getChatCategories(),
                            isSyncing = false,
                            pendingAction = null,
                            alertTitle = "Restore Complete",
                            alertMessage = "Restored from \"${GoogleDriveSyncManager.SYNC_FOLDER_NAME}\": ${summary.notesCount} notes, ${summary.tasksCount} tasks, ${summary.transactionsCount} transactions, ${summary.passwordsCount} passwords, ${summary.examsCount} exams, ${summary.academicSummariesCount} message summaries, ${summary.emailSummariesCount} email summaries, ${summary.gitHubSummariesCount} GitHub summaries, ${summary.geminiChatCount} AI chat summaries, ${summary.appUsageDaysCount} usage days, ${summary.documentsCount} documents, ${summary.diaryEntriesCount} diary entries.",
                        )
                    }
                }.onFailure { err ->
                    onDriveFailure(err)
                }
            }
        }
    }

    private fun onDriveFailure(err: Throwable) {
        _uiState.update {
            it.copy(
                isSyncing = false,
                pendingAction = null,
                alertTitle = "Sync Failed",
                alertMessage = err.message ?: "Unable to sync with Google Drive.",
            )
        }
    }

    fun showRestoreConfirm() {
        _uiState.update { it.copy(restoreConfirmVisible = true) }
    }

    fun dismissRestoreConfirm() {
        _uiState.update { it.copy(restoreConfirmVisible = false) }
    }

    fun disconnectDrive() {
        lastAutoSyncAttemptAt = 0L
        pendingAccountEmail = null
        googleDriveSyncManager.disconnect()
        _uiState.update {
            it.copy(
                connectedEmail = "",
                lastSyncedAt = 0L,
                pendingAction = null,
                alertTitle = "Disconnected",
                alertMessage = "Google Drive sync account disconnected from this device.",
            )
        }
    }

    fun dismissAlert() {
        _uiState.update { it.copy(alertTitle = null, alertMessage = null) }
    }

    fun onGeminiApiKeyChanged(value: String) {
        _uiState.update { it.copy(geminiApiKeyInput = value, geminiStatusMessage = null) }
    }

    fun saveGeminiApiKey() {
        val key = _uiState.value.geminiApiKeyInput.trim()
        secureConfigStore.setGeminiApiKey(key)
        _uiState.update {
            it.copy(
                geminiApiKeyInput = key,
                isGeminiKeySaved = key.isNotBlank(),
                geminiStatusMessage = if (key.isNotBlank()) {
                    "Gemini API key saved securely on this device."
                } else {
                    "Gemini API key cleared."
                },
            )
        }
    }

    fun clearGeminiApiKey() {
        secureConfigStore.setGeminiApiKey("")
        _uiState.update {
            it.copy(
                geminiApiKeyInput = "",
                isGeminiKeySaved = false,
                availableGeminiModels = GeminiNotificationSummarizer.defaultMiniModels25,
                geminiStatusMessage = "Gemini API key removed.",
            )
        }
    }

    fun selectGeminiModel(modelId: String) {
        secureConfigStore.setGeminiModelId(modelId)
        _uiState.update {
            it.copy(
                selectedGeminiModelId = modelId,
                geminiStatusMessage = "Selected model: $modelId",
            )
        }
    }

    fun refreshGeminiMiniModels() {
        val key = _uiState.value.geminiApiKeyInput.trim().ifBlank { secureConfigStore.getGeminiApiKey() }
        if (key.isBlank()) {
            _uiState.update { it.copy(geminiStatusMessage = "Save a Gemini API key first to fetch live 2.5 & 3.5 models.") }
            return
        }
        _uiState.update { it.copy(isLoadingGeminiModels = true, geminiStatusMessage = null) }
        viewModelScope.launch {
            val result = GeminiNotificationSummarizer.fetchAvailableMiniModels25(key)
            result.onSuccess { models ->
                _uiState.update { state ->
                    state.copy(
                        isLoadingGeminiModels = false,
                        availableGeminiModels = models,
                        geminiStatusMessage = "Loaded ${models.size} Gemini model(s).",
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoadingGeminiModels = false,
                        geminiStatusMessage = err.message ?: "Could not fetch Gemini models.",
                    )
                }
            }
        }
    }

    fun onGitHubTokenChanged(value: String) {
        _uiState.update {
            it.copy(
                gitHubTokenInput = value,
                gitHubStatusMessage = null,
                isGitHubStatusError = false,
            )
        }
    }

    fun verifyAndSaveGitHubToken() {
        val candidate = _uiState.value.gitHubTokenInput.trim()
            .ifBlank { secureConfigStore.getGitHubToken().trim() }
        if (candidate.isBlank()) {
            _uiState.update {
                it.copy(
                    gitHubStatusMessage = "Enter a GitHub Personal Access Token.",
                    isGitHubStatusError = true,
                )
            }
            return
        }
        _uiState.update {
            it.copy(
                isVerifyingGitHub = true,
                gitHubStatusMessage = null,
                isGitHubStatusError = false,
            )
        }
        viewModelScope.launch {
            val result = gitHubActivityManager.verifyAndSaveToken(candidate)
            result.onSuccess { username ->
                _uiState.update {
                    it.copy(
                        isVerifyingGitHub = false,
                        gitHubTokenInput = "",
                        gitHubUsername = username,
                        isGitHubTokenSaved = true,
                        gitHubStatusMessage = "Verified and saved for @$username.",
                        isGitHubStatusError = false,
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isVerifyingGitHub = false,
                        gitHubStatusMessage = err.message ?: "Unable to verify GitHub token.",
                        isGitHubStatusError = true,
                    )
                }
            }
        }
    }

    fun clearGitHubToken() {
        secureConfigStore.clearGitHubConfig()
        _uiState.update {
            it.copy(
                gitHubTokenInput = "",
                gitHubUsername = "",
                isGitHubTokenSaved = false,
                gitHubStatusMessage = "GitHub Personal Access Token removed.",
                isGitHubStatusError = false,
            )
        }
    }

    fun toggleWidgetOptionalTab(tabKey: String) {
        if (tabKey !in SecureConfigStore.ALLOWED_WIDGET_OPTIONAL_TABS) return
        val current = _uiState.value.widgetOptionalTabs
        val updated = if (tabKey in current) {
            if (current.size <= 1) return else current - tabKey
        } else {
            if (current.size >= 2) current.drop(1) + tabKey else current + tabKey
        }
        secureConfigStore.setWidgetOptionalTabs(updated)
        _uiState.update { it.copy(widgetOptionalTabs = updated) }
        viewModelScope.launch {
            repository.refreshWidget()
        }
    }

    fun onNewChatCategoryChanged(value: String) {
        _uiState.update { it.copy(newChatCategoryInput = value.take(32)) }
    }

    fun addChatCategory() {
        val clean = _uiState.value.newChatCategoryInput.trim().take(32)
        if (clean.isBlank()) return
        val updated = secureConfigStore.addChatCategory(clean)
        _uiState.update {
            it.copy(
                chatCategories = updated,
                newChatCategoryInput = "",
            )
        }
    }

    fun removeChatCategory(category: String) {
        if (category.equals(SecureConfigStore.DEFAULT_CHAT_CATEGORY, ignoreCase = true)) return
        val updated = secureConfigStore.removeChatCategory(category)
        _uiState.update { it.copy(chatCategories = updated) }
        viewModelScope.launch {
            repository.reassignGeminiChatCategory(
                oldCategory = category,
                fallbackCategory = SecureConfigStore.DEFAULT_CHAT_CATEGORY,
            )
        }
    }

    fun toggleDriveSyncItem(key: String) {
        if (key !in SecureConfigStore.ALL_DRIVE_SYNC_KEYS) return
        val current = _uiState.value.enabledDriveSyncItems
        val updated = if (key in current) current - key else current + key
        val saved = secureConfigStore.setEnabledDriveSyncItems(updated)
        _uiState.update { it.copy(enabledDriveSyncItems = saved) }
    }

    fun selectAllDriveSyncItems() {
        val saved = secureConfigStore.setEnabledDriveSyncItems(SecureConfigStore.ALL_DRIVE_SYNC_KEYS.toSet())
        _uiState.update { it.copy(enabledDriveSyncItems = saved) }
    }

    fun clearAllDriveSyncItems() {
        val saved = secureConfigStore.setEnabledDriveSyncItems(emptySet())
        _uiState.update { it.copy(enabledDriveSyncItems = saved) }
    }

    fun refreshWidgetsInfo(context: Context) {
        val appContext = context.applicationContext
        viewModelScope.launch {
            val info = withContext(Dispatchers.IO) {
                val manager = AppWidgetManager.getInstance(appContext)
                val overviewCount = runCatching {
                    manager.getAppWidgetIds(ComponentName(appContext, RemainderrWidgetReceiver::class.java)).size
                }.getOrDefault(0)
                val usageCount = runCatching {
                    manager.getAppWidgetIds(ComponentName(appContext, DeviceUsageWidgetReceiver::class.java)).size
                }.getOrDefault(0)
                val canPin = runCatching { manager.isRequestPinAppWidgetSupported }.getOrDefault(false)
                val usageSnapshot = runCatching { AppUsageStatsHelper.loadTodayAppUsage(appContext) }
                    .getOrDefault(AppUsageSnapshot())
                val todayIso = LocalDate.now(ZoneId.systemDefault()).toString()
                val currentDeviceId = secureConfigStore.getOrCreateDeviceId()
                val currentDeviceName = secureConfigStore.getDeviceName()
                val persistedToday = runCatching {
                    repository.getDailyAppUsageOnce().filter { it.dayIso == todayIso }
                }.getOrDefault(emptyList())
                val byDevice = linkedMapOf<String, Pair<String, Long>>()
                persistedToday.forEach { row ->
                    val devId = row.deviceId.ifBlank { currentDeviceId }
                    val devName = row.deviceName.ifBlank {
                        if (devId == currentDeviceId) currentDeviceName else "Device ${devId.take(4)}"
                    }
                    val prev = byDevice[devId]
                    byDevice[devId] = devName to ((prev?.second ?: 0L) + row.durationMillis)
                }
                if (usageSnapshot.hasPermission && (usageSnapshot.totalMillis > 0L || currentDeviceId !in byDevice)) {
                    val existingPersisted = byDevice[currentDeviceId]?.second ?: 0L
                    byDevice[currentDeviceId] = currentDeviceName to maxOf(existingPersisted, usageSnapshot.totalMillis)
                }
                val deviceTotals = byDevice.entries
                    .map { (devId, pair) ->
                        DeviceTotalUsageItem(
                            deviceId = devId,
                            deviceName = pair.first,
                            totalMillis = pair.second,
                            isCurrentDevice = devId == currentDeviceId,
                        )
                    }
                    .sortedWith(
                        compareByDescending<DeviceTotalUsageItem> { it.isCurrentDevice }
                            .thenByDescending { it.totalMillis },
                    )
                WidgetOverviewData(
                    overviewCount = overviewCount,
                    usageCount = usageCount,
                    canPin = canPin,
                    usageSnapshot = usageSnapshot,
                    deviceTotals = deviceTotals,
                )
            }
            _uiState.update {
                it.copy(
                    overviewWidgetCount = info.overviewCount,
                    deviceUsageWidgetCount = info.usageCount,
                    canPinWidgets = info.canPin,
                    appUsageSnapshot = info.usageSnapshot,
                    deviceUsageTotals = info.deviceTotals,
                    isRefreshingWidgets = false,
                )
            }
        }
    }

    fun refreshSingleWidget(context: Context, kind: WidgetCardKind) {
        _uiState.update { it.copy(isRefreshingWidgets = true) }
        viewModelScope.launch {
            when (kind) {
                WidgetCardKind.OVERVIEW -> repository.refreshWidget()
                WidgetCardKind.DEVICE_USAGE -> {
                    runCatching { repository.recordUsageFromDevice(daysBack = 7) }
                    repository.refreshAppUsageWidget()
                }
            }
            refreshWidgetsInfo(context)
        }
    }

    fun requestPinWidget(context: Context, kind: WidgetCardKind) {
        val manager = AppWidgetManager.getInstance(context)
        if (!manager.isRequestPinAppWidgetSupported) return
        val provider = when (kind) {
            WidgetCardKind.OVERVIEW -> ComponentName(context, RemainderrWidgetReceiver::class.java)
            WidgetCardKind.DEVICE_USAGE -> ComponentName(context, DeviceUsageWidgetReceiver::class.java)
        }
        runCatching {
            manager.requestPinAppWidget(provider, null, null)
        }
    }

    private data class WidgetOverviewData(
        val overviewCount: Int,
        val usageCount: Int,
        val canPin: Boolean,
        val usageSnapshot: AppUsageSnapshot,
        val deviceTotals: List<DeviceTotalUsageItem>,
    )

    class Factory(
        private val googleDriveSyncManager: GoogleDriveSyncManager,
        private val secureConfigStore: SecureConfigStore,
        private val repository: RemainderrRepository,
        private val gitHubActivityManager: GitHubActivityManager,
        private val diaryStore: DiaryFileStore,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(
                googleDriveSyncManager,
                secureConfigStore,
                repository,
                gitHubActivityManager,
                diaryStore,
            ) as T
        }
    }
}
