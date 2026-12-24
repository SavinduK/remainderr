package com.example.ui.diary

import android.app.Activity
import android.app.DatePickerDialog
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.QuestionAnswer
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Create
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.DiaryEntryModel
import com.example.data.local.DiaryFileStore
import com.example.data.local.DiaryPlace
import com.example.data.local.DiaryQaItem
import com.example.ui.theme.RemainderrTheme
import kotlinx.coroutines.launch
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditDiaryEntryScreen(
    folderPath: String,
    viewModel: DiaryViewModel,
    onBack: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    var isEditing by remember { mutableStateOf(false) }
    var loadedModel by remember { mutableStateOf<DiaryEntryModel?>(null) }
    var entryId by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var title by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    var summarySection by remember { mutableStateOf("") }
    var rawNotes by remember { mutableStateOf("") }
    var compiledWithGemini by remember { mutableStateOf(false) }
    var date by remember { mutableStateOf(LocalDate.now()) }
    var driveSyncedAt by remember { mutableLongStateOf(0L) }
    val imageSources = remember { mutableStateListOf<String>() }
    val qaItems = remember { mutableStateListOf<DiaryQaItem>() }
    val places = remember { mutableStateListOf<DiaryPlace>() }

    var isCompressingImages by remember { mutableStateOf(false) }
    var isImportingSummary by remember { mutableStateOf(false) }
    var isCompilingGemini by remember { mutableStateOf(false) }
    var geminiStatusMsg by remember { mutableStateOf<String?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showPlacePicker by remember { mutableStateOf(false) }
    var validationAlert by remember { mutableStateOf(false) }

    LaunchedEffect(folderPath) {
        val loaded = viewModel.loadSingleEntry(folderPath)
        if (loaded != null) {
            loadedModel = loaded
            entryId = loaded.id
            title = loaded.title
            text = loaded.text
            summarySection = loaded.summarySection
            rawNotes = loaded.rawNotes
            compiledWithGemini = loaded.compiledWithGemini
            driveSyncedAt = loaded.driveSyncedAt
            date = runCatching {
                Instant.parse(loaded.dateIso).atZone(ZoneId.systemDefault()).toLocalDate()
            }.getOrDefault(LocalDate.now())
            imageSources.clear()
            imageSources.addAll(loaded.imagePaths)
            qaItems.clear()
            qaItems.addAll(loaded.qaItems)
            places.clear()
            places.addAll(loaded.places)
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

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                isCompressingImages = true
                val compressed = viewModel.compressPickedUrisForEdit(uris, date)
                imageSources.addAll(compressed.map { it.localFilePath })
                isCompressingImages = false
            }
        }
    }

    val openDatePicker = {
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                date = LocalDate.of(year, month + 1, dayOfMonth)
            },
            date.year,
            date.monthValue - 1,
            date.dayOfMonth,
        ).show()
    }

    val saveChanges: (Boolean) -> Unit = { alsoUploadToDrive ->
        if (imageSources.isEmpty() && text.isBlank() && title.isBlank() && summarySection.isBlank() && qaItems.none { it.answer.isNotBlank() } && places.isEmpty()) {
            validationAlert = true
        } else {
            val iso = date.atStartOfDay(ZoneId.systemDefault()).toInstant().toString()
            viewModel.updateEntry(
                folderPath = folderPath,
                existingId = entryId,
                title = title,
                text = text,
                dateIso = iso,
                sources = imageSources.toList(),
                summarySection = summarySection,
                qaItems = qaItems.toList(),
                rawNotes = rawNotes,
                compiledWithGemini = compiledWithGemini,
                places = places.toList(),
                onSaved = { updated ->
                    loadedModel = updated
                    imageSources.clear()
                    imageSources.addAll(updated.imagePaths)
                    places.clear()
                    places.addAll(updated.places)
                    driveSyncedAt = updated.driveSyncedAt
                    isEditing = false
                    if (alsoUploadToDrive && activity != null) {
                        viewModel.saveSingleEntryToDrive(activity, updated) { synced ->
                            loadedModel = synced
                            driveSyncedAt = synced.driveSyncedAt
                        }
                    }
                },
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState()),
    ) {
        // Top Header Media Carousel
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(300.dp),
        ) {
            if (imageSources.isNotEmpty()) {
                val pagerState = rememberPagerState(pageCount = { imageSources.size })
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                ) { page ->
                    val src = imageSources[page]
                    val model: Any = if (src.startsWith("/")) File(src) else src
                    Box(modifier = Modifier.fillMaxSize()) {
                        AsyncImage(
                            model = model,
                            contentDescription = "Journal image",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        if (isEditing) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .statusBarsPadding()
                                    .padding(top = 58.dp, end = 20.dp)
                                    .minimumInteractiveComponentSize()
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(Color(0x99000000))
                                    .clickable { imageSources.removeAt(page) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Remove photo",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }

                // Image count pill
                val currentSizeLabel = remember(pagerState.currentPage, imageSources.toList()) {
                    val path = imageSources.getOrNull(pagerState.currentPage)
                    val bytes = if (path != null && path.startsWith("/")) File(path).length() else 0L
                    if (bytes > 0L) "${pagerState.currentPage + 1}/${imageSources.size} • ${DiaryFileStore.formatByteSize(bytes)}"
                    else "${pagerState.currentPage + 1}/${imageSources.size}"
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0x99000000),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 16.dp, bottom = 32.dp),
                ) {
                    Text(
                        text = currentSizeLabel,
                        color = Color.White,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(palette.secondarySurface)
                        .clickable {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                            isEditing = true
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Image,
                        contentDescription = null,
                        tint = palette.subtext,
                        modifier = Modifier.size(44.dp),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (isCompressingImages) "Compressing photos..." else "Tap to Add Compressed Photos",
                        color = palette.subtext,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            // Floating Top Nav Buttons
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.White,
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onBack),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                            tint = Color(0xFF1A1A1A),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (activity != null && loadedModel != null) {
                        Surface(
                            shape = CircleShape,
                            color = Color.White,
                            shadowElevation = 4.dp,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .testTag("diary_edit_drive_button")
                                .clickable(enabled = !state.isBusyDrive) {
                                    if (isEditing) {
                                        saveChanges(true)
                                    } else {
                                        loadedModel?.let { current ->
                                            viewModel.saveSingleEntryToDrive(activity, current) { synced ->
                                                loadedModel = synced
                                                driveSyncedAt = synced.driveSyncedAt
                                            }
                                        }
                                    }
                                },
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (state.isBusyDrive) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = palette.accent,
                                    )
                                } else {
                                    Icon(
                                        imageVector = if (driveSyncedAt > 0L) Icons.Filled.CloudDone else Icons.Filled.CloudUpload,
                                        contentDescription = "Save to Google Drive",
                                        tint = if (driveSyncedAt > 0L) palette.success else palette.accent,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = Color.White,
                        shadowElevation = 4.dp,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .testTag("diary_edit_toggle_button")
                            .clickable {
                                if (isEditing) saveChanges(false) else isEditing = true
                            },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isEditing) Icons.Filled.Check else Icons.Outlined.Create,
                                contentDescription = if (isEditing) "Save" else "Edit",
                                tint = if (isEditing) palette.accent else Color(0xFF1A1A1A),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }

            // Floating Action Pills in Edit Mode
            if (isEditing) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 30.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(Color(0xFFEF4444))
                            .clickable { showDeleteConfirm = true }
                            .padding(horizontal = 18.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Filled.Delete, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Text("Delete", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    Row(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(Color(0xFF18181B))
                            .clickable {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            }
                            .padding(horizontal = 18.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Filled.PhotoCamera, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Text(
                            text = if (isCompressingImages) "Compressing..." else "Add Photos",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }

        // Overlapping Bottom Sheet Content Area
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .offset(y = (-20).dp),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = palette.card,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 24.dp),
            ) {
                state.statusBanner?.let { banner ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (state.isStatusError) palette.delete.copy(alpha = 0.12f) else palette.success.copy(alpha = 0.12f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp),
                    ) {
                        Text(
                            text = banner,
                            color = if (state.isStatusError) palette.delete else palette.title,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }

                val formattedDate = date.format(DateTimeFormatter.ofPattern("EEEE, MMM d, yyyy", Locale.US))

                if (isEditing) {
                    Text(
                        text = "TITLE",
                        color = palette.subtext,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.8.sp,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        placeholder = { Text("Enter Title...", color = palette.subtext) },
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = palette.secondarySurface,
                            unfocusedContainerColor = palette.secondarySurface,
                            focusedBorderColor = palette.accent,
                            unfocusedBorderColor = Color.Transparent,
                            focusedTextColor = palette.title,
                            unfocusedTextColor = palette.title,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Text(
                        text = "DATE",
                        color = palette.subtext,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.8.sp,
                        modifier = Modifier.padding(top = 14.dp, bottom = 6.dp),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.secondarySurface)
                            .clickable(onClick = openDatePicker)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                    ) {
                        Text(text = formattedDate, color = palette.title, fontSize = 15.5.sp)
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 16.dp, bottom = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "PLACES VISITED (${places.size})",
                            color = palette.subtext,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.8.sp,
                        )
                        TextButton(
                            onClick = { showPlacePicker = true },
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("diary_edit_add_place_button"),
                        ) {
                            Icon(Icons.Filled.LocationOn, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Add Place")
                        }
                    }
                    if (places.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            places.forEach { place ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = palette.accent.copy(alpha = 0.12f),
                                    border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.35f)),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(start = 10.dp, end = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(Icons.Filled.LocationOn, contentDescription = null, tint = palette.accent, modifier = Modifier.size(14.dp))
                                        Text(place.name, color = palette.title, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                        IconButton(
                                            onClick = { places.removeAll { it.id == place.id } },
                                            modifier = Modifier.size(48.dp),
                                        ) {
                                            Icon(Icons.Filled.Close, contentDescription = "Remove ${place.name}", tint = palette.subtext, modifier = Modifier.size(14.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 16.dp, bottom = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "DAY SUMMARY (TASKS & GITHUB)",
                            color = palette.subtext,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.8.sp,
                        )
                        TextButton(
                            onClick = {
                                scope.launch {
                                    isImportingSummary = true
                                    val res = viewModel.buildDaySummaryForDate(date)
                                    summarySection = res.summaryText
                                    isImportingSummary = false
                                }
                            },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isImportingSummary) "Importing..." else "Import Day")
                        }
                    }
                    OutlinedTextField(
                        value = summarySection,
                        onValueChange = { summarySection = it },
                        placeholder = { Text("Import task & GitHub activity for this date...", color = palette.subtext) },
                        minLines = 3,
                        maxLines = 8,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = palette.secondarySurface,
                            unfocusedContainerColor = palette.secondarySurface,
                            focusedBorderColor = palette.accent,
                            unfocusedBorderColor = Color.Transparent,
                            focusedTextColor = palette.title,
                            unfocusedTextColor = palette.title,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 16.dp, bottom = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Q&A REFLECTIONS",
                            color = palette.subtext,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.8.sp,
                        )
                        TextButton(
                            onClick = {
                                qaItems.add(DiaryQaItem("What stands out most about today?", ""))
                            },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Add Q&A")
                        }
                    }
                    qaItems.forEachIndexed { idx, qa ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = palette.secondarySurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = qa.question,
                                    color = palette.title,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                OutlinedTextField(
                                    value = qa.answer,
                                    onValueChange = { newAns ->
                                        qaItems[idx] = qa.copy(answer = newAns)
                                    },
                                    placeholder = { Text("Your answer...") },
                                    minLines = 2,
                                    shape = RoundedCornerShape(10.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = palette.card,
                                        unfocusedContainerColor = palette.card,
                                        focusedBorderColor = palette.accent,
                                        unfocusedBorderColor = palette.border,
                                        focusedTextColor = palette.title,
                                        unfocusedTextColor = palette.title,
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                isCompilingGemini = true
                                geminiStatusMsg = null
                                val res = viewModel.compileExistingEntryWithGemini(
                                    date = date,
                                    summarySection = summarySection,
                                    qaItems = qaItems.toList(),
                                    notes = rawNotes.ifBlank { text },
                                    imagePaths = imageSources.toList(),
                                )
                                res.onSuccess { draft ->
                                    title = draft.title
                                    text = draft.body
                                    compiledWithGemini = true
                                    geminiStatusMsg = "Recompiled cleanly with Gemini."
                                }.onFailure { err ->
                                    geminiStatusMsg = err.message ?: "Gemini compilation failed."
                                }
                                isCompilingGemini = false
                            }
                        },
                        enabled = !isCompilingGemini,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, palette.accent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("diary_edit_recompile_gemini"),
                    ) {
                        if (isCompilingGemini) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = palette.accent)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Recompiling with Gemini...", color = palette.accent, fontWeight = FontWeight.Bold)
                        } else {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = palette.accent, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Recompile Entry with Gemini", color = palette.accent, fontWeight = FontWeight.Bold)
                        }
                    }

                    geminiStatusMsg?.let { msg ->
                        Text(
                            text = msg,
                            color = if (msg.contains("cleanly")) palette.success else palette.delete,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }

                    Text(
                        text = "JOURNAL ENTRY",
                        color = palette.subtext,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.8.sp,
                        modifier = Modifier.padding(top = 14.dp, bottom = 6.dp),
                    )
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        placeholder = { Text("No details provided.", color = palette.subtext) },
                        minLines = 5,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = palette.secondarySurface,
                            unfocusedContainerColor = palette.secondarySurface,
                            focusedBorderColor = palette.accent,
                            unfocusedBorderColor = Color.Transparent,
                            focusedTextColor = palette.title,
                            unfocusedTextColor = palette.title,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Spacer(modifier = Modifier.height(20.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { saveChanges(false) },
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp),
                        ) {
                            Text("Save Changes", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        }
                        if (activity != null) {
                            OutlinedButton(
                                onClick = { saveChanges(true) },
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, palette.accent),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp),
                            ) {
                                Text("Save & Drive", color = palette.accent, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                } else {
                    // READ MODE
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = formattedDate,
                            color = palette.subtext,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (driveSyncedAt > 0L) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CloudDone,
                                    contentDescription = null,
                                    tint = palette.success,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = "Saved in Drive",
                                    color = palette.success,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }

                    Text(
                        text = title.ifBlank { stringResource(R.string.untitled_entry) },
                        color = palette.title,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.ExtraBold,
                        lineHeight = 32.sp,
                    )

                    if (compiledWithGemini || summarySection.isNotBlank() || qaItems.any { it.answer.isNotBlank() } || places.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            places.forEach { place ->
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(palette.accent.copy(alpha = 0.14f))
                                        .clickable {
                                            viewModel.focusOnMapPlace(place.latitude, place.longitude)
                                            onBack()
                                        }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(Icons.Filled.LocationOn, contentDescription = "Show on travel map", tint = palette.accent, modifier = Modifier.size(14.dp))
                                    Text(
                                        text = if (place.subtitle.isNotBlank()) "${place.name} • ${place.subtitle}" else place.name,
                                        color = palette.accent,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                            if (compiledWithGemini) {
                                DetailTagChip(Icons.Filled.AutoAwesome, "Compiled with Gemini", palette.accent)
                            }
                            if (summarySection.isNotBlank()) {
                                DetailTagChip(Icons.Filled.Checklist, "Day Summary", palette.taskBlue)
                            }
                            val answeredCount = qaItems.count { it.answer.isNotBlank() }
                            if (answeredCount > 0) {
                                DetailTagChip(Icons.Filled.QuestionAnswer, "$answeredCount Q&A Reflections", palette.taskGreen)
                            }
                        }
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 16.dp),
                        color = palette.border,
                    )

                    Text(
                        text = text.ifBlank { stringResource(R.string.no_details_provided) },
                        color = if (text.isNotBlank()) palette.title else palette.subtext,
                        fontSize = 16.sp,
                        lineHeight = 25.sp,
                    )

                    if (summarySection.isNotBlank()) {
                        Spacer(modifier = Modifier.height(20.dp))
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = palette.secondarySurface,
                            border = BorderStroke(1.dp, palette.border),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Checklist,
                                        contentDescription = null,
                                        tint = palette.taskBlue,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = "DAY ACTIVITY SUMMARY",
                                        color = palette.taskBlue,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 0.7.sp,
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = summarySection,
                                    color = palette.title,
                                    fontSize = 13.5.sp,
                                    lineHeight = 20.sp,
                                )
                            }
                        }
                    }

                    val answeredQa = qaItems.filter { it.answer.isNotBlank() }
                    if (answeredQa.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(18.dp))
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = palette.secondarySurface,
                            border = BorderStroke(1.dp, palette.border),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.QuestionAnswer,
                                        contentDescription = null,
                                        tint = palette.taskGreen,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = "DAILY Q&A REFLECTIONS",
                                        color = palette.taskGreen,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 0.7.sp,
                                    )
                                }
                                answeredQa.forEachIndexed { idx, item ->
                                    Column {
                                        Text(
                                            text = "Q${idx + 1}. ${item.question}",
                                            color = palette.subtext,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = item.answer,
                                            color = palette.title,
                                            fontSize = 14.sp,
                                            lineHeight = 20.sp,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (activity != null && loadedModel != null) {
                        Spacer(modifier = Modifier.height(20.dp))
                        OutlinedButton(
                            onClick = {
                                loadedModel?.let { current ->
                                    viewModel.saveSingleEntryToDrive(activity, current) { synced ->
                                        loadedModel = synced
                                        driveSyncedAt = synced.driveSyncedAt
                                    }
                                }
                            },
                            enabled = !state.isBusyDrive,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.6f)),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("diary_detail_save_drive_button"),
                        ) {
                            Icon(
                                imageVector = if (driveSyncedAt > 0L) Icons.Filled.CloudDone else Icons.Filled.CloudUpload,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (driveSyncedAt > 0L) "Update Text & Photos on Drive" else "Save Text & Compressed Photos to Drive",
                                color = palette.accent,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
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
                val exists = places.any {
                    it.name.equals(place.name, ignoreCase = true) &&
                        kotlin.math.abs(it.latitude - place.latitude) < 0.01 &&
                        kotlin.math.abs(it.longitude - place.longitude) < 0.01
                }
                if (!exists) places.add(place)
                showPlacePicker = false
            },
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = palette.card,
            title = { Text(stringResource(R.string.delete_entry_title), color = palette.title, fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.delete_entry_confirm), color = palette.subtext) },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(R.string.action_cancel), color = palette.subtext)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        viewModel.deleteEntry(folderPath, onBack)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.delete),
                ) {
                    Text(stringResource(R.string.action_delete), color = Color.White)
                }
            },
        )
    }

    if (validationAlert) {
        AlertDialog(
            onDismissRequest = { validationAlert = false },
            containerColor = palette.card,
            title = { Text("Empty Entry", color = palette.title, fontWeight = FontWeight.Bold) },
            text = { Text("Please add at least a title, note, summary, Q&A answer, or photo.", color = palette.subtext) },
            confirmButton = {
                TextButton(onClick = { validationAlert = false }) {
                    Text("OK", color = palette.accent, fontWeight = FontWeight.Bold)
                }
            },
        )
    }
}

@Composable
private fun DetailTagChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(tint.copy(alpha = 0.12f))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(13.dp))
        Text(text = label, color = tint, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
    }
}
