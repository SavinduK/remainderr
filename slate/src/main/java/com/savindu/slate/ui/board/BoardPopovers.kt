package com.savindu.slate.ui.board

import android.graphics.Color as AndroidColor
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.savindu.slate.data.SlateExportManager
import com.savindu.slate.R
import com.savindu.slate.model.DefaultColorSwatches
import com.savindu.slate.model.EraserMode
import com.savindu.slate.model.PenType
import com.savindu.slate.model.SelectionMode
import com.savindu.slate.model.ShapeKind
import com.savindu.slate.model.StrokeItem
import com.savindu.slate.model.StrokePoint
import com.savindu.slate.model.ToolPreset
import com.savindu.slate.model.ToolType
import com.savindu.slate.ui.canvas.StrokeRenderer.drawComposeStroke
import com.savindu.slate.ui.components.GlassCapsule
import com.savindu.slate.ui.components.GlassPillButton
import com.savindu.slate.ui.components.SlateIconType
import com.savindu.slate.ui.components.SlateVectorIcon
import com.savindu.slate.ui.components.liquidGlass
import com.savindu.slate.ui.components.penTypeToIcon
import com.savindu.slate.ui.theme.LocalSlatePalette
import kotlin.math.roundToInt

/**
 * Animated Liquid Glass popover wrapper using `Modifier.liquidGlass(shape)`
 * so canvas strokes, text, and images behind the popover visibly frost and refract through.
 */
@Composable
fun LiquidPopoverContainer(
    visible: Boolean,
    transformOrigin: TransformOrigin = TransformOrigin(0.5f, 0f),
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(spring(stiffness = Spring.StiffnessMedium)) +
            scaleIn(
                initialScale = 0.88f,
                transformOrigin = transformOrigin,
                animationSpec = spring(dampingRatio = 0.74f, stiffness = Spring.StiffnessMediumLow)
            ) +
            expandVertically(
                expandFrom = Alignment.Top,
                animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)
            ),
        exit = fadeOut(spring(stiffness = Spring.StiffnessMedium)) +
            scaleOut(
                targetScale = 0.90f,
                transformOrigin = transformOrigin,
                animationSpec = spring(stiffness = Spring.StiffnessMedium)
            ) +
            shrinkVertically(shrinkTowards = Alignment.Top),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .widthIn(min = 272.dp, max = 332.dp)
                .liquidGlass(shape = RoundedCornerShape(30.dp), isMenu = true)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {} // Consume taps inside popover
                )
                .padding(18.dp)
        ) {
            content()
        }
    }
}

@Composable
private fun penTypeTitleRes(penType: PenType): Int = when (penType) {
    PenType.PEN -> R.string.pen_type_pen
    PenType.FOUNTAIN_PEN -> R.string.pen_type_fountain
    PenType.BRUSH -> R.string.pen_type_brush
    PenType.PENCIL -> R.string.pen_type_pencil
    PenType.MARKER -> R.string.pen_type_marker
}

/**
 * Pen & Highlighter Liquid Glass Settings Popover:
 * - Live S-curve stroke preview rendered with the real StrokeRenderer engine
 * - 5-icon Pen Type selector (when configuring Pen)
 * - Size slider
 * - Opacity slider
 * - Row of preset color dots + expandable custom HSV spectrum picker
 */
