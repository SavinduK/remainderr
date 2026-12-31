package com.example.ui.diary

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.RemainderrApplication
import com.example.data.local.DiaryPlace
import com.example.data.local.SecureConfigStore
import com.example.ui.theme.RemainderrTheme
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun PlacePickerDialog(
    title: String = "Add Place",
    confirmLabel: String = "Use This Place",
    initialLatitude: Double? = null,
    initialLongitude: Double? = null,
    initialName: String = "",
    initialSubtitle: String = "",
    onDismiss: () -> Unit,
    onPlaceSelected: (DiaryPlace) -> Unit,
) {
    val palette = RemainderrTheme.palette
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val secureConfigStore = remember(context) {
        (context.applicationContext as? RemainderrApplication)?.container?.secureConfigStore
    }

    var searchQuery by remember { mutableStateOf("") }
    var isSearching by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }
    var searchStatusNote by remember { mutableStateOf<String?>(null) }
    var searchResults by remember { mutableStateOf<List<GeocodedPlace>>(emptyList()) }

    var pinLat by remember { mutableStateOf(initialLatitude) }
    var pinLon by remember { mutableStateOf(initialLongitude) }
    var focusTarget by remember {
        mutableStateOf(
            if (initialLatitude != null && initialLongitude != null) {
                initialLatitude to initialLongitude
            } else {
                null
            },
        )
    }
    var placeName by remember { mutableStateOf(initialName) }
    var placeSubtitle by remember { mutableStateOf(initialSubtitle) }
    var isReverseGeocoding by remember { mutableStateOf(false) }

    val markers = remember(pinLat, pinLon, placeName, placeSubtitle) {
        if (pinLat != null && pinLon != null) {
            listOf(
                TravelMapMarker(
                    id = "picker_pin",
                    title = placeName.ifBlank { "Selected Pin" },
                    subtitle = placeSubtitle,
                    latitude = pinLat!!,
                    longitude = pinLon!!,
                    kind = TravelMarkerKind.PICKER_PIN,
                ),
            )
        } else {
            emptyList()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = palette.card,
            border = BorderStroke(1.dp, palette.border),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .heightIn(max = 720.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            color = palette.title,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        Text(
                            text = "Search a city or tap anywhere on the map to drop a pin",
                            color = palette.subtext,
                            fontSize = 12.sp,
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Close", tint = palette.subtext)
                    }
                }

                // Search bar + search button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search city, landmark, country...", fontSize = 13.5.sp) },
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
                            .weight(1f)
                            .testTag("place_search_input"),
                    )
                    Button(
                        onClick = {
                            if (searchQuery.trim().length < 2) return@Button
                            scope.launch {
                                isSearching = true
                                searchError = null
                                searchStatusNote = null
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
                                searchResults = outcome.places
                                if (outcome.places.isNotEmpty()) {
                                    if (outcome.usedGemini) {
                                        searchStatusNote = if (outcome.places.size == 1) {
                                            val match = outcome.places.first()
                                            pinLat = match.latitude
                                            pinLon = match.longitude
                                            placeName = match.name
                                            placeSubtitle = match.subtitle
                                            focusTarget = match.latitude to match.longitude
                                            "Found via Gemini — verify the pin on the map."
                                        } else {
                                            "Found via Gemini — choose a result to drop the pin."
                                        }
                                    } else {
                                        searchStatusNote = null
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
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                        modifier = Modifier
                            .height(52.dp)
                            .testTag("place_search_button"),
                    ) {
                        if (isSearching) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = Color.White,
                            )
                        } else {
                            Icon(Icons.Filled.Search, contentDescription = "Search place", tint = Color.White)
                        }
                    }
                }

                searchStatusNote?.let { note ->
                    Text(text = note, color = palette.accent, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }

                searchError?.let { err ->
                    Text(text = err, color = palette.subtext, fontSize = 12.sp)
                }

                if (searchResults.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = palette.secondarySurface,
                        border = BorderStroke(1.dp, palette.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 170.dp),
                    ) {
                        LazyColumn {
                            items(searchResults) { item ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            pinLat = item.latitude
                                            pinLon = item.longitude
                                            placeName = item.name
                                            placeSubtitle = item.subtitle
                                            focusTarget = item.latitude to item.longitude
                                            searchResults = emptyList()
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.LocationOn,
                                        contentDescription = null,
                                        tint = palette.accent,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Text(
                                                text = item.name,
                                                color = palette.title,
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false),
                                            )
                                            if (item.source == GeocodedPlace.SOURCE_GEMINI) {
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = palette.accent.copy(alpha = 0.14f),
                                                ) {
                                                    Text(
                                                        text = "Gemini",
                                                        color = palette.accent,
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
                                                color = palette.subtext,
                                                fontSize = 11.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                                HorizontalDivider(color = palette.border, thickness = 0.6.dp)
                            }
                        }
                    }
                }

                // Interactive mini map — tap anywhere to drop/move pin
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp),
                ) {
                    TravelMapCanvas(
                        markers = markers,
                        selectedMarkerId = if (pinLat != null) "picker_pin" else null,
                        focusTarget = focusTarget,
                        focusZoom = 9.0f,
                        initialLatitude = initialLatitude ?: 20.0,
                        initialLongitude = initialLongitude ?: 10.0,
                        initialZoom = if (initialLatitude != null) 8.0f else 1.9f,
                        showFitButton = false,
                        onMapTapLatLon = { lat, lon ->
                            pinLat = lat
                            pinLon = lon
                            isReverseGeocoding = true
                            scope.launch {
                                val resolved = PlaceGeocoder.reverseGeocode(lat, lon)
                                if (resolved != null) {
                                    placeName = resolved.name
                                    placeSubtitle = resolved.subtitle
                                }
                                isReverseGeocoding = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(210.dp),
                    )
                    if (isReverseGeocoding) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = palette.card.copy(alpha = 0.92f),
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 8.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 2.dp, color = palette.accent)
                                Text("Looking up place name...", fontSize = 11.sp, color = palette.title)
                            }
                        }
                    }
                }

                if (pinLat != null && pinLon != null) {
                    Text(
                        text = String.format(Locale.US, "Pinned: %.4f, %.4f", pinLat, pinLon),
                        color = palette.subtext,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }

                OutlinedTextField(
                    value = placeName,
                    onValueChange = { placeName = it },
                    label = { Text("Place Name") },
                    placeholder = { Text("e.g., Kyoto, Eiffel Tower, Ella...") },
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
                        .testTag("place_name_input"),
                )

                OutlinedTextField(
                    value = placeSubtitle,
                    onValueChange = { placeSubtitle = it },
                    label = { Text("Region / Country (optional)") },
                    placeholder = { Text("e.g., Kansai, Japan") },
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
                        .testTag("place_subtitle_input"),
                )

                Spacer(modifier = Modifier.height(2.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp),
                    ) {
                        Text("Cancel", color = palette.subtext, fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = {
                            val lat = pinLat ?: return@Button
                            val lon = pinLon ?: return@Button
                            val resolvedName = placeName.trim().ifBlank { "Visited Place" }
                            onPlaceSelected(
                                DiaryPlace(
                                    name = resolvedName,
                                    subtitle = placeSubtitle.trim(),
                                    latitude = lat,
                                    longitude = lon,
                                ),
                            )
                        },
                        enabled = pinLat != null && pinLon != null && placeName.isNotBlank(),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                        modifier = Modifier
                            .weight(1.4f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("place_picker_confirm_button"),
                    ) {
                        Icon(Icons.Filled.LocationOn, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(confirmLabel, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
