package com.example.ui.diary

import android.app.Activity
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
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.QuestionAnswer
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.example.data.local.DiaryEntryModel
import com.example.data.local.DiaryPlace
import com.example.ui.theme.RemainderrTheme
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiaryScreen(
    viewModel: DiaryViewModel,
    onAddEntryClick: () -> Unit,
    onOpenEntry: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = RemainderrTheme.palette
    val activity = LocalContext.current as? Activity

    LaunchedEffect(Unit) {
        viewModel.loadEntries()
        viewModel.retryPendingWorkIfOnline(activity)
    }

    val totalPhotos = remember(state.entries) { state.entries.sumOf { it.imagePaths.size } }
    val syncedCount = remember(state.entries) {
        state.entries.count { it.driveSyncedAt > 0L && !it.driveSyncPending }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.diaryBackground)
            .statusBarsPadding(),
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.journal_title),
                    color = palette.title,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.5).sp,
                )
                Text(
                    text = if (state.activeDiaryTab == DiaryTab.TRAVEL_MAP) {
                        "Interactive map • visited & wishlist places"
                    } else {
                        "AI reflections • travel map • Drive backup"
                    },
                    color = palette.subtext,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(palette.accent)
                    .clickable(onClick = onAddEntryClick)
                    .testTag("add_diary_button"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = "New journal entry",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        // Status banner for Drive operations
        state.statusBanner?.let { banner ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (state.isStatusError) {
                    palette.delete.copy(alpha = 0.12f)
                } else {
                    palette.success.copy(alpha = 0.12f)
                },
                border = BorderStroke(
                    1.dp,
                    if (state.isStatusError) palette.delete.copy(alpha = 0.4f) else palette.success.copy(alpha = 0.4f),
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = banner,
                        color = if (state.isStatusError) palette.delete else palette.title,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = { viewModel.dismissStatusBanner() },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Dismiss status",
                            tint = palette.subtext,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }

        // Segmented Switcher: Journal | Travel Map
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = palette.card,
            border = BorderStroke(0.8.dp, palette.border),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                DiaryTabButton(
                    icon = Icons.AutoMirrored.Outlined.MenuBook,
                    label = "Journal (${state.entries.size})",
                    selected = state.activeDiaryTab == DiaryTab.JOURNAL,
                    testTag = "diary_tab_journal",
                    onClick = { viewModel.setActiveDiaryTab(DiaryTab.JOURNAL) },
                    modifier = Modifier.weight(1f),
                )
                DiaryTabButton(
                    icon = Icons.Filled.Map,
                    label = "Travel Map",
                    selected = state.activeDiaryTab == DiaryTab.TRAVEL_MAP,
                    testTag = "diary_tab_travel_map",
                    onClick = { viewModel.setActiveDiaryTab(DiaryTab.TRAVEL_MAP) },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        if (state.activeDiaryTab == DiaryTab.TRAVEL_MAP) {
            TravelMapSection(
                entries = state.entries,
                plannedPlaces = state.plannedPlaces,
                mapFilter = state.mapFilter,
                focusedTarget = state.focusedMapTarget,
                onFilterChange = { viewModel.setMapFilter(it) },
                onClearFocusTarget = { viewModel.clearFocusedMapTarget() },
                onOpenEntry = onOpenEntry,
                onWriteEntryAtPlace = { place ->
                    viewModel.prepareNewEntryWithPlace(place)
                    onAddEntryClick()
                },
                onAddPlannedPlace = { name, subtitle, lat, lon ->
                    viewModel.addPlannedPlace(name, subtitle, lat, lon)
                },
                onUpdatePlannedPlace = { viewModel.updatePlannedPlace(it) },
                onDeletePlannedPlace = { viewModel.deletePlannedPlace(it) },
                onAddScheduleItem = { placeId, text, day ->
                    viewModel.addPlannedScheduleItem(placeId, text, day)
                },
                onToggleScheduleItem = { placeId, itemId ->
                    viewModel.togglePlannedScheduleItem(placeId, itemId)
                },
                onDeleteScheduleItem = { placeId, itemId ->
                    viewModel.deletePlannedScheduleItem(placeId, itemId)
                },
                modifier = Modifier.weight(1f),
            )
        } else {
            if (state.entries.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DiaryStatPill(
                        label = "${state.entries.size} ${if (state.entries.size == 1) "entry" else "entries"}",
                        tint = palette.accent,
                        modifier = Modifier.weight(1f),
                    )
                    DiaryStatPill(
                        label = "$totalPhotos photos",
                        tint = palette.taskBlue,
                        modifier = Modifier.weight(1f),
                    )
                    DiaryStatPill(
                        label = "$syncedCount in Drive",
                        tint = palette.success,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            if (state.entries.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 32.dp, vertical = 60.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(palette.accent.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.MenuBook,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(34.dp),
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Start your daily journal",
                        color = palette.title,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Import your task & GitHub activity, answer daily Q&As, pin places you travelled, pick compressed photos, compile with Gemini, and save each day to Google Drive.",
                        color = palette.subtext,
                        fontSize = 13.5.sp,
                        lineHeight = 20.sp,
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = palette.accent,
                        modifier = Modifier
                            .height(48.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(onClick = onAddEntryClick)
                            .testTag("empty_diary_create_button"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "Write Today's Entry",
                                color = Color.White,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(state.entries, key = { it.folderName }) { entry ->
                        DiaryEntryCard(
                            entry = entry,
                            onClick = { onOpenEntry(entry.folderPath) },
                            onPlaceClick = { place ->
                                viewModel.focusOnMapPlace(place.latitude, place.longitude)
                            },
                            onRetryCompile = {
                                viewModel.retryCompileEntry(entry.folderPath, activity)
                            },
                            onDelete = { viewModel.deleteEntry(entry.folderPath) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DiaryTabButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = RemainderrTheme.palette
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) palette.accent else Color.Transparent,
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 10.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) Color.White else palette.subtext,
                modifier = Modifier.size(17.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                color = if (selected) Color.White else palette.subtext,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun DiaryStatPill(
    label: String,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    val palette = RemainderrTheme.palette
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = palette.card,
        border = BorderStroke(0.8.dp, palette.border),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(tint),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                color = palette.title,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DiaryEntryCard(
    entry: DiaryEntryModel,
    onClick: () -> Unit,
    onPlaceClick: (DiaryPlace) -> Unit,
    onRetryCompile: () -> Unit,
    onDelete: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    var menuExpanded by remember { mutableStateOf(false) }

    val formattedDate = remember(entry.dateIso) {
        runCatching {
            Instant.parse(entry.dateIso)
                .atZone(ZoneId.systemDefault())
                .toLocalDate()
                .format(DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.US))
        }.getOrDefault(entry.dayIso)
    }

    val answeredQaCount = remember(entry.qaItems) {
        entry.qaItems.count { it.answer.isNotBlank() }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("diary_card_${entry.folderName}"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = palette.card),
        border = BorderStroke(0.7.dp, palette.border),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column {
            DiaryImageGrid(imagePaths = entry.imagePaths)

            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                if (entry.title.isNotBlank()) {
                    Text(
                        text = entry.title,
                        color = palette.title,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                }

                val preview = entry.text
                    .ifBlank { entry.qaItems.firstOrNull { it.answer.isNotBlank() }?.answer.orEmpty() }
                    .ifBlank { if (entry.includeSummary) entry.summarySection else "" }
                if (preview.isNotBlank()) {
                    Text(
                        text = preview,
                        color = palette.subtext,
                        fontSize = 14.5.sp,
                        lineHeight = 20.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                val isCompiling = entry.compileStatus == DiaryEntryModel.COMPILE_COMPILING
                val isCompilePending = entry.compileStatus == DiaryEntryModel.COMPILE_PENDING
                val isCompileFailed = entry.compileStatus == DiaryEntryModel.COMPILE_FAILED

                if (isCompiling ||
                    isCompilePending ||
                    isCompileFailed ||
                    entry.compiledWithGemini ||
                    entry.summarySection.isNotBlank() ||
                    answeredQaCount > 0 ||
                    entry.places.isNotEmpty() ||
                    entry.driveSyncPending ||
                    entry.driveSyncedAt > 0L
                ) {
                    Spacer(modifier = Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (isCompiling) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(palette.accent.copy(alpha = 0.14f))
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(11.dp),
                                    strokeWidth = 1.6.dp,
                                    color = palette.accent,
                                )
                                Text(
                                    text = "Compiling...",
                                    color = palette.accent,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        } else if (isCompileFailed || isCompilePending) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(palette.subtext.copy(alpha = 0.14f))
                                    .clickable { onRetryCompile() }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Refresh,
                                    contentDescription = "Retry compiling entry",
                                    tint = palette.title,
                                    modifier = Modifier.size(12.dp),
                                )
                                Text(
                                    text = if (isCompileFailed) "Retry compile" else "Pending compile",
                                    color = palette.title,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                        entry.places.forEach { place ->
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(palette.accent.copy(alpha = 0.14f))
                                    .clickable { onPlaceClick(place) }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.LocationOn,
                                    contentDescription = "View ${place.name} on map",
                                    tint = palette.accent,
                                    modifier = Modifier.size(12.dp),
                                )
                                Text(
                                    text = place.name,
                                    color = palette.accent,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (entry.compiledWithGemini && !isCompiling) {
                            EntryFeatureBadge(
                                icon = Icons.Filled.AutoAwesome,
                                label = "Compiled",
                                tint = palette.accent,
                            )
                        }
                        if (entry.summarySection.isNotBlank()) {
                            EntryFeatureBadge(
                                icon = Icons.Filled.Checklist,
                                label = "Day Summary",
                                tint = palette.taskBlue,
                            )
                        }
                        if (answeredQaCount > 0) {
                            EntryFeatureBadge(
                                icon = Icons.Filled.QuestionAnswer,
                                label = "$answeredQaCount Q&A",
                                tint = palette.taskGreen,
                            )
                        }
                        if (entry.driveSyncPending) {
                            EntryFeatureBadge(
                                icon = Icons.Outlined.CloudQueue,
                                label = "Queued",
                                tint = palette.subtext,
                            )
                        } else if (entry.driveSyncedAt > 0L) {
                            EntryFeatureBadge(
                                icon = Icons.Filled.CloudDone,
                                label = "Synced",
                                tint = palette.success,
                            )
                        }
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = palette.border)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = formattedDate,
                    color = palette.subtext,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MoreHoriz,
                            contentDescription = "Entry options",
                            tint = palette.subtext,
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        containerColor = palette.card,
                    ) {
                        DropdownMenuItem(
                            text = { Text("Delete Entry", color = palette.delete, fontWeight = FontWeight.SemiBold) },
                            leadingIcon = {
                                Icon(Icons.Outlined.Delete, contentDescription = null, tint = palette.delete)
                            },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EntryFeatureBadge(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(tint.copy(alpha = 0.12f))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(12.dp),
        )
        Text(
            text = label,
            color = tint,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun DiaryImageGrid(imagePaths: List<String>) {
    if (imagePaths.isEmpty()) return
    val count = imagePaths.size

    when (count) {
        1 -> {
            AsyncImage(
                model = File(imagePaths[0]),
                contentDescription = "Journal photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp),
            )
        }
        2 -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                imagePaths.take(2).forEach { path ->
                    AsyncImage(
                        model = File(path),
                        contentDescription = "Journal photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(8.dp)),
                    )
                }
            }
        }
        3 -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                AsyncImage(
                    model = File(imagePaths[0]),
                    contentDescription = "Journal photo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(8.dp)),
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    AsyncImage(
                        model = File(imagePaths[1]),
                        contentDescription = "Journal photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp)),
                    )
                    AsyncImage(
                        model = File(imagePaths[2]),
                        contentDescription = "Journal photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp)),
                    )
                }
            }
        }
        4 -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    AsyncImage(
                        model = File(imagePaths[0]),
                        contentDescription = "Journal photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp)),
                    )
                    AsyncImage(
                        model = File(imagePaths[1]),
                        contentDescription = "Journal photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp)),
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    AsyncImage(
                        model = File(imagePaths[2]),
                        contentDescription = "Journal photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp)),
                    )
                    AsyncImage(
                        model = File(imagePaths[3]),
                        contentDescription = "Journal photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp)),
                    )
                }
            }
        }
        else -> {
            val extraCount = count - 4
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                AsyncImage(
                    model = File(imagePaths[0]),
                    contentDescription = "Journal photo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(8.dp)),
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        AsyncImage(
                            model = File(imagePaths[1]),
                            contentDescription = "Journal photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(8.dp)),
                        )
                        AsyncImage(
                            model = File(imagePaths[2]),
                            contentDescription = "Journal photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(8.dp)),
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        AsyncImage(
                            model = File(imagePaths[3]),
                            contentDescription = "Journal photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(8.dp)),
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            AsyncImage(
                                model = File(imagePaths[4]),
                                contentDescription = "Journal photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color(0x73000000)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "+$extraCount",
                                    color = Color.White,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
