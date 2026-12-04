package com.example.ui.exams

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.AcademicSummaryEntity
import com.example.data.local.AcademicUpdateEntity
import com.example.data.local.DetectedExamRegistrationEntity
import com.example.data.local.ExamRegistrationEntity
import com.example.data.local.ExamResultEntity
import com.example.data.local.ExamStreamEntity
import com.example.data.local.ExamSubjectMarkEntity
import com.example.data.local.ExamYearConfigEntity
import com.example.data.local.SecureConfigStore
import com.example.data.local.TrackedUpdateRuleEntity
import com.example.data.repository.RemainderrRepository
import com.example.notifications.DailySummaryCoordinator
import com.example.notifications.DailySummaryOutcome
import com.example.notifications.ExamRegistrationDetector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

enum class ExamsTab {
    REGISTRATION,
    RESULTS,
    UPDATES,
}

data class SubjectDraftInput(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val marksObtained: String = "",
    val outOfThisTerm: String = "",
    val outOfFinal: String = "",
)

data class ExamsUiState(
    val activeTab: ExamsTab = ExamsTab.REGISTRATION,
    val selectedYear: Int = LocalDate.now().year,
    val availableYears: List<Int> = listOf(LocalDate.now().year),
    val registrations: List<ExamRegistrationEntity> = emptyList(),
    val nextUpcomingExam: ExamRegistrationEntity? = null,
    val otherRegistrations: List<ExamRegistrationEntity> = emptyList(),
    val topCardTone: ExamCardTone = ExamCardTone.RED,
    val hasOverdueIncomplete: Boolean = false,
    val streamSuggestions: List<String> = emptyList(),
    val streamSummaries: List<StreamSummaryModel> = emptyList(),
    val resultsWithMarks: List<ExamResultWithMarks> = emptyList(),
    val deansAwardSummary: DeansAwardSummary = DeansAwardSummary(
        year = LocalDate.now().year,
        examCount = 0,
        yearAverage = 0.0,
        neededInRemaining = TargetRequirement.Needed(70.0),
        status = DeansAwardStatus.ON_TRACK,
        hasExamBelow70Closed = false,
    ),
    val trackedGroupRules: List<TrackedUpdateRuleEntity> = emptyList(),
    val trackedGroupUpdates: List<AcademicUpdateEntity> = emptyList(),
    val academicSummaries: List<AcademicSummaryEntity> = emptyList(),
    val detectedRegistrations: List<DetectedExamRegistrationEntity> = emptyList(),
    val isScanningRegistrations: Boolean = false,
    val updatesFeedbackMessage: String? = null,
    val isGeneratingGeminiSummary: Boolean = false,
    val isGeminiKeyConfigured: Boolean = false,
    val selectedGeminiModelId: String = SecureConfigStore.DEFAULT_GEMINI_MODEL_ID,
)

