package com.savindu.slate.ui.board

import android.app.Activity
import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.savindu.slate.R
import com.savindu.slate.model.EraserMode
import com.savindu.slate.model.PenType
import com.savindu.slate.ui.board.PageTemplateRenderer.drawComposePageTemplate
import com.savindu.slate.model.PlacedImageItem
import com.savindu.slate.model.SelectionMode
import com.savindu.slate.model.ShapeItem
import com.savindu.slate.model.ShapeKind
import com.savindu.slate.model.StrokeItem
import com.savindu.slate.model.StrokePoint
import com.savindu.slate.model.TextBoxItem
import com.savindu.slate.model.TextWorldLayout
import com.savindu.slate.model.ToolType
import com.savindu.slate.ui.canvas.StrokeBitmapCache
import com.savindu.slate.ui.canvas.StrokeRenderer.drawComposeShape
import com.savindu.slate.ui.canvas.StrokeRenderer.drawComposeStroke
import com.savindu.slate.ui.components.GlassCapsule
import com.savindu.slate.ui.components.GlassCapsuleIconButton
import com.savindu.slate.ui.components.GlassCircleButton
import com.savindu.slate.ui.components.ProvideLiquidGlassBackdrop
import com.savindu.slate.ui.components.SlateIconType
import com.savindu.slate.ui.components.SlateVectorIcon
import com.savindu.slate.ui.components.SlidingToolGlassCapsule
import com.savindu.slate.ui.components.liquidGlass
import com.savindu.slate.ui.components.liquidGlassBackdropSource
import com.savindu.slate.ui.components.penTypeToIcon
import com.savindu.slate.ui.components.rememberLiquidGlassBackdrop
import com.savindu.slate.ui.theme.LocalSlatePalette
import com.savindu.slate.ui.theme.OutfitFontFamily
import com.savindu.slate.viewmodel.ActivePopover
import com.savindu.slate.viewmodel.BoardUiState
import com.savindu.slate.viewmodel.SlateViewModel
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@Immutable
private data class CanvasPastePrompt(
    val screenPos: Offset,
    val worldPos: Offset,
    val isFinger: Boolean = true
)