@Composable
fun BrushSettingsGlassPopover(
    isHighlighter: Boolean,
    penType: PenType = PenType.PEN,
    colorArgb: Long,
    size: Float,
    opacity: Float,
    isAlreadyFavourite: Boolean = false,
    autoStraightenLines: Boolean = false,
    onPenTypeChange: ((PenType) -> Unit)? = null,
    onColorChange: (Long) -> Unit,
    onSizeChange: (Float) -> Unit,
    onOpacityChange: (Float) -> Unit,
    onToggleAutoStraighten: (() -> Unit)? = null,
    onToggleFavourite: (() -> Unit)? = null
) {
    val palette = LocalSlatePalette.current
    var showCustomSpectrum by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Live Stroke Preview Capsule using authentic StrokeRenderer engine
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = if (palette.isDark) 0.08f else 0.14f))
                .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .padding(horizontal = 22.dp)
            ) {
                val w = this@Canvas.size.width
                val h = this@Canvas.size.height
                val sampleCount = 28
                val samplePoints = ArrayList<StrokePoint>(sampleCount)
                for (i in 0 until sampleCount) {
                    val t = i.toFloat() / (sampleCount - 1).toFloat()
                    // Smooth S-curve across two connected quadratic segments
                    val pt = if (t <= 0.5f) {
                        val u = t * 2f
                        val inv = 1f - u
                        Offset(
                            x = inv * inv * 0f + 2f * inv * u * (w * 0.30f) + u * u * (w * 0.54f),
                            y = inv * inv * (h * 0.68f) + 2f * inv * u * (h * 0.12f) + u * u * (h * 0.52f)
                        )
                    } else {
                        val u = (t - 0.5f) * 2f
                        val inv = 1f - u
                        Offset(
                            x = inv * inv * (w * 0.54f) + 2f * inv * u * (w * 0.78f) + u * u * w,
                            y = inv * inv * (h * 0.52f) + 2f * inv * u * (h * 0.88f) + u * u * (h * 0.28f)
                        )
                    }
                    // Natural stylus pressure arc (light entry -> firm swell -> light exit)
                    val arch = kotlin.math.sin(t * Math.PI).toFloat()
                    val simPressure = (0.22f + 0.76f * arch).coerceIn(0.15f, 1.0f)
                    // Varied stroke speed (slower on curve inflection, brisk towards exit)
                    val simSpeed = (0.35f + 1.65f * t * t).coerceIn(0.2f, 2.2f)
                    samplePoints.add(
                        StrokePoint(
                            x = pt.x,
                            y = pt.y,
                            pressure = simPressure,
                            speed = simSpeed
                        )
                    )
                }

                val previewStroke = StrokeItem(
                    id = "brush_popover_preview",
                    tool = if (isHighlighter) ToolType.HIGHLIGHTER else ToolType.PEN,
                    penType = penType,
                    colorArgb = colorArgb,
                    size = size.coerceAtMost(30f),
                    opacity = opacity.coerceIn(0.08f, 1f),
                    points = samplePoints
                )
                drawComposeStroke(previewStroke, isDarkCanvas = palette.isDark)
            }
        }

        // Pen Type Selector (Pen, Fountain pen, Brush, Pencil, Marker) with icons & description
        if (!isHighlighter && onPenTypeChange != null) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.pen_type_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.textSecondary
                    )
                    Text(
                        text = stringResource(penTypeTitleRes(penType)),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = palette.textPrimary
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pen_type_selector_row"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PenType.entries.forEach { candidate ->
                        val isSelected = candidate == penType
                        val itemTitle = stringResource(penTypeTitleRes(candidate))
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isSelected) {
                                        palette.glassBubbleActive
                                    } else {
                                        Color.White.copy(alpha = if (palette.isDark) 0.07f else 0.14f)
                                    }
                                )
                                .border(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) {
                                        Color.White.copy(alpha = 0.78f)
                                    } else {
                                        Color.White.copy(alpha = 0.28f)
                                    },
                                    shape = CircleShape
                                )
                                .clickable { onPenTypeChange(candidate) }
                                .testTag("pen_type_${candidate.name}"),
                            contentAlignment = Alignment.Center
                        ) {
                            SlateVectorIcon(
                                icon = penTypeToIcon(candidate),
                                contentDescription = itemTitle,
                                size = 23.dp,
                                tint = if (isSelected) palette.textPrimary else palette.iconTint.copy(alpha = 0.78f)
                            )
                        }
                    }
                }
            }
        }

        if (!isHighlighter && onToggleAutoStraighten != null) {
            val accentBlue = if (palette.isDark) Color(0xFF60A5FA) else Color(0xFF2563EB)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 44.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        if (autoStraightenLines) {
                            accentBlue.copy(alpha = if (palette.isDark) 0.18f else 0.13f)
                        } else {
                            Color.White.copy(alpha = if (palette.isDark) 0.08f else 0.20f)
                        }
                    )
                    .border(
                        width = if (autoStraightenLines) 1.3.dp else 1.dp,
                        color = if (autoStraightenLines) {
                            accentBlue.copy(alpha = 0.65f)
                        } else {
                            Color.White.copy(alpha = if (palette.isDark) 0.20f else 0.42f)
                        },
                        shape = RoundedCornerShape(18.dp)
                    )
                    .clickable { onToggleAutoStraighten() }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
                    .testTag("auto_straighten_toggle"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f, fill = false),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SlateVectorIcon(
                        icon = SlateIconType.RULER_STRAIGHT,
                        contentDescription = stringResource(R.string.auto_straighten_lines),
                        size = 18.dp,
                        tint = if (autoStraightenLines) accentBlue else palette.iconTint
                    )
                    Text(
                        text = stringResource(R.string.auto_straighten_lines),
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = palette.textPrimary
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            if (autoStraightenLines) {
                                accentBlue.copy(alpha = if (palette.isDark) 0.35f else 0.20f)
                            } else {
                                Color.White.copy(alpha = if (palette.isDark) 0.10f else 0.22f)
                            }
                        )
                        .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (autoStraightenLines) "ON" else "OFF",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (autoStraightenLines) accentBlue else palette.textSecondary
                    )
                }
            }
        }

        // Size Slider
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.label_size),
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary
                )
                Text(
                    text = "${size.roundToInt()} px",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textPrimary
                )
            }
            GlassSlider(
                value = size,
                onValueChange = onSizeChange,
                valueRange = if (isHighlighter) 10f..60f else 1.5f..38f,
                testTag = "brush_size_slider"
            )
        }

        // Opacity Slider
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.label_opacity),
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary
                )
                Text(
                    text = "${(opacity * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textPrimary
                )
            }
            GlassSlider(
                value = opacity,
                onValueChange = onOpacityChange,
                valueRange = if (isHighlighter) 0.12f..0.80f else 0.15f..1.0f,
                testTag = "brush_opacity_slider"
            )
        }

        // Preset Color Dots + Custom Rainbow Dot
        ColorDotsRow(
            selectedColorArgb = colorArgb,
            showCustom = showCustomSpectrum,
            onSelectColor = onColorChange,
            onToggleCustom = { showCustomSpectrum = !showCustomSpectrum }
        )

        AnimatedVisibility(visible = showCustomSpectrum) {
            CustomHueSpectrumBar(
                currentColorArgb = colorArgb,
                onColorPicked = onColorChange
            )
        }

        // Add to Favourites / Saved in Favourites action pill
        if (onToggleFavourite != null) {
            val btnLabel = if (isAlreadyFavourite) {
                stringResource(R.string.already_in_favourites)
            } else {
                stringResource(R.string.add_to_favourites)
            }
            val btnTag = if (isHighlighter) {
                "add_highlighter_to_favourites_button"
            } else {
                "add_to_favourites_button"
            }

            Row(
                modifier = Modifier
                    .testTag(btnTag)
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(CircleShape)
                    .background(
                        if (isAlreadyFavourite) {
                            palette.glassBubbleActive
                        } else {
                            Color.White.copy(alpha = if (palette.isDark) 0.09f else 0.18f)
                        }
                    )
                    .border(
                        width = 1.dp,
                        color = Color.White.copy(alpha = if (isAlreadyFavourite) 0.62f else 0.38f),
                        shape = CircleShape
                    )
                    .clickable(onClick = onToggleFavourite)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                SlateVectorIcon(
                    icon = if (isAlreadyFavourite) SlateIconType.STAR_FILLED else SlateIconType.STAR,
                    contentDescription = btnLabel,
                    size = 20.dp,
                    tint = if (isAlreadyFavourite) Color(0xFFF59E0B) else palette.iconTint
                )
                Text(
                    text = btnLabel,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Medium
                    ),
                    color = palette.textPrimary,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
        }
    }
}

/**
 * Eraser Liquid Glass Popover:
 * - Mode toggle capsule: "Area" vs "Line"
 * - Size slider + live circular eraser cursor preview
 */
