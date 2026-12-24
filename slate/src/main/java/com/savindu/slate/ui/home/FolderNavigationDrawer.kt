package com.savindu.slate.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.savindu.slate.R
import com.savindu.slate.model.SlateFolder
import com.savindu.slate.ui.components.GlassCapsule
import com.savindu.slate.ui.components.GlassPillButton
import com.savindu.slate.ui.components.SlateIconType
import com.savindu.slate.ui.components.SlateVectorIcon
import com.savindu.slate.ui.components.liquidGlass
import com.savindu.slate.ui.theme.LocalSlatePalette
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Node in the flattened expandable folder tree displayed inside [FolderNavigationGlassDrawer].
 */
internal data class DrawerFolderTreeNode(
    val folder: SlateFolder,
    val depth: Int,
    val hasChildren: Boolean,
    val isExpanded: Boolean
)

/**
 * Cycle-safe depth-first traversal building the visible rows for the expandable folder tree.
 */
internal fun buildDrawerFolderTree(
    allFolders: List<SlateFolder>,
    expandedIds: Set<String>
): List<DrawerFolderTreeNode> {
    val byParent = allFolders.groupBy { it.parentId }
    val result = ArrayList<DrawerFolderTreeNode>(allFolders.size)
    val visited = HashSet<String>()

    fun dfs(parentId: String?, depth: Int) {
        val children = byParent[parentId]
            .orEmpty()
            .sortedWith(compareBy<SlateFolder> { it.name.lowercase() }.thenBy { it.createdAt })
        for (child in children) {
            if (!visited.add(child.id)) continue
            val subChildren = byParent[child.id].orEmpty()
            val hasChildren = subChildren.isNotEmpty()
            val isExpanded = hasChildren && child.id in expandedIds
            result.add(
                DrawerFolderTreeNode(
                    folder = child,
                    depth = depth,
                    hasChildren = hasChildren,
                    isExpanded = isExpanded
                )
            )
            if (isExpanded) {
                dfs(child.id, depth + 1)
            }
        }
    }

    dfs(null, 0)
    return result
}

private val FolderAccentPalette = listOf(
    Color(0xFF8B5CF6), // Violet
    Color(0xFFF43F5E), // Coral Rose
    Color(0xFF3B82F6), // Sky Blue
    Color(0xFF10B981), // Emerald
    Color(0xFFF59E0B), // Warm Amber
    Color(0xFF06B6D4), // Cyan Teal
    Color(0xFF6366F1)  // Indigo
)

internal fun folderAccentColor(folderId: String): Color {
    val idx = abs(folderId.hashCode()) % FolderAccentPalette.size
    return FolderAccentPalette[idx]
}

/**
 * Liquid Glass breadcrumb capsule shown beneath the Home header when viewing a folder:
 * `[ Home > parent > (Colored Folder Icon) Current Folder ]`
 */
