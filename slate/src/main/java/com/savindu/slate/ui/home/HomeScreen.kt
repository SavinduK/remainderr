package com.savindu.slate.ui.home

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.savindu.slate.R
import com.savindu.slate.data.SlateRepository
import com.savindu.slate.model.NoteCardColorOptions
import com.savindu.slate.model.SlateFolder
import com.savindu.slate.model.SlateMode
import com.savindu.slate.model.SlateSummary
import com.savindu.slate.model.SyncStatus
import com.savindu.slate.model.arrangeSlatesForGrid
import com.savindu.slate.model.initialRenameDraftForTitle
import com.savindu.slate.ui.components.DriveSettingsGlassSection
import com.savindu.slate.ui.components.GlassCapsule
import com.savindu.slate.ui.components.GlassCircleButton
import com.savindu.slate.ui.components.GlassPillButton
import com.savindu.slate.ui.components.ProvideLiquidGlassBackdrop
import com.savindu.slate.ui.components.SlateIconType
import com.savindu.slate.ui.components.SlateVectorIcon
import com.savindu.slate.ui.components.liquidGlass
import com.savindu.slate.ui.components.liquidGlassBackdropSource
import com.savindu.slate.ui.components.rememberLiquidGlassBackdrop
import com.savindu.slate.ui.theme.LocalSlatePalette
import com.savindu.slate.viewmodel.HomeUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
    uiState: HomeUiState,
    repository: SlateRepository,
    onHomeReturned: () -> Unit,
    onPullToRefresh: () -> Unit,
    onCreateNew: () -> Unit,
    onCreateNewNote: () -> Unit = {},
    onOpenSlate: (SlateSummary) -> Unit,
    onRenameSlate: (String, String) -> Unit,
    onDeleteSlate: (String) -> Unit,
    onOpenFolder: (String?) -> Unit,
    onOpenUnfiledSlates: () -> Unit = {},
    onNavigateUpFolder: () -> Unit,
    onCreateFolder: (String, String?, ((SlateFolder) -> Unit)?) -> Unit,
    onRenameFolder: (String, String) -> Unit,
    onMoveFolder: (String, String?) -> Unit,
    onDeleteFolder: (String) -> Unit,
    onMoveSlateToFolder: (String, String?) -> Unit,
    onToggleDarkMode: () -> Unit,
    onToggleHandDraw: () -> Unit,
    onToggleSPenHoldToErase: () -> Unit = {},
    onToggleHorizontalToolbar: () -> Unit = {},
    onSignInDrive: () -> Unit,
    onSyncNow: () -> Unit,
    onSignOutDrive: () -> Unit,
    onToggleSlateBackup: (String) -> Unit = {},
    onChangeSlateColor: (String, Long) -> Unit = { _, _ -> },
    onOpenSharedDriveLink: (String) -> Unit = {}
) {
    val palette = LocalSlatePalette.current
    val density = LocalDensity.current
    val backdropState = rememberLiquidGlassBackdrop()

    var isFolderDrawerOpen by remember { mutableStateOf(false) }
    var showSettingsDropdown by remember { mutableStateOf(false) }
    var showNewMenu by remember { mutableStateOf(false) }
    var contextMenuSlate by remember { mutableStateOf<SlateSummary?>(null) }
    var renameDialogSlate by remember { mutableStateOf<SlateSummary?>(null) }
    var moveDialogSlate by remember { mutableStateOf<SlateSummary?>(null) }
    var colorPickerSlate by remember { mutableStateOf<SlateSummary?>(null) }

    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var createFolderParentId by remember { mutableStateOf<String?>(null) }
    var showManageFoldersDialog by remember { mutableStateOf(false) }
    var showOpenSharedLinkDialog by remember { mutableStateOf(false) }
    var contextMenuFolder by remember { mutableStateOf<SlateFolder?>(null) }
    var renameDialogFolder by remember { mutableStateOf<SlateFolder?>(null) }
    var moveDialogFolder by remember { mutableStateOf<SlateFolder?>(null) }

    val hasModalOverlay = isFolderDrawerOpen ||
        showSettingsDropdown ||
        showNewMenu ||
        contextMenuSlate != null ||
        renameDialogSlate != null ||
        moveDialogSlate != null ||
        colorPickerSlate != null ||
        showCreateFolderDialog ||
        showManageFoldersDialog ||
        showOpenSharedLinkDialog ||
        contextMenuFolder != null ||
        renameDialogFolder != null ||
        moveDialogFolder != null

    BackHandler(enabled = hasModalOverlay || uiState.currentFolderId != null || uiState.showUnfiledOnly) {
        when {
            colorPickerSlate != null -> colorPickerSlate = null
            moveDialogSlate != null -> moveDialogSlate = null
            moveDialogFolder != null -> moveDialogFolder = null
            renameDialogSlate != null -> renameDialogSlate = null
            renameDialogFolder != null -> renameDialogFolder = null
            showCreateFolderDialog -> showCreateFolderDialog = false
            showOpenSharedLinkDialog -> showOpenSharedLinkDialog = false
            contextMenuSlate != null -> contextMenuSlate = null
            contextMenuFolder != null -> contextMenuFolder = null
            showManageFoldersDialog -> showManageFoldersDialog = false
            showNewMenu -> showNewMenu = false
            showSettingsDropdown -> showSettingsDropdown = false
            isFolderDrawerOpen -> isFolderDrawerOpen = false
            uiState.currentFolderId != null || uiState.showUnfiledOnly -> onNavigateUpFolder()
        }
    }

    // Trigger Drive & local slate reconciliation whenever HomeScreen enters/returns to foreground
    LaunchedEffect(Unit) {
        onHomeReturned()
    }

    // Lightweight custom Liquid Glass Pull-to-Refresh state
    val pullTriggerPx = with(density) { 78.dp.toPx() }
    val maxPullPx = with(density) { 128.dp.toPx() }
    var rawPullOffsetPx by remember { mutableFloatStateOf(0f) }
    val isRefreshingNow = uiState.isPullRefreshing || uiState.driveSync.status == SyncStatus.SYNCING
    val currentRefreshing by rememberUpdatedState(isRefreshingNow)
    val currentOnPullRefresh by rememberUpdatedState(onPullToRefresh)

    LaunchedEffect(uiState.isPullRefreshing) {
        if (!uiState.isPullRefreshing) {
            rawPullOffsetPx = 0f
        }
    }

    val pullNestedScroll = remember(pullTriggerPx, maxPullPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                // Consume upward scroll first when user pushed down & now drags back up
                if (source == NestedScrollSource.UserInput && available.y < 0f && rawPullOffsetPx > 0f) {
                    val consumedY = available.y.coerceAtLeast(-rawPullOffsetPx)
                    rawPullOffsetPx = (rawPullOffsetPx + consumedY).coerceAtLeast(0f)
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (source == NestedScrollSource.UserInput && available.y > 0f && !currentRefreshing) {
                    rawPullOffsetPx = (rawPullOffsetPx + available.y * 0.52f).coerceAtMost(maxPullPx)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (rawPullOffsetPx >= pullTriggerPx && !currentRefreshing) {
                    rawPullOffsetPx = pullTriggerPx * 0.72f
                    currentOnPullRefresh()
                } else {
                    rawPullOffsetPx = 0f
                }
                return Velocity.Zero
            }
        }
    }

    val animatedPullPx by animateFloatAsState(
        targetValue = if (uiState.isPullRefreshing) pullTriggerPx * 0.72f else rawPullOffsetPx,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
        label = "homePullOffset"
    )

    ProvideLiquidGlassBackdrop(backdropState = backdropState) {
        Box(modifier = Modifier.fillMaxSize()) {
            // 1. Live Backdrop Layer: Gradient + Atmospheric Light Orbs so Liquid Glass cards,
            // buttons, and dropdowns genuinely blur & saturate the vivid background behind them!
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .liquidGlassBackdropSource(backdropState)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(palette.homeBackgroundTop, palette.homeBackgroundBottom)
                        )
                    )
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                palette.accentGlow.copy(alpha = if (palette.isDark) 0.22f else 0.16f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.85f, size.height * 0.14f),
                            radius = size.minDimension * 0.68f
                        ),
                        center = Offset(size.width * 0.85f, size.height * 0.14f),
                        radius = size.minDimension * 0.68f
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFF8B5CF6).copy(alpha = if (palette.isDark) 0.16f else 0.11f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.14f, size.height * 0.78f),
                            radius = size.minDimension * 0.58f
                        ),
                        center = Offset(size.width * 0.14f, size.height * 0.78f),
                        radius = size.minDimension * 0.58f
                    )
                }
            }

            // 2. Foreground Content (Header with Settings Button, Pull-to-Refresh 2-Column Glass Grid, Floating "New" Pill)
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val columns = if (maxWidth >= 840.dp) 3 else 2
                val headerFontSize = if (maxWidth < 410.dp) 36.sp else 44.sp

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.statusBars)
                ) {
                    val breadcrumbs = remember(uiState.folders, uiState.currentFolderId) {
                        uiState.breadcrumbPath()
                    }
                    val displayedSlates = remember(
                        uiState.slates,
                        uiState.currentFolderId,
                        uiState.showUnfiledOnly
                    ) {
                        uiState.displayedSlates
                    }

                    // Header: Three-line Drawer Menu Button + "Slates" Title + Settings Button
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            GlassCircleButton(
                                icon = SlateIconType.MENU,
                                contentDescription = stringResource(R.string.action_open_drawer),
                                onClick = {
                                    showSettingsDropdown = false
                                    isFolderDrawerOpen = true
                                },
                                size = 56.dp,
                                iconSize = 28.dp,
                                active = isFolderDrawerOpen,
                                testTagName = "home_drawer_menu_button"
                            )

                            Spacer(modifier = Modifier.width(14.dp))

                            Text(
                                text = stringResource(R.string.home_title),
                                style = MaterialTheme.typography.displayLarge.copy(
                                    fontWeight = FontWeight.Light,
                                    fontSize = headerFontSize
                                ),
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("home_title_text")
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        GlassCircleButton(
                            icon = SlateIconType.SETTINGS,
                            contentDescription = stringResource(R.string.action_settings),
                            onClick = { showSettingsDropdown = !showSettingsDropdown },
                            size = 48.dp,
                            iconSize = 24.dp,
                            active = showSettingsDropdown,
                            testTagName = "home_settings_button"
                        )
                    }

                    // Breadcrumb capsule below header when viewing a folder (Home > parent > Current Folder)
                    FolderBreadcrumbGlassBar(
                        breadcrumbs = breadcrumbs,
                        currentFolderId = uiState.currentFolderId,
                        onSelectAllSlates = { onOpenFolder(null) },
                        onSelectFolder = { folderId -> onOpenFolder(folderId) },
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp)
                    )

                    // Pull-to-Refresh Container wrapping Empty State & Grid
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .nestedScroll(pullNestedScroll)
                    ) {
                        val contentOffsetY = (animatedPullPx * 0.55f).roundToInt()

                        if (!uiState.isLoading && displayedSlates.isEmpty()) {
                            EmptySlatesView(
                                isInsideFolder = uiState.currentFolderId != null || uiState.showUnfiledOnly,
                                onCreateFirst = { showNewMenu = true },
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .offset { IntOffset(0, contentOffsetY) }
                            )
                        } else {
                            val arrangedSlates = remember(displayedSlates, columns) {
                                arrangeSlatesForGrid(displayedSlates, columns)
                            }
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(columns),
                                contentPadding = PaddingValues(
                                    start = 20.dp,
                                    end = 20.dp,
                                    top = 4.dp,
                                    bottom = 120.dp
                                ),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .offset { IntOffset(0, contentOffsetY) }
                                    .testTag("slates_grid")
                            ) {
                                items(
                                    items = arrangedSlates,
                                    key = { it.id },
                                    span = { slate ->
                                        GridItemSpan(if (slate.mode == SlateMode.NOTE) maxLineSpan else 1)
                                    }
                                ) { slate ->
                                    SlateGridGlassCard(
                                        slate = slate,
                                        repository = repository,
                                        onClick = { onOpenSlate(slate) },
                                        onLongPress = { contextMenuSlate = slate },
                                        onToggleBackup = { onToggleSlateBackup(slate.id) }
                                    )
                                }
                            }
                        }

                        // Liquid Glass Pull-to-Refresh Pill Indicator
                        if (animatedPullPx > 6f || uiState.isPullRefreshing) {
                            val pullFraction = (animatedPullPx / pullTriggerPx).coerceIn(0f, 1.2f)
                            val spinTransition = rememberInfiniteTransition(label = "pullSyncSpin")
                            val spinAngle by spinTransition.animateFloat(
                                initialValue = 0f,
                                targetValue = 360f,
                                animationSpec = infiniteRepeatable(
                                    animation = tween(durationMillis = 1000, easing = LinearEasing),
                                    repeatMode = RepeatMode.Restart
                                ),
                                label = "pullSyncAngle"
                            )

                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(top = 6.dp)
                                    .graphicsLayer {
                                        alpha = (pullFraction * 1.25f).coerceIn(0f, 1f)
                                        val s = (0.85f + 0.15f * pullFraction.coerceAtMost(1f))
                                        scaleX = s
                                        scaleY = s
                                    }
                            ) {
                                GlassCapsule(
                                    cornerRadius = 999.dp,
                                    modifier = Modifier.testTag("pull_to_refresh_indicator")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        SlateVectorIcon(
                                            icon = SlateIconType.SYNC_ARROWS,
                                            contentDescription = null,
                                            size = 16.dp,
                                            tint = palette.iconTint,
                                            modifier = Modifier.graphicsLayer {
                                                rotationZ = if (uiState.isPullRefreshing) {
                                                    spinAngle
                                                } else {
                                                    pullFraction * 180f
                                                }
                                            }
                                        )
                                        Text(
                                            text = when {
                                                uiState.isPullRefreshing -> stringResource(R.string.sync_status_syncing)
                                                rawPullOffsetPx >= pullTriggerPx -> stringResource(R.string.release_to_sync)
                                                else -> stringResource(R.string.pull_to_sync)
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            color = palette.textPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Subtle Liquid Glass Status / Error Toast on HomeScreen
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(horizontal = 24.dp, vertical = 92.dp)
                ) {
                    AnimatedVisibility(
                        visible = uiState.toastMessage != null,
                        enter = fadeIn() + scaleIn(initialScale = 0.90f),
                        exit = fadeOut() + scaleOut(targetScale = 0.90f)
                    ) {
                        GlassCapsule(
                            cornerRadius = 24.dp,
                            modifier = Modifier
                                .widthIn(max = 360.dp)
                                .testTag("home_glass_toast")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SlateVectorIcon(
                                    icon = SlateIconType.CLOUD_SYNC,
                                    contentDescription = null,
                                    size = 16.dp,
                                    tint = palette.iconTint
                                )
                                Text(
                                    text = uiState.toastMessage.orEmpty(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = palette.textPrimary,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Dismiss scrim when speed-dial "New" menu is expanded
                if (showNewMenu) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { showNewMenu = false }
                            )
                    )
                }

                // Floating Liquid Glass "New" speed dial (Text Note for small screens + Drawing Slate)
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(end = 24.dp, bottom = 24.dp),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AnimatedVisibility(
                        visible = showNewMenu,
                        enter = fadeIn(spring(stiffness = Spring.StiffnessMedium)) +
                            scaleIn(
                                initialScale = 0.88f,
                                transformOrigin = TransformOrigin(0.92f, 1f),
                                animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)
                            ),
                        exit = fadeOut(spring(stiffness = Spring.StiffnessMedium)) +
                            scaleOut(
                                targetScale = 0.90f,
                                transformOrigin = TransformOrigin(0.92f, 1f)
                            )
                    ) {
                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            GlassPillButton(
                                onClick = {
                                    showNewMenu = false
                                    onCreateNewNote()
                                },
                                isMenu = true,
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("home_new_note_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    SlateVectorIcon(
                                        icon = SlateIconType.NOTE_TEXT,
                                        contentDescription = null,
                                        size = 20.dp,
                                        tint = palette.accentGlow
                                    )
                                    Text(
                                        text = stringResource(R.string.new_note_option),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Medium
                                        ),
                                        color = palette.textPrimary
                                    )
                                }
                            }

                            GlassPillButton(
                                onClick = {
                                    showNewMenu = false
                                    onCreateNew()
                                },
                                isMenu = true,
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("home_new_slate_option_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    SlateVectorIcon(
                                        icon = SlateIconType.PEN,
                                        contentDescription = null,
                                        size = 20.dp,
                                        tint = palette.iconTint
                                    )
                                    Text(
                                        text = stringResource(R.string.new_slate_option),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Medium
                                        ),
                                        color = palette.textPrimary
                                    )
                                }
                            }
                        }
                    }

                    GlassPillButton(
                        onClick = { showNewMenu = !showNewMenu },
                        active = showNewMenu,
                        modifier = Modifier.testTag("home_new_slate_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SlateVectorIcon(
                                icon = if (showNewMenu) SlateIconType.CLOSE else SlateIconType.PLUS,
                                contentDescription = null,
                                size = 23.dp,
                                tint = palette.iconTint
                            )
                            Text(
                                text = stringResource(R.string.new_slate),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Medium,
                                    letterSpacing = 0.3.sp
                                ),
                                color = palette.textPrimary
                            )
                        }
                    }
                }
            }

            // 3. Top-Right Liquid Glass Settings Dropdown (includes Google Drive Sync, Account, Sign Out & Scope Toggle)
            if (showSettingsDropdown) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { showSettingsDropdown = false }
                        )
                )
            }

            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(top = 74.dp, end = 20.dp, start = 20.dp)
            ) {
                AnimatedVisibility(
                    visible = showSettingsDropdown,
                    enter = fadeIn(spring(stiffness = Spring.StiffnessMedium)) +
                        scaleIn(
                            initialScale = 0.88f,
                            transformOrigin = TransformOrigin(0.9f, 0f),
                            animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow)
                        ) +
                        expandVertically(expandFrom = Alignment.Top),
                    exit = fadeOut(spring(stiffness = Spring.StiffnessMedium)) +
                        scaleOut(
                            targetScale = 0.90f,
                            transformOrigin = TransformOrigin(0.9f, 0f)
                        ) +
                        shrinkVertically(shrinkTowards = Alignment.Top)
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(min = 278.dp, max = 336.dp)
                            .liquidGlass(shape = RoundedCornerShape(28.dp), isMenu = true)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {}
                            )
                            .verticalScroll(rememberScrollState())
                            .padding(14.dp)
                            .testTag("home_settings_dropdown"),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        DriveSettingsGlassSection(
                            driveState = uiState.driveSync,
                            onSignInClick = onSignInDrive,
                            onSyncNowClick = onSyncNow,
                            onSignOutClick = onSignOutDrive
                        )

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(Color.White.copy(alpha = if (palette.isDark) 0.16f else 0.36f))
                        )

                        val handDrawLabel = if (uiState.handDrawEnabled) {
                            stringResource(R.string.turn_off_hand_draw)
                        } else {
                            stringResource(R.string.turn_on_hand_draw)
                        }

                        GlassContextActionPill(
                            icon = SlateIconType.HAND,
                            label = handDrawLabel,
                            tint = palette.textPrimary,
                            isActive = uiState.handDrawEnabled,
                            testTag = "settings_hand_draw_toggle",
                            onClick = {
                                onToggleHandDraw()
                                showSettingsDropdown = false
                            }
                        )

                        if (uiState.isSamsungDevice) {
                            SPenHoldEraseSettingsPill(
                                enabled = uiState.sPenHoldToErase,
                                onClick = onToggleSPenHoldToErase
                            )
                        }

                        HorizontalToolbarSettingsPill(
                            enabled = uiState.showHorizontalToolbar,
                            onClick = onToggleHorizontalToolbar
                        )

                        GlassContextActionPill(
                            icon = if (uiState.darkMode) SlateIconType.SUN else SlateIconType.MOON,
                            label = if (uiState.darkMode) {
                                stringResource(R.string.switch_to_light_mode)
                            } else {
                                stringResource(R.string.switch_to_dark_mode)
                            },
                            tint = palette.textPrimary,
                            testTag = "theme_toggle_button",
                            onClick = {
                                onToggleDarkMode()
                                showSettingsDropdown = false
                            }
                        )
                    }
                }
            }

            // 4. Long-press Liquid Glass Context Menu (Share Slate / Rename / Delete)
            AnimatedVisibility(
                visible = contextMenuSlate != null,
                enter = fadeIn() + scaleIn(
                    initialScale = 0.90f,
                    animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium)
                ),
                exit = fadeOut() + scaleOut(targetScale = 0.92f)
            ) {
                val targetSlate = contextMenuSlate
                if (targetSlate != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.08f))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { contextMenuSlate = null }
                            )
                            .windowInsetsPadding(WindowInsets.safeDrawing),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            modifier = Modifier
                                .widthIn(min = 250.dp, max = 310.dp)
                                .liquidGlass(shape = RoundedCornerShape(32.dp), isMenu = true)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = {}
                                )
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (targetSlate.mode != SlateMode.NOTE) {
                                Text(
                                    text = targetSlate.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }

                            GlassContextActionPill(
                                icon = SlateIconType.PALETTE,
                                label = stringResource(R.string.change_note_color),
                                tint = palette.textPrimary,
                                testTag = "context_change_color_button",
                                onClick = {
                                    contextMenuSlate = null
                                    colorPickerSlate = targetSlate
                                }
                            )

                            GlassContextActionPill(
                                icon = SlateIconType.FOLDER_MOVE,
                                label = stringResource(R.string.move_to_folder),
                                tint = palette.textPrimary,
                                testTag = "context_move_folder_button",
                                onClick = {
                                    contextMenuSlate = null
                                    moveDialogSlate = targetSlate
                                }
                            )

                            if (targetSlate.mode != SlateMode.NOTE) {
                                GlassContextActionPill(
                                    icon = SlateIconType.EDIT,
                                    label = stringResource(R.string.rename_slate),
                                    tint = palette.textPrimary,
                                    testTag = "context_rename_button",
                                    onClick = {
                                        contextMenuSlate = null
                                        renameDialogSlate = targetSlate
                                    }
                                )
                            }

                            GlassContextActionPill(
                                icon = if (targetSlate.backupEnabled) SlateIconType.CLOUD_OFF else SlateIconType.CLOUD_DONE,
                                label = if (targetSlate.backupEnabled) {
                                    stringResource(R.string.turn_off_backup)
                                } else {
                                    stringResource(R.string.turn_on_backup)
                                },
                                tint = palette.textPrimary,
                                testTag = "context_backup_toggle_button",
                                onClick = {
                                    val sId = targetSlate.id
                                    contextMenuSlate = null
                                    onToggleSlateBackup(sId)
                                }
                            )

                            GlassContextActionPill(
                                icon = SlateIconType.TRASH,
                                label = stringResource(R.string.delete_slate),
                                tint = Color(0xFFE11D48),
                                testTag = "context_delete_button",
                                onClick = {
                                    val idToDelete = targetSlate.id
                                    contextMenuSlate = null
                                    onDeleteSlate(idToDelete)
                                }
                            )
                        }
                    }
                }
            }

            // 4-color. Text Note Card Color Picker Dialog
            NoteColorPickerGlassDialog(
                slate = colorPickerSlate,
                onDismiss = { colorPickerSlate = null },
                onSelectColor = { colorArgb ->
                    val target = colorPickerSlate
                    colorPickerSlate = null
                    if (target != null) {
                        onChangeSlateColor(target.id, colorArgb)
                    }
                }
            )

            // 4a. Slide-Out Left Horizontal Liquid Glass Folder Drawer
            val drawerBreadcrumbs = remember(uiState.folders, uiState.currentFolderId) {
                uiState.breadcrumbPath()
            }
            FolderNavigationGlassDrawer(
                visible = isFolderDrawerOpen,
                allFolders = uiState.folders,
                breadcrumbs = drawerBreadcrumbs,
                currentFolderId = uiState.currentFolderId,
                showUnfiledOnly = uiState.showUnfiledOnly,
                totalSlateCount = uiState.slates.size,
                unfiledSlateCount = uiState.unfiledSlateCount,
                countSlatesInFolder = { folderId -> uiState.countSlatesInFolderTree(folderId) },
                onDismiss = { isFolderDrawerOpen = false },
                onSelectAllSlates = { onOpenFolder(null) },
                onSelectUnfiledSlates = onOpenUnfiledSlates,
                onSelectFolder = { folderId -> onOpenFolder(folderId) },
                onFolderLongPress = { folder -> contextMenuFolder = folder },
                onCreateRootFolderClick = {
                    createFolderParentId = null
                    showCreateFolderDialog = true
                },
                onManageFoldersClick = {
                    showManageFoldersDialog = true
                },
                onOpenSharedLinkClick = {
                    showOpenSharedLinkDialog = true
                }
            )

            FolderNameGlassDialog(
                visible = showOpenSharedLinkDialog,
                title = stringResource(R.string.open_shared_link_title),
                initialName = "",
                confirmLabel = stringResource(R.string.open_action),
                headerIcon = SlateIconType.LINK,
                placeholderLabel = stringResource(R.string.open_shared_link_placeholder),
                inputTestTag = "open_shared_link_input",
                confirmTestTag = "open_shared_link_confirm_button",
                onDismiss = { showOpenSharedLinkDialog = false },
                onConfirm = { linkText ->
                    showOpenSharedLinkDialog = false
                    onOpenSharedDriveLink(linkText)
                }
            )

            // 4b. Manage Folders Sheet, Folder Context Menu, Create/Rename Folder Dialogs & Move-to-Folder Dialogs
            ManageFoldersGlassDialog(
                visible = showManageFoldersDialog,
                allFolders = uiState.folders,
                onDismiss = { showManageFoldersDialog = false },
                onCreateRootFolder = {
                    createFolderParentId = null
                    showCreateFolderDialog = true
                },
                onCreateSubfolder = { parentFolder ->
                    createFolderParentId = parentFolder.id
                    showCreateFolderDialog = true
                },
                onRenameFolder = { folder ->
                    renameDialogFolder = folder
                },
                onMoveFolder = { folder ->
                    moveDialogFolder = folder
                },
                onDeleteFolder = { folder ->
                    onDeleteFolder(folder.id)
                }
            )

            FolderNameGlassDialog(
                visible = showCreateFolderDialog,
                title = stringResource(
                    if (createFolderParentId != null) R.string.create_subfolder_title
                    else R.string.create_folder_title
                ),
                initialName = "",
                confirmLabel = stringResource(R.string.create_action),
                inputTestTag = "create_folder_input",
                confirmTestTag = "create_folder_confirm_button",
                onDismiss = {
                    showCreateFolderDialog = false
                    createFolderParentId = null
                },
                onConfirm = { folderName ->
                    val targetParent = createFolderParentId
                    showCreateFolderDialog = false
                    createFolderParentId = null
                    onCreateFolder(folderName, targetParent, null)
                }
            )

            FolderNameGlassDialog(
                visible = renameDialogFolder != null,
                title = stringResource(R.string.rename_folder),
                initialName = renameDialogFolder?.name.orEmpty(),
                confirmLabel = stringResource(R.string.save),
                inputTestTag = "rename_folder_input",
                confirmTestTag = "rename_folder_confirm_button",
                onDismiss = { renameDialogFolder = null },
                onConfirm = { newName ->
                    val target = renameDialogFolder
                    renameDialogFolder = null
                    if (target != null) {
                        onRenameFolder(target.id, newName)
                    }
                }
            )

            FolderContextGlassDialog(
                folder = contextMenuFolder,
                onDismiss = { contextMenuFolder = null },
                onOpen = { folder ->
                    contextMenuFolder = null
                    isFolderDrawerOpen = false
                    onOpenFolder(folder.id)
                },
                onCreateSubfolder = { folder ->
                    contextMenuFolder = null
                    createFolderParentId = folder.id
                    showCreateFolderDialog = true
                },
                onMove = { folder ->
                    contextMenuFolder = null
                    moveDialogFolder = folder
                },
                onRename = { folder ->
                    contextMenuFolder = null
                    renameDialogFolder = folder
                },
                onDelete = { folder ->
                    contextMenuFolder = null
                    onDeleteFolder(folder.id)
                }
            )

            MoveToFolderGlassDialog(
                visible = moveDialogSlate != null,
                itemTitle = if (moveDialogSlate?.mode == SlateMode.NOTE) {
                    stringResource(R.string.note_badge_label)
                } else {
                    moveDialogSlate?.title.orEmpty()
                },
                allFolders = uiState.folders,
                currentAssignedFolderId = moveDialogSlate?.folderId,
                excludedSubtreeRootFolderId = null,
                onDismiss = { moveDialogSlate = null },
                onSelectDestination = { targetFolderId ->
                    val slate = moveDialogSlate
                    moveDialogSlate = null
                    if (slate != null) {
                        onMoveSlateToFolder(slate.id, targetFolderId)
                    }
                },
                onCreateAndMoveToFolder = { newFolderName, parentFolderId ->
                    val slate = moveDialogSlate
                    moveDialogSlate = null
                    if (slate != null) {
                        onCreateFolder(newFolderName, parentFolderId ?: uiState.currentFolderId) { createdFolder ->
                            onMoveSlateToFolder(slate.id, createdFolder.id)
                        }
                    }
                }
            )

            MoveToFolderGlassDialog(
                visible = moveDialogFolder != null,
                itemTitle = moveDialogFolder?.name.orEmpty(),
                allFolders = uiState.folders,
                currentAssignedFolderId = moveDialogFolder?.parentId,
                excludedSubtreeRootFolderId = moveDialogFolder?.id,
                onDismiss = { moveDialogFolder = null },
                onSelectDestination = { targetParentId ->
                    val folder = moveDialogFolder
                    moveDialogFolder = null
                    if (folder != null) {
                        onMoveFolder(folder.id, targetParentId)
                    }
                },
                onCreateAndMoveToFolder = { newFolderName, parentFolderId ->
                    val folder = moveDialogFolder
                    moveDialogFolder = null
                    if (folder != null) {
                        onCreateFolder(newFolderName, parentFolderId) { createdFolder ->
                            onMoveFolder(folder.id, createdFolder.id)
                        }
                    }
                }
            )

            // 5. Rename Glass Popover Dialog
            AnimatedVisibility(
                visible = renameDialogSlate != null,
                enter = fadeIn() + scaleIn(initialScale = 0.92f),
                exit = fadeOut() + scaleOut(targetScale = 0.92f)
            ) {
                val targetSlate = renameDialogSlate
                if (targetSlate != null) {
                    var draftName by remember(targetSlate.id) {
                        mutableStateOf(initialRenameDraftForTitle(targetSlate.title))
                    }
                    val focusRequester = remember { FocusRequester() }
                    val renamePlaceholder = stringResource(R.string.rename_slate_placeholder)

                    LaunchedEffect(targetSlate.id) {
                        focusRequester.requestFocus()
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.08f))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { renameDialogSlate = null }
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
                            Text(
                                text = stringResource(R.string.rename_slate),
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.textPrimary
                            )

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
                                            onRenameSlate(targetSlate.id, draftName)
                                            renameDialogSlate = null
                                        }
                                    ),
                                    decorationBox = { innerTextField ->
                                        Box(contentAlignment = Alignment.CenterStart) {
                                            if (draftName.isEmpty()) {
                                                Text(
                                                    text = renamePlaceholder,
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    color = palette.textSecondary.copy(alpha = 0.58f),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            innerTextField()
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .focusRequester(focusRequester)
                                        .testTag("rename_dialog_input")
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)
                            ) {
                                GlassPillButton(
                                    onClick = { renameDialogSlate = null },
                                    modifier = Modifier.testTag("rename_cancel_button")
                                ) {
                                    Text(
                                        text = stringResource(R.string.cancel),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = palette.textSecondary,
                                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                                    )
                                }
                                GlassPillButton(
                                    onClick = {
                                        onRenameSlate(targetSlate.id, draftName)
                                        renameDialogSlate = null
                                    },
                                    active = true,
                                    modifier = Modifier.testTag("rename_save_button")
                                ) {
                                    Text(
                                        text = stringResource(R.string.save),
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
        }
    }
}

@Composable
private fun SPenHoldEraseSettingsPill(
    enabled: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalSlatePalette.current
    val pillShape = RoundedCornerShape(22.dp)

    Row(
        modifier = Modifier
            .testTag("settings_spen_hold_erase_toggle")
            .fillMaxWidth()
            .defaultMinSize(minHeight = 52.dp)
            .clip(pillShape)
            .background(
                if (enabled) {
                    palette.glassBubbleActive
                } else {
                    Color.White.copy(alpha = if (palette.isDark) 0.08f else 0.16f)
                }
            )
            .border(1.dp, Color.White.copy(alpha = 0.45f), pillShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SlateVectorIcon(
            icon = SlateIconType.SPEN_BUTTON,
            contentDescription = null,
            size = 22.dp,
            tint = palette.textPrimary
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = stringResource(R.string.spen_button_title),
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = palette.textPrimary
            )
            Text(
                text = stringResource(R.string.spen_hold_to_erase_sub),
                style = MaterialTheme.typography.labelSmall,
                color = palette.textSecondary
            )
        }

        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(
                    if (enabled) {
                        palette.accentGlow.copy(alpha = if (palette.isDark) 0.34f else 0.24f)
                    } else {
                        Color.White.copy(alpha = if (palette.isDark) 0.10f else 0.22f)
                    }
                )
                .border(1.dp, Color.White.copy(alpha = 0.42f), CircleShape)
                .padding(horizontal = 10.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(
                    if (enabled) R.string.spen_status_on else R.string.spen_status_off
                ),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = palette.textPrimary
            )
        }
    }
}

@Composable
private fun HorizontalToolbarSettingsPill(
    enabled: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalSlatePalette.current
    val pillShape = RoundedCornerShape(22.dp)

    Row(
        modifier = Modifier
            .testTag("home_settings_horizontal_toolbar_toggle")
            .fillMaxWidth()
            .defaultMinSize(minHeight = 52.dp)
            .clip(pillShape)
            .background(
                if (enabled) {
                    palette.glassBubbleActive
                } else {
                    Color.White.copy(alpha = if (palette.isDark) 0.08f else 0.16f)
                }
            )
            .border(1.dp, Color.White.copy(alpha = 0.45f), pillShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SlateVectorIcon(
            icon = SlateIconType.SLIDERS,
            contentDescription = null,
            size = 22.dp,
            tint = palette.textPrimary
        )

        Text(
            text = stringResource(R.string.horizontal_toolbar_title),
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
            color = palette.textPrimary,
            modifier = Modifier.weight(1f)
        )

        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(
                    if (enabled) {
                        palette.accentGlow.copy(alpha = if (palette.isDark) 0.34f else 0.24f)
                    } else {
                        Color.White.copy(alpha = if (palette.isDark) 0.10f else 0.22f)
                    }
                )
                .border(1.dp, Color.White.copy(alpha = 0.42f), CircleShape)
                .padding(horizontal = 10.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(
                    if (enabled) R.string.toolbar_status_on else R.string.toolbar_status_off
                ),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = palette.textPrimary
            )
        }
    }
}

@Composable
private fun GlassContextActionPill(
    icon: SlateIconType,
    label: String,
    tint: Color,
    testTag: String,
    isActive: Boolean = false,
    onClick: () -> Unit
) {
    val palette = LocalSlatePalette.current
    Row(
        modifier = Modifier
            .testTag(testTag)
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(CircleShape)
            .background(
                if (isActive) {
                    palette.glassBubbleActive
                } else {
                    Color.White.copy(alpha = if (palette.isDark) 0.08f else 0.16f)
                }
            )
            .border(1.dp, Color.White.copy(alpha = 0.45f), CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SlateVectorIcon(
            icon = icon,
            contentDescription = null,
            size = 22.dp,
            tint = tint
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = tint
        )
    }
}

@Composable
private fun SlateGridGlassCard(
    slate: SlateSummary,
    repository: SlateRepository,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
    onToggleBackup: () -> Unit = {}
) {
    val palette = LocalSlatePalette.current
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "slateCardScale"
    )
    val pressBrighten by animateFloatAsState(
        targetValue = if (pressed) palette.glassPressedBrightenAlpha else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "slateCardBrighten"
    )

    if (slate.mode == SlateMode.NOTE) {
        val noteCardShape = RoundedCornerShape(24.dp)
        val noteSurfaceTint = if (slate.noteColorArgb != 0L) {
            Color(slate.noteColorArgb).copy(alpha = if (palette.isDark) 0.36f else 0.50f)
        } else {
            null
        }
        val formattedDate = remember(slate.updatedAt) {
            SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()).format(Date(slate.updatedAt))
        }
        val snippet = slate.notePreview.trim()

        Column(
            modifier = Modifier
                .testTag("slate_card_${slate.id}")
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .liquidGlass(
                    shape = noteCardShape,
                    brightenAlpha = pressBrighten,
                    surfaceColorOverride = noteSurfaceTint
                )
                .pointerInput(slate.id) {
                    detectTapGestures(
                        onPress = {
                            pressed = true
                            tryAwaitRelease()
                            pressed = false
                        },
                        onTap = { onClick() },
                        onLongPress = { onLongPress() }
                    )
                }
                .padding(start = 18.dp, top = 14.dp, end = 18.dp, bottom = 12.dp)
        ) {
            Text(
                text = snippet.ifEmpty { stringResource(R.string.note_empty_preview) },
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 16.sp,
                    lineHeight = 23.sp,
                    fontWeight = FontWeight.Normal
                ),
                color = if (snippet.isNotEmpty()) {
                    palette.textPrimary
                } else {
                    palette.textSecondary.copy(alpha = 0.75f)
                },
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("note_card_preview_${slate.id}")
            )

            // Bottom row: discreet backup status toggle at start + "MMM dd, yyyy" date at bottom-right
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .defaultMinSize(minWidth = 32.dp, minHeight = 32.dp)
                        .clip(CircleShape)
                        .clickable { onToggleBackup() }
                        .padding(4.dp)
                        .testTag("slate_card_backup_toggle_${slate.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    SlateVectorIcon(
                        icon = if (slate.backupEnabled) SlateIconType.CLOUD_DONE else SlateIconType.CLOUD_OFF,
                        contentDescription = if (slate.backupEnabled) {
                            stringResource(R.string.backup_status_on)
                        } else {
                            stringResource(R.string.backup_status_off)
                        },
                        size = 14.dp,
                        tint = if (slate.backupEnabled) {
                            palette.textSecondary.copy(alpha = 0.75f)
                        } else {
                            Color(0xFFF43F5E)
                        }
                    )
                }

                Text(
                    text = formattedDate,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Normal
                    ),
                    color = palette.textSecondary.copy(alpha = 0.88f),
                    maxLines = 1,
                    modifier = Modifier.testTag("note_card_date_${slate.id}")
                )
            }
        }
        return
    }

    val thumbnail by produceState<Bitmap?>(initialValue = null, slate.id, slate.updatedAt, slate.mode) {
        value = withContext(Dispatchers.IO) {
            repository.getThumbnailBitmapSync(slate.id)
        }
    }

    val formattedDate = remember(slate.updatedAt) {
        SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()).format(Date(slate.updatedAt))
    }

    val cardShape = RoundedCornerShape(28.dp)
    val cardSurfaceTint = if (slate.noteColorArgb != 0L) {
        Color(slate.noteColorArgb).copy(alpha = if (palette.isDark) 0.36f else 0.50f)
    } else {
        null
    }

    Column(
        modifier = Modifier
            .testTag("slate_card_${slate.id}")
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            // Same unified Modifier.liquidGlass(shape) used everywhere!
            .liquidGlass(
                shape = cardShape,
                brightenAlpha = pressBrighten,
                surfaceColorOverride = cardSurfaceTint
            )
            .pointerInput(slate.id) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        tryAwaitRelease()
                        pressed = false
                    },
                    onTap = { onClick() },
                    onLongPress = { onLongPress() }
                )
            }
            .padding(12.dp)
    ) {
        // Preview Canvas Window inside the glass card (top 100% viewport crop)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.22f)
                .clip(RoundedCornerShape(20.dp))
                .background(palette.canvasBackground.copy(alpha = 0.85f))
                .border(
                    width = 1.dp,
                    color = Color.White.copy(alpha = if (palette.isDark) 0.14f else 0.45f),
                    shape = RoundedCornerShape(20.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            val bmp = thumbnail
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = slate.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Canvas(modifier = Modifier.size(44.dp)) {
                    val c = palette.iconTint.copy(alpha = 0.25f)
                    val path = Path().apply {
                        moveTo(size.width * 0.15f, size.height * 0.70f)
                        quadraticTo(
                            size.width * 0.45f,
                            size.height * 0.20f,
                            size.width * 0.85f,
                            size.height * 0.50f
                        )
                    }
                    drawPath(
                        path = path,
                        color = c,
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = slate.title,
            style = MaterialTheme.typography.titleMedium,
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 4.dp)
        )

        Spacer(modifier = Modifier.height(4.dp))

        // Bottom row matching Notes: discreet cloud sync toggle at start + "MMM dd, yyyy" date at end
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = 32.dp, minHeight = 32.dp)
                    .clip(CircleShape)
                    .clickable { onToggleBackup() }
                    .padding(4.dp)
                    .testTag("slate_card_backup_toggle_${slate.id}"),
                contentAlignment = Alignment.Center
            ) {
                SlateVectorIcon(
                    icon = if (slate.backupEnabled) SlateIconType.CLOUD_DONE else SlateIconType.CLOUD_OFF,
                    contentDescription = if (slate.backupEnabled) {
                        stringResource(R.string.backup_status_on)
                    } else {
                        stringResource(R.string.backup_status_off)
                    },
                    size = 14.dp,
                    tint = if (slate.backupEnabled) {
                        palette.textSecondary.copy(alpha = 0.75f)
                    } else {
                        Color(0xFFF43F5E)
                    }
                )
            }

            Text(
                text = formattedDate,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Normal
                ),
                color = palette.textSecondary.copy(alpha = 0.88f),
                maxLines = 1,
                modifier = Modifier.testTag("slate_card_date_${slate.id}")
            )
        }
    }
}