@Composable
fun EraserSettingsGlassPopover(
    eraserSize: Float,
    eraserMode: EraserMode,
    onSizeChange: (Float) -> Unit,
    onModeChange: (EraserMode) -> Unit
) {
    val palette = LocalSlatePalette.current

    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Capsule Mode Toggle: Area / Line
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CircleShape)
                .background(Color.White.copy(alpha = if (palette.isDark) 0.08f else 0.14f))
                .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            GlassSegmentChip(
                label = stringResource(R.string.eraser_area),
                selected = eraserMode == EraserMode.AREA,
                onClick = { onModeChange(EraserMode.AREA) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("eraser_mode_area")
            )
            GlassSegmentChip(
                label = stringResource(R.string.eraser_line),
                selected = eraserMode == EraserMode.LINE,
                onClick = { onModeChange(EraserMode.LINE) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("eraser_mode_line")
            )
        }

        // Circular Eraser Cursor Preview
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = if (palette.isDark) 0.06f else 0.12f))
                .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(60.dp)) {
                val r = (eraserSize * 0.5f).coerceIn(4f, 28f)
                drawCircle(
                    color = palette.iconTint.copy(alpha = 0.14f),
                    radius = r
                )
                drawCircle(
                    color = palette.iconTint,
                    radius = r,
                    style = Stroke(width = 1.6.dp.toPx())
                )
            }
        }

        // Size Slider
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.label_size),
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary
                )
                Text(
                    text = "${eraserSize.roundToInt()} px",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textPrimary
                )
            }
            GlassSlider(
                value = eraserSize,
                onValueChange = onSizeChange,
                valueRange = 8f..80f,
                testTag = "eraser_size_slider"
            )
        }
    }
}

@Composable
private fun GlassSegmentChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSlatePalette.current
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 40.dp)
            .clip(CircleShape)
            .background(if (selected) palette.glassBubbleActive else Color.Transparent)
            .then(
                if (selected) {
                    Modifier.border(
                        1.dp,
                        Brush.linearGradient(
                            listOf(
                                Color.White.copy(alpha = 0.72f),
                                Color.White.copy(alpha = 0.18f)
                            )
                        ),
                        CircleShape
                    )
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
            ),
            color = if (selected) palette.textPrimary else palette.textSecondary
        )
    }
}

/**
 * Text Tool Liquid Glass Popover:
 * - Basic font size slider & color dots + custom picker
 */
@Composable
fun TextSettingsGlassPopover(
    textColorArgb: Long,
    fontSize: Float,
    onColorChange: (Long) -> Unit,
    onSizeChange: (Float) -> Unit
) {
    val palette = LocalSlatePalette.current
    var showCustom by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.label_size),
                style = MaterialTheme.typography.labelMedium,
                color = palette.textSecondary
            )
            Text(
                text = "${fontSize.roundToInt()} pt",
                style = MaterialTheme.typography.labelMedium,
                color = palette.textPrimary
            )
        }
        GlassSlider(
            value = fontSize,
            onValueChange = onSizeChange,
            valueRange = 14f..56f,
            testTag = "text_size_slider"
        )

        ColorDotsRow(
            selectedColorArgb = textColorArgb,
            showCustom = showCustom,
            onSelectColor = onColorChange,
            onToggleCustom = { showCustom = !showCustom }
        )

        AnimatedVisibility(visible = showCustom) {
            CustomHueSpectrumBar(
                currentColorArgb = textColorArgb,
                onColorPicked = onColorChange
            )
        }
    }
}

/**
 * Shapes Tool Liquid Glass Popover:
 * - Shape kind selector row (Rounded, Rectangle, Circle, Diamond, Triangle)
 * - Stroke width slider, Fill opacity slider, Text size slider
 * - Color swatches + custom HSV spectrum picker
 */
@Composable
fun ShapeSettingsGlassPopover(
    selectedKind: ShapeKind,
    colorArgb: Long,
    strokeWidth: Float,
    fillAlpha: Float,
    fontSize: Float,
    onKindChange: (ShapeKind) -> Unit,
    onColorChange: (Long) -> Unit,
    onStrokeWidthChange: (Float) -> Unit,
    onFillAlphaChange: (Float) -> Unit,
    onFontSizeChange: (Float) -> Unit
) {
    val palette = LocalSlatePalette.current
    var showCustom by remember { mutableStateOf(false) }

    val shapeOptions = listOf(
        Triple(ShapeKind.ROUNDED_RECT, SlateIconType.SHAPE_ROUNDED, R.string.shape_rounded_rect),
        Triple(ShapeKind.RECTANGLE, SlateIconType.SHAPE_RECT, R.string.shape_rectangle),
        Triple(ShapeKind.CIRCLE, SlateIconType.SHAPE_CIRCLE, R.string.shape_circle),
        Triple(ShapeKind.DIAMOND, SlateIconType.SHAPE_DIAMOND, R.string.shape_diamond),
        Triple(ShapeKind.TRIANGLE, SlateIconType.SHAPE_TRIANGLE, R.string.shape_triangle)
    )

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Shape Kind Capsule Selector
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CircleShape)
                .background(Color.White.copy(alpha = if (palette.isDark) 0.08f else 0.14f))
                .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                .padding(4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            shapeOptions.forEach { (kind, icon, labelRes) ->
                val isSelected = selectedKind == kind
                val label = stringResource(labelRes)
                Box(
                    modifier = Modifier
                        .testTag("shape_kind_${kind.name}")
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(if (isSelected) palette.glassBubbleActive else Color.Transparent)
                        .then(
                            if (isSelected) {
                                Modifier.border(
                                    width = 1.dp,
                                    brush = Brush.linearGradient(
                                        listOf(
                                            Color.White.copy(alpha = 0.78f),
                                            Color.White.copy(alpha = 0.18f)
                                        )
                                    ),
                                    shape = CircleShape
                                )
                            } else {
                                Modifier
                            }
                        )
                        .clickable { onKindChange(kind) },
                    contentAlignment = Alignment.Center
                ) {
                    SlateVectorIcon(
                        icon = icon,
                        contentDescription = label,
                        size = 22.dp,
                        tint = if (isSelected) palette.textPrimary else palette.iconTint.copy(alpha = 0.76f),
                        strokeWidthDp = if (isSelected) 1.95.dp else 1.65.dp
                    )
                }
            }
        }

        // Stroke Width Slider
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.label_size),
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary
                )
                Text(
                    text = "${strokeWidth.roundToInt()} px",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textPrimary
                )
            }
            GlassSlider(
                value = strokeWidth,
                onValueChange = onStrokeWidthChange,
                valueRange = 1.5f..14f,
                testTag = "shape_stroke_slider"
            )
        }

        // Fill Opacity Slider
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.shape_fill),
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary
                )
                Text(
                    text = "${(fillAlpha * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textPrimary
                )
            }
            GlassSlider(
                value = fillAlpha,
                onValueChange = onFillAlphaChange,
                valueRange = 0f..0.55f,
                testTag = "shape_fill_slider"
            )
        }

        // Shape Text Size Slider
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.tool_text),
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary
                )
                Text(
                    text = "${fontSize.roundToInt()} pt",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textPrimary
                )
            }
            GlassSlider(
                value = fontSize,
                onValueChange = onFontSizeChange,
                valueRange = 12f..44f,
                testTag = "shape_font_size_slider"
            )
        }

        ColorDotsRow(
            selectedColorArgb = colorArgb,
            showCustom = showCustom,
            onSelectColor = onColorChange,
            onToggleCustom = { showCustom = !showCustom }
        )

        AnimatedVisibility(visible = showCustom) {
            CustomHueSpectrumBar(
                currentColorArgb = colorArgb,
                onColorPicked = onColorChange
            )
        }
    }
}