internal fun isStylusHoldEraseActive(
    pointerType: PointerType,
    buttons: PointerButtons,
    isSamsungDevice: Boolean,
    sPenHoldToErase: Boolean
): Boolean {
    if (!isSamsungDevice || !sPenHoldToErase) return false
    if (pointerType == PointerType.Eraser) return true
    // On Android Compose UI, MotionEvent.BUTTON_STYLUS_PRIMARY maps to buttons.isPrimaryPressed
    // and MotionEvent.BUTTON_STYLUS_SECONDARY maps to buttons.isSecondaryPressed
    return pointerType == PointerType.Stylus && (buttons.isPrimaryPressed || buttons.isSecondaryPressed)
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun BoardScreen(
    slateId: String,
    uiState: BoardUiState,
    viewModel: SlateViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToNewSlate: (String) -> Unit,
    onLaunchDriveConsent: (PendingIntent) -> Unit = {},
    onLaunchDriveActivityConsent: (Intent) -> Unit = {}
) {
    val context = LocalContext.current
    val palette = LocalSlatePalette.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val focusManager = LocalFocusManager.current
    val hapticFeedback = LocalHapticFeedback.current

    // Live GraphicsLayer capturing ONLY passive canvas/text content (never any .liquidGlass child!)
    // so floating Liquid Glass controls blur content underneath with zero cyclic RenderNode hazard.
    val backdropState = rememberLiquidGlassBackdrop()

    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    var isEditingTitle by remember { mutableStateOf(false) }
    var canvasPastePrompt by remember { mutableStateOf<CanvasPastePrompt?>(null) }

    // Live stroke points while drawing, live shape drag, live selection path/marquee points, and live drag offset
    val livePoints = remember { mutableStateListOf<StrokePoint>() }
    val liveLassoPoints = remember { mutableStateListOf<Offset>() }
    var liveShapeDrag by remember { mutableStateOf<Pair<Offset, Offset>?>(null) }
    var selectionDragOffsetWorld by remember { mutableStateOf(Offset.Zero) }
    var eraserCursorWorld by remember { mutableStateOf<Offset?>(null) }
    var isLiveSPenErase by remember { mutableStateOf(false) }

    // Offscreen bitmap cache for completed strokes (high performance on large boards)
    val strokeBitmapCache = remember(slateId) { StrokeBitmapCache() }

    LaunchedEffect(slateId) {
        viewModel.openBoard(slateId)
    }

    // Safely release IME/text focus and transient canvas prompt whenever switching tools
    LaunchedEffect(uiState.activeTool) {
        canvasPastePrompt = null
        liveShapeDrag = null
        if (uiState.activeTool != ToolType.TEXT &&
            uiState.activeTool != ToolType.SHAPE &&
            !isEditingTitle
        ) {
            focusManager.clearFocus()
        }
    }

    // Reset live drag offset if selection is cleared externally (e.g., Undo/Redo/Delete/Tool change)
    LaunchedEffect(uiState.hasLassoSelection) {
        if (!uiState.hasLassoSelection) {
            selectionDragOffsetWorld = Offset.Zero
        }
    }

    // Autosave when leaving screen or backgrounding app
    DisposableEffect(lifecycleOwner, slateId) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                viewModel.triggerImmediateSave(showBadge = false)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.stopBoardSessionAndSave()
        }
    }

    BackHandler {
        if (isEditingTitle) {
            isEditingTitle = false
            viewModel.commitTitleEdit()
            focusManager.clearFocus()
        } else if (canvasPastePrompt != null ||
            uiState.activePopover != ActivePopover.NONE ||
            uiState.selectedImageId != null ||
            uiState.editingTextId != null ||
            uiState.selectedShapeId != null ||
            uiState.editingShapeId != null ||
            uiState.hasLassoSelection ||
            uiState.isCustomizingFavourites
        ) {
            canvasPastePrompt = null
            liveShapeDrag = null
            selectionDragOffsetWorld = Offset.Zero
            viewModel.dismissPopoversAndSelections()
            focusManager.clearFocus()
        } else {
            viewModel.stopBoardSessionAndSave()
            onNavigateBack()
        }
    }

    // Zero-permission Android System Photo Picker
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            val centerWorld = screenCenterToWorld(viewportSize, uiState.zoomScale, uiState.panOffset)
            viewModel.importImageUri(uri, centerWorld)
        }
    }

    val pdfSavedMsg = stringResource(R.string.pdf_saved_notice)
    val pdfSaveFailedMsg = stringResource(R.string.pdf_save_failed_notice)
    var pendingSavePdfUri by remember { mutableStateOf<Uri?>(null) }

    // Zero-permission system file picker for saving exported single-page PDFs
    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { destUri: Uri? ->
        val srcUri = pendingSavePdfUri
        pendingSavePdfUri = null
        if (srcUri != null && destUri != null) {
            viewModel.saveExportedPdfToUri(
                sourceUri = srcUri,
                destUri = destUri,
                successMessage = pdfSavedMsg,
                failureMessage = pdfSaveFailedMsg
            )
        }
    }

    val emptyPasteMsg = stringResource(R.string.clipboard_nothing_to_paste)
    val copiedMsg = stringResource(R.string.copied_to_clipboard)
    val favSavedMsg = stringResource(R.string.favourite_saved)
    val favAddedMsg = stringResource(R.string.added_to_favourites)
    val favRemovedMsg = stringResource(R.string.favourite_removed)
    val favLimitMsg = stringResource(R.string.favourites_limit_reached)

    val currentState by rememberUpdatedState(uiState)
    val isActivelyDraggingSelection = selectionDragOffsetWorld != Offset.Zero && uiState.hasLassoSelection

    // When dragging selected strokes, cache unselected strokes once and render selected strokes live at 120fps
    val strokesForCache = remember(
        uiState.strokes,
        uiState.selectedStrokeIds,
        isActivelyDraggingSelection
    ) {
        if (isActivelyDraggingSelection && uiState.selectedStrokeIds.isNotEmpty()) {
            uiState.strokes.filterNot { it.id in uiState.selectedStrokeIds }
        } else {
            uiState.strokes
        }
    }

    val movingSelectedStrokes = remember(
        uiState.strokes,
        uiState.selectedStrokeIds,
        isActivelyDraggingSelection
    ) {
        if (isActivelyDraggingSelection && uiState.selectedStrokeIds.isNotEmpty()) {
            uiState.strokes.filter { it.id in uiState.selectedStrokeIds }
        } else {
            emptyList()
        }
    }

    ProvideLiquidGlassBackdrop(backdropState = backdropState) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { viewportSize = it }
        ) {
            // 1. PASSIVE CANVAS + TEXT BACKDROP LAYER (Strictly ZERO .liquidGlass modifiers inside!)
            val cachedCompletedBitmap = remember(
                strokesForCache,
                viewportSize,
                uiState.zoomScale,
                uiState.panOffset,
                palette.isDark
            ) {
                strokeBitmapCache.getOrRender(
                    strokes = strokesForCache,
                    viewportWidth = viewportSize.width,
                    viewportHeight = viewportSize.height,
                    scale = uiState.zoomScale,
                    offsetX = uiState.panOffset.x,
                    offsetY = uiState.panOffset.y,
                    isDarkCanvas = palette.isDark
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .liquidGlassBackdropSource(backdropState)
                    .background(palette.canvasBackground)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("slate_board_canvas")
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .pointerInput(slateId) {
                            awaitEachGesture {
                                val firstEvent = awaitPointerEvent()
                                val firstDown = firstEvent.changes.firstOrNull { it.changedToDown() }
                                if (firstDown == null) {
                                    val hoverPtr = firstEvent.changes.firstOrNull()
                                    if (hoverPtr != null &&
                                        firstEvent.type != PointerEventType.Exit &&
                                        isStylusHoldEraseActive(
                                            pointerType = hoverPtr.type,
                                            buttons = firstEvent.buttons,
                                            isSamsungDevice = currentState.isSamsungDevice,
                                            sPenHoldToErase = currentState.sPenHoldToErase
                                        )
                                    ) {
                                        eraserCursorWorld = screenToWorld(
                                            hoverPtr.position,
                                            currentState.zoomScale,
                                            currentState.panOffset
                                        )
                                    } else if (eraserCursorWorld != null) {
                                        eraserCursorWorld = null
                                    }
                                    return@awaitEachGesture
                                }

                                val downTime = System.currentTimeMillis()
                                val downUptimeMs = firstDown.uptimeMillis
                                var latestUptimeMs = downUptimeMs
                                val isStylus = firstDown.type == PointerType.Stylus ||
                                    firstDown.type == PointerType.Eraser
                                val isTouchFinger = firstDown.type == PointerType.Touch
                                val sPenHoldEraseStroke = isStylusHoldEraseActive(
                                    pointerType = firstDown.type,
                                    buttons = firstEvent.buttons,
                                    isSamsungDevice = currentState.isSamsungDevice,
                                    sPenHoldToErase = currentState.sPenHoldToErase
                                )
                                isLiveSPenErase = sPenHoldEraseStroke

                                var maxPointersSeen = 1
                                var totalMovementPx = 0f
                                var switchedToTransform = false
                                var singleFingerPanMode = false
                                var isLassoDrawingMode = false
                                var isMovingSelectionMode = false
                                var isShapeDrawingMode = false
                                var imageTransformStarted = false
                                var accumulatedMoveWorld = Offset.Zero
                                var deferredLineErasePending = false
                                val longPressTimeoutMs = 420L
                                val longPressSlopPx = 12.dp.toPx()
                                val startScreenPos = firstDown.position

                                if (canvasPastePrompt != null) {
                                    canvasPastePrompt = null
                                }

                                if (isEditingTitle) {
                                    isEditingTitle = false
                                    viewModel.commitTitleEdit()
                                    focusManager.clearFocus()
                                }

                                if (currentState.activePopover != ActivePopover.NONE ||
                                    currentState.isCustomizingFavourites
                                ) {
                                    viewModel.togglePopover(ActivePopover.NONE)
                                }

                                val allowFingerDraw = currentState.fingerDraws
                                val isSelectTool = currentState.activeTool == ToolType.SELECT
                                val isShapeTool = currentState.activeTool == ToolType.SHAPE
                                var lastStrokeSampleTimeMs = firstDown.uptimeMillis
                                var lastStrokeScreenPos = startScreenPos
                                var smoothedPointerSpeed = 0f

                                val startWorld = screenToWorld(
                                    startScreenPos,
                                    currentState.zoomScale,
                                    currentState.panOffset
                                )

                                val selectedImg = currentState.selectedImageId?.let { selId ->
                                    currentState.images.firstOrNull { it.id == selId }
                                }
                                val hitImageAtDown = currentState.images.lastOrNull {
                                    containsPointInPlacedImage(it, startWorld)
                                }
                                val imageMovePadWorld = 20f / currentState.zoomScale.coerceAtLeast(0.2f)
                                val isMovingSelectedImageMode = selectedImg != null &&
                                    isTouchFinger &&
                                    !sPenHoldEraseStroke &&
                                    !isSelectTool &&
                                    containsPointInPlacedImage(
                                        selectedImg,
                                        startWorld,
                                        extraWorldPad = imageMovePadWorld
                                    )
                                val blockCanvasScroll = selectedImg != null
                                val isDrawingInput = if (selectedImg != null && isTouchFinger) {
                                    false
                                } else {
                                    isStylus || firstDown.type == PointerType.Mouse || allowFingerDraw
                                }
                                var longPressEligible = !sPenHoldEraseStroke && !(selectedImg != null && isTouchFinger)
                                var longPressTriggered = false

                                if (sPenHoldEraseStroke) {
                                    firstDown.consume()
                                    if (currentState.selectedImageId != null ||
                                        currentState.editingTextId != null ||
                                        currentState.selectedShapeId != null ||
                                        currentState.editingShapeId != null ||
                                        currentState.hasLassoSelection
                                    ) {
                                        viewModel.dismissPopoversAndSelections()
                                    }
                                    viewModel.setActivelyDrawing(true)
                                    livePoints.clear()
                                    eraserCursorWorld = startWorld
                                    val p0 = StrokePoint(
                                        x = startWorld.x,
                                        y = startWorld.y,
                                        pressure = firstDown.pressure.coerceIn(0.05f, 1.5f)
                                    )
                                    if (currentState.eraserMode == EraserMode.LINE) {
                                        viewModel.eraseLineAt(startWorld.x, startWorld.y)
                                    } else {
                                        livePoints.add(p0)
                                    }
                                } else if (isMovingSelectedImageMode) {
                                    firstDown.consume()
                                } else if (isSelectTool) {
                                    firstDown.consume()
                                    val existingBounds = currentState.selectionBoundsWorld
                                    val hitPad = 16f / currentState.zoomScale.coerceAtLeast(0.2f)
                                    if (currentState.hasLassoSelection &&
                                        existingBounds != null &&
                                        existingBounds.inflate(hitPad).contains(startWorld)
                                    ) {
                                        isMovingSelectionMode = true
                                        selectionDragOffsetWorld = Offset.Zero
                                    } else {
                                        isLassoDrawingMode = true
                                        liveLassoPoints.clear()
                                        liveLassoPoints.add(startWorld)
                                    }
                                } else if (isShapeTool && !(blockCanvasScroll && isTouchFinger)) {
                                    firstDown.consume()
                                    isShapeDrawingMode = true
                                    liveShapeDrag = startWorld to startWorld
                                } else if (isDrawingInput && currentState.activeTool != ToolType.TEXT) {
                                    firstDown.consume()
                                    if (currentState.selectedImageId != null ||
                                        currentState.editingTextId != null ||
                                        currentState.selectedShapeId != null ||
                                        currentState.editingShapeId != null ||
                                        currentState.hasLassoSelection
                                    ) {
                                        viewModel.dismissPopoversAndSelections()
                                    }
                                    viewModel.setActivelyDrawing(true)
                                    livePoints.clear()
                                    val p0 = StrokePoint(
                                        x = startWorld.x,
                                        y = startWorld.y,
                                        pressure = firstDown.pressure.coerceIn(0.05f, 1.5f)
                                    )
                                    val hardwareEraserAllowed = !currentState.isSamsungDevice || currentState.sPenHoldToErase
                                    val effectiveEraser = (firstDown.type == PointerType.Eraser && hardwareEraserAllowed) ||
                                        currentState.activeTool == ToolType.ERASER

                                    if (effectiveEraser) {
                                        eraserCursorWorld = startWorld
                                        if (currentState.eraserMode == EraserMode.LINE) {
                                            // Defer line erase until drag movement or quick tap-up so holding opens Paste cleanly
                                            deferredLineErasePending = true
                                        } else {
                                            livePoints.add(p0)
                                        }
                                    } else {
                                        livePoints.add(p0)
                                    }
                                } else if (!currentState.zoomLocked && !blockCanvasScroll) {
                                    singleFingerPanMode = true
                                }

                                var prevCentroid: Offset? = if (singleFingerPanMode) startScreenPos else null
                                var prevSpan: Float? = null
                                var prevAngleDeg: Float? = null
                                var lastMoveScreenPos: Offset = startScreenPos

                                while (true) {
                                    val event = if (longPressEligible && !longPressTriggered) {
                                        val remainingMs = (longPressTimeoutMs - (System.currentTimeMillis() - downTime))
                                            .coerceAtLeast(1L)
                                        withTimeoutOrNull(remainingMs) { awaitPointerEvent() }
                                    } else {
                                        awaitPointerEvent()
                                    }

                                    if (event == null) {
                                        // Stationary hold on drawing space reached timeout -> trigger Paste/Copy popup
                                        if (longPressEligible &&
                                            !longPressTriggered &&
                                            maxPointersSeen == 1 &&
                                            totalMovementPx <= longPressSlopPx
                                        ) {
                                            longPressTriggered = true
                                            longPressEligible = false
                                            deferredLineErasePending = false
                                            livePoints.clear()
                                            liveLassoPoints.clear()
                                            liveShapeDrag = null
                                            selectionDragOffsetWorld = Offset.Zero
                                            accumulatedMoveWorld = Offset.Zero
                                            isLassoDrawingMode = false
                                            isMovingSelectionMode = false
                                            isShapeDrawingMode = false
                                            eraserCursorWorld = null
                                            viewModel.setActivelyDrawing(false)
                                            hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                            canvasPastePrompt = CanvasPastePrompt(
                                                screenPos = startScreenPos,
                                                worldPos = startWorld,
                                                isFinger = firstDown.type == PointerType.Touch
                                            )
                                        } else {
                                            longPressEligible = false
                                        }
                                        continue
                                    }

                                    event.changes.maxOfOrNull { it.uptimeMillis }?.let { ts ->
                                        if (ts > latestUptimeMs) latestUptimeMs = ts
                                    }
                                    val activeChanges = event.changes.filter { it.pressed }
                                    if (activeChanges.isEmpty()) break

                                    if (activeChanges.size > maxPointersSeen) {
                                        maxPointersSeen = activeChanges.size
                                    }

                                    if (activeChanges.size >= 2) {
                                        longPressEligible = false
                                    }

                                    if (longPressTriggered) {
                                        activeChanges.forEach { if (it.positionChanged()) it.consume() }
                                        continue
                                    }

                                    if (activeChanges.size >= 2 || singleFingerPanMode) {
                                        if (!switchedToTransform &&
                                            (livePoints.isNotEmpty() ||
                                                liveLassoPoints.isNotEmpty() ||
                                                isMovingSelectionMode ||
                                                deferredLineErasePending ||
                                                isShapeDrawingMode)
                                        ) {
                                            livePoints.clear()
                                            liveLassoPoints.clear()
                                            liveShapeDrag = null
                                            selectionDragOffsetWorld = Offset.Zero
                                            accumulatedMoveWorld = Offset.Zero
                                            isLassoDrawingMode = false
                                            isMovingSelectionMode = false
                                            isShapeDrawingMode = false
                                            deferredLineErasePending = false
                                            eraserCursorWorld = null
                                            isLiveSPenErase = false
                                            viewModel.setActivelyDrawing(false)
                                        }
                                        switchedToTransform = true

                                        val centroid = activeChanges
                                            .fold(Offset.Zero) { acc, c -> acc + c.position } / activeChanges.size.toFloat()

                                        val span = if (activeChanges.size >= 2) {
                                            activeChanges.fold(0f) { acc, c ->
                                                acc + hypot(c.position.x - centroid.x, c.position.y - centroid.y)
                                            } / activeChanges.size.toFloat()
                                        } else {
                                            null
                                        }

                                        val angleDeg = if (activeChanges.size >= 2) {
                                            val p0 = activeChanges[0].position
                                            val p1 = activeChanges[1].position
                                            Math.toDegrees(
                                                kotlin.math.atan2(
                                                    (p1.y - p0.y).toDouble(),
                                                    (p1.x - p0.x).toDouble()
                                                )
                                            ).toFloat()
                                        } else {
                                            null
                                        }

                                        val activeSelectedImg = currentState.selectedImageId?.let { selId ->
                                            currentState.images.firstOrNull { it.id == selId }
                                        }

                                        val lastC = prevCentroid
                                        if (activeSelectedImg != null || blockCanvasScroll) {
                                            if (lastC != null) {
                                                val panDelta = centroid - lastC
                                                totalMovementPx += hypot(panDelta.x, panDelta.y)
                                                if (span != null && prevSpan != null) {
                                                    totalMovementPx += kotlin.math.abs(span - prevSpan!!)
                                                }
                                                if (totalMovementPx > longPressSlopPx) {
                                                    longPressEligible = false
                                                }

                                                if (activeSelectedImg != null && isMovingSelectedImageMode) {
                                                    val zoomFactor = if (span != null && prevSpan != null && prevSpan!! > 8f) {
                                                        (span / prevSpan!!).coerceIn(0.85f, 1.18f)
                                                    } else {
                                                        1f
                                                    }
                                                    val rotDelta = if (angleDeg != null && prevAngleDeg != null) {
                                                        var dRot = angleDeg - prevAngleDeg!!
                                                        while (dRot > 180f) dRot -= 360f
                                                        while (dRot < -180f) dRot += 360f
                                                        dRot
                                                    } else {
                                                        0f
                                                    }
                                                    if (totalMovementPx > 4f ||
                                                        kotlin.math.abs(zoomFactor - 1f) > 0.005f ||
                                                        kotlin.math.abs(rotDelta) > 0.4f
                                                    ) {
                                                        if (!imageTransformStarted) {
                                                            viewModel.beginObjectTransformSnapshot()
                                                            imageTransformStarted = true
                                                        }
                                                        val s = currentState.zoomScale.coerceAtLeast(0.05f)
                                                        viewModel.transformPlacedImage(
                                                            id = activeSelectedImg.id,
                                                            panDeltaWorld = Offset(panDelta.x / s, panDelta.y / s),
                                                            scaleFactor = zoomFactor,
                                                            rotationDeltaDeg = rotDelta
                                                        )
                                                    }
                                                }
                                            }
                                        } else if (lastC != null) {
                                            val panDelta = centroid - lastC
                                            totalMovementPx += hypot(panDelta.x, panDelta.y)
                                            if (totalMovementPx > longPressSlopPx) {
                                                longPressEligible = false
                                            }

                                            val effectivePanDelta = Offset(
                                                x = if (currentState.lockHorizontalScroll) 0f else panDelta.x,
                                                y = if (currentState.lockVerticalScroll) 0f else panDelta.y
                                            )
                                            var newScale = currentState.zoomScale
                                            var newOffset = currentState.panOffset + effectivePanDelta

                                            if (!currentState.zoomLocked && span != null && prevSpan != null && prevSpan!! > 8f) {
                                                val zoomFactor = span / prevSpan!!
                                                if (kotlin.math.abs(zoomFactor - 1f) > 0.002f) {
                                                    val clampedScale = (newScale * zoomFactor).coerceIn(0.20f, 6.0f)
                                                    val actualZoom = clampedScale / newScale
                                                    val zoomPivot = Offset(
                                                        x = if (currentState.lockHorizontalScroll) size.width / 2f else centroid.x,
                                                        y = if (currentState.lockVerticalScroll) size.height / 2f else centroid.y
                                                    )
                                                    newOffset = zoomPivot - (zoomPivot - newOffset) * actualZoom
                                                    newScale = clampedScale
                                                    totalMovementPx += kotlin.math.abs(span - prevSpan!!)
                                                    if (totalMovementPx > longPressSlopPx) {
                                                        longPressEligible = false
                                                    }
                                                }
                                            }

                                            if (totalMovementPx > 4f) {
                                                viewModel.updateViewport(newScale, newOffset)
                                            }
                                        }

                                        prevCentroid = centroid
                                        prevSpan = span
                                        prevAngleDeg = angleDeg
                                        activeChanges.forEach { if (it.positionChanged()) it.consume() }
                                    } else if (isMovingSelectedImageMode && !switchedToTransform) {
                                        val img = selectedImg!!
                                        val pointer = activeChanges.first()
                                        val deltaPx = hypot(
                                            pointer.position.x - startScreenPos.x,
                                            pointer.position.y - startScreenPos.y
                                        )
                                        totalMovementPx = max(totalMovementPx, deltaPx)
                                        val stepScreen = pointer.position - lastMoveScreenPos
                                        lastMoveScreenPos = pointer.position
                                        if (totalMovementPx > 3f &&
                                            (kotlin.math.abs(stepScreen.x) > 0.1f || kotlin.math.abs(stepScreen.y) > 0.1f)
                                        ) {
                                            if (!imageTransformStarted) {
                                                viewModel.beginObjectTransformSnapshot()
                                                imageTransformStarted = true
                                            }
                                            val s = currentState.zoomScale.coerceAtLeast(0.05f)
                                            val stepWorld = Offset(stepScreen.x / s, stepScreen.y / s)
                                            viewModel.transformPlacedImage(img.id, stepWorld, 1f, 0f)
                                        }
                                        pointer.consume()
                                    } else if (!sPenHoldEraseStroke && isSelectTool && !switchedToTransform) {
                                        val pointer = activeChanges.first()
                                        val deltaPx = hypot(
                                            pointer.position.x - startScreenPos.x,
                                            pointer.position.y - startScreenPos.y
                                        )
                                        totalMovementPx = max(totalMovementPx, deltaPx)
                                        if (totalMovementPx > longPressSlopPx) {
                                            longPressEligible = false
                                        }

                                        if (isMovingSelectionMode) {
                                            val stepScreen = pointer.position - lastMoveScreenPos
                                            lastMoveScreenPos = pointer.position
                                            if (totalMovementPx > 3f &&
                                                (kotlin.math.abs(stepScreen.x) > 0.1f || kotlin.math.abs(stepScreen.y) > 0.1f)
                                            ) {
                                                val s = currentState.zoomScale.coerceAtLeast(0.05f)
                                                val stepWorld = Offset(stepScreen.x / s, stepScreen.y / s)
                                                accumulatedMoveWorld += stepWorld
                                                selectionDragOffsetWorld = accumulatedMoveWorld
                                            }
                                        } else if (isLassoDrawingMode) {
                                            val currWorld = screenToWorld(
                                                pointer.position,
                                                currentState.zoomScale,
                                                currentState.panOffset
                                            )
                                            if (currentState.selectionMode == SelectionMode.RECTANGLE) {
                                                if (liveLassoPoints.isEmpty()) {
                                                    liveLassoPoints.add(startWorld)
                                                }
                                                if (liveLassoPoints.size == 1) {
                                                    liveLassoPoints.add(currWorld)
                                                } else {
                                                    liveLassoPoints[1] = currWorld
                                                }
                                            } else {
                                                val minStepWorld = 4f / currentState.zoomScale.coerceAtLeast(0.2f)
                                                for (hist in pointer.historical) {
                                                    val wPt = screenToWorld(
                                                        hist.position,
                                                        currentState.zoomScale,
                                                        currentState.panOffset
                                                    )
                                                    val lastL = liveLassoPoints.lastOrNull()
                                                    if (lastL == null || hypot(wPt.x - lastL.x, wPt.y - lastL.y) >= minStepWorld) {
                                                        liveLassoPoints.add(wPt)
                                                    }
                                                }
                                                val lastL = liveLassoPoints.lastOrNull()
                                                if (lastL == null || hypot(currWorld.x - lastL.x, currWorld.y - lastL.y) >= minStepWorld) {
                                                    liveLassoPoints.add(currWorld)
                                                }
                                            }
                                        }
                                        pointer.consume()
                                    } else if (!sPenHoldEraseStroke && isShapeDrawingMode && !switchedToTransform) {
                                        val pointer = activeChanges.first()
                                        val deltaPx = hypot(
                                            pointer.position.x - startScreenPos.x,
                                            pointer.position.y - startScreenPos.y
                                        )
                                        totalMovementPx = max(totalMovementPx, deltaPx)
                                        if (totalMovementPx > longPressSlopPx) {
                                            longPressEligible = false
                                        }
                                        val currWorld = screenToWorld(
                                            pointer.position,
                                            currentState.zoomScale,
                                            currentState.panOffset
                                        )
                                        liveShapeDrag = startWorld to currWorld
                                        pointer.consume()
                                    } else if ((sPenHoldEraseStroke || isDrawingInput) && !switchedToTransform) {
                                        val pointer = activeChanges.first()
                                        val deltaPx = hypot(
                                            pointer.position.x - startScreenPos.x,
                                            pointer.position.y - startScreenPos.y
                                        )
                                        totalMovementPx = max(totalMovementPx, deltaPx)
                                        if (totalMovementPx > longPressSlopPx) {
                                            longPressEligible = false
                                        }

                                        val hardwareEraserAllowed = !currentState.isSamsungDevice || currentState.sPenHoldToErase
                                        val effectiveEraser = sPenHoldEraseStroke ||
                                            (pointer.type == PointerType.Eraser && hardwareEraserAllowed) ||
                                            currentState.activeTool == ToolType.ERASER

                                        if (deferredLineErasePending && totalMovementPx > 3f) {
                                            deferredLineErasePending = false
                                            viewModel.eraseLineAt(startWorld.x, startWorld.y)
                                        }

                                        for (hist in pointer.historical) {
                                            val dtMs = (hist.uptimeMillis - lastStrokeSampleTimeMs).coerceAtLeast(1L)
                                            val distPx = hypot(
                                                hist.position.x - lastStrokeScreenPos.x,
                                                hist.position.y - lastStrokeScreenPos.y
                                            )
                                            val rawSpeed = (distPx / dtMs.toFloat()).coerceIn(0f, 3.5f)
                                            smoothedPointerSpeed = smoothedPointerSpeed * 0.45f + rawSpeed * 0.55f
                                            lastStrokeSampleTimeMs = hist.uptimeMillis
                                            lastStrokeScreenPos = hist.position

                                            val wPt = screenToWorld(
                                                hist.position,
                                                currentState.zoomScale,
                                                currentState.panOffset
                                            )
                                            if (effectiveEraser && currentState.eraserMode == EraserMode.LINE) {
                                                if (!deferredLineErasePending) {
                                                    viewModel.eraseLineAt(wPt.x, wPt.y)
                                                }
                                            } else {
                                                appendFilteredPoint(
                                                    livePoints,
                                                    wPt,
                                                    pointer.pressure,
                                                    smoothedPointerSpeed
                                                )
                                            }
                                        }

                                        val dtCurrMs = (pointer.uptimeMillis - lastStrokeSampleTimeMs).coerceAtLeast(1L)
                                        val distCurrPx = hypot(
                                            pointer.position.x - lastStrokeScreenPos.x,
                                            pointer.position.y - lastStrokeScreenPos.y
                                        )
                                        val rawCurrSpeed = (distCurrPx / dtCurrMs.toFloat()).coerceIn(0f, 3.5f)
                                        smoothedPointerSpeed = smoothedPointerSpeed * 0.45f + rawCurrSpeed * 0.55f
                                        lastStrokeSampleTimeMs = pointer.uptimeMillis
                                        lastStrokeScreenPos = pointer.position

                                        val currWorld = screenToWorld(
                                            pointer.position,
                                            currentState.zoomScale,
                                            currentState.panOffset
                                        )
                                        if (effectiveEraser) {
                                            eraserCursorWorld = currWorld
                                            if (currentState.eraserMode == EraserMode.LINE) {
                                                if (!deferredLineErasePending) {
                                                    viewModel.eraseLineAt(currWorld.x, currWorld.y)
                                                }
                                            } else {
                                                appendFilteredPoint(
                                                    livePoints,
                                                    currWorld,
                                                    pointer.pressure,
                                                    smoothedPointerSpeed
                                                )
                                            }
                                        } else {
                                            appendFilteredPoint(
                                                livePoints,
                                                currWorld,
                                                pointer.pressure,
                                                smoothedPointerSpeed
                                            )
                                        }
                                        pointer.consume()
                                    } else {
                                        // Zoom lock is active and hand-draw is off: 1-finger drag does not scroll;
                                        // track movement so stationary hold-to-paste still works while drags cancel cleanly.
                                        val pointer = activeChanges.first()
                                        val deltaPx = hypot(
                                            pointer.position.x - startScreenPos.x,
                                            pointer.position.y - startScreenPos.y
                                        )
                                        totalMovementPx = max(totalMovementPx, deltaPx)
                                        if (totalMovementPx > longPressSlopPx) {
                                            longPressEligible = false
                                        }
                                        if (pointer.positionChanged()) {
                                            pointer.consume()
                                        }
                                    }

                                    val nextActive = event.changes.filter { it.pressed }
                                    if (nextActive.size != activeChanges.size) {
                                        prevCentroid = null
                                        prevSpan = null
                                        prevAngleDeg = null
                                        if (nextActive.size == 1) {
                                            lastMoveScreenPos = nextActive.first().position
                                        }
                                    }
                                }

                                val elapsedMs = (latestUptimeMs - downUptimeMs).coerceAtLeast(0L)
                                eraserCursorWorld = null
                                val commitForceEraser = sPenHoldEraseStroke
                                isLiveSPenErase = false

                                if (longPressTriggered) {
                                    livePoints.clear()
                                    liveLassoPoints.clear()
                                    liveShapeDrag = null
                                    selectionDragOffsetWorld = Offset.Zero
                                    deferredLineErasePending = false
                                    viewModel.setActivelyDrawing(false)
                                } else if (isMovingSelectedImageMode) {
                                    livePoints.clear()
                                    liveLassoPoints.clear()
                                    liveShapeDrag = null
                                    selectionDragOffsetWorld = Offset.Zero
                                    viewModel.setActivelyDrawing(false)
                                    if (!imageTransformStarted && elapsedMs < 340L && totalMovementPx < 26f) {
                                        if (maxPointersSeen == 2) {
                                            viewModel.undo()
                                        } else if (maxPointersSeen == 3) {
                                            viewModel.redo()
                                        }
                                    }
                                } else if (!switchedToTransform && !commitForceEraser && isShapeDrawingMode) {
                                    val drag = liveShapeDrag
                                    liveShapeDrag = null
                                    val endWorld = if (totalMovementPx < 14f) null else drag?.second
                                    viewModel.placeOrCreateShape(startWorld, endWorld)
                                } else if (!switchedToTransform && !commitForceEraser && isSelectTool) {
                                    if (isMovingSelectionMode) {
                                        val finalDelta = accumulatedMoveWorld
                                        if (hypot(finalDelta.x, finalDelta.y) > 0.4f) {
                                            viewModel.beginObjectTransformSnapshot()
                                            viewModel.moveLassoSelection(finalDelta)
                                        } else if (totalMovementPx < 14f) {
                                            // Tap inside without dragging keeps selection intact
                                        }
                                        selectionDragOffsetWorld = Offset.Zero
                                    } else if (isLassoDrawingMode) {
                                        val capturedLasso = liveLassoPoints.toList()
                                        liveLassoPoints.clear()
                                        if (totalMovementPx < 14f) {
                                            viewModel.selectAtPoint(startWorld.x, startWorld.y)
                                        } else {
                                            viewModel.commitLassoSelection(capturedLasso)
                                        }
                                    } else {
                                        liveLassoPoints.clear()
                                        selectionDragOffsetWorld = Offset.Zero
                                    }
                                } else if (!switchedToTransform && deferredLineErasePending) {
                                    deferredLineErasePending = false
                                    viewModel.eraseLineAt(startWorld.x, startWorld.y)
                                    viewModel.setActivelyDrawing(false)
                                } else if (!switchedToTransform && livePoints.isNotEmpty()) {
                                    val isQuickFingerTapOnUnselectedImage = isTouchFinger &&
                                        !isStylus &&
                                        selectedImg == null &&
                                        hitImageAtDown != null &&
                                        livePoints.size <= 1 &&
                                        totalMovementPx < 12f &&
                                        elapsedMs < 280L &&
                                        currentState.activeTool != ToolType.ERASER
                                    if (isQuickFingerTapOnUnselectedImage) {
                                        livePoints.clear()
                                        viewModel.setActivelyDrawing(false)
                                        viewModel.selectPlacedImage(hitImageAtDown!!.id)
                                    } else {
                                        val committed = livePoints.toList()
                                        livePoints.clear()
                                        viewModel.commitStroke(committed, forceEraser = commitForceEraser)
                                        viewModel.setActivelyDrawing(false)
                                    }
                                } else {
                                    liveLassoPoints.clear()
                                    liveShapeDrag = null
                                    selectionDragOffsetWorld = Offset.Zero
                                    viewModel.setActivelyDrawing(false)
                                    if (!commitForceEraser && elapsedMs < 340L && totalMovementPx < 26f) {
                                        when (maxPointersSeen) {
                                            2 -> viewModel.undo()
                                            3 -> viewModel.redo()
                                            1 -> {
                                                val tapWorld = screenToWorld(
                                                    startScreenPos,
                                                    currentState.zoomScale,
                                                    currentState.panOffset
                                                )
                                                val tappedImg = currentState.images.lastOrNull {
                                                    containsPointInPlacedImage(it, tapWorld)
                                                }
                                                if (currentState.activeTool == ToolType.TEXT) {
                                                    viewModel.addOrSelectTextBoxAt(tapWorld.x, tapWorld.y)
                                                } else if (tappedImg != null && currentState.activeTool != ToolType.ERASER) {
                                                    viewModel.selectPlacedImage(tappedImg.id)
                                                } else {
                                                    focusManager.clearFocus()
                                                    viewModel.dismissPopoversAndSelections()
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                ) {
                    // Layer 0: Infinite World-Space Page Template (Ruled, Square Grid, Dots, Cornell, Two-Column, Checklist)
                    drawComposePageTemplate(
                        template = uiState.pageTemplate,
                        zoomScale = uiState.zoomScale,
                        panOffset = uiState.panOffset,
                        isDarkCanvas = palette.isDark
                    )

                    // Layer A: Placed Images & Geometric Shapes
                    withTransform({
                        translate(uiState.panOffset.x, uiState.panOffset.y)
                        scale(uiState.zoomScale, uiState.zoomScale, pivot = Offset.Zero)
                    }) {
                        for (img in uiState.images) {
                            val bmp = viewModel.repository.getImageBitmapSync(img.fileName) ?: continue
                            val dragShift = if (isActivelyDraggingSelection && img.id in uiState.selectedImageIds) {
                                selectionDragOffsetWorld
                            } else {
                                Offset.Zero
                            }
                            val cx = img.x + dragShift.x + img.width / 2f
                            val cy = img.y + dragShift.y + img.height / 2f
                            withTransform({
                                translate(cx, cy)
                                rotate(img.rotation, pivot = Offset.Zero)
                                scale(img.scale, img.scale, pivot = Offset.Zero)
                            }) {
                                drawImage(
                                    image = bmp.asImageBitmap(),
                                    dstOffset = IntOffset(
                                        (-img.width / 2f).roundToInt(),
                                        (-img.height / 2f).roundToInt()
                                    ),
                                    dstSize = IntSize(
                                        max(1, img.width.roundToInt()),
                                        max(1, img.height.roundToInt())
                                    )
                                )
                            }
                        }

                        for (shape in uiState.shapes) {
                            val shapeShift = if (isActivelyDraggingSelection && shape.id in uiState.selectedShapeIds) {
                                selectionDragOffsetWorld
                            } else {
                                Offset.Zero
                            }
                            drawComposeShape(shape = shape, offsetShift = shapeShift)
                        }

                        val activeShapeDrag = liveShapeDrag
                        if (activeShapeDrag != null) {
                            val (p0, p1) = activeShapeDrag
                            val dragDist = hypot(p1.x - p0.x, p1.y - p0.y)
                            if (dragDist >= 8f) {
                                val previewShape = ShapeItem(
                                    id = "live_shape_preview",
                                    kind = uiState.activeShapeKind,
                                    x = min(p0.x, p1.x),
                                    y = min(p0.y, p1.y),
                                    width = max(24f, abs(p1.x - p0.x)),
                                    height = max(24f, abs(p1.y - p0.y)),
                                    strokeColorArgb = uiState.shapeColor,
                                    strokeWidth = uiState.shapeStrokeWidth,
                                    fillAlpha = uiState.shapeFillAlpha,
                                    text = ""
                                )
                                drawComposeShape(shape = previewShape)
                            }
                        }
                    }

                    // Layer B: Cached Completed Strokes + Moving Selected Strokes + Live Active Stroke
                    drawContext.canvas.saveLayer(
                        Rect(0f, 0f, size.width, size.height),
                        androidx.compose.ui.graphics.Paint()
                    )

                    if (cachedCompletedBitmap != null) {
                        drawImage(image = cachedCompletedBitmap.asImageBitmap())
                    }

                    if (movingSelectedStrokes.isNotEmpty()) {
                        withTransform({
                            translate(
                                uiState.panOffset.x + selectionDragOffsetWorld.x * uiState.zoomScale,
                                uiState.panOffset.y + selectionDragOffsetWorld.y * uiState.zoomScale
                            )
                            scale(uiState.zoomScale, uiState.zoomScale, pivot = Offset.Zero)
                        }) {
                            for (selStroke in movingSelectedStrokes) {
                                drawComposeStroke(selStroke, isDarkCanvas = palette.isDark)
                            }
                        }
                    }

                    if (livePoints.isNotEmpty()) {
                        withTransform({
                            translate(uiState.panOffset.x, uiState.panOffset.y)
                            scale(uiState.zoomScale, uiState.zoomScale, pivot = Offset.Zero)
                        }) {
                            val liveTool = if (uiState.activeTool == ToolType.ERASER || isLiveSPenErase) {
                                ToolType.ERASER
                            } else {
                                uiState.activeTool
                            }
                            val liveStroke = StrokeItem(
                                id = "live",
                                tool = liveTool,
                                penType = uiState.penType,
                                colorArgb = if (liveTool == ToolType.HIGHLIGHTER) uiState.highlighterColor else uiState.penColor,
                                size = when (liveTool) {
                                    ToolType.HIGHLIGHTER -> uiState.highlighterSize
                                    ToolType.ERASER -> uiState.eraserSize
                                    else -> uiState.penSize
                                },
                                opacity = if (liveTool == ToolType.HIGHLIGHTER) uiState.highlighterOpacity else uiState.penOpacity,
                                points = livePoints
                            )
                            drawComposeStroke(liveStroke, isDarkCanvas = palette.isDark)
                        }
                    }

                    drawContext.canvas.restore()

                    // Layer C: Circular Eraser Cursor Preview while erasing
                    val cursorW = eraserCursorWorld
                    if (cursorW != null) {
                        withTransform({
                            translate(uiState.panOffset.x, uiState.panOffset.y)
                            scale(uiState.zoomScale, uiState.zoomScale, pivot = Offset.Zero)
                        }) {
                            val radius = uiState.eraserSize * 0.5f
                            drawCircle(
                                color = palette.textPrimary.copy(alpha = 0.12f),
                                radius = radius,
                                center = cursorW
                            )
                            drawCircle(
                                color = palette.textPrimary.copy(alpha = 0.72f),
                                radius = radius,
                                center = cursorW,
                                style = Stroke(width = 1.5f / uiState.zoomScale.coerceAtLeast(0.3f))
                            )
                        }
                    }

                    // Layer D: Live Select Preview (Rectangle or Freeform Lasso) & Active Selection Box
                    if (liveLassoPoints.size >= 2 || uiState.selectionBoundsWorld != null) {
                        withTransform({
                            translate(uiState.panOffset.x, uiState.panOffset.y)
                            scale(uiState.zoomScale, uiState.zoomScale, pivot = Offset.Zero)
                        }) {
                            val invZoom = 1f / uiState.zoomScale.coerceAtLeast(0.2f)
                            val dashEffect = PathEffect.dashPathEffect(
                                floatArrayOf(10f * invZoom, 7f * invZoom),
                                0f
                            )

                            if (liveLassoPoints.size >= 2) {
                                if (uiState.selectionMode == SelectionMode.RECTANGLE) {
                                    val p0 = liveLassoPoints.first()
                                    val p1 = liveLassoPoints.last()
                                    val rectLeft = min(p0.x, p1.x)
                                    val rectTop = min(p0.y, p1.y)
                                    val rectW = max(1f, kotlin.math.abs(p1.x - p0.x))
                                    val rectH = max(1f, kotlin.math.abs(p1.y - p0.y))
                                    val cornerR = 8f * invZoom
                                    drawRoundRect(
                                        color = Color(0xFF3B82F6).copy(alpha = 0.10f),
                                        topLeft = Offset(rectLeft, rectTop),
                                        size = Size(rectW, rectH),
                                        cornerRadius = CornerRadius(cornerR, cornerR)
                                    )
                                    drawRoundRect(
                                        color = Color(0xFF3B82F6).copy(alpha = 0.90f),
                                        topLeft = Offset(rectLeft, rectTop),
                                        size = Size(rectW, rectH),
                                        cornerRadius = CornerRadius(cornerR, cornerR),
                                        style = Stroke(
                                            width = 1.8f * invZoom,
                                            pathEffect = dashEffect
                                        )
                                    )
                                } else {
                                    val lassoPath = Path().apply {
                                        moveTo(liveLassoPoints[0].x, liveLassoPoints[0].y)
                                        for (i in 1 until liveLassoPoints.size) {
                                            lineTo(liveLassoPoints[i].x, liveLassoPoints[i].y)
                                        }
                                        close()
                                    }
                                    drawPath(
                                        path = lassoPath,
                                        color = Color(0xFF3B82F6).copy(alpha = 0.10f)
                                    )
                                    drawPath(
                                        path = lassoPath,
                                        color = Color(0xFF3B82F6).copy(alpha = 0.88f),
                                        style = Stroke(
                                            width = 1.8f * invZoom,
                                            cap = StrokeCap.Round,
                                            join = StrokeJoin.Round,
                                            pathEffect = dashEffect
                                        )
                                    )
                                }
                            }

                            val rawSelRect = uiState.selectionBoundsWorld
                            if (rawSelRect != null && uiState.hasLassoSelection) {
                                val selRect = if (isActivelyDraggingSelection) {
                                    rawSelRect.translate(selectionDragOffsetWorld.x, selectionDragOffsetWorld.y)
                                } else {
                                    rawSelRect
                                }
                                val cornerR = 12f * invZoom
                                drawRoundRect(
                                    color = Color(0xFF3B82F6).copy(alpha = 0.08f),
                                    topLeft = selRect.topLeft,
                                    size = Size(selRect.width, selRect.height),
                                    cornerRadius = CornerRadius(cornerR, cornerR)
                                )
                                drawRoundRect(
                                    color = Color(0xFF3B82F6).copy(alpha = 0.90f),
                                    topLeft = selRect.topLeft,
                                    size = Size(selRect.width, selRect.height),
                                    cornerRadius = CornerRadius(cornerR, cornerR),
                                    style = Stroke(
                                        width = 1.8f * invZoom,
                                        pathEffect = dashEffect
                                    )
                                )
                                val dotR = 4.2f * invZoom
                                listOf(
                                    selRect.topLeft,
                                    selRect.topRight,
                                    selRect.bottomLeft,
                                    selRect.bottomRight
                                ).forEach { corner ->
                                    drawCircle(
                                        color = Color.White,
                                        radius = dotR,
                                        center = corner
                                    )
                                    drawCircle(
                                        color = Color(0xFF2563EB),
                                        radius = dotR,
                                        center = corner,
                                        style = Stroke(width = 1.6f * invZoom)
                                    )
                                }
                            }
                        }
                    }
                }

                // Passive Shape Text & Canvas Text Layer (NO .liquidGlass modifiers inside backdropSource!)
                uiState.shapes.forEach { shapeItem ->
                    if (uiState.editingShapeId != shapeItem.id) {
                        val shapeShift = if (isActivelyDraggingSelection && shapeItem.id in uiState.selectedShapeIds) {
                            selectionDragOffsetWorld
                        } else {
                            Offset.Zero
                        }
                        PassiveShapeTextNode(
                            item = shapeItem,
                            worldShift = shapeShift,
                            zoomScale = uiState.zoomScale,
                            panOffset = uiState.panOffset
                        )
                    }
                }

                uiState.texts.forEach { textItem ->
                    if (uiState.editingTextId != textItem.id) {
                        val textShift = if (isActivelyDraggingSelection && textItem.id in uiState.selectedTextIds) {
                            selectionDragOffsetWorld
                        } else {
                            Offset.Zero
                        }
                        PassiveCanvasTextNode(
                            item = textItem,
                            worldShift = textShift,
                            zoomScale = uiState.zoomScale,
                            panOffset = uiState.panOffset,
                            reportLayout = !isActivelyDraggingSelection,
                            onMeasuredWorldLayout = { layout ->
                                viewModel.updateTextWorldLayout(textItem.id, layout)
                            }
                        )
                    }
                }
            }

            // 2. INTERACTIVE CANVAS CHROME LAYER (Sibling OUTSIDE liquidGlassBackdropSource so
            //    Liquid Glass delete/resize badges blur the canvas cleanly with zero cyclic recording!)
            Box(modifier = Modifier.fillMaxSize()) {
                uiState.images.forEach { imageItem ->
                    PlacedImageInteractiveOverlay(
                        item = imageItem,
                        isSelected = uiState.selectedImageId == imageItem.id,
                        zoomScale = uiState.zoomScale,
                        panOffset = uiState.panOffset,
                        enabled = !uiState.isActivelyDrawing && uiState.activeTool != ToolType.SELECT,
                        onStartTransform = { viewModel.beginObjectTransformSnapshot() },
                        onTransform = { panDeltaW, scaleF, rotDeg ->
                            viewModel.transformPlacedImage(imageItem.id, panDeltaW, scaleF, rotDeg)
                        },
                        onDelete = { viewModel.deletePlacedImage(imageItem.id) }
                    )
                }

                uiState.shapes.forEach { shapeItem ->
                    val shapeInteractive = !uiState.isActivelyDrawing &&
                        uiState.activeTool != ToolType.SELECT &&
                        (uiState.activeTool == ToolType.SHAPE ||
                            uiState.activeTool == ToolType.TEXT ||
                            uiState.selectedShapeId == shapeItem.id ||
                            uiState.editingShapeId == shapeItem.id)
                    CanvasShapeInteractiveOverlay(
                        item = shapeItem,
                        isSelected = uiState.selectedShapeId == shapeItem.id,
                        isEditing = uiState.editingShapeId == shapeItem.id,
                        interactive = shapeInteractive,
                        zoomScale = uiState.zoomScale,
                        panOffset = uiState.panOffset,
                        onSelect = { edit -> viewModel.selectShape(shapeItem.id, edit) },
                        onTextChange = { viewModel.updateShapeText(shapeItem.id, it) },
                        onStartTransform = { viewModel.beginObjectTransformSnapshot() },
                        onMove = { deltaW -> viewModel.moveShape(shapeItem.id, deltaW) },
                        onResize = { dw, dh -> viewModel.resizeShape(shapeItem.id, dw, dh) },
                        onDelete = { viewModel.deleteShape(shapeItem.id) }
                    )
                }

                uiState.texts.forEach { textItem ->
                    CanvasTextInteractiveOverlay(
                        item = textItem,
                        isSelected = uiState.selectedTextId == textItem.id,
                        isEditing = uiState.editingTextId == textItem.id,
                        interactive = uiState.activeTool != ToolType.SELECT,
                        zoomScale = uiState.zoomScale,
                        panOffset = uiState.panOffset,
                        onSelect = { edit -> viewModel.selectTextBox(textItem.id, edit) },
                        onTextChange = { viewModel.updateTextContent(textItem.id, it) },
                        onStartTransform = { viewModel.beginObjectTransformSnapshot() },
                        onTransform = { panDeltaW, scaleF ->
                            viewModel.transformTextBox(textItem.id, panDeltaW, scaleF)
                        },
                        onDelete = { viewModel.deleteTextBox(textItem.id) },
                        onMeasuredWorldLayout = { layout ->
                            viewModel.updateTextWorldLayout(textItem.id, layout)
                        }
                    )
                }

                val activeSelBounds = uiState.selectionBoundsWorld
                if (activeSelBounds != null && uiState.hasLassoSelection) {
                    val displayedBounds = if (isActivelyDraggingSelection) {
                        activeSelBounds.translate(selectionDragOffsetWorld.x, selectionDragOffsetWorld.y)
                    } else {
                        activeSelBounds
                    }
                    LassoSelectionDeleteBadge(
                        boundsWorld = displayedBounds,
                        viewportSize = viewportSize,
                        zoomScale = uiState.zoomScale,
                        panOffset = uiState.panOffset,
                        onDelete = viewModel::deleteLassoSelection
                    )
                }

                val activePastePrompt = canvasPastePrompt
                if (activePastePrompt != null) {
                    CanvasHoldPasteGlassPopup(
                        prompt = activePastePrompt,
                        viewportSize = viewportSize,
                        showCopy = uiState.hasCopyableSelection && activePastePrompt.isFinger,
                        onCopy = {
                            canvasPastePrompt = null
                            viewModel.copyCurrentSelection(context, copiedMsg)
                        },
                        onPaste = {
                            val targetWorld = activePastePrompt.worldPos
                            canvasPastePrompt = null
                            viewModel.pasteAtWorldPosition(context, targetWorld, emptyPasteMsg)
                        }
                    )
                }
            }

            // 3. FLOATING LIQUID GLASS TOP OVERLAYS (Icons stay crisp and steady while writing)
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.statusBars)
            ) {
                val isWideScreen = maxWidth >= 780.dp

                if (isWideScreen) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            TopLeftBackAndTitleRow(
                                title = uiState.title,
                                isEditingTitle = isEditingTitle,
                                onToggleEditTitle = { editing ->
                                    if (editing) {
                                        viewModel.beginTitleEdit()
                                        isEditingTitle = true
                                    } else {
                                        isEditingTitle = false
                                        viewModel.commitTitleEdit()
                                    }
                                },
                                onTitleChange = viewModel::updateBoardTitle,
                                onBack = {
                                    if (isEditingTitle) {
                                        isEditingTitle = false
                                        viewModel.commitTitleEdit()
                                    }
                                    viewModel.stopBoardSessionAndSave()
                                    onNavigateBack()
                                },
                                modifier = Modifier.align(Alignment.CenterStart)
                            )

                            CollapsibleHorizontalToolsBar(
                                visible = uiState.showHorizontalToolbar,
                                collapsed = uiState.horizontalToolbarCollapsed,
                                activeTool = uiState.activeTool,
                                activePenType = uiState.penType,
                                activeShapeKind = uiState.activeShapeKind,
                                selectionMode = uiState.selectionMode,
                                onToolTapped = viewModel::onToolTapped,
                                onToggleCollapsed = viewModel::toggleHorizontalToolbarCollapsed,
                                modifier = Modifier.align(Alignment.Center)
                            )

                            TopRightActionsCapsule(
                                activePopover = uiState.activePopover,
                                canUndo = uiState.canUndo,
                                canRedo = uiState.canRedo,
                                onUndoClick = viewModel::undo,
                                onRedoClick = viewModel::redo,
                                onImportClick = { viewModel.togglePopover(ActivePopover.IMPORT_MENU) },
                                onSettingsClick = { viewModel.togglePopover(ActivePopover.BOARD_SETTINGS) },
                                modifier = Modifier.align(Alignment.CenterEnd)
                            )
                        }

                        AnimatedVisibility(
                            visible = uiState.activeTool == ToolType.SELECT && uiState.showSelectionModeBar,
                            enter = fadeIn(spring(stiffness = Spring.StiffnessMedium)) +
                                expandVertically(expandFrom = Alignment.Top) +
                                scaleIn(initialScale = 0.90f),
                            exit = fadeOut(spring(stiffness = Spring.StiffnessMedium)) +
                                shrinkVertically(shrinkTowards = Alignment.Top) +
                                scaleOut(targetScale = 0.90f)
                        ) {
                            SelectionModeGlassBar(
                                selectionMode = uiState.selectionMode,
                                onModeChange = viewModel::setSelectionMode
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            TopLeftBackAndTitleRow(
                                title = uiState.title,
                                isEditingTitle = isEditingTitle,
                                onToggleEditTitle = { editing ->
                                    if (editing) {
                                        viewModel.beginTitleEdit()
                                        isEditingTitle = true
                                    } else {
                                        isEditingTitle = false
                                        viewModel.commitTitleEdit()
                                    }
                                },
                                onTitleChange = viewModel::updateBoardTitle,
                                onBack = {
                                    if (isEditingTitle) {
                                        isEditingTitle = false
                                        viewModel.commitTitleEdit()
                                    }
                                    viewModel.stopBoardSessionAndSave()
                                    onNavigateBack()
                                },
                                modifier = Modifier.weight(1f, fill = false)
                            )

                            Spacer(modifier = Modifier.width(6.dp))

                            TopRightActionsCapsule(
                                activePopover = uiState.activePopover,
                                canUndo = uiState.canUndo,
                                canRedo = uiState.canRedo,
                                onUndoClick = viewModel::undo,
                                onRedoClick = viewModel::redo,
                                onImportClick = { viewModel.togglePopover(ActivePopover.IMPORT_MENU) },
                                onSettingsClick = { viewModel.togglePopover(ActivePopover.BOARD_SETTINGS) }
                            )
                        }

                        CollapsibleHorizontalToolsBar(
                            visible = uiState.showHorizontalToolbar,
                            collapsed = uiState.horizontalToolbarCollapsed,
                            activeTool = uiState.activeTool,
                            activePenType = uiState.penType,
                            activeShapeKind = uiState.activeShapeKind,
                            selectionMode = uiState.selectionMode,
                            onToolTapped = viewModel::onToolTapped,
                            onToggleCollapsed = viewModel::toggleHorizontalToolbarCollapsed
                        )

                        AnimatedVisibility(
                            visible = uiState.activeTool == ToolType.SELECT && uiState.showSelectionModeBar,
                            enter = fadeIn(spring(stiffness = Spring.StiffnessMedium)) +
                                expandVertically(expandFrom = Alignment.Top) +
                                scaleIn(initialScale = 0.90f),
                            exit = fadeOut(spring(stiffness = Spring.StiffnessMedium)) +
                                shrinkVertically(shrinkTowards = Alignment.Top) +
                                scaleOut(targetScale = 0.90f)
                        ) {
                            SelectionModeGlassBar(
                                selectionMode = uiState.selectionMode,
                                onModeChange = viewModel::setSelectionMode
                            )
                        }
                    }
                }

                // 4. LIQUID GLASS POPOVERS (Morphing smoothly below the top capsules)
                val topPopoverPadding = if (isWideScreen || !uiState.showHorizontalToolbar) 74.dp else 132.dp

                val penPresetFavIdx = uiState.matchingFavouriteIndex(
                    com.savindu.slate.model.ToolPreset(
                        ToolType.PEN,
                        uiState.penColor,
                        uiState.penSize,
                        uiState.penOpacity,
                        uiState.penType
                    )
                )
                val highlighterPresetFavIdx = uiState.matchingFavouriteIndex(
                    com.savindu.slate.model.ToolPreset(
                        ToolType.HIGHLIGHTER,
                        uiState.highlighterColor,
                        uiState.highlighterSize,
                        uiState.highlighterOpacity
                    )
                )

                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = topPopoverPadding, start = 16.dp, end = 16.dp)
                ) {
                    LiquidPopoverContainer(
                        visible = uiState.activePopover == ActivePopover.PEN,
                        transformOrigin = TransformOrigin(0.20f, 0f)
                    ) {
                        BrushSettingsGlassPopover(
                            isHighlighter = false,
                            penType = uiState.penType,
                            colorArgb = uiState.penColor,
                            size = uiState.penSize,
                            opacity = uiState.penOpacity,
                            isAlreadyFavourite = penPresetFavIdx >= 0,
                            autoStraightenLines = uiState.autoStraightenLines,
                            onPenTypeChange = { viewModel.updatePenSettings(penType = it) },
                            onColorChange = { viewModel.updatePenSettings(color = it) },
                            onSizeChange = { viewModel.updatePenSettings(size = it) },
                            onOpacityChange = { viewModel.updatePenSettings(opacity = it) },
                            onToggleAutoStraighten = { viewModel.toggleAutoStraighten() },
                            onToggleFavourite = {
                                viewModel.addCurrentPenToFavourites(
                                    addedMessage = favAddedMsg,
                                    removedMessage = favRemovedMsg,
                                    limitMessage = favLimitMsg
                                )
                            }
                        )
                    }

                    LiquidPopoverContainer(
                        visible = uiState.activePopover == ActivePopover.ERASER,
                        transformOrigin = TransformOrigin(0.35f, 0f)
                    ) {
                        EraserSettingsGlassPopover(
                            eraserSize = uiState.eraserSize,
                            eraserMode = uiState.eraserMode,
                            onSizeChange = { viewModel.updateEraserSettings(size = it) },
                            onModeChange = { viewModel.updateEraserSettings(mode = it) }
                        )
                    }

                    LiquidPopoverContainer(
                        visible = uiState.activePopover == ActivePopover.HIGHLIGHTER,
                        transformOrigin = TransformOrigin(0.50f, 0f)
                    ) {
                        BrushSettingsGlassPopover(
                            isHighlighter = true,
                            colorArgb = uiState.highlighterColor,
                            size = uiState.highlighterSize,
                            opacity = uiState.highlighterOpacity,
                            isAlreadyFavourite = highlighterPresetFavIdx >= 0,
                            onColorChange = { viewModel.updateHighlighterSettings(color = it) },
                            onSizeChange = { viewModel.updateHighlighterSettings(size = it) },
                            onOpacityChange = { viewModel.updateHighlighterSettings(opacity = it) },
                            onToggleFavourite = {
                                viewModel.addCurrentPenToFavourites(
                                    addedMessage = favAddedMsg,
                                    removedMessage = favRemovedMsg,
                                    limitMessage = favLimitMsg
                                )
                            }
                        )
                    }

                    LiquidPopoverContainer(
                        visible = uiState.activePopover == ActivePopover.TEXT,
                        transformOrigin = TransformOrigin(0.62f, 0f)
                    ) {
                        TextSettingsGlassPopover(
                            textColorArgb = uiState.textColor,
                            fontSize = uiState.textSize,
                            onColorChange = { viewModel.updateTextSettings(color = it) },
                            onSizeChange = { viewModel.updateTextSettings(fontSize = it) }
                        )
                    }

                    LiquidPopoverContainer(
                        visible = uiState.activePopover == ActivePopover.SHAPE,
                        transformOrigin = TransformOrigin(0.76f, 0f)
                    ) {
                        ShapeSettingsGlassPopover(
                            selectedKind = uiState.activeShapeKind,
                            colorArgb = uiState.shapeColor,
                            strokeWidth = uiState.shapeStrokeWidth,
                            fillAlpha = uiState.shapeFillAlpha,
                            fontSize = uiState.shapeFontSize,
                            onKindChange = { viewModel.updateShapeSettings(kind = it) },
                            onColorChange = { viewModel.updateShapeSettings(color = it) },
                            onStrokeWidthChange = { viewModel.updateShapeSettings(strokeWidth = it) },
                            onFillAlphaChange = { viewModel.updateShapeSettings(fillAlpha = it) },
                            onFontSizeChange = { viewModel.updateShapeSettings(fontSize = it) }
                        )
                    }
                }

                // Top-Right Popovers (Import Image, Page Templates, Board Settings & Share)
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 68.dp, end = 16.dp)
                ) {
                    LiquidPopoverContainer(
                        visible = uiState.activePopover == ActivePopover.IMPORT_MENU,
                        transformOrigin = TransformOrigin(0.80f, 0f)
                    ) {
                        ImportImageGlassPopover(
                            onPickPhoto = {
                                viewModel.dismissPopoversAndSelections()
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onPasteClipboard = {
                                viewModel.dismissPopoversAndSelections()
                                val centerWorld = screenCenterToWorld(
                                    viewportSize,
                                    uiState.zoomScale,
                                    uiState.panOffset
                                )
                                viewModel.pasteAtWorldPosition(context, centerWorld, emptyPasteMsg)
                            }
                        )
                    }

                    LiquidPopoverContainer(
                        visible = uiState.activePopover == ActivePopover.TEMPLATE_MENU,
                        transformOrigin = TransformOrigin(0.88f, 0f)
                    ) {
                        PageTemplateGlassPopover(
                            selectedTemplate = uiState.pageTemplate,
                            onSelectTemplate = viewModel::setPageTemplate
                        )
                    }

                    LiquidPopoverContainer(
                        visible = uiState.activePopover == ActivePopover.BOARD_SETTINGS,
                        transformOrigin = TransformOrigin(0.95f, 0f)
                    ) {
                        BoardSettingsGlassPopover(
                            currentTemplate = uiState.pageTemplate,
                            lockHorizontalScroll = uiState.lockHorizontalScroll,
                            lockVerticalScroll = uiState.lockVerticalScroll,
                            showHorizontalToolbar = uiState.showHorizontalToolbar,
                            backupEnabled = uiState.backupEnabled,
                            onNewNoteClick = {
                                viewModel.dismissPopoversAndSelections()
                                viewModel.createAndOpenSlate { newId ->
                                    onNavigateToNewSlate(newId)
                                }
                            },
                            onShareClick = {
                                viewModel.togglePopover(ActivePopover.SHARE_MENU)
                            },
                            onOpenTemplatesClick = {
                                viewModel.togglePopover(ActivePopover.TEMPLATE_MENU)
                            },
                            onToggleHorizontalLock = viewModel::toggleHorizontalScrollLock,
                            onToggleVerticalLock = viewModel::toggleVerticalScrollLock,
                            onToggleHorizontalToolbar = viewModel::toggleHorizontalToolbar,
                            onToggleBackup = viewModel::toggleCurrentSlateBackup
                        )
                    }

                    LiquidPopoverContainer(
                        visible = uiState.activePopover == ActivePopover.SHARE_MENU,
                        transformOrigin = TransformOrigin(0.92f, 0f)
                    ) {
                        val solidBgArgb = if (palette.isDark) 0xFF12151C.toInt() else 0xFFF7F8FA.toInt()
                        val shareLinkCreatingMsg = stringResource(R.string.share_link_creating)
                        val shareLinkSignInMsg = stringResource(R.string.share_link_sign_in_needed)
                        val shareLinkBodyTemplate = stringResource(R.string.share_link_body_template)

                        ShareExportGlassPopover(
                            selectedPdfQuality = uiState.selectedPdfQuality,
                            onSelectPdfQuality = viewModel::setPdfExportQuality,
                            onShareDriveLink = {
                                viewModel.shareEditableDriveLink(
                                    activity = context.findBoardHostActivity(),
                                    onLaunchConsent = onLaunchDriveConsent,
                                    onLaunchActivityConsent = onLaunchDriveActivityConsent,
                                    preparingNotice = shareLinkCreatingMsg,
                                    signInNeededNotice = shareLinkSignInMsg
                                ) { shareUrl, slateTitle ->
                                    val shareBody = String.format(shareLinkBodyTemplate, slateTitle, shareUrl)
                                    launchAndroidShareTextSheet(context, shareBody, slateTitle)
                                }
                            },
                            onExportOriginalSlate = {
                                viewModel.exportBoardOriginalSlate { shareUri ->
                                    launchAndroidShareFileSheet(
                                        context = context,
                                        uri = shareUri,
                                        mimeType = "application/octet-stream",
                                        title = uiState.title
                                    )
                                }
                            },
                            onExportPdfA4 = {
                                viewModel.exportBoardPdfA4(
                                    solidBgColorArgb = solidBgArgb,
                                    quality = uiState.selectedPdfQuality
                                ) { shareUri ->
                                    launchAndroidShareFileSheet(
                                        context = context,
                                        uri = shareUri,
                                        mimeType = "application/pdf",
                                        title = uiState.title
                                    )
                                }
                            },
                            onSavePdf = {
                                viewModel.exportBoardPdfForSave(
                                    solidBgColorArgb = solidBgArgb,
                                    quality = uiState.selectedPdfQuality
                                ) { cacheUri, suggestedFileName ->
                                    pendingSavePdfUri = cacheUri
                                    savePdfLauncher.launch(suggestedFileName)
                                }
                            }
                        )
                    }
                }

                // 5. MOVEABLE VERTICAL FAVOURITES CAPSULE (Vertical-axis gliding + Left/Right side docking)
                val isBrushToolSelected = uiState.activeTool == ToolType.PEN ||
                    uiState.activeTool == ToolType.HIGHLIGHTER
                val isCurrentBrushSaved = uiState.matchingFavouriteIndex() >= 0
                val canQuickAddCurrentBrush = isBrushToolSelected &&
                    !isCurrentBrushSaved &&
                    uiState.favourites.size < SlateViewModel.MAX_FAVOURITES

                if (uiState.favourites.isNotEmpty() || canQuickAddCurrentBrush) {
                    val density = LocalDensity.current
                    val navBarBottomPx = WindowInsets.navigationBars.getBottom(density).toFloat()
                    var favBarSize by remember { mutableStateOf(IntSize.Zero) }
                    var isDraggingFavBar by remember { mutableStateOf(false) }
                    var dragFavXPx by remember { mutableFloatStateOf(0f) }
                    var dragFavYPx by remember { mutableFloatStateOf(0f) }

                    val edgeMarginPx = with(density) { 14.dp.toPx() }
                    val barWidthPx = if (favBarSize.width > 0) {
                        favBarSize.width.toFloat()
                    } else {
                        with(density) { 60.dp.toPx() }
                    }
                    val barHeightPx = if (favBarSize.height > 0) {
                        favBarSize.height.toFloat()
                    } else {
                        with(density) { 260.dp.toPx() }
                    }
                    val containerWidthPx = constraints.maxWidth.toFloat()
                        .coerceAtLeast(barWidthPx + edgeMarginPx * 2f)
                    val containerHeightPx = constraints.maxHeight.toFloat()
                        .coerceAtLeast(barHeightPx + 32f)

                    val leftDockXPx = edgeMarginPx
                    val rightDockXPx = (containerWidthPx - barWidthPx - edgeMarginPx)
                        .coerceAtLeast(edgeMarginPx)
                    val minTopYPx = with(density) {
                        (if (isWideScreen || !uiState.showHorizontalToolbar) 76.dp else 132.dp).toPx()
                    }

                    val effectiveOnLeft = if (isDraggingFavBar) {
                        (dragFavXPx + barWidthPx * 0.5f) < (containerWidthPx * 0.5f)
                    } else {
                        uiState.favouritesOnLeft
                    }
                    val bottomReservePx = navBarBottomPx + with(density) { 78.dp.toPx() }
                    val maxTopYPx = (containerHeightPx - barHeightPx - bottomReservePx)
                        .coerceAtLeast(minTopYPx)
                    val verticalRangePx = (maxTopYPx - minTopYPx).coerceAtLeast(0f)

                    val targetFavXPx = if (uiState.favouritesOnLeft) leftDockXPx else rightDockXPx
                    val targetFavYPx = minTopYPx + verticalRangePx * uiState.favouritesVerticalBias.coerceIn(0f, 1f)

                    val animatedFavXPx by animateFloatAsState(
                        targetValue = if (isDraggingFavBar) dragFavXPx else targetFavXPx,
                        animationSpec = if (isDraggingFavBar) {
                            spring(stiffness = Spring.StiffnessHigh)
                        } else {
                            spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)
                        },
                        label = "favBarX"
                    )
                    val animatedFavYPx by animateFloatAsState(
                        targetValue = if (isDraggingFavBar) dragFavYPx else targetFavYPx,
                        animationSpec = if (isDraggingFavBar) {
                            spring(stiffness = Spring.StiffnessHigh)
                        } else {
                            spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMedium)
                        },
                        label = "favBarY"
                    )

                    val displayFavX = if (isDraggingFavBar) dragFavXPx else animatedFavXPx
                    val displayFavY = if (isDraggingFavBar) dragFavYPx else animatedFavYPx

                    val latestTargetX by rememberUpdatedState(targetFavXPx)
                    val latestTargetY by rememberUpdatedState(targetFavYPx)
                    val latestContainerW by rememberUpdatedState(containerWidthPx)
                    val latestContainerH by rememberUpdatedState(containerHeightPx)
                    val latestBarW by rememberUpdatedState(barWidthPx)
                    val latestBarH by rememberUpdatedState(barHeightPx)
                    val latestMinTopY by rememberUpdatedState(minTopYPx)
                    val latestMaxTopY by rememberUpdatedState(maxTopYPx)
                    val latestNavBottom by rememberUpdatedState(navBarBottomPx)

                    Box(
                        modifier = Modifier
                            .offset {
                                IntOffset(displayFavX.roundToInt(), displayFavY.roundToInt())
                            }
                            .onSizeChanged { favBarSize = it }
                            .pointerInput(Unit) {
                                val touchSlop = viewConfiguration.touchSlop
                                val leftBottomClearPx = 78.dp.toPx()
                                val rightBottomClearPx = 78.dp.toPx()

                                awaitEachGesture {
                                    val down = awaitPointerEvent(PointerEventPass.Initial)
                                        .changes.firstOrNull { it.changedToDown() }
                                        ?: return@awaitEachGesture
                                    val pointerId = down.id
                                    var accDx = 0f
                                    var accDy = 0f
                                    var dragging = false

                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Initial)
                                        val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                        if (!change.pressed) {
                                            if (dragging) {
                                                change.consume()
                                            }
                                            break
                                        }

                                        val step = change.position - change.previousPosition
                                        accDx += step.x
                                        accDy += step.y

                                        if (!dragging && hypot(accDx, accDy) > touchSlop) {
                                            dragging = true
                                            dragFavXPx = (latestTargetX + accDx).coerceIn(
                                                0f,
                                                (latestContainerW - latestBarW).coerceAtLeast(0f)
                                            )
                                            dragFavYPx = (latestTargetY + accDy).coerceIn(
                                                latestMinTopY,
                                                latestMaxTopY
                                            )
                                            isDraggingFavBar = true
                                            hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            change.consume()
                                        } else if (dragging) {
                                            dragFavXPx = (dragFavXPx + step.x).coerceIn(
                                                0f,
                                                (latestContainerW - latestBarW).coerceAtLeast(0f)
                                            )
                                            dragFavYPx = (dragFavYPx + step.y).coerceIn(
                                                latestMinTopY,
                                                latestMaxTopY
                                            )
                                            change.consume()
                                        }
                                    }

                                    if (dragging) {
                                        val finalCenterX = dragFavXPx + latestBarW * 0.5f
                                        val snapLeft = finalCenterX < (latestContainerW * 0.5f)
                                        val finalMinY = latestMinTopY
                                        val finalBottomReserve = latestNavBottom +
                                            if (snapLeft) leftBottomClearPx else rightBottomClearPx
                                        val finalMaxY = (latestContainerH - latestBarH - finalBottomReserve)
                                            .coerceAtLeast(finalMinY)
                                        val clampedY = dragFavYPx.coerceIn(finalMinY, finalMaxY)
                                        val spanY = finalMaxY - finalMinY
                                        val nextBias = if (spanY > 1f) {
                                            ((clampedY - finalMinY) / spanY).coerceIn(0f, 1f)
                                        } else {
                                            0.5f
                                        }
                                        viewModel.updateFavouritesBarPlacement(
                                            onLeft = snapLeft,
                                            verticalBias = nextBias
                                        )
                                        isDraggingFavBar = false
                                    }
                                }
                            }
                            .testTag("favourites_movable_container")
                    ) {
                        FavouritesVerticalGlassCapsule(
                            favourites = uiState.favourites,
                            activeIndex = if (isBrushToolSelected) uiState.activeFavouriteIndex else -1,
                            canQuickAddCurrentBrush = canQuickAddCurrentBrush,
                            isCustomizing = uiState.isCustomizingFavourites,
                            onSelectSlot = viewModel::selectFavouriteSlot,
                            onSaveSlot = { slotIdx ->
                                viewModel.saveCurrentToFavouriteSlot(slotIdx, favSavedMsg)
                            },
                            onAddCurrentBrush = {
                                viewModel.addCurrentPenToFavourites(
                                    addedMessage = favAddedMsg,
                                    removedMessage = favRemovedMsg,
                                    limitMessage = favLimitMsg
                                )
                            },
                            onRemoveSlot = { slotIdx ->
                                viewModel.removeFavouriteSlot(slotIdx, favRemovedMsg)
                            },
                            onToggleCustomize = viewModel::toggleCustomizeFavourites
                        )
                    }
                }

                // 6. SUBTLE "SAVED" / STATUS / PDF EXPORT PROGRESS LIQUID GLASS INDICATOR
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(bottom = 16.dp)
                ) {
                    val exportProgress = uiState.pdfExportProgress
                    AnimatedVisibility(
                        visible = exportProgress != null,
                        enter = fadeIn() + scaleIn(initialScale = 0.90f),
                        exit = fadeOut() + scaleOut(targetScale = 0.90f)
                    ) {
                        val p = exportProgress ?: return@AnimatedVisibility
                        val stageText = when (p.stage) {
                            com.savindu.slate.data.SlateExportManager.PdfExportStage.MEASURING ->
                                stringResource(R.string.pdf_progress_measuring)
                            com.savindu.slate.data.SlateExportManager.PdfExportStage.PREPARING_IMAGES ->
                                if (p.totalItems > 0) {
                                    stringResource(R.string.pdf_progress_images_count, p.currentItem, p.totalItems)
                                } else {
                                    stringResource(R.string.pdf_progress_images)
                                }
                            com.savindu.slate.data.SlateExportManager.PdfExportStage.DRAWING ->
                                stringResource(R.string.pdf_progress_drawing)
                            com.savindu.slate.data.SlateExportManager.PdfExportStage.WRITING ->
                                stringResource(R.string.pdf_progress_writing)
                        }
                        val pct = (p.fraction.coerceIn(0f, 1f) * 100f).roundToInt()
                        GlassCapsule(
                            cornerRadius = 22.dp,
                            isMenu = true,
                            modifier = Modifier
                                .widthIn(min = 210.dp, max = 290.dp)
                                .testTag("pdf_export_progress_pill")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = stageText,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = palette.textPrimary
                                    )
                                    Text(
                                        text = "$pct%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.textSecondary
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { p.fraction.coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(CircleShape),
                                    color = palette.textPrimary,
                                    trackColor = palette.textPrimary.copy(alpha = 0.16f)
                                )
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = exportProgress == null && (uiState.showSavedBadge || uiState.toastMessage != null),
                        enter = fadeIn() + scaleIn(initialScale = 0.90f),
                        exit = fadeOut() + scaleOut(targetScale = 0.90f)
                    ) {
                        val label = uiState.toastMessage ?: stringResource(R.string.saved_indicator)
                        GlassCapsule(
                            cornerRadius = 999.dp,
                            modifier = Modifier.testTag("saved_glass_indicator")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                SlateVectorIcon(
                                    icon = SlateIconType.CHECK,
                                    contentDescription = null,
                                    size = 16.dp,
                                    tint = palette.iconTint
                                )
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = palette.textPrimary
                                )
                            }
                        }
                    }
                }

                // 7. BOTTOM-LEFT FLOATING UNIFIED LIQUID GLASS ZOOM + LOCK PILL
                val zoomLockedNotice = stringResource(R.string.zoom_locked_notice)
                val zoomUnlockedNotice = stringResource(R.string.zoom_unlocked_notice)

                ZoomAndLockGlassPill(
                    zoomScale = uiState.zoomScale,
                    zoomLocked = uiState.zoomLocked,
                    onResetZoom = {
                        val centerScreen = if (viewportSize.width > 0 && viewportSize.height > 0) {
                            Offset(viewportSize.width / 2f, viewportSize.height / 2f)
                        } else {
                            Offset(540f, 960f)
                        }
                        viewModel.resetZoomToDefault(centerScreen, zoomLockedNotice)
                    },
                    onToggleZoomLock = {
                        viewModel.toggleZoomLock(
                            lockedNotice = zoomLockedNotice,
                            unlockedNotice = zoomUnlockedNotice
                        )
                    },
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(start = 16.dp, bottom = 16.dp)
                )

                // 8. BOTTOM-RIGHT FLOATING LIQUID GLASS SCREEN COORDINATES PILL
                ScreenCoordinatesGlassPill(
                    zoomScale = uiState.zoomScale,
                    panOffset = uiState.panOffset,
                    onResetOrigin = viewModel::resetPanToOrigin,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(end = 16.dp, bottom = 16.dp)
                )
            }
        }
    }
}

