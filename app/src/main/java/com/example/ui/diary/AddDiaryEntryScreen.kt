package com.example.ui.diary

import android.app.Activity
import android.app.DatePickerDialog
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.QuestionAnswer
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.DiaryFileStore
import com.example.data.local.StagedDiaryImage
import com.example.ui.theme.RemainderrTheme
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddDiaryEntryScreen(
    viewModel: DiaryViewModel,
    onBack: () -> Unit,
    onSaved: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val composer = state.composer
    val palette = RemainderrTheme.palette
    val context = LocalContext.current
    val activity = context as? Activity

    var summaryExpanded by remember { mutableStateOf(false) }
    var showAddQuestionDialog by remember { mutableStateOf(false) }
    var showPlacePicker by remember { mutableStateOf(false) }
    var customQuestionInput by remember { mutableStateOf("") }
    var showEmptyAlert by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.resetComposer(LocalDate.now())
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importPickedImagesToComposer(uris)
        }
    }

    val driveResolutionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        if (activity != null) {
            viewModel.handleDriveResolutionResult(activity, result.resultCode, result.data)
        }
    }

    LaunchedEffect(state.pendingDriveResolution) {
        val sender = state.pendingDriveResolution ?: return@LaunchedEffect
        viewModel.consumeDriveResolution()
        driveResolutionLauncher.launch(IntentSenderRequest.Builder(sender).build())
    }

    val openDatePicker = {
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                viewModel.setComposerDate(LocalDate.of(year, month + 1, dayOfMonth))
            },
            composer.selectedDate.year,
            composer.selectedDate.monthValue - 1,
            composer.selectedDate.dayOfMonth,
        ).show()
    }

    val canSave = composer.title.isNotBlank() ||
        composer.compiledStory.isNotBlank() ||
        composer.rawNotes.isNotBlank() ||
        composer.summarySection.isNotBlank() ||
        composer.qaItems.any { it.answer.isNotBlank() } ||
        composer.stagedImages.any { it.selected } ||
        composer.places.isNotEmpty()

    val formattedDate = remember(composer.selectedDate) {
        composer.selectedDate.format(DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.US))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.diaryBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        // Top Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.card)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("diary_add_back"),
            ) {
                Icon(
                    imageVector = Icons.Filled.ChevronLeft,
                    contentDescription = stringResource(R.string.action_back),
                    tint = palette.title,
                    modifier = Modifier.size(26.dp),
                )
            }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = palette.secondarySurface,
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .clickable(onClick = openDatePicker)
                    .testTag("diary_date_picker_pill"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.CalendarMonth,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = formattedDate,
                        color = palette.title,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            TextButton(
                onClick = {
                    if (!canSave) {
                        showEmptyAlert = true
                    } else {
                        viewModel.saveComposerEntry(onSaved = { onSaved() })
                    }
                },
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("diary_add_done"),
            ) {
                Text(
                    text = stringResource(R.string.action_save),
                    color = palette.accent,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        HorizontalDivider(color = palette.border, thickness = 1.dp)

        // Scrollable Studio Content
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 1. IMPORT DAY SUMMARIES (TASKS & GITHUB)
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = palette.card),
                border = BorderStroke(1.dp, palette.border),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("diary_day_summary_card"),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "1. Day Summary",
                                color = palette.title,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "Task completions & GitHub activity for the day",
                                color = palette.subtext,
                                fontSize = 12.sp,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = { viewModel.importDaySummaryForComposer(composer.selectedDate) },
                            enabled = !composer.isImportingSummary,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.5f)),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("diary_import_summary_button"),
                        ) {
                            if (composer.isImportingSummary) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = palette.accent,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = null,
                                    tint = palette.accent,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (composer.hasImportedSummary) "Refresh" else "Import",
                                    color = palette.accent,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SummaryStatBadge(
                            icon = Icons.Filled.CheckCircle,
                            text = "${composer.completedTasksCount}/${composer.totalTasksCount} Tasks",
                            tint = palette.taskGreen,
                            modifier = Modifier.weight(1f),
                        )
                        SummaryStatBadge(
                            icon = Icons.Filled.Code,
                            text = "${composer.gitHubCommitsCount} Commits • ${composer.gitHubRepoCount} Repos",
                            tint = palette.taskBlue,
                            modifier = Modifier.weight(1.2f),
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.secondarySurface)
                            .clickable { summaryExpanded = !summaryExpanded }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (summaryExpanded) "Hide imported summary section" else "Preview & edit imported summary section",
                            color = palette.title,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Icon(
                            imageVector = if (summaryExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = null,
                            tint = palette.subtext,
                        )
                    }

                    AnimatedVisibility(visible = summaryExpanded) {
                        OutlinedTextField(
                            value = composer.summarySection,
                            onValueChange = { viewModel.updateComposerSummarySection(it) },
                            placeholder = {
                                Text("Tap Import to pull your tasks & GitHub commits for this day.", color = palette.subtext)
                            },
                            minLines = 4,
                            maxLines = 10,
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
                                .padding(top = 10.dp)
                                .testTag("diary_summary_section_input"),
                        )
                    }
                }
            }

            // 2. IMPORT IMAGES FOR THE DAY (COMPRESSED)
            val displayedImages = remember(
                composer.stagedImages,
                composer.filterImagesToSelectedDayOnly,
            ) {
                if (composer.filterImagesToSelectedDayOnly) {
                    composer.stagedImages.filter { it.matchesSelectedDay }
                } else {
                    composer.stagedImages
                }
            }
            val selectedCount = remember(composer.stagedImages) {
                composer.stagedImages.count { it.selected }
            }

            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = palette.card),
                border = BorderStroke(1.dp, palette.border),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("diary_day_photos_card"),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "2. Day Photos ($selectedCount selected)",
                                color = palette.title,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "Pick photos from $formattedDate • auto-compressed",
                                color = palette.subtext,
                                fontSize = 12.sp,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("diary_pick_photos"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PhotoLibrary,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Pick Photos",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }

                    if (composer.stagedImages.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val matchingCount = composer.stagedImages.count { it.matchesSelectedDay }
                            FilterDayChip(
                                label = "All (${composer.stagedImages.size})",
                                active = !composer.filterImagesToSelectedDayOnly,
                                onClick = {
                                    if (composer.filterImagesToSelectedDayOnly) {
                                        viewModel.toggleFilterImagesToDay()
                                    }
                                },
                            )
                            FilterDayChip(
                                label = "This Day Only ($matchingCount)",
                                active = composer.filterImagesToSelectedDayOnly,
                                onClick = {
                                    if (!composer.filterImagesToSelectedDayOnly) {
                                        viewModel.toggleFilterImagesToDay()
                                    }
                                },
                            )
                        }
                    }

                    if (composer.isProcessingImages) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = palette.accent,
                            )
                            Text(
                                text = "Inspecting dates & compressing photos...",
                                color = palette.subtext,
                                fontSize = 12.5.sp,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    if (displayedImages.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(palette.secondarySurface)
                                .clickable {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                    )
                                }
                                .padding(vertical = 22.dp, horizontal = 16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = Icons.Filled.Compress,
                                    contentDescription = null,
                                    tint = palette.accent,
                                    modifier = Modifier.size(26.dp),
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Tap to browse photos taken or downloaded on $formattedDate",
                                    color = palette.title,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "Select one or multiple — compressed cleanly before saving",
                                    color = palette.subtext,
                                    fontSize = 11.5.sp,
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            displayedImages.forEach { img ->
                                StagedImageSelectionCard(
                                    image = img,
                                    onToggleSelect = { viewModel.toggleStagedImageSelection(img.id) },
                                    onRemove = { viewModel.removeStagedImage(img.id) },
                                )
                            }
                        }
                    }
                }
            }

            // 2b. PLACES VISITED (LINKED TO TRAVEL MAP)
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = palette.card),
                border = BorderStroke(1.dp, palette.border),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("diary_places_card"),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Places Visited (${composer.places.size})",
                                color = palette.title,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "Pinned on your Travel Map with this entry & photos",
                                color = palette.subtext,
                                fontSize = 12.sp,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = { showPlacePicker = true },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.5f)),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("diary_add_place_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.LocationOn,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Add Place", color = palette.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    if (composer.places.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            composer.places.forEach { place ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = palette.accent.copy(alpha = 0.12f),
                                    border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.35f)),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.LocationOn,
                                            contentDescription = null,
                                            tint = palette.accent,
                                            modifier = Modifier.size(15.dp),
                                        )
                                        Text(
                                            text = if (place.subtitle.isNotBlank()) "${place.name} • ${place.subtitle}" else place.name,
                                            color = palette.title,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        IconButton(
                                            onClick = { viewModel.removeComposerPlace(place.id) },
                                            modifier = Modifier.size(48.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Close,
                                                contentDescription = "Remove ${place.name}",
                                                tint = palette.subtext,
                                                modifier = Modifier.size(15.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. QUESTION & ANSWER MODE
            val answeredQaCount = remember(composer.qaItems) {
                composer.qaItems.count { it.answer.isNotBlank() }
            }
            val safeIndex = composer.activeQaIndex.coerceIn(0, (composer.qaItems.size - 1).coerceAtLeast(0))
            val activeQa = composer.qaItems.getOrNull(safeIndex)

            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = palette.card),
                border = BorderStroke(1.dp, palette.border),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("diary_qa_card"),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "3. Question & Answer Mode",
                                color = palette.title,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "$answeredQaCount of ${composer.qaItems.size} answered • becomes part of your entry",
                                color = palette.subtext,
                                fontSize = 12.sp,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = { viewModel.generateTailoredQuestions() },
                            enabled = !composer.isGeneratingQuestions,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.5f)),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("diary_ai_questions_button"),
                        ) {
                            if (composer.isGeneratingQuestions) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(15.dp),
                                    strokeWidth = 2.dp,
                                    color = palette.accent,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    tint = palette.accent,
                                    modifier = Modifier.size(15.dp),
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "AI Questions",
                                    color = palette.accent,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Stepper Question Pills
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        composer.qaItems.forEachIndexed { idx, item ->
                            val isSelected = idx == safeIndex
                            val isAnswered = item.answer.isNotBlank()
                            Box(
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        when {
                                            isSelected -> palette.accent
                                            isAnswered -> palette.taskGreen.copy(alpha = 0.16f)
                                            else -> palette.secondarySurface
                                        },
                                    )
                                    .border(
                                        1.dp,
                                        when {
                                            isSelected -> palette.accent
                                            isAnswered -> palette.taskGreen.copy(alpha = 0.5f)
                                            else -> palette.border
                                        },
                                        RoundedCornerShape(12.dp),
                                    )
                                    .clickable { viewModel.setActiveQaIndex(idx) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = "Q${idx + 1}",
                                        color = when {
                                            isSelected -> Color.White
                                            isAnswered -> palette.taskGreen
                                            else -> palette.title
                                        },
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    if (isAnswered && !isSelected) {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = null,
                                            tint = palette.taskGreen,
                                            modifier = Modifier.size(13.dp),
                                        )
                                    }
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.secondarySurface)
                                .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                                .clickable { showAddQuestionDialog = true }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = "Add custom question",
                                    tint = palette.accent,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = "Custom",
                                    color = palette.accent,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }

                    if (activeQa != null) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = palette.secondarySurface,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.QuestionAnswer,
                                        contentDescription = null,
                                        tint = palette.accent,
                                        modifier = Modifier
                                            .padding(top = 2.dp)
                                            .size(17.dp),
                                    )
                                    Text(
                                        text = activeQa.question,
                                        color = palette.title,
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        lineHeight = 20.sp,
                                    )
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                OutlinedTextField(
                                    value = activeQa.answer,
                                    onValueChange = { viewModel.updateQaAnswer(safeIndex, it) },
                                    placeholder = {
                                        Text("Type your answer...", color = palette.subtext)
                                    },
                                    minLines = 2,
                                    maxLines = 5,
                                    shape = RoundedCornerShape(12.dp),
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
                                        .testTag("diary_qa_answer_input"),
                                )

                                Spacer(modifier = Modifier.height(8.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    TextButton(
                                        onClick = { viewModel.setActiveQaIndex(safeIndex - 1) },
                                        enabled = safeIndex > 0,
                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Previous")
                                    }

                                    TextButton(
                                        onClick = { viewModel.setActiveQaIndex(safeIndex + 1) },
                                        enabled = safeIndex < composer.qaItems.lastIndex,
                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                    ) {
                                        Text("Next Question")
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 4. NOTES + COMPILE WITH GEMINI + FINAL ENTRY EDITOR
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = palette.card),
                border = BorderStroke(1.dp, palette.border),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "4. Personal Notes & Gemini Compiler",
                        color = palette.title,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Add quick thoughts, then compile summary + Q&As + photos into one cohesive journal entry.",
                        color = palette.subtext,
                        fontSize = 12.sp,
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = composer.rawNotes,
                        onValueChange = { viewModel.updateComposerRawNotes(it) },
                        label = { Text("Quick notes (optional)") },
                        placeholder = { Text("Anything else you want included...") },
                        minLines = 2,
                        maxLines = 5,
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
                            .testTag("diary_raw_notes_input"),
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Button(
                        onClick = { viewModel.compileComposerWithGemini() },
                        enabled = !composer.isCompilingGemini,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("diary_compile_gemini_button"),
                    ) {
                        if (composer.isCompilingGemini) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = Color.White,
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Compiling with Gemini...",
                                color = Color.White,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (composer.compiledWithGemini) "Recompile Entry with Gemini" else "Compile Everything with Gemini",
                                color = Color.White,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }

                    composer.geminiError?.let { err ->
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = err,
                            color = palette.delete,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = palette.border)
                    Spacer(modifier = Modifier.height(14.dp))

                    OutlinedTextField(
                        value = composer.title,
                        onValueChange = { viewModel.updateComposerTitle(it) },
                        label = { Text("Entry Title") },
                        placeholder = { Text("Generated by Gemini or write your own") },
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
                            .testTag("diary_title_input"),
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = composer.compiledStory,
                        onValueChange = { viewModel.updateComposerStory(it) },
                        label = { Text("Compiled Journal Entry") },
                        placeholder = { Text("Tap Compile Everything with Gemini above, or write directly here...") },
                        minLines = 5,
                        maxLines = 14,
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
                            .testTag("diary_body_input"),
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }

        // Bottom Sticky Save / Save to Drive Bar
        Surface(
            color = palette.card,
            shadowElevation = 6.dp,
            border = BorderStroke(0.5.dp, palette.border),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        if (!canSave) {
                            showEmptyAlert = true
                        } else {
                            viewModel.saveComposerEntry(onSaved = { onSaved() })
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, palette.border),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("diary_save_local_button"),
                ) {
                    Text(
                        text = "Save Entry",
                        color = palette.title,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }

                Button(
                    onClick = {
                        if (!canSave) {
                            showEmptyAlert = true
                        } else if (activity != null) {
                            viewModel.saveComposerEntry(
                                activity = activity,
                                alsoSaveToDrive = true,
                                onSaved = { onSaved() },
                            )
                        } else {
                            viewModel.saveComposerEntry(onSaved = { onSaved() })
                        }
                    },
                    enabled = !state.isBusyDrive,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                    modifier = Modifier
                        .weight(1.3f)
                        .height(50.dp)
                        .testTag("diary_save_drive_button"),
                ) {
                    if (state.isBusyDrive) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = Color.White,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.CloudUpload,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(17.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Save & Upload Drive",
                            color = Color.White,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }

    if (showPlacePicker) {
        PlacePickerDialog(
            title = "Add Place to Entry",
            confirmLabel = "Add Place",
            onDismiss = { showPlacePicker = false },
            onPlaceSelected = { place ->
                viewModel.addComposerPlace(place)
                showPlacePicker = false
            },
        )
    }

    if (showAddQuestionDialog) {
        AlertDialog(
            onDismissRequest = { showAddQuestionDialog = false },
            containerColor = palette.card,
            title = { Text("Add Custom Question", color = palette.title, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = customQuestionInput,
                    onValueChange = { customQuestionInput = it },
                    placeholder = { Text("Ask yourself something specific...") },
                    singleLine = false,
                    maxLines = 3,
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
            },
            dismissButton = {
                TextButton(onClick = { showAddQuestionDialog = false }) {
                    Text(stringResource(R.string.action_cancel), color = palette.subtext)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.addCustomQuestion(customQuestionInput)
                        customQuestionInput = ""
                        showAddQuestionDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                ) {
                    Text(stringResource(R.string.action_add), color = Color.White)
                }
            },
        )
    }

    if (showEmptyAlert) {
        AlertDialog(
            onDismissRequest = { showEmptyAlert = false },
            containerColor = palette.card,
            title = { Text("Empty Entry", color = palette.title, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "Please add notes, answer at least one Q&A question, import the day summary, or select a photo.",
                    color = palette.subtext,
                )
            },
            confirmButton = {
                TextButton(onClick = { showEmptyAlert = false }) {
                    Text("OK", color = palette.accent, fontWeight = FontWeight.Bold)
                }
            },
        )
    }
}

@Composable
private fun SummaryStatBadge(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    val palette = RemainderrTheme.palette
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(tint.copy(alpha = 0.11f))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(15.dp),
        )
        Text(
            text = text,
            color = palette.title,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun FilterDayChip(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    Box(
        modifier = Modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (active) palette.accent.copy(alpha = 0.14f) else palette.secondarySurface)
            .border(
                1.dp,
                if (active) palette.accent else palette.border,
                RoundedCornerShape(12.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (active) palette.accent else palette.subtext,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun StagedImageSelectionCard(
    image: StagedDiaryImage,
    onToggleSelect: () -> Unit,
    onRemove: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    val savedPct = remember(image.originalBytes, image.compressedBytes) {
        if (image.originalBytes > image.compressedBytes && image.originalBytes > 0L) {
            (((image.originalBytes - image.compressedBytes) * 100.0) / image.originalBytes).toInt()
        } else {
            0
        }
    }

    Column(
        modifier = Modifier
            .width(136.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(palette.secondarySurface)
            .border(
                width = if (image.selected) 2.dp else 1.dp,
                color = if (image.selected) palette.accent else palette.border,
                shape = RoundedCornerShape(16.dp),
            )
            .clickable(onClick = onToggleSelect),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(112.dp),
        ) {
            AsyncImage(
                model = File(image.localFilePath),
                contentDescription = image.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )

            // Selection check badge
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(if (image.selected) palette.accent else Color(0x99000000))
                    .border(1.5.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (image.selected) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = "Selected",
                        tint = Color.White,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }

            // Remove icon
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .minimumInteractiveComponentSize()
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(Color(0xAA000000))
                    .clickable(onClick = onRemove),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Remove photo",
                    tint = Color.White,
                    modifier = Modifier.size(14.dp),
                )
            }
        }

        Column(modifier = Modifier.padding(8.dp)) {
            val dateBadge = when {
                image.matchesSelectedDay -> "Selected Day"
                !image.captureDayIso.isNullOrBlank() -> image.captureDayIso
                else -> "Picked"
            }
            Text(
                text = dateBadge,
                color = if (image.matchesSelectedDay) palette.success else palette.subtext,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = buildString {
                    append(DiaryFileStore.formatByteSize(image.compressedBytes))
                    if (savedPct > 0) append(" (-$savedPct%)")
                },
                color = palette.title,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