/**
 * Floating Liquid Glass Toggle Bar for switching between Freeform Lasso and Rectangle Selection.
 */
@Composable
fun SelectionModeGlassBar(
    selectionMode: SelectionMode,
    onModeChange: (SelectionMode) -> Unit,
    modifier: Modifier = Modifier
) {
    GlassCapsule(
        cornerRadius = 999.dp,
        modifier = modifier.testTag("selection_mode_toggle_bar")
    ) {
        Row(
            modifier = Modifier.padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            SelectionModeChip(
                icon = SlateIconType.SELECT,
                label = stringResource(R.string.select_mode_freeform),
                selected = selectionMode == SelectionMode.FREEFORM,
                onClick = { onModeChange(SelectionMode.FREEFORM) },
                testTag = "select_mode_freeform_button"
            )
            SelectionModeChip(
                icon = SlateIconType.SELECT_RECT,
                label = stringResource(R.string.select_mode_rectangle),
                selected = selectionMode == SelectionMode.RECTANGLE,
                onClick = { onModeChange(SelectionMode.RECTANGLE) },
                testTag = "select_mode_rectangle_button"
            )
        }
    }
}

@Composable
private fun SelectionModeChip(
    icon: SlateIconType,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val palette = LocalSlatePalette.current
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .testTag(testTag)
            .defaultMinSize(minHeight = 40.dp)
            .clip(CircleShape)
            .background(if (selected) palette.glassBubbleActive else Color.Transparent)
            .then(
                if (selected) {
                    Modifier.border(
                        width = 1.dp,
                        brush = Brush.linearGradient(
                            listOf(
                                Color.White.copy(alpha = 0.78f),
                                Color.White.copy(alpha = 0.16f)
                            )
                        ),
                        shape = CircleShape
                    )
                } else {
                    Modifier
                }
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        SlateVectorIcon(
            icon = icon,
            contentDescription = null,
            size = 18.dp,
            tint = if (selected) palette.textPrimary else palette.iconTint.copy(alpha = 0.72f),
            strokeWidthDp = if (selected) 1.9.dp else 1.65.dp
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = if (selected) palette.textPrimary else palette.textSecondary
        )
    }
}

/**
 * Import Image Glass Menu Popover:
 * - Choose from System Photo Picker
 * - Paste Image from Clipboard
 */
@Composable
fun ImportImageGlassPopover(
    onPickPhoto: () -> Unit,
    onPasteClipboard: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        GlassPopoverActionRow(
            icon = SlateIconType.PHOTO,
            label = stringResource(R.string.action_pick_photo),
            testTag = "import_pick_photo_button",
            onClick = onPickPhoto
        )
        GlassPopoverActionRow(
            icon = SlateIconType.CLIPBOARD,
            label = stringResource(R.string.action_paste_clipboard),
            testTag = "import_paste_clipboard_button",
            onClick = onPasteClipboard
        )
    }
}

/**
 * Multi-Format Share & Export Liquid Glass Popover for drawing boards:
 * 1. Original file format (`.slate` with embedded image assets)
 * 2. One-page vector PDF with image quality selector (`120 DPI`, `180 DPI`, `Original`),
 *    plus **Share PDF** (`FileProvider` + `ACTION_SEND`) and **Save PDF** (`CreateDocument`).
 * 3. Share link (collaborators with the link can edit the same file in Google Drive)
 */
@Composable
fun ShareExportGlassPopover(
    selectedPdfQuality: SlateExportManager.PdfImageQuality = SlateExportManager.PdfImageQuality.HIGH_180,
    onSelectPdfQuality: (SlateExportManager.PdfImageQuality) -> Unit = {},
    onShareDriveLink: () -> Unit,
    onExportOriginalSlate: () -> Unit,
    onExportPdfA4: () -> Unit,
    onSavePdf: () -> Unit = {}
) {
    val palette = LocalSlatePalette.current

    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = stringResource(R.string.share_title),
            style = MaterialTheme.typography.titleMedium,
            color = palette.textPrimary
        )

        // 1. Share in Original File Format (.slate)
        ShareFormatOptionCard(
            icon = SlateIconType.FILE_SLATE,
            title = stringResource(R.string.share_option_original),
            subtitle = stringResource(R.string.share_option_original_sub),
            testTag = "share_original_slate_button",
            onClick = onExportOriginalSlate
        )

        // 2. One-page vector PDF (120 DPI / 180 DPI / Original + Share / Save)
        SinglePagePdfExportCard(
            selectedQuality = selectedPdfQuality,
            onSelectQuality = onSelectPdfQuality,
            onSharePdf = onExportPdfA4,
            onSavePdf = onSavePdf
        )

        // 3. Share Link (User with the link can edit the same file in Google Drive)
        ShareFormatOptionCard(
            icon = SlateIconType.LINK,
            title = stringResource(R.string.share_option_drive_link),
            subtitle = stringResource(R.string.share_option_drive_link_sub),
            testTag = "share_drive_link_button",
            onClick = onShareDriveLink
        )
    }
}