@Composable
private fun TopLeftBackAndTitleRow(
    title: String,
    isEditingTitle: Boolean,
    onToggleEditTitle: (Boolean) -> Unit,
    onTitleChange: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSlatePalette.current
    val focusRequester = remember { FocusRequester() }
    val titleInteraction = remember { MutableInteractionSource() }
    val titlePressed by titleInteraction.collectIsPressedAsState()

    val pillScale by animateFloatAsState(
        targetValue = if (titlePressed && !isEditingTitle) 0.94f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "titlePillScale"
    )
    val pillBrighten by animateFloatAsState(
        targetValue = if (titlePressed && !isEditingTitle) palette.glassPressedBrightenAlpha else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "titlePillBrighten"
    )

    LaunchedEffect(isEditingTitle) {
        if (isEditingTitle) {
            focusRequester.requestFocus()
        }
    }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        GlassCircleButton(
            icon = SlateIconType.BACK,
            contentDescription = stringResource(R.string.action_back),
            onClick = onBack,
            size = 48.dp,
            iconSize = 24.dp,
            testTagName = "board_back_button"
        )

        GlassCapsule(
            cornerRadius = 999.dp,
            brightenAlpha = pillBrighten,
            modifier = Modifier
                .widthIn(min = 84.dp, max = 160.dp)
                .defaultMinSize(minHeight = 48.dp)
                .graphicsLayer {
                    scaleX = pillScale
                    scaleY = pillScale
                }
                .clickable(
                    interactionSource = titleInteraction,
                    indication = null,
                    onClick = { if (!isEditingTitle) onToggleEditTitle(true) }
                )
                .testTag("board_title_pill")
        ) {
            Box(
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (isEditingTitle) {
                    val renamePlaceholder = stringResource(R.string.rename_slate_placeholder)
                    BasicTextField(
                        value = title,
                        onValueChange = onTitleChange,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = palette.textPrimary,
                            fontWeight = FontWeight.Medium
                        ),
                        cursorBrush = SolidColor(palette.textPrimary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(
                            onDone = { onToggleEditTitle(false) }
                        ),
                        decorationBox = { innerTextField ->
                            Box(contentAlignment = Alignment.CenterStart) {
                                if (title.isEmpty()) {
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
                            .testTag("board_title_input")
                    )
                } else {
                    Text(
                        text = title.ifBlank { stringResource(R.string.untitled_slate) },
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = FontWeight.Medium
                        ),
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun CollapsibleHorizontalToolsBar(
    visible: Boolean,
    collapsed: Boolean,
    activeTool: ToolType,
    activePenType: PenType,
    activeShapeKind: ShapeKind,
    selectionMode: SelectionMode,
    onToolTapped: (ToolType) -> Unit,
    onToggleCollapsed: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSlatePalette.current
    val activeToolIcon = when (activeTool) {
        ToolType.PEN -> penTypeToIcon(activePenType)
        ToolType.ERASER -> SlateIconType.ERASER
        ToolType.HIGHLIGHTER -> SlateIconType.HIGHLIGHTER
        ToolType.TEXT -> SlateIconType.TEXT
        ToolType.SHAPE -> shapeKindToIcon(activeShapeKind)
        ToolType.SELECT -> if (selectionMode == SelectionMode.RECTANGLE) {
            SlateIconType.SELECT_RECT
        } else {
            SlateIconType.SELECT
        }
    }

    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(spring(stiffness = Spring.StiffnessMedium)) +
            expandVertically(expandFrom = Alignment.Top) +
            scaleIn(initialScale = 0.92f),
        exit = fadeOut(spring(stiffness = Spring.StiffnessMedium)) +
            shrinkVertically(shrinkTowards = Alignment.Top) +
            scaleOut(targetScale = 0.92f)
    ) {
        AnimatedContent(
            targetState = collapsed,
            transitionSpec = {
                (fadeIn(spring(stiffness = Spring.StiffnessMedium)) +
                    scaleIn(initialScale = 0.90f, animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium)))
                    .togetherWith(
                        fadeOut(spring(stiffness = Spring.StiffnessMedium)) +
                            scaleOut(targetScale = 0.90f)
                    )
            },
            contentAlignment = Alignment.Center,
            label = "horizontalToolbarCollapse"
        ) { isCollapsed ->
            if (isCollapsed) {
                GlassCapsule(
                    cornerRadius = 999.dp,
                    modifier = Modifier
                        .testTag("expand_horizontal_toolbar_button")
                        .clickable(onClick = onToggleCollapsed)
                ) {
                    Row(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(palette.glassBubbleActive)
                                .border(
                                    width = 1.dp,
                                    color = Color.White.copy(alpha = if (palette.isDark) 0.28f else 0.60f),
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            SlateVectorIcon(
                                icon = activeToolIcon,
                                contentDescription = null,
                                size = 21.dp,
                                tint = palette.textPrimary
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(28.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            SlateVectorIcon(
                                icon = SlateIconType.CHEVRON_DOWN,
                                contentDescription = stringResource(R.string.expand_horizontal_toolbar),
                                size = 18.dp,
                                tint = palette.iconTint
                            )
                        }
                    }
                }
            } else {
                TopCenterToolsCapsule(
                    activeTool = activeTool,
                    activePenType = activePenType,
                    activeShapeKind = activeShapeKind,
                    selectionMode = selectionMode,
                    onToolTapped = onToolTapped,
                    onCollapseClick = onToggleCollapsed,
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                )
            }
        }
    }
}

@Composable
private fun TopCenterToolsCapsule(
    activeTool: ToolType,
    activePenType: PenType,
    activeShapeKind: ShapeKind,
    selectionMode: SelectionMode,
    onToolTapped: (ToolType) -> Unit,
    onCollapseClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val palette = LocalSlatePalette.current
    val tools = listOf(
        ToolType.PEN,
        ToolType.ERASER,
        ToolType.HIGHLIGHTER,
        ToolType.TEXT,
        ToolType.SHAPE,
        ToolType.SELECT
    )
    val selectedIdx = tools.indexOf(activeTool).coerceAtLeast(0)
    val penIcon = penTypeToIcon(activePenType)
    val shapeIcon = if (activeTool == ToolType.SHAPE) {
        shapeKindToIcon(activeShapeKind)
    } else {
        SlateIconType.SHAPES
    }
    val selectIcon = if (selectionMode == SelectionMode.RECTANGLE) {
        SlateIconType.SELECT_RECT
    } else {
        SlateIconType.SELECT
    }

    SlidingToolGlassCapsule(
        selectedIndex = selectedIdx,
        icons = listOf(
            penIcon to stringResource(R.string.tool_pen),
            SlateIconType.ERASER to stringResource(R.string.tool_eraser),
            SlateIconType.HIGHLIGHTER to stringResource(R.string.tool_highlighter),
            SlateIconType.TEXT to stringResource(R.string.tool_text),
            shapeIcon to stringResource(R.string.tool_shape),
            selectIcon to stringResource(R.string.tool_select)
        ),
        testTags = listOf(
            "tool_pen_button",
            "tool_eraser_button",
            "tool_highlighter_button",
            "tool_text_button",
            "tool_shape_button",
            "tool_select_button"
        ),
        onToolTapped = { idx -> onToolTapped(tools[idx]) },
        trailingContent = if (onCollapseClick != null) {
            {
                Box(
                    modifier = Modifier
                        .testTag("collapse_horizontal_toolbar_button")
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onCollapseClick),
                    contentAlignment = Alignment.Center
                ) {
                    SlateVectorIcon(
                        icon = SlateIconType.CHEVRON_DOWN,
                        contentDescription = stringResource(R.string.collapse_horizontal_toolbar),
                        size = 18.dp,
                        tint = palette.iconTint,
                        modifier = Modifier.graphicsLayer { rotationZ = 180f }
                    )
                }
            }
        } else {
            null
        },
        modifier = modifier.testTag("top_center_tools_capsule")
    )
}

@Composable
private fun TopRightActionsCapsule(
    activePopover: ActivePopover,
    canUndo: Boolean,
    canRedo: Boolean,
    onUndoClick: () -> Unit,
    onRedoClick: () -> Unit,
    onImportClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    GlassCapsule(
        cornerRadius = 999.dp,
        modifier = modifier.testTag("top_right_actions_capsule")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlassCapsuleIconButton(
                icon = SlateIconType.UNDO,
                contentDescription = stringResource(R.string.action_undo),
                onClick = onUndoClick,
                enabled = canUndo,
                buttonSize = 40.dp,
                iconSize = 23.dp,
                testTagName = "undo_button"
            )
            GlassCapsuleIconButton(
                icon = SlateIconType.REDO,
                contentDescription = stringResource(R.string.action_redo),
                onClick = onRedoClick,
                enabled = canRedo,
                buttonSize = 40.dp,
                iconSize = 23.dp,
                testTagName = "redo_button"
            )
            GlassCapsuleIconButton(
                icon = SlateIconType.IMAGE,
                contentDescription = stringResource(R.string.action_import_image),
                onClick = onImportClick,
                isActive = activePopover == ActivePopover.IMPORT_MENU,
                buttonSize = 40.dp,
                iconSize = 23.dp,
                testTagName = "action_import_image_button"
            )
            GlassCapsuleIconButton(
                icon = SlateIconType.SETTINGS,
                contentDescription = stringResource(R.string.action_settings),
                onClick = onSettingsClick,
                isActive = activePopover == ActivePopover.BOARD_SETTINGS ||
                    activePopover == ActivePopover.SHARE_MENU ||
                    activePopover == ActivePopover.TEMPLATE_MENU,
                buttonSize = 40.dp,
                iconSize = 23.dp,
                testTagName = "board_settings_button"
            )
        }
    }
}

/**
 * Interactive overlay for Placed Images (lives OUTSIDE liquidGlassBackdropSource).
 */
@Composable
private fun PlacedImageInteractiveOverlay(
    item: PlacedImageItem,
    isSelected: Boolean,
    zoomScale: Float,
    panOffset: Offset,
    enabled: Boolean,
    onStartTransform: () -> Unit,
    onTransform: (panWorld: Offset, scaleFactor: Float, rotationDeg: Float) -> Unit,
    onDelete: () -> Unit
) {
    // Interior of placed images must never capture pointer input so stylus/finger writing passes
    // straight through to the Canvas, while finger drag on a selected image is handled on Canvas.
    if (!isSelected || !enabled) return

    val density = LocalDensity.current
    val screenLeft = item.x * zoomScale + panOffset.x
    val screenTop = item.y * zoomScale + panOffset.y
    val screenW = item.width * zoomScale
    val screenH = item.height * zoomScale

    if (!screenLeft.isFinite() || !screenTop.isFinite() || screenW < 6f || screenH < 6f) return

    val widthDp = with(density) { screenW.toDp() }
    val heightDp = with(density) { screenH.toDp() }

    Box(
        modifier = Modifier
            .offset { IntOffset(screenLeft.roundToInt(), screenTop.roundToInt()) }
            .size(widthDp, heightDp)
            .graphicsLayer {
                scaleX = item.scale
                scaleY = item.scale
                rotationZ = item.rotation
            }
            .testTag("image_selection_box_${item.id}")
    ) {
        val alignments = listOf(
            Alignment.TopStart,
            Alignment.TopEnd,
            Alignment.BottomStart,
            Alignment.BottomEnd
        )
        alignments.forEachIndexed { idx, align ->
            if (idx == 1) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 24.dp, y = (-24).dp)
                        .size(48.dp)
                        .testTag("image_delete_touch_${item.id}")
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onDelete
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(5.2.dp)
                            .testTag("image_delete_button_${item.id}")
                            .liquidGlass(
                                shape = CircleShape,
                                surfaceColorOverride = Color.White.copy(alpha = 0.06f)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        SlateVectorIcon(
                            icon = SlateIconType.CLOSE,
                            contentDescription = stringResource(R.string.delete_item),
                            size = 2.6.dp,
                            tint = Color.Black,
                            strokeWidthDp = 0.75.dp
                        )
                    }
                }
            } else {
                val isLeft = align == Alignment.TopStart || align == Alignment.BottomStart
                val isTop = align == Alignment.TopStart
                Box(
                    modifier = Modifier
                        .align(align)
                        .offset(
                            x = if (isLeft) (-24).dp else 24.dp,
                            y = if (isTop) (-24).dp else 24.dp
                        )
                        .size(48.dp)
                        .testTag("image_resize_touch_${item.id}_$idx")
                        .pointerInput(item.id, idx) {
                            var started = false
                            detectDragGestures(
                                onDragStart = {
                                    if (!started) {
                                        onStartTransform()
                                        started = true
                                    }
                                },
                                onDragEnd = { started = false },
                                onDragCancel = { started = false },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    val signX = if (align == Alignment.BottomEnd) 1f else -1f
                                    val signY = if (align == Alignment.TopStart) -1f else 1f
                                    val diag = (dragAmount.x * signX + dragAmount.y * signY) * 0.5f
                                    val baseSpan = max(60f, hypot(screenW, screenH) * 0.5f)
                                    val scaleFactor = (1f + diag / baseSpan).coerceIn(0.85f, 1.18f)
                                    val rotDelta = ((dragAmount.y * signX - dragAmount.x * signY) / baseSpan) * 14f
                                    onTransform(Offset.Zero, scaleFactor, rotDelta)
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(1.4.dp)
                            .testTag("image_resize_handle_${item.id}_$idx")
                            .clip(CircleShape)
                            .background(Color(0xFF2563EB))
                            .border(
                                width = 0.3.dp,
                                color = Color.White,
                                shape = CircleShape
                            )
                    )
                }
            }
        }
    }
}

@Composable
private fun LassoSelectionDeleteBadge(
    boundsWorld: Rect,
    viewportSize: IntSize,
    zoomScale: Float,
    panOffset: Offset,
    onDelete: () -> Unit
) {
    val rawRight = boundsWorld.right * zoomScale + panOffset.x
    val rawTop = boundsWorld.top * zoomScale + panOffset.y
    if (!rawRight.isFinite() || !rawTop.isFinite()) return

    val density = LocalDensity.current
    val badgeSizePx = with(density) { 40.dp.toPx() }
    val halfBadge = badgeSizePx * 0.5f

    val maxX = if (viewportSize.width > 0) (viewportSize.width - badgeSizePx - 12f).coerceAtLeast(12f) else rawRight
    val maxY = if (viewportSize.height > 0) (viewportSize.height - badgeSizePx - 24f).coerceAtLeast(12f) else rawTop
    val minTopY = with(density) { 120.dp.toPx() }

    val targetX = (rawRight - halfBadge).coerceIn(12f, max(12f, maxX))
    val targetY = (rawTop - badgeSizePx * 1.15f).coerceIn(min(minTopY, maxY), max(12f, maxY))

    Box(
        modifier = Modifier
            .offset {
                IntOffset(targetX.roundToInt(), targetY.roundToInt())
            }
            .testTag("delete_lasso_selection_button")
            .size(40.dp)
            .liquidGlass(shape = CircleShape)
            .clickable(onClick = onDelete),
        contentAlignment = Alignment.Center
    ) {
        SlateVectorIcon(
            icon = SlateIconType.TRASH,
            contentDescription = stringResource(R.string.delete_selection),
            size = 19.dp,
            tint = Color(0xFFE11D48)
        )
    }
}

@Composable
private fun CanvasHoldPasteGlassPopup(
    prompt: CanvasPastePrompt,
    viewportSize: IntSize,
    showCopy: Boolean,
    onCopy: () -> Unit,
    onPaste: () -> Unit
) {
    val palette = LocalSlatePalette.current
    val density = LocalDensity.current
    var measuredSize by remember { mutableStateOf(IntSize.Zero) }

    val estWidthPx = if (measuredSize.width > 0) {
        measuredSize.width.toFloat()
    } else {
        with(density) { (if (showCopy) 216.dp else 118.dp).toPx() }
    }
    val estHeightPx = if (measuredSize.height > 0) {
        measuredSize.height.toFloat()
    } else {
        with(density) { 52.dp.toPx() }
    }
    val verticalGapPx = with(density) { 18.dp.toPx() }
    val minTopPx = with(density) { 116.dp.toPx() }
    val edgePadPx = with(density) { 14.dp.toPx() }

    val maxX = if (viewportSize.width > 0) {
        (viewportSize.width - estWidthPx - edgePadPx).coerceAtLeast(edgePadPx)
    } else {
        prompt.screenPos.x
    }
    val maxY = if (viewportSize.height > 0) {
        (viewportSize.height - estHeightPx - edgePadPx * 2f).coerceAtLeast(edgePadPx)
    } else {
        prompt.screenPos.y
    }

    val targetX = (prompt.screenPos.x - estWidthPx * 0.5f).coerceIn(edgePadPx, max(edgePadPx, maxX))
    val aboveY = prompt.screenPos.y - estHeightPx - verticalGapPx
    val targetY = if (aboveY >= minTopPx) {
        aboveY.coerceAtMost(max(edgePadPx, maxY))
    } else {
        (prompt.screenPos.y + verticalGapPx).coerceIn(min(minTopPx, maxY), max(edgePadPx, maxY))
    }

    Box(
        modifier = Modifier
            .offset { IntOffset(targetX.roundToInt(), targetY.roundToInt()) }
            .onSizeChanged { measuredSize = it }
            .testTag("canvas_hold_paste_menu")
    ) {
        GlassCapsule(cornerRadius = 999.dp, isMenu = true) {
            Row(
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (showCopy) {
                    CanvasHoldActionButton(
                        icon = SlateIconType.COPY,
                        label = stringResource(R.string.action_copy),
                        tint = palette.iconTint,
                        testTag = "canvas_hold_copy_button",
                        onClick = onCopy
                    )
                    Box(
                        modifier = Modifier
                            .size(width = 1.dp, height = 22.dp)
                            .background(palette.textSecondary.copy(alpha = 0.28f))
                    )
                }

                CanvasHoldActionButton(
                    icon = SlateIconType.CLIPBOARD,
                    label = stringResource(R.string.action_paste),
                    tint = palette.iconTint,
                    testTag = "canvas_hold_paste_button",
                    onClick = onPaste
                )
            }
        }
    }
}

@Composable
private fun CanvasHoldActionButton(
    icon: SlateIconType,
    label: String,
    tint: Color,
    testTag: String,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "holdActionScale"
    )

    Row(
        modifier = Modifier
            .testTag(testTag)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .background(
                if (isPressed) Color.White.copy(alpha = 0.18f) else Color.Transparent
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        SlateVectorIcon(
            icon = icon,
            contentDescription = label,
            size = 18.dp,
            tint = tint
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.SemiBold,
                color = tint
            )
        )
    }
}

/**
 * Passive text node rendered inside [liquidGlassBackdropSource] with ZERO .liquidGlass modifiers.
 * Reports exact rendered character world bounds so the Select tool splits/selects words accurately.
 */
@Composable
private fun PassiveCanvasTextNode(
    item: TextBoxItem,
    worldShift: Offset,
    zoomScale: Float,
    panOffset: Offset,
    reportLayout: Boolean,
    onMeasuredWorldLayout: (TextWorldLayout) -> Unit
) {
    if (item.text.isEmpty()) return
    val density = LocalDensity.current
    val screenX = (item.x + worldShift.x) * zoomScale + panOffset.x
    val screenY = (item.y + worldShift.y) * zoomScale + panOffset.y
    if (!screenX.isFinite() || !screenY.isFinite()) return

    val effectiveSp = (item.fontSize * item.scale * zoomScale).coerceIn(10f, 140f).sp
    val textColor = Color(item.colorArgb.toInt())
    val padLeftPx = with(density) { 10.dp.toPx() }
    val padTopPx = with(density) { 6.dp.toPx() }

    Box(
        modifier = Modifier
            .offset { IntOffset(screenX.roundToInt(), screenY.roundToInt()) }
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = item.text,
            style = TextStyle(
                fontFamily = OutfitFontFamily,
                fontSize = effectiveSp,
                color = textColor,
                lineHeight = effectiveSp * 1.3f
            ),
            modifier = Modifier.widthIn(max = 320.dp),
            onTextLayout = { result ->
                if (reportLayout) {
                    val layout = buildTextWorldLayout(
                        item = item,
                        result = result,
                        zoomScale = zoomScale,
                        padLeftPx = padLeftPx,
                        padTopPx = padTopPx
                    )
                    if (layout != null) {
                        onMeasuredWorldLayout(layout)
                    }
                }
            }
        )
    }
}

/**
 * Interactive overlay for editing, dragging, resizing, and deleting a [TextBoxItem].
 * Lives OUTSIDE [liquidGlassBackdropSource] so its .liquidGlass buttons never recurse.
 */
@Composable
private fun CanvasTextInteractiveOverlay(
    item: TextBoxItem,
    isSelected: Boolean,
    isEditing: Boolean,
    interactive: Boolean,
    zoomScale: Float,
    panOffset: Offset,
    onSelect: (Boolean) -> Unit,
    onTextChange: (String) -> Unit,
    onStartTransform: () -> Unit,
    onTransform: (panWorld: Offset, scaleChange: Float) -> Unit,
    onDelete: () -> Unit,
    onMeasuredWorldLayout: (TextWorldLayout) -> Unit
) {
    if (!interactive && !isEditing) return

    val density = LocalDensity.current
    val screenX = item.x * zoomScale + panOffset.x
    val screenY = item.y * zoomScale + panOffset.y
    if (!screenX.isFinite() || !screenY.isFinite()) return

    val focusRequester = remember { FocusRequester() }
    val currentZoom by rememberUpdatedState(zoomScale)
    val padLeftPx = with(density) { 10.dp.toPx() }
    val padTopPx = with(density) { 6.dp.toPx() }

    LaunchedEffect(isEditing) {
        if (isEditing) {
            focusRequester.requestFocus()
        }
    }

    val effectiveSp = (item.fontSize * item.scale * zoomScale).coerceIn(10f, 140f).sp
    val textColor = Color(item.colorArgb.toInt())

    Box(
        modifier = Modifier
            .offset { IntOffset(screenX.roundToInt(), screenY.roundToInt()) }
            .pointerInput(item.id) {
                detectTapGestures(
                    onTap = { onSelect(true) }
                )
            }
            .pointerInput(item.id, isEditing) {
                if (!isEditing) {
                    var started = false
                    detectTransformGestures { _, pan, zoom, _ ->
                        if (!started) {
                            onStartTransform()
                            started = true
                        }
                        val deltaW = Offset(
                            pan.x / currentZoom.coerceAtLeast(0.1f),
                            pan.y / currentZoom.coerceAtLeast(0.1f)
                        )
                        onTransform(deltaW, zoom)
                    }
                }
            }
    ) {
        Box(
            modifier = Modifier
                .then(
                    if (isSelected || isEditing) {
                        Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color.White.copy(alpha = 0.12f))
                            .border(
                                width = 1.2.dp,
                                color = Color(0xFF60A5FA).copy(alpha = 0.80f),
                                shape = RoundedCornerShape(18.dp)
                            )
                            .pointerInput(item.id) {
                                var started = false
                                detectDragGestures(
                                    onDragStart = {
                                        if (!started) {
                                            onStartTransform()
                                            started = true
                                        }
                                    },
                                    onDragEnd = { started = false },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        val deltaW = Offset(
                                            dragAmount.x / currentZoom.coerceAtLeast(0.1f),
                                            dragAmount.y / currentZoom.coerceAtLeast(0.1f)
                                        )
                                        onTransform(deltaW, 1f)
                                    }
                                )
                            }
                    } else {
                        Modifier
                    }
                )
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            if (isEditing) {
                BasicTextField(
                    value = item.text,
                    onValueChange = onTextChange,
                    textStyle = TextStyle(
                        fontFamily = OutfitFontFamily,
                        fontSize = effectiveSp,
                        color = textColor,
                        lineHeight = effectiveSp * 1.3f
                    ),
                    onTextLayout = { result ->
                        val layout = buildTextWorldLayout(
                            item = item,
                            result = result,
                            zoomScale = zoomScale,
                            padLeftPx = padLeftPx,
                            padTopPx = padTopPx
                        )
                        if (layout != null) {
                            onMeasuredWorldLayout(layout)
                        }
                    },
                    cursorBrush = SolidColor(textColor),
                    modifier = Modifier
                        .widthIn(min = 96.dp, max = 320.dp)
                        .focusRequester(focusRequester)
                        .testTag("canvas_textbox_input_${item.id}"),
                    decorationBox = { inner ->
                        if (item.text.isEmpty()) {
                            Text(
                                text = stringResource(R.string.text_placeholder),
                                style = TextStyle(
                                    fontFamily = OutfitFontFamily,
                                    fontSize = effectiveSp,
                                    color = textColor.copy(alpha = 0.42f)
                                )
                            )
                        }
                        inner()
                    }
                )
            } else {
                // Invisible hit-box sizer matching the passive text rendered below
                Text(
                    text = item.text,
                    style = TextStyle(
                        fontFamily = OutfitFontFamily,
                        fontSize = effectiveSp,
                        color = Color.Transparent,
                        lineHeight = effectiveSp * 1.3f
                    ),
                    modifier = Modifier.widthIn(max = 320.dp)
                )
            }
        }

        if (isSelected || isEditing) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 12.dp, y = (-12).dp)
                    .size(28.dp)
                    .liquidGlass(shape = CircleShape)
                    .clickable(onClick = onDelete),
                contentAlignment = Alignment.Center
            ) {
                SlateVectorIcon(
                    icon = SlateIconType.CLOSE,
                    contentDescription = stringResource(R.string.delete_item),
                    size = 15.dp,
                    tint = Color(0xFFE11D48)
                )
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 10.dp, y = 10.dp)
                    .size(22.dp)
                    .liquidGlass(shape = CircleShape)
                    .pointerInput(item.id) {
                        var started = false
                        detectDragGestures(
                            onDragStart = {
                                if (!started) {
                                    onStartTransform()
                                    started = true
                                }
                            },
                            onDragEnd = { started = false },
                            onDrag = { change, drag ->
                                change.consume()
                                val factor = (1f + (drag.x + drag.y) * 0.006f).coerceIn(0.88f, 1.15f)
                                onTransform(Offset.Zero, factor)
                            }
                        )
                    }
            )
        }
    }
}

