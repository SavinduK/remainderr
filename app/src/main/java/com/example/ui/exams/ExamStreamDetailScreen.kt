package com.example.ui.exams

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import com.example.ui.theme.RemainderrTheme

@Composable
fun ExamStreamDetailScreen(
    streamId: String,
    viewModel: ExamsViewModel,
    onBack: () -> Unit,
    onOpenExamResult: (String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = RemainderrTheme.palette
    val summary = state.streamSummaries.firstOrNull { it.stream.id == streamId }

    var addResultSheetOpen by remember { mutableStateOf(false) }
    var editingExam by remember { mutableStateOf<ExamResultWithMarks?>(null) }
    var deleteExamTarget by remember { mutableStateOf<ExamResultWithMarks?>(null) }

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
                        .testTag("stream_detail_back"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                        tint = palette.title,
                    )
                }
                Text(
                    text = summary?.stream?.name ?: "Stream",
                    color = palette.title,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (summary != null) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(palette.accent)
                        .clickable {
                            editingExam = null
                            addResultSheetOpen = true
                        }
                        .testTag("stream_add_exam_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = "Add exam",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        if (summary == null) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Text("Stream not found.", color = palette.subtext, fontSize = 15.sp)
            }
            return@Column
        }

        val hasExams = summary.exams.isNotEmpty()
        val avgColor = if (hasExams) {
            ExamCalculations.toneColor(ExamCalculations.averageTone(summary.averagePercentage), palette)
        } else {
            palette.accent
        }
        val streamSubjectSummaries = remember(summary.exams) {
            ExamCalculations.calculateStreamSubjectSummaries(summary.exams)
        }

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            // Stream Average & Pass/Distinction Targets Card
            item(key = "stream_summary_top") {
                AccentBarCard(
                    accentColor = avgColor,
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
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text(
                                    text = "Current Stream Average",
                                    color = palette.subtext,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = if (hasExams) ExamCalculations.formatPercent(summary.averagePercentage) else "—",
                                    color = avgColor,
                                    fontSize = 28.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                            }
                            StatusPill(
                                text = "${summary.exams.size} ${if (summary.exams.size == 1) "exam" else "exams"}",
                                color = avgColor,
                            )
                        }

                        if (hasExams) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "${ExamCalculations.formatMark(summary.completedWeightPercent)}% of final assessed • ${ExamCalculations.formatMark(summary.remainingWeightPercent)}% remaining",
                                color = palette.subtext,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        SegmentedProgressBar(
                            progress = if (hasExams) (summary.averagePercentage / 100.0).toFloat().coerceIn(0f, 1f) else 0f,
                            barColor = avgColor,
                            trackColor = palette.secondarySurface,
                        )

                        Spacer(modifier = Modifier.height(14.dp))
                        HorizontalDivider(color = palette.border)
                        Spacer(modifier = Modifier.height(12.dp))

                        ExpectedTargetsBlock(
                            passRequirement = summary.passRequirement,
                            distinctionRequirement = summary.distinctionRequirement,
                        )
                    }
                }
            }

            item(key = "add_exam_action_row") {
                Button(
                    onClick = {
                        editingExam = null
                        addResultSheetOpen = true
                    },
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("add_exam_cta_button"),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Add exam", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }

            if (summary.exams.size >= 2 && streamSubjectSummaries.isNotEmpty()) {
                item(key = "stream_subjects_across_terms_header") {
                    Text(
                        text = "Subjects Across Terms (${streamSubjectSummaries.size})",
                        color = palette.subtext,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                    )
                }

                items(streamSubjectSummaries, key = { "stream_subj_${it.subjectName.lowercase()}" }) { subj ->
                    val subjColor = ExamCalculations.toneColor(
                        ExamCalculations.averageTone(subj.averagePercentage),
                        palette,
                    )
                    AccentBarCard(
                        accentColor = subjColor,
                        tintAlpha = 0.04f,
                        modifier = Modifier.testTag("stream_subject_summary_${subj.subjectName}"),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(
                                        text = subj.subjectName,
                                        color = palette.title,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${subj.termCount} ${if (subj.termCount == 1) "term" else "terms"} • ${ExamCalculations.formatMark(subj.completedWeightPercent)}% assessed",
                                        color = palette.subtext,
                                        fontSize = 12.sp,
                                    )
                                }
                                Text(
                                    text = ExamCalculations.formatPercent(subj.averagePercentage),
                                    color = subjColor,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            SubjectNextTermsTargets(
                                passRequirement = subj.passRequirement,
                                distinctionRequirement = subj.distinctionRequirement,
                            )
                        }
                    }
                }
            }

            if (summary.exams.isEmpty()) {
                item(key = "empty_stream_exams") {
                    AccentBarCard(
                        accentColor = palette.accent,
                        tintAlpha = 0.03f,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 28.dp, horizontal = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Assessment,
                                contentDescription = null,
                                tint = palette.subtext,
                                modifier = Modifier.size(38.dp),
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "No exams recorded in ${summary.stream.name}",
                                color = palette.title,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Tap \"Add exam\" to record marks and track pass or distinction targets.",
                                color = palette.subtext,
                                fontSize = 13.sp,
                            )
                        }
                    }
                }
            } else {
                items(summary.exams, key = { it.result.id }) { examItem ->
                    val pct = examItem.overallPercentage
                    val examColor = ExamCalculations.toneColor(ExamCalculations.averageTone(pct), palette)
                    val passReq = ExamCalculations.calculateSubjectTargetRequirement(examItem.subjects, 50.0)
                    val distinctionReq = ExamCalculations.calculateSubjectTargetRequirement(examItem.subjects, 70.0)
                    var menuExpanded by remember { mutableStateOf(false) }

                    AccentBarCard(
                        accentColor = examColor,
                        tintAlpha = 0.04f,
                        onClick = { onOpenExamResult(examItem.result.id) },
                        modifier = Modifier.testTag("exam_result_card_${examItem.result.id}"),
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
                                        text = examItem.result.examName,
                                        color = palette.title,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Term ${examItem.result.term} • ${examItem.result.year} • ${ExamCalculations.formatMark(examItem.result.totalOutOfFinal)}% to final",
                                        color = palette.subtext,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = ExamCalculations.formatPercent(pct),
                                        color = examColor,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                    )
                                    Box {
                                        IconButton(
                                            onClick = { menuExpanded = true },
                                            modifier = Modifier.size(48.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.MoreVert,
                                                contentDescription = "Exam result options",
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
                                                onClick = {
                                                    menuExpanded = false
                                                    editingExam = examItem
                                                    addResultSheetOpen = true
                                                },
                                            )
                                            HorizontalDivider(color = palette.border)
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.action_delete), color = palette.delete, fontWeight = FontWeight.SemiBold) },
                                                leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null, tint = palette.delete) },
                                                onClick = {
                                                    menuExpanded = false
                                                    deleteExamTarget = examItem
                                                },
                                            )
                                        }
                                    }
                                }
                            }

                            if (examItem.subjects.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                HorizontalDivider(
                                    color = palette.border,
                                    modifier = Modifier.padding(end = 10.dp),
                                )
                                Spacer(modifier = Modifier.height(10.dp))

                                Text(
                                    text = "Subject Scores (${examItem.subjects.size})",
                                    color = palette.subtext,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(bottom = 6.dp),
                                )

                                Column(
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(end = 10.dp),
                                ) {
                                    examItem.subjects.forEach { subject ->
                                        val subPct = ExamCalculations.subjectPercentage(subject)
                                        val subColor = ExamCalculations.toneColor(
                                            ExamCalculations.averageTone(subPct),
                                            palette,
                                        )
                                        val subPassReq = ExamCalculations.calculateSubjectTargetRequirement(listOf(subject), 50.0)
                                        val subDistReq = ExamCalculations.calculateSubjectTargetRequirement(listOf(subject), 70.0)
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(palette.secondarySurface)
                                                .padding(horizontal = 10.dp, vertical = 8.dp),
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                                    Text(
                                                        text = subject.name,
                                                        color = palette.title,
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    Text(
                                                        text = "${ExamCalculations.formatMark(subject.marksObtained)} / ${ExamCalculations.formatMark(subject.outOfThisTerm)} • ${ExamCalculations.formatMark(subject.outOfFinal)}% weight",
                                                        color = palette.subtext,
                                                        fontSize = 11.sp,
                                                    )
                                                }
                                                Text(
                                                    text = ExamCalculations.formatPercent(subPct),
                                                    color = subColor,
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(6.dp))
                                            SubjectNextTermsTargets(
                                                passRequirement = subPassReq,
                                                distinctionRequirement = subDistReq,
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))
                                Box(modifier = Modifier.padding(end = 10.dp)) {
                                    ExpectedTargetsBlock(
                                        passRequirement = passReq,
                                        distinctionRequirement = distinctionReq,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }

    if (addResultSheetOpen && summary != null) {
        AddEditExamResultSheet(
            streamId = summary.stream.id,
            streamName = summary.stream.name,
            editingExam = editingExam,
            defaultYear = state.selectedYear,
            onDismiss = { addResultSheetOpen = false },
            onSave = { existingId, sId, name, term, yr, finalMax, termMax, subjects ->
                viewModel.saveExamResult(existingId, sId, name, term, yr, finalMax, termMax, subjects)
            },
        )
    }

    deleteExamTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteExamTarget = null },
            containerColor = palette.card,
            title = { Text("Delete Exam Result", color = palette.title, fontWeight = FontWeight.Bold) },
            text = { Text("Delete \"${target.result.examName}\" and all its subject marks?", color = palette.subtext) },
            dismissButton = {
                TextButton(onClick = { deleteExamTarget = null }) {
                    Text(stringResource(R.string.action_cancel), color = palette.subtext)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteExamResult(target.result.id)
                        deleteExamTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.delete),
                ) {
                    Text(stringResource(R.string.action_delete), color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
        )
    }
}

@Composable
fun ExpectedTargetsBlock(
    passRequirement: TargetRequirement,
    distinctionRequirement: TargetRequirement,
) {
    val palette = RemainderrTheme.palette

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TargetRow(
            label = "Expected avg in next exams to PASS (50%)",
            requirement = passRequirement,
            achievedColor = palette.taskGreen,
            neededColor = palette.accent,
            impossibleColor = palette.taskRed,
        )
        TargetRow(
            label = "Expected avg in next exams for DISTINCTION (70%)",
            requirement = distinctionRequirement,
            achievedColor = palette.taskGreen,
            neededColor = Color(0xFFF59E0B),
            impossibleColor = palette.taskRed,
        )
    }
}