@Composable
private fun SinglePagePdfExportCard(
    selectedQuality: SlateExportManager.PdfImageQuality,
    onSelectQuality: (SlateExportManager.PdfImageQuality) -> Unit,
    onSharePdf: () -> Unit,
    onSavePdf: () -> Unit
) {
    val palette = LocalSlatePalette.current
    val shape = RoundedCornerShape(20.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color.White.copy(alpha = if (palette.isDark) 0.09f else 0.18f))
            .border(1.dp, Color.White.copy(alpha = 0.40f), shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(palette.glassBubbleActive),
                contentAlignment = Alignment.Center
            ) {
                SlateVectorIcon(
                    icon = SlateIconType.PDF_DOC,
                    contentDescription = null,
                    size = 20.dp,
                    tint = palette.iconTint
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(R.string.share_option_pdf_single),
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    color = palette.textPrimary
                )
                Text(
                    text = stringResource(R.string.share_option_pdf_single_sub),
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary
                )
            }
        }

        // Image quality selector chips (120 DPI / 180 DPI / Original)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(R.string.pdf_quality_label),
                style = MaterialTheme.typography.labelSmall,
                color = palette.textSecondary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PdfQualityChip(
                    label = stringResource(R.string.pdf_quality_120),
                    selected = selectedQuality == SlateExportManager.PdfImageQuality.STANDARD_120,
                    testTag = "pdf_quality_120_button",
                    modifier = Modifier.weight(1f),
                    onClick = { onSelectQuality(SlateExportManager.PdfImageQuality.STANDARD_120) }
                )
                PdfQualityChip(
                    label = stringResource(R.string.pdf_quality_180),
                    selected = selectedQuality == SlateExportManager.PdfImageQuality.HIGH_180,
                    testTag = "pdf_quality_180_button",
                    modifier = Modifier.weight(1f),
                    onClick = { onSelectQuality(SlateExportManager.PdfImageQuality.HIGH_180) }
                )
                PdfQualityChip(
                    label = stringResource(R.string.pdf_quality_original),
                    selected = selectedQuality == SlateExportManager.PdfImageQuality.ORIGINAL,
                    testTag = "pdf_quality_original_button",
                    modifier = Modifier.weight(1f),
                    onClick = { onSelectQuality(SlateExportManager.PdfImageQuality.ORIGINAL) }
                )
            }
        }

        // Delivery actions: Share (ACTION_SEND via FileProvider) or Save (CreateDocument picker)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PdfDeliveryButton(
                label = stringResource(R.string.pdf_action_share),
                primary = true,
                testTag = "share_pdf_a4_button",
                modifier = Modifier.weight(1f),
                onClick = onSharePdf
            )
            PdfDeliveryButton(
                label = stringResource(R.string.pdf_action_save),
                primary = false,
                testTag = "save_pdf_button",
                modifier = Modifier.weight(1f),
                onClick = onSavePdf
            )
        }
    }
}