private fun buildTextWorldLayout(
    item: TextBoxItem,
    result: TextLayoutResult,
    zoomScale: Float,
    padLeftPx: Float,
    padTopPx: Float
): TextWorldLayout? {
    val len = item.text.length
    if (len == 0) return null
    val s = zoomScale.coerceAtLeast(0.05f)
    val padLeftW = padLeftPx / s
    val padTopW = padTopPx / s
    val totalW = (result.size.width + padLeftPx * 2f) / s
    val totalH = (result.size.height + padTopPx * 2f) / s

    val charRects = ArrayList<Rect>(len)
    for (idx in 0 until len) {
        val b = try {
            result.getBoundingBox(idx)
        } catch (_: Throwable) {
            Rect.Zero
        }
        charRects.add(
            Rect(
                left = item.x + padLeftW + b.left / s,
                top = item.y + padTopW + b.top / s,
                right = item.x + padLeftW + b.right / s,
                bottom = item.y + padTopW + b.bottom / s
            )
        )
    }

    return TextWorldLayout(
        text = item.text,
        x = item.x,
        y = item.y,
        fontSize = item.fontSize,
        scale = item.scale,
        boxBoundsWorld = Rect(item.x, item.y, item.x + max(24f, totalW), item.y + max(20f, totalH)),
        padLeftWorld = padLeftW,
        padTopWorld = padTopW,
        charBoundsWorld = charRects
    )
}