@Composable
private fun NoteColorPickerGlassDialog(
    slate: SlateSummary?,
    onDismiss: () -> Unit,
    onSelectColor: (Long) -> Unit
) {
    val palette = LocalSlatePalette.current
    AnimatedVisibility(
        visible = slate != null,
        enter = fadeIn() + scaleIn(
            initialScale = 0.90f,
            animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium)
        ),
        exit = fadeOut() + scaleOut(targetScale = 0.92f)
    ) {
        if (slate != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.10f))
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
                        .widthIn(min = 264.dp, max = 330.dp)
                        .liquidGlass(shape = RoundedCornerShape(32.dp), isMenu = true)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                        .padding(22.dp)
                        .testTag("note_color_picker_dialog"),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = stringResource(R.string.note_color_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary
                    )

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        NoteCardColorOptions.chunked(4).forEach { rowColors ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)
                            ) {
                                rowColors.forEach { colorArgb ->
                                    val isSelected = slate.noteColorArgb == colorArgb
                                    val swatchColor = if (colorArgb == 0L) {
                                        palette.glassTint.copy(alpha = 0.35f)
                                    } else {
                                        Color(colorArgb).copy(alpha = 0.85f)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .testTag("note_color_option_$colorArgb")
                                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .background(swatchColor)
                                            .border(
                                                width = if (isSelected) 2.5.dp else 1.dp,
                                                color = if (isSelected) palette.textPrimary else Color.White.copy(alpha = 0.60f),
                                                shape = CircleShape
                                            )
                                            .clickable { onSelectColor(colorArgb) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isSelected) {
                                            SlateVectorIcon(
                                                icon = SlateIconType.CHECK,
                                                contentDescription = null,
                                                size = 18.dp,
                                                tint = if (colorArgb == 0L) palette.textPrimary else Color(0xFF1A1F2C)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        GlassPillButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("note_color_cancel_button")
                        ) {
                            Text(
                                text = stringResource(R.string.cancel),
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textSecondary,
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptySlatesView(
    isInsideFolder: Boolean = false,
    onCreateFirst: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSlatePalette.current

    Column(
        modifier = modifier
            .padding(horizontal = 32.dp)
            .testTag("empty_state_container"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(164.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onCreateFirst
                ),
            contentAlignment = Alignment.Center
        ) {
            // Back tilted liquid glass sheet
            Box(
                modifier = Modifier
                    .size(116.dp, 92.dp)
                    .offset(x = (-12).dp, y = (-8).dp)
                    .graphicsLayer { rotationZ = -8f }
                    .liquidGlass(shape = RoundedCornerShape(26.dp))
            )

            // Front frosted liquid glass slate with flowing vector curve
            Box(
                modifier = Modifier
                    .size(124.dp, 98.dp)
                    .offset(x = 8.dp, y = 8.dp)
                    .graphicsLayer { rotationZ = 4f }
                    .liquidGlass(shape = RoundedCornerShape(28.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (isInsideFolder) {
                    SlateVectorIcon(
                        icon = SlateIconType.FOLDER_PLUS,
                        contentDescription = null,
                        size = 44.dp,
                        tint = palette.iconTint
                    )
                } else {
                    Canvas(modifier = Modifier.size(72.dp, 52.dp)) {
                        val curve = Path().apply {
                            moveTo(size.width * 0.10f, size.height * 0.76f)
                            quadraticTo(
                                size.width * 0.35f,
                                size.height * 0.12f,
                                size.width * 0.58f,
                                size.height * 0.55f
                            )
                            quadraticTo(
                                size.width * 0.76f,
                                size.height * 0.88f,
                                size.width * 0.92f,
                                size.height * 0.24f
                            )
                        }
                        drawPath(
                            path = curve,
                            color = palette.iconTint,
                            style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
                        )
                        drawCircle(
                            color = palette.accentGlow,
                            radius = 4.2.dp.toPx(),
                            center = Offset(size.width * 0.92f, size.height * 0.24f)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = stringResource(
                if (isInsideFolder) R.string.empty_folder_title else R.string.empty_state_title
            ),
            style = MaterialTheme.typography.headlineMedium,
            color = palette.textPrimary,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = stringResource(
                if (isInsideFolder) R.string.empty_folder_subtitle else R.string.empty_state_subtitle
            ),
            style = MaterialTheme.typography.bodyLarge,
            color = palette.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 320.dp)
        )
    }
}
