package com.example.ui.diary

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EditLocationAlt
import androidx.compose.material.icons.filled.FlightTakeoff
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Create
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.DiaryEntryModel
import com.example.data.local.DiaryPlace
import com.example.data.local.PlannedPlace
import com.example.ui.theme.RemainderrTheme
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private data class VisitedPlaceCluster(
    val id: String,
    val primaryPlace: DiaryPlace,
    val entries: List<DiaryEntryModel>,
) {
    val allImagePaths: List<String> = entries.flatMap { it.imagePaths }.distinct()
}

private val COLOR_DREAM = Color(0xFFF59E0B)
private val COLOR_PLANNING = Color(0xFF6366F1)
private val COLOR_BOOKED = Color(0xFF10B981)

private fun plannedStatusColor(status: String): Color = when (status) {
    PlannedPlace.STATUS_BOOKED -> COLOR_BOOKED
    PlannedPlace.STATUS_PLANNING -> COLOR_PLANNING
    else -> COLOR_DREAM
}

private fun plannedStatusLabel(status: String): String = when (status) {
    PlannedPlace.STATUS_BOOKED -> "Booked"
    PlannedPlace.STATUS_PLANNING -> "Planning"
    else -> "Dream"
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TravelMapSection(
    entries: List<DiaryEntryModel>,
    plannedPlaces: List<PlannedPlace>,
    mapFilter: TravelMapFilter,
    focusedTarget: Pair<Double, Double>?,
    onFilterChange: (TravelMapFilter) -> Unit,
    onClearFocusTarget: () -> Unit,
    onOpenEntry: (String) -> Unit,
    onWriteEntryAtPlace: (DiaryPlace) -> Unit,
    onAddPlannedPlace: (name: String, subtitle: String, lat: Double, lon: Double) -> Unit,
    onUpdatePlannedPlace: (PlannedPlace) -> Unit,
    onDeletePlannedPlace: (String) -> Unit,
    onAddScheduleItem: (placeId: String, text: String, dateOrDay: String) -> Unit,
    onToggleScheduleItem: (placeId: String, itemId: String) -> Unit,
    onDeleteScheduleItem: (placeId: String, itemId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = RemainderrTheme.palette

    // Cluster nearby visited diary places (within ~0.04° ≈ 4km or matching name)
    val visitedClusters = remember(entries) {
        val groups = mutableListOf<MutableList<Pair<DiaryPlace, DiaryEntryModel>>>()
        entries.forEach { entry ->
            entry.places.forEach { place ->
                val match = groups.firstOrNull { g ->
                    val ref = g.first().first
                    ref.name.equals(place.name, ignoreCase = true) ||
                        (abs(ref.latitude - place.latitude) < 0.04 && abs(ref.longitude - place.longitude) < 0.04)
                }
                if (match != null) {
                    match.add(place to entry)
                } else {
                    groups.add(mutableListOf(place to entry))
                }
            }
        }
        groups.mapIndexed { idx, list ->
            val uniqueEntries = list.map { it.second }.distinctBy { it.folderPath }
                .sortedByDescending { it.dayIso }
            val primary = list.first().first
            VisitedPlaceCluster(
                id = "visited_${primary.id}_$idx",
                primaryPlace = primary,
                entries = uniqueEntries,
            )
        }
    }

    val totalPhotosAtPlaces = remember(visitedClusters) {
        visitedClusters.flatMap { it.allImagePaths }.distinct().size
    }

    val markers = remember(visitedClusters, plannedPlaces, mapFilter) {
        buildList {
            if (mapFilter == TravelMapFilter.ALL || mapFilter == TravelMapFilter.VISITED) {
                visitedClusters.forEach { cluster ->
                    add(
                        TravelMapMarker(
                            id = cluster.id,
                            title = cluster.primaryPlace.name,
                            subtitle = cluster.primaryPlace.subtitle,
                            latitude = cluster.primaryPlace.latitude,
                            longitude = cluster.primaryPlace.longitude,
                            kind = TravelMarkerKind.VISITED,
                            badgeCount = cluster.entries.size,
                            thumbnailPath = cluster.allImagePaths.firstOrNull(),
                        ),
                    )
                }
            }
            if (mapFilter == TravelMapFilter.ALL || mapFilter == TravelMapFilter.TO_GO) {
                plannedPlaces.forEach { planned ->
                    val kind = when (planned.status) {
                        PlannedPlace.STATUS_BOOKED -> TravelMarkerKind.TO_GO_BOOKED
                        PlannedPlace.STATUS_PLANNING -> TravelMarkerKind.TO_GO_PLANNING
                        else -> TravelMarkerKind.TO_GO_DREAM
                    }
                    add(
                        TravelMapMarker(
                            id = "planned_${planned.id}",
                            title = planned.name,
                            subtitle = planned.subtitle,
                            latitude = planned.latitude,
                            longitude = planned.longitude,
                            kind = kind,
                        ),
                    )
                }
            }
        }
    }

    var selectedMarkerId by remember { mutableStateOf<String?>(null) }
    var activeVisitedCluster by remember { mutableStateOf<VisitedPlaceCluster?>(null) }
    var activePlannedPlaceId by remember { mutableStateOf<String?>(null) }
    val activePlannedPlace = remember(activePlannedPlaceId, plannedPlaces) {
        activePlannedPlaceId?.let { id -> plannedPlaces.firstOrNull { it.id == id } }
    }

    var showAddPlannedPicker by remember { mutableStateOf(false) }
    var addPickerSeedCoords by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var addPickerSeedName by remember { mutableStateOf("") }
    var addPickerSeedSubtitle by remember { mutableStateOf("") }
    var editingLocationForPlanned by remember { mutableStateOf<PlannedPlace?>(null) }

    var internalFocusTarget by remember { mutableStateOf<Pair<Double, Double>?>(null) }

    LaunchedEffect(focusedTarget) {
        if (focusedTarget != null) {
            internalFocusTarget = focusedTarget
            val matchedVisited = visitedClusters.firstOrNull {
                abs(it.primaryPlace.latitude - focusedTarget.first) < 0.02 &&
                    abs(it.primaryPlace.longitude - focusedTarget.second) < 0.02
            }
            if (matchedVisited != null) {
                selectedMarkerId = matchedVisited.id
                activeVisitedCluster = matchedVisited
            }
            onClearFocusTarget()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Stats Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MapStatCard(
                label = "Visited",
                value = visitedClusters.size.toString(),
                tint = palette.accent,
                modifier = Modifier.weight(1f),
            )
            MapStatCard(
                label = "To Go",
                value = plannedPlaces.size.toString(),
                tint = COLOR_DREAM,
                modifier = Modifier.weight(1f),
            )
            MapStatCard(
                label = "Memories",
                value = "$totalPhotosAtPlaces pics",
                tint = COLOR_BOOKED,
                modifier = Modifier.weight(1.1f),
            )
        }

        // Filter Chips + Add To Go CTA
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState()),
            ) {
                TravelFilterChip("All", mapFilter == TravelMapFilter.ALL, palette.title) {
                    onFilterChange(TravelMapFilter.ALL)
                }
                TravelFilterChip("Visited", mapFilter == TravelMapFilter.VISITED, palette.accent) {
                    onFilterChange(TravelMapFilter.VISITED)
                }
                TravelFilterChip("To Go", mapFilter == TravelMapFilter.TO_GO, COLOR_DREAM) {
                    onFilterChange(TravelMapFilter.TO_GO)
                }
            }
        }

        // Interactive Map Card
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = palette.card,
            border = BorderStroke(1.dp, palette.border),
            shadowElevation = 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(380.dp)
                .testTag("travel_map_card"),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                TravelMapCanvas(
                    markers = markers,
                    selectedMarkerId = selectedMarkerId,
                    focusTarget = internalFocusTarget,
                    onMarkerClick = { marker ->
                        selectedMarkerId = marker.id
                        if (marker.id.startsWith("planned_")) {
                            activePlannedPlaceId = marker.id.removePrefix("planned_")
                            activeVisitedCluster = null
                        } else {
                            activeVisitedCluster = visitedClusters.firstOrNull { it.id == marker.id }
                            activePlannedPlaceId = null
                        }
                    },
                    onMapLongPressLatLon = { lat, lon ->
                        addPickerSeedCoords = lat to lon
                        addPickerSeedName = ""
                        addPickerSeedSubtitle = ""
                        showAddPlannedPicker = true
                    },
                    modifier = Modifier.fillMaxSize(),
                )

                // Floating "+ Place to Go" button
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = COLOR_DREAM,
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp)
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            addPickerSeedCoords = null
                            addPickerSeedName = ""
                            addPickerSeedSubtitle = ""
                            showAddPlannedPicker = true
                        }
                        .testTag("add_place_to_go_button"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = "Add place to go",
                            tint = Color(0xFF1A1400),
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Place to Go",
                            color = Color(0xFF1A1400),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                }
            }
        }

        // Legend + hint
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                LegendDot("Visited", palette.accent)
                LegendDot("Dream", COLOR_DREAM)
                LegendDot("Planning", COLOR_PLANNING)
                LegendDot("Booked", COLOR_BOOKED)
            }
        }
        Text(
            text = "Tip: Tap any pin for photos or travel notes. Long-press the map to mark a new place to go.",
            color = palette.subtext,
            fontSize = 11.5.sp,
            modifier = Modifier.padding(horizontal = 4.dp),
        )

        // Visited Places Quick Strip
        if (mapFilter != TravelMapFilter.TO_GO) {
            SectionTitleRow(
                icon = Icons.Filled.LocationOn,
                title = "Places Travelled (${visitedClusters.size})",
                tint = palette.accent,
            )
            if (visitedClusters.isEmpty()) {
                EmptyMapListCard(
                    title = "No visited places yet",
                    subtitle = "Open any diary entry and tap Add Place to pin it on your travel map.",
                )
            } else {
                visitedClusters.forEach { cluster ->
                    VisitedPlaceListCard(
                        cluster = cluster,
                        onClick = {
                            selectedMarkerId = cluster.id
                            internalFocusTarget = cluster.primaryPlace.latitude to cluster.primaryPlace.longitude
                            activeVisitedCluster = cluster
                        },
                    )
                }
            }
        }

        // Places to Go List
        if (mapFilter != TravelMapFilter.VISITED) {
            SectionTitleRow(
                icon = Icons.Filled.FlightTakeoff,
                title = "Places to Go (${plannedPlaces.size})",
                tint = COLOR_DREAM,
            )
            if (plannedPlaces.isEmpty()) {
                EmptyMapListCard(
                    title = "Build your travel wishlist",
                    subtitle = "Tap + Place to Go or long-press the map to plan itineraries, schedules, and notes.",
                )
            } else {
                plannedPlaces.forEach { place ->
                    PlannedPlaceListCard(
                        place = place,
                        onClick = {
                            selectedMarkerId = "planned_${place.id}"
                            internalFocusTarget = place.latitude to place.longitude
                            activePlannedPlaceId = place.id
                        },
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }

    // Add Place to Go Picker
    if (showAddPlannedPicker) {
        PlacePickerDialog(
            title = "Mark Place to Go",
            confirmLabel = "Add to Wishlist",
            initialLatitude = addPickerSeedCoords?.first,
            initialLongitude = addPickerSeedCoords?.second,
            initialName = addPickerSeedName,
            initialSubtitle = addPickerSeedSubtitle,
            onDismiss = { showAddPlannedPicker = false },
            onPlaceSelected = { picked ->
                showAddPlannedPicker = false
                onAddPlannedPlace(picked.name, picked.subtitle, picked.latitude, picked.longitude)
            },
        )
    }

    // Relocate existing Planned Place
    editingLocationForPlanned?.let { target ->
        PlacePickerDialog(
            title = "Update Location",
            confirmLabel = "Save Location",
            initialLatitude = target.latitude,
            initialLongitude = target.longitude,
            initialName = target.name,
            initialSubtitle = target.subtitle,
            onDismiss = { editingLocationForPlanned = null },
            onPlaceSelected = { picked ->
                onUpdatePlannedPlace(
                    target.copy(
                        name = picked.name,
                        subtitle = picked.subtitle,
                        latitude = picked.latitude,
                        longitude = picked.longitude,
                    ),
                )
                internalFocusTarget = picked.latitude to picked.longitude
                editingLocationForPlanned = null
            },
        )
    }

    // Visited Place Preview Bottom Sheet
    activeVisitedCluster?.let { cluster ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { activeVisitedCluster = null },
            sheetState = sheetState,
            containerColor = palette.card,
        ) {
            VisitedPlacePreviewSheet(
                cluster = cluster,
                onOpenEntry = { folderPath ->
                    activeVisitedCluster = null
                    onOpenEntry(folderPath)
                },
            )
        }
    }

    // Planned Place ("To Go") Detail & Travel Notes Bottom Sheet
    activePlannedPlace?.let { planned ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { activePlannedPlaceId = null },
            sheetState = sheetState,
            containerColor = palette.card,
        ) {
            PlannedPlaceDetailSheet(
                place = planned,
                onUpdate = onUpdatePlannedPlace,
                onEditLocation = { editingLocationForPlanned = planned },
                onAddScheduleItem = { text, dayLabel ->
                    onAddScheduleItem(planned.id, text, dayLabel)
                },
                onToggleScheduleItem = { itemId ->
                    onToggleScheduleItem(planned.id, itemId)
                },
                onDeleteScheduleItem = { itemId ->
                    onDeleteScheduleItem(planned.id, itemId)
                },
                onWriteDiaryHere = {
                    val diaryPlace = DiaryPlace(
                        name = planned.name,
                        subtitle = planned.subtitle,
                        latitude = planned.latitude,
                        longitude = planned.longitude,
                    )
                    activePlannedPlaceId = null
                    onWriteEntryAtPlace(diaryPlace)
                },
                onDelete = {
                    activePlannedPlaceId = null
                    selectedMarkerId = null
                    onDeletePlannedPlace(planned.id)
                },
            )
        }
    }
}

