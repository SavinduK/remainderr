package com.example.ui.diary

import android.app.Activity
import android.app.DatePickerDialog
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.QuestionAnswer
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.DiaryEntryModel
import com.example.data.local.DiaryPlace
import com.example.data.local.DiaryQaItem
import com.example.widget.AppUsageStatsHelper
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DetailBlack = Color(0xFF000000)
private val DetailSurface = Color(0xFF141416)
private val DetailSurfaceElevated = Color(0xFF1E1E22)
private val DetailWhite = Color(0xFFFFFFFF)
private val DetailGrey = Color(0xFF8E8E93)
private val DetailBlue = Color(0xFF2F80ED)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditDiaryEntryScreen(
    folderPath: String,
    viewModel: DiaryViewModel,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    val liveEntry = remember(state.entries, folderPath) {
        state.entries.firstOrNull { it.folderPath == folderPath }
    }

    var isEditing by remember { mutableStateOf(false) }
    var initialized by remember { mutableStateOf(false) }
    var entryId by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var title by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    var summarySection by remember { mutableStateOf("") }
    var includeSummary by remember { mutableStateOf(false) }
    var rawNotes by remember { mutableStateOf("") }
    var compiledWithGemini by remember { mutableStateOf(false) }
    var compileStatus by remember { mutableStateOf(DiaryEntryModel.COMPILE_NONE) }
    var driveSyncPending by remember { mutableStateOf(false) }
    var driveSyncedAt by remember { mutableLongStateOf(0L) }
    var date by remember { mutableStateOf(LocalDate.now()) }
    val imageSources = remember { mutableStateListOf<String>() }
    val qaItems = remember { mutableStateListOf<DiaryQaItem>() }
    val places = remember { mutableStateListOf<DiaryPlace>() }

    var isProcessingPhotos by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showPlacePicker by remember { mutableStateOf(false) }
    var previewPhotoIndex by remember { mutableStateOf<Int?>(null) }

    val dayIso = remember(date) { date.toString() }
    val dayUsageFlow = remember(dayIso) { viewModel.observeDayUsageChart(context.applicationContext, dayIso) }
    val dayUsage by dayUsageFlow.collectAsStateWithLifecycle(initialValue = DayUsageChartData(dayIso = dayIso))

    fun applyEntryToUi(entry: DiaryEntryModel) {
        entryId = entry.id
        title = entry.title
        text = entry.text
        summarySection = entry.summarySection
        includeSummary = entry.includeSummary || entry.summarySection.isNotBlank()
        rawNotes = entry.rawNotes
        compiledWithGemini = entry.compiledWithGemini
        compileStatus = entry.compileStatus
        driveSyncPending = entry.driveSyncPending
        driveSyncedAt = entry.driveSyncedAt
        date = runCatching {
            Instant.parse(entry.dateIso).atZone(ZoneId.systemDefault()).toLocalDate()
        }.getOrDefault(LocalDate.now())
        imageSources.clear()
        imageSources.addAll(entry.imagePaths)
        qaItems.clear()
        qaItems.addAll(entry.qaItems)
        places.clear()
        places.addAll(entry.places)
    }

    LaunchedEffect(folderPath) {
        val loaded = viewModel.loadSingleEntry(folderPath)
        if (loaded != null) {
            applyEntryToUi(loaded)
            initialized = true
        }
    }

    // Keep status/compiled text live-synced while not actively editing
    LaunchedEffect(liveEntry?.updatedAt, liveEntry?.compileStatus, liveEntry?.driveSyncPending) {
        if (!initialized || isEditing || liveEntry == null) return@LaunchedEffect
        title = liveEntry.title
        text = liveEntry.text
        compiledWithGemini = liveEntry.compiledWithGemini
        compileStatus = liveEntry.compileStatus
        driveSyncPending = liveEntry.driveSyncPending
        driveSyncedAt = liveEntry.driveSyncedAt
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                isProcessingPhotos = true
                val added = viewModel.compressPickedUrisForEdit(uris, date)
                imageSources.addAll(added.map { it.localFilePath })
                isProcessingPhotos = false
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

    val saveChanges: () -> Unit = {
        val iso = date.atStartOfDay(ZoneId.systemDefault()).toInstant().toString()
        viewModel.updateEntry(
            folderPath = folderPath,
            existingId = entryId,
            title = title,
            text = text,
            dateIso = iso,
            sources = imageSources.toList(),
            summarySection = if (includeSummary) summarySection else "",
            qaItems = qaItems.toList(),
            rawNotes = rawNotes,
            compiledWithGemini = compiledWithGemini,
            places = places.toList(),
            includeSummary = includeSummary,
            activity = activity,
            onSaved = { updated ->
                applyEntryToUi(updated)
                isEditing = false
            },
        )
    }

    val formattedDate = remember(date) {
        date.format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DetailBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        // Minimalist Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("diary_detail_back_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = stringResource(R.string.action_back),
                    tint = DetailWhite,
                    modifier = Modifier.size(22.dp),
                )
            }

            Box(
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(enabled = isEditing, onClick = openDatePicker)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = formattedDate,
                    color = DetailWhite,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isEditing) {
                    IconButton(
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("diary_detail_delete_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = "Delete entry",
                            tint = DetailGrey,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                TextButton(
                    onClick = { if (isEditing) saveChanges() else isEditing = true },
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("diary_edit_toggle_button"),
                ) {
                    Text(
                        text = if (isEditing) "Save" else "Edit",
                        color = DetailBlue,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
        ) {
            // Subtle compiling / pending / retry status strip
            when (compileStatus) {
                DiaryEntryModel.COMPILE_COMPILING -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(bottom = 12.dp),
                    ) {
                        CircularProgressIndicator(
                            color = DetailBlue,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "Compiling...",
                            color = DetailGrey,
                            fontSize = 13.sp,
                        )
                    }
                }
                DiaryEntryModel.COMPILE_FAILED, DiaryEntryModel.COMPILE_PENDING -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(bottom = 12.dp),
                    ) {
                        Text(
                            text = if (compileStatus == DiaryEntryModel.COMPILE_FAILED) {
                                "Compile failed"
                            } else {
                                "Waiting to compile"
                            },
                            color = DetailGrey,
                            fontSize = 13.sp,
                        )
                        TextButton(
                            onClick = { viewModel.retryCompileEntry(folderPath, activity) },
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("diary_detail_retry_compile"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = null,
                                tint = DetailBlue,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Retry",
                                color = DetailBlue,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }

            // Photos Carousel
            if (imageSources.isNotEmpty() || isEditing) {
                val editPagerState = rememberPagerState(pageCount = { imageSources.size })
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(236.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(DetailSurface),
                ) {
                    if (imageSources.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .clickable {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                    )
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CameraAlt,
                                contentDescription = "Add Photos",
                                tint = DetailGrey,
                                modifier = Modifier.size(32.dp),
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = if (isProcessingPhotos) "Adding..." else "Add Photos",
                                color = DetailGrey,
                                fontSize = 14.5.sp,
                            )
                        }
                    } else {
                        HorizontalPager(
                            state = editPagerState,
                            modifier = Modifier.fillMaxSize(),
                        ) { page ->
                            val src = imageSources[page]
                            val model: Any = if (src.startsWith("/")) File(src) else src
                            Box(modifier = Modifier.fillMaxSize()) {
                                AsyncImage(
                                    model = model,
                                    contentDescription = "Journal photo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .testTag("diary_photo_item_$page")
                                        .clickable(enabled = !isEditing) {
                                            previewPhotoIndex = page
                                        },
                                )
                                if (isEditing) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(4.dp)
                                            .size(48.dp)
                                            .clickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = null,
                                            ) {
                                                imageSources.removeAt(page)
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(30.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xAA000000)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Close,
                                                contentDescription = "Remove photo",
                                                tint = DetailWhite,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (isEditing && imageSources.size > 1) {
                            DiaryPhotoOrderBadgeOverlay(
                                currentIndex = editPagerState.currentPage,
                                totalCount = imageSources.size,
                                onMakeCover = {
                                    val from = editPagerState.currentPage.coerceIn(0, imageSources.lastIndex)
                                    if (from > 0) {
                                        val moved = imageSources.removeAt(from)
                                        imageSources.add(0, moved)
                                        scope.launch { editPagerState.animateScrollToPage(0) }
                                    }
                                },
                                modifier = Modifier.align(Alignment.TopStart),
                            )
                        }

                        if (isEditing) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(4.dp)
                                    .size(48.dp)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                    ) {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                        )
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xAA000000)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Add,
                                        contentDescription = "Add more photos",
                                        tint = DetailWhite,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }

                        if (imageSources.size > 1) {
                            Row(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 14.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                repeat(imageSources.size) { idx ->
                                    val active = idx == editPagerState.currentPage
                                    Box(
                                        modifier = Modifier
                                            .size(if (active) 7.dp else 5.dp)
                                            .clip(CircleShape)
                                            .background(if (active) DetailWhite else DetailWhite.copy(alpha = 0.45f)),
                                    )
                                }
                            }
                        }
                    }
                }
                if (isEditing && imageSources.size > 1) {
                    Spacer(modifier = Modifier.height(10.dp))
                    val thumbModels: List<Any> = remember(imageSources.toList()) {
                        imageSources.map { src -> if (src.startsWith("/")) File(src) else src }
                    }
                    DiaryPhotoReorderStrip(
                        imageModels = thumbModels,
                        currentIndex = editPagerState.currentPage,
                        onSelectIndex = { idx ->
                            scope.launch { editPagerState.animateScrollToPage(idx) }
                        },
                        onMovePhoto = { from, to ->
                            if (from in imageSources.indices && to in imageSources.indices && from != to) {
                                val moved = imageSources.removeAt(from)
                                imageSources.add(to, moved)
                                scope.launch { editPagerState.animateScrollToPage(to) }
                            }
                        },
                    )
                }
                Spacer(modifier = Modifier.height(18.dp))
            }

            // Places chips
            if (places.isNotEmpty() || isEditing) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = 14.dp),
                ) {
                    places.forEach { place ->
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(DetailBlue.copy(alpha = 0.16f))
                                .clickable(enabled = !isEditing) {
                                    viewModel.focusOnMapPlace(place.latitude, place.longitude)
                                    onBack()
                                }
                                .padding(
                                    start = 12.dp,
                                    end = if (isEditing) 2.dp else 12.dp,
                                    top = if (isEditing) 0.dp else 7.dp,
                                    bottom = if (isEditing) 0.dp else 7.dp,
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.LocationOn,
                                contentDescription = null,
                                tint = DetailBlue,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = place.name,
                                color = DetailBlue,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            if (isEditing) {
                                IconButton(
                                    onClick = { places.removeAll { it.id == place.id } },
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = "Remove ${place.name}",
                                        tint = DetailBlue,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                        }
                    }
                    if (isEditing) {
                        Row(
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(DetailSurface)
                                .clickable { showPlacePicker = true }
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Add,
                                contentDescription = null,
                                tint = DetailGrey,
                                modifier = Modifier.size(15.dp),
                            )
                            Text("Place", color = DetailGrey, fontSize = 13.sp)
                        }
                    }
                }
            }

            if (isEditing) {
                // Borderless Title
                BasicTextField(
                    value = title,
                    onValueChange = { title = it },
                    singleLine = true,
                    textStyle = TextStyle(
                        color = DetailWhite,
                        fontSize = 23.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 30.sp,
                    ),
                    cursorBrush = SolidColor(DetailBlue),
                    decorationBox = { inner ->
                        Box(modifier = Modifier.fillMaxWidth()) {
                            if (title.isEmpty()) {
                                Text(
                                    text = "Title (Optional)",
                                    color = DetailGrey.copy(alpha = 0.65f),
                                    fontSize = 23.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            inner()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("diary_detail_title_input"),
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Borderless Body
                BasicTextField(
                    value = text,
                    onValueChange = { text = it },
                    textStyle = TextStyle(
                        color = DetailWhite,
                        fontSize = 16.5.sp,
                        lineHeight = 25.sp,
                    ),
                    cursorBrush = SolidColor(DetailBlue),
                    decorationBox = { inner ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 180.dp),
                        ) {
                            if (text.isEmpty()) {
                                Text(
                                    text = "Write about your day...",
                                    color = DetailGrey.copy(alpha = 0.6f),
                                    fontSize = 16.5.sp,
                                )
                            }
                            inner()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("diary_detail_body_input"),
                )

                Spacer(modifier = Modifier.height(24.dp))

                if (summarySection.isNotBlank() || includeSummary) {
                    Text(
                        text = "Day Summary",
                        color = DetailGrey,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(DetailSurface)
                            .padding(14.dp),
                    ) {
                        BasicTextField(
                            value = summarySection,
                            onValueChange = { summarySection = it },
                            textStyle = TextStyle(color = DetailWhite, fontSize = 14.sp, lineHeight = 21.sp),
                            cursorBrush = SolidColor(DetailBlue),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Spacer(modifier = Modifier.height(20.dp))
                }

                if (qaItems.isNotEmpty()) {
                    Text(
                        text = "Questions",
                        color = DetailGrey,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                    qaItems.forEachIndexed { idx, qa ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 14.dp),
                        ) {
                            Text(
                                text = qa.question,
                                color = DetailWhite,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(DetailSurface)
                                    .padding(12.dp),
                            ) {
                                BasicTextField(
                                    value = qa.answer,
                                    onValueChange = { qaItems[idx] = qa.copy(answer = it) },
                                    textStyle = TextStyle(color = DetailWhite, fontSize = 14.5.sp, lineHeight = 21.sp),
                                    cursorBrush = SolidColor(DetailBlue),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            } else {
                // Read Mode
                if (title.isNotBlank()) {
                    Text(
                        text = title,
                        color = DetailWhite,
                        fontSize = 25.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 32.sp,
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                }

                val displayBody = text
                    .ifBlank { qaItems.firstOrNull { it.answer.isNotBlank() }?.answer.orEmpty() }
                    .ifBlank { if (includeSummary) summarySection else "" }

                Text(
                    text = displayBody,
                    color = DetailWhite.copy(alpha = 0.92f),
                    fontSize = 16.5.sp,
                    lineHeight = 26.sp,
                )

                if (summarySection.isNotBlank()) {
                    Spacer(modifier = Modifier.height(26.dp))
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = DetailSurface,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Checklist,
                                    contentDescription = null,
                                    tint = DetailBlue,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "Day Summary",
                                    color = DetailGrey,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                            Text(
                                text = summarySection,
                                color = DetailWhite.copy(alpha = 0.86f),
                                fontSize = 14.sp,
                                lineHeight = 21.sp,
                            )
                        }
                    }
                }

                val answeredQa = qaItems.filter { it.answer.isNotBlank() }
                if (answeredQa.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(18.dp))
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = DetailSurface,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.QuestionAnswer,
                                    contentDescription = null,
                                    tint = DetailBlue,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "Questions",
                                    color = DetailGrey,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                            answeredQa.forEach { item ->
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        text = item.question,
                                        color = DetailGrey,
                                        fontSize = 13.sp,
                                    )
                                    Text(
                                        text = item.answer,
                                        color = DetailWhite.copy(alpha = 0.9f),
                                        fontSize = 14.5.sp,
                                        lineHeight = 21.sp,
                                    )
                                }
                            }
                        }
                    }
                }

                if (dayUsage.items.isNotEmpty() && dayUsage.totalMillis > 0L) {
                    Spacer(modifier = Modifier.height(18.dp))
                    DiaryDayUsageChartCard(usage = dayUsage)
                }

                if (driveSyncPending || driveSyncedAt > 0L) {
                    Spacer(modifier = Modifier.height(22.dp))
                    Text(
                        text = if (driveSyncPending) "Queued for Drive sync" else "Synced to Drive",
                        color = DetailGrey,
                        fontSize = 12.5.sp,
                    )
                }
            }

            Spacer(modifier = Modifier.height(40.dp))
        }
    }

    if (showPlacePicker) {
        PlacePickerDialog(
            title = "Add Place",
            confirmLabel = "Add",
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
            containerColor = DetailSurfaceElevated,
            title = {
                Text(
                    text = stringResource(R.string.delete_entry_title),
                    color = DetailWhite,
                    fontWeight = FontWeight.SemiBold,
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.delete_entry_confirm),
                    color = DetailGrey,
                )
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(R.string.action_cancel), color = DetailGrey)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        viewModel.deleteEntry(folderPath, onBack)
                    },
                ) {
                    Text(stringResource(R.string.action_delete), color = Color(0xFFFF453A))
                }
            },
        )
    }

    val activePhotoIdx = previewPhotoIndex
    if (activePhotoIdx != null && imageSources.isNotEmpty()) {
        DiaryPhotoViewerDialog(
            imageSources = imageSources.toList(),
            initialIndex = activePhotoIdx.coerceIn(0, imageSources.lastIndex),
            onDismiss = { previewPhotoIndex = null },
        )
    }
}

