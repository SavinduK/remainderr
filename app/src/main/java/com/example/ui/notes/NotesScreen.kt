package com.example.ui.notes

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.StickyNote2
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.NoteEntity
import com.example.data.repository.RemainderrRepository
import com.example.ui.theme.RemainderrTheme
import kotlin.math.abs

private val CategoryPalette = listOf(
    Color(0xFF2563EB), // Blue - Work
    Color(0xFF10B981), // Emerald - Personal
    Color(0xFFF59E0B), // Amber - Ideas
    Color(0xFFEC4899), // Rose Pink - To-Do
    Color(0xFF8B5CF6), // Violet
    Color(0xFF06B6D4), // Cyan
    Color(0xFFEF4444), // Coral Red
    Color(0xFF14B8A6), // Teal
    Color(0xFFF97316), // Tangerine
    Color(0xFF6366F1), // Indigo
    Color(0xFF84CC16), // Lime
    Color(0xFFD946EF), // Fuchsia
)

private val FixedCategoryColors = mapOf(
    "work" to CategoryPalette[0],
    "personal" to CategoryPalette[1],
    "ideas" to CategoryPalette[2],
    "to-do" to CategoryPalette[3],
    "other" to Color(0xFF64748B),
)

private fun buildCategoryColorMap(categories: List<String>): Map<String, Color> {
    val result = linkedMapOf<String, Color>()
    val used = mutableSetOf<Color>()

    categories.forEach { cat ->
        val fixed = FixedCategoryColors[cat.trim().lowercase()]
        if (fixed != null && fixed !in used) {
            result[cat] = fixed
            used.add(fixed)
        }
    }

    var paletteIdx = 0
    var overflowIdx = 0
    categories.forEach { cat ->
        if (cat !in result) {
            var assigned: Color? = null
            while (paletteIdx < CategoryPalette.size) {
                val candidate = CategoryPalette[paletteIdx++]
                if (candidate !in used) {
                    assigned = candidate
                    used.add(candidate)
                    break
                }
            }
            if (assigned == null) {
                val hue = ((overflowIdx * 137.508f) + 25f) % 360f
                overflowIdx++
                assigned = Color.hsv(hue, 0.72f, 0.85f)
            }
            result[cat] = assigned
        }
    }
    return result
}

private fun fallbackCategoryColor(category: String): Color {
    FixedCategoryColors[category.trim().lowercase()]?.let { return it }
    val index = abs(category.trim().lowercase().hashCode()) % CategoryPalette.size
    return CategoryPalette[index]
}

