package com.example.ui.tasks

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.theme.RemainderrTheme
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

@Composable
fun EditTaskScreen(
    taskId: String,
    viewModel: TasksViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = RemainderrTheme.palette
    val zone = ZoneId.systemDefault()
    val task = remember(state.tasks, taskId) { state.tasks.firstOrNull { it.id == taskId } }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    if (task == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.background)
                .statusBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("edit_task_missing_back"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.ChevronLeft,
                        contentDescription = stringResource(R.string.action_back),
                        tint = palette.title,
                        modifier = Modifier.size(28.dp),
                    )
                }
                Text(
                    text = stringResource(R.string.edit_task_title),
                    color = palette.title,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Task not found",
                    color = palette.subtext,
                    fontSize = 14.sp,
                )
            }
        }
        return
    }

    val initialDate = remember(task.id, task.date) {
        runCatching { Instant.parse(task.date).atZone(zone).toLocalDate() }.getOrNull()
            ?: runCatching { LocalDate.parse(task.date.take(10)) }.getOrNull()
            ?: LocalDate.now(zone)
    }
    val initialStartTime = remember(task.id, task.startTime) {
        task.startTime?.let { iso ->
            runCatching { Instant.parse(iso).atZone(zone).toLocalTime() }.getOrNull()
        }
    }
    val initialEndTime = remember(task.id, task.endTime) {
        task.endTime?.let { iso ->
            runCatching { Instant.parse(iso).atZone(zone).toLocalTime() }.getOrNull()
        }
    }

    TaskEditorForm(
        screenTitle = stringResource(R.string.edit_task_title),
        initialTitle = task.title,
        initialDescription = task.description,
        initialDate = initialDate,
        initialStartTime = initialStartTime,
        initialEndTime = initialEndTime,
        initialIsPinned = task.isPinned,
        initialIsHeaderPinned = task.isHeaderPinned,
        initialIsAutoUpdating = task.isAutoUpdating,
        onBack = onBack,
        onDelete = { showDeleteConfirm = true },
        onSave = { title, description, date, startTime, endTime, isPinned, isHeaderPinned, isAutoUpdating ->
            viewModel.updateTask(
                existing = task,
                title = title,
                description = description,
                date = date,
                startTime = startTime,
                endTime = endTime,
                isPinned = isPinned,
                isHeaderPinned = isHeaderPinned,
                isAutoUpdating = isAutoUpdating,
            )
            onBack()
        },
    )

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = palette.card,
            title = {
                Text(
                    text = stringResource(R.string.delete_task_title),
                    color = palette.title,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.delete_task_subtitle),
                    color = palette.subtext,
                )
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        color = palette.subtext,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        viewModel.deleteTaskById(task.id)
                        onBack()
                    },
                    modifier = Modifier.testTag("confirm_delete_edit_task"),
                ) {
                    Text(
                        text = stringResource(R.string.action_delete),
                        color = palette.taskRed,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
        )
    }
}
