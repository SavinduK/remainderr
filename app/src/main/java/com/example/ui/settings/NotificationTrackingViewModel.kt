package com.example.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.AcademicUpdateEntity
import com.example.data.local.SecureConfigStore
import com.example.data.local.TrackedUpdateRuleEntity
import com.example.data.repository.RemainderrRepository
import com.example.notifications.AcademicNotificationListenerService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

enum class NotificationTrackingSection {
    TRACKED_GROUPS,
    APP_MESSAGES,
}

data class NotificationTrackingUiState(
    val activeSection: NotificationTrackingSection = NotificationTrackingSection.TRACKED_GROUPS,
    val groupRules: List<TrackedUpdateRuleEntity> = emptyList(),
    val appRules: List<TrackedUpdateRuleEntity> = emptyList(),
    val groupUpdates: List<AcademicUpdateEntity> = emptyList(),
    val appUpdates: List<AcademicUpdateEntity> = emptyList(),
    val autoClearMonthly: Boolean = false,
    val lastAutoClearedAt: Long = 0L,
    val statusMessage: String? = null,
)

class NotificationTrackingViewModel(
    private val repository: RemainderrRepository,
    private val secureConfigStore: SecureConfigStore,
) : ViewModel() {

    private val activeSection = MutableStateFlow(NotificationTrackingSection.TRACKED_GROUPS)
    private val autoClearMonthly = MutableStateFlow(secureConfigStore.isAutoClearNotificationsMonthly())
    private val lastAutoClearedAt = MutableStateFlow(secureConfigStore.getLastNotificationsAutoClearedAt())
    private val statusMessage = MutableStateFlow<String?>(null)

    private val configStateFlow = combine(
        activeSection,
        autoClearMonthly,
        lastAutoClearedAt,
        statusMessage,
    ) { section, autoClear, lastCleared, status ->
        ConfigSnapshot(section, autoClear, lastCleared, status)
    }

    val uiState: StateFlow<NotificationTrackingUiState> = combine(
        configStateFlow,
        repository.trackedUpdateRules,
        repository.trackedGroupUpdates,
        repository.appWideUpdates,
    ) { config, rules, groupUpdates, appUpdates ->
        val groupRules = rules.filter { it.ruleType == TrackedUpdateRuleEntity.RULE_TYPE_GROUP }
        val appRules = rules.filter { it.ruleType == TrackedUpdateRuleEntity.RULE_TYPE_APP }
        NotificationTrackingUiState(
            activeSection = config.section,
            groupRules = groupRules,
            appRules = appRules,
            groupUpdates = groupUpdates,
            appUpdates = appUpdates,
            autoClearMonthly = config.autoClear,
            lastAutoClearedAt = config.lastCleared,
            statusMessage = config.status,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = NotificationTrackingUiState(
            autoClearMonthly = secureConfigStore.isAutoClearNotificationsMonthly(),
            lastAutoClearedAt = secureConfigStore.getLastNotificationsAutoClearedAt(),
        ),
    )

    init {
        runMonthlyPruneIfNeeded()
    }

    fun setSection(section: NotificationTrackingSection) {
        activeSection.value = section
    }

    fun dismissStatusMessage() {
        statusMessage.value = null
    }

    fun setAutoClearMonthly(enabled: Boolean) {
        secureConfigStore.setAutoClearNotificationsMonthly(enabled)
        autoClearMonthly.value = enabled
        if (enabled) {
            viewModelScope.launch {
                val cutoff = System.currentTimeMillis() - AcademicNotificationListenerService.THIRTY_DAYS_MILLIS
                val deleted = repository.pruneExpiredNotificationsOlderThan(cutoff)
                val now = System.currentTimeMillis()
                secureConfigStore.setLastNotificationsAutoClearedAt(now)
                lastAutoClearedAt.value = now
                statusMessage.value = if (deleted > 0) {
                    "Monthly auto-clear enabled • Removed $deleted older message(s)."
                } else {
                    "Monthly auto-clear enabled (keeps last 30 days)."
                }
            }
        } else {
            statusMessage.value = "Monthly auto-clear turned off."
        }
    }

    fun runMonthlyPruneIfNeeded() {
        if (!secureConfigStore.isAutoClearNotificationsMonthly()) return
        viewModelScope.launch {
            val cutoff = System.currentTimeMillis() - AcademicNotificationListenerService.THIRTY_DAYS_MILLIS
            val deleted = repository.pruneExpiredNotificationsOlderThan(cutoff)
            val now = System.currentTimeMillis()
            secureConfigStore.setLastNotificationsAutoClearedAt(now)
            lastAutoClearedAt.value = now
            if (deleted > 0) {
                statusMessage.value = "Monthly auto-clear removed $deleted older message(s)."
            }
        }
    }

    fun removeDuplicatesNow() {
        viewModelScope.launch {
            val removed = repository.removeDuplicateNotifications()
            statusMessage.value = if (removed > 0) {
                "Removed $removed duplicate message(s)."
            } else {
                "No duplicate messages found."
            }
        }
    }

    fun saveGroupRule(
        appName: String,
        packageName: String,
        groupName: String,
    ) {
        val cleanPkg = packageName.trim()
        val cleanGroup = groupName.trim()
        val cleanApp = appName.trim().ifBlank { cleanPkg }
        if (cleanPkg.isEmpty() || cleanGroup.isEmpty()) return

        viewModelScope.launch {
            val exists = uiState.value.groupRules.any {
                it.packageName.equals(cleanPkg, ignoreCase = true) &&
                    it.groupName.equals(cleanGroup, ignoreCase = true)
            }
            if (exists) {
                statusMessage.value = "\"$cleanGroup\" is already tracked for $cleanApp."
                return@launch
            }
            repository.saveTrackedUpdateRule(
                TrackedUpdateRuleEntity(
                    id = UUID.randomUUID().toString(),
                    appName = cleanApp,
                    packageName = cleanPkg,
                    groupName = cleanGroup,
                    isEnabled = true,
                    createdAt = System.currentTimeMillis(),
                    ruleType = TrackedUpdateRuleEntity.RULE_TYPE_GROUP,
                ),
            )
            statusMessage.value = "Tracking group \"$cleanGroup\" in $cleanApp."
        }
    }

    fun saveAppRule(
        appName: String,
        packageName: String,
    ) {
        val cleanPkg = packageName.trim()
        val cleanApp = appName.trim().ifBlank { cleanPkg }
        if (cleanPkg.isEmpty()) return

        viewModelScope.launch {
            val exists = uiState.value.appRules.any {
                it.packageName.equals(cleanPkg, ignoreCase = true)
            }
            if (exists) {
                statusMessage.value = "$cleanApp is already in App Messages."
                return@launch
            }
            repository.saveTrackedUpdateRule(
                TrackedUpdateRuleEntity(
                    id = UUID.randomUUID().toString(),
                    appName = cleanApp,
                    packageName = cleanPkg,
                    groupName = "",
                    isEnabled = true,
                    createdAt = System.currentTimeMillis(),
                    ruleType = TrackedUpdateRuleEntity.RULE_TYPE_APP,
                ),
            )
            statusMessage.value = "Tracking all messages from $cleanApp."
        }
    }

    fun toggleRule(rule: TrackedUpdateRuleEntity) {
        viewModelScope.launch {
            repository.toggleTrackedUpdateRule(rule.id, rule.isEnabled)
        }
    }

    fun deleteRule(id: String) {
        viewModelScope.launch {
            repository.deleteTrackedUpdateRule(id)
        }
    }

    fun restoreRule(rule: TrackedUpdateRuleEntity) {
        viewModelScope.launch {
            repository.saveTrackedUpdateRule(rule)
        }
    }

    fun deleteUpdate(id: String) {
        viewModelScope.launch {
            repository.deleteAcademicUpdate(id)
        }
    }

    fun clearSectionUpdates(sourceType: String) {
        viewModelScope.launch {
            repository.clearAcademicUpdatesBySourceType(sourceType)
        }
    }

    private data class ConfigSnapshot(
        val section: NotificationTrackingSection,
        val autoClear: Boolean,
        val lastCleared: Long,
        val status: String?,
    )

    class Factory(
        private val repository: RemainderrRepository,
        private val secureConfigStore: SecureConfigStore,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return NotificationTrackingViewModel(repository, secureConfigStore) as T
        }
    }
}