@Composable
private fun PdfQualityChip(
    label: String,
    selected: Boolean,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val palette = LocalSlatePalette.current
    val bgColor = if (selected) {
        palette.glassBubbleActive
    } else {
        Color.White.copy(alpha = if (palette.isDark) 0.06f else 0.14f)
    }
    val borderColor = if (selected) {
        palette.textPrimary.copy(alpha = 0.28f)
    } else {
        Color.White.copy(alpha = 0.34f)
    }
    Box(
        modifier = modifier
            .testTag(testTag)
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
            .semantics { this.selected = selected }
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
            ),
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PdfDeliveryButton(
    label: String,
    primary: Boolean,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val palette = LocalSlatePalette.current
    val bgColor = if (primary) {
        palette.textPrimary
    } else {
        Color.White.copy(alpha = if (palette.isDark) 0.12f else 0.28f)
    }
    val contentColor = if (primary) {
        if (palette.isDark) Color(0xFF12151C) else Color.White
    } else {
        palette.textPrimary
    }
    Box(
        modifier = modifier
            .testTag(testTag)
            .defaultMinSize(minHeight = 48.dp)
            .clip(CircleShape)
            .background(bgColor)
            .border(
                width = 1.dp,
                color = if (primary) Color.Transparent else Color.White.copy(alpha = 0.44f),
                shape = CircleShape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ShareFormatOptionCard(
    icon: SlateIconType,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit
) {
    val palette = LocalSlatePalette.current
    val shape = RoundedCornerShape(20.dp)

    Row(
        modifier = Modifier
            .testTag(testTag)
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clip(shape)
            .background(Color.White.copy(alpha = if (palette.isDark) 0.09f else 0.18f))
            .border(1.dp, Color.White.copy(alpha = 0.40f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(palette.glassBubbleActive),
            contentAlignment = Alignment.Center
        ) {
            SlateVectorIcon(
                icon = icon,
                contentDescription = null,
                size = 20.dp,
                tint = palette.iconTint
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = palette.textPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = palette.textSecondary
            )
        }
    }
}

@Composable
private fun GlassPopoverActionRow(
    icon: SlateIconType,
    label: String,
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
            .background(Color.White.copy(alpha = if (palette.isDark) 0.09f else 0.18f))
            .border(1.dp, Color.White.copy(alpha = 0.40f), CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SlateVectorIcon(
            icon = icon,
            contentDescription = null,
            size = 22.dp,
            tint = palette.iconTint
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = palette.textPrimary
        )
    }
}

/**
 * Right-edge slim vertical Liquid Glass Favourites Capsule (fully customizable):
 * - Dynamically renders all user-saved favourite Pen & Highlighter presets.
 * - Tap a slot to activate its exact preset; in Customize mode, tap a slot (or its remove badge) to remove it.
 * - Long-press a slot to overwrite it with the current Pen/Highlighter, or toggle Customize mode via the button.
 * - When Pen or Highlighter is selected and not yet in favourites, shows a quick '+' slot to add it directly.
 */
@Composable
fun FavouritesVerticalGlassCapsule(
    favourites: List<ToolPreset>,
    activeIndex: Int,
    canQuickAddCurrentBrush: Boolean,
    isCustomizing: Boolean,
    onSelectSlot: (Int) -> Unit,
    onSaveSlot: (Int) -> Unit,
    onAddCurrentBrush: () -> Unit,
    onRemoveSlot: (Int) -> Unit,
    onToggleCustomize: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSlatePalette.current

    GlassCapsule(
        modifier = modifier.testTag("favourites_capsule"),
        cornerRadius = 999.dp
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Subtle glass grip handle indicating vertical movement & left/right docking
            Box(
                modifier = Modifier
                    .testTag("favourites_drag_handle")
                    .padding(top = 2.dp, bottom = 2.dp)
                    .width(20.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(palette.iconTint.copy(alpha = 0.34f))
            )

            favourites.forEachIndexed { index, preset ->
                val isSelected = index == activeIndex && !isCustomizing
                var pressed by remember { mutableStateOf(false) }
                val scale by animateFloatAsState(
                    targetValue = if (pressed) 0.94f else 1f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                    label = "favSlotScale"
                )
                val pressGlow by animateFloatAsState(
                    targetValue = if (pressed) 0.18f else 0f,
                    animationSpec = spring(stiffness = Spring.StiffnessMedium),
                    label = "favSlotGlow"
                )

                Box(
                    modifier = Modifier
                        .testTag("favourite_slot_$index")
                        .size(48.dp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = pressGlow))
                            .pointerInput(index, preset, isCustomizing) {
                                detectTapGestures(
                                    onPress = {
                                        pressed = true
                                        tryAwaitRelease()
                                        pressed = false
                                    },
                                    onTap = {
                                        if (isCustomizing) {
                                            onRemoveSlot(index)
                                        } else {
                                            onSelectSlot(index)
                                        }
                                    },
                                    onLongPress = {
                                        if (!isCustomizing) {
                                            onSaveSlot(index)
                                        }
                                    }
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.size(40.dp)) {
                            val w = size.width
                            val h = size.height

                            // Active adaptive ring around slot
                            if (isSelected) {
                                drawCircle(
                                    color = palette.iconTint,
                                    radius = size.minDimension * 0.47f,
                                    style = Stroke(width = 1.9.dp.toPx())
                                )
                            } else {
                                drawCircle(
                                    color = palette.iconTint.copy(alpha = if (isCustomizing) 0.42f else 0.22f),
                                    radius = size.minDimension * 0.44f,
                                    style = Stroke(width = 1.dp.toPx())
                                )
                            }

                            // Frosted glass well
                            drawCircle(
                                color = Color.White.copy(alpha = if (palette.isDark) 0.10f else 0.18f),
                                radius = size.minDimension * 0.39f
                            )

                            val rawColor = Color(preset.colorArgb.toInt())
                            val inkAlpha = preset.opacity.coerceIn(0.45f, 1f)
                            val penColor = rawColor.copy(alpha = inkAlpha)
                            val lum = 0.299f * rawColor.red + 0.587f * rawColor.green + 0.114f * rawColor.blue
                            val lowContrast = (palette.isDark && lum < 0.26f) || (!palette.isDark && lum > 0.78f)
                            val casingStrokeColor = if (lowContrast) {
                                palette.iconTint.copy(alpha = 0.85f)
                            } else {
                                palette.iconTint.copy(alpha = 0.48f)
                            }
                            val outlinePx = 1.25.dp.toPx()

                            if (preset.tool == ToolType.HIGHLIGHTER) {
                                // Colored chisel highlighter icon + mini stroke swatch
                                val bodyPath = Path().apply {
                                    moveTo(w * 0.58f, h * 0.22f)
                                    lineTo(w * 0.75f, h * 0.39f)
                                    lineTo(w * 0.49f, h * 0.65f)
                                    lineTo(w * 0.32f, h * 0.48f)
                                    close()
                                }
                                val chiselTip = Path().apply {
                                    moveTo(w * 0.32f, h * 0.48f)
                                    lineTo(w * 0.49f, h * 0.65f)
                                    lineTo(w * 0.33f, h * 0.72f)
                                    lineTo(w * 0.25f, h * 0.63f)
                                    close()
                                }
                                drawPath(path = bodyPath, color = penColor)
                                drawPath(path = chiselTip, color = rawColor.copy(alpha = 0.95f))
                                drawPath(
                                    path = bodyPath,
                                    color = casingStrokeColor,
                                    style = Stroke(width = outlinePx, join = StrokeJoin.Round)
                                )
                                drawPath(
                                    path = chiselTip,
                                    color = casingStrokeColor,
                                    style = Stroke(width = outlinePx, join = StrokeJoin.Round)
                                )
                                drawLine(
                                    color = Color.White.copy(alpha = 0.55f),
                                    start = Offset(w * 0.38f, h * 0.46f),
                                    end = Offset(w * 0.58f, h * 0.26f),
                                    strokeWidth = 1.1.dp.toPx(),
                                    cap = StrokeCap.Round
                                )
                                val swatchWeight = ((preset.size / 56f).coerceIn(0.35f, 1f)) * 3.4.dp.toPx()
                                drawLine(
                                    color = penColor,
                                    start = Offset(w * 0.31f, h * 0.80f),
                                    end = Offset(w * 0.69f, h * 0.80f),
                                    strokeWidth = swatchWeight,
                                    cap = StrokeCap.Round
                                )
                            } else {
                                val swatchWeight = ((preset.size / 30f).coerceIn(0.28f, 1f)) * 2.8.dp.toPx()
                                when (preset.penType) {
                                    PenType.FOUNTAIN_PEN -> {
                                        val barrel = Path().apply {
                                            moveTo(w * 0.61f, h * 0.21f)
                                            lineTo(w * 0.75f, h * 0.35f)
                                            lineTo(w * 0.55f, h * 0.55f)
                                            lineTo(w * 0.41f, h * 0.41f)
                                            close()
                                        }
                                        val nib = Path().apply {
                                            moveTo(w * 0.41f, h * 0.41f)
                                            lineTo(w * 0.55f, h * 0.55f)
                                            lineTo(w * 0.49f, h * 0.66f)
                                            lineTo(w * 0.26f, h * 0.71f)
                                            lineTo(w * 0.31f, h * 0.48f)
                                            close()
                                        }
                                        drawPath(path = barrel, color = penColor)
                                        drawPath(path = nib, color = rawColor.copy(alpha = 0.92f))
                                        drawPath(
                                            path = barrel,
                                            color = casingStrokeColor,
                                            style = Stroke(width = outlinePx, join = StrokeJoin.Round)
                                        )
                                        drawPath(
                                            path = nib,
                                            color = casingStrokeColor,
                                            style = Stroke(width = outlinePx, join = StrokeJoin.Round)
                                        )
                                        // Fountain nib slit + breather dot
                                        drawLine(
                                            color = Color.White.copy(alpha = 0.72f),
                                            start = Offset(w * 0.27f, h * 0.70f),
                                            end = Offset(w * 0.40f, h * 0.57f),
                                            strokeWidth = 1.0.dp.toPx(),
                                            cap = StrokeCap.Round
                                        )
                                        drawCircle(
                                            color = Color.White.copy(alpha = 0.85f),
                                            radius = 1.25.dp.toPx(),
                                            center = Offset(w * 0.41f, h * 0.56f)
                                        )
                                    }

                                    PenType.BRUSH -> {
                                        val handle = Path().apply {
                                            moveTo(w * 0.64f, h * 0.21f)
                                            lineTo(w * 0.76f, h * 0.33f)
                                            lineTo(w * 0.54f, h * 0.55f)
                                            lineTo(w * 0.42f, h * 0.43f)
                                            close()
                                        }
                                        val bristles = Path().apply {
                                            moveTo(w * 0.42f, h * 0.43f)
                                            quadraticTo(w * 0.30f, h * 0.51f, w * 0.25f, h * 0.71f)
                                            quadraticTo(w * 0.45f, h * 0.67f, w * 0.54f, h * 0.55f)
                                            close()
                                        }
                                        drawPath(path = handle, color = penColor.copy(alpha = 0.78f))
                                        drawPath(path = bristles, color = rawColor.copy(alpha = 0.96f))
                                        drawPath(
                                            path = handle,
                                            color = casingStrokeColor,
                                            style = Stroke(width = outlinePx, join = StrokeJoin.Round)
                                        )
                                        drawPath(
                                            path = bristles,
                                            color = casingStrokeColor,
                                            style = Stroke(width = outlinePx, join = StrokeJoin.Round)
                                        )
                                    }

                                    PenType.PENCIL -> {
                                        val body = Path().apply {
                                            moveTo(w * 0.62f, h * 0.22f)
                                            lineTo(w * 0.75f, h * 0.35f)
                                            lineTo(w * 0.48f, h * 0.62f)
                                            lineTo(w * 0.35f, h * 0.49f)
                                            close()
                                        }
                                        val cone = Path().apply {
                                            moveTo(w * 0.35f, h * 0.49f)
                                            lineTo(w * 0.48f, h * 0.62f)
                                            lineTo(w * 0.26f, h * 0.71f)
                                            close()
                                        }
                                        drawPath(path = body, color = penColor)
                                        drawPath(path = cone, color = Color.White.copy(alpha = 0.55f))
                                        drawPath(
                                            path = body,
                                            color = casingStrokeColor,
                                            style = Stroke(width = outlinePx, join = StrokeJoin.Round)
                                        )
                                        drawPath(
                                            path = cone,
                                            color = casingStrokeColor,
                                            style = Stroke(width = outlinePx, join = StrokeJoin.Round)
                                        )
                                        // Colored graphite core tip
                                        drawCircle(
                                            color = rawColor.copy(alpha = 0.95f),
                                            radius = 2.0.dp.toPx(),
                                            center = Offset(w * 0.29f, h * 0.68f)
                                        )
                                    }

                                    PenType.MARKER -> {
                                        val barrel = Path().apply {
                                            moveTo(w * 0.59f, h * 0.21f)
                                            lineTo(w * 0.76f, h * 0.38f)
                                            lineTo(w * 0.50f, h * 0.64f)
                                            lineTo(w * 0.33f, h * 0.47f)
                                            close()
                                        }
                                        val flatTip = Path().apply {
                                            moveTo(w * 0.35f, h * 0.49f)
                                            lineTo(w * 0.48f, h * 0.62f)
                                            lineTo(w * 0.36f, h * 0.71f)
                                            lineTo(w * 0.26f, h * 0.61f)
                                            close()
                                        }
                                        drawPath(path = barrel, color = penColor)
                                        drawPath(path = flatTip, color = rawColor.copy(alpha = 0.98f))
                                        drawPath(
                                            path = barrel,
                                            color = casingStrokeColor,
                                            style = Stroke(width = outlinePx, join = StrokeJoin.Round)
                                        )
                                        drawPath(
                                            path = flatTip,
                                            color = casingStrokeColor,
                                            style = Stroke(width = outlinePx, join = StrokeJoin.Round)
                                        )
                                    }

                                    PenType.PEN -> {
                                        val barrelAndCone = Path().apply {
                                            moveTo(w * 0.62f, h * 0.22f)
                                            lineTo(w * 0.75f, h * 0.35f)
                                            lineTo(w * 0.46f, h * 0.64f)
                                            lineTo(w * 0.27f, h * 0.70f)
                                            lineTo(w * 0.33f, h * 0.51f)
                                            close()
                                        }
                                        drawPath(path = barrelAndCone, color = penColor)
                                        drawPath(
                                            path = barrelAndCone,
                                            color = casingStrokeColor,
                                            style = Stroke(width = outlinePx, join = StrokeJoin.Round)
                                        )
                                        drawLine(
                                            color = casingStrokeColor,
                                            start = Offset(w * 0.34f, h * 0.50f),
                                            end = Offset(w * 0.47f, h * 0.63f),
                                            strokeWidth = outlinePx,
                                            cap = StrokeCap.Round
                                        )
                                        drawLine(
                                            color = Color.White.copy(alpha = 0.52f),
                                            start = Offset(w * 0.41f, h * 0.47f),
                                            end = Offset(w * 0.61f, h * 0.27f),
                                            strokeWidth = 1.05.dp.toPx(),
                                            cap = StrokeCap.Round
                                        )
                                    }
                                }

                                // Subtle ink-weight underline reflecting preset pen size & cap style
                                drawLine(
                                    color = rawColor.copy(alpha = inkAlpha.coerceAtLeast(0.75f)),
                                    start = Offset(w * 0.31f, h * 0.80f),
                                    end = Offset(w * 0.69f, h * 0.80f),
                                    strokeWidth = swatchWeight,
                                    cap = if (preset.penType == PenType.MARKER) StrokeCap.Butt else StrokeCap.Round
                                )
                            }
                        }
                    }

                    // Remove badge in Customize mode
                    if (isCustomizing) {
                        Box(
                            modifier = Modifier
                                .testTag("remove_favourite_slot_$index")
                                .align(Alignment.TopEnd)
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFE11D48).copy(alpha = 0.90f))
                                .border(1.dp, Color.White.copy(alpha = 0.75f), CircleShape)
                                .clickable { onRemoveSlot(index) },
                            contentAlignment = Alignment.Center
                        ) {
                            SlateVectorIcon(
                                icon = SlateIconType.CLOSE,
                                contentDescription = stringResource(R.string.remove_from_favourites),
                                size = 11.dp,
                                tint = Color.White,
                                strokeWidthDp = 1.8.dp
                            )
                        }
                    }
                }
            }

            // Quick '+' button on the favourites bar when a Pen/Highlighter is selected & can be added
            if (canQuickAddCurrentBrush) {
                Box(
                    modifier = Modifier
                        .testTag("favourites_quick_add_button")
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = if (palette.isDark) 0.10f else 0.18f))
                        .border(1.dp, Color.White.copy(alpha = 0.40f), CircleShape)
                        .clickable(onClick = onAddCurrentBrush),
                    contentAlignment = Alignment.Center
                ) {
                    SlateVectorIcon(
                        icon = SlateIconType.PLUS,
                        contentDescription = stringResource(R.string.add_to_favourites),
                        size = 20.dp,
                        tint = palette.iconTint
                    )
                }
            }

            // Customize / Done toggle button when favourites list has items
            if (favourites.isNotEmpty()) {
                val customizeDesc = if (isCustomizing) {
                    stringResource(R.string.done_customizing_favourites)
                } else {
                    stringResource(R.string.customize_favourites)
                }
                Box(
                    modifier = Modifier
                        .testTag("favourites_customize_button")
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(
                            if (isCustomizing) {
                                palette.glassBubbleActive
                            } else {
                                Color.Transparent
                            }
                        )
                        .then(
                            if (isCustomizing) {
                                Modifier.border(1.dp, Color.White.copy(alpha = 0.55f), CircleShape)
                            } else {
                                Modifier
                            }
                        )
                        .clickable(onClick = onToggleCustomize),
                    contentAlignment = Alignment.Center
                ) {
                    SlateVectorIcon(
                        icon = if (isCustomizing) SlateIconType.CHECK else SlateIconType.SLIDERS,
                        contentDescription = customizeDesc,
                        size = 19.dp,
                        tint = palette.iconTint.copy(alpha = if (isCustomizing) 1f else 0.78f)
                    )
                }
            }
        }
    }
}

