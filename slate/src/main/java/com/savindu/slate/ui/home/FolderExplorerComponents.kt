package com.savindu.slate.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.savindu.slate.R
import com.savindu.slate.model.SlateFolder
import com.savindu.slate.ui.components.GlassPillButton
import com.savindu.slate.ui.components.SlateIconType
import com.savindu.slate.ui.components.SlateVectorIcon
import com.savindu.slate.ui.components.liquidGlass
import com.savindu.slate.ui.theme.LocalSlatePalette

/**
 * Liquid Glass Dialog for creating a new folder/subfolder or renaming an existing folder.
 */
@Composable
fun FolderNameGlassDialog(
    visible: Boolean,
    title: String,
    initialName: String,
    confirmLabel: String,
    inputTestTag: String,
    confirmTestTag: String,
    headerIcon: SlateIconType = SlateIconType.FOLDER_PLUS,
    placeholderLabel: String? = null,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val palette = LocalSlatePalette.current

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + scaleIn(initialScale = 0.92f),
        exit = fadeOut() + scaleOut(targetScale = 0.92f)
    ) {
        var draftName by remember(initialName, title, visible) { mutableStateOf(initialName) }
        val focusRequester = remember { FocusRequester() }

        LaunchedEffect(visible) {
            if (visible) {
                focusRequester.requestFocus()
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.14f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(min = 280.dp, max = 340.dp)
                    .liquidGlass(shape = RoundedCornerShape(32.dp), isMenu = true)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SlateVectorIcon(
                        icon = headerIcon,
                        contentDescription = null,
                        size = 22.dp,
                        tint = palette.iconTint
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = if (palette.isDark) 0.10f else 0.22f))
                        .border(1.dp, Color.White.copy(alpha = 0.45f), CircleShape)
                        .padding(horizontal = 18.dp, vertical = 12.dp)
                ) {
                    BasicTextField(
                        value = draftName,
                        onValueChange = { draftName = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = palette.textPrimary),
                        cursorBrush = SolidColor(palette.textPrimary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                onConfirm(draftName.trim())
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                            .testTag(inputTestTag),
                        decorationBox = { inner ->
                            if (draftName.isEmpty()) {
                                Text(
                                    text = placeholderLabel ?: stringResource(R.string.folder_name_placeholder),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = palette.textSecondary.copy(alpha = 0.6f)
                                )
                            }
                            inner()
                        }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)
                ) {
                    GlassPillButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("folder_dialog_cancel_button")
                    ) {
                        Text(
                            text = stringResource(R.string.cancel),
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                        )
                    }
                    GlassPillButton(
                        onClick = { onConfirm(draftName.trim()) },
                        active = true,
                        modifier = Modifier.testTag(confirmTestTag)
                    ) {
                        Text(
                            text = confirmLabel,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = palette.textPrimary,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Long-press Liquid Glass Context Menu for a Folder item in the Navigation Drawer.
 */
@Composable
fun FolderContextGlassDialog(
    folder: SlateFolder?,
    onDismiss: () -> Unit,
    onOpen: (SlateFolder) -> Unit,
    onCreateSubfolder: (SlateFolder) -> Unit,
    onMove: (SlateFolder) -> Unit,
    onRename: (SlateFolder) -> Unit,
    onDelete: (SlateFolder) -> Unit
) {
    val palette = LocalSlatePalette.current

    AnimatedVisibility(
        visible = folder != null,
        enter = fadeIn() + scaleIn(
            initialScale = 0.90f,
            animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium)
        ),
        exit = fadeOut() + scaleOut(targetScale = 0.92f)
    ) {
        if (folder != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.14f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
                    .windowInsetsPadding(WindowInsets.safeDrawing),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(min = 260.dp, max = 320.dp)
                        .liquidGlass(shape = RoundedCornerShape(32.dp), isMenu = true)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                        .padding(20.dp)
                        .testTag("folder_context_menu"),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SlateVectorIcon(
                            icon = SlateIconType.FOLDER_FILLED,
                            contentDescription = null,
                            size = 20.dp,
                            tint = folderAccentColor(folder.id)
                        )
                        Text(
                            text = folder.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    FolderContextActionRow(
                        icon = SlateIconType.FOLDER,
                        label = stringResource(R.string.open_folder),
                        tint = palette.textPrimary,
                        testTag = "folder_context_open_button",
                        onClick = { onOpen(folder) }
                    )

                    FolderContextActionRow(
                        icon = SlateIconType.FOLDER_PLUS,
                        label = stringResource(R.string.new_subfolder),
                        tint = palette.textPrimary,
                        testTag = "folder_context_subfolder_button",
                        onClick = { onCreateSubfolder(folder) }
                    )

                    FolderContextActionRow(
                        icon = SlateIconType.FOLDER_MOVE,
                        label = stringResource(R.string.move_to_folder),
                        tint = palette.textPrimary,
                        testTag = "folder_context_move_button",
                        onClick = { onMove(folder) }
                    )

                    FolderContextActionRow(
                        icon = SlateIconType.EDIT,
                        label = stringResource(R.string.rename_folder),
                        tint = palette.textPrimary,
                        testTag = "folder_context_rename_button",
                        onClick = { onRename(folder) }
                    )

                    FolderContextActionRow(
                        icon = SlateIconType.TRASH,
                        label = stringResource(R.string.delete_folder),
                        tint = Color(0xFFE11D48),
                        testTag = "folder_context_delete_button",
                        onClick = { onDelete(folder) }
                    )
                }
            }
        }
    }
}

/**
 * Liquid Glass Dialog opened by the "Manage folders" button at the bottom of the drawer:
 * lets users create root folders, add subfolders, rename, move, or delete folders in one place.
 */
@Composable
fun ManageFoldersGlassDialog(
    visible: Boolean,
    allFolders: List<SlateFolder>,
    onDismiss: () -> Unit,
    onCreateRootFolder: () -> Unit,
    onCreateSubfolder: (SlateFolder) -> Unit,
    onRenameFolder: (SlateFolder) -> Unit,
    onMoveFolder: (SlateFolder) -> Unit,
    onDeleteFolder: (SlateFolder) -> Unit
) {
    val palette = LocalSlatePalette.current
    val flattened = remember(allFolders) {
        buildFlattenedFolderEntries(allFolders, excludedRootId = null)
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + scaleIn(initialScale = 0.92f),
        exit = fadeOut() + scaleOut(targetScale = 0.92f)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.16f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(min = 304.dp, max = 380.dp)
                    .liquidGlass(shape = RoundedCornerShape(32.dp), isMenu = true)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .padding(20.dp)
                    .testTag("manage_folders_dialog"),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SlateVectorIcon(
                            icon = SlateIconType.FOLDERS_STACK,
                            contentDescription = null,
                            size = 22.dp,
                            tint = palette.iconTint
                        )
                        Text(
                            text = stringResource(R.string.manage_folders_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary
                        )
                    }

                    Box(
                        modifier = Modifier
                            .testTag("manage_folders_close_button")
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        SlateVectorIcon(
                            icon = SlateIconType.CLOSE,
                            contentDescription = stringResource(R.string.cancel),
                            size = 18.dp,
                            tint = palette.iconTint
                        )
                    }
                }

                if (flattened.isEmpty()) {
                    Text(
                        text = stringResource(R.string.no_folders_yet),
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(
                            items = flattened,
                            key = { "manage_${it.folder.id}" }
                        ) { entry ->
                            val indentDp = ((entry.depth - 1).coerceIn(0, 4) * 14).dp
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(Color.White.copy(alpha = if (palette.isDark) 0.08f else 0.16f))
                                    .border(1.dp, Color.White.copy(alpha = 0.36f), RoundedCornerShape(18.dp))
                                    .padding(start = 12.dp + indentDp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SlateVectorIcon(
                                    icon = SlateIconType.FOLDER,
                                    contentDescription = null,
                                    size = 20.dp,
                                    tint = folderAccentColor(entry.folder.id)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = entry.folder.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )

                                ManageFolderIconAction(
                                    icon = SlateIconType.FOLDER_PLUS,
                                    contentDescription = stringResource(R.string.new_subfolder),
                                    tint = palette.iconTint,
                                    testTag = "manage_subfolder_${entry.folder.id}",
                                    onClick = { onCreateSubfolder(entry.folder) }
                                )
                                ManageFolderIconAction(
                                    icon = SlateIconType.EDIT,
                                    contentDescription = stringResource(R.string.rename_folder),
                                    tint = palette.iconTint,
                                    testTag = "manage_rename_${entry.folder.id}",
                                    onClick = { onRenameFolder(entry.folder) }
                                )
                                ManageFolderIconAction(
                                    icon = SlateIconType.FOLDER_MOVE,
                                    contentDescription = stringResource(R.string.move_to_folder),
                                    tint = palette.iconTint,
                                    testTag = "manage_move_${entry.folder.id}",
                                    onClick = { onMoveFolder(entry.folder) }
                                )
                                ManageFolderIconAction(
                                    icon = SlateIconType.TRASH,
                                    contentDescription = stringResource(R.string.delete_folder),
                                    tint = Color(0xFFE11D48),
                                    testTag = "manage_delete_${entry.folder.id}",
                                    onClick = { onDeleteFolder(entry.folder) }
                                )
                            }
                        }
                    }
                }

                FolderContextActionRow(
                    icon = SlateIconType.FOLDER_PLUS,
                    label = stringResource(R.string.new_folder),
                    tint = palette.textPrimary,
                    testTag = "manage_create_root_folder_button",
                    onClick = onCreateRootFolder
                )
            }
        }
    }
}