private fun containsPointInPlacedImage(
    item: PlacedImageItem,
    worldPoint: Offset,
    extraWorldPad: Float = 0f
): Boolean {
    val cx = item.x + item.width * 0.5f
    val cy = item.y + item.height * 0.5f
    val dx = worldPoint.x - cx
    val dy = worldPoint.y - cy
    val rad = Math.toRadians((-item.rotation).toDouble())
    val cosR = kotlin.math.cos(rad).toFloat()
    val sinR = kotlin.math.sin(rad).toFloat()
    val localX = dx * cosR - dy * sinR
    val localY = dx * sinR + dy * cosR
    val halfW = (item.width * item.scale) * 0.5f + extraWorldPad
    val halfH = (item.height * item.scale) * 0.5f + extraWorldPad
    return kotlin.math.abs(localX) <= halfW && kotlin.math.abs(localY) <= halfH
}

private fun screenToWorld(screenPos: Offset, scale: Float, panOffset: Offset): Offset {
    val s = scale.coerceAtLeast(0.05f)
    return Offset(
        x = (screenPos.x - panOffset.x) / s,
        y = (screenPos.y - panOffset.y) / s
    )
}

private fun screenCenterToWorld(viewportSize: IntSize, scale: Float, panOffset: Offset): Offset {
    val centerScreen = if (viewportSize.width > 0 && viewportSize.height > 0) {
        Offset(viewportSize.width / 2f, viewportSize.height / 2f)
    } else {
        Offset(540f, 960f)
    }
    return screenToWorld(centerScreen, scale, panOffset)
}

