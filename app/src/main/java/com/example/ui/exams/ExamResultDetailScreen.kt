package com.example.ui.exams

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.theme.RemainderrTheme

@Composable
fun ExamResultDetailScreen(
    examResultId: String,
    viewModel: ExamsViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = RemainderrTheme.palette

    val examItem = state.resultsWithMarks.firstOrNull { it.result.id == examResultId }
    val streamName = examItem?.let { item ->
        state.streamSummaries.firstOrNull { it.stream.id == item.result.streamId }?.stream?.name
    }.orEmpty()

    var editSheetOpen by remember { mutableStateOf(false) }
    var deleteConfirmOpen by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("exam_detail_back"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                        tint = palette.title,
                    )
                }
                Column {
                    Text(
                        text = examItem?.result?.examName ?: "Exam Details",
                        color = palette.title,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (examItem != null) {
                        Text(
                            text = "${if (streamName.isNotBlank()) "$streamName • " else ""}Term ${examItem.result.term} • ${examItem.result.year}",
                            color = palette.subtext,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            if (examItem != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { editSheetOpen = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("exam_detail_edit"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = stringResource(R.string.action_edit),
                            tint = palette.accent,
                        )
                    }
                    IconButton(
                        onClick = { deleteConfirmOpen = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("exam_detail_delete"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = stringResource(R.string.action_delete),
                            tint = palette.delete,
                        )
                    }
                }
            }
        }

        if (examItem == null) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Text("Exam result not found.", color = palette.subtext, fontSize = 15.sp)
            }
            return@Column
        }

        val overallPct = examItem.overallPercentage
        val subjectAvgPct = examItem.subjectAveragePercentage
        val overallColor = ExamCalculations.toneColor(ExamCalculations.averageTone(overallPct), palette)
        val passReq = ExamCalculations.calculateSubjectTargetRequirement(examItem.subjects, 50.0)
        val distinctionReq = ExamCalculations.calculateSubjectTargetRequirement(examItem.subjects, 70.0)

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            // Top Summary Card: Subject Average, Pass/Distinction Expected Block, Overall Exam %
            item(key = "exam_overview_card") {
                AccentBarCard(
                    accentColor = overallColor,
                    tintAlpha = 0.08f,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top,
                        ) {
                            Column {
                                Text(
                                    text = "Subject Average",
                                    color = palette.subtext,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = ExamCalculations.formatPercent(subjectAvgPct),
                                    color = palette.title,
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "Overall Exam %",
                                    color = palette.subtext,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = ExamCalculations.formatPercent(overallPct),
                                    color = overallColor,
                                    fontSize = 26.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Term max: ${ExamCalculations.formatMark(examItem.result.totalOutOfThisTerm)} • Final weight: ${ExamCalculations.formatMark(examItem.result.totalOutOfFinal)}%",
                            color = palette.subtext,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )

                        Spacer(modifier = Modifier.height(10.dp))
                        SegmentedProgressBar(
                            progress = (overallPct / 100.0).toFloat().coerceIn(0f, 1f),
                            barColor = overallColor,
                            trackColor = palette.secondarySurface,
                        )

                        Spacer(modifier = Modifier.height(14.dp))
                        HorizontalDivider(color = palette.border)
                        Spacer(modifier = Modifier.height(12.dp))

                        ExpectedTargetsBlock(
                            passRequirement = passReq,
                            distinctionRequirement = distinctionReq,
                        )
                    }
                }
            }

            item(key = "subjects_header") {
                Text(
                    text = "Subject Marks (${examItem.subjects.size})",
                    color = palette.subtext,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                )
            }

            if (examItem.subjects.isEmpty()) {
                item(key = "empty_subjects") {
                    AccentBarCard(accentColor = palette.accent, tintAlpha = 0.03f) {
                        Text(
                            text = "No subject marks recorded.",
                            color = palette.subtext,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(20.dp),
                        )
                    }
                }
            } else {
                items(examItem.subjects, key = { it.id }) { subject ->
                    val subPct = ExamCalculations.subjectPercentage(subject)
                    val subColor = ExamCalculations.toneColor(ExamCalculations.averageTone(subPct), palette)
                    val subPassReq = ExamCalculations.calculateSubjectTargetRequirement(listOf(subject), 50.0)
                    val subDistReq = ExamCalculations.calculateSubjectTargetRequirement(listOf(subject), 70.0)

                    AccentBarCard(
                        accentColor = subColor,
                        tintAlpha = 0.04f,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = subject.name,
                                        color = palette.title,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "${ExamCalculations.formatMark(subject.marksObtained)} / ${ExamCalculations.formatMark(subject.outOfThisTerm)} • ${ExamCalculations.formatMark(subject.outOfFinal)}% weight",
                                        color = palette.subtext,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                                Text(
                                    text = ExamCalculations.formatPercent(subPct),
                                    color = subColor,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(start = 12.dp),
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            SubjectNextTermsTargets(
                                passRequirement = subPassReq,
                                distinctionRequirement = subDistReq,
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }

    if (editSheetOpen && examItem != null) {
        AddEditExamResultSheet(
            streamId = examItem.result.streamId,
            streamName = streamName.ifBlank { "Stream" },
            editingExam = examItem,
            defaultYear = examItem.result.year,
            onDismiss = { editSheetOpen = false },
            onSave = { existingId, sId, name, term, yr, finalMax, termMax, subjects ->
                viewModel.saveExamResult(existingId, sId, name, term, yr, finalMax, termMax, subjects)
            },
        )
    }

    if (deleteConfirmOpen && examItem != null) {
        AlertDialog(
            onDismissRequest = { deleteConfirmOpen = false },
            containerColor = palette.card,
            title = { Text("Delete Exam Result", color = palette.title, fontWeight = FontWeight.Bold) },
            text = { Text("Delete \"${examItem.result.examName}\" permanently?", color = palette.subtext) },
            dismissButton = {
                TextButton(onClick = { deleteConfirmOpen = false }) {
                    Text(stringResource(R.string.action_cancel), color = palette.subtext)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteExamResult(examItem.result.id)
                        deleteConfirmOpen = false
                        onBack()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.delete),
                ) {
                    Text(stringResource(R.string.action_delete), color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
        )
    }
}
