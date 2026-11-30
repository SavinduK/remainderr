package com.example.ui.exams

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.ExamStreamEntity
import com.example.ui.theme.RemainderrTheme
import java.time.LocalDate
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddEditStreamDialog(
    editingStream: ExamStreamEntity?,
    onDismiss: () -> Unit,
    onSave: (existingId: String?, name: String) -> Unit,
) {
    val palette = RemainderrTheme.palette
    var name by remember(editingStream) { mutableStateOf(editingStream?.name.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }

    val quickSuggestions = listOf("Medicine", "Surgery", "Paediatrics", "Obstetrics & Gynaecology", "Psychiatry")

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = {
            Text(
                text = if (editingStream == null) "Add Stream" else "Edit Stream",
                color = palette.title,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        error = null
                    },
                    placeholder = { Text("Stream name (e.g., Medicine)", color = palette.subtext.copy(alpha = 0.6f)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = palette.secondarySurface,
                        unfocusedContainerColor = palette.secondarySurface,
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.border,
                        focusedTextColor = palette.title,
                        unfocusedTextColor = palette.title,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("stream_name_input"),
                )
                if (editingStream == null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Suggestions",
                        color = palette.subtext,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        quickSuggestions.forEach { sug ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(palette.secondarySurface)
                                    .border(1.dp, palette.border, RoundedCornerShape(16.dp))
                                    .clickable { name = sug; error = null }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Text(sug, color = palette.text, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
                if (error != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(error.orEmpty(), color = palette.taskRed, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), color = palette.subtext)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isBlank()) {
                        error = "Stream name cannot be empty."
                    } else {
                        onSave(editingStream?.id, name)
                        onDismiss()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                modifier = Modifier.testTag("save_stream_button"),
            ) {
                Text(stringResource(R.string.action_save), color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
    )
}

@Composable
fun SetTotalExamsDialog(
    year: Int,
    currentTotal: Int?,
    onDismiss: () -> Unit,
    onSave: (Int?) -> Unit,
) {
    val palette = RemainderrTheme.palette
    var countText by remember(year, currentTotal) {
        mutableStateOf(currentTotal?.toString().orEmpty())
    }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = {
            Text(
                text = "Total Exams in $year",
                color = palette.title,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Set the total number of exams in $year to calculate the average mark needed across upcoming exams for the Dean's Award (70%).",
                    color = palette.subtext,
                    fontSize = 13.sp,
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = countText,
                    onValueChange = {
                        countText = it.filter { ch -> ch.isDigit() }.take(3)
                        error = null
                    },
                    placeholder = { Text("e.g., 10", color = palette.subtext.copy(alpha = 0.6f)) },
                    label = { Text("Total exams ($year)", fontSize = 12.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = palette.secondarySurface,
                        unfocusedContainerColor = palette.secondarySurface,
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.border,
                        focusedTextColor = palette.title,
                        unfocusedTextColor = palette.title,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("total_exams_year_input"),
                )
                if (error != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(error.orEmpty(), color = palette.taskRed, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (currentTotal != null) {
                    TextButton(
                        onClick = {
                            onSave(null)
                            onDismiss()
                        },
                    ) {
                        Text("Clear", color = palette.delete, fontWeight = FontWeight.SemiBold)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_cancel), color = palette.subtext)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val count = countText.toIntOrNull()
                    if (count == null || count <= 0) {
                        error = "Enter a valid number of exams (at least 1)."
                    } else {
                        onSave(count)
                        onDismiss()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                modifier = Modifier.testTag("save_total_exams_button"),
            ) {
                Text(stringResource(R.string.action_save), color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddEditExamResultSheet(
    streamId: String,
    streamName: String,
    editingExam: ExamResultWithMarks?,
    defaultYear: Int = LocalDate.now().year,
    onDismiss: () -> Unit,
    onSave: (
        existingResultId: String?,
        streamId: String,
        examName: String,
        term: String,
        year: Int,
        totalOutOfFinal: Double,
        totalOutOfThisTerm: Double,
        subjects: List<SubjectDraftInput>,
    ) -> Unit,
) {
    val palette = RemainderrTheme.palette
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var examName by remember(editingExam) { mutableStateOf(editingExam?.result?.examName.orEmpty()) }
    val initialTerm = editingExam?.result?.term ?: "1"
    val presetTerms = listOf("1", "2", "3")
    var isCustomTerm by remember(editingExam) { mutableStateOf(initialTerm !in presetTerms) }
    var termValue by remember(editingExam) { mutableStateOf(initialTerm) }
    var yearText by remember(editingExam, defaultYear) {
        mutableStateOf((editingExam?.result?.year ?: defaultYear).toString())
    }
    var totalOutOfFinalText by remember(editingExam) {
        mutableStateOf(editingExam?.result?.totalOutOfFinal?.let { ExamCalculations.formatMark(it) } ?: "100")
    }
    var totalOutOfThisTermText by remember(editingExam) {
        mutableStateOf(editingExam?.result?.totalOutOfThisTerm?.let { ExamCalculations.formatMark(it) } ?: "100")
    }

    val subjectDrafts = remember(editingExam) {
        mutableStateListOf<SubjectDraftInput>().apply {
            val existing = editingExam?.subjects.orEmpty()
            if (existing.isNotEmpty()) {
                addAll(
                    existing.map {
                        SubjectDraftInput(
                            id = it.id,
                            name = it.name,
                            marksObtained = ExamCalculations.formatMark(it.marksObtained),
                            outOfThisTerm = ExamCalculations.formatMark(it.outOfThisTerm),
                            outOfFinal = ExamCalculations.formatMark(it.outOfFinal),
                        )
                    },
                )
            } else {
                add(SubjectDraftInput())
            }
        }
    }

    var validationError by remember { mutableStateOf<String?>(null) }

    val liveOverallPct = remember(subjectDrafts.toList()) {
        val validWithWeights = subjectDrafts.mapNotNull { d ->
            val obt = d.marksObtained.toDoubleOrNull()
            val termMax = d.outOfThisTerm.toDoubleOrNull()
            val weight = d.outOfFinal.toDoubleOrNull() ?: 0.0
            if (obt != null && termMax != null && termMax > 0.0) {
                Triple((obt / termMax) * 100.0, weight, obt to termMax)
            } else {
                null
            }
        }
        val sumWeights = validWithWeights.sumOf { it.second.coerceAtLeast(0.0) }
        if (sumWeights > 0.0) {
            validWithWeights.sumOf { it.first * it.second.coerceAtLeast(0.0) } / sumWeights
        } else {
            val validObtained = validWithWeights.sumOf { it.third.first }
            val validTermMax = validWithWeights.sumOf { it.third.second }
            if (validTermMax > 0.0) (validObtained / validTermMax) * 100.0 else 0.0
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.background,
        contentColor = palette.title,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = if (editingExam == null) "Add Exam Result" else "Edit Exam Result",
                        color = palette.title,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Text(
                        text = streamName,
                        color = palette.accent,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.action_cancel),
                        tint = palette.subtext,
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            FieldHeader("Exam Name")
            OutlinedTextField(
                value = examName,
                onValueChange = {
                    examName = it
                    validationError = null
                },
                placeholder = { Text("e.g., End of Term Assessment", color = palette.subtext.copy(alpha = 0.6f)) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = palette.card,
                    unfocusedContainerColor = palette.card,
                    focusedBorderColor = palette.accent,
                    unfocusedBorderColor = palette.border,
                    focusedTextColor = palette.title,
                    unfocusedTextColor = palette.title,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("result_exam_name_input"),
            )

            Spacer(modifier = Modifier.height(14.dp))
            FieldHeader("Term & Year")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                presetTerms.forEach { t ->
                    val selected = !isCustomTerm && termValue == t
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(if (selected) palette.accent else palette.card)
                            .border(1.dp, if (selected) palette.accent else palette.border, RoundedCornerShape(20.dp))
                            .clickable {
                                isCustomTerm = false
                                termValue = t
                                validationError = null
                            }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = "Term $t",
                            color = if (selected) Color.White else palette.text,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (isCustomTerm) palette.accent else palette.card)
                        .border(1.dp, if (isCustomTerm) palette.accent else palette.border, RoundedCornerShape(20.dp))
                        .clickable {
                            isCustomTerm = true
                            if (termValue in presetTerms) termValue = ""
                            validationError = null
                        }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = "Custom",
                        color = if (isCustomTerm) Color.White else palette.text,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (isCustomTerm) {
                    OutlinedTextField(
                        value = termValue,
                        onValueChange = {
                            termValue = it
                            validationError = null
                        },
                        label = { Text("Custom Term", fontSize = 12.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = palette.card,
                            unfocusedContainerColor = palette.card,
                            focusedBorderColor = palette.accent,
                            unfocusedBorderColor = palette.border,
                            focusedTextColor = palette.title,
                            unfocusedTextColor = palette.title,
                        ),
                        modifier = Modifier.weight(1f),
                    )
                }
                OutlinedTextField(
                    value = yearText,
                    onValueChange = {
                        yearText = it.filter { ch -> ch.isDigit() }.take(4)
                        validationError = null
                    },
                    label = { Text("Year", fontSize = 12.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = palette.card,
                        unfocusedContainerColor = palette.card,
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.border,
                        focusedTextColor = palette.title,
                        unfocusedTextColor = palette.title,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("result_year_input"),
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            FieldHeader("Exam Contribution & Max")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = totalOutOfFinalText,
                    onValueChange = {
                        totalOutOfFinalText = it
                        validationError = null
                    },
                    label = { Text("% to final score", fontSize = 12.sp) },
                    placeholder = { Text("e.g., 20", color = palette.subtext.copy(alpha = 0.6f)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = palette.card,
                        unfocusedContainerColor = palette.card,
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.border,
                        focusedTextColor = palette.title,
                        unfocusedTextColor = palette.title,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("result_out_of_final_input"),
                )
                OutlinedTextField(
                    value = totalOutOfThisTermText,
                    onValueChange = {
                        totalOutOfThisTermText = it
                        validationError = null
                    },
                    label = { Text("Out of (this term)", fontSize = 12.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = palette.card,
                        unfocusedContainerColor = palette.card,
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.border,
                        focusedTextColor = palette.title,
                        unfocusedTextColor = palette.title,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("result_out_of_term_input"),
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FieldHeader("Subject Marks")
                OutlinedButton(
                    onClick = { subjectDrafts.add(SubjectDraftInput(id = UUID.randomUUID().toString())) },
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.65f)),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 38.dp)
                        .testTag("add_subject_button"),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, tint = palette.accent, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("+ Add subject", color = palette.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                subjectDrafts.forEachIndexed { index, draft ->
                    val obt = draft.marksObtained.toDoubleOrNull()
                    val termMax = draft.outOfThisTerm.toDoubleOrNull()
                    val pct = if (obt != null && termMax != null && termMax > 0.0) {
                        (obt / termMax) * 100.0
                    } else {
                        null
                    }
                    val pctTone = pct?.let { ExamCalculations.averageTone(it) }
                    val pctColor = pctTone?.let { ExamCalculations.toneColor(it, palette) } ?: palette.subtext

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(palette.card)
                            .border(1.dp, palette.border, RoundedCornerShape(16.dp))
                            .padding(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Subject ${index + 1}",
                                color = palette.subtext,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(pctColor.copy(alpha = 0.14f))
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Text(
                                        text = pct?.let { ExamCalculations.formatPercent(it) } ?: "0.0%",
                                        color = pctColor,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                    )
                                }
                                IconButton(
                                    onClick = { subjectDrafts.removeAt(index) },
                                    modifier = Modifier.size(36.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteOutline,
                                        contentDescription = "Remove subject",
                                        tint = palette.delete,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedTextField(
                            value = draft.name,
                            onValueChange = { next ->
                                subjectDrafts[index] = draft.copy(name = next)
                                validationError = null
                            },
                            placeholder = { Text("Subject name", color = palette.subtext.copy(alpha = 0.6f)) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = palette.secondarySurface,
                                unfocusedContainerColor = palette.secondarySurface,
                                focusedBorderColor = palette.accent,
                                unfocusedBorderColor = palette.border,
                                focusedTextColor = palette.title,
                                unfocusedTextColor = palette.title,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )

                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = draft.marksObtained,
                                onValueChange = { next ->
                                    subjectDrafts[index] = draft.copy(marksObtained = next)
                                    validationError = null
                                },
                                label = { Text("Obtained", fontSize = 11.sp) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = palette.secondarySurface,
                                    unfocusedContainerColor = palette.secondarySurface,
                                    focusedBorderColor = palette.accent,
                                    unfocusedBorderColor = palette.border,
                                    focusedTextColor = palette.title,
                                    unfocusedTextColor = palette.title,
                                ),
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = draft.outOfThisTerm,
                                onValueChange = { next ->
                                    subjectDrafts[index] = draft.copy(outOfThisTerm = next)
                                    validationError = null
                                },
                                label = { Text("Term max", fontSize = 11.sp) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = palette.secondarySurface,
                                    unfocusedContainerColor = palette.secondarySurface,
                                    focusedBorderColor = palette.accent,
                                    unfocusedBorderColor = palette.border,
                                    focusedTextColor = palette.title,
                                    unfocusedTextColor = palette.title,
                                ),
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = draft.outOfFinal,
                                onValueChange = { next ->
                                    subjectDrafts[index] = draft.copy(outOfFinal = next)
                                    validationError = null
                                },
                                label = { Text("Final %", fontSize = 11.sp) },
                                placeholder = { Text("e.g. 20", color = palette.subtext.copy(alpha = 0.6f), fontSize = 11.sp) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = palette.secondarySurface,
                                    unfocusedContainerColor = palette.secondarySurface,
                                    focusedBorderColor = palette.accent,
                                    unfocusedBorderColor = palette.border,
                                    focusedTextColor = palette.title,
                                    unfocusedTextColor = palette.title,
                                ),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Live Overall Percentage Banner
            val overallColor = ExamCalculations.toneColor(ExamCalculations.averageTone(liveOverallPct), palette)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(overallColor.copy(alpha = 0.12f))
                    .border(1.dp, overallColor.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Overall Exam Percentage",
                    color = palette.title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = ExamCalculations.formatPercent(liveOverallPct),
                    color = overallColor,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            }

            if (validationError != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.taskRed.copy(alpha = 0.14f))
                        .border(1.dp, palette.taskRed.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = validationError.orEmpty(),
                        color = palette.taskRed,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = {
                    val error = validateExamResultDraft(
                        examName = examName,
                        termValue = termValue,
                        yearText = yearText,
                        totalOutOfFinalText = totalOutOfFinalText,
                        totalOutOfThisTermText = totalOutOfThisTermText,
                        subjects = subjectDrafts,
                    )
                    if (error != null) {
                        validationError = error
                    } else {
                        onSave(
                            editingExam?.result?.id,
                            streamId,
                            examName,
                            termValue,
                            yearText.toInt(),
                            totalOutOfFinalText.toDouble(),
                            totalOutOfThisTermText.toDouble(),
                            subjectDrafts.toList(),
                        )
                        onDismiss()
                    }
                },
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_exam_result_button"),
            ) {
                Text(
                    text = if (editingExam == null) "Save Result" else "Update Result",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

private fun validateExamResultDraft(
    examName: String,
    termValue: String,
    yearText: String,
    totalOutOfFinalText: String,
    totalOutOfThisTermText: String,
    subjects: List<SubjectDraftInput>,
): String? {
    if (examName.isBlank()) return "Exam name cannot be empty."
    if (termValue.isBlank()) return "Term cannot be empty."
    val year = yearText.toIntOrNull()
    if (year == null || year < 1900 || year > 2100) return "Enter a valid year."
    val finalWeightPct = totalOutOfFinalText.toDoubleOrNull()
    val termMax = totalOutOfThisTermText.toDoubleOrNull()
    if (finalWeightPct == null || finalWeightPct <= 0.0 || finalWeightPct > 100.0) {
        return "% to final score must be between 0 and 100."
    }
    if (termMax == null || termMax <= 0.0) return "Out of (this term) must be greater than 0."
    if (subjects.isEmpty()) return "Please add at least one subject."

    subjects.forEachIndexed { idx, s ->
        val label = if (s.name.isBlank()) "Subject ${idx + 1}" else s.name.trim()
        if (s.name.isBlank()) return "Subject ${idx + 1} name cannot be empty."
        val obtained = s.marksObtained.toDoubleOrNull()
            ?: return "Enter valid marks obtained for $label."
        val subTermMax = s.outOfThisTerm.toDoubleOrNull()
            ?: return "Enter valid 'Term max' for $label."
        val subFinalPct = s.outOfFinal.toDoubleOrNull()
            ?: return "Enter valid 'Final %' for $label."
        if (obtained < 0.0) return "Marks obtained for $label cannot be negative."
        if (subTermMax <= 0.0) return "Term max for $label must be greater than 0."
        if (subFinalPct <= 0.0 || subFinalPct > 100.0) {
            return "Final % for $label must be between 0 and 100."
        }
        if (obtained > subTermMax) return "Marks obtained for $label cannot exceed the term max ($subTermMax)."
    }
    return null
}
