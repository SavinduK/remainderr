package com.example.ui.tasks

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.TaskEntity
import com.example.data.repository.RemainderrRepository
import com.example.ui.notes.toggleMarkdownCheckboxAtLine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId

data class ScheduleImportFeedback(
    val isImporting: Boolean = false,
    val statusTitle: String? = null,
    val statusMessage: String? = null,
    val jumpDate: LocalDate? = null,
)

data class TasksUiState(
    val tasks: List<TaskEntity> = emptyList(),
    val selectedDate: LocalDate = LocalDate.now(),
    val viewMonth: YearMonth = YearMonth.now(),
    val isEditMode: Boolean = false,
    val deleteTargetId: String? = null,
    val isImporting: Boolean = false,
    val importStatusTitle: String? = null,
    val importStatusMessage: String? = null,
    val importedJumpDate: LocalDate? = null,
)

private data class TaskDedupKey(
    val titleLower: String,
    val date: LocalDate?,
    val startTime: String?,
    val endTime: String?,
)

class TasksViewModel(
    private val repository: RemainderrRepository,
) : ViewModel() {

    private val selectedDate = MutableStateFlow(LocalDate.now())
    private val viewMonth = MutableStateFlow(YearMonth.now())
    private val isEditMode = MutableStateFlow(false)
    private val deleteTargetId = MutableStateFlow<String?>(null)
    private val importFeedback = MutableStateFlow(ScheduleImportFeedback())

    val uiState: StateFlow<TasksUiState> = combine(
        repository.tasks,
        selectedDate,
        viewMonth,
        isEditMode,
        combine(deleteTargetId, importFeedback) { delId, feedback -> delId to feedback },
    ) { tasks, selDate, month, edit, (delId, feedback) ->
        TasksUiState(
            tasks = tasks,
            selectedDate = selDate,
            viewMonth = month,
            isEditMode = edit,
            deleteTargetId = delId,
            isImporting = feedback.isImporting,
            importStatusTitle = feedback.statusTitle,
            importStatusMessage = feedback.statusMessage,
            importedJumpDate = feedback.jumpDate,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = TasksUiState(),
    )

    init {
        ensureAutoUpdatingTasksForToday()
    }

    fun ensureAutoUpdatingTasksForToday() {
        viewModelScope.launch {
            runCatching { repository.ensureAutoUpdatingTasksForDate() }
        }
    }

    fun selectDate(date: LocalDate) {
        selectedDate.value = date
        if (YearMonth.from(date) != viewMonth.value) {
            viewMonth.value = YearMonth.from(date)
        }
    }

    fun changeMonth(delta: Long) {
        viewMonth.value = viewMonth.value.plusMonths(delta)
    }

    fun toggleEditMode() {
        isEditMode.value = !isEditMode.value
    }

    fun toggleComplete(task: TaskEntity) {
        viewModelScope.launch {
            repository.toggleTaskCompleted(task.id, task.completed)
        }
    }

    fun toggleTaskCheckboxLine(task: TaskEntity, lineIndex: Int) {
        val updatedDescription = toggleMarkdownCheckboxAtLine(task.description, lineIndex)
        if (updatedDescription == task.description) return
        viewModelScope.launch {
            repository.updateTask(task.copy(description = updatedDescription))
        }
    }

    fun togglePin(task: TaskEntity) {
        viewModelScope.launch {
            repository.toggleTaskPinned(task.id, task.isPinned)
        }
    }

    fun toggleHeaderPin(task: TaskEntity) {
        viewModelScope.launch {
            repository.setTaskHeaderPinned(task.id, !task.isHeaderPinned)
        }
    }

    fun requestDelete(id: String) {
        deleteTargetId.value = id
    }

    fun dismissDelete() {
        deleteTargetId.value = null
    }

    fun confirmDelete() {
        val id = deleteTargetId.value ?: return
        deleteTargetId.value = null
        viewModelScope.launch {
            repository.deleteTask(id)
        }
    }

    fun deleteTaskById(id: String) {
        viewModelScope.launch {
            repository.deleteTask(id)
        }
    }

    fun saveTask(
        title: String,
        description: String,
        date: LocalDate,
        startTime: LocalTime?,
        endTime: LocalTime?,
        isPinned: Boolean = false,
        isHeaderPinned: Boolean = false,
        isAutoUpdating: Boolean = false,
    ) {
        val zone = ZoneId.systemDefault()
        val dateIso = date.atStartOfDay(zone).toInstant().toString()
        val startIso = startTime?.let { date.atTime(it).atZone(zone).toInstant().toString() }
        val endIso = endTime?.let { date.atTime(it).atZone(zone).toInstant().toString() }
        val taskId = System.currentTimeMillis().toString()

        val task = TaskEntity(
            id = taskId,
            title = title.trim(),
            description = description.trim(),
            completed = false,
            date = dateIso,
            startTime = startIso,
            endTime = endIso,
            createdDate = Instant.now().toString(),
            isPinned = isPinned,
            isHeaderPinned = isHeaderPinned,
            isAutoUpdating = isAutoUpdating,
            autoUpdateSeriesId = if (isAutoUpdating) taskId else "",
        )
        viewModelScope.launch {
            repository.addTask(task)
        }
    }

    fun updateTask(
        existing: TaskEntity,
        title: String,
        description: String,
        date: LocalDate,
        startTime: LocalTime?,
        endTime: LocalTime?,
        isPinned: Boolean,
        isHeaderPinned: Boolean,
        isAutoUpdating: Boolean,
    ) {
        val zone = ZoneId.systemDefault()
        val dateIso = date.atStartOfDay(zone).toInstant().toString()
        val startIso = startTime?.let { date.atTime(it).atZone(zone).toInstant().toString() }
        val endIso = endTime?.let { date.atTime(it).atZone(zone).toInstant().toString() }
        val seriesId = if (isAutoUpdating) {
            existing.autoUpdateSeriesId.ifBlank { existing.id }
        } else {
            existing.autoUpdateSeriesId
        }

        val updated = existing.copy(
            title = title.trim(),
            description = description.trim(),
            date = dateIso,
            startTime = startIso,
            endTime = endIso,
            isPinned = isPinned,
            isHeaderPinned = isHeaderPinned,
            isAutoUpdating = isAutoUpdating,
            autoUpdateSeriesId = seriesId,
        )
        viewModelScope.launch {
            repository.updateTask(updated)
        }
    }

    fun importScheduleFiles(context: Context, uris: List<Uri>) {
        if (uris.isEmpty()) return
        val fallbackDate = selectedDate.value
        val zone = ZoneId.systemDefault()
        val appContext = context.applicationContext

        importFeedback.value = ScheduleImportFeedback(isImporting = true)

        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                val existingTasks = repository.getTasksOnce()
                val seenKeys = existingTasks.mapTo(mutableSetOf()) { existing ->
                    TaskDedupKey(
                        titleLower = existing.title.trim().lowercase(),
                        date = runCatching { Instant.parse(existing.date).atZone(zone).toLocalDate() }.getOrNull()
                            ?: runCatching { LocalDate.parse(existing.date.take(10)) }.getOrNull(),
                        startTime = existing.startTime,
                        endTime = existing.endTime,
                    )
                }

                val parsedItems = mutableListOf<ParsedScheduleItem>()
                var parsedFilesCount = 0
                var failedFilesCount = 0
                var skippedDuplicates = 0

                for (uri in uris) {
                    val fileItems = runCatching {
                        val rawJson = appContext.contentResolver.openInputStream(uri)
                            ?.bufferedReader()
                            ?.use { it.readText() }
                            ?: error("Unable to open file")
                        ScheduleJsonImporter.parse(rawJson, defaultDate = fallbackDate, zone = zone)
                    }.getOrNull()

                    if (fileItems == null) {
                        failedFilesCount++
                    } else if (fileItems.isEmpty()) {
                        failedFilesCount++
                    } else {
                        parsedFilesCount++
                        for (item in fileItems) {
                            val key = TaskDedupKey(
                                titleLower = item.entity.title.trim().lowercase(),
                                date = item.localDate,
                                startTime = item.entity.startTime,
                                endTime = item.entity.endTime,
                            )
                            if (!item.hasExplicitId && key in seenKeys) {
                                skippedDuplicates++
                            } else {
                                seenKeys.add(key)
                                parsedItems.add(item)
                            }
                        }
                    }
                }

                val entities = parsedItems.map { it.entity }
                if (entities.isNotEmpty()) {
                    repository.addTasks(entities)
                }

                val today = LocalDate.now(zone)
                val allDates = parsedItems.map { it.localDate }.distinct().sorted()
                val jumpDate = allDates.firstOrNull { !it.isBefore(today) } ?: allDates.firstOrNull()

                val title: String
                val message: String
                when {
                    entities.isNotEmpty() -> {
                        title = "Schedule Imported"
                        val fileWord = if (parsedFilesCount == 1) "file" else "files"
                        val taskWord = if (entities.size == 1) "task" else "tasks"
                        val extras = buildList {
                            if (skippedDuplicates > 0) add("Skipped $skippedDuplicates duplicate(s).")
                            if (failedFilesCount > 0) add("Could not read $failedFilesCount file(s).")
                        }.joinToString(" ")
                        message = "Imported ${entities.size} $taskWord from $parsedFilesCount $fileWord." +
                            if (extras.isNotBlank()) " $extras" else ""
                    }
                    skippedDuplicates > 0 -> {
                        title = "Already Imported"
                        message = "All $skippedDuplicates task(s) from the selected file(s) already exist in your schedule."
                    }
                    else -> {
                        title = "Import Failed"
                        message = "Could not find valid schedule items in the selected JSON file(s). Ensure items include a title/subject and valid JSON formatting."
                    }
                }

                ScheduleImportFeedback(
                    isImporting = false,
                    statusTitle = title,
                    statusMessage = message,
                    jumpDate = jumpDate,
                )
            }

            importFeedback.value = outcome
        }
    }

    fun dismissImportStatus() {
        importFeedback.value = ScheduleImportFeedback()
    }

    fun jumpToImportedDate() {
        val target = importFeedback.value.jumpDate
        importFeedback.value = ScheduleImportFeedback()
        if (target != null) {
            selectDate(target)
        }
    }

    fun eraseAllTasks() {
        viewModelScope.launch {
            repository.eraseAllTasks()
            importFeedback.value = ScheduleImportFeedback(
                isImporting = false,
                statusTitle = "Tasks Erased",
                statusMessage = "All tasks have been erased from your schedule.",
            )
        }
    }

    class Factory(private val repository: RemainderrRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return TasksViewModel(repository) as T
        }
    }
}