@Composable
private fun ColorDotsRow(
    selectedColorArgb: Long,
    showCustom: Boolean,
    onSelectColor: (Long) -> Unit,
    onToggleCustom: () -> Unit
) {
    val palette = LocalSlatePalette.current

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        DefaultColorSwatches.forEachIndexed { idx, swatch ->
            val isSelected = !showCustom && (swatch and 0x00FFFFFFL) == (selectedColorArgb and 0x00FFFFFFL)
            Box(
                modifier = Modifier
                    .testTag("color_swatch_$idx")
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color(swatch.toInt()))
                    .border(
                        width = if (isSelected) 2.3.dp else 1.dp,
                        color = if (isSelected) palette.iconTint else palette.iconTint.copy(alpha = 0.28f),
                        shape = CircleShape
                    )
                    .clickable { onSelectColor(swatch) }
            )
        }

        // Custom spectrum toggle dot
        Box(
            modifier = Modifier
                .testTag("custom_color_toggle")
                .size(28.dp)
                .clip(CircleShape)
                .background(
                    Brush.sweepGradient(
                        listOf(
                            Color(0xFFFF3B30),
                            Color(0xFFFFCC00),
                            Color(0xFF34C759),
                            Color(0xFF00C7BE),
                            Color(0xFF007AFF),
                            Color(0xFFAF52DE),
                            Color(0xFFFF3B30)
                        )
                    )
                )
                .border(
                    width = if (showCustom) 2.4.dp else 1.dp,
                    color = palette.iconTint,
                    shape = CircleShape
                )
                .clickable(onClick = onToggleCustom)
        )
    }
}