private fun appendFilteredPoint(
    buffer: MutableList<StrokePoint>,
    worldPos: Offset,
    pressure: Float,
    speed: Float = 0f
) {
    val cleanPressure = pressure.coerceIn(0.05f, 1.5f)
    val cleanSpeed = speed.coerceIn(0f, 3.5f)
    val last = buffer.lastOrNull()
    if (last == null || hypot(worldPos.x - last.x, worldPos.y - last.y) >= 1.2f) {
        buffer.add(StrokePoint(worldPos.x, worldPos.y, cleanPressure, cleanSpeed))
    }
}

private fun extractClipboardImageUri(context: Context): Uri? {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        ?: return null
    val clip: ClipData = clipboard.primaryClip ?: return null
    for (i in 0 until clip.itemCount) {
        val uri = clip.getItemAt(i).uri
        if (uri != null) {
            val mime = context.contentResolver.getType(uri)
            if (mime == null || mime.startsWith("image/")) {
                return uri
            }
        }
    }
    return null
}

private fun launchAndroidShareFileSheet(
    context: Context,
    uri: Uri,
    mimeType: String,
    title: String
) {
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, title)
        clipData = ClipData.newRawUri(title, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(shareIntent, title).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(chooser)
}

private fun launchAndroidShareTextSheet(
    context: Context,
    bodyText: String,
    title: String
) {
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, title)
        putExtra(Intent.EXTRA_TEXT, bodyText)
    }
    val chooser = Intent.createChooser(shareIntent, title).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(chooser)
}

private tailrec fun Context.findBoardHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findBoardHostActivity()
    else -> null
}
