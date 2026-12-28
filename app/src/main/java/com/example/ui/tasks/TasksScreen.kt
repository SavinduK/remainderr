package com.example.ui.tasks

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.TaskEntity
import com.example.ui.notes.MarkdownBlockContent
import com.example.ui.notes.parseMarkdownInlineAnnotatedString
import com.example.ui.theme.RemainderrTheme
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun TasksScreen(
    viewModel: TasksViewModel,
    onAddTaskClick: () -> Unit,
    onEditTaskClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = RemainderrTheme.palette
    val context = LocalContext.current
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)

    var showImportDialog by rememberSaveable { mutableStateOf(false) }
    var showEraseAllDialog by rememberSaveable { mutableStateOf(false) }
    val jsonPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importScheduleFiles(context, uris)
        }
    }

    var isCalendarExpanded by rememberSaveable { mutableStateOf(true) }
    val dragThresholdPx = with(LocalDensity.current) { 36.dp.toPx() }
    var nestedPullOffset by remember { mutableFloatStateOf(0f) }

    val nestedScrollConnection = remember(isCalendarExpanded, dragThresholdPx) {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (source == NestedScrollSource.UserInput && !isCalendarExpanded) {
                    if (available.y > 0f) {
                        nestedPullOffset += available.y
                        if (nestedPullOffset >= dragThresholdPx) {
                            isCalendarExpanded = true
                            nestedPullOffset = 0f
                        }
                    } else if (available.y < 0f) {
                        nestedPullOffset = 0f
                    }
                }
                return Offset.Zero
            }
        }
    }

    val monthGrid = generateMonthGrid(state.viewMonth)
    val selectedDateTasks = state.tasks
        .filter { task -> parseTaskLocalDate(task.date, zone) == state.selectedDate }
        .sortedWith(
            compareByDescending<TaskEntity> { it.isHeaderPinned }
                .thenByDescending { it.isPinned },
        )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding()
            .nestedScroll(nestedScrollConnection),
    ) {
        // Header + Pull-Down Calendar Section
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(isCalendarExpanded, dragThresholdPx) {
                    var dragDelta = 0f
                    detectVerticalDragGestures(
                        onDragStart = { dragDelta = 0f },
                        onDragEnd = { dragDelta = 0f },
                        onDragCancel = { dragDelta = 0f },
                    ) { _, dragAmount ->
                        dragDelta += dragAmount
                        if (!isCalendarExpanded && dragDelta >= dragThresholdPx) {
                            isCalendarExpanded = true
                            dragDelta = 0f
                        } else if (isCalendarExpanded && dragDelta <= -dragThresholdPx) {
                            isCalendarExpanded = false
                            dragDelta = 0f
                        }
                    }
                }
                .padding(horizontal = 22.dp, vertical = 10.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.tasks_title),
                    color = palette.title,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.5).sp,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(palette.card)
                            .border(1.dp, palette.border, CircleShape)
                            .testTag("import_schedule_button")
                            .clickable(enabled = !state.isImporting) { showImportDialog = true },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (state.isImporting) {
                            CircularProgressIndicator(
                                color = palette.taskBlue,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.UploadFile,
                                contentDescription = stringResource(R.string.import_schedule_title),
                                tint = palette.taskBlue,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(palette.taskBlue)
                            .testTag("add_task_button")
                            .clickable(onClick = onAddTaskClick),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = stringResource(R.string.new_task_title),
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = isCalendarExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Month navigation header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp, bottom = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = state.viewMonth.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)),
                            color = palette.subtext,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.2).sp,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            IconButton(
                                onClick = { viewModel.changeMonth(-1) },
                                modifier = Modifier
                                    .size(40.dp)
                                    .testTag("prev_month_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ChevronLeft,
                                    contentDescription = "Previous month",
                                    tint = palette.subtext,
                                )
                            }
                            IconButton(
                                onClick = { viewModel.changeMonth(1) },
                                modifier = Modifier
                                    .size(40.dp)
                                    .testTag("next_month_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ChevronRight,
                                    contentDescription = "Next month",
                                    tint = palette.subtext,
                                )
                            }
                        }
                    }

                    // Weekday row
                    val daysOfWeek = listOf("S", "M", "T", "W", "T", "F", "S")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                    ) {
                        daysOfWeek.forEach { day ->
                            Text(
                                text = day,
                                color = palette.subtext,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    // 5x7 Calendar Grid
                    Column(modifier = Modifier.padding(bottom = 6.dp)) {
                        monthGrid.chunked(7).forEach { week ->
                            Row(modifier = Modifier.fillMaxWidth()) {
                                week.forEach { dateItem ->
                                    val isCurrentMonth = YearMonth.from(dateItem) == state.viewMonth
                                    val isSelected = dateItem == state.selectedDate
                                    val isToday = dateItem == today
                                    val dayTasks = state.tasks.filter { parseTaskLocalDate(it.date, zone) == dateItem }

                                    val dayColor = when {
                                        dayTasks.isEmpty() -> if (isCurrentMonth) palette.text else Color(0xFFC5C5C5)
                                        dayTasks.any { !it.completed && dateItem < today } -> palette.taskRed
                                        dayTasks.any { !it.completed && dateItem >= today } -> palette.taskBlue
                                        dayTasks.all { it.completed } -> palette.taskGreen
                                        else -> if (isCurrentMonth) palette.subtext else Color(0xFFC5C5C5)
                                    }

                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(40.dp)
                                            .clickable { viewModel.selectDate(dateItem) },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clip(CircleShape)
                                                .then(
                                                    if (isSelected) {
                                                        Modifier
                                                            .background(Color(0x143A86FF))
                                                            .drawBehind {
                                                                drawLine(
                                                                    color = Color(0xFF3A86FF),
                                                                    start = Offset(0f, size.height),
                                                                    end = Offset(size.width, size.height),
                                                                    strokeWidth = 2.dp.toPx(),
                                                                )
                                                            }
                                                    } else if (isToday) {
                                                        Modifier.border(1.dp, Color(0xFFA0A0A0), CircleShape)
                                                    } else {
                                                        Modifier
                                                    },
                                                ),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = dateItem.dayOfMonth.toString(),
                                                color = dayColor,
                                                fontSize = 13.sp,
                                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Bold,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom Sheet Container for Selected Date Tasks
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
            color = palette.card,
            shadowElevation = 8.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp),
            ) {
                // Drag Handle & Sheet Header
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(isCalendarExpanded, dragThresholdPx) {
                            var sheetDrag = 0f
                            detectVerticalDragGestures(
                                onDragStart = { sheetDrag = 0f },
                                onDragEnd = { sheetDrag = 0f },
                                onDragCancel = { sheetDrag = 0f },
                            ) { _, dragAmount ->
                                sheetDrag += dragAmount
                                if (!isCalendarExpanded && sheetDrag >= dragThresholdPx) {
                                    isCalendarExpanded = true
                                    sheetDrag = 0f
                                } else if (isCalendarExpanded && sheetDrag <= -dragThresholdPx) {
                                    isCalendarExpanded = false
                                    sheetDrag = 0f
                                }
                            }
                        }
                        .padding(top = 12.dp, bottom = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { isCalendarExpanded = !isCalendarExpanded }
                                .padding(vertical = 6.dp, horizontal = 4.dp)
                                .testTag("toggle_calendar_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CalendarMonth,
                                contentDescription = "Toggle calendar",
                                tint = palette.taskBlue,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = state.selectedDate.format(DateTimeFormatter.ofPattern("MMMM d", Locale.US)),
                                color = palette.title,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.2).sp,
                            )
                            Icon(
                                imageVector = if (isCalendarExpanded) {
                                    Icons.Filled.KeyboardArrowUp
                                } else {
                                    Icons.Filled.KeyboardArrowDown
                                },
                                contentDescription = if (isCalendarExpanded) "Hide calendar" else "Show calendar",
                                tint = palette.subtext,
                                modifier = Modifier.size(18.dp),
                            )
                        }

                        IconButton(
                            onClick = { viewModel.toggleEditMode() },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("toggle_tasks_edit_button"),
                        ) {
                            Icon(
                                imageVector = if (state.isEditMode) Icons.Filled.Check else Icons.Filled.Edit,
                                contentDescription = if (state.isEditMode) "Finish editing" else "Edit tasks",
                                tint = if (state.isEditMode) palette.taskGreen else palette.subtext,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (selectedDateTasks.isEmpty()) {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 48.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.EventAvailable,
                                    contentDescription = null,
                                    tint = palette.border,
                                    modifier = Modifier.size(36.dp),
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = stringResource(R.string.no_tasks_for_day),
                                    color = palette.subtext,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    } else {
                        items(selectedDateTasks, key = { it.id }) { task ->
                            TaskRow(
                                task = task,
                                isEditMode = state.isEditMode,
                                onToggle = { viewModel.toggleComplete(task) },
                                onToggleDescriptionCheckbox = { lineIdx ->
                                    viewModel.toggleTaskCheckboxLine(task, lineIdx)
                                },
                                onTogglePin = { viewModel.togglePin(task) },
                                onEdit = { onEditTaskClick(task.id) },
                                onDelete = { viewModel.requestDelete(task.id) },
                            )
                        }
                    }
                }
            }
        }
    }

    if (state.deleteTargetId != null) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissDelete() },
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
                TextButton(onClick = { viewModel.dismissDelete() }) {
                    Text(stringResource(R.string.action_cancel), color = palette.subtext, fontWeight = FontWeight.SemiBold)
                }
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.confirmDelete() },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.taskRed),
                ) {
                    Text(stringResource(R.string.action_delete), color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            },
        )
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            containerColor = palette.card,
            title = {
                Text(
                    text = "Import Schedule (JSON)",
                    color = palette.title,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Select one or more .json schedule files to import into your Tasks.",
                        color = palette.subtext,
                        fontSize = 14.sp,
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.background)
                            .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                            .padding(12.dp),
                    ) {
                        Text(
                            text = "[\n  {\n    \"title\": \"Ward Round\",\n    \"date\": \"2026-12-01\",\n    \"startTime\": \"08:00\",\n    \"endTime\": \"10:00\",\n    \"description\": \"Surgical Ward\"\n  }\n]",
                            color = palette.text,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            lineHeight = 16.sp,
                        )
                    }
                    Text(
                        text = "Also supports grouped date/weekday maps or objects with \"schedule\" / \"tasks\" / \"events\" arrays.",
                        color = palette.subtext,
                        fontSize = 12.sp,
                    )
                    val taskCount = state.tasks.size
                    val canErase = taskCount > 0 && !state.isImporting
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (canErase) palette.taskRed.copy(alpha = 0.14f) else palette.background,
                            )
                            .border(
                                1.dp,
                                if (canErase) palette.taskRed.copy(alpha = 0.45f) else palette.border,
                                RoundedCornerShape(12.dp),
                            )
                            .testTag("erase_all_tasks_button")
                            .clickable(enabled = canErase) {
                                showImportDialog = false
                                showEraseAllDialog = true
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Erase all tasks",
                            tint = if (canErase) palette.taskRed else palette.subtext,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (taskCount > 0) "Erase All Tasks ($taskCount)" else "No Tasks to Erase",
                            color = if (canErase) palette.taskRed else palette.subtext,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) {
                    Text(stringResource(R.string.action_cancel), color = palette.subtext, fontWeight = FontWeight.SemiBold)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showImportDialog = false
                        jsonPickerLauncher.launch(arrayOf("application/json", "text/json", "text/plain", "*/*"))
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.taskBlue),
                    modifier = Modifier.testTag("confirm_pick_json_button"),
                ) {
                    Text("Choose JSON File(s)", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
        )
    }

    if (showEraseAllDialog) {
        val totalCount = state.tasks.size
        AlertDialog(
            onDismissRequest = { showEraseAllDialog = false },
            containerColor = palette.card,
            title = {
                Text(
                    text = "Erase All Tasks?",
                    color = palette.title,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    text = "This will permanently delete all $totalCount task(s) from your schedule. This action cannot be undone.",
                    color = palette.subtext,
                )
            },
            dismissButton = {
                TextButton(
                    onClick = { showEraseAllDialog = false },
                    modifier = Modifier.testTag("cancel_erase_all_button"),
                ) {
                    Text(stringResource(R.string.action_cancel), color = palette.subtext, fontWeight = FontWeight.SemiBold)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showEraseAllDialog = false
                        viewModel.eraseAllTasks()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.taskRed),
                    modifier = Modifier.testTag("confirm_erase_all_button"),
                ) {
                    Text("Erase All", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
        )
    }

    if (state.importStatusTitle != null && state.importStatusMessage != null) {
        val jumpDate = state.importedJumpDate
        AlertDialog(
            onDismissRequest = { viewModel.dismissImportStatus() },
            containerColor = palette.card,
            title = {
                Text(
                    text = state.importStatusTitle.orEmpty(),
                    color = palette.title,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    text = state.importStatusMessage.orEmpty(),
                    color = palette.subtext,
                )
            },
            dismissButton = if (jumpDate != null && jumpDate != state.selectedDate) {
                {
                    TextButton(onClick = { viewModel.dismissImportStatus() }) {
                        Text("Close", color = palette.subtext, fontWeight = FontWeight.SemiBold)
                    }
                }
            } else {
                null
            },
            confirmButton = {
                if (jumpDate != null && jumpDate != state.selectedDate) {
                    Button(
                        onClick = { viewModel.jumpToImportedDate() },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.taskBlue),
                    ) {
                        Text(
                            text = "View ${jumpDate.format(DateTimeFormatter.ofPattern("MMM d", Locale.US))}",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                } else {
                    Button(
                        onClick = { viewModel.dismissImportStatus() },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.taskBlue),
                    ) {
                        Text("Done", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TaskRow(
    task: TaskEntity,
    isEditMode: Boolean,
    onToggle: () -> Unit,
    onToggleDescriptionCheckbox: (Int) -> Unit,
    onTogglePin: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    val scale by animateFloatAsState(
        targetValue = if (task.completed) 0.99f else 1f,
        animationSpec = spring(),
        label = "task_scale",
    )
    val timeText = formatTaskTime(task.startTime)
        ?: formatTaskTime(task.endTime)
        ?: stringResource(R.string.all_day)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .scale(scale)
            .defaultMinSize(minHeight = 48.dp)
            .combinedClickable(
                onClick = { if (isEditMode) onEdit() else onToggle() },
                onLongClick = onEdit,
            )
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Circular checkbox
        Box(
            modifier = Modifier
                .padding(end = 16.dp)
                .size(22.dp)
                .clip(CircleShape)
                .then(
                    if (task.completed) {
                        Modifier.background(palette.taskGreen)
                    } else {
                        Modifier.border(2.dp, palette.border, CircleShape)
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (task.completed) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = "Completed",
                    tint = Color.White,
                    modifier = Modifier.size(13.dp),
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp),
        ) {
            val renderedTitle = remember(task.title, task.completed, palette.title, palette.taskBlue) {
                parseMarkdownInlineAnnotatedString(
                    text = task.title,
                    textColor = palette.title,
                    accentColor = palette.taskBlue,
                    baseWeight = FontWeight.SemiBold,
                    boldWeight = FontWeight.ExtraBold,
                    baseDecoration = if (task.completed) TextDecoration.LineThrough else null,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = renderedTitle,
                    color = palette.title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .alpha(if (task.completed) 0.4f else 1f),
                )
                if (task.isAutoUpdating) {
                    Icon(
                        imageVector = Icons.Filled.Repeat,
                        contentDescription = stringResource(R.string.task_auto_update_label),
                        tint = palette.taskBlue,
                        modifier = Modifier.size(14.dp),
                    )
                }
                if (task.isHeaderPinned) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.taskGreen.copy(alpha = 0.16f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.task_high_priority_label),
                            color = palette.taskGreen,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
            if (task.description.isNotBlank()) {
                MarkdownBlockContent(
                    markdown = task.description,
                    textColor = palette.subtext.copy(alpha = if (task.completed) 0.45f else 0.85f),
                    accentColor = palette.taskBlue,
                    checkedColor = palette.subtext.copy(alpha = 0.48f),
                    checkboxBorderColor = palette.subtext.copy(alpha = 0.55f),
                    checkedFillColor = palette.taskBlue,
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                    maxBlocks = 5,
                    blockSpacing = 2.dp,
                    onToggleCheckbox = if (!isEditMode) onToggleDescriptionCheckbox else null,
                    testTagPrefix = "task_card_${task.id}",
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }

        if (isEditMode) {
            IconButton(
                onClick = onEdit,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("edit_task_${task.id}"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Edit,
                    contentDescription = "Edit task",
                    tint = palette.taskBlue,
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("delete_task_${task.id}"),
            ) {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = "Delete task",
                    tint = palette.taskRed,
                    modifier = Modifier.size(18.dp),
                )
            }
        } else {
            IconButton(
                onClick = onTogglePin,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("pin_task_${task.id}"),
            ) {
                Icon(
                    imageVector = if (task.isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                    contentDescription = if (task.isPinned) "Unpin task" else "Pin task",
                    tint = if (task.isPinned) palette.taskBlue else palette.subtext.copy(alpha = 0.45f),
                    modifier = Modifier.size(18.dp),
                )
            }
            Text(
                text = timeText,
                color = palette.subtext,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.alpha(0.7f),
            )
        }
    }
}

private fun generateMonthGrid(month: YearMonth): List<LocalDate> {
    val firstDayOfMonth = month.atDay(1)
    // DayOfWeek: MONDAY=1..SUNDAY=7 -> convert so SUNDAY=0, MONDAY=1..SATURDAY=6
    val startingDayOfWeek = firstDayOfMonth.dayOfWeek.value % 7
    val startDate = firstDayOfMonth.minusDays(startingDayOfWeek.toLong())
    return (0 until 35).map { offset -> startDate.plusDays(offset.toLong()) }
}

private fun parseTaskLocalDate(iso: String, zone: ZoneId): LocalDate? {
    return runCatching { Instant.parse(iso).atZone(zone).toLocalDate() }.getOrNull()
        ?: runCatching { LocalDate.parse(iso.take(10)) }.getOrNull()
}

private fun formatTaskTime(iso: String?): String? {
    if (iso.isNullOrBlank()) return null
    return runCatching {
        Instant.parse(iso)
            .atZone(ZoneId.systemDefault())
            .toLocalTime()
            .format(DateTimeFormatter.ofPattern("hh:mm a", Locale.US))
            .lowercase(Locale.US)
    }.getOrNull()
}