class ExamsViewModel(
    private val appContext: Context,
    private val repository: RemainderrRepository,
    private val secureConfigStore: SecureConfigStore,
) : ViewModel() {

    private val activeTab = MutableStateFlow(ExamsTab.REGISTRATION)
    private val selectedYear = MutableStateFlow(LocalDate.now().year)
    private val updatesFeedbackMessage = MutableStateFlow<String?>(null)
    private val isGeneratingGeminiSummary = MutableStateFlow(false)
    private val isScanningRegistrations = MutableStateFlow(false)
    private val geminiConfigRefreshTrigger = MutableStateFlow(0)

    private val updatesFlow = combine(
        combine(
            repository.trackedUpdateRules,
            repository.trackedGroupUpdates,
            repository.academicSummaries,
            repository.detectedExamRegistrations,
        ) { rules, groupUpdates, summaries, detectedRegs ->
            UpdatesSources(
                rules = rules,
                groupUpdates = groupUpdates,
                summaries = summaries,
                detectedRegistrations = detectedRegs.filter { !it.isAddedToExams },
            )
        },
        updatesFeedbackMessage,
        isGeneratingGeminiSummary,
        isScanningRegistrations,
        geminiConfigRefreshTrigger,
    ) { sources, feedback, generating, scanning, _ ->
        UpdatesBundle(
            groupRules = sources.rules.filter { it.ruleType == TrackedUpdateRuleEntity.RULE_TYPE_GROUP },
            groupUpdates = sources.groupUpdates,
            summaries = sources.summaries,
            detectedRegistrations = sources.detectedRegistrations,
            feedback = feedback,
            isGenerating = generating,
            isScanning = scanning,
        )
    }

    val uiState: StateFlow<ExamsUiState> = combine(
        activeTab,
        selectedYear,
        repository.examRegistrations,
        repository.examStreams,
        repository.examResults,
        repository.examSubjectMarks,
        repository.examYearConfigs,
        updatesFlow,
    ) { values ->
        val tab = values[0] as ExamsTab
        val year = values[1] as Int
        @Suppress("UNCHECKED_CAST")
        val registrations = values[2] as List<ExamRegistrationEntity>
        @Suppress("UNCHECKED_CAST")
        val streams = values[3] as List<ExamStreamEntity>
        @Suppress("UNCHECKED_CAST")
        val results = values[4] as List<ExamResultEntity>
        @Suppress("UNCHECKED_CAST")
        val subjectMarks = values[5] as List<ExamSubjectMarkEntity>
        @Suppress("UNCHECKED_CAST")
        val yearConfigs = values[6] as List<ExamYearConfigEntity>
        val updatesBundle = values[7] as UpdatesBundle

        val today = LocalDate.now()
        val nextUpcoming = ExamCalculations.selectNextUpcomingExam(registrations, today)
        val others = registrations
            .filter { it.id != nextUpcoming?.id }
            .sortedByDescending { it.examDate }
        val tone = ExamCalculations.topCardTone(registrations, nextUpcoming, today)
        val hasOverdue = registrations.any { reg ->
            val d = ExamCalculations.parseDate(reg.examDate)
            !reg.isCompleted && d != null && d.isBefore(today)
        }

        val marksByExam = subjectMarks.groupBy { it.examResultId }
        val resultsWithMarks = results.map { res ->
            ExamResultWithMarks(
                result = res,
                subjects = marksByExam[res.id].orEmpty().sortedBy { it.sortOrder },
            )
        }

        val streamSummaries = streams.map { stream ->
            val streamExams = resultsWithMarks.filter { it.result.streamId == stream.id }
            val avg = ExamCalculations.calculateStreamAverage(streamExams)
            val completedWeight = streamExams.sumOf { it.result.totalOutOfFinal.coerceAtLeast(0.0) }
            val remainingWeight = (100.0 - completedWeight).coerceAtLeast(0.0)
            StreamSummaryModel(
                stream = stream,
                exams = streamExams,
                averagePercentage = avg,
                completedWeightPercent = completedWeight,
                remainingWeightPercent = remainingWeight,
                passRequirement = ExamCalculations.calculateExpectedAverageNeeded(streamExams, 50.0),
                distinctionRequirement = ExamCalculations.calculateExpectedAverageNeeded(streamExams, 70.0),
            )
        }

        val currentYear = today.year
        val years = (results.map { it.year } + yearConfigs.map { it.year } + listOf(currentYear, year))
            .distinct()
            .sortedDescending()
        val totalExamsTargetForYear = yearConfigs.firstOrNull { it.year == year }?.totalExams
        val suggestions = (streams.map { it.name.trim() } + registrations.map { it.stream.trim() })
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
            .sorted()

        ExamsUiState(
            activeTab = tab,
            selectedYear = year,
            availableYears = years,
            registrations = registrations,
            nextUpcomingExam = nextUpcoming,
            otherRegistrations = others,
            topCardTone = tone,
            hasOverdueIncomplete = hasOverdue,
            streamSuggestions = suggestions,
            streamSummaries = streamSummaries,
            resultsWithMarks = resultsWithMarks,
            deansAwardSummary = ExamCalculations.calculateDeansAwardSummary(
                allResults = resultsWithMarks,
                year = year,
                totalExamsTarget = totalExamsTargetForYear,
            ),
            trackedGroupRules = updatesBundle.groupRules,
            trackedGroupUpdates = updatesBundle.groupUpdates,
            academicSummaries = updatesBundle.summaries,
            detectedRegistrations = updatesBundle.detectedRegistrations,
            isScanningRegistrations = updatesBundle.isScanning,
            updatesFeedbackMessage = updatesBundle.feedback,
            isGeneratingGeminiSummary = updatesBundle.isGenerating,
            isGeminiKeyConfigured = secureConfigStore.getGeminiApiKey().isNotBlank(),
            selectedGeminiModelId = secureConfigStore.getGeminiModelId(),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ExamsUiState(
            isGeminiKeyConfigured = secureConfigStore.getGeminiApiKey().isNotBlank(),
            selectedGeminiModelId = secureConfigStore.getGeminiModelId(),
        ),
    )

    init {
        ensureDailyGeminiSummary()
    }

    fun setTab(tab: ExamsTab) {
        activeTab.value = tab
        if (tab == ExamsTab.UPDATES || tab == ExamsTab.REGISTRATION) {
            ensureDailyGeminiSummary()
        }
    }

    fun setSelectedYear(year: Int) {
        selectedYear.value = year
    }

    fun saveTotalExamsForYear(year: Int, totalExams: Int?) {
        viewModelScope.launch {
            repository.saveExamYearConfig(year, totalExams)
        }
    }

    fun saveExamRegistration(
        existingId: String?,
        stream: String,
        examName: String,
        examDate: LocalDate,
        isRegistered: Boolean,
        isCompleted: Boolean,
        receiptPath: String?,
        previousReceiptPath: String?,
    ) {
        viewModelScope.launch {
            if (previousReceiptPath != null && previousReceiptPath != receiptPath) {
                repository.deleteReceiptFile(previousReceiptPath)
            }
            val entity = ExamRegistrationEntity(
                id = existingId ?: UUID.randomUUID().toString(),
                stream = stream.trim(),
                examName = examName.trim(),
                examDate = examDate.toString(),
                isRegistered = isRegistered,
                isCompleted = isCompleted,
                receiptPath = if (isRegistered) receiptPath else null,
                updatedAt = System.currentTimeMillis(),
            )
            if (!isRegistered && receiptPath != null) {
                repository.deleteReceiptFile(receiptPath)
            }
            repository.saveExamRegistration(entity)
        }
    }

    suspend fun importReceiptFromUri(uri: Uri): String? {
        return repository.saveReceiptFromUri(uri)
    }

    fun toggleRegistered(item: ExamRegistrationEntity) {
        viewModelScope.launch {
            repository.toggleExamRegistered(item.id, item.isRegistered)
        }
    }

    fun toggleCompleted(item: ExamRegistrationEntity) {
        viewModelScope.launch {
            repository.toggleExamCompleted(item.id, item.isCompleted)
        }
    }

    fun deleteRegistration(id: String) {
        viewModelScope.launch {
            repository.deleteExamRegistration(id)
        }
    }

    fun saveStream(existingId: String?, name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val currentStreams = repository.getExamStreamsOnce()
            val entity = if (existingId != null) {
                val existing = currentStreams.firstOrNull { it.id == existingId }
                ExamStreamEntity(
                    id = existingId,
                    name = trimmed,
                    sortOrder = existing?.sortOrder ?: currentStreams.size,
                    updatedAt = System.currentTimeMillis(),
                )
            } else {
                ExamStreamEntity(
                    id = UUID.randomUUID().toString(),
                    name = trimmed,
                    sortOrder = currentStreams.size,
                    updatedAt = System.currentTimeMillis(),
                )
            }
            repository.saveExamStream(entity)
        }
    }

    fun deleteStream(streamId: String) {
        viewModelScope.launch {
            repository.deleteExamStream(streamId)
        }
    }

    fun saveExamResult(
        existingResultId: String?,
        streamId: String,
        examName: String,
        term: String,
        year: Int,
        totalOutOfFinal: Double,
        totalOutOfThisTerm: Double,
        subjects: List<SubjectDraftInput>,
    ) {
        viewModelScope.launch {
            val resultId = existingResultId ?: UUID.randomUUID().toString()
            val now = System.currentTimeMillis()
            val resultEntity = ExamResultEntity(
                id = resultId,
                streamId = streamId,
                examName = examName.trim(),
                term = term.trim(),
                year = year,
                totalOutOfFinal = totalOutOfFinal,
                totalOutOfThisTerm = totalOutOfThisTerm,
                updatedAt = now,
            )
            val markEntities = subjects.mapIndexed { index, draft ->
                ExamSubjectMarkEntity(
                    id = draft.id,
                    examResultId = resultId,
                    name = draft.name.trim(),
                    marksObtained = draft.marksObtained.toDoubleOrNull() ?: 0.0,
                    outOfThisTerm = draft.outOfThisTerm.toDoubleOrNull() ?: 0.0,
                    outOfFinal = draft.outOfFinal.toDoubleOrNull() ?: 0.0,
                    sortOrder = index,
                    updatedAt = now,
                )
            }
            repository.saveExamResultWithSubjects(resultEntity, markEntities)
        }
    }

    fun deleteExamResult(resultId: String) {
        viewModelScope.launch {
            repository.deleteExamResult(resultId)
        }
    }

    fun ensureDailyGeminiSummary() {
        geminiConfigRefreshTrigger.value += 1
        viewModelScope.launch {
            DailySummaryCoordinator.generateDailySummaryIfNeeded(
                context = appContext,
                forceManual = false,
            )
            runCatching {
                ExamRegistrationDetector.scanUnscannedSummaries(appContext)
            }
            geminiConfigRefreshTrigger.value += 1
        }
    }

    fun scanSummariesForRegistrationsNow() {
        if (isScanningRegistrations.value) return
        geminiConfigRefreshTrigger.value += 1
        viewModelScope.launch {
            if (secureConfigStore.getGeminiApiKey().isBlank()) {
                updatesFeedbackMessage.value = "Configure your Gemini API key in AI Config to scan WhatsApp summaries."
                return@launch
            }
            isScanningRegistrations.value = true
            try {
                val found = ExamRegistrationDetector.scanUnscannedSummaries(appContext)
                updatesFeedbackMessage.value = if (found > 0) {
                    "Found $found exam registration update(s) from WhatsApp summaries."
                } else {
                    "No new exam registration notices found in recent summaries."
                }
            } finally {
                isScanningRegistrations.value = false
                geminiConfigRefreshTrigger.value += 1
            }
        }
    }

    fun markDetectedRegistrationAdded(id: String) {
        viewModelScope.launch {
            repository.markDetectedExamRegistrationAdded(id, added = true)
        }
    }

    fun dismissDetectedRegistration(id: String) {
        viewModelScope.launch {
            repository.deleteDetectedExamRegistration(id)
        }
    }

    fun generateGeminiDaySummaryNow() {
        geminiConfigRefreshTrigger.value += 1
        if (isGeneratingGeminiSummary.value) return
        viewModelScope.launch {
            isGeneratingGeminiSummary.value = true
            try {
                when (
                    val outcome = DailySummaryCoordinator.generateDailySummaryIfNeeded(
                        context = appContext,
                        forceManual = true,
                    )
                ) {
                    is DailySummaryOutcome.Created -> {
                        val dateText = Instant.ofEpochMilli(
                            outcome.summary.windowStartMillis.takeIf { it > 0L } ?: outcome.summary.createdAt,
                        )
                            .atZone(ZoneId.systemDefault())
                            .toLocalDate()
                            .format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.US))
                        updatesFeedbackMessage.value = if (outcome.updatedDaysCount > 1) {
                            "Updated ${outcome.updatedDaysCount} daily summaries."
                        } else {
                            "Updated $dateText summary (${outcome.summary.messageCount} msgs)."
                        }
                    }
                    is DailySummaryOutcome.Skipped -> {
                        updatesFeedbackMessage.value = outcome.reason
                    }
                    is DailySummaryOutcome.Error -> {
                        updatesFeedbackMessage.value = outcome.message
                    }
                    DailySummaryOutcome.AlreadyDoneToday -> Unit
                }
            } finally {
                isGeneratingGeminiSummary.value = false
                geminiConfigRefreshTrigger.value += 1
            }
        }
    }

    fun addManualSummaryEntry(
        groupLabel: String,
        summaryText: String,
    ) {
        val cleanText = summaryText.trim()
        if (cleanText.isEmpty()) return
        val cleanGroup = groupLabel.trim().ifBlank { "Manual Entry" }
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            repository.saveAcademicSummary(
                AcademicSummaryEntity(
                    id = "manual_${UUID.randomUUID()}",
                    windowStartMillis = now,
                    windowEndMillis = now,
                    groupSummary = cleanGroup,
                    messageCount = 0,
                    summaryText = cleanText,
                    isManual = true,
                    createdAt = now,
                ),
            )
            updatesFeedbackMessage.value = "Summary entry added."
        }
    }

    fun deleteAcademicSummary(id: String) {
        viewModelScope.launch {
            if (id.startsWith("daily_gemini_")) {
                secureConfigStore.markMsgSummaryDayDismissed(id.removePrefix("daily_gemini_"))
            }
            repository.deleteAcademicSummary(id)
        }
    }

    fun deleteAcademicUpdate(id: String) {
        viewModelScope.launch {
            repository.deleteAcademicUpdate(id)
        }
    }

    fun clearTrackedGroupUpdates() {
        viewModelScope.launch {
            repository.clearAcademicUpdatesBySourceType(TrackedUpdateRuleEntity.RULE_TYPE_GROUP)
        }
    }

    fun dismissUpdatesFeedback() {
        updatesFeedbackMessage.value = null
    }

    private data class UpdatesSources(
        val rules: List<TrackedUpdateRuleEntity>,
        val groupUpdates: List<AcademicUpdateEntity>,
        val summaries: List<AcademicSummaryEntity>,
        val detectedRegistrations: List<DetectedExamRegistrationEntity>,
    )

    private data class UpdatesBundle(
        val groupRules: List<TrackedUpdateRuleEntity>,
        val groupUpdates: List<AcademicUpdateEntity>,
        val summaries: List<AcademicSummaryEntity>,
        val detectedRegistrations: List<DetectedExamRegistrationEntity>,
        val feedback: String?,
        val isGenerating: Boolean,
        val isScanning: Boolean,
    )

    class Factory(
        private val appContext: Context,
        private val repository: RemainderrRepository,
        private val secureConfigStore: SecureConfigStore,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ExamsViewModel(appContext.applicationContext, repository, secureConfigStore) as T
        }
    }
}
