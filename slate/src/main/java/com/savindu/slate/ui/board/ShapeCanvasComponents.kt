package com.savindu.slate.ui.board

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.savindu.slate.R
import com.savindu.slate.model.ShapeItem
import com.savindu.slate.model.ShapeKind
import com.savindu.slate.ui.components.GlassCapsule
import com.savindu.slate.ui.components.SlateIconType
import com.savindu.slate.ui.components.SlateVectorIcon
import com.savindu.slate.ui.components.liquidGlass
import com.savindu.slate.ui.theme.LocalSlatePalette
import com.savindu.slate.ui.theme.OutfitFontFamily
import kotlin.math.max
import kotlin.math.roundToInt

fun shapeKindToIcon(kind: ShapeKind): SlateIconType {
    return when (kind) {
        ShapeKind.RECTANGLE -> SlateIconType.SHAPE_RECT
        ShapeKind.ROUNDED_RECT -> SlateIconType.SHAPE_ROUNDED
        ShapeKind.CIRCLE -> SlateIconType.SHAPE_CIRCLE
        ShapeKind.DIAMOND -> SlateIconType.SHAPE_DIAMOND
        ShapeKind.TRIANGLE -> SlateIconType.SHAPE_TRIANGLE
    }
}

private fun shapeInteriorHorizontalFraction(kind: ShapeKind): Float {
    return when (kind) {
        ShapeKind.DIAMOND -> 0.22f
        ShapeKind.TRIANGLE -> 0.20f
        ShapeKind.CIRCLE -> 0.15f
        ShapeKind.ROUNDED_RECT, ShapeKind.RECTANGLE -> 0.10f
    }
}

/**
 * Passive centered text node for a [ShapeItem], rendered inside `liquidGlassBackdropSource`
 * with strictly ZERO `.liquidGlass` modifiers so floating glass bars refract over shape labels cleanly.
 */