@Composable
private fun ManageFolderIconAction(
    icon: SlateIconType,
    contentDescription: String,
    tint: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .testTag(testTag)
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        SlateVectorIcon(
            icon = icon,
            contentDescription = contentDescription,
            size = 18.dp,
            tint = tint
        )
    }
}

/**
 * Liquid Glass Dialog to move a Slate or Folder into Root or any valid destination Folder,
 * including an inline quick-create folder option.
 */
@Composable
fun MoveToFolderGlassDialog(
    visible: Boolean,
    itemTitle: String,
    allFolders: List<SlateFolder>,
    currentAssignedFolderId: String?,
    excludedSubtreeRootFolderId: String? = null,
    onDismiss: () -> Unit,
    onSelectDestination: (String?) -> Unit,
    onCreateAndMoveToFolder: (String, String?) -> Unit
) {
    val palette = LocalSlatePalette.current

    val flattenedTargets = remember(allFolders, excludedSubtreeRootFolderId) {
        buildFlattenedFolderEntries(allFolders, excludedSubtreeRootFolderId)
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + scaleIn(initialScale = 0.92f),
        exit = fadeOut() + scaleOut(targetScale = 0.92f)
    ) {
        var creatingInline by remember { mutableStateOf(false) }
        var inlineFolderName by remember { mutableStateOf("") }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.14f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(min = 288.dp, max = 352.dp)
                    .liquidGlass(shape = RoundedCornerShape(32.dp), isMenu = true)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .padding(20.dp)
                    .testTag("move_to_folder_dialog"),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.move_to_folder_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary
                    )
                    Text(
                        text = itemTitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Root destination ("Unfiled / Root")
                    item(key = "dest_root") {
                        MoveDestinationRow(
                            label = stringResource(R.string.explorer_root_slates),
                            accent = palette.iconTint,
                            depth = 0,
                            isCurrent = currentAssignedFolderId == null,
                            testTag = "move_dest_root",
                            onClick = { onSelectDestination(null) }
                        )
                    }

                    items(
                        items = flattenedTargets,
                        key = { "dest_${it.folder.id}" }
                    ) { entry ->
                        MoveDestinationRow(
                            label = entry.folder.name,
                            accent = folderAccentColor(entry.folder.id),
                            depth = entry.depth,
                            isCurrent = currentAssignedFolderId == entry.folder.id,
                            testTag = "move_dest_${entry.folder.id}",
                            onClick = { onSelectDestination(entry.folder.id) }
                        )
                    }
                }

                // Inline quick-create folder option inside Move dialog
                if (creatingInline) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = if (palette.isDark) 0.10f else 0.22f))
                                .border(1.dp, Color.White.copy(alpha = 0.45f), CircleShape)
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            BasicTextField(
                                value = inlineFolderName,
                                onValueChange = { inlineFolderName = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(color = palette.textPrimary),
                                cursorBrush = SolidColor(palette.textPrimary),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(
                                    onDone = {
                                        onCreateAndMoveToFolder(
                                            inlineFolderName.trim(),
                                            currentAssignedFolderId?.takeIf { it != excludedSubtreeRootFolderId }
                                        )
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("move_dialog_new_folder_input"),
                                decorationBox = { inner ->
                                    if (inlineFolderName.isEmpty()) {
                                        Text(
                                            text = stringResource(R.string.folder_name_placeholder),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = palette.textSecondary.copy(alpha = 0.6f)
                                        )
                                    }
                                    inner()
                                }
                            )
                        }

                        GlassPillButton(
                            onClick = {
                                onCreateAndMoveToFolder(
                                    inlineFolderName.trim(),
                                    currentAssignedFolderId?.takeIf { it != excludedSubtreeRootFolderId }
                                )
                            },
                            active = true,
                            modifier = Modifier.testTag("move_dialog_create_and_move_button")
                        ) {
                            Text(
                                text = stringResource(R.string.create_action),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                                color = palette.textPrimary,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }
                } else {
                    FolderContextActionRow(
                        icon = SlateIconType.FOLDER_PLUS,
                        label = stringResource(R.string.new_folder),
                        tint = palette.textPrimary,
                        testTag = "move_dialog_new_folder_toggle",
                        onClick = { creatingInline = true }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    GlassPillButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("move_dialog_cancel_button")
                    ) {
                        Text(
                            text = stringResource(R.string.cancel),
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp)
                        )
                    }
                }
            }
        }
    }
}