@Composable
private fun CustomHueSpectrumBar(
    currentColorArgb: Long,
    onColorPicked: (Long) -> Unit
) {
    val hsv = remember(currentColorArgb) {
        FloatArray(3).also { AndroidColor.colorToHSV(currentColorArgb.toInt(), it) }
    }
    var hue by remember { mutableFloatStateOf(hsv[0]) }
    var saturation by remember { mutableFloatStateOf(hsv[1].coerceAtLeast(0.75f)) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .clip(CircleShape)
                .border(1.dp, Color.White.copy(alpha = 0.55f), CircleShape)
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        hue = frac * 360f
                        val c = AndroidColor.HSVToColor(floatArrayOf(hue, saturation, 0.96f))
                        onColorPicked(c.toLong() and 0xFFFFFFFFL)
                    }
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        val frac = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                        hue = frac * 360f
                        val c = AndroidColor.HSVToColor(floatArrayOf(hue, saturation, 0.96f))
                        onColorPicked(c.toLong() and 0xFFFFFFFFL)
                    }
                }
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                drawRect(
                    brush = Brush.horizontalGradient(
                        listOf(
                            Color.hsv(0f, 0.9f, 0.96f),
                            Color.hsv(60f, 0.9f, 0.96f),
                            Color.hsv(120f, 0.9f, 0.96f),
                            Color.hsv(180f, 0.9f, 0.96f),
                            Color.hsv(240f, 0.9f, 0.96f),
                            Color.hsv(300f, 0.9f, 0.96f),
                            Color.hsv(360f, 0.9f, 0.96f)
                        )
                    )
                )
                val x = (hue / 360f).coerceIn(0f, 1f) * size.width
                drawCircle(
                    color = Color.White,
                    radius = size.height * 0.40f,
                    center = Offset(x, size.height / 2f),
                    style = Stroke(width = 2.2.dp.toPx())
                )
            }
        }
    }
}

@Composable
private fun GlassSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    testTag: String
) {
    val palette = LocalSlatePalette.current
    Slider(
        value = value,
        onValueChange = onValueChange,
        valueRange = valueRange,
        colors = SliderDefaults.colors(
            thumbColor = palette.iconTint,
            activeTrackColor = palette.iconTint.copy(alpha = 0.78f),
            inactiveTrackColor = palette.iconTint.copy(alpha = 0.18f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(32.dp)
            .testTag(testTag)
    )
}