@Composable
fun PassiveShapeTextNode(
    item: ShapeItem,
    worldShift: Offset,
    zoomScale: Float,
    panOffset: Offset
) {
    if (item.text.isEmpty()) return

    val density = LocalDensity.current
    val screenLeft = (item.x + worldShift.x) * zoomScale + panOffset.x
    val screenTop = (item.y + worldShift.y) * zoomScale + panOffset.y
    val screenW = item.width * zoomScale
    val screenH = item.height * zoomScale

    if (!screenLeft.isFinite() || !screenTop.isFinite() || screenW < 12f || screenH < 12f) return

    val widthDp = with(density) { screenW.toDp() }
    val heightDp = with(density) { screenH.toDp() }
    val horizPad: Dp = widthDp * shapeInteriorHorizontalFraction(item.kind)
    val topExtraPad: Dp = if (item.kind == ShapeKind.TRIANGLE) heightDp * 0.24f else 6.dp
    val bottomPad: Dp = 6.dp

    val effectiveSp = (item.fontSize * zoomScale).coerceIn(9f, 120f).sp
    val textColor = Color(item.textColorArgb.toInt())

    Box(
        modifier = Modifier
            .offset { IntOffset(screenLeft.roundToInt(), screenTop.roundToInt()) }
            .size(widthDp, heightDp)
            .padding(
                start = max(8f, horizPad.value).dp,
                end = max(8f, horizPad.value).dp,
                top = topExtraPad,
                bottom = bottomPad
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = item.text,
            style = TextStyle(
                fontFamily = OutfitFontFamily,
                fontSize = effectiveSp,
                color = textColor,
                textAlign = TextAlign.Center,
                lineHeight = effectiveSp * 1.28f
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/**
 * Interactive overlay for a [ShapeItem] holding an editable centered text field (`BasicTextField`),
 * drag-to-move frame, bottom-right resize handle, and top-right delete badge.
 * Lives OUTSIDE `liquidGlassBackdropSource` so `.liquidGlass` badges never trigger cyclic RenderNodes.
 */
@Composable
fun CanvasShapeInteractiveOverlay(
    item: ShapeItem,
    isSelected: Boolean,
    isEditing: Boolean,
    interactive: Boolean,
    zoomScale: Float,
    panOffset: Offset,
    onSelect: (startEditing: Boolean) -> Unit,
    onTextChange: (String) -> Unit,
    onStartTransform: () -> Unit,
    onMove: (deltaWorld: Offset) -> Unit,
    onResize: (widthDeltaWorld: Float, heightDeltaWorld: Float) -> Unit,
    onDelete: () -> Unit
) {
    if (!interactive && !isSelected && !isEditing) return

    val density = LocalDensity.current
    val screenLeft = item.x * zoomScale + panOffset.x
    val screenTop = item.y * zoomScale + panOffset.y
    val screenW = item.width * zoomScale
    val screenH = item.height * zoomScale

    if (!screenLeft.isFinite() || !screenTop.isFinite() || screenW < 12f || screenH < 12f) return

    val widthDp = with(density) { screenW.toDp() }
    val heightDp = with(density) { screenH.toDp() }
    val horizPad: Dp = widthDp * shapeInteriorHorizontalFraction(item.kind)
    val topExtraPad: Dp = if (item.kind == ShapeKind.TRIANGLE) heightDp * 0.24f else 6.dp
    val bottomPad: Dp = 6.dp

    val focusRequester = remember { FocusRequester() }
    val currentZoom by rememberUpdatedState(zoomScale)

    LaunchedEffect(isEditing) {
        if (isEditing) {
            focusRequester.requestFocus()
        }
    }

    val effectiveSp = (item.fontSize * zoomScale).coerceIn(9f, 120f).sp
    val textColor = Color(item.textColorArgb.toInt())

    Box(
        modifier = Modifier
            .offset { IntOffset(screenLeft.roundToInt(), screenTop.roundToInt()) }
            .size(widthDp, heightDp)
            .testTag("canvas_shape_overlay_${item.id}")
            .pointerInput(item.id) {
                detectTapGestures(
                    onTap = { onSelect(true) }
                )
            }
            .then(
                if (isSelected || isEditing) {
                    Modifier.pointerInput(item.id) {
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
                                val s = currentZoom.coerceAtLeast(0.08f)
                                onMove(Offset(dragAmount.x / s, dragAmount.y / s))
                            }
                        )
                    }
                } else {
                    Modifier
                }
            )
    ) {
        if (isSelected || isEditing) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .border(
                        width = 1.4.dp,
                        brush = Brush.linearGradient(
                            listOf(
                                Color.White.copy(alpha = 0.85f),
                                Color(0xFF60A5FA).copy(alpha = 0.82f)
                            )
                        ),
                        shape = RoundedCornerShape(14.dp)
                    )
            )
        }

        // Centered Text Field inside the Shape
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = max(8f, horizPad.value).dp,
                    end = max(8f, horizPad.value).dp,
                    top = topExtraPad,
                    bottom = bottomPad
                ),
            contentAlignment = Alignment.Center
        ) {
            if (isEditing) {
                BasicTextField(
                    value = item.text,
                    onValueChange = onTextChange,
                    textStyle = TextStyle(
                        fontFamily = OutfitFontFamily,
                        fontSize = effectiveSp,
                        color = textColor,
                        textAlign = TextAlign.Center,
                        lineHeight = effectiveSp * 1.28f
                    ),
                    cursorBrush = SolidColor(textColor),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .testTag("shape_text_input_${item.id}"),
                    decorationBox = { innerTextField ->
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            if (item.text.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.shape_text_placeholder),
                                    style = TextStyle(
                                        fontFamily = OutfitFontFamily,
                                        fontSize = effectiveSp,
                                        color = textColor.copy(alpha = 0.42f),
                                        textAlign = TextAlign.Center
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            innerTextField()
                        }
                    }
                )
            }
        }

        if (isSelected || isEditing) {
            // Top-Right Delete Badge
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 18.dp, y = (-18).dp)
                    .size(48.dp)
                    .testTag("delete_shape_button_${item.id}")
                    .clickable(onClick = onDelete),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .liquidGlass(shape = CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    SlateVectorIcon(
                        icon = SlateIconType.CLOSE,
                        contentDescription = stringResource(R.string.delete_item),
                        size = 15.dp,
                        tint = Color(0xFFE11D48)
                    )
                }
            }

            // Bottom-Right Resize Handle
            val palette = LocalSlatePalette.current
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 16.dp, y = 16.dp)
                    .size(48.dp)
                    .testTag("resize_shape_handle_${item.id}")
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
                            onDragCancel = { started = false },
                            onDrag = { change, drag ->
                                change.consume()
                                val s = currentZoom.coerceAtLeast(0.08f)
                                onResize(drag.x / s, drag.y / s)
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .liquidGlass(shape = CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.size(12.dp)) {
                        val c = palette.iconTint.copy(alpha = 0.80f)
                        val sw = 1.4.dp.toPx()
                        drawLine(
                            color = c,
                            start = Offset(size.width * 0.25f, size.height * 0.85f),
                            end = Offset(size.width * 0.85f, size.height * 0.25f),
                            strokeWidth = sw,
                            cap = StrokeCap.Round
                        )
                        drawLine(
                            color = c,
                            start = Offset(size.width * 0.55f, size.height * 0.88f),
                            end = Offset(size.width * 0.88f, size.height * 0.55f),
                            strokeWidth = sw,
                            cap = StrokeCap.Round
                        )
                    }
                }
            }
        }
    }
}