@Composable
private fun TargetRow(
    label: String,
    requirement: TargetRequirement,
    achievedColor: Color,
    neededColor: Color,
    impossibleColor: Color,
) {
    val palette = RemainderrTheme.palette
    val valueColor = when (requirement) {
        TargetRequirement.Achieved -> achievedColor
        TargetRequirement.NotAchievable -> impossibleColor
        is TargetRequirement.Needed -> neededColor
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.secondarySurface)
            .border(1.dp, palette.border, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = palette.text,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp),
        )
        Text(
            text = ExamCalculations.formatTargetRequirement(requirement),
            color = valueColor,
            fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold,
        )
    }
}

@Composable
fun SubjectNextTermsTargets(
    passRequirement: TargetRequirement,
    distinctionRequirement: TargetRequirement,
) {
    val palette = RemainderrTheme.palette
    val passColor = when (passRequirement) {
        TargetRequirement.Achieved -> palette.taskGreen
        TargetRequirement.NotAchievable -> palette.taskRed
        is TargetRequirement.Needed -> palette.accent
    }
    val distColor = when (distinctionRequirement) {
        TargetRequirement.Achieved -> palette.taskGreen
        TargetRequirement.NotAchievable -> palette.taskRed
        is TargetRequirement.Needed -> Color(0xFFF59E0B)
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = "Expected avg in next terms",
            color = palette.subtext,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SubjectTargetPill(
                title = "Pass (50%)",
                value = ExamCalculations.formatTargetRequirement(passRequirement),
                color = passColor,
                modifier = Modifier.weight(1f),
            )
            SubjectTargetPill(
                title = "70%",
                value = ExamCalculations.formatTargetRequirement(distinctionRequirement),
                color = distColor,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun SubjectTargetPill(
    title: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val palette = RemainderrTheme.palette
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(palette.card)
            .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            color = palette.subtext,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = value,
            color = color,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
        )
    }
}
