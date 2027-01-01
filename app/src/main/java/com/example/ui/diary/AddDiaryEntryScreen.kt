package com.example.ui.diary

import android.app.Activity
import android.app.DatePickerDialog
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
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
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.QuestionAnswer
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.RemainderrApplication
import com.example.data.local.DiaryEntryModel
import com.example.data.local.DiaryPlace
import com.example.data.local.DiaryQaItem
import com.example.data.local.SecureConfigStore
import com.example.data.local.StagedDiaryImage
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val PureBlack = Color(0xFF000000)
private val SurfaceDark = Color(0xFF141416)
private val SurfaceElevated = Color(0xFF1E1E22)
private val TextPrimary = Color(0xFFFFFFFF)
private val TextSecondary = Color(0xFF8E8E93)
private val AccentBlue = Color(0xFF2F80ED)

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AddDiaryEntryScreen(
    viewModel: DiaryViewModel,
    onBack: () -> Unit,
    onSaved: (DiaryEntryModel) -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val composer = state.composer
    val scope = rememberCoroutineScope()

    var showPhotoPickerSheet by remember { mutableStateOf(false) }
    var showSummaryPopup by remember { mutableStateOf(false) }
    var showLocationPopup by remember { mutableStateOf(false) }
    var showQuestionsPopup by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.resetComposer()
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importPickedImages(uris)
        }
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

    val selectedImages = remember(composer.stagedImages) {
        composer.stagedImages.filter { it.selected }
    }
    val hasAnsweredQa = remember(composer.qaItems) {
        composer.qaItems.any { it.answer.isNotBlank() }
    }
    val dateHeaderLabel = remember(composer.selectedDate) {
        composer.selectedDate.format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US))
    }

    val canSave = !isSaving && (
        composer.title.isNotBlank() ||
            composer.rawNotes.isNotBlank() ||
            selectedImages.isNotEmpty() ||
            composer.includeSummary ||
            hasAnsweredQa ||
            composer.places.isNotEmpty()
        )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PureBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        // 1. Minimalist Header: back arrow, date (tap to change), blue "Save"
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
                    .testTag("diary_composer_back_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "Back",
                    tint = TextPrimary,
                    modifier = Modifier.size(22.dp),
                )
            }

            Box(
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = openDatePicker)
                    .padding(horizontal = 14.dp)
                    .testTag("diary_composer_date_button"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = dateHeaderLabel,
                    color = TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            TextButton(
                onClick = {
                    if (!canSave) return@TextButton
                    isSaving = true
                    viewModel.saveComposerEntry(activity = activity) { saved ->
                        onSaved(saved)
                    }
                },
                enabled = canSave,
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .testTag("diary_composer_save_button"),
            ) {
                Text(
                    text = "Save",
                    color = if (canSave) AccentBlue else TextSecondary.copy(alpha = 0.5f),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp),
        ) {
            Spacer(modifier = Modifier.height(10.dp))

            // 2. Large rounded photo area / swipeable carousel
            val composerPagerState = rememberPagerState(pageCount = { selectedImages.size })
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(236.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(SurfaceDark)
                    .testTag("diary_composer_photo_area"),
            ) {
                if (selectedImages.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable { showPhotoPickerSheet = true },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CameraAlt,
                            contentDescription = "Add Photos",
                            tint = TextSecondary,
                            modifier = Modifier.size(34.dp),
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Add Photos",
                            color = TextSecondary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                } else {
                    HorizontalPager(
                        state = composerPagerState,
                        modifier = Modifier.fillMaxSize(),
                    ) { page ->
                        val image = selectedImages[page]
                        Box(modifier = Modifier.fillMaxSize()) {
                            AsyncImage(
                                model = File(image.localFilePath),
                                contentDescription = "Selected photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp)
                                    .size(48.dp)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                    ) {
                                        viewModel.deselectStagedImage(image.id)
                                    }
                                    .testTag("remove_selected_photo_$page"),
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
                                        tint = TextPrimary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }

                    // Top-left order / Set #1 badge
                    DiaryPhotoOrderBadgeOverlay(
                        currentIndex = composerPagerState.currentPage,
                        totalCount = selectedImages.size,
                        onMakeCover = {
                            val from = composerPagerState.currentPage.coerceIn(0, selectedImages.lastIndex)
                            if (from > 0) {
                                viewModel.moveSelectedStagedImage(from, 0)
                                scope.launch { composerPagerState.animateScrollToPage(0) }
                            }
                        },
                        modifier = Modifier.align(Alignment.TopStart),
                    )

                    // Bottom add button
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(4.dp)
                            .size(48.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                showPhotoPickerSheet = true
                            }
                            .testTag("add_more_photos_button"),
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
                                tint = TextPrimary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    // Minimal page indicator dots
                    if (selectedImages.size > 1) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            repeat(selectedImages.size) { index ->
                                val isCurrent = index == composerPagerState.currentPage
                                Box(
                                    modifier = Modifier
                                        .size(if (isCurrent) 7.dp else 5.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isCurrent) TextPrimary else TextPrimary.copy(alpha = 0.45f),
                                        ),
                                )
                            }
                        }
                    }
                }
            }

            if (selectedImages.size > 1) {
                Spacer(modifier = Modifier.height(8.dp))
                DiaryPhotoReorderStrip(
                    imageModels = remember(selectedImages) { selectedImages.map { File(it.localFilePath) } },
                    currentIndex = composerPagerState.currentPage,
                    onSelectIndex = { idx ->
                        scope.launch { composerPagerState.animateScrollToPage(idx) }
                    },
                    onMovePhoto = { from, to ->
                        viewModel.moveSelectedStagedImage(from, to)
                        scope.launch { composerPagerState.animateScrollToPage(to) }
                    },
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 3. Left-aligned row of three small line icons: Day Summary, Location, Questions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Start,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Day Summary: tap to include/remove, long-press to inspect/edit/refresh
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .combinedClickable(
                            onClick = { viewModel.toggleIncludeSummary() },
                            onLongClick = { showSummaryPopup = true },
                        )
                        .testTag("composer_icon_day_summary"),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Checklist,
                        contentDescription = if (composer.includeSummary) "Day summary included" else "Include day summary",
                        tint = if (composer.includeSummary) AccentBlue else TextSecondary,
                        modifier = Modifier.size(22.dp),
                    )
                }

                // Location: tap opens multi-place popup
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable { showLocationPopup = true }
                        .testTag("composer_icon_location"),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.LocationOn,
                        contentDescription = if (composer.places.isNotEmpty()) "${composer.places.size} places included" else "Add location",
                        tint = if (composer.places.isNotEmpty()) AccentBlue else TextSecondary,
                        modifier = Modifier.size(22.dp),
                    )
                }

                // Questions: tap opens single-question Q&A popup
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable { showQuestionsPopup = true }
                        .testTag("composer_icon_questions"),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.QuestionAnswer,
                        contentDescription = if (hasAnsweredQa) "Questions answered" else "Answer daily questions",
                        tint = if (hasAnsweredQa) AccentBlue else TextSecondary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 4. "Title (Optional)" borderless text field
            BasicTextField(
                value = composer.title,
                onValueChange = { viewModel.updateComposerTitle(it) },
                textStyle = TextStyle(
                    color = TextPrimary,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 30.sp,
                ),
                singleLine = true,
                cursorBrush = SolidColor(AccentBlue),
                decorationBox = { innerTextField ->
                    Box(modifier = Modifier.fillMaxWidth()) {
                        if (composer.title.isEmpty()) {
                            Text(
                                text = "Title (Optional)",
                                color = TextSecondary.copy(alpha = 0.65f),
                                fontSize = 23.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        innerTextField()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("diary_composer_title_input"),
            )

            Spacer(modifier = Modifier.height(16.dp))

            // 5. "Write about your day..." borderless text field filling remaining space
            BasicTextField(
                value = composer.rawNotes,
                onValueChange = { viewModel.updateComposerRawNotes(it) },
                textStyle = TextStyle(
                    color = TextPrimary,
                    fontSize = 16.5.sp,
                    fontWeight = FontWeight.Normal,
                    lineHeight = 25.sp,
                ),
                cursorBrush = SolidColor(AccentBlue),
                decorationBox = { innerTextField ->
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.TopStart,
                    ) {
                        if (composer.rawNotes.isEmpty()) {
                            Text(
                                text = "Write about your day...",
                                color = TextSecondary.copy(alpha = 0.6f),
                                fontSize = 16.5.sp,
                                lineHeight = 25.sp,
                            )
                        }
                        innerTextField()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(bottom = 16.dp)
                    .testTag("diary_composer_notes_input"),
            )
        }
    }

    // Selected-Date Photo Picker Bottom Sheet
    if (showPhotoPickerSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = {
                viewModel.clearPhotoSkipNotice()
                showPhotoPickerSheet = false
            },
            sheetState = sheetState,
            containerColor = SurfaceDark,
            dragHandle = null,
        ) {
            SelectedDatePhotoPickerSheet(
                selectedDate = composer.selectedDate,
                images = composer.stagedImages,
                isProcessing = composer.isProcessingImages,
                onToggleSelect = { viewModel.toggleStagedImageSelection(it) },
                onPickFromGallery = {
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                    )
                },
                onDone = {
                    viewModel.clearPhotoSkipNotice()
                    showPhotoPickerSheet = false
                },
            )
        }
    }

    // Day Summary Popup (long-press)
    if (showSummaryPopup) {
        DaySummaryPopupDialog(
            composer = composer,
            onRefresh = { viewModel.importDaySummaryForComposer(composer.selectedDate) },
            onUpdateSummaryText = { viewModel.updateComposerSummarySection(it) },
            onToggleInclude = { viewModel.toggleIncludeSummary() },
            onDismiss = { showSummaryPopup = false },
        )
    }

    // Multi-Place Location Popup
    if (showLocationPopup) {
        MultiPlaceLocationDialog(
            selectedPlaces = composer.places,
            onAddPlace = { viewModel.addComposerPlace(it) },
            onRemovePlace = { viewModel.removeComposerPlace(it) },
            onDismiss = { showLocationPopup = false },
        )
    }

    // One-at-a-time Questions Popup
    if (showQuestionsPopup) {
        QuestionsPopupDialog(
            qaItems = composer.qaItems,
            activeIndex = composer.activeQaIndex,
            onSetIndex = { viewModel.setActiveQaIndex(it) },
            onUpdateAnswer = { idx, ans -> viewModel.updateQaAnswer(idx, ans) },
            onDismiss = { showQuestionsPopup = false },
        )
    }
}