/**
 * Bottom-Left Unified Liquid Glass Zoom & Lock Pill:
 * - Left segment displays live zoom percentage (e.g., "100%") and resets zoom to 100% on tap (when unlocked).
 * - Right segment toggles Zoom Lock (when locked, zoom is fixed and scrolling operates via 2 fingers only).
 */
@Composable
fun ZoomAndLockGlassPill(
    zoomScale: Float,
    zoomLocked: Boolean,
    onResetZoom: () -> Unit,
    onToggleZoomLock: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSlatePalette.current
    val zoomPercent = (zoomScale * 100f).roundToInt().coerceIn(20, 600)
    val percentLabel = "$zoomPercent%"
    val zoomDesc = stringResource(R.string.zoom_indicator_desc, percentLabel)
    val lockDesc = stringResource(
        if (zoomLocked) R.string.zoom_lock_disable else R.string.zoom_lock_enable
    )
    val zoomModifiedActive = zoomPercent != 100 && !zoomLocked

    GlassCapsule(
        cornerRadius = 999.dp,
        modifier = modifier.testTag("zoom_and_lock_pill")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = 62.dp, minHeight = 48.dp)
                    .clip(CircleShape)
                    .background(
                        if (zoomModifiedActive) palette.glassBubbleActive else Color.Transparent
                    )
                    .clickable(onClick = onResetZoom)
                    .semantics { contentDescription = zoomDesc }
                    .testTag("zoom_level_indicator"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = percentLabel,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = if (zoomLocked) palette.textSecondary else palette.textPrimary,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
            }

            Box(
                modifier = Modifier
                    .padding(horizontal = 2.dp)
                    .width(1.dp)
                    .height(20.dp)
                    .background(Color.White.copy(alpha = if (palette.isDark) 0.20f else 0.42f))
            )

            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(
                        if (zoomLocked) palette.glassBubbleActive else Color.Transparent
                    )
                    .then(
                        if (zoomLocked) {
                            Modifier.border(1.dp, Color.White.copy(alpha = 0.50f), CircleShape)
                        } else {
                            Modifier
                        }
                    )
                    .clickable(onClick = onToggleZoomLock)
                    .semantics { contentDescription = lockDesc }
                    .testTag("zoom_lock_button"),
                contentAlignment = Alignment.Center
            ) {
                SlateVectorIcon(
                    icon = if (zoomLocked) SlateIconType.LOCK else SlateIconType.UNLOCK,
                    contentDescription = null,
                    size = 20.dp,
                    tint = if (zoomLocked) palette.textPrimary else palette.iconTint
                )
            }
        }
    }
}

/**
 * Bottom-Right Floating Liquid Glass Screen Coordinates Pill:
 * Displays live world coordinates of the current screen viewport origin and returns to (0, 0) on tap.
 */
@Composable
fun ScreenCoordinatesGlassPill(
    zoomScale: Float,
    panOffset: Offset,
    onResetOrigin: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSlatePalette.current
    val s = zoomScale.coerceAtLeast(0.05f)
    val rawX = (-panOffset.x / s).roundToInt()
    val rawY = (-panOffset.y / s).roundToInt()
    val coordX = if (rawX == 0) 0 else rawX
    val coordY = if (rawY == 0) 0 else rawY
    val coordsLabel = "$coordX, $coordY"
    val coordsDesc = stringResource(R.string.screen_coords_desc, coordX, coordY)
    val isOffsetFromOrigin = coordX != 0 || coordY != 0

    GlassCapsule(
        cornerRadius = 999.dp,
        modifier = modifier.testTag("screen_coordinates_pill")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = 72.dp, minHeight = 48.dp)
                    .clip(CircleShape)
                    .background(
                        if (isOffsetFromOrigin) palette.glassBubbleActive else Color.Transparent
                    )
                    .clickable(onClick = onResetOrigin)
                    .semantics { contentDescription = coordsDesc }
                    .testTag("screen_coordinates_indicator"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = coordsLabel,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = palette.textPrimary,
                    modifier = Modifier.padding(horizontal = 14.dp)
                )
            }
        }
    }
}