@Composable
private fun VisitedPlacePreviewSheet(
    cluster: VisitedPlaceCluster,
    onOpenEntry: (String) -> Unit,
) {
    val palette = RemainderrTheme.palette
    var entryIndex by remember(cluster.id) { mutableIntStateOf(0) }
    val safeIndex = entryIndex.coerceIn(0, (cluster.entries.size - 1).coerceAtLeast(0))
    val currentEntry = cluster.entries.getOrNull(safeIndex) ?: return

    val formattedDate = remember(currentEntry.dateIso) {
        runCatching {
            Instant.parse(currentEntry.dateIso)
                .atZone(ZoneId.systemDefault())
                .toLocalDate()
                .format(DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.US))
        }.getOrDefault(currentEntry.dayIso)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Place Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(palette.accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.LocationOn, contentDescription = null, tint = palette.accent, modifier = Modifier.size(24.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = cluster.primaryPlace.name,
                    color = palette.title,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                Text(
                    text = buildString {
                        if (cluster.primaryPlace.subtitle.isNotBlank()) {
                            append(cluster.primaryPlace.subtitle)
                            append(" • ")
                        }
                        append("${cluster.entries.size} ${if (cluster.entries.size == 1) "entry" else "entries"}")
                    },
                    color = palette.subtext,
                    fontSize = 12.5.sp,
                )
            }
        }

        // Entry Switcher if multiple entries share this place
        if (cluster.entries.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.secondarySurface)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = { if (safeIndex > 0) entryIndex = safeIndex - 1 },
                    enabled = safeIndex > 0,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(Icons.Filled.ChevronLeft, contentDescription = "Previous entry")
                }
                Text(
                    text = "Entry ${safeIndex + 1} of ${cluster.entries.size}",
                    color = palette.title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
                IconButton(
                    onClick = { if (safeIndex < cluster.entries.lastIndex) entryIndex = safeIndex + 1 },
                    enabled = safeIndex < cluster.entries.lastIndex,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(Icons.Filled.ChevronRight, contentDescription = "Next entry")
                }
            }
        }

        // Diary Images Carousel Strip
        if (currentEntry.imagePaths.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                currentEntry.imagePaths.forEach { imgPath ->
                    AsyncImage(
                        model = File(imgPath),
                        contentDescription = "Photo from ${cluster.primaryPlace.name}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .width(if (currentEntry.imagePaths.size == 1) 280.dp else 200.dp)
                            .height(160.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .border(1.dp, palette.border, RoundedCornerShape(16.dp)),
                    )
                }
            }
        }

        // Diary Entry Preview Card
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = palette.secondarySurface,
            border = BorderStroke(1.dp, palette.border),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = formattedDate,
                    color = palette.accent,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = currentEntry.title.ifBlank { "Journal Entry" },
                    color = palette.title,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                )
                val snippet = currentEntry.text.ifBlank { currentEntry.summarySection }
                if (snippet.isNotBlank()) {
                    Text(
                        text = snippet,
                        color = palette.subtext,
                        fontSize = 13.5.sp,
                        lineHeight = 20.sp,
                        maxLines = 5,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Button(
            onClick = { onOpenEntry(currentEntry.folderPath) },
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("map_open_diary_entry_button"),
        ) {
            Text("Open Full Diary Entry", color = Color.White, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.width(6.dp))
            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlannedPlaceDetailSheet(
    place: PlannedPlace,
    onUpdate: (PlannedPlace) -> Unit,
    onEditLocation: () -> Unit,
    onAddScheduleItem: (String, String) -> Unit,
    onToggleScheduleItem: (String) -> Unit,
    onDeleteScheduleItem: (String) -> Unit,
    onWriteDiaryHere: () -> Unit,
    onDelete: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    var targetDateDraft by remember(place.id) { mutableStateOf(place.targetDate) }
    var notesDraft by remember(place.id) { mutableStateOf(place.notes) }
    var scheduleText by remember(place.id) { mutableStateOf("") }
    var scheduleDay by remember(place.id) { mutableStateOf("") }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val statusTint = plannedStatusColor(place.status)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(statusTint.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Bookmark, contentDescription = null, tint = statusTint, modifier = Modifier.size(22.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = place.name,
                    color = palette.title,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                Text(
                    text = place.subtitle.ifBlank {
                        String.format(Locale.US, "%.3f, %.3f", place.latitude, place.longitude)
                    },
                    color = palette.subtext,
                    fontSize = 12.5.sp,
                )
            }
            IconButton(
                onClick = onEditLocation,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(Icons.Filled.EditLocationAlt, contentDescription = "Edit location", tint = palette.subtext)
            }
            IconButton(
                onClick = { showDeleteConfirm = true },
                modifier = Modifier.size(48.dp),
            ) {
                Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete planned place", tint = palette.delete)
            }
        }

        // Status chips
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf(
                PlannedPlace.STATUS_DREAM,
                PlannedPlace.STATUS_PLANNING,
                PlannedPlace.STATUS_BOOKED,
            ).forEach { statusKey ->
                val isSelected = place.status == statusKey
                val tint = plannedStatusColor(statusKey)
                Box(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isSelected) tint.copy(alpha = 0.18f) else palette.secondarySurface)
                        .border(1.dp, if (isSelected) tint else palette.border, RoundedCornerShape(12.dp))
                        .clickable { onUpdate(place.copy(status = statusKey)) }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = plannedStatusLabel(statusKey),
                        color = if (isSelected) tint else palette.subtext,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        // Target Date / Season
        OutlinedTextField(
            value = targetDateDraft,
            onValueChange = { targetDateDraft = it },
            label = { Text("Target Date / Season") },
            placeholder = { Text("e.g., April 2027 • Cherry blossom week") },
            leadingIcon = { Icon(Icons.Filled.CalendarMonth, contentDescription = null, tint = statusTint) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = palette.secondarySurface,
                unfocusedContainerColor = palette.secondarySurface,
                focusedBorderColor = statusTint,
                unfocusedBorderColor = palette.border,
                focusedTextColor = palette.title,
                unfocusedTextColor = palette.title,
            ),
            modifier = Modifier.fillMaxWidth(),
        )

        // Multi-line Travel Notes & Plans
        OutlinedTextField(
            value = notesDraft,
            onValueChange = { notesDraft = it },
            label = { Text("Travel Notes, Bookings & Plans") },
            placeholder = { Text("Flights, hotels, must-visit spots, budget, packing tips...") },
            minLines = 3,
            maxLines = 8,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = palette.secondarySurface,
                unfocusedContainerColor = palette.secondarySurface,
                focusedBorderColor = statusTint,
                unfocusedBorderColor = palette.border,
                focusedTextColor = palette.title,
                unfocusedTextColor = palette.title,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("planned_place_notes_input"),
        )

        val hasNotesOrDateChanges = targetDateDraft != place.targetDate || notesDraft != place.notes
        if (hasNotesOrDateChanges) {
            Button(
                onClick = {
                    onUpdate(place.copy(targetDate = targetDateDraft.trim(), notes = notesDraft.trim()))
                },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = statusTint),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("save_planned_notes_button"),
            ) {
                Text("Save Notes & Date", color = Color.White, fontWeight = FontWeight.Bold)
            }
        }

        HorizontalDivider(color = palette.border)

        // Travel Schedule / Itinerary Checklist
        val doneCount = place.schedule.count { it.isDone }
        Text(
            text = "TRAVEL SCHEDULE & ITINERARY ($doneCount/${place.schedule.size})",
            color = palette.subtext,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.7.sp,
        )

        if (place.schedule.isEmpty()) {
            Text(
                text = "Add itinerary stops, flights, reservations, or daily plans below.",
                color = palette.subtext,
                fontSize = 12.5.sp,
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                place.schedule.forEach { item ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = palette.secondarySurface,
                        border = BorderStroke(0.7.dp, palette.border),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggleScheduleItem(item.id) }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(
                                onClick = { onToggleScheduleItem(item.id) },
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(
                                    imageVector = if (item.isDone) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                                    contentDescription = if (item.isDone) "Completed" else "Mark done",
                                    tint = if (item.isDone) COLOR_BOOKED else palette.subtext,
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                if (item.dateOrDay.isNotBlank()) {
                                    Text(
                                        text = item.dateOrDay,
                                        color = statusTint,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                Text(
                                    text = item.text,
                                    color = if (item.isDone) palette.subtext else palette.title,
                                    fontSize = 13.5.sp,
                                    textDecoration = if (item.isDone) TextDecoration.LineThrough else TextDecoration.None,
                                )
                            }
                            IconButton(
                                onClick = { onDeleteScheduleItem(item.id) },
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteOutline,
                                    contentDescription = "Remove schedule item",
                                    tint = palette.subtext,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Add Schedule Item row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = scheduleDay,
                onValueChange = { scheduleDay = it },
                placeholder = { Text("Day 1", fontSize = 12.5.sp) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = palette.secondarySurface,
                    unfocusedContainerColor = palette.secondarySurface,
                    focusedBorderColor = statusTint,
                    unfocusedBorderColor = palette.border,
                    focusedTextColor = palette.title,
                    unfocusedTextColor = palette.title,
                ),
                modifier = Modifier.width(86.dp),
            )
            OutlinedTextField(
                value = scheduleText,
                onValueChange = { scheduleText = it },
                placeholder = { Text("Add plan or booking...", fontSize = 12.5.sp) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = palette.secondarySurface,
                    unfocusedContainerColor = palette.secondarySurface,
                    focusedBorderColor = statusTint,
                    unfocusedBorderColor = palette.border,
                    focusedTextColor = palette.title,
                    unfocusedTextColor = palette.title,
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("planned_schedule_input"),
            )
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = statusTint,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        if (scheduleText.isNotBlank()) {
                            onAddScheduleItem(scheduleText, scheduleDay)
                            scheduleText = ""
                            scheduleDay = ""
                        }
                    }
                    .testTag("add_planned_schedule_button"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Add, contentDescription = "Add schedule item", tint = Color.White)
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        OutlinedButton(
            onClick = {
                if (hasNotesOrDateChanges) {
                    onUpdate(place.copy(targetDate = targetDateDraft.trim(), notes = notesDraft.trim()))
                }
                onWriteDiaryHere()
            },
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, palette.accent),
            contentPadding = PaddingValues(vertical = 12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .testTag("write_diary_here_button"),
        ) {
            Icon(Icons.Outlined.Create, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Visited! Write Diary Entry Here", color = palette.accent, fontWeight = FontWeight.Bold)
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = palette.card,
            title = { Text("Remove Place to Go?", color = palette.title, fontWeight = FontWeight.Bold) },
            text = { Text("Delete \"${place.name}\" and its travel notes/schedule?", color = palette.subtext) },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel", color = palette.subtext)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.delete),
                ) {
                    Text("Delete", color = Color.White)
                }
            },
        )
    }
}

@Composable
private fun MapStatCard(
    label: String,
    value: String,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    val palette = RemainderrTheme.palette
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = palette.card,
        border = BorderStroke(0.8.dp, palette.border),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(tint),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "$value $label",
                color = palette.title,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun TravelFilterChip(
    label: String,
    active: Boolean,
    tint: Color,
    onClick: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    Box(
        modifier = Modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (active) tint.copy(alpha = 0.14f) else palette.card)
            .border(1.dp, if (active) tint else palette.border, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (active) tint else palette.subtext,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    val palette = RemainderrTheme.palette
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(text = label, color = palette.subtext, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun SectionTitleRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    tint: Color,
) {
    val palette = RemainderrTheme.palette
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.padding(top = 6.dp),
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        Text(text = title, color = palette.title, fontSize = 15.5.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun EmptyMapListCard(title: String, subtitle: String) {
    val palette = RemainderrTheme.palette
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = palette.card,
        border = BorderStroke(0.8.dp, palette.border),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(text = title, color = palette.title, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(2.dp))
            Text(text = subtitle, color = palette.subtext, fontSize = 12.5.sp, lineHeight = 18.sp)
        }
    }
}

@Composable
private fun VisitedPlaceListCard(
    cluster: VisitedPlaceCluster,
    onClick: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    val thumb = cluster.allImagePaths.firstOrNull()
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = palette.card,
        border = BorderStroke(0.8.dp, palette.border),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (thumb != null) {
                AsyncImage(
                    model = File(thumb),
                    contentDescription = cluster.primaryPlace.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(12.dp)),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.LocationOn, contentDescription = null, tint = palette.accent)
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = cluster.primaryPlace.name,
                    color = palette.title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = buildString {
                        if (cluster.primaryPlace.subtitle.isNotBlank()) {
                            append(cluster.primaryPlace.subtitle)
                            append(" • ")
                        }
                        append("${cluster.entries.size} ${if (cluster.entries.size == 1) "entry" else "entries"}")
                    },
                    color = palette.subtext,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val firstTitle = cluster.entries.firstOrNull()?.title.orEmpty()
                if (firstTitle.isNotBlank()) {
                    Text(
                        text = firstTitle,
                        color = palette.accent,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = palette.subtext)
        }
    }
}

@Composable
private fun PlannedPlaceListCard(
    place: PlannedPlace,
    onClick: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    val statusTint = plannedStatusColor(place.status)
    val doneCount = place.schedule.count { it.isDone }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = palette.card,
        border = BorderStroke(0.8.dp, palette.border),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(statusTint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Bookmark, contentDescription = null, tint = statusTint)
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = place.name,
                        color = palette.title,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = statusTint.copy(alpha = 0.15f),
                    ) {
                        Text(
                            text = plannedStatusLabel(place.status),
                            color = statusTint,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
                val meta = buildString {
                    if (place.subtitle.isNotBlank()) append(place.subtitle)
                    if (place.targetDate.isNotBlank()) {
                        if (isNotEmpty()) append(" • ")
                        append(place.targetDate)
                    }
                    if (place.schedule.isNotEmpty()) {
                        if (isNotEmpty()) append(" • ")
                        append("$doneCount/${place.schedule.size} planned")
                    }
                }
                if (meta.isNotBlank()) {
                    Text(
                        text = meta,
                        color = palette.subtext,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (place.notes.isNotBlank()) {
                    Text(
                        text = place.notes,
                        color = palette.subtext,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = palette.subtext)
        }
    }
}
