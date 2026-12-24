package com.example.ui.diary

import android.app.Activity
import android.content.Intent
import android.content.IntentSender
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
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
import com.example.notifications.CompiledDiaryDraft
import com.example.notifications.GeminiNotificationSummarizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class DaySummaryImportResult(
    val summaryText: String,
    val completedTasks: Int,
    val totalTasks: Int,
    val gitHubCommits: Int,
    val gitHubRepos: Int,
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
    val compiledStory: String = "",
    val rawNotes: String = "",
    val summarySection: String = "",
    val completedTasksCount: Int = 0,
    val totalTasksCount: Int = 0,
    val gitHubCommitsCount: Int = 0,
    val gitHubRepoCount: Int = 0,
    val hasImportedSummary: Boolean = false,
    val isImportingSummary: Boolean = false,
    val qaItems: List<DiaryQaItem> = GeminiNotificationSummarizer.defaultDiaryQuestions()
        .map { DiaryQaItem(question = it, answer = "") },
    val activeQaIndex: Int = 0,
    val isGeneratingQuestions: Boolean = false,
    val stagedImages: List<StagedDiaryImage> = emptyList(),
    val places: List<DiaryPlace> = emptyList(),
    val filterImagesToSelectedDayOnly: Boolean = false,
    val isProcessingImages: Boolean = false,
    val isCompilingGemini: Boolean = false,
    val compiledWithGemini: Boolean = false,
    val geminiError: String? = null,
    val isGeminiKeyConfigured: Boolean = false,
)

private enum class PendingDiaryDriveOp {
    UPLOAD_SINGLE_ENTRY,
    SYNC_ALL_DIARY,
}