@Composable
fun FolderBreadcrumbGlassBar(
    breadcrumbs: List<SlateFolder>,
    currentFolderId: String?,
    onSelectAllSlates: () -> Unit,
    onSelectFolder: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSlatePalette.current

    AnimatedVisibility(
        visible = breadcrumbs.isNotEmpty(),
        enter = fadeIn(spring(stiffness = Spring.StiffnessMedium)) +
            expandVertically(expandFrom = Alignment.Top),
        exit = fadeOut(spring(stiffness = Spring.StiffnessMedium)) +
            shrinkVertically(shrinkTowards = Alignment.Top)
    ) {
        Box(
            modifier = modifier.fillMaxWidth(),
            contentAlignment = Alignment.CenterStart
        ) {
            GlassCapsule(
                cornerRadius = 999.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("folder_breadcrumb_bar")
            ) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    // Home icon returning to All Slates
                    item(key = "crumb_home") {
                        Box(
                            modifier = Modifier
                                .testTag("breadcrumb_home_button")
                                .size(48.dp, 44.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onSelectAllSlates),
                            contentAlignment = Alignment.Center
                        ) {
                            SlateVectorIcon(
                                icon = SlateIconType.HOME,
                                contentDescription = stringResource(R.string.drawer_all_slates),
                                size = 20.dp,
                                tint = palette.textSecondary
                            )
                        }
                    }

                    items(
                        items = breadcrumbs,
                        key = { "crumb_${it.id}" }
                    ) { crumb ->
                        val isCurrent = crumb.id == currentFolderId
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            SlateVectorIcon(
                                icon = SlateIconType.CHEVRON_RIGHT,
                                contentDescription = null,
                                size = 16.dp,
                                tint = palette.textSecondary.copy(alpha = 0.72f)
                            )

                            Row(
                                modifier = Modifier
                                    .testTag("explorer_breadcrumb_${crumb.id}")
                                    .defaultMinSize(minHeight = 44.dp)
                                    .clip(CircleShape)
                                    .clickable(onClick = { onSelectFolder(crumb.id) })
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (isCurrent) {
                                    SlateVectorIcon(
                                        icon = SlateIconType.FOLDER_FILLED,
                                        contentDescription = null,
                                        size = 20.dp,
                                        tint = folderAccentColor(crumb.id)
                                    )
                                }
                                Text(
                                    text = crumb.name,
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal
                                    ),
                                    color = if (isCurrent) palette.textPrimary else palette.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 168.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Horizontal Slide-Out Liquid Glass Folder Navigation Drawer:
 * - Slides in from the left over a frosted scrim when opened via the three-line menu button.
 * - Includes primary views ("All slates", "Unfiled"), dotted glass divider, "Folders" header,
 *   an expandable/collapsible color-coded folder tree, and a bottom "Manage folders" pill button.
 */
@Composable
fun FolderNavigationGlassDrawer(
    visible: Boolean,
    allFolders: List<SlateFolder>,
    breadcrumbs: List<SlateFolder>,
    currentFolderId: String?,
    showUnfiledOnly: Boolean,
    totalSlateCount: Int,
    unfiledSlateCount: Int,
    countSlatesInFolder: (String) -> Int,
    onDismiss: () -> Unit,
    onSelectAllSlates: () -> Unit,
    onSelectUnfiledSlates: () -> Unit,
    onSelectFolder: (String) -> Unit,
    onFolderLongPress: (SlateFolder) -> Unit,
    onCreateRootFolderClick: () -> Unit,
    onManageFoldersClick: () -> Unit,
    onOpenSharedLinkClick: () -> Unit = {}
) {
    val palette = LocalSlatePalette.current
    val density = LocalDensity.current
    val dismissDragThresholdPx = with(density) { 72.dp.toPx() }

    // Track expanded parent folders in the tree; auto-expand ancestors of active folder
    // and top-level parent folders initially so nested structures are immediately clear.
    var expandedFolderIds by remember {
        mutableStateOf(
            allFolders.mapNotNull { it.parentId }.toSet()
        )
    }

    LaunchedEffect(currentFolderId, breadcrumbs) {
        if (breadcrumbs.isNotEmpty()) {
            val ancestorIds = breadcrumbs.dropLast(1).map { it.id }
            if (ancestorIds.isNotEmpty()) {
                expandedFolderIds = expandedFolderIds + ancestorIds
            }
        }
    }

    // Auto-expand any folder that newly gains children (e.g. after creating a subfolder)
    var knownParentIds by remember {
        mutableStateOf(allFolders.mapNotNull { it.parentId }.toSet())
    }
    LaunchedEffect(allFolders) {
        val currentParentIds = allFolders.mapNotNull { it.parentId }.toSet()
        val newlyBecameParents = currentParentIds - knownParentIds
        if (newlyBecameParents.isNotEmpty()) {
            expandedFolderIds = expandedFolderIds + newlyBecameParents
        }
        knownParentIds = currentParentIds
    }

    var dragOffsetX by remember(visible) { mutableFloatStateOf(0f) }
    val animatedDragX by animateFloatAsState(
        targetValue = dragOffsetX,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium),
        label = "drawerDragX"
    )

    val treeNodes = remember(allFolders, expandedFolderIds) {
        buildDrawerFolderTree(allFolders, expandedFolderIds)
    }

    // 1. Translucent Scrim Layer
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(spring(stiffness = Spring.StiffnessMediumLow)),
        exit = fadeOut(spring(stiffness = Spring.StiffnessMedium))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = if (palette.isDark) 0.46f else 0.24f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .testTag("folder_drawer_scrim")
        )
    }

    // 2. Slide-Out Left Liquid Glass Drawer Panel
    AnimatedVisibility(
        visible = visible,
        enter = slideInHorizontally(
            initialOffsetX = { fullWidth -> -fullWidth },
            animationSpec = spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow)
        ) + fadeIn(spring(stiffness = Spring.StiffnessMedium)),
        exit = slideOutHorizontally(
            targetOffsetX = { fullWidth -> -fullWidth },
            animationSpec = spring(dampingRatio = 0.92f, stiffness = Spring.StiffnessMedium)
        ) + fadeOut(spring(stiffness = Spring.StiffnessMedium))
    ) {
        val drawerShape = RoundedCornerShape(topEnd = 30.dp, bottomEnd = 30.dp)

        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.CenterStart
        ) {
            Column(
                modifier = Modifier
                    .offset { IntOffset(animatedDragX.roundToInt(), 0) }
                    .fillMaxHeight()
                    .fillMaxWidth(0.84f)
                    .widthIn(min = 282.dp, max = 340.dp)
                    .liquidGlass(shape = drawerShape, isMenu = true)
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                if (dragOffsetX < -dismissDragThresholdPx) {
                                    dragOffsetX = 0f
                                    onDismiss()
                                } else {
                                    dragOffsetX = 0f
                                }
                            },
                            onDragCancel = { dragOffsetX = 0f },
                            onHorizontalDrag = { change, dragAmount ->
                                val next = (dragOffsetX + dragAmount).coerceAtMost(0f)
                                if (next != dragOffsetX) {
                                    change.consume()
                                    dragOffsetX = next
                                }
                            }
                        )
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .testTag("folder_navigation_drawer")
            ) {
                Spacer(modifier = Modifier.height(6.dp))

                // Primary View 1: All slates
                val isAllSlatesSelected = currentFolderId == null && !showUnfiledOnly
                DrawerPrimaryNavRow(
                    icon = SlateIconType.NOTEBOOK,
                    label = stringResource(R.string.drawer_all_slates),
                    count = totalSlateCount,
                    selected = isAllSlatesSelected,
                    testTag = "drawer_all_slates_item",
                    onClick = {
                        onSelectAllSlates()
                        onDismiss()
                    }
                )

                Spacer(modifier = Modifier.height(4.dp))

                // Primary View 2: Unfiled slates
                val isUnfiledSelected = currentFolderId == null && showUnfiledOnly
                DrawerPrimaryNavRow(
                    icon = SlateIconType.FOLDER,
                    label = stringResource(R.string.drawer_unfiled_slates),
                    count = unfiledSlateCount,
                    selected = isUnfiledSelected,
                    testTag = "drawer_unfiled_slates_item",
                    onClick = {
                        onSelectUnfiledSlates()
                        onDismiss()
                    }
                )

                Spacer(modifier = Modifier.height(4.dp))

                // Primary Action: Open shared Drive link for co-editing
                DrawerPrimaryNavRow(
                    icon = SlateIconType.LINK,
                    label = stringResource(R.string.drawer_open_shared_link),
                    count = null,
                    selected = false,
                    testTag = "drawer_open_shared_link_item",
                    onClick = {
                        onDismiss()
                        onOpenSharedLinkClick()
                    }
                )

                // Dotted Horizontal Glass Divider
                val dotColor = palette.textSecondary.copy(alpha = if (palette.isDark) 0.34f else 0.28f)
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 14.dp)
                        .height(2.dp)
                ) {
                    drawLine(
                        color = dotColor,
                        start = Offset(0f, size.height * 0.5f),
                        end = Offset(size.width, size.height * 0.5f),
                        strokeWidth = 1.6.dp.toPx(),
                        cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(
                            floatArrayOf(2.dp.toPx(), 6.dp.toPx()),
                            0f
                        )
                    )
                }

                // "Folders" Section Header Row + Count + Quick Add (+)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 4.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        SlateVectorIcon(
                            icon = SlateIconType.FOLDERS_STACK,
                            contentDescription = null,
                            size = 22.dp,
                            tint = palette.iconTint
                        )
                        Text(
                            text = stringResource(R.string.drawer_folders_header),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Medium
                            ),
                            color = palette.textPrimary
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = allFolders.size.toString(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                            modifier = Modifier.padding(end = 4.dp)
                        )
                        Box(
                            modifier = Modifier
                                .testTag("drawer_add_folder_button")
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onCreateRootFolderClick),
                            contentAlignment = Alignment.Center
                        ) {
                            SlateVectorIcon(
                                icon = SlateIconType.PLUS,
                                contentDescription = stringResource(R.string.new_folder),
                                size = 20.dp,
                                tint = palette.iconTint
                            )
                        }
                    }
                }

                // Expandable Hierarchical Folder Tree
                if (treeNodes.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.no_folders_yet),
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .testTag("drawer_folder_tree_list"),
                        contentPadding = PaddingValues(vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        items(
                            items = treeNodes,
                            key = { "tree_${it.folder.id}" }
                        ) { node ->
                            val slateCount = countSlatesInFolder(node.folder.id)
                            DrawerFolderTreeRow(
                                node = node,
                                slateCount = slateCount,
                                selected = node.folder.id == currentFolderId,
                                onToggleExpand = {
                                    expandedFolderIds = if (node.folder.id in expandedFolderIds) {
                                        expandedFolderIds - node.folder.id
                                    } else {
                                        expandedFolderIds + node.folder.id
                                    }
                                },
                                onClick = {
                                    onSelectFolder(node.folder.id)
                                    onDismiss()
                                },
                                onLongPress = {
                                    onFolderLongPress(node.folder)
                                }
                            )
                        }
                    }
                }

                // Bottom "Manage folders" Liquid Glass Pill Button
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp, bottom = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    GlassPillButton(
                        onClick = onManageFoldersClick,
                        modifier = Modifier
                            .fillMaxWidth(0.84f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("drawer_manage_folders_button")
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(R.string.manage_folders),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Medium
                                ),
                                color = palette.textPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DrawerPrimaryNavRow(
    icon: SlateIconType,
    label: String,
    count: Int?,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val palette = LocalSlatePalette.current
    val rowShape = RoundedCornerShape(16.dp)

    Row(
        modifier = Modifier
            .testTag(testTag)
            .fillMaxWidth()
            .defaultMinSize(minHeight = 50.dp)
            .clip(rowShape)
            .background(if (selected) palette.glassBubbleActive else Color.Transparent)
            .then(
                if (selected) {
                    Modifier.border(
                        width = 1.dp,
                        brush = Brush.linearGradient(
                            listOf(
                                Color.White.copy(alpha = if (palette.isDark) 0.42f else 0.78f),
                                Color.White.copy(alpha = 0.14f)
                            )
                        ),
                        shape = rowShape
                    )
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SlateVectorIcon(
                icon = icon,
                contentDescription = null,
                size = 22.dp,
                tint = if (selected) palette.textPrimary else palette.iconTint
            )
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                ),
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (count != null) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary
            )
        }
    }
}