@Composable
private fun DiaryPhotoViewerDialog(
    imageSources: List<String>,
    initialIndex: Int,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val pagerState = rememberPagerState(
            initialPage = initialIndex,
            pageCount = { imageSources.size },
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                val src = imageSources[page]
                val model: Any = if (src.startsWith("/")) File(src) else src
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    AsyncImage(
                        model = model,
                        contentDescription = "Full journal photo ${page + 1}",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("diary_photo_viewer_image"),
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (imageSources.size > 1) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0x99000000))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = "${pagerState.currentPage + 1} / ${imageSources.size}",
                            color = DetailWhite,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.width(48.dp))
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color(0x99000000))
                        .testTag("diary_photo_viewer_close"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Close photo viewer",
                        tint = DetailWhite,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun DiaryDayUsageChartCard(
    usage: DayUsageChartData,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = DetailSurface,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("diary_detail_usage_chart"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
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
                        imageVector = Icons.Outlined.PieChart,
                        contentDescription = null,
                        tint = DetailBlue,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = if (usage.deviceLabel.isNotBlank()) "App Usage • ${usage.deviceLabel}" else "App Usage",
                        color = DetailGrey,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = AppUsageStatsHelper.formatDurationShort(usage.totalMillis),
                    color = DetailWhite,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Donut pie chart
                Box(
                    modifier = Modifier.size(128.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val strokePx = (size.minDimension * 0.17f).coerceIn(14.dp.toPx(), 24.dp.toPx())
                        val inset = strokePx / 2f + 2.dp.toPx()
                        val arcSize = Size(
                            width = (size.width - inset * 2f).coerceAtLeast(1f),
                            height = (size.height - inset * 2f).coerceAtLeast(1f),
                        )
                        val topLeft = Offset(inset, inset)
                        val slices = usage.topSlices
                        val total = usage.totalMillis

                        if (slices.isEmpty() || total <= 0L) {
                            drawArc(
                                color = DetailSurfaceElevated,
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = strokePx),
                            )
                        } else {
                            val gapDegrees = if (slices.size > 1) 2.5f else 0f
                            var startAngle = -90f
                            slices.forEachIndexed { idx, slice ->
                                val rawSweep = (slice.durationMillis.toFloat() / total.toFloat()) * 360f
                                val sweep = if (idx == slices.lastIndex) {
                                    (270f - startAngle - gapDegrees).coerceAtLeast(2f)
                                } else {
                                    (rawSweep - gapDegrees).coerceAtLeast(2f)
                                }
                                drawArc(
                                    color = Color(slice.colorInt),
                                    startAngle = startAngle,
                                    sweepAngle = sweep,
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = Stroke(width = strokePx, cap = StrokeCap.Butt),
                                )
                                startAngle += rawSweep
                            }
                        }
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 14.dp),
                    ) {
                        Text(
                            text = "TOTAL",
                            color = DetailGrey,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                        )
                        Text(
                            text = AppUsageStatsHelper.formatDurationShort(usage.totalMillis),
                            color = DetailWhite,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                }

                // Slice legend
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    usage.topSlices.forEach { slice ->
                        val isSub15m = slice.packageName == AppUsageStatsHelper.COMPACT_UNDER_15M_PACKAGE
                        val label = if (isSub15m) "Apps (< 15m)" else slice.appName
                        val pct = if (usage.totalMillis > 0L) {
                            ((slice.durationMillis.toFloat() / usage.totalMillis.toFloat()) * 100f).roundToInt()
                        } else {
                            0
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(Color(slice.colorInt)),
                            )
                            Text(
                                text = label,
                                color = DetailWhite.copy(alpha = 0.9f),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = AppUsageStatsHelper.formatDurationShort(slice.durationMillis),
                                color = DetailBlue,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "$pct%",
                                color = DetailGrey,
                                fontSize = 10.5.sp,
                            )
                        }
                    }
                }
            }
        }
    }
}

