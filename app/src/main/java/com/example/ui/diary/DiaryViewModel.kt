package com.example.ui.diary

import android.app.Activity
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.DailyAppUsageEntity
import com.example.data.local.DiaryEntryModel
import com.example.data.local.DiaryFileStore
import com.example.data.local.DiaryPlace
import com.example.data.local.DiaryQaItem
import com.example.data.local.PlannedPlace
import com.example.data.local.SecureConfigStore
import com.example.data.local.StagedDiaryImage
import com.example.data.local.TravelScheduleItem
import com.example.data.remote.GoogleDriveSyncManager
import com.example.data.repository.RemainderrRepository
import com.example.notifications.GeminiNotificationSummarizer
import com.example.widget.AppUsageItem
import com.example.widget.AppUsageStatsHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class DaySummaryImportResult(
    val summaryText: String,
    val completedTasks: Int,
    val totalTasks: Int,
    val completedTaskTitles: List<String> = emptyList(),
    val gitHubCommits: Int,
    val gitHubRepos: Int,
    val gitHubRepoNames: List<String> = emptyList(),
)

data class DayUsageChartData(
    val dayIso: String,
    val totalMillis: Long = 0L,
    val totalSessions: Int = 0,
    val items: List<AppUsageItem> = emptyList(),
    val topSlices: List<AppUsageItem> = emptyList(),
    val deviceLabel: String = "",
)

enum class DiaryTab {
    JOURNAL,
    TRAVEL_MAP,
}

enum class TravelMapFilter {
    ALL,
    VISITED,
    TO_GO,
}

data class DiaryComposerState(
    val selectedDate: LocalDate = LocalDate.now(),
    val title: String = "",
    val rawNotes: String = "",
    val summarySection: String = "",
    val includeSummary: Boolean = false,
    val completedTasksCount: Int = 0,
    val totalTasksCount: Int = 0,
    val completedTaskTitles: List<String> = emptyList(),
    val gitHubCommitsCount: Int = 0,
    val gitHubRepoCount: Int = 0,
    val gitHubRepoNames: List<String> = emptyList(),
    val hasImportedSummary: Boolean = false,
    val isImportingSummary: Boolean = false,
    val qaItems: List<DiaryQaItem> = GeminiNotificationSummarizer.defaultDiaryQuestions()
        .map { DiaryQaItem(question = it, answer = "") },
    val activeQaIndex: Int = 0,
    val stagedImages: List<StagedDiaryImage> = emptyList(),
    val places: List<DiaryPlace> = emptyList(),
    val isProcessingImages: Boolean = false,
    val photoSkipNotice: String? = null,
    val isGeminiKeyConfigured: Boolean = false,
)

data class DiaryUiState(
    val entries: List<DiaryEntryModel> = emptyList(),
    val plannedPlaces: List<PlannedPlace> = emptyList(),
    val activeDiaryTab: DiaryTab = DiaryTab.JOURNAL,
    val mapFilter: TravelMapFilter = TravelMapFilter.ALL,
    val focusedMapTarget: Pair<Double, Double>? = null,
    val composer: DiaryComposerState = DiaryComposerState(),
    val statusBanner: String? = null,
    val isStatusError: Boolean = false,
)