@Composable
private fun SelectedDatePhotoPickerSheet(
    selectedDate: LocalDate,
    images: List<StagedDiaryImage>,
    isProcessing: Boolean,
    onToggleSelect: (String) -> Unit,
    onPickFromGallery: () -> Unit,
    onDone: () -> Unit,
) {
    val shortDate = remember(selectedDate) {
        selectedDate.format(DateTimeFormatter.ofPattern("MMM d", Locale.US))
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 18.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Photos",
                color = TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onPickFromGallery,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("sheet_choose_gallery_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PhotoLibrary,
                        contentDescription = "Choose photos from gallery",
                        tint = TextPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }
                TextButton(
                    onClick = onDone,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("sheet_photos_done_button"),
                ) {
                    Text(
                        text = "Done",
                        color = AccentBlue,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (isProcessing) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    color = AccentBlue,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(26.dp),
                )
            }
        } else if (images.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.CameraAlt,
                    contentDescription = null,
                    tint = TextSecondary,
                    modifier = Modifier.size(30.dp),
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "No photos from $shortDate",
                    color = TextSecondary,
                    fontSize = 14.sp,
                )
                Spacer(modifier = Modifier.height(12.dp))
                TextButton(
                    onClick = onPickFromGallery,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                ) {
                    Text(
                        text = "Choose Photos",
                        color = AccentBlue,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
            ) {
                items(images, key = { it.id }) { img ->
                    Box(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onToggleSelect(img.id) }
                            .testTag("day_photo_tile_${img.id}"),
                    ) {
                        AsyncImage(
                            model = File(img.localFilePath),
                            contentDescription = "Photo from $shortDate",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp)
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(
                                    if (img.selected) AccentBlue else Color(0x88000000),
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (img.selected) {
                                Icon(
                                    imageVector = Icons.Outlined.Check,
                                    contentDescription = "Selected",
                                    tint = TextPrimary,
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DaySummaryPopupDialog(
    composer: DiaryComposerState,
    onRefresh: () -> Unit,
    onUpdateSummaryText: (String) -> Unit,
    onToggleInclude: () -> Unit,
    onDismiss: () -> Unit,
) {
    var editing by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = SurfaceDark,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .heightIn(max = 560.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Day Summary",
                        color = TextPrimary,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { editing = !editing },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("summary_popup_edit_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = "Edit summary",
                                tint = if (editing) AccentBlue else TextSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        IconButton(
                            onClick = onRefresh,
                            enabled = !composer.isImportingSummary,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("summary_popup_refresh_button"),
                        ) {
                            if (composer.isImportingSummary) {
                                CircularProgressIndicator(
                                    color = AccentBlue,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp),
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.Refresh,
                                    contentDescription = "Refresh summary",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }

                // Minimal stats row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    SummaryMetric(value = "${composer.completedTasksCount}", label = "Tasks")
                    SummaryMetric(value = "${composer.gitHubCommitsCount}", label = "Commits")
                    SummaryMetric(value = "${composer.gitHubRepoCount}", label = "Repos")
                }

                if (editing) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(SurfaceElevated)
                            .padding(14.dp),
                    ) {
                        BasicTextField(
                            value = composer.summarySection,
                            onValueChange = onUpdateSummaryText,
                            textStyle = TextStyle(
                                color = TextPrimary,
                                fontSize = 14.5.sp,
                                lineHeight = 22.sp,
                            ),
                            cursorBrush = SolidColor(AccentBlue),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 120.dp)
                                .testTag("summary_popup_editor_input"),
                        )
                    }
                } else {
                    if (composer.completedTaskTitles.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Completed",
                                color = TextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            composer.completedTaskTitles.take(10).forEach { title ->
                                Text(
                                    text = title,
                                    color = TextPrimary,
                                    fontSize = 14.5.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    if (composer.gitHubRepoNames.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Repositories",
                                color = TextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                composer.gitHubRepoNames.forEach { repo ->
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(SurfaceElevated)
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                    ) {
                                        Text(
                                            text = repo,
                                            color = TextPrimary,
                                            fontSize = 13.sp,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (composer.completedTaskTitles.isEmpty() && composer.gitHubRepoNames.isEmpty() && composer.summarySection.isNotBlank()) {
                        Text(
                            text = composer.summarySection,
                            color = TextSecondary,
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = onToggleInclude,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    ) {
                        Text(
                            text = if (composer.includeSummary) "Remove" else "Include",
                            color = if (composer.includeSummary) TextSecondary else AccentBlue,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    ) {
                        Text(
                            text = "Done",
                            color = AccentBlue,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryMetric(value: String, label: String) {
    Column {
        Text(
            text = value,
            color = TextPrimary,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = label,
            color = TextSecondary,
            fontSize = 12.sp,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MultiPlaceLocationDialog(
    selectedPlaces: List<DiaryPlace>,
    onAddPlace: (DiaryPlace) -> Unit,
    onRemovePlace: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val secureConfigStore = remember(context) {
        (context.applicationContext as? RemainderrApplication)?.container?.secureConfigStore
    }
    var searchQuery by remember { mutableStateOf("") }
    var isSearching by remember { mutableStateOf(false) }
    var searchStatusNote by remember { mutableStateOf<String?>(null) }
    var searchError by remember { mutableStateOf<String?>(null) }
    var searchResults by remember { mutableStateOf<List<GeocodedPlace>>(emptyList()) }
    var pinFocus by remember { mutableStateOf<Pair<Double, Double>?>(null) }

    val markers = remember(selectedPlaces) {
        selectedPlaces.map { p ->
            TravelMapMarker(
                id = p.id,
                title = p.name,
                subtitle = p.subtitle,
                latitude = p.latitude,
                longitude = p.longitude,
                kind = TravelMarkerKind.VISITED,
            )
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = SurfaceDark,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .heightIn(max = 640.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Location",
                        color = TextPrimary,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("location_popup_done_button"),
                    ) {
                        Text(
                            text = "Done",
                            color = AccentBlue,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                // Search bar (borderless dark surface)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(SurfaceElevated)
                        .padding(start = 14.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        textStyle = TextStyle(color = TextPrimary, fontSize = 15.sp),
                        cursorBrush = SolidColor(AccentBlue),
                        decorationBox = { inner ->
                            Box(modifier = Modifier.fillMaxWidth()) {
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        text = "Search place...",
                                        color = TextSecondary,
                                        fontSize = 15.sp,
                                    )
                                }
                                inner()
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("location_popup_search_input"),
                    )
                    IconButton(
                        onClick = {
                            if (searchQuery.trim().length < 2) return@IconButton
                            scope.launch {
                                isSearching = true
                                searchStatusNote = null
                                searchError = null
                                searchResults = emptyList()
                                val apiKey = secureConfigStore?.getGeminiApiKey().orEmpty()
                                val modelId = secureConfigStore?.getGeminiModelId()
                                    ?: SecureConfigStore.DEFAULT_GEMINI_MODEL_ID
                                val outcome = PlaceGeocoder.searchPlacesWithGeminiFallback(
                                    query = searchQuery,
                                    geminiApiKey = apiKey,
                                    geminiModelId = modelId,
                                    onFallbackToGemini = {
                                        searchStatusNote = "Not found on OpenStreetMap. Searching with Gemini..."
                                    },
                                )
                                if (outcome.places.isNotEmpty()) {
                                    if (outcome.usedGemini && outcome.places.size == 1) {
                                        val match = outcome.places.first()
                                        onAddPlace(
                                            DiaryPlace(
                                                name = match.name,
                                                subtitle = match.subtitle,
                                                latitude = match.latitude,
                                                longitude = match.longitude,
                                            ),
                                        )
                                        pinFocus = match.latitude to match.longitude
                                        searchResults = emptyList()
                                        searchQuery = ""
                                        searchStatusNote = "Pinned via Gemini: ${match.name}"
                                    } else {
                                        searchResults = outcome.places
                                        searchStatusNote = if (outcome.usedGemini) {
                                            "Found via Gemini — tap a result to pin it."
                                        } else {
                                            null
                                        }
                                    }
                                } else {
                                    searchStatusNote = null
                                    searchError = outcome.errorMessage
                                        ?: "No places found. Try tapping the map directly."
                                }
                                isSearching = false
                            }
                        },
                        enabled = !isSearching,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("location_popup_search_button"),
                    ) {
                        if (isSearching) {
                            CircularProgressIndicator(
                                color = AccentBlue,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.Search,
                                contentDescription = "Search place",
                                tint = TextPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }

                searchStatusNote?.let { note ->
                    Text(
                        text = note,
                        color = AccentBlue,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }

                searchError?.let { err ->
                    Text(
                        text = err,
                        color = TextSecondary,
                        fontSize = 12.sp,
                    )
                }

                if (selectedPlaces.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        selectedPlaces.forEach { place ->
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(AccentBlue.copy(alpha = 0.18f))
                                    .padding(start = 12.dp, end = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = place.name,
                                    color = AccentBlue,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                IconButton(
                                    onClick = { onRemovePlace(place.id) },
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = "Remove ${place.name}",
                                        tint = AccentBlue,
                                        modifier = Modifier.size(15.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                if (searchResults.isNotEmpty()) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 170.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(SurfaceElevated),
                    ) {
                        items(searchResults) { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clickable {
                                        onAddPlace(
                                            DiaryPlace(
                                                name = item.name,
                                                subtitle = item.subtitle,
                                                latitude = item.latitude,
                                                longitude = item.longitude,
                                            ),
                                        )
                                        pinFocus = item.latitude to item.longitude
                                        searchResults = emptyList()
                                        searchQuery = ""
                                    }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.LocationOn,
                                    contentDescription = null,
                                    tint = AccentBlue,
                                    modifier = Modifier.size(18.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = item.name,
                                            color = TextPrimary,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        if (item.source == GeocodedPlace.SOURCE_GEMINI) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = AccentBlue.copy(alpha = 0.18f),
                                            ) {
                                                Text(
                                                    text = "Gemini",
                                                    color = AccentBlue,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                                )
                                            }
                                        }
                                    }
                                    if (item.subtitle.isNotBlank()) {
                                        Text(
                                            text = item.subtitle,
                                            color = TextSecondary,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                        .clip(RoundedCornerShape(16.dp)),
                ) {
                    TravelMapCanvas(
                        markers = markers,
                        selectedMarkerId = selectedPlaces.lastOrNull()?.id,
                        focusTarget = pinFocus,
                        focusZoom = 6.0f,
                        initialLatitude = selectedPlaces.lastOrNull()?.latitude ?: 20.0,
                        initialLongitude = selectedPlaces.lastOrNull()?.longitude ?: 10.0,
                        initialZoom = if (selectedPlaces.isNotEmpty()) 5.0f else 1.8f,
                        showFitButton = false,
                        onMapTapLatLon = { lat, lon ->
                            scope.launch {
                                val resolved = PlaceGeocoder.reverseGeocode(lat, lon)
                                onAddPlace(
                                    DiaryPlace(
                                        name = resolved?.name?.ifBlank { "Pinned Place" } ?: "Pinned Place",
                                        subtitle = resolved?.subtitle.orEmpty(),
                                        latitude = lat,
                                        longitude = lon,
                                    ),
                                )
                                pinFocus = lat to lon
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

@Composable
private fun QuestionsPopupDialog(
    qaItems: List<DiaryQaItem>,
    activeIndex: Int,
    onSetIndex: (Int) -> Unit,
    onUpdateAnswer: (Int, String) -> Unit,
    onDismiss: () -> Unit,
) {
    if (qaItems.isEmpty()) return
    val safeIndex = activeIndex.coerceIn(0, qaItems.lastIndex)
    val current = qaItems[safeIndex]
    val isLast = safeIndex == qaItems.lastIndex

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = SurfaceDark,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${safeIndex + 1} / ${qaItems.size}",
                        color = TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("questions_popup_close_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Close questions",
                            tint = TextSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                Text(
                    text = current.question,
                    color = TextPrimary,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 26.sp,
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(SurfaceElevated)
                        .padding(14.dp),
                ) {
                    BasicTextField(
                        value = current.answer,
                        onValueChange = { onUpdateAnswer(safeIndex, it) },
                        textStyle = TextStyle(
                            color = TextPrimary,
                            fontSize = 15.5.sp,
                            lineHeight = 23.sp,
                        ),
                        cursorBrush = SolidColor(AccentBlue),
                        decorationBox = { inner ->
                            Box(modifier = Modifier.fillMaxWidth()) {
                                if (current.answer.isEmpty()) {
                                    Text(
                                        text = "Write your answer...",
                                        color = TextSecondary.copy(alpha = 0.65f),
                                        fontSize = 15.5.sp,
                                    )
                                }
                                inner()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 96.dp)
                            .testTag("questions_popup_answer_input"),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = { if (safeIndex > 0) onSetIndex(safeIndex - 1) },
                        enabled = safeIndex > 0,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("questions_popup_prev_button"),
                    ) {
                        Text(
                            text = "Previous",
                            color = if (safeIndex > 0) TextSecondary else TextSecondary.copy(alpha = 0.3f),
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(
                            onClick = {
                                if (isLast) onDismiss() else onSetIndex(safeIndex + 1)
                            },
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("questions_popup_skip_button"),
                        ) {
                            Text(
                                text = "Skip",
                                color = TextSecondary,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                        TextButton(
                            onClick = {
                                if (isLast) onDismiss() else onSetIndex(safeIndex + 1)
                            },
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("questions_popup_next_button"),
                        ) {
                            Text(
                                text = if (isLast) "Done" else "Next",
                                color = AccentBlue,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
    }
}