@Composable
fun NotesScreen(
    viewModel: NotesViewModel,
    onAddNoteClick: (String?) -> Unit,
    onEditNoteClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = RemainderrTheme.palette
    val context = LocalContext.current

    var categoryModalNote by remember { mutableStateOf<NoteEntity?>(null) }
    var isCategoryEditMode by remember { mutableStateOf(false) }
    var newCategoryName by remember { mutableStateOf("") }
    var showCreateCategoryDialog by remember { mutableStateOf(false) }
    var createCategoryInput by remember { mutableStateOf("") }
    var createCategoryError by remember { mutableStateOf<String?>(null) }
    var renameCategoryTarget by remember { mutableStateOf<String?>(null) }
    var renameCategoryInput by remember { mutableStateOf("") }
    var renameCategoryError by remember { mutableStateOf<String?>(null) }
    var deleteCategoryTarget by remember { mutableStateOf<String?>(null) }
    var deleteNoteTarget by remember { mutableStateOf<NoteEntity?>(null) }

    val txtPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importTextFiles(context, uris)
        }
    }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage ?: return@LaunchedEffect
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        viewModel.clearStatusMessage()
    }

    val categoryColorMap = remember(state.categories) {
        buildCategoryColorMap(state.categories)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding(),
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 25.dp, vertical = 15.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.notes_title),
                color = palette.title,
                fontSize = 28.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(palette.card)
                        .border(1.dp, palette.border, CircleShape)
                        .clickable(enabled = !state.isImporting) {
                            txtPickerLauncher.launch(arrayOf("text/plain", "text/*"))
                        }
                        .testTag("import_notes_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    if (state.isImporting) {
                        CircularProgressIndicator(
                            color = palette.accent,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.UploadFile,
                            contentDescription = stringResource(R.string.import_notes_txt),
                            tint = palette.accent,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(palette.accent)
                        .clickable {
                            val activeCategory = if (state.activeTab == NotesTab.CATEGORIES) {
                                state.selectedCategory?.trim()?.takeIf { it.isNotEmpty() }
                            } else {
                                null
                            }
                            onAddNoteClick(activeCategory)
                        }
                        .testTag("add_note_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = "New note",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }

        // Navigation Tabs (All Notes & Categories)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 15.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            val tabs = listOf(
                NotesTab.ALL to stringResource(R.string.all_notes_tab),
                NotesTab.CATEGORIES to stringResource(R.string.categories_tab),
            )
            tabs.forEach { (tab, label) ->
                val active = state.activeTab == tab
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clickable { viewModel.setTab(tab) }
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .testTag("notes_tab_${tab.name.lowercase()}"),
                ) {
                    Text(
                        text = label,
                        color = if (active) palette.accent else palette.subtext,
                        fontSize = 15.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    if (active) {
                        Box(
                            modifier = Modifier
                                .width(72.dp)
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(palette.accent),
                        )
                    } else {
                        Spacer(modifier = Modifier.height(3.dp))
                    }
                }
            }
        }

        // Category filter header when category selected
        if (state.activeTab == NotesTab.CATEGORIES && state.selectedCategory != null) {
            val selCat = state.selectedCategory.orEmpty()
            val selColor = categoryColorMap[selCat] ?: fallbackCategoryColor(selCat)
            val isOtherSelected = selCat.equals(RemainderrRepository.OTHER_CATEGORY, ignoreCase = true)
            var headerMenuExpanded by remember(selCat) { mutableStateOf(false) }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(selColor),
                    )
                    Text(
                        text = buildAnnotatedString {
                            append("Category: ")
                            withStyle(SpanStyle(color = selColor)) {
                                append(selCat)
                            }
                        },
                        color = palette.title,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!isOtherSelected) {
                        Box {
                            IconButton(
                                onClick = { headerMenuExpanded = true },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("selected_category_menu_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.MoreVert,
                                    contentDescription = "Manage category",
                                    tint = palette.subtext,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            CategoryActionMenu(
                                expanded = headerMenuExpanded,
                                onDismiss = { headerMenuExpanded = false },
                                onRename = {
                                    renameCategoryTarget = selCat
                                    renameCategoryInput = selCat
                                    renameCategoryError = null
                                },
                                onDelete = { deleteCategoryTarget = selCat },
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(palette.card)
                            .border(1.dp, palette.border, RoundedCornerShape(20.dp))
                            .clickable { viewModel.selectCategory(null) }
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = null,
                            tint = palette.subtext,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("All Categories", color = palette.subtext, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // Content: either Category List or Full-Width Notes List
        if (state.activeTab == NotesTab.CATEGORIES && state.selectedCategory == null) {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(key = "add_new_category_card") {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = palette.card),
                        border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clickable {
                                createCategoryInput = ""
                                createCategoryError = null
                                showCreateCategoryDialog = true
                            }
                            .testTag("add_category_button"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.accent.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = "New category",
                                    tint = palette.accent,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Text(
                                text = "New Category",
                                color = palette.accent,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }

                items(state.categories, key = { it }) { cat ->
                    val noteCount = state.allNotes.count { it.category == cat }
                    val catColor = categoryColorMap[cat] ?: fallbackCategoryColor(cat)
                    val isOther = cat.equals(RemainderrRepository.OTHER_CATEGORY, ignoreCase = true)
                    var menuExpanded by remember(cat) { mutableStateOf(false) }

                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = palette.card),
                        border = BorderStroke(1.dp, catColor.copy(alpha = 0.28f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.selectCategory(cat) }
                            .testTag("category_card_$cat"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = if (isOther) 16.dp else 4.dp, top = 10.dp, bottom = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(catColor.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Folder,
                                        contentDescription = null,
                                        tint = catColor,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                                Spacer(modifier = Modifier.width(14.dp))
                                Text(
                                    text = cat,
                                    color = palette.title,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "$noteCount ${if (noteCount == 1) "note" else "notes"}",
                                    color = catColor,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                if (isOther) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Icon(
                                        imageVector = Icons.Filled.ChevronRight,
                                        contentDescription = null,
                                        tint = palette.subtext,
                                        modifier = Modifier.size(18.dp),
                                    )
                                } else {
                                    Box {
                                        IconButton(
                                            onClick = { menuExpanded = true },
                                            modifier = Modifier
                                                .size(48.dp)
                                                .testTag("category_menu_$cat"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.MoreVert,
                                                contentDescription = "Manage $cat category",
                                                tint = palette.subtext,
                                                modifier = Modifier.size(19.dp),
                                            )
                                        }
                                        CategoryActionMenu(
                                            expanded = menuExpanded,
                                            onDismiss = { menuExpanded = false },
                                            onRename = {
                                                renameCategoryTarget = cat
                                                renameCategoryInput = cat
                                                renameCategoryError = null
                                            },
                                            onDelete = { deleteCategoryTarget = cat },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                item { Spacer(modifier = Modifier.height(24.dp)) }
            }
        } else if (state.filteredNotes.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 50.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.StickyNote2,
                    contentDescription = null,
                    tint = palette.border,
                    modifier = Modifier.size(50.dp),
                )
                Spacer(modifier = Modifier.height(15.dp))
                Text(
                    text = when {
                        state.activeTab == NotesTab.CATEGORIES -> "No notes in \"${state.selectedCategory}\""
                        state.allNotes.any { it.isCompleted } -> "All notes are completed (view inside Categories)"
                        else -> stringResource(R.string.no_notes_found)
                    },
                    color = palette.subtext,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(state.filteredNotes, key = { it.id }) { note ->
                    val copyText = if (note.content.isNotBlank()) note.content else note.title
                    val noteCategoryColor = note.category?.takeIf { it.isNotBlank() }?.let { cat ->
                        categoryColorMap[cat] ?: fallbackCategoryColor(cat)
                    }
                    NoteListCard(
                        note = note,
                        categoryColor = noteCategoryColor,
                        onEdit = { onEditNoteClick(note.id) },
                        onToggleCompleted = { viewModel.toggleNoteCompleted(note.id, note.isCompleted) },
                        onToggleCheckboxLine = { lineIndex -> viewModel.toggleNoteCheckboxLine(note, lineIndex) },
                        onPickCategory = {
                            isCategoryEditMode = false
                            categoryModalNote = note
                        },
                        onCopy = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Note", copyText))
                        },
                        onExportTxt = {
                            viewModel.exportNoteToTxt(context, note) { shareIntent ->
                                runCatching { context.startActivity(shareIntent) }
                            }
                        },
                        onDelete = { deleteNoteTarget = note },
                    )
                }
                item { Spacer(modifier = Modifier.height(24.dp)) }
            }
        }
    }

    // Category Picker & Edit Modal
    categoryModalNote?.let { targetNote ->
        AlertDialog(
            onDismissRequest = { categoryModalNote = null },
            containerColor = palette.card,
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Select Category", color = palette.title, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    IconButton(onClick = { isCategoryEditMode = !isCategoryEditMode }) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = "Edit categories",
                            tint = if (isCategoryEditMode) palette.accent else palette.subtext,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (isCategoryEditMode) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedTextField(
                                value = newCategoryName,
                                onValueChange = { newCategoryName = it },
                                placeholder = { Text("New category name", color = palette.subtext, fontSize = 13.sp) },
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = palette.accent,
                                    unfocusedBorderColor = palette.border,
                                    focusedTextColor = palette.title,
                                    unfocusedTextColor = palette.title,
                                ),
                                modifier = Modifier.weight(1f),
                            )
                            Button(
                                onClick = {
                                    viewModel.addCategory(newCategoryName) { result ->
                                        if (result.isSuccess) newCategoryName = ""
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                            ) {
                                Text("Add", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        state.categories.forEach { cat ->
                            val catColor = categoryColorMap[cat] ?: fallbackCategoryColor(cat)
                            val isSelected = targetNote.category == cat
                            val isOther = cat.equals(RemainderrRepository.OTHER_CATEGORY, ignoreCase = true)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clickable {
                                        viewModel.setNoteCategory(targetNote.id, cat)
                                        categoryModalNote = null
                                        isCategoryEditMode = false
                                    }
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(catColor),
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = cat,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isSelected) catColor else palette.title,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (isSelected) {
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = null,
                                            tint = catColor,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                                if (isCategoryEditMode && !isOther) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = {
                                                renameCategoryTarget = cat
                                                renameCategoryInput = cat
                                                renameCategoryError = null
                                            },
                                            modifier = Modifier.size(48.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Edit,
                                                contentDescription = "Rename $cat",
                                                tint = palette.accent,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                        IconButton(
                                            onClick = { deleteCategoryTarget = cat },
                                            modifier = Modifier.size(48.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.DeleteOutline,
                                                contentDescription = "Delete $cat",
                                                tint = palette.delete,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                            }
                            HorizontalDivider(color = palette.border)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { categoryModalNote = null },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                ) {
                    Text(stringResource(R.string.action_cancel), color = palette.subtext, fontWeight = FontWeight.SemiBold)
                }
            },
        )
    }

    // Create Category Modal
    if (showCreateCategoryDialog) {
        AlertDialog(
            onDismissRequest = { showCreateCategoryDialog = false },
            containerColor = palette.card,
            title = { Text("New Category", color = palette.title, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = createCategoryInput,
                        onValueChange = {
                            createCategoryInput = it
                            createCategoryError = null
                        },
                        placeholder = { Text("Category name", color = palette.subtext) },
                        singleLine = true,
                        isError = createCategoryError != null,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = palette.accent,
                            unfocusedBorderColor = palette.border,
                            focusedTextColor = palette.title,
                            unfocusedTextColor = palette.title,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("create_category_input"),
                    )
                    createCategoryError?.let { err ->
                        Text(text = err, color = palette.delete, fontSize = 12.sp)
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showCreateCategoryDialog = false },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                ) {
                    Text(stringResource(R.string.action_cancel), color = palette.subtext)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.addCategory(createCategoryInput) { result ->
                            result.onSuccess {
                                showCreateCategoryDialog = false
                                createCategoryInput = ""
                                createCategoryError = null
                            }.onFailure { err ->
                                createCategoryError = err.message ?: "Could not create category."
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("create_category_confirm"),
                ) {
                    Text("Create", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
        )
    }

    // Rename Category Modal
    renameCategoryTarget?.let { oldName ->
        AlertDialog(
            onDismissRequest = { renameCategoryTarget = null },
            containerColor = palette.card,
            title = { Text("Rename Category", color = palette.title, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = renameCategoryInput,
                        onValueChange = {
                            renameCategoryInput = it
                            renameCategoryError = null
                        },
                        placeholder = { Text("Category name", color = palette.subtext) },
                        singleLine = true,
                        isError = renameCategoryError != null,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = palette.accent,
                            unfocusedBorderColor = palette.border,
                            focusedTextColor = palette.title,
                            unfocusedTextColor = palette.title,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("rename_category_input"),
                    )
                    renameCategoryError?.let { err ->
                        Text(text = err, color = palette.delete, fontSize = 12.sp)
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { renameCategoryTarget = null },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                ) {
                    Text(stringResource(R.string.action_cancel), color = palette.subtext)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.renameCategory(oldName, renameCategoryInput) { result ->
                            result.onSuccess { renamed ->
                                categoryModalNote?.let { modalNote ->
                                    if (modalNote.category.equals(oldName, ignoreCase = true)) {
                                        categoryModalNote = modalNote.copy(category = renamed)
                                    }
                                }
                                renameCategoryTarget = null
                                renameCategoryError = null
                            }.onFailure { err ->
                                renameCategoryError = err.message ?: "Could not rename category."
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("rename_category_confirm"),
                ) {
                    Text(stringResource(R.string.action_save), color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
        )
    }

    // Delete Category Confirm Modal
    deleteCategoryTarget?.let { target ->
        val count = state.allNotes.count { it.category == target }
        AlertDialog(
            onDismissRequest = { deleteCategoryTarget = null },
            containerColor = palette.card,
            title = { Text("Delete Category", color = palette.title, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = if (count > 0) {
                        "Delete \"$target\"? $count ${if (count == 1) "note" else "notes"} will be moved to ${RemainderrRepository.OTHER_CATEGORY}."
                    } else {
                        "Delete \"$target\"?"
                    },
                    color = palette.subtext,
                )
            },
            dismissButton = {
                TextButton(
                    onClick = { deleteCategoryTarget = null },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                ) {
                    Text(stringResource(R.string.action_cancel), color = palette.subtext)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteCategory(target)
                        categoryModalNote?.let { modalNote ->
                            if (modalNote.category.equals(target, ignoreCase = true)) {
                                categoryModalNote = modalNote.copy(category = RemainderrRepository.OTHER_CATEGORY)
                            }
                        }
                        deleteCategoryTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.delete),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("delete_category_confirm"),
                ) {
                    Text(stringResource(R.string.action_delete), color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
        )
    }

    // Delete Note Confirm Modal
    deleteNoteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteNoteTarget = null },
            containerColor = palette.card,
            title = { Text("Delete Note", color = palette.title, fontWeight = FontWeight.Bold) },
            text = { Text("Are you sure you want to delete this note?", color = palette.subtext) },
            dismissButton = {
                TextButton(onClick = { deleteNoteTarget = null }) {
                    Text(stringResource(R.string.action_cancel), color = palette.subtext)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteNote(target.id)
                        deleteNoteTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.delete),
                ) {
                    Text(stringResource(R.string.action_delete), color = Color.White)
                }
            },
        )
    }
}

@Composable
private fun CategoryActionMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        containerColor = palette.card,
    ) {
        DropdownMenuItem(
            text = { Text("Rename", color = palette.title, fontWeight = FontWeight.SemiBold) },
            leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null, tint = palette.title) },
            onClick = {
                onDismiss()
                onRename()
            },
        )
        HorizontalDivider(color = palette.border)
        DropdownMenuItem(
            text = { Text("Delete", color = palette.delete, fontWeight = FontWeight.SemiBold) },
            leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null, tint = palette.delete) },
            onClick = {
                onDismiss()
                onDelete()
            },
        )
    }
}

@Composable
private fun NoteListCard(
    note: NoteEntity,
    categoryColor: Color?,
    onEdit: () -> Unit,
    onToggleCompleted: () -> Unit,
    onToggleCheckboxLine: (Int) -> Unit,
    onPickCategory: () -> Unit,
    onCopy: () -> Unit,
    onExportTxt: () -> Unit,
    onDelete: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    var menuExpanded by remember { mutableStateOf(false) }

    val displayBody = remember(note.title, note.content) {
        when {
            note.content.isNotBlank() && note.title.isNotBlank() && note.title != "Untitled Note" ->
                "${note.title}\n${note.content}"
            note.content.isNotBlank() -> note.content
            note.title != "Untitled Note" -> note.title
            else -> ""
        }
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = palette.card),
        border = BorderStroke(
            width = if (categoryColor != null) 1.5.dp else 1.dp,
            color = categoryColor?.copy(alpha = if (note.isCompleted) 0.30f else 0.55f) ?: palette.border,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit)
            .testTag("note_card_${note.id}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
        ) {
            if (categoryColor != null) {
                Box(
                    modifier = Modifier
                        .width(6.dp)
                        .fillMaxHeight()
                        .background(if (note.isCompleted) categoryColor.copy(alpha = 0.5f) else categoryColor),
                )
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(top = 6.dp, end = 8.dp),
                ) {
                    if (note.isCompleted) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.padding(bottom = 4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = "Completed",
                                tint = palette.taskGreen,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "Completed",
                                color = palette.taskGreen,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    val baseTextColor = if (note.isCompleted) palette.subtext else palette.title
                    val resolvedAccent = categoryColor ?: palette.accent
                    MarkdownBlockContent(
                        markdown = displayBody,
                        textColor = baseTextColor,
                        accentColor = resolvedAccent,
                        checkedColor = palette.subtext.copy(alpha = 0.6f),
                        checkboxBorderColor = palette.subtext.copy(alpha = 0.55f),
                        checkedFillColor = resolvedAccent,
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                        maxBlocks = 6,
                        blockSpacing = 3.dp,
                        onToggleCheckbox = onToggleCheckboxLine,
                        enableLinks = true,
                        testTagPrefix = "note_card_${note.id}",
                    )
                }
                NoteCardMenuButton(
                    noteId = note.id,
                    isCompleted = note.isCompleted,
                    menuExpanded = menuExpanded,
                    onOpenMenu = { menuExpanded = true },
                    onDismissMenu = { menuExpanded = false },
                    onToggleCompleted = onToggleCompleted,
                    onPickCategory = onPickCategory,
                    onCopy = onCopy,
                    onExportTxt = onExportTxt,
                    onDelete = onDelete,
                )
            }
        }
    }
}

@Composable
private fun NoteCardMenuButton(
    noteId: String,
    isCompleted: Boolean,
    menuExpanded: Boolean,
    onOpenMenu: () -> Unit,
    onDismissMenu: () -> Unit,
    onToggleCompleted: () -> Unit,
    onPickCategory: () -> Unit,
    onCopy: () -> Unit,
    onExportTxt: () -> Unit,
    onDelete: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    Box {
        IconButton(
            onClick = onOpenMenu,
            modifier = Modifier.size(48.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.MoreVert,
                contentDescription = "Note menu",
                tint = palette.subtext,
                modifier = Modifier.size(18.dp),
            )
        }
        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = onDismissMenu,
            containerColor = palette.card,
        ) {
            DropdownMenuItem(
                text = {
                    Text(
                        text = if (isCompleted) "Mark Active" else "Mark Completed",
                        color = palette.title,
                        fontWeight = FontWeight.SemiBold,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = if (isCompleted) Icons.Filled.RadioButtonUnchecked else Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = if (isCompleted) palette.subtext else palette.taskGreen,
                    )
                },
                onClick = { onDismissMenu(); onToggleCompleted() },
            )
            DropdownMenuItem(
                text = { Text("Category", color = palette.title, fontWeight = FontWeight.SemiBold) },
                leadingIcon = { Icon(Icons.Filled.LocalOffer, contentDescription = null, tint = palette.title) },
                onClick = { onDismissMenu(); onPickCategory() },
            )
            DropdownMenuItem(
                text = { Text("Copy", color = palette.title, fontWeight = FontWeight.SemiBold) },
                leadingIcon = { Icon(Icons.Filled.ContentCopy, contentDescription = null, tint = palette.title) },
                onClick = { onDismissMenu(); onCopy() },
            )
            DropdownMenuItem(
                text = {
                    Text(
                        text = stringResource(R.string.export_note_txt),
                        color = palette.title,
                        fontWeight = FontWeight.SemiBold,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = null,
                        tint = palette.title,
                    )
                },
                onClick = { onDismissMenu(); onExportTxt() },
                modifier = Modifier.testTag("export_note_$noteId"),
            )
            HorizontalDivider(color = palette.border)
            DropdownMenuItem(
                text = { Text("Delete", color = palette.delete, fontWeight = FontWeight.SemiBold) },
                leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null, tint = palette.delete) },
                onClick = { onDismissMenu(); onDelete() },
            )
        }
    }
}