@Composable
private fun DrawerFolderTreeRow(
    node: DrawerFolderTreeNode,
    slateCount: Int,
    selected: Boolean,
    onToggleExpand: () -> Unit,
    onClick: () -> Unit,
    onLongPress: () -> Unit
) {
    val palette = LocalSlatePalette.current
    val rowShape = RoundedCornerShape(16.dp)
    val indentDp = (node.depth.coerceAtMost(5) * 20).dp
    val accent = folderAccentColor(node.folder.id)

    Row(
        modifier = Modifier
            .testTag("drawer_folder_item_${node.folder.id}")
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(rowShape)
            .background(if (selected) palette.glassBubbleActive else Color.Transparent)
            .then(
                if (selected) {
                    Modifier.border(
                        width = 1.dp,
                        brush = Brush.linearGradient(
                            listOf(
                                Color.White.copy(alpha = if (palette.isDark) 0.42f else 0.78f),
                                Color.White.copy(alpha = 0.14f)
                            )
                        ),
                        shape = rowShape
                    )
                } else {
                    Modifier
                }
            )
            .pointerInput(node.folder.id) {
                detectTapGestures(
                    onTap = { onClick() },
                    onLongPress = { onLongPress() }
                )
            }
            .padding(start = 6.dp + indentDp, end = 14.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Fixed-width chevron gutter so sibling folder icons align vertically
        if (node.hasChildren) {
            Box(
                modifier = Modifier
                    .testTag("drawer_folder_expand_${node.folder.id}")
                    .size(40.dp, 40.dp)
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onToggleExpand),
                contentAlignment = Alignment.Center
            ) {
                SlateVectorIcon(
                    icon = if (node.isExpanded) SlateIconType.CHEVRON_DOWN else SlateIconType.CHEVRON_RIGHT,
                    contentDescription = stringResource(
                        if (node.isExpanded) R.string.collapse_folder else R.string.expand_folder
                    ),
                    size = 16.dp,
                    tint = palette.textSecondary
                )
            }
        } else {
            Spacer(modifier = Modifier.width(40.dp))
        }

        Spacer(modifier = Modifier.width(2.dp))

        SlateVectorIcon(
            icon = if (selected) SlateIconType.FOLDER_FILLED else SlateIconType.FOLDER,
            contentDescription = null,
            size = 22.dp,
            tint = accent
        )

        Spacer(modifier = Modifier.width(14.dp))

        Text(
            text = node.folder.name,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                fontSize = 17.sp
            ),
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        if (slateCount > 0) {
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = slateCount.toString(),
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary
            )
        }
    }
}