class DiaryViewModel(
    private val diaryStore: DiaryFileStore,
    private val repository: RemainderrRepository,
    private val secureConfigStore: SecureConfigStore,
    private val googleDriveSyncManager: GoogleDriveSyncManager,
) : ViewModel() {

    private val _uiState = MutableStateFlow(DiaryUiState())
    val uiState: StateFlow<DiaryUiState> = _uiState.asStateFlow()

    private var pendingPreselectedPlace: DiaryPlace? = null
    private var isRetryingPendingWork: Boolean = false
    private val compilingFolderPaths = mutableSetOf<String>()

    init {
        loadEntries()
    }

    fun loadEntries() {
        viewModelScope.launch {
            val loaded = diaryStore.loadEntries()
            val planned = diaryStore.loadPlannedPlaces()
            _uiState.update { state ->
                state.copy(
                    entries = loaded,
                    plannedPlaces = planned,
                    composer = state.composer.copy(
                        isGeminiKeyConfigured = secureConfigStore.getGeminiApiKey().isNotBlank(),
                    ),
                )
            }
        }
    }

    fun setActiveDiaryTab(tab: DiaryTab) {
        _uiState.update { it.copy(activeDiaryTab = tab) }
    }

    fun setMapFilter(filter: TravelMapFilter) {
        _uiState.update { it.copy(mapFilter = filter) }
    }

    fun focusOnMapPlace(latitude: Double, longitude: Double) {
        _uiState.update {
            it.copy(
                activeDiaryTab = DiaryTab.TRAVEL_MAP,
                focusedMapTarget = latitude to longitude,
            )
        }
    }

    fun clearFocusedMapTarget() {
        _uiState.update { it.copy(focusedMapTarget = null) }
    }

    fun prepareNewEntryWithPlace(place: DiaryPlace) {
        pendingPreselectedPlace = place
    }

    fun addComposerPlace(place: DiaryPlace) {
        _uiState.update { state ->
            val exists = state.composer.places.any {
                it.name.equals(place.name, ignoreCase = true) &&
                    kotlin.math.abs(it.latitude - place.latitude) < 0.01 &&
                    kotlin.math.abs(it.longitude - place.longitude) < 0.01
            }
            if (exists) state else {
                state.copy(composer = state.composer.copy(places = state.composer.places + place))
            }
        }
    }

    fun removeComposerPlace(placeId: String) {
        _uiState.update { state ->
            state.copy(
                composer = state.composer.copy(
                    places = state.composer.places.filterNot { it.id == placeId },
                ),
            )
        }
    }

    fun addPlannedPlace(
        name: String,
        subtitle: String,
        latitude: Double,
        longitude: Double,
        status: String = PlannedPlace.STATUS_DREAM,
        targetDate: String = "",
        notes: String = "",
        onAdded: (PlannedPlace) -> Unit = {},
    ) {
        val now = System.currentTimeMillis()
        val created = PlannedPlace(
            name = name.trim().ifBlank { "Planned Place" },
            subtitle = subtitle.trim(),
            latitude = latitude,
            longitude = longitude,
            status = status,
            targetDate = targetDate.trim(),
            notes = notes.trim(),
            createdAt = now,
            updatedAt = now,
        )
        viewModelScope.launch {
            val updatedList = listOf(created) + _uiState.value.plannedPlaces
            diaryStore.savePlannedPlaces(updatedList)
            _uiState.update {
                it.copy(
                    plannedPlaces = updatedList,
                    focusedMapTarget = created.latitude to created.longitude,
                )
            }
            onAdded(created)
        }
    }

    fun updatePlannedPlace(updated: PlannedPlace) {
        val stamped = updated.copy(updatedAt = System.currentTimeMillis())
        viewModelScope.launch {
            val list = _uiState.value.plannedPlaces
                .map { if (it.id == stamped.id) stamped else it }
                .sortedByDescending { it.updatedAt }
            diaryStore.savePlannedPlaces(list)
            _uiState.update { it.copy(plannedPlaces = list) }
        }
    }

    fun deletePlannedPlace(placeId: String) {
        viewModelScope.launch {
            val list = _uiState.value.plannedPlaces.filterNot { it.id == placeId }
            diaryStore.savePlannedPlaces(list)
            _uiState.update { it.copy(plannedPlaces = list) }
        }
    }

    fun addPlannedScheduleItem(placeId: String, text: String, dateOrDay: String = "") {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        val existing = _uiState.value.plannedPlaces.firstOrNull { it.id == placeId } ?: return
        val newItem = TravelScheduleItem(text = trimmed, dateOrDay = dateOrDay.trim(), isDone = false)
        updatePlannedPlace(existing.copy(schedule = existing.schedule + newItem))
    }

    fun togglePlannedScheduleItem(placeId: String, itemId: String) {
        val existing = _uiState.value.plannedPlaces.firstOrNull { it.id == placeId } ?: return
        val updatedSchedule = existing.schedule.map { item ->
            if (item.id == itemId) item.copy(isDone = !item.isDone) else item
        }
        updatePlannedPlace(existing.copy(schedule = updatedSchedule))
    }

    fun deletePlannedScheduleItem(placeId: String, itemId: String) {
        val existing = _uiState.value.plannedPlaces.firstOrNull { it.id == placeId } ?: return
        updatePlannedPlace(existing.copy(schedule = existing.schedule.filterNot { it.id == itemId }))
    }

    fun resetComposer(initialDate: LocalDate = LocalDate.now()) {
        val preselected = pendingPreselectedPlace
        pendingPreselectedPlace = null
        val defaultQs = GeminiNotificationSummarizer.defaultDiaryQuestions()
            .map { DiaryQaItem(question = it, answer = "") }
        _uiState.update { state ->
            state.copy(
                statusBanner = null,
                isStatusError = false,
                composer = DiaryComposerState(
                    selectedDate = initialDate,
                    qaItems = defaultQs,
                    places = if (preselected != null) listOf(preselected) else emptyList(),
                    isGeminiKeyConfigured = secureConfigStore.getGeminiApiKey().isNotBlank(),
                ),
            )
        }
        viewModelScope.launch {
            diaryStore.clearStagingDir()
            discoverCandidateImagesForDate(initialDate, keepExisting = false)
            importDaySummaryForComposer(initialDate)
        }
    }

    fun setComposerDate(newDate: LocalDate) {
        _uiState.update { state ->
            state.copy(
                composer = state.composer.copy(
                    selectedDate = newDate,
                    hasImportedSummary = false,
                    photoSkipNotice = null,
                ),
            )
        }
        discoverCandidateImagesForDate(newDate, keepExisting = true)
        importDaySummaryForComposer(newDate)
    }

    fun updateComposerTitle(title: String) {
        _uiState.update { it.copy(composer = it.composer.copy(title = title)) }
    }

    fun updateComposerRawNotes(notes: String) {
        _uiState.update { it.copy(composer = it.composer.copy(rawNotes = notes)) }
    }

    fun updateComposerSummarySection(summary: String) {
        _uiState.update {
            it.copy(
                composer = it.composer.copy(
                    summarySection = summary,
                    hasImportedSummary = true,
                ),
            )
        }
    }

    fun toggleIncludeSummary() {
        val current = _uiState.value.composer
        val nextInclude = !current.includeSummary
        _uiState.update { state ->
            state.copy(composer = state.composer.copy(includeSummary = nextInclude))
        }
        if (nextInclude && !current.hasImportedSummary && !current.isImportingSummary) {
            importDaySummaryForComposer(current.selectedDate)
        }
    }

    fun setActiveQaIndex(index: Int) {
        _uiState.update { state ->
            val size = state.composer.qaItems.size
            if (size == 0) state else state.copy(
                composer = state.composer.copy(activeQaIndex = index.coerceIn(0, size - 1)),
            )
        }
    }

    fun updateQaAnswer(index: Int, answer: String) {
        _uiState.update { state ->
            val items = state.composer.qaItems.toMutableList()
            if (index !in items.indices) return@update state
            items[index] = items[index].copy(answer = answer)
            state.copy(composer = state.composer.copy(qaItems = items))
        }
    }

    fun toggleStagedImageSelection(imageId: String) {
        _uiState.update { state ->
            val updated = state.composer.stagedImages.map { img ->
                if (img.id == imageId) img.copy(selected = !img.selected) else img
            }
            state.copy(composer = state.composer.copy(stagedImages = updated))
        }
    }

    fun deselectStagedImage(imageId: String) {
        _uiState.update { state ->
            val updated = state.composer.stagedImages.map { img ->
                if (img.id == imageId) img.copy(selected = false) else img
            }
            state.copy(composer = state.composer.copy(stagedImages = updated))
        }
    }

    fun moveSelectedStagedImage(fromSelectedIndex: Int, toSelectedIndex: Int) {
        if (fromSelectedIndex == toSelectedIndex) return
        _uiState.update { state ->
            val list = state.composer.stagedImages.toMutableList()
            val selectedPositions = list.indices.filter { list[it].selected }
            if (fromSelectedIndex !in selectedPositions.indices || toSelectedIndex !in selectedPositions.indices) {
                return@update state
            }
            val selectedItems = selectedPositions.map { list[it] }.toMutableList()
            val moved = selectedItems.removeAt(fromSelectedIndex)
            selectedItems.add(toSelectedIndex, moved)
            selectedPositions.forEachIndexed { idx, originalPos ->
                list[originalPos] = selectedItems[idx]
            }
            state.copy(composer = state.composer.copy(stagedImages = list))
        }
    }

    fun clearPhotoSkipNotice() {
        _uiState.update { it.copy(composer = it.composer.copy(photoSkipNotice = null)) }
    }

    fun importPickedImages(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val targetDate = _uiState.value.composer.selectedDate
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    composer = it.composer.copy(
                        isProcessingImages = true,
                        photoSkipNotice = null,
                    ),
                )
            }
            val staged = diaryStore.stageAndCompressPickedUris(uris, targetDate)
            _uiState.update { state ->
                val existingNames = state.composer.stagedImages.map { it.displayName }.toSet()
                val uniqueNew = staged.filter { it.displayName !in existingNames }
                val updatedExisting = state.composer.stagedImages.map { existing ->
                    val rePicked = staged.any { it.displayName == existing.displayName }
                    if (rePicked) existing.copy(selected = true) else existing
                }
                state.copy(
                    composer = state.composer.copy(
                        stagedImages = updatedExisting + uniqueNew,
                        isProcessingImages = false,
                        photoSkipNotice = null,
                    ),
                )
            }
        }
    }

    private fun discoverCandidateImagesForDate(
        date: LocalDate,
        keepExisting: Boolean,
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(composer = it.composer.copy(isProcessingImages = true)) }
            val discovered = diaryStore.discoverDayImagesFromAppScope(date)
            _uiState.update { state ->
                val kept = if (keepExisting) state.composer.stagedImages else emptyList()
                val keptNames = kept.map { it.displayName }.toSet()
                val merged = kept + discovered.filter { it.displayName !in keptNames }
                state.copy(
                    composer = state.composer.copy(
                        stagedImages = merged,
                        isProcessingImages = false,
                    ),
                )
            }
        }
    }

    fun importDaySummaryForComposer(date: LocalDate = _uiState.value.composer.selectedDate) {
        viewModelScope.launch {
            _uiState.update { it.copy(composer = it.composer.copy(isImportingSummary = true)) }
            val result = buildDaySummaryForDate(date)
            _uiState.update { state ->
                state.copy(
                    composer = state.composer.copy(
                        summarySection = result.summaryText,
                        completedTasksCount = result.completedTasks,
                        totalTasksCount = result.totalTasks,
                        completedTaskTitles = result.completedTaskTitles,
                        gitHubCommitsCount = result.gitHubCommits,
                        gitHubRepoCount = result.gitHubRepos,
                        gitHubRepoNames = result.gitHubRepoNames,
                        hasImportedSummary = true,
                        isImportingSummary = false,
                    ),
                )
            }
        }
    }

    suspend fun buildDaySummaryForDate(date: LocalDate): DaySummaryImportResult = withContext(Dispatchers.IO) {
        val zone = ZoneId.systemDefault()
        val targetIso = date.toString()

        val allTasks = repository.getTasksOnce()
        val dayTasks = allTasks.filter { task ->
            val taskDate = runCatching { Instant.parse(task.date).atZone(zone).toLocalDate() }.getOrNull()
                ?: runCatching { LocalDate.parse(task.date.take(10)) }.getOrNull()
            taskDate == date
        }
        val completedTasks = dayTasks.filter { it.completed }
        val pendingTasks = dayTasks.filterNot { it.completed }

        val dayCommits = repository.getGitHubCommitsOnce()
            .filter { commit ->
                val commitIso = commit.dayIso.ifBlank {
                    Instant.ofEpochMilli(commit.committedAt).atZone(zone).toLocalDate().toString()
                }
                commitIso == targetIso
            }
            .sortedByDescending { it.committedAt }

        val gitHubDailySummary = repository.getGitHubDailySummariesOnce()
            .firstOrNull { it.dayIso == targetIso }

        val distinctRepos = buildSet {
            dayCommits.forEach {
                if (it.repoFullName.isNotBlank()) add(it.repoFullName.substringAfterLast('/'))
            }
            gitHubDailySummary?.repoSummary
                ?.split(",")
                ?.map { it.trim().substringAfterLast('/') }
                ?.filter { it.isNotBlank() }
                ?.forEach { add(it) }
        }.toList()

        val totalCommitCount = maxOf(dayCommits.size, gitHubDailySummary?.commitCount ?: 0)
        val totalRepoCount = distinctRepos.size

        val formattedDate = date.format(DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.US))
        val text = buildString {
            appendLine("Day Snapshot ($formattedDate)")
            if (dayTasks.isNotEmpty()) {
                appendLine("• Tasks: ${completedTasks.size}/${dayTasks.size} completed")
                completedTasks.take(10).forEach { t ->
                    appendLine("  ✓ ${t.title.trim()}")
                }
                if (completedTasks.size > 10) {
                    appendLine("  + ${completedTasks.size - 10} more completed tasks")
                }
                if (pendingTasks.isNotEmpty()) {
                    pendingTasks.take(6).forEach { t ->
                        appendLine("  ○ ${t.title.trim()} (pending)")
                    }
                    if (pendingTasks.size > 6) {
                        appendLine("  + ${pendingTasks.size - 6} more pending tasks")
                    }
                }
            } else {
                appendLine("• Tasks: No scheduled tasks recorded for this day")
            }

            appendLine()
            if (gitHubDailySummary != null && gitHubDailySummary.summaryText.isNotBlank()) {
                appendLine("• GitHub Activity ($totalCommitCount commit(s) across ${totalRepoCount.coerceAtLeast(1)} repo(s)):")
                if (gitHubDailySummary.repoSummary.isNotBlank()) {
                    appendLine("  Repos: ${gitHubDailySummary.repoSummary.trim()}")
                }
                appendLine(gitHubDailySummary.summaryText.trim())
            } else if (dayCommits.isNotEmpty()) {
                appendLine("• GitHub Activity (${dayCommits.size} commit(s) across ${distinctRepos.size} repo(s)):")
                dayCommits.take(10).forEach { c ->
                    val shortRepo = c.repoFullName.substringAfterLast('/')
                    val firstLine = c.message.lineSequence().firstOrNull()?.trim().orEmpty().take(100)
                    appendLine("  - $shortRepo: $firstLine")
                }
                if (dayCommits.size > 10) {
                    appendLine("  + ${dayCommits.size - 10} more commits")
                }
            } else {
                appendLine("• GitHub Activity: No commits recorded for this day")
            }
        }.trim()

        DaySummaryImportResult(
            summaryText = text,
            completedTasks = completedTasks.size,
            totalTasks = dayTasks.size,
            completedTaskTitles = completedTasks.map { it.title.trim() }.filter { it.isNotBlank() },
            gitHubCommits = totalCommitCount,
            gitHubRepos = totalRepoCount,
            gitHubRepoNames = distinctRepos,
        )
    }

    suspend fun compressPickedUrisForEdit(
        uris: List<Uri>,
        targetDate: LocalDate,
    ): List<StagedDiaryImage> {
        return diaryStore.stageAndCompressPickedUris(uris, targetDate)
    }

    fun observeDayUsageChart(
        context: Context,
        dayIso: String,
    ): Flow<DayUsageChartData> {
        val currentDeviceId = secureConfigStore.getOrCreateDeviceId()
        val currentDeviceName = secureConfigStore.getDeviceName()
        return repository.observeDailyAppUsageForDay(dayIso).map { allRows ->
            val validRows = allRows.filter { it.durationMillis > 0L }
            if (validRows.isEmpty()) {
                return@map DayUsageChartData(dayIso = dayIso)
            }

            val thisDeviceRows = validRows.filter {
                val dev = it.deviceId.ifBlank { currentDeviceId }
                dev == currentDeviceId
            }

            val selectedRows: List<DailyAppUsageEntity>
            val deviceLabel: String
            if (thisDeviceRows.isNotEmpty()) {
                selectedRows = thisDeviceRows
                deviceLabel = currentDeviceName
            } else {
                selectedRows = validRows
                val otherNames = validRows
                    .mapNotNull { it.deviceName.takeIf { n -> n.isNotBlank() } }
                    .distinct()
                deviceLabel = when (otherNames.size) {
                    0 -> ""
                    1 -> otherNames.first()
                    else -> "${otherNames.size} devices"
                }
            }

            val mergedByPkg = selectedRows
                .groupBy { it.packageName }
                .entries
                .mapIndexed { index, (pkg, rows) ->
                    val resolvedName = if (pkg == AppUsageStatsHelper.COMPACT_UNDER_15M_PACKAGE) {
                        rows.flatMap { r -> r.appName.split(",").map { it.trim() }.filter { it.isNotEmpty() } }
                            .distinctBy { it.lowercase(Locale.US) }
                            .joinToString(", ")
                    } else {
                        val fallback = rows.firstOrNull { it.appName.isNotBlank() }?.appName ?: pkg
                        AppUsageStatsHelper.resolveAppLabel(context, pkg, fallback)
                    }
                    val colorInt = when {
                        pkg == AppUsageStatsHelper.COMPACT_UNDER_15M_PACKAGE -> AppUsageStatsHelper.OTHER_SLICE_COLOR
                        rows.first().colorInt != 0 -> rows.first().colorInt
                        else -> AppUsageStatsHelper.colorForIndex(index)
                    }
                    AppUsageItem(
                        packageName = pkg,
                        appName = resolvedName,
                        durationMillis = rows.sumOf { it.durationMillis },
                        colorInt = colorInt,
                        sessionCount = rows.sumOf { it.sessionCount },
                    )
                }

            val compressed = AppUsageStatsHelper.compressUnder15mItems(mergedByPkg)
            DayUsageChartData(
                dayIso = dayIso,
                totalMillis = compressed.sumOf { it.durationMillis },
                totalSessions = compressed.sumOf { it.sessionCount },
                items = compressed,
                topSlices = AppUsageStatsHelper.buildTopSlices(compressed),
                deviceLabel = deviceLabel,
            )
        }
    }

    fun saveComposerEntry(
        activity: Activity? = null,
        onSaved: (DiaryEntryModel) -> Unit,
    ) {
        val composer = _uiState.value.composer
        val selectedImgPaths = composer.stagedImages.filter { it.selected }.map { it.localFilePath }
        val resolvedIso = composer.selectedDate.atStartOfDay(ZoneId.systemDefault()).toInstant().toString()
        val includedSummary = if (composer.includeSummary) composer.summarySection.trim() else ""
        val hasApiKey = secureConfigStore.getGeminiApiKey().isNotBlank()
        val isOnline = activity?.let { isNetworkAvailable(it) } ?: false
        val hasCompileContent = composer.title.isNotBlank() ||
            composer.rawNotes.isNotBlank() ||
            includedSummary.isNotBlank() ||
            composer.qaItems.any { it.answer.isNotBlank() } ||
            composer.places.isNotEmpty() ||
            selectedImgPaths.isNotEmpty()

        val initialCompileStatus = when {
            !hasCompileContent -> DiaryEntryModel.COMPILE_NONE
            !hasApiKey || !isOnline -> DiaryEntryModel.COMPILE_PENDING
            else -> DiaryEntryModel.COMPILE_COMPILING
        }

        viewModelScope.launch {
            val rawSaved = diaryStore.createEntry(
                title = composer.title.trim(),
                text = composer.rawNotes.trim(),
                dateIso = resolvedIso,
                imageSources = selectedImgPaths,
                summarySection = includedSummary,
                qaItems = composer.qaItems,
                rawNotes = composer.rawNotes.trim(),
                compiledWithGemini = false,
                places = composer.places,
                compileStatus = initialCompileStatus,
                driveSyncPending = true,
                includeSummary = composer.includeSummary,
            )
            repository.recordDiaryRevival(rawSaved.id)
            diaryStore.clearStagingDir()
            loadEntries()
            onSaved(rawSaved)

            // Background compile + silent Drive auto-sync
            launch {
                if (initialCompileStatus == DiaryEntryModel.COMPILE_COMPILING) {
                    compileEntryInternal(rawSaved)
                }
                trySilentDriveSyncIfConnected(activity, rawSaved.folderPath)
            }
        }
    }

    fun retryCompileEntry(
        folderPath: String,
        activity: Activity? = null,
    ) {
        viewModelScope.launch {
            val entry = diaryStore.loadEntry(folderPath) ?: return@launch
            if (activity != null && !isNetworkAvailable(activity)) {
                diaryStore.updateCompileStatus(folderPath, DiaryEntryModel.COMPILE_PENDING)
                loadEntries()
                return@launch
            }
            if (secureConfigStore.getGeminiApiKey().isBlank()) {
                diaryStore.updateCompileStatus(folderPath, DiaryEntryModel.COMPILE_PENDING)
                loadEntries()
                return@launch
            }
            compileEntryInternal(entry)
            trySilentDriveSyncIfConnected(activity, folderPath)
        }
    }

    private suspend fun compileEntryInternal(entry: DiaryEntryModel) {
        if (!compilingFolderPaths.add(entry.folderPath)) return
        try {
            diaryStore.updateCompileStatus(entry.folderPath, DiaryEntryModel.COMPILE_COMPILING)
            loadEntries()

            val apiKey = secureConfigStore.getGeminiApiKey()
            val modelId = secureConfigStore.getGeminiModelId()
            val entryDate = runCatching {
                Instant.parse(entry.dateIso).atZone(ZoneId.systemDefault()).toLocalDate()
            }.getOrDefault(LocalDate.now())
            val dateLabel = entryDate.format(DateTimeFormatter.ofPattern("EEEE, MMM d, yyyy", Locale.US))

            val summaryForGemini = if (entry.includeSummary || entry.summarySection.isNotBlank()) {
                entry.summarySection
            } else {
                ""
            }

            val result = GeminiNotificationSummarizer.compileDiaryEntry(
                apiKey = apiKey,
                modelId = modelId,
                dateLabel = dateLabel,
                daySummary = summaryForGemini,
                qaPairs = entry.qaItems,
                rawNotes = entry.rawNotes.ifBlank { entry.text },
                compressedImagePaths = entry.imagePaths,
                userTitle = entry.title,
                places = entry.places,
            )

            result.onSuccess { draft ->
                diaryStore.applyCompiledResult(
                    folderPath = entry.folderPath,
                    title = if (entry.title.isNotBlank()) entry.title else draft.title,
                    compiledBody = draft.body,
                    driveSyncPending = true,
                )
            }.onFailure { err ->
                val isNetworkIssue = err is IOException ||
                    (err.message?.contains("Unable to resolve host", ignoreCase = true) == true) ||
                    (err.message?.contains("network", ignoreCase = true) == true) ||
                    (err.message?.contains("timeout", ignoreCase = true) == true)
                val nextStatus = if (isNetworkIssue || apiKey.isBlank()) {
                    DiaryEntryModel.COMPILE_PENDING
                } else {
                    DiaryEntryModel.COMPILE_FAILED
                }
                diaryStore.updateCompileStatus(entry.folderPath, nextStatus)
            }
            loadEntries()
        } finally {
            compilingFolderPaths.remove(entry.folderPath)
        }
    }

    fun retryPendingWorkIfOnline(activity: Activity?) {
        if (activity == null || isRetryingPendingWork) return
        if (!isNetworkAvailable(activity)) return
        isRetryingPendingWork = true
        viewModelScope.launch {
            try {
                val all = diaryStore.loadEntries()
                val hasKey = secureConfigStore.getGeminiApiKey().isNotBlank()
                if (hasKey) {
                    val pendingCompile = all.filter { it.compileStatus == DiaryEntryModel.COMPILE_PENDING }
                    for (entry in pendingCompile) {
                        compileEntryInternal(entry)
                    }
                }
                trySilentDriveSyncIfConnected(activity, entryFolderPath = null)
            } finally {
                isRetryingPendingWork = false
            }
        }
    }

    fun trySilentDriveSyncIfConnected(
        activity: Activity?,
        entryFolderPath: String? = null,
    ) {
        if (activity == null) return
        if (!isNetworkAvailable(activity)) return
        if (secureConfigStore.getDriveEmail().isBlank()) return

        viewModelScope.launch {
            val authResult = runCatching { googleDriveSyncManager.requestAuthorization(activity) }.getOrNull()
            val token = if (authResult != null && !authResult.hasResolution()) authResult.accessToken else null
            if (token.isNullOrBlank()) return@launch

            if (entryFolderPath != null) {
                val entry = diaryStore.loadEntry(entryFolderPath) ?: return@launch
                googleDriveSyncManager.saveDiaryEntryToDrive(token, entry)
            } else {
                val pending = diaryStore.loadEntries().filter { it.driveSyncPending }
                for (entry in pending) {
                    googleDriveSyncManager.saveDiaryEntryToDrive(token, entry)
                }
            }
            loadEntries()
        }
    }

    suspend fun loadSingleEntry(folderPath: String): DiaryEntryModel? {
        return diaryStore.loadEntry(folderPath)
    }

    fun updateEntry(
        folderPath: String,
        existingId: Long,
        title: String,
        text: String,
        dateIso: String,
        sources: List<String>,
        summarySection: String = "",
        qaItems: List<DiaryQaItem> = emptyList(),
        rawNotes: String = "",
        compiledWithGemini: Boolean = false,
        places: List<DiaryPlace> = emptyList(),
        includeSummary: Boolean? = null,
        activity: Activity? = null,
        onSaved: (DiaryEntryModel) -> Unit,
    ) {
        viewModelScope.launch {
            val updated = diaryStore.updateEntry(
                folderPath = folderPath,
                existingId = existingId,
                title = title,
                text = text,
                dateIso = dateIso,
                currentSources = sources,
                summarySection = summarySection,
                qaItems = qaItems,
                rawNotes = rawNotes,
                compiledWithGemini = compiledWithGemini,
                places = places,
                driveSyncPending = true,
                includeSummary = includeSummary,
            )
            repository.recordDiaryRevival(updated.id)
            loadEntries()
            onSaved(updated)
            trySilentDriveSyncIfConnected(activity, updated.folderPath)
        }
    }

    fun deleteEntry(folderPath: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            val existing = diaryStore.loadEntry(folderPath)
            if (existing != null) {
                repository.recordDiaryDeletion(existing.id)
            }
            diaryStore.deleteEntry(folderPath)
            loadEntries()
            onDone()
        }
    }

    fun dismissStatusBanner() {
        _uiState.update { it.copy(statusBanner = null, isStatusError = false) }
    }

    private fun isNetworkAvailable(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    class Factory(
        private val diaryStore: DiaryFileStore,
        private val repository: RemainderrRepository,
        private val secureConfigStore: SecureConfigStore,
        private val googleDriveSyncManager: GoogleDriveSyncManager,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DiaryViewModel(
                diaryStore = diaryStore,
                repository = repository,
                secureConfigStore = secureConfigStore,
                googleDriveSyncManager = googleDriveSyncManager,
            ) as T
        }
    }
}
