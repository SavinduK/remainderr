package com.example.ui.exams

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.DetectedExamRegistrationEntity
import com.example.data.local.ExamRegistrationEntity
import com.example.data.local.ExamStreamEntity
import com.example.ui.theme.RemainderrTheme
import java.io.File

@Composable
fun ExamsScreen(
    viewModel: ExamsViewModel,
    onOpenStream: (String) -> Unit,
    onOpenNotificationTracking: () -> Unit,
    onOpenGeminiSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = RemainderrTheme.palette

    var registrationSheetOpen by remember { mutableStateOf(false) }
    var editingRegistration by remember { mutableStateOf<ExamRegistrationEntity?>(null) }
    var pendingDetectedRegistration by remember { mutableStateOf<DetectedExamRegistrationEntity?>(null) }
    var deleteRegistrationTarget by remember { mutableStateOf<ExamRegistrationEntity?>(null) }
    var fullScreenReceiptPath by remember { mutableStateOf<String?>(null) }

    var streamDialogOpen by remember { mutableStateOf(false) }
    var editingStream by remember { mutableStateOf<ExamStreamEntity?>(null) }
    var deleteStreamTarget by remember { mutableStateOf<ExamStreamEntity?>(null) }
    var totalExamsDialogOpen by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding(),
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 25.dp, vertical = 15.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.exams_title),
                color = palette.title,
                fontSize = 28.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.5).sp,
            )
            if (state.activeTab != ExamsTab.UPDATES) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(palette.accent)
                        .clickable {
                            when (state.activeTab) {
                                ExamsTab.REGISTRATION -> {
                                    editingRegistration = null
                                    pendingDetectedRegistration = null
                                    registrationSheetOpen = true
                                }
                                ExamsTab.RESULTS -> {
                                    editingStream = null
                                    streamDialogOpen = true
                                }
                                ExamsTab.UPDATES -> Unit
                            }
                        }
                        .testTag("exams_add_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = when (state.activeTab) {
                            ExamsTab.REGISTRATION -> "Add exam"
                            ExamsTab.RESULTS -> "Add stream"
                            ExamsTab.UPDATES -> ""
                        },
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }

        // Top Tabs: Registration / Results / Updates
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 14.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            val tabs = listOf(
                ExamsTab.REGISTRATION to stringResource(R.string.exams_tab_registration),
                ExamsTab.RESULTS to stringResource(R.string.exams_tab_results),
                ExamsTab.UPDATES to stringResource(R.string.exams_tab_updates),
            )
            tabs.forEach { (tab, label) ->
                val active = state.activeTab == tab
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { viewModel.setTab(tab) }
                        .padding(horizontal = 6.dp, vertical = 6.dp)
                        .testTag("exams_tab_${tab.name.lowercase()}"),
                ) {
                    Text(
                        text = label,
                        color = if (active) palette.accent else palette.subtext,
                        fontSize = 15.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    if (active) {
                        Box(
                            modifier = Modifier
                                .width(72.dp)
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(palette.accent),
                        )
                    } else {
                        Spacer(modifier = Modifier.height(3.dp))
                    }
                }
            }
        }

        AnimatedContent(
            targetState = state.activeTab,
            label = "exams_tab_content",
            modifier = Modifier.weight(1f),
        ) { tab ->
            when (tab) {
                ExamsTab.REGISTRATION -> {
                    RegistrationTabContent(
                        state = state,
                        onAddClick = {
                            editingRegistration = null
                            pendingDetectedRegistration = null
                            registrationSheetOpen = true
                        },
                        onEditClick = { reg ->
                            editingRegistration = reg
                            pendingDetectedRegistration = null
                            registrationSheetOpen = true
                        },
                        onDeleteClick = { reg -> deleteRegistrationTarget = reg },
                        onToggleRegistered = { reg -> viewModel.toggleRegistered(reg) },
                        onToggleCompleted = { reg -> viewModel.toggleCompleted(reg) },
                        onOpenReceipt = { path -> fullScreenReceiptPath = path },
                        onAddDetectedRegistration = { detected ->
                            editingRegistration = null
                            pendingDetectedRegistration = detected
                            registrationSheetOpen = true
                        },
                        onDismissDetectedRegistration = { detected ->
                            viewModel.dismissDetectedRegistration(detected.id)
                        },
                        onScanDetectedRegistrations = {
                            viewModel.scanSummariesForRegistrationsNow()
                        },
                        onDismissFeedback = {
                            viewModel.dismissUpdatesFeedback()
                        },
                    )
                }

                ExamsTab.RESULTS -> {
                    ResultsTabContent(
                        state = state,
                        onSelectYear = { viewModel.setSelectedYear(it) },
                        onEditTotalExams = { totalExamsDialogOpen = true },
                        onAddStreamClick = {
                            editingStream = null
                            streamDialogOpen = true
                        },
                        onOpenStream = onOpenStream,
                        onRenameStream = { stream ->
                            editingStream = stream
                            streamDialogOpen = true
                        },
                        onDeleteStream = { stream -> deleteStreamTarget = stream },
                    )
                }

                ExamsTab.UPDATES -> {
                    UpdatesTabContent(
                        state = state,
                        onOpenNotificationTracking = onOpenNotificationTracking,
                        onOpenGeminiSettings = onOpenGeminiSettings,
                        onSummarizeDayWithGemini = { viewModel.generateGeminiDaySummaryNow() },
                        onDeleteSummary = { viewModel.deleteAcademicSummary(it.id) },
                        onDismissFeedback = { viewModel.dismissUpdatesFeedback() },
                    )
                }
            }
        }
    }

    if (registrationSheetOpen) {
        AddEditRegistrationSheet(
            editingItem = editingRegistration,
            prefillDetected = pendingDetectedRegistration,
            streamSuggestions = state.streamSuggestions,
            onImportReceiptUri = { uri -> viewModel.importReceiptFromUri(uri) },
            onDismiss = {
                registrationSheetOpen = false
                pendingDetectedRegistration = null
            },
            onSave = { existingId, stream, examName, examDate, isRegistered, isCompleted, receiptPath, prevPath ->
                viewModel.saveExamRegistration(
                    existingId = existingId,
                    stream = stream,
                    examName = examName,
                    examDate = examDate,
                    isRegistered = isRegistered,
                    isCompleted = isCompleted,
                    receiptPath = receiptPath,
                    previousReceiptPath = prevPath,
                )
                pendingDetectedRegistration?.let { detected ->
                    viewModel.markDetectedRegistrationAdded(detected.id)
                }
                pendingDetectedRegistration = null
            },
        )
    }

    if (streamDialogOpen) {
        AddEditStreamDialog(
            editingStream = editingStream,
            onDismiss = { streamDialogOpen = false },
            onSave = { existingId, name -> viewModel.saveStream(existingId, name) },
        )
    }

    if (totalExamsDialogOpen) {
        SetTotalExamsDialog(
            year = state.selectedYear,
            currentTotal = state.deansAwardSummary.totalExamsTarget,
            onDismiss = { totalExamsDialogOpen = false },
            onSave = { total -> viewModel.saveTotalExamsForYear(state.selectedYear, total) },
        )
    }

    deleteRegistrationTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteRegistrationTarget = null },
            containerColor = palette.card,
            title = { Text("Delete Exam", color = palette.title, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "Remove \"${target.examName}\" from your exam list?",
                    color = palette.subtext,
                )
            },
            dismissButton = {
                TextButton(onClick = { deleteRegistrationTarget = null }) {
                    Text(stringResource(R.string.action_cancel), color = palette.subtext)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteRegistration(target.id)
                        deleteRegistrationTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.delete),
                ) {
                    Text(stringResource(R.string.action_delete), color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
        )
    }

    deleteStreamTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteStreamTarget = null },
            containerColor = palette.card,
            title = { Text("Delete Stream", color = palette.title, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "Delete \"${target.name}\" and all exam results inside it?",
                    color = palette.subtext,
                )
            },
            dismissButton = {
                TextButton(onClick = { deleteStreamTarget = null }) {
                    Text(stringResource(R.string.action_cancel), color = palette.subtext)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteStream(target.id)
                        deleteStreamTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.delete),
                ) {
                    Text(stringResource(R.string.action_delete), color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
        )
    }

    fullScreenReceiptPath?.let { path ->
        FullScreenReceiptDialog(
            receiptPath = path,
            onDismiss = { fullScreenReceiptPath = null },
        )
    }
}

