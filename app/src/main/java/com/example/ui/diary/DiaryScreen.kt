package com.example.ui.diary

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import com.example.ui.theme.RemainderrTheme
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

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
    val isTravelMap = state.activeDiaryTab == DiaryTab.TRAVEL_MAP

    LaunchedEffect(Unit) {
        viewModel.loadEntries()
        viewModel.retryPendingWorkIfOnline(activity)
    }

    BackHandler(enabled = isTravelMap) {
        viewModel.setActiveDiaryTab(DiaryTab.JOURNAL)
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
            Text(
                text = if (isTravelMap) "Travel Map" else stringResource(R.string.journal_title),
                color = palette.title,
                fontSize = 28.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.5).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (isTravelMap) palette.accent else palette.card,
                    border = if (isTravelMap) null else BorderStroke(1.dp, palette.border),
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable {
                            viewModel.setActiveDiaryTab(
                                if (isTravelMap) DiaryTab.JOURNAL else DiaryTab.TRAVEL_MAP,
                            )
                        }
                        .testTag("diary_tab_travel_map"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Map,
                            contentDescription = if (isTravelMap) "Back to journal" else "Open travel map",
                            tint = if (isTravelMap) Color.White else palette.title,
                            modifier = Modifier.size(21.dp),
                        )
                    }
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

        if (isTravelMap) {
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
                            onDelete = { viewModel.deleteEntry(entry.folderPath) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DiaryEntryCard(
    entry: DiaryEntryModel,
    onClick: () -> Unit,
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (entry.driveSyncPending) {
                        Icon(
                            imageVector = Icons.Outlined.CloudQueue,
                            contentDescription = "Queued for Drive sync",
                            tint = palette.subtext,
                            modifier = Modifier
                                .padding(end = 2.dp)
                                .size(18.dp)
                                .testTag("diary_sync_pending_${entry.folderName}"),
                        )
                    } else if (entry.driveSyncedAt > 0L) {
                        Icon(
                            imageVector = Icons.Filled.CloudDone,
                            contentDescription = "Synced to Drive",
                            tint = palette.success,
                            modifier = Modifier
                                .padding(end = 2.dp)
                                .size(18.dp)
                                .testTag("diary_sync_done_${entry.folderName}"),
                        )
                    }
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
