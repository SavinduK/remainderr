package com.example.ui.tools

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Visibility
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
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
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.DocumentFolderEntity
import com.example.data.local.DocumentVaultStore
import com.example.data.local.VaultDocumentEntity
import com.example.ui.theme.RemainderrTheme
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DocumentsScreen(
    viewModel: DocumentsViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = RemainderrTheme.palette
    val context = LocalContext.current

    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var renameFolderTarget by remember { mutableStateOf<DocumentFolderEntity?>(null) }
    var deleteFolderTarget by remember { mutableStateOf<DocumentFolderUiItem?>(null) }
    var renameDocTarget by remember { mutableStateOf<VaultDocumentEntity?>(null) }
    var moveDocTarget by remember { mutableStateOf<VaultDocumentEntity?>(null) }
    var deleteDocTarget by remember { mutableStateOf<VaultDocumentEntity?>(null) }
    var localActionError by remember { mutableStateOf<String?>(null) }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importUris(uris)
        }
    }

    BackHandler(enabled = state.previewDocument != null || state.currentFolderId != null) {
        if (state.previewDocument != null) {
            viewModel.closePreview()
        } else if (state.currentFolderId != null) {
            viewModel.navigateUp()
        }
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
                .padding(horizontal = 20.dp)
                .padding(top = 18.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                if (state.currentFolderId != null) {
                    IconButton(
                        onClick = { viewModel.navigateUp() },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("folder_navigate_up_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Navigate to parent folder",
                            tint = palette.title,
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                }
                Column {
                    Text(
                        text = state.currentFolderName ?: stringResource(R.string.documents_vault_title),
                        color = palette.title,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.5).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val usedText = DocumentVaultStore.formatFileSize(state.totalCompressedBytes)
                    val savedText = if (state.totalSavedBytes > 1024L) {
                        " • Saved ${DocumentVaultStore.formatFileSize(state.totalSavedBytes)}"
                    } else {
                        ""
                    }
                    Text(
                        text = "${state.totalDocumentsCount} ${if (state.totalDocumentsCount == 1) "file" else "files"} • $usedText$savedText",
                        color = palette.subtext,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = { showCreateFolderDialog = true },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.card)
                        .border(1.dp, palette.border, RoundedCornerShape(14.dp))
                        .testTag("create_folder_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.CreateNewFolder,
                        contentDescription = "New folder",
                        tint = palette.accent,
                        modifier = Modifier.size(21.dp),
                    )
                }

                Button(
                    onClick = {
                        filePickerLauncher.launch(DocumentVaultStore.SUPPORTED_MIME_TYPES)
                    },
                    enabled = !state.isImporting,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = Color.White,
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("upload_document_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.UploadFile,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Upload",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        // Breadcrumbs bar
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item {
                val isRoot = state.currentFolderId == null
                BreadcrumbChip(
                    label = "Vault",
                    isRoot = true,
                    isSelected = isRoot,
                    onClick = { viewModel.openFolder(null) },
                    testTag = "breadcrumb_root",
                )
            }
            itemsIndexed(state.breadcrumbs, key = { _, folder -> folder.id }) { idx, folder ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.ChevronRight,
                        contentDescription = null,
                        tint = palette.subtext,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    BreadcrumbChip(
                        label = folder.name,
                        isRoot = false,
                        isSelected = idx == state.breadcrumbs.lastIndex,
                        onClick = { viewModel.openFolder(folder.id) },
                        testTag = "breadcrumb_${folder.id}",
                    )
                }
            }
        }

        // Search box
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(palette.card)
                .border(1.dp, palette.border, RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp, vertical = 4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 40.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    tint = palette.subtext,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (state.searchQuery.isEmpty()) {
                        Text(
                            text = "Search folders, payment slips, PDFs...",
                            color = palette.subtext,
                            fontSize = 14.sp,
                        )
                    }
                    BasicTextField(
                        value = state.searchQuery,
                        onValueChange = viewModel::updateSearchQuery,
                        singleLine = true,
                        textStyle = TextStyle(color = palette.title, fontSize = 14.sp),
                        cursorBrush = SolidColor(palette.accent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("documents_search_input"),
                    )
                }
                if (state.searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { viewModel.updateSearchQuery("") },
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Clear search",
                            tint = palette.subtext,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        // Import progress
        AnimatedVisibility(visible = state.isImporting) {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = palette.card),
                border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "Compressing & saving (${state.importDoneCount}/${state.importTotalCount})...",
                        color = palette.title,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    val progress = if (state.importTotalCount > 0) {
                        state.importDoneCount.toFloat() / state.importTotalCount.toFloat()
                    } else {
                        0f
                    }
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth(),
                        color = palette.accent,
                    )
                }
            }
        }

        // Status / Error Banner
        val bannerMessage = localActionError ?: state.errorMessage ?: state.statusMessage
        val isErrorBanner = localActionError != null || state.errorMessage != null
        AnimatedVisibility(visible = !bannerMessage.isNullOrBlank()) {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isErrorBanner) palette.delete.copy(alpha = 0.12f) else palette.taskGreen.copy(alpha = 0.12f),
                ),
                border = BorderStroke(
                    1.dp,
                    if (isErrorBanner) palette.delete.copy(alpha = 0.4f) else palette.taskGreen.copy(alpha = 0.4f),
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = bannerMessage.orEmpty(),
                        color = if (isErrorBanner) palette.delete else palette.taskGreen,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = {
                            localActionError = null
                            viewModel.clearMessages()
                        },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Dismiss message",
                            tint = palette.subtext,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }

        // Main List
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (state.childFolders.isEmpty() && state.documents.isEmpty()) {
                item {
                    EmptyVaultCard(
                        isSearching = state.searchQuery.isNotBlank(),
                        isSubfolder = state.currentFolderId != null,
                        onCreateFolder = { showCreateFolderDialog = true },
                        onUpload = {
                            filePickerLauncher.launch(DocumentVaultStore.SUPPORTED_MIME_TYPES)
                        },
                    )
                }
            } else {
                if (state.childFolders.isNotEmpty()) {
                    item {
                        Text(
                            text = "FOLDERS (${state.childFolders.size})",
                            color = palette.subtext,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                        )
                    }
                    items(state.childFolders, key = { "folder_${it.folder.id}" }) { item ->
                        FolderCard(
                            item = item,
                            onOpen = { viewModel.openFolder(item.folder.id) },
                            onRename = { renameFolderTarget = item.folder },
                            onDelete = { deleteFolderTarget = item },
                        )
                    }
                }

                if (state.documents.isNotEmpty()) {
                    item {
                        Text(
                            text = "DOCUMENTS (${state.documents.size})",
                            color = palette.subtext,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .padding(top = if (state.childFolders.isNotEmpty()) 6.dp else 0.dp),
                        )
                    }
                    items(state.documents, key = { "doc_${it.document.id}" }) { item ->
                        DocumentCard(
                            item = item,
                            showFolderBadge = state.searchQuery.isNotBlank(),
                            onPreview = { viewModel.openPreview(item.document) },
                            onOpenExternal = {
                                openDocumentExternally(context, item.document)?.let { err ->
                                    localActionError = err
                                }
                            },
                            onShare = {
                                shareDocument(context, item.document)?.let { err ->
                                    localActionError = err
                                }
                            },
                            onRename = { renameDocTarget = item.document },
                            onMove = { moveDocTarget = item.document },
                            onDelete = { deleteDocTarget = item.document },
                        )
                    }
                }

                item {
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }

    // Create Folder Dialog
    if (showCreateFolderDialog) {
        TextInputDialog(
            title = "New Folder",
            label = "Folder name",
            initialValue = "",
            confirmText = "Create",
            onDismiss = { showCreateFolderDialog = false },
            onConfirm = { name ->
                showCreateFolderDialog = false
                viewModel.createFolder(name)
            },
        )
    }

    // Rename Folder Dialog
    renameFolderTarget?.let { folder ->
        TextInputDialog(
            title = "Rename Folder",
            label = "Folder name",
            initialValue = folder.name,
            confirmText = "Save",
            onDismiss = { renameFolderTarget = null },
            onConfirm = { newName ->
                renameFolderTarget = null
                viewModel.renameFolder(folder.id, newName)
            },
        )
    }

    // Delete Folder Confirm Dialog
    deleteFolderTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteFolderTarget = null },
            title = { Text("Delete \"${target.folder.name}\"?") },
            text = {
                val summary = if (target.recursiveDocCount > 0 || target.directFolderCount > 0) {
                    "This will permanently delete this folder, all subfolders, and ${target.recursiveDocCount} saved document(s) from this device and on next Google Drive sync."
                } else {
                    "Delete this empty folder from your device and Google Drive?"
                }
                Text(summary)
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val id = target.folder.id
                        deleteFolderTarget = null
                        viewModel.deleteFolder(id)
                    },
                ) {
                    Text(
                        text = stringResource(R.string.action_delete),
                        color = palette.delete,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteFolderTarget = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    // Rename Document Dialog
    renameDocTarget?.let { doc ->
        TextInputDialog(
            title = "Rename Document",
            label = "Document title",
            initialValue = doc.title,
            confirmText = "Save",
            onDismiss = { renameDocTarget = null },
            onConfirm = { newTitle ->
                renameDocTarget = null
                viewModel.renameDocument(doc.id, newTitle)
            },
        )
    }

    // Move Document Dialog
    moveDocTarget?.let { doc ->
        MoveToFolderDialog(
            docTitle = doc.title,
            currentFolderId = doc.folderId,
            options = state.moveFolderOptions,
            onDismiss = { moveDocTarget = null },
            onMove = { targetId ->
                moveDocTarget = null
                viewModel.moveDocument(doc.id, targetId)
            },
        )
    }

    // Delete Document Confirm Dialog
    deleteDocTarget?.let { doc ->
        AlertDialog(
            onDismissRequest = { deleteDocTarget = null },
            title = { Text("Delete \"${doc.title}\"?") },
            text = {
                Text("This removes the saved file from your vault and from Google Drive on next sync.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val id = doc.id
                        deleteDocTarget = null
                        viewModel.deleteDocument(id)
                    },
                ) {
                    Text(
                        text = stringResource(R.string.action_delete),
                        color = palette.delete,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteDocTarget = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    // In-App Preview Dialog
    state.previewDocument?.let { previewDoc ->
        DocumentPreviewDialog(
            document = previewDoc,
            pdfPages = state.pdfPreviewPages,
            isLoadingPdf = state.isLoadingPreview,
            onDismiss = { viewModel.closePreview() },
            onShare = {
                shareDocument(context, previewDoc)?.let { err ->
                    localActionError = err
                }
            },
            onOpenExternal = {
                openDocumentExternally(context, previewDoc)?.let { err ->
                    localActionError = err
                }
            },
        )
    }
}

@Composable
private fun BreadcrumbChip(
    label: String,
    isRoot: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    val palette = RemainderrTheme.palette
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (isSelected) palette.accent.copy(alpha = 0.14f) else palette.card)
            .border(
                1.dp,
                if (isSelected) palette.accent.copy(alpha = 0.5f) else palette.border,
                RoundedCornerShape(10.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag(testTag),
    ) {
        if (isRoot) {
            Icon(
                imageVector = Icons.Filled.Home,
                contentDescription = null,
                tint = if (isSelected) palette.accent else palette.subtext,
                modifier = Modifier.size(14.dp),
            )
        }
        Text(
            text = label,
            color = if (isSelected) palette.accent else palette.title,
            fontSize = 12.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun FolderCard(
    item: DocumentFolderUiItem,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    var menuExpanded by remember { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = palette.card),
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .testTag("folder_card_${item.folder.id}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFFF59E0B).copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Folder,
                    contentDescription = null,
                    tint = Color(0xFFF59E0B),
                    modifier = Modifier.size(24.dp),
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.folder.name,
                    color = palette.title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val infoParts = buildList {
                    if (item.directFolderCount > 0) {
                        add("${item.directFolderCount} ${if (item.directFolderCount == 1) "folder" else "folders"}")
                    }
                    add("${item.recursiveDocCount} ${if (item.recursiveDocCount == 1) "file" else "files"}")
                    if (item.recursiveSizeBytes > 0L) {
                        add(DocumentVaultStore.formatFileSize(item.recursiveSizeBytes))
                    }
                }
                Text(
                    text = infoParts.joinToString(" • "),
                    color = palette.subtext,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("folder_menu_${item.folder.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = "Folder actions",
                        tint = palette.subtext,
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("Rename Folder") },
                        leadingIcon = {
                            Icon(Icons.Filled.Edit, contentDescription = null)
                        },
                        onClick = {
                            menuExpanded = false
                            onRename()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Delete Folder", color = palette.delete) },
                        leadingIcon = {
                            Icon(Icons.Filled.Delete, contentDescription = null, tint = palette.delete)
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

@Composable
private fun DocumentCard(
    item: VaultDocumentUiItem,
    showFolderBadge: Boolean,
    onPreview: () -> Unit,
    onOpenExternal: () -> Unit,
    onShare: () -> Unit,
    onRename: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    val doc = item.document
    val isPdf = doc.mimeType.equals("application/pdf", ignoreCase = true) ||
        doc.fileName.endsWith(".pdf", ignoreCase = true)
    val isImage = doc.mimeType.startsWith("image/", ignoreCase = true)
    var menuExpanded by remember { mutableStateOf(false) }

    val typeBadgeLabel = when {
        isPdf -> "PDF"
        doc.fileName.endsWith(".png", ignoreCase = true) || doc.mimeType == "image/png" -> "PNG"
        doc.fileName.endsWith(".heic", ignoreCase = true) || doc.mimeType == "image/heic" -> "HEIC"
        doc.fileName.endsWith(".heif", ignoreCase = true) || doc.mimeType == "image/heif" -> "HEIF"
        else -> "JPG"
    }

    val dateFormatter = remember { SimpleDateFormat("MMM d, yyyy", Locale.getDefault()) }
    val dateStr = remember(doc.createdAt) { dateFormatter.format(Date(doc.createdAt)) }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = palette.card),
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPreview)
            .testTag("document_card_${doc.id}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Thumbnail / PDF icon box
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (isPdf) palette.taskRed.copy(alpha = 0.12f)
                        else palette.accent.copy(alpha = 0.12f),
                    )
                    .border(1.dp, palette.border, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                if (isImage && item.localExists) {
                    AsyncImage(
                        model = File(doc.localPath),
                        contentDescription = doc.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else if (isPdf) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Filled.PictureAsPdf,
                            contentDescription = "PDF document",
                            tint = palette.taskRed,
                            modifier = Modifier.size(22.dp),
                        )
                        if (doc.pageCount > 1) {
                            Text(
                                text = "${doc.pageCount}p",
                                color = palette.taskRed,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                } else {
                    Icon(
                        imageVector = Icons.Filled.Image,
                        contentDescription = "Image document",
                        tint = palette.accent,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = doc.title,
                    color = palette.title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = typeBadgeLabel,
                        color = if (isPdf) palette.taskRed else palette.accent,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(
                                (if (isPdf) palette.taskRed else palette.accent).copy(alpha = 0.12f),
                            )
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                    Text(
                        text = DocumentVaultStore.formatFileSize(doc.compressedSizeBytes),
                        color = palette.subtext,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    if (item.savedPercent > 0) {
                        Text(
                            text = "-${item.savedPercent}%",
                            color = palette.taskGreen,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(palette.taskGreen.copy(alpha = 0.12f))
                                .padding(horizontal = 5.dp, vertical = 2.dp),
                        )
                    }
                    Icon(
                        imageVector = if (doc.driveFileId.isNotBlank()) {
                            Icons.Filled.CloudDone
                        } else {
                            Icons.Filled.CloudUpload
                        },
                        contentDescription = if (doc.driveFileId.isNotBlank()) "Synced to Drive" else "Pending Drive sync",
                        tint = if (doc.driveFileId.isNotBlank()) palette.taskGreen else palette.subtext,
                        modifier = Modifier.size(14.dp),
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (showFolderBadge) "${item.folderPathLabel} • $dateStr" else dateStr,
                    color = palette.subtext,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("document_menu_${doc.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = "Document actions",
                        tint = palette.subtext,
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("Preview") },
                        leadingIcon = { Icon(Icons.Filled.Visibility, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onPreview()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Open Externally") },
                        leadingIcon = { Icon(Icons.Filled.OpenInNew, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onOpenExternal()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Share") },
                        leadingIcon = { Icon(Icons.Filled.Share, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onShare()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Rename") },
                        leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onRename()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Move to Folder") },
                        leadingIcon = {
                            Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = null)
                        },
                        onClick = {
                            menuExpanded = false
                            onMove()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Delete", color = palette.delete) },
                        leadingIcon = {
                            Icon(Icons.Filled.Delete, contentDescription = null, tint = palette.delete)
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

@Composable
private fun EmptyVaultCard(
    isSearching: Boolean,
    isSubfolder: Boolean,
    onCreateFolder: () -> Unit,
    onUpload: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = palette.card),
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(palette.accent.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Description,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(28.dp),
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = when {
                    isSearching -> "No matching folders or documents"
                    isSubfolder -> "This folder is empty"
                    else -> "Save your important documents"
                },
                color = palette.title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Upload PDFs, payment slips, JPG, PNG, or HEIC images. Files are automatically compressed to save space and synced to Google Drive with your folder structure.",
                color = palette.subtext,
                fontSize = 13.sp,
            )
            if (!isSearching) {
                Spacer(modifier = Modifier.height(18.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onCreateFolder,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("New Folder")
                    }
                    Button(
                        onClick = onUpload,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accent,
                            contentColor = Color.White,
                        ),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.UploadFile,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Upload Files")
                    }
                }
            }
        }
    }
}

@Composable
private fun TextInputDialog(
    title: String,
    label: String,
    initialValue: String,
    confirmText: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var value by remember(initialValue) { mutableStateOf(initialValue) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                label = { Text(label) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("vault_text_dialog_input"),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(value) },
                enabled = value.trim().isNotEmpty(),
                modifier = Modifier.testTag("vault_text_dialog_confirm"),
            ) {
                Text(confirmText, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
private fun MoveToFolderDialog(
    docTitle: String,
    currentFolderId: String?,
    options: List<MoveFolderOption>,
    onDismiss: () -> Unit,
    onMove: (String?) -> Unit,
) {
    val palette = RemainderrTheme.palette
    var selectedFolderId by remember(currentFolderId) { mutableStateOf(currentFolderId) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Move \"$docTitle\"") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                options.forEach { option ->
                    val isSelected = selectedFolderId == option.folderId
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { selectedFolderId = option.folderId }
                            .padding(
                                start = (option.depth * 14).dp,
                                top = 6.dp,
                                bottom = 6.dp,
                                end = 8.dp,
                            ),
                    ) {
                        RadioButton(
                            selected = isSelected,
                            onClick = { selectedFolderId = option.folderId },
                        )
                        Icon(
                            imageVector = if (option.folderId == null) Icons.Filled.Home else Icons.Filled.Folder,
                            contentDescription = null,
                            tint = if (option.folderId == null) palette.accent else Color(0xFFF59E0B),
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = option.label,
                            color = palette.title,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onMove(selectedFolderId) },
                enabled = selectedFolderId != currentFolderId,
            ) {
                Text("Move", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
private fun DocumentPreviewDialog(
    document: VaultDocumentEntity,
    pdfPages: List<android.graphics.Bitmap>,
    isLoadingPdf: Boolean,
    onDismiss: () -> Unit,
    onShare: () -> Unit,
    onOpenExternal: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    val isPdf = document.mimeType.equals("application/pdf", ignoreCase = true) ||
        document.fileName.endsWith(".pdf", ignoreCase = true)
    val localFileExists = remember(document.localPath) {
        document.localPath.isNotBlank() && File(document.localPath).exists()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.background)
                .statusBarsPadding(),
        ) {
            // Preview header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.card)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Close preview",
                        tint = palette.title,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = document.title,
                        color = palette.title,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val compStr = DocumentVaultStore.formatFileSize(document.compressedSizeBytes)
                    val origStr = DocumentVaultStore.formatFileSize(document.originalSizeBytes)
                    val sub = if (document.originalSizeBytes > document.compressedSizeBytes) {
                        "$compStr (compressed from $origStr)"
                    } else {
                        compStr
                    }
                    Text(
                        text = sub,
                        color = palette.subtext,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    onClick = onOpenExternal,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.OpenInNew,
                        contentDescription = "Open externally",
                        tint = palette.title,
                    )
                }
                IconButton(
                    onClick = onShare,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = "Share document",
                        tint = palette.accent,
                    )
                }
            }
            HorizontalDivider(color = palette.border)

            if (!localFileExists) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "This file has not been downloaded to local storage yet. Run Google Drive Sync or Restore in Settings to download it.",
                        color = palette.subtext,
                        fontSize = 14.sp,
                    )
                }
            } else if (isPdf) {
                if (isLoadingPdf) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = palette.accent)
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Rendering PDF pages...",
                                color = palette.subtext,
                                fontSize = 13.sp,
                            )
                        }
                    }
                } else if (pdfPages.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "Unable to render inline preview for this PDF.",
                                color = palette.subtext,
                                fontSize = 14.sp,
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(onClick = onOpenExternal) {
                                Text("Open in PDF Viewer")
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        itemsIndexed(pdfPages) { index, bmp ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.White)
                                    .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                                    .padding(8.dp),
                            ) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "PDF page ${index + 1}",
                                    contentScale = ContentScale.FillWidth,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Page ${index + 1} of ${document.pageCount}",
                                    color = Color(0xFF6B7280),
                                    fontSize = 11.sp,
                                    modifier = Modifier.align(Alignment.CenterHorizontally),
                                )
                            }
                        }
                        if (document.pageCount > pdfPages.size) {
                            item {
                                Text(
                                    text = "Showing first ${pdfPages.size} of ${document.pageCount} pages. Tap Open Externally to view all pages.",
                                    color = palette.subtext,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(vertical = 8.dp),
                                )
                            }
                        }
                    }
                }
            } else {
                // Zoomable / pannable image preview
                var scale by remember(document.id) { mutableFloatStateOf(1f) }
                var offsetX by remember(document.id) { mutableFloatStateOf(0f) }
                var offsetY by remember(document.id) { mutableFloatStateOf(0f) }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clipToBounds()
                        .pointerInput(document.id) {
                            detectTapGestures(
                                onDoubleTap = {
                                    if (scale > 1.2f) {
                                        scale = 1f
                                        offsetX = 0f
                                        offsetY = 0f
                                    } else {
                                        scale = 2.5f
                                    }
                                },
                            )
                        }
                        .pointerInput(document.id) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val newScale = (scale * zoom).coerceIn(1f, 4f)
                                scale = newScale
                                if (newScale > 1f) {
                                    offsetX += pan.x
                                    offsetY += pan.y
                                } else {
                                    offsetX = 0f
                                    offsetY = 0f
                                }
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    AsyncImage(
                        model = File(document.localPath),
                        contentDescription = document.title,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp)
                            .graphicsLayer(
                                scaleX = scale,
                                scaleY = scale,
                                translationX = offsetX,
                                translationY = offsetY,
                            ),
                    )
                }
            }
        }
    }
}

private fun openDocumentExternally(context: Context, doc: VaultDocumentEntity): String? {
    val file = File(doc.localPath)
    if (!file.exists()) return "Local file is missing. Run Google Drive Sync or Restore first."
    return runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, doc.mimeType.ifBlank { "*/*" })
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, doc.title))
        null
    }.getOrElse { err ->
        if (err is ActivityNotFoundException) {
            "No viewer app found for ${doc.mimeType}."
        } else {
            err.message ?: "Unable to open document."
        }
    }
}

private fun shareDocument(context: Context, doc: VaultDocumentEntity): String? {
    val file = File(doc.localPath)
    if (!file.exists()) return "Local file is missing. Run Google Drive Sync or Restore first."
    return runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = doc.mimeType.ifBlank { "*/*" }
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, doc.title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share ${doc.title}"))
        null
    }.getOrElse { err ->
        err.message ?: "Unable to share document."
    }
}