data class DiaryUiState(
    val entries: List<DiaryEntryModel> = emptyList(),
    val plannedPlaces: List<PlannedPlace> = emptyList(),
    val activeDiaryTab: DiaryTab = DiaryTab.JOURNAL,
    val mapFilter: TravelMapFilter = TravelMapFilter.ALL,
    val focusedMapTarget: Pair<Double, Double>? = null,
    val composer: DiaryComposerState = DiaryComposerState(),
    val isBusyDrive: Boolean = false,
    val pendingDriveResolution: IntentSender? = null,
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

    private var pendingDriveOp: PendingDiaryDriveOp? = null
    private var pendingDriveEntry: DiaryEntryModel? = null
    private var pendingAfterDriveSuccess: ((DiaryEntryModel) -> Unit)? = null
    private var pendingPreselectedPlace: DiaryPlace? = null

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
            discoverCandidateImagesForDate(initialDate, replaceAutoDiscovered = true)
            importDaySummaryForComposer(initialDate)
        }
    }

    fun setComposerDate(newDate: LocalDate) {
        val targetIso = newDate.toString()
        _uiState.update { state ->
            val updatedStaged = state.composer.stagedImages.map { img ->
                img.copy(matchesSelectedDay = img.captureDayIso == targetIso)
            }
            state.copy(
                composer = state.composer.copy(
                    selectedDate = newDate,
                    stagedImages = updatedStaged,
                    hasImportedSummary = false,
                ),
            )
        }
        discoverCandidateImagesForDate(newDate, replaceAutoDiscovered = true)
        importDaySummaryForComposer(newDate)
    }

    fun updateComposerTitle(title: String) {
        _uiState.update { it.copy(composer = it.composer.copy(title = title)) }
    }

    fun updateComposerStory(story: String) {
        _uiState.update { it.copy(composer = it.composer.copy(compiledStory = story)) }
    }

    fun updateComposerRawNotes(notes: String) {
        _uiState.update { it.copy(composer = it.composer.copy(rawNotes = notes)) }
    }

    fun updateComposerSummarySection(summary: String) {
        _uiState.update { it.copy(composer = it.composer.copy(summarySection = summary)) }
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

    fun addCustomQuestion(questionText: String) {
        val trimmed = questionText.trim()
        if (trimmed.isEmpty()) return
        _uiState.update { state ->
            val updated = state.composer.qaItems + DiaryQaItem(question = trimmed, answer = "")
            state.copy(
                composer = state.composer.copy(
                    qaItems = updated,
                    activeQaIndex = updated.lastIndex,
                ),
            )
        }
    }

    fun toggleFilterImagesToDay() {
        _uiState.update { state ->
            state.copy(
                composer = state.composer.copy(
                    filterImagesToSelectedDayOnly = !state.composer.filterImagesToSelectedDayOnly,
                ),
            )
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

    fun removeStagedImage(imageId: String) {
        _uiState.update { state ->
            val updated = state.composer.stagedImages.filterNot { it.id == imageId }
            state.copy(composer = state.composer.copy(stagedImages = updated))
        }
    }

    fun importPickedImagesToComposer(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val targetDate = _uiState.value.composer.selectedDate
        viewModelScope.launch {
            _uiState.update { it.copy(composer = it.composer.copy(isProcessingImages = true)) }
            val staged = diaryStore.stageAndCompressPickedUris(uris, targetDate)
            _uiState.update { state ->
                val existingNames = state.composer.stagedImages.map { it.displayName }.toSet()
                val newOnes = staged.filter { it.displayName !in existingNames || it.captureDayIso == null }
                val combined = state.composer.stagedImages + if (newOnes.isNotEmpty()) newOnes else staged
                state.copy(
                    composer = state.composer.copy(
                        stagedImages = combined,
                        isProcessingImages = false,
                    ),
                )
            }
        }
    }

    private fun discoverCandidateImagesForDate(
        date: LocalDate,
        replaceAutoDiscovered: Boolean,
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(composer = it.composer.copy(isProcessingImages = true)) }
            val discovered = diaryStore.discoverDayImagesFromAppScope(date)
            _uiState.update { state ->
                val keptPicked = if (replaceAutoDiscovered) {
                    state.composer.stagedImages.filter { it.selected }
                } else {
                    state.composer.stagedImages
                }
                val keptNames = keptPicked.map { it.displayName }.toSet()
                val merged = keptPicked + discovered.filter { it.displayName !in keptNames }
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
                        gitHubCommitsCount = result.gitHubCommits,
                        gitHubRepoCount = result.gitHubRepos,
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
            dayCommits.forEach { if (it.repoFullName.isNotBlank()) add(it.repoFullName) }
        }
        val totalCommitCount = maxOf(dayCommits.size, gitHubDailySummary?.commitCount ?: 0)
        val totalRepoCount = maxOf(
            distinctRepos.size,
            gitHubDailySummary?.repoSummary
                ?.split(",")
                ?.count { it.isNotBlank() } ?: 0,
        )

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
            gitHubCommits = totalCommitCount,
            gitHubRepos = totalRepoCount,
        )
    }

    fun generateTailoredQuestions() {
        val composer = _uiState.value.composer
        val apiKey = secureConfigStore.getGeminiApiKey()
        val modelId = secureConfigStore.getGeminiModelId()
        val dateLabel = composer.selectedDate.format(DateTimeFormatter.ofPattern("EEEE, MMM d, yyyy", Locale.US))

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    composer = it.composer.copy(
                        isGeneratingQuestions = true,
                        geminiError = null,
                    ),
                )
            }
            val result = GeminiNotificationSummarizer.generateDiaryQuestions(
                apiKey = apiKey,
                modelId = modelId,
                dateLabel = dateLabel,
                daySummaryContext = composer.summarySection,
            )
            result.onSuccess { questions ->
                val answeredExisting = composer.qaItems.filter { it.answer.isNotBlank() }
                val existingLower = answeredExisting.map { it.question.lowercase() }.toSet()
                val newItems = answeredExisting + questions
                    .filter { it.lowercase() !in existingLower }
                    .map { DiaryQaItem(question = it, answer = "") }
                _uiState.update { state ->
                    state.copy(
                        composer = state.composer.copy(
                            qaItems = newItems,
                            activeQaIndex = answeredExisting.size.coerceAtMost(newItems.lastIndex.coerceAtLeast(0)),
                            isGeneratingQuestions = false,
                        ),
                    )
                }
            }.onFailure { err ->
                _uiState.update { state ->
                    state.copy(
                        composer = state.composer.copy(
                            isGeneratingQuestions = false,
                            geminiError = err.message ?: "Unable to generate AI questions.",
                        ),
                    )
                }
            }
        }
    }

    fun compileComposerWithGemini() {
        val composer = _uiState.value.composer
        val apiKey = secureConfigStore.getGeminiApiKey()
        val modelId = secureConfigStore.getGeminiModelId()
        val dateLabel = composer.selectedDate.format(DateTimeFormatter.ofPattern("EEEE, MMM d, yyyy", Locale.US))
        val selectedImgPaths = composer.stagedImages.filter { it.selected }.map { it.localFilePath }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    composer = it.composer.copy(
                        isCompilingGemini = true,
                        geminiError = null,
                    ),
                )
            }
            val result = GeminiNotificationSummarizer.compileDiaryEntry(
                apiKey = apiKey,
                modelId = modelId,
                dateLabel = dateLabel,
                daySummary = composer.summarySection,
                qaPairs = composer.qaItems,
                rawNotes = composer.rawNotes.ifBlank { composer.compiledStory },
                compressedImagePaths = selectedImgPaths,
            )
            result.onSuccess { draft ->
                _uiState.update { state ->
                    state.copy(
                        composer = state.composer.copy(
                            title = draft.title,
                            compiledStory = draft.body,
                            compiledWithGemini = true,
                            isCompilingGemini = false,
                            geminiError = null,
                        ),
                    )
                }
            }.onFailure { err ->
                _uiState.update { state ->
                    state.copy(
                        composer = state.composer.copy(
                            isCompilingGemini = false,
                            geminiError = err.message ?: "Gemini could not compile the entry.",
                        ),
                    )
                }
            }
        }
    }

    suspend fun compileExistingEntryWithGemini(
        date: LocalDate,
        summarySection: String,
        qaItems: List<DiaryQaItem>,
        notes: String,
        imagePaths: List<String>,
    ): Result<CompiledDiaryDraft> {
        val apiKey = secureConfigStore.getGeminiApiKey()
        val modelId = secureConfigStore.getGeminiModelId()
        val dateLabel = date.format(DateTimeFormatter.ofPattern("EEEE, MMM d, yyyy", Locale.US))
        return GeminiNotificationSummarizer.compileDiaryEntry(
            apiKey = apiKey,
            modelId = modelId,
            dateLabel = dateLabel,
            daySummary = summarySection,
            qaPairs = qaItems,
            rawNotes = notes,
            compressedImagePaths = imagePaths.filter { it.startsWith("/") },
        )
    }

    suspend fun generateQuestionsForExistingEntry(
        date: LocalDate,
        summarySection: String,
    ): Result<List<String>> {
        val apiKey = secureConfigStore.getGeminiApiKey()
        val modelId = secureConfigStore.getGeminiModelId()
        val dateLabel = date.format(DateTimeFormatter.ofPattern("EEEE, MMM d, yyyy", Locale.US))
        return GeminiNotificationSummarizer.generateDiaryQuestions(
            apiKey = apiKey,
            modelId = modelId,
            dateLabel = dateLabel,
            daySummaryContext = summarySection,
        )
    }

    suspend fun compressPickedUrisForEdit(
        uris: List<Uri>,
        targetDate: LocalDate,
    ): List<StagedDiaryImage> {
        return diaryStore.stageAndCompressPickedUris(uris, targetDate)
    }

    fun saveComposerEntry(
        activity: Activity? = null,
        alsoSaveToDrive: Boolean = false,
        onSaved: (DiaryEntryModel) -> Unit,
    ) {
        val composer = _uiState.value.composer
        val selectedImgPaths = composer.stagedImages.filter { it.selected }.map { it.localFilePath }
        val resolvedStory = composer.compiledStory.ifBlank { composer.rawNotes }.trim()
        val resolvedIso = composer.selectedDate.atStartOfDay(ZoneId.systemDefault()).toInstant().toString()

        viewModelScope.launch {
            val saved = diaryStore.createEntry(
                title = composer.title.ifBlank {
                    "Journal — ${composer.selectedDate.format(DateTimeFormatter.ofPattern("MMM d", Locale.US))}"
                },
                text = resolvedStory,
                dateIso = resolvedIso,
                imageSources = selectedImgPaths,
                summarySection = composer.summarySection,
                qaItems = composer.qaItems,
                rawNotes = composer.rawNotes,
                compiledWithGemini = composer.compiledWithGemini,
                places = composer.places,
            )
            repository.recordDiaryRevival(saved.id)
            diaryStore.clearStagingDir()
            loadEntries()
            if (alsoSaveToDrive && activity != null) {
                saveSingleEntryToDrive(activity, saved) { updated ->
                    onSaved(updated)
                }
            } else {
                onSaved(saved)
            }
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
            )
            repository.recordDiaryRevival(updated.id)
            loadEntries()
            onSaved(updated)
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

    fun saveSingleEntryToDrive(
        activity: Activity,
        entry: DiaryEntryModel,
        onComplete: (DiaryEntryModel) -> Unit = {},
    ) {
        if (_uiState.value.isBusyDrive) return
        pendingDriveOp = PendingDiaryDriveOp.UPLOAD_SINGLE_ENTRY
        pendingDriveEntry = entry
        pendingAfterDriveSuccess = onComplete
        requestDriveAuthAndExecute(activity)
    }

    fun syncAllDiaryToDrive(activity: Activity) {
        if (_uiState.value.isBusyDrive) return
        pendingDriveOp = PendingDiaryDriveOp.SYNC_ALL_DIARY
        pendingDriveEntry = null
        pendingAfterDriveSuccess = null
        requestDriveAuthAndExecute(activity)
    }

    private fun requestDriveAuthAndExecute(activity: Activity) {
        _uiState.update { it.copy(isBusyDrive = true, statusBanner = null, isStatusError = false) }
        viewModelScope.launch {
            val authResult = runCatching { googleDriveSyncManager.requestAuthorization(activity) }
            authResult.onSuccess { result ->
                if (result.hasResolution() && result.pendingIntent != null) {
                    _uiState.update {
                        it.copy(
                            isBusyDrive = false,
                            pendingDriveResolution = result.pendingIntent!!.intentSender,
                        )
                    }
                } else {
                    val token = result.accessToken
                    if (!token.isNullOrBlank()) {
                        executePendingDriveOp(token)
                    } else {
                        clearPendingDriveOp()
                        _uiState.update {
                            it.copy(
                                isBusyDrive = false,
                                statusBanner = "Could not obtain Google Drive access token.",
                                isStatusError = true,
                            )
                        }
                    }
                }
            }.onFailure { err ->
                clearPendingDriveOp()
                _uiState.update {
                    it.copy(
                        isBusyDrive = false,
                        statusBanner = err.message ?: "Google Drive sign-in failed.",
                        isStatusError = true,
                    )
                }
            }
        }
    }

    fun consumeDriveResolution() {
        _uiState.update { it.copy(pendingDriveResolution = null) }
    }

    fun handleDriveResolutionResult(activity: Activity, resultCode: Int, data: Intent?) {
        if (data == null && resultCode != Activity.RESULT_OK) {
            clearPendingDriveOp()
            _uiState.update {
                it.copy(
                    isBusyDrive = false,
                    statusBanner = "Google Drive sign-in canceled.",
                    isStatusError = true,
                )
            }
            return
        }
        _uiState.update { it.copy(isBusyDrive = true) }
        viewModelScope.launch {
            val authResult = runCatching {
                googleDriveSyncManager.getAuthorizationResultFromIntent(activity, data)
            }
            authResult.onSuccess { res ->
                val token = res.accessToken
                if (!token.isNullOrBlank()) {
                    executePendingDriveOp(token)
                } else {
                    clearPendingDriveOp()
                    _uiState.update {
                        it.copy(
                            isBusyDrive = false,
                            statusBanner = "Google Drive sign-in did not return an access token.",
                            isStatusError = true,
                        )
                    }
                }
            }.onFailure { err ->
                clearPendingDriveOp()
                _uiState.update {
                    it.copy(
                        isBusyDrive = false,
                        statusBanner = err.message ?: "Google Drive authorization error.",
                        isStatusError = true,
                    )
                }
            }
        }
    }

    private suspend fun executePendingDriveOp(accessToken: String) {
        val op = pendingDriveOp
        val targetEntry = pendingDriveEntry
        val callback = pendingAfterDriveSuccess
        clearPendingDriveOp()

        when (op) {
            PendingDiaryDriveOp.UPLOAD_SINGLE_ENTRY -> {
                if (targetEntry == null) {
                    _uiState.update { it.copy(isBusyDrive = false) }
                    return
                }
                val result = googleDriveSyncManager.saveDiaryEntryToDrive(accessToken, targetEntry)
                result.onSuccess { updated ->
                    loadEntries()
                    _uiState.update {
                        it.copy(
                            isBusyDrive = false,
                            statusBanner = "Saved to Drive: Remainderr Sync/Diary/${updated.dayIso}/ (${updated.imagePaths.size} photo(s) + text)",
                            isStatusError = false,
                        )
                    }
                    callback?.invoke(updated)
                }.onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isBusyDrive = false,
                            statusBanner = err.message ?: "Failed to save diary entry to Drive.",
                            isStatusError = true,
                        )
                    }
                }
            }

            PendingDiaryDriveOp.SYNC_ALL_DIARY, null -> {
                val all = diaryStore.loadEntries()
                var syncedCount = 0
                var lastErr: Throwable? = null
                for (entry in all) {
                    val res = googleDriveSyncManager.saveDiaryEntryToDrive(accessToken, entry)
                    if (res.isSuccess) syncedCount++ else lastErr = res.exceptionOrNull()
                }
                loadEntries()
                _uiState.update {
                    if (lastErr != null && syncedCount == 0) {
                        it.copy(
                            isBusyDrive = false,
                            statusBanner = lastErr.message ?: "Diary Drive sync failed.",
                            isStatusError = true,
                        )
                    } else {
                        it.copy(
                            isBusyDrive = false,
                            statusBanner = "Synced $syncedCount diary entry(s) (.txt + compressed photos) to Drive.",
                            isStatusError = false,
                        )
                    }
                }
            }
        }
    }

    private fun clearPendingDriveOp() {
        pendingDriveOp = null
        pendingDriveEntry = null
        pendingAfterDriveSuccess = null
    }

    fun dismissStatusBanner() {
        _uiState.update { it.copy(statusBanner = null, isStatusError = false) }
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