private data class FlattenedFolderEntry(
    val folder: SlateFolder,
    val depth: Int
)

private fun buildFlattenedFolderEntries(
    allFolders: List<SlateFolder>,
    excludedRootId: String?
): List<FlattenedFolderEntry> {
    val byParent = allFolders.groupBy { it.parentId }
    val result = ArrayList<FlattenedFolderEntry>(allFolders.size)
    val visited = HashSet<String>()

    fun dfs(parentId: String?, depth: Int) {
        val children = byParent[parentId]
            .orEmpty()
            .sortedWith(compareBy<SlateFolder> { it.name.lowercase() }.thenBy { it.createdAt })
        for (child in children) {
            if (child.id == excludedRootId) continue
            if (!visited.add(child.id)) continue
            result.add(FlattenedFolderEntry(child, depth))
            dfs(child.id, depth + 1)
        }
    }

    dfs(null, 1)
    return result
}

@Composable
private fun MoveDestinationRow(
    label: String,
    accent: Color,
    depth: Int,
    isCurrent: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val palette = LocalSlatePalette.current
    val indentDp = (depth.coerceAtMost(4) * 14).dp

    Row(
        modifier = Modifier
            .testTag(testTag)
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(CircleShape)
            .background(
                if (isCurrent) {
                    palette.glassBubbleActive
                } else {
                    Color.White.copy(alpha = if (palette.isDark) 0.08f else 0.16f)
                }
            )
            .border(
                width = 1.dp,
                color = Color.White.copy(alpha = if (isCurrent) 0.65f else 0.38f),
                shape = CircleShape
            )
            .clickable(onClick = onClick)
            .padding(start = 16.dp + indentDp, end = 16.dp, top = 11.dp, bottom = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SlateVectorIcon(
                icon = SlateIconType.FOLDER,
                contentDescription = null,
                size = 20.dp,
                tint = accent
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal
                ),
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (isCurrent) {
            Spacer(modifier = Modifier.width(8.dp))
            SlateVectorIcon(
                icon = SlateIconType.CHECK,
                contentDescription = null,
                size = 18.dp,
                tint = palette.iconTint
            )
        }
    }
}

@Composable
private fun FolderContextActionRow(
    icon: SlateIconType,
    label: String,
    tint: Color,
    testTag: String,
    onClick: () -> Unit
) {
    val palette = LocalSlatePalette.current
    Row(
        modifier = Modifier
            .testTag(testTag)
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = if (palette.isDark) 0.08f else 0.16f))
            .border(1.dp, Color.White.copy(alpha = 0.45f), CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SlateVectorIcon(
            icon = icon,
            contentDescription = null,
            size = 21.dp,
            tint = tint
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = tint
        )
    }
}
