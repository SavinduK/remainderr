package com.example.ui.exams

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.AcademicUpdateEntity
import com.example.data.local.ExamRegistrationEntity
import com.example.data.local.ExamResultEntity
import com.example.data.local.ExamStreamEntity
import com.example.data.local.ExamSubjectMarkEntity
import com.example.data.local.ExamYearConfigEntity
import com.example.data.local.TrackedUpdateRuleEntity
import com.example.data.repository.RemainderrRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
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
    val trackedUpdateRules: List<TrackedUpdateRuleEntity> = emptyList(),
    val academicUpdates: List<AcademicUpdateEntity> = emptyList(),
)

class ExamsViewModel(
    private val repository: RemainderrRepository,
) : ViewModel() {

    private val activeTab = MutableStateFlow(ExamsTab.REGISTRATION)
    private val selectedYear = MutableStateFlow(LocalDate.now().year)

    private val updatesFlow = combine(
        repository.trackedUpdateRules,
        repository.academicUpdates,
    ) { rules, updates -> rules to updates }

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
        @Suppress("UNCHECKED_CAST")
        val updatesPair = values[7] as Pair<List<TrackedUpdateRuleEntity>, List<AcademicUpdateEntity>>
        val (trackedRules, academicUpdates) = updatesPair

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
            trackedUpdateRules = trackedRules,
            academicUpdates = academicUpdates,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ExamsUiState(),
    )

    fun setTab(tab: ExamsTab) {
        activeTab.value = tab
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

    fun saveTrackedUpdateRule(
        appName: String,
        packageName: String,
        groupName: String,
    ) {
        val cleanPkg = packageName.trim()
        val cleanGroup = groupName.trim()
        val cleanApp = appName.trim().ifBlank { cleanPkg }
        if (cleanPkg.isEmpty() || cleanGroup.isEmpty()) return
        viewModelScope.launch {
            repository.saveTrackedUpdateRule(
                TrackedUpdateRuleEntity(
                    id = UUID.randomUUID().toString(),
                    appName = cleanApp,
                    packageName = cleanPkg,
                    groupName = cleanGroup,
                    isEnabled = true,
                    createdAt = System.currentTimeMillis(),
                ),
            )
        }
    }

    fun toggleTrackedUpdateRule(rule: TrackedUpdateRuleEntity) {
        viewModelScope.launch {
            repository.toggleTrackedUpdateRule(rule.id, rule.isEnabled)
        }
    }

    fun deleteTrackedUpdateRule(id: String) {
        viewModelScope.launch {
            repository.deleteTrackedUpdateRule(id)
        }
    }

    fun deleteAcademicUpdate(id: String) {
        viewModelScope.launch {
            repository.deleteAcademicUpdate(id)
        }
    }

    fun clearAllAcademicUpdates() {
        viewModelScope.launch {
            repository.clearAllAcademicUpdates()
        }
    }

    class Factory(
        private val repository: RemainderrRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ExamsViewModel(repository) as T
        }
    }
}