@Composable
private fun RegistrationTabContent(
    state: ExamsUiState,
    onAddClick: () -> Unit,
    onEditClick: (ExamRegistrationEntity) -> Unit,
    onDeleteClick: (ExamRegistrationEntity) -> Unit,
    onToggleRegistered: (ExamRegistrationEntity) -> Unit,
    onToggleCompleted: (ExamRegistrationEntity) -> Unit,
    onOpenReceipt: (String) -> Unit,
    onAddDetectedRegistration: (DetectedExamRegistrationEntity) -> Unit,
    onDismissDetectedRegistration: (DetectedExamRegistrationEntity) -> Unit,
    onScanDetectedRegistrations: () -> Unit,
    onDismissFeedback: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    val hasAiSummaries = remember(state.academicSummaries) {
        state.academicSummaries.any { it.id.startsWith("daily_gemini_") || it.id.startsWith("gemini_") }
    }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        // Top Card: Next Upcoming Exam (or Red Empty State)
        item(key = "upcoming_top_card") {
            val topToneColor by animateColorAsState(
                targetValue = ExamCalculations.toneColor(state.topCardTone, palette),
                label = "top_card_tone",
            )
            if (state.registrations.isEmpty()) {
                AccentBarCard(
                    accentColor = palette.taskRed,
                    tintAlpha = 0.10f,
                    onClick = onAddClick,
                    modifier = Modifier.testTag("empty_exam_top_card"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 22.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.taskRed.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.WarningAmber,
                                contentDescription = null,
                                tint = palette.taskRed,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Next Upcoming Exam",
                                color = palette.taskRed,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.no_exam_data_empty),
                                color = palette.title,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            } else if (state.nextUpcomingExam == null) {
                AccentBarCard(
                    accentColor = topToneColor,
                    tintAlpha = 0.08f,
                    modifier = Modifier.testTag("all_completed_top_card"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(topToneColor.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = topToneColor,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Column {
                            Text(
                                text = "All Exams Completed",
                                color = palette.title,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                            Text(
                                text = "Tap + to schedule your next upcoming exam.",
                                color = palette.subtext,
                                fontSize = 13.sp,
                            )
                        }
                    }
                }
            } else {
                val next = state.nextUpcomingExam
                val daysText = ExamCalculations.daysRemainingLabel(next.examDate)
                val receiptExists = !next.receiptPath.isNullOrBlank() && File(next.receiptPath).exists()

                AccentBarCard(
                    accentColor = topToneColor,
                    tintAlpha = 0.09f,
                    onClick = { onEditClick(next) },
                    modifier = Modifier.testTag("next_upcoming_exam_card"),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 16.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            StatusPill(
                                text = next.stream,
                                color = topToneColor,
                            )
                            StatusPill(
                                text = if (next.isRegistered) "Registered" else "Unregistered",
                                color = if (next.isRegistered) palette.taskGreen else topToneColor,
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = next.examName,
                            color = palette.title,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Event,
                                    contentDescription = null,
                                    tint = palette.subtext,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = ExamCalculations.formatDate(next.examDate),
                                    color = palette.text,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            Text(
                                text = daysText,
                                color = topToneColor,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                        }

                        if (state.hasOverdueIncomplete && !daysText.startsWith("Overdue")) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.taskRed.copy(alpha = 0.14f))
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.WarningAmber,
                                    contentDescription = null,
                                    tint = palette.taskRed,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = "Past exam pending completion",
                                    color = palette.taskRed,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }

                        if (next.isRegistered && receiptExists && next.receiptPath != null) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(palette.secondarySurface)
                                    .clickable { onOpenReceipt(next.receiptPath) }
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ReceiptLong,
                                    contentDescription = "View registration receipt",
                                    tint = palette.accent,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "View Receipt",
                                    color = palette.accent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (state.updatesFeedbackMessage != null && (hasAiSummaries || state.detectedRegistrations.isNotEmpty())) {
            item(key = "registration_scan_feedback") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.accent.copy(alpha = 0.12f))
                        .border(1.dp, palette.accent.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                        .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = state.updatesFeedbackMessage,
                        color = palette.title,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp),
                    )
                    IconButton(
                        onClick = onDismissFeedback,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Dismiss message",
                            tint = palette.subtext,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        if (state.detectedRegistrations.isNotEmpty() || (hasAiSummaries && state.isGeminiKeyConfigured)) {
            item(key = "detected_whatsapp_regs_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 4.dp, top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Detected from WhatsApp",
                        color = palette.subtext,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    if (hasAiSummaries && state.isGeminiKeyConfigured) {
                        OutlinedButton(
                            onClick = onScanDetectedRegistrations,
                            enabled = !state.isScanningRegistrations,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.55f)),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 36.dp)
                                .testTag("scan_whatsapp_registrations_button"),
                        ) {
                            if (state.isScanningRegistrations) {
                                CircularProgressIndicator(
                                    color = palette.accent,
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    tint = palette.accent,
                                    modifier = Modifier.size(14.dp),
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                            }
                            Text(
                                text = if (state.isScanningRegistrations) "Scanning..." else "Scan Summaries",
                                color = palette.accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }

        if (state.detectedRegistrations.isNotEmpty()) {
            items(state.detectedRegistrations, key = { it.id }) { detected ->
                DetectedExamRegistrationCard(
                    item = detected,
                    onAddToExams = { onAddDetectedRegistration(detected) },
                    onDismiss = { onDismissDetectedRegistration(detected) },
                )
            }
        }

        if (state.otherRegistrations.isNotEmpty()) {
            item(key = "other_exams_header") {
                Text(
                    text = "Other Exams",
                    color = palette.subtext,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                )
            }

            items(state.otherRegistrations, key = { it.id }) { reg ->
                RegistrationRowCard(
                    item = reg,
                    onClick = { onEditClick(reg) },
                    onEdit = { onEditClick(reg) },
                    onDelete = { onDeleteClick(reg) },
                    onToggleRegistered = { onToggleRegistered(reg) },
                    onToggleCompleted = { onToggleCompleted(reg) },
                    onOpenReceipt = onOpenReceipt,
                )
            }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetectedExamRegistrationCard(
    item: DetectedExamRegistrationEntity,
    onAddToExams: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    AccentBarCard(
        accentColor = palette.accent,
        tintAlpha = 0.05f,
        modifier = Modifier.testTag("detected_reg_card_${item.id}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    if (item.stream.isNotBlank()) {
                        StatusPill(text = item.stream, color = palette.accent)
                    }
                    if (item.sourceGroup.isNotBlank()) {
                        StatusPill(text = item.sourceGroup, color = palette.subtext)
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("dismiss_detected_reg_${item.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Dismiss detected registration",
                        tint = palette.subtext,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Text(
                text = item.examName,
                color = palette.title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            val dateParts = buildList {
                if (item.examDate.isNotBlank()) add("Exam: ${ExamCalculations.formatDate(item.examDate)}")
                if (item.deadlineDate.isNotBlank()) add("Deadline: ${ExamCalculations.formatDate(item.deadlineDate)}")
            }
            if (dateParts.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = dateParts.joinToString(" • "),
                    color = palette.accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            if (item.details.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = item.details,
                    color = palette.text,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = onAddToExams,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 40.dp)
                        .testTag("add_detected_reg_${item.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Add to Exams",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RegistrationRowCard(
    item: ExamRegistrationEntity,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onToggleRegistered: () -> Unit,
    onToggleCompleted: () -> Unit,
    onOpenReceipt: (String) -> Unit,
) {
    val palette = RemainderrTheme.palette
    val tone = ExamCalculations.rowTone(item)
    val accentColor = ExamCalculations.toneColor(tone, palette)
    var menuExpanded by remember { mutableStateOf(false) }
    val receiptExists = !item.receiptPath.isNullOrBlank() && File(item.receiptPath).exists()

    AccentBarCard(
        accentColor = accentColor,
        tintAlpha = 0.03f,
        onClick = onClick,
        modifier = Modifier.testTag("exam_row_${item.id}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(top = 4.dp),
                ) {
                    Text(
                        text = item.stream,
                        color = accentColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = item.examName,
                        color = palette.title,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = ExamCalculations.formatDate(item.examDate),
                        color = palette.subtext,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }

                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("exam_menu_${item.id}"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = "Exam options",
                            tint = palette.subtext,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        containerColor = palette.card,
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_edit), color = palette.title, fontWeight = FontWeight.SemiBold) },
                            leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null, tint = palette.title) },
                            onClick = { menuExpanded = false; onEdit() },
                        )
                        HorizontalDivider(color = palette.border)
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_delete), color = palette.delete, fontWeight = FontWeight.SemiBold) },
                            leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null, tint = palette.delete) },
                            onClick = { menuExpanded = false; onDelete() },
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(end = 10.dp),
            ) {
                ToggleChip(
                    label = if (item.isRegistered) "Registered" else "Unregistered",
                    checked = item.isRegistered,
                    activeColor = palette.taskGreen,
                    inactiveColor = if (tone == ExamCardTone.RED && !item.isCompleted) palette.taskRed else Color(0xFFF59E0B),
                    onClick = onToggleRegistered,
                    testTag = "toggle_reg_${item.id}",
                )
                ToggleChip(
                    label = if (item.isCompleted) "Completed" else "Pending",
                    checked = item.isCompleted,
                    activeColor = palette.accent,
                    inactiveColor = palette.subtext,
                    onClick = onToggleCompleted,
                    testTag = "toggle_comp_${item.id}",
                )
                if (item.isRegistered && receiptExists && item.receiptPath != null) {
                    Row(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 36.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(palette.accent.copy(alpha = 0.14f))
                            .border(1.dp, palette.accent.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                            .clickable { onOpenReceipt(item.receiptPath) }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ReceiptLong,
                            contentDescription = "View receipt",
                            tint = palette.accent,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "Receipt",
                            color = palette.accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ResultsTabContent(
    state: ExamsUiState,
    onSelectYear: (Int) -> Unit,
    onEditTotalExams: () -> Unit,
    onAddStreamClick: () -> Unit,
    onOpenStream: (String) -> Unit,
    onRenameStream: (ExamStreamEntity) -> Unit,
    onDeleteStream: (ExamStreamEntity) -> Unit,
) {
    val palette = RemainderrTheme.palette

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        // Year Summary & Dean's Award Card
        item(key = "year_deans_summary_card") {
            DeansAwardSummaryCard(
                summary = state.deansAwardSummary,
                availableYears = state.availableYears,
                onSelectYear = onSelectYear,
                onEditTotalExams = onEditTotalExams,
            )
        }

        // Streams Header + Add Stream button
        item(key = "streams_header_row") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Streams",
                    color = palette.title,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                OutlinedButton(
                    onClick = onAddStreamClick,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.65f)),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 40.dp)
                        .testTag("add_stream_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Add stream",
                        color = palette.accent,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        if (state.streamSummaries.isEmpty()) {
            item(key = "empty_streams_card") {
                AccentBarCard(
                    accentColor = palette.accent,
                    tintAlpha = 0.04f,
                    onClick = onAddStreamClick,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp, horizontal = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.School,
                            contentDescription = null,
                            tint = palette.subtext,
                            modifier = Modifier.size(40.dp),
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "No streams added yet",
                            color = palette.title,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Tap \"Add stream\" to create Medicine, Surgery, Paediatrics, and more.",
                            color = palette.subtext,
                            fontSize = 13.sp,
                        )
                    }
                }
            }
        } else {
            items(state.streamSummaries, key = { it.stream.id }) { summary ->
                StreamCard(
                    summary = summary,
                    onClick = { onOpenStream(summary.stream.id) },
                    onRename = { onRenameStream(summary.stream) },
                    onDelete = { onDeleteStream(summary.stream) },
                )
            }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }
}

@Composable
private fun DeansAwardSummaryCard(
    summary: DeansAwardSummary,
    availableYears: List<Int>,
    onSelectYear: (Int) -> Unit,
    onEditTotalExams: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    var yearDropdownExpanded by remember { mutableStateOf(false) }

    val statusTone = when (summary.status) {
        DeansAwardStatus.ON_TRACK -> ExamCardTone.GREEN
        DeansAwardStatus.AT_RISK -> ExamCardTone.YELLOW
        DeansAwardStatus.NOT_ACHIEVABLE -> ExamCardTone.RED
    }
    val statusColor = if (summary.examCount == 0) palette.accent else ExamCalculations.toneColor(statusTone, palette)
    val neededLabel = if (summary.examCount == 0) {
        "70.0%"
    } else {
        ExamCalculations.formatTargetRequirement(summary.neededInRemaining)
    }

    AccentBarCard(
        accentColor = statusColor,
        tintAlpha = 0.08f,
        modifier = Modifier.testTag("deans_award_summary_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "Dean's Award Tracker",
                        color = palette.title,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Text(
                        text = "Target: 70.0%+ in all exams",
                        color = palette.subtext,
                        fontSize = 12.sp,
                    )
                }

                // Year selector pill
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(palette.secondarySurface)
                        .border(1.dp, palette.border, RoundedCornerShape(20.dp)),
                ) {
                    IconButton(
                        onClick = { onSelectYear(summary.year - 1) },
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ChevronLeft,
                            contentDescription = "Previous year",
                            tint = palette.text,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Box {
                        Text(
                            text = summary.year.toString(),
                            color = palette.title,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier
                                .clickable { yearDropdownExpanded = true }
                                .padding(horizontal = 6.dp, vertical = 6.dp)
                                .testTag("year_selector_pill"),
                        )
                        DropdownMenu(
                            expanded = yearDropdownExpanded,
                            onDismissRequest = { yearDropdownExpanded = false },
                            containerColor = palette.card,
                        ) {
                            availableYears.forEach { yr ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = yr.toString(),
                                            color = if (yr == summary.year) palette.accent else palette.title,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    },
                                    onClick = {
                                        yearDropdownExpanded = false
                                        onSelectYear(yr)
                                    },
                                )
                            }
                        }
                    }
                    IconButton(
                        onClick = { onSelectYear(summary.year + 1) },
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ChevronRight,
                            contentDescription = "Next year",
                            tint = palette.text,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Column {
                    Text(
                        text = "${summary.year} Average",
                        color = palette.subtext,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = if (summary.examCount == 0) "—" else ExamCalculations.formatPercent(summary.yearAverage),
                        color = palette.title,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }

                if (summary.examCount > 0) {
                    StatusPill(
                        text = summary.status.label,
                        color = statusColor,
                    )
                } else {
                    StatusPill(
                        text = "No exams yet",
                        color = palette.subtext,
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Progress bar (0..100%)
            SegmentedProgressBar(
                progress = (summary.yearAverage / 100.0).toFloat().coerceIn(0f, 1f),
                barColor = statusColor,
                trackColor = palette.secondarySurface,
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Total exams target for year row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.secondarySurface)
                    .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                    .clickable(onClick = onEditTotalExams)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("deans_total_exams_row"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (summary.totalExamsTarget != null) {
                        "Total exams (${summary.year}): ${summary.examCount} / ${summary.totalExamsTarget} done"
                    } else {
                        "Total exams in ${summary.year}: Not set"
                    },
                    color = palette.text,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = "Set total exams for year",
                        tint = palette.accent,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = if (summary.totalExamsTarget != null) "Edit" else "Set",
                        color = palette.accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            val remainingLabel = when {
                summary.remainingExamsCount != null && summary.remainingExamsCount > 0 ->
                    "Avg needed in next ${summary.remainingExamsCount} ${if (summary.remainingExamsCount == 1) "exam" else "exams"}:"
                summary.remainingExamsCount == 0 ->
                    "All ${summary.totalExamsTarget} exams completed:"
                else ->
                    "Avg needed in upcoming exams:"
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = remainingLabel,
                    color = palette.subtext,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = neededLabel,
                    color = statusColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
        }
    }
}

@Composable
private fun StreamCard(
    summary: StreamSummaryModel,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    val hasExams = summary.exams.isNotEmpty()
    val accentColor = if (!hasExams) {
        palette.accent
    } else {
        ExamCalculations.toneColor(ExamCalculations.averageTone(summary.averagePercentage), palette)
    }
    var menuExpanded by remember { mutableStateOf(false) }

    AccentBarCard(
        accentColor = accentColor,
        tintAlpha = 0.04f,
        onClick = onClick,
        modifier = Modifier.testTag("stream_card_${summary.stream.id}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 6.dp, top = 14.dp, bottom = 14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = summary.stream.name,
                        color = palette.title,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (hasExams) {
                            "${summary.exams.size} ${if (summary.exams.size == 1) "exam" else "exams"} • ${ExamCalculations.formatMark(summary.completedWeightPercent)}% weighted"
                        } else {
                            "0 exams"
                        },
                        color = palette.subtext,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (hasExams) ExamCalculations.formatPercent(summary.averagePercentage) else "—",
                        color = accentColor,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Box {
                        IconButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier.size(44.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = "Stream options",
                                tint = palette.subtext,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                            containerColor = palette.card,
                        ) {
                            DropdownMenuItem(
                                text = { Text("Rename", color = palette.title, fontWeight = FontWeight.SemiBold) },
                                leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null, tint = palette.title) },
                                onClick = { menuExpanded = false; onRename() },
                            )
                            HorizontalDivider(color = palette.border)
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_delete), color = palette.delete, fontWeight = FontWeight.SemiBold) },
                                leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null, tint = palette.delete) },
                                onClick = { menuExpanded = false; onDelete() },
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Box(modifier = Modifier.padding(end = 10.dp)) {
                SegmentedProgressBar(
                    progress = if (hasExams) (summary.averagePercentage / 100.0).toFloat().coerceIn(0f, 1f) else 0f,
                    barColor = accentColor,
                    trackColor = palette.secondarySurface,
                )
            }
        }
    }
}

@Composable
fun AccentBarCard(
    accentColor: Color,
    tintAlpha: Float = 0.04f,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val palette = RemainderrTheme.palette
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = palette.card),
        border = BorderStroke(1.5.dp, accentColor.copy(alpha = 0.55f)),
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(accentColor.copy(alpha = tintAlpha))
                .height(IntrinsicSize.Min),
        ) {
            Box(
                modifier = Modifier
                    .width(6.dp)
                    .fillMaxHeight()
                    .background(accentColor),
            )
            Box(modifier = Modifier.weight(1f)) {
                content()
            }
        }
    }
}

@Composable
fun StatusPill(
    text: String,
    color: Color,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(color.copy(alpha = 0.16f))
            .border(1.dp, color.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun ToggleChip(
    label: String,
    checked: Boolean,
    activeColor: Color,
    inactiveColor: Color,
    onClick: () -> Unit,
    testTag: String,
) {
    val color = if (checked) activeColor else inactiveColor
    Row(
        modifier = Modifier
            .defaultMinSize(minHeight = 36.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = if (checked) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = label,
            color = color,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
fun SegmentedProgressBar(
    progress: Float,
    barColor: Color,
    trackColor: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(7.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(trackColor),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .fillMaxHeight()
                .clip(RoundedCornerShape(4.dp))
                .background(barColor),
        )
    }
}
