package com.savindu.slate.ui.components

import android.graphics.BlurMaskFilter
import android.graphics.ColorFilter
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Outline as AndroidOutline
import android.graphics.Paint as AndroidPaint
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RenderNode
import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.savindu.slate.ui.theme.LocalSlatePalette
import kotlin.math.roundToInt

/**
 * Holds a reference to the live GraphicsLayer capturing the underlying canvas/background,
 * plus its root window origin so any floating Liquid Glass element can sample & blur
 * the exact pixels directly underneath itself!
 */
@Stable
class LiquidGlassBackdropState(
    val contentLayer: GraphicsLayer
) {
    var rootOffset by mutableStateOf(Offset.Zero)
    var isRecording: Boolean = false
    var hasRecorded: Boolean = false
}

val LocalLiquidGlassBackdrop = staticCompositionLocalOf<LiquidGlassBackdropState?> { null }

@Composable
fun rememberLiquidGlassBackdrop(): LiquidGlassBackdropState {
    val graphicsLayer = rememberGraphicsLayer()
    return remember(graphicsLayer) { LiquidGlassBackdropState(graphicsLayer) }
}

/**
 * Records the Composable content into [backdropState.contentLayer] while still drawing it normally
 * to the screen, enabling floating Liquid Glass capsules above it to draw a blurred + saturated
 * copy of the live content underneath.
 */
fun Modifier.liquidGlassBackdropSource(backdropState: LiquidGlassBackdropState): Modifier {
    return this
        .onGloballyPositioned { coords ->
            if (coords.isAttached) {
                val topLeft = coords.boundsInRoot().topLeft
                if (topLeft.x.isFinite() && topLeft.y.isFinite() &&
                    (topLeft - backdropState.rootOffset).getDistanceSquared() > 0.25f
                ) {
                    backdropState.rootOffset = topLeft
                }
            }
        }
        .drawWithContent {
            if (size.width >= 1f && size.height >= 1f) {
                backdropState.isRecording = true
                try {
                    backdropState.contentLayer.record {
                        this@drawWithContent.drawContent()
                    }
                    backdropState.hasRecorded = true
                } finally {
                    backdropState.isRecording = false
                }
                drawLayer(backdropState.contentLayer)
            } else {
                drawContent()
            }
        }
}

@Composable
fun ProvideLiquidGlassBackdrop(
    backdropState: LiquidGlassBackdropState,
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalLiquidGlassBackdrop provides backdropState, content = content)
}

/**
 * Reusable `Modifier.liquidGlass(shape)` implementing true optical Liquid Glass:
 *
 * 1. REAL TRANSPARENCY:
 *    - Nearly clear white tint: 9% alpha in light mode (6-12%), 11% alpha in dark mode (8-14%).
 *    - Never uses any gray or dark opaque fill.
 *
 * 2. REAL BACKDROP BLUR:
 *    - Android 12+ (API 31+): Draws the live background `GraphicsLayer` into an offscreen
 *      `RenderNode` clipped to [shape], applying `RenderEffect.createBlurEffect` (20dp radius)
 *      chained with a `ColorMatrixColorFilter` saturation boost (1.42x) so strokes, images, and
 *      colors passing beneath the toolbar look vivid and genuinely frosted.
 *    - Below API 31: Falls back cleanly to a 10% white tint with a soft vertical gradient.
 *
 * 3. GLASS EDGES, SPECULAR LIGHT & SOFT DROP SHADOW:
 *    - Very soft drop shadow (blur 24dp, y-offset 8dp, black at 11% alpha) drawn outside the clip.
 *    - Thin inner highlight across the top 40% of the shape (white at 15% alpha -> transparent).
 *    - 1dp specular border: white at 70% alpha at top-left, fading to 5% alpha in the middle,
 *      with a faint 25% highlight at the bottom-right.
 */
@Composable
fun Modifier.liquidGlass(
    shape: Shape = CircleShape,
    brightenAlpha: Float = 0f,
    surfaceColorOverride: Color? = null,
    isMenu: Boolean = false
): Modifier {
    val palette = LocalSlatePalette.current
    val backdrop = LocalLiquidGlassBackdrop.current

    var elementOffsetInRoot by remember { mutableStateOf(Offset.Zero) }

    // Cache Android 12+ RenderNode with chained Blur + Saturation Boost
    val blurNodeHolder = remember { BlurRenderNodeHolder() }
    val shadowPaint = remember {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            style = AndroidPaint.Style.FILL
        }
    }

    val baseTint = surfaceColorOverride ?: if (isMenu) palette.menuGlassSurface else palette.glassTint
    val maxTintAlpha = when {
        isMenu -> 0.96f
        surfaceColorOverride != null -> 0.58f
        else -> 0.45f
    }
    val effectiveTintAlpha = (baseTint.alpha + brightenAlpha).coerceIn(0f, maxTintAlpha)
    val effectiveTint = baseTint.copy(alpha = effectiveTintAlpha)

    val borderBrush = Brush.linearGradient(
        colorStops = arrayOf(
            0.0f to Color.White.copy(alpha = (0.70f + brightenAlpha * 0.5f).coerceAtMost(0.95f)),
            0.52f to Color.White.copy(alpha = 0.05f),
            1.0f to Color.White.copy(alpha = (0.25f + brightenAlpha * 0.35f).coerceAtMost(0.60f))
        )
    )

    return this
        .onGloballyPositioned { coords ->
            if (coords.isAttached) {
                val topLeft = coords.boundsInRoot().topLeft
                if (topLeft.x.isFinite() && topLeft.y.isFinite() &&
                    (topLeft - elementOffsetInRoot).getDistanceSquared() > 0.25f
                ) {
                    elementOffsetInRoot = topLeft
                }
            }
        }
        // Step A: Soft, low-opacity floating drop shadow (blur 24dp, y-offset 8dp, black at 11% alpha)
        // Rendered BEFORE clipping so the shadow radiates softly outside the glass capsule!
        .drawBehind {
            if (size.width > 1f && size.height > 1f) {
                val blurPx = 24.dp.toPx()
                val dyPx = 8.dp.toPx()
                val shadowColor = Color.Black.copy(alpha = if (palette.isDark) 0.12f else 0.10f).toArgb()
                shadowPaint.color = shadowColor
                shadowPaint.maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)

                val outline = shape.createOutline(size, layoutDirection, this)
                drawContext.canvas.nativeCanvas.apply {
                    save()
                    translate(0f, dyPx)
                    when (outline) {
                        is Outline.Rounded -> {
                            val rr = outline.roundRect
                            drawRoundRect(
                                rr.left,
                                rr.top,
                                rr.right,
                                rr.bottom,
                                rr.topLeftCornerRadius.x,
                                rr.topLeftCornerRadius.y,
                                shadowPaint
                            )
                        }
                        is Outline.Rectangle -> {
                            val r = outline.rect
                            drawRect(r.left, r.top, r.right, r.bottom, shadowPaint)
                        }
                        is Outline.Generic -> {
                            drawPath(outline.path.asAndroidPath(), shadowPaint)
                        }
                    }
                    restore()
                }
            }
        }
        // Step B: Clip to capsule/circle/rounded shape & render real frosted backdrop + glass light
        .clip(shape)
        .drawWithContent {
            val w = size.width
            val h = size.height

            if (w > 1f && h > 1f) {
                val relX = if (backdrop != null) elementOffsetInRoot.x - backdrop.rootOffset.x else 0f
                val relY = if (backdrop != null) elementOffsetInRoot.y - backdrop.rootOffset.y else 0f
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    w >= 2f &&
                    h >= 2f &&
                    backdrop != null &&
                    backdrop.hasRecorded &&
                    !backdrop.isRecording &&
                    relX.isFinite() &&
                    relY.isFinite()
                ) {
                    // Android 12+ Real Backdrop Blur + Saturation
                    val blurRadiusPx = (if (isMenu) 32.dp else 20.dp).toPx()

                    blurNodeHolder.drawBlurredBackdrop(
                        drawScope = this,
                        backdropLayer = backdrop.contentLayer,
                        relX = relX,
                        relY = relY,
                        width = w.roundToInt().coerceAtLeast(2),
                        height = h.roundToInt().coerceAtLeast(2),
                        blurRadiusPx = blurRadiusPx,
                        saturation = if (isMenu) 1.06f else 1.42f
                    )

                    // Frosted tint fill (high legibility scrim for menus, clear white tint for bars)
                    drawRect(color = effectiveTint)
                } else {
                    // Below API 31 (or when no backdrop source provided):
                    val fallbackBrush = if (isMenu || surfaceColorOverride != null) {
                        val fallbackTopAlpha = if (isMenu) {
                            (effectiveTintAlpha * 1.03f).coerceIn(0f, 0.96f)
                        } else {
                            (effectiveTintAlpha * 1.04f).coerceIn(0f, 0.62f)
                        }
                        val fallbackBottomAlpha = if (isMenu) {
                            (effectiveTintAlpha * 0.94f).coerceIn(0f, 0.92f)
                        } else {
                            (effectiveTintAlpha * 0.78f).coerceIn(0f, 0.48f)
                        }
                        Brush.verticalGradient(
                            colors = listOf(
                                baseTint.copy(alpha = fallbackTopAlpha),
                                baseTint.copy(alpha = fallbackBottomAlpha)
                            )
                        )
                    } else {
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = (0.13f + brightenAlpha).coerceAtMost(0.42f)),
                                Color.White.copy(alpha = (0.07f + brightenAlpha * 0.6f).coerceAtMost(0.32f))
                            )
                        )
                    }
                    drawRect(brush = fallbackBrush)
                }

                // Subtle curved-glass inner highlight across the top 40% at ~15% white alpha
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = (0.15f + brightenAlpha * 0.4f).coerceAtMost(0.40f)),
                            Color.Transparent
                        ),
                        startY = 0f,
                        endY = h * 0.40f
                    ),
                    size = Size(w, h * 0.40f)
                )
            }

            drawContent()
        }
        // Step C: 1dp Specular Rim Border (70% top-left -> 5% middle -> 25% bottom-right)
        .border(width = 1.dp, brush = borderBrush, shape = shape)
}

/**
 * Helper class encapsulating Android 12+ `RenderNode` + `RenderEffect` so class verification
 * stays clean across minSdk 26-30 while delivering hardware-accelerated frosted glass on API 31+.
 */
private class BlurRenderNodeHolder {
    private var renderNodeObj: Any? = null
    private var lastBlurPx: Float = -1f
    private var lastSaturation: Float = -1f

    fun drawBlurredBackdrop(
        drawScope: DrawScope,
        backdropLayer: GraphicsLayer,
        relX: Float,
        relY: Float,
        width: Int,
        height: Int,
        blurRadiusPx: Float,
        saturation: Float
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        if (width < 2 || height < 2 || !blurRadiusPx.isFinite() || blurRadiusPx <= 0.5f) return

        try {
            val node = (renderNodeObj as? RenderNode) ?: RenderNode("LiquidGlassBlur").also {
                renderNodeObj = it
            }

            if (lastBlurPx != blurRadiusPx || lastSaturation != saturation) {
                val blurEffect = AndroidRenderEffect.createBlurEffect(
                    blurRadiusPx,
                    blurRadiusPx,
                    Shader.TileMode.CLAMP
                )
                val cm = ColorMatrix().apply { setSaturation(saturation) }
                val satFilter: ColorFilter = ColorMatrixColorFilter(cm)
                val chained = AndroidRenderEffect.createColorFilterEffect(satFilter, blurEffect)
                node.setRenderEffect(chained)
                lastBlurPx = blurRadiusPx
                lastSaturation = saturation
            }

            node.setPosition(0, 0, width, height)
            val recCanvas = node.beginRecording(width, height)
            try {
                // Record the exact slice of the canvas GraphicsLayer beneath this control
                val prevCanvas = drawScope.drawContext.canvas
                val prevSize = drawScope.drawContext.size
                val composeRecCanvas = androidx.compose.ui.graphics.Canvas(recCanvas)
                drawScope.drawContext.canvas = composeRecCanvas
                drawScope.drawContext.size = Size(width.toFloat(), height.toFloat())
                try {
                    composeRecCanvas.save()
                    composeRecCanvas.translate(-relX, -relY)
                    drawScope.drawLayer(backdropLayer)
                    composeRecCanvas.restore()
                } finally {
                    drawScope.drawContext.canvas = prevCanvas
                    drawScope.drawContext.size = prevSize
                }
            } finally {
                node.endRecording()
            }

            val targetNativeCanvas = drawScope.drawContext.canvas.nativeCanvas
            if (targetNativeCanvas.isHardwareAccelerated && node.hasDisplayList()) {
                targetNativeCanvas.drawRenderNode(node)
            }
        } catch (_: Throwable) {
            // Gracefully fall back to translucent glass fill on any transient HWUI/RenderNode issue
        }
    }
}

/**
 * Applies Android 12+ RenderEffect blur to a full container layer (e.g., behind modals),
 * with clean no-op fallback on Android 8-11.
 */
fun Modifier.backdropBlurIfSupported(radiusPx: Float): Modifier {
    if (radiusPx <= 0.5f) return this
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        this.graphicsLayer {
            renderEffect = AndroidRenderEffect.createBlurEffect(
                radiusPx,
                radiusPx,
                Shader.TileMode.CLAMP
            ).asComposeRenderEffect()
        }
    } else {
        this
    }
}

/**
 * Circular Liquid Glass Button:
 * - Scales to 0.94 with a spring on press and brightens the glass tint briefly.
 * - Uses adaptive icon tint (#1C1F26@85% on light board, White@92% on dark board).
 */
@Composable
fun GlassCircleButton(
    icon: SlateIconType,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    iconSize: Dp = 24.dp,
    enabled: Boolean = true,
    active: Boolean = false,
    testTagName: String? = null
) {
    val palette = LocalSlatePalette.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.94f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "glassCircleScale"
    )
    val pressBrighten by animateFloatAsState(
        targetValue = if (isPressed && enabled) palette.glassPressedBrightenAlpha else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "glassCircleBrighten"
    )

    val tagMod = if (testTagName != null) Modifier.testTag(testTagName) else Modifier

    Box(
        modifier = modifier
            .then(tagMod)
            .minimumInteractiveComponentSize()
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.38f
            }
            .liquidGlass(
                shape = CircleShape,
                brightenAlpha = pressBrighten,
                surfaceColorOverride = if (active) palette.glassBubbleActive else null
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        SlateVectorIcon(
            icon = icon,
            contentDescription = contentDescription,
            size = iconSize,
            tint = palette.iconTint
        )
    }
}

/**
 * Individual button inside a shared Liquid Glass capsule (e.g. Undo, Redo, Import, Share, New).
 * Scales to 0.94 on press and flashes a soft luminous highlight bubble.
 */
@Composable
fun GlassCapsuleIconButton(
    icon: SlateIconType,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isActive: Boolean = false,
    buttonSize: Dp = 42.dp,
    iconSize: Dp = 23.dp,
    testTagName: String? = null
) {
    val palette = LocalSlatePalette.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.94f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "capsuleBtnScale"
    )
    val pressAlpha by animateFloatAsState(
        targetValue = when {
            isPressed && enabled -> 0.28f
            isActive -> 0.22f
            else -> 0f
        },
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "capsuleBtnGlow"
    )

    val tagMod = if (testTagName != null) Modifier.testTag(testTagName) else Modifier

    Box(
        modifier = modifier
            .then(tagMod)
            .defaultMinSize(minWidth = 44.dp, minHeight = 48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.34f
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(buttonSize)
                .then(
                    if (pressAlpha > 0.01f) {
                        Modifier
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = pressAlpha))
                            .border(
                                1.dp,
                                Brush.linearGradient(
                                    colorStops = arrayOf(
                                        0.0f to Color.White.copy(alpha = 0.72f),
                                        0.5f to Color.White.copy(alpha = 0.08f),
                                        1.0f to Color.White.copy(alpha = 0.28f)
                                    )
                                ),
                                CircleShape
                            )
                    } else {
                        Modifier
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            SlateVectorIcon(
                icon = icon,
                contentDescription = contentDescription,
                size = iconSize,
                tint = palette.iconTint
            )
        }
    }
}

/**
 * Liquid Glass container capsule using `Modifier.liquidGlass(shape)`.
 */
@Composable
fun GlassCapsule(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 999.dp,
    brightenAlpha: Float = 0f,
    isMenu: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = if (cornerRadius >= 500.dp) CircleShape else RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier.liquidGlass(
            shape = shape,
            brightenAlpha = brightenAlpha,
            isMenu = isMenu
        ),
        content = content
    )
}

/**
 * Top-center 4-tool Liquid Glass Capsule:
 * - Selected tool gets a lighter clear glass bubble (white at 22% alpha + its own specular rim highlight)
 *   that slides smoothly between tools with a spring animation.
 * - Adaptive icon colors (#1C1F26@85% on light board, White@92% on dark board).
 * - Scales to 0.94 on press and brightens briefly.
 */
@Composable
fun SlidingToolGlassCapsule(
    selectedIndex: Int,
    icons: List<Pair<SlateIconType, String>>,
    testTags: List<String>,
    onToolTapped: (Int) -> Unit,
    modifier: Modifier = Modifier,
    trailingContent: (@Composable () -> Unit)? = null
) {
    val palette = LocalSlatePalette.current
    val itemSlotSize = 48.dp
    val pad = 4.dp

    val bubbleOffsetX by animateDpAsState(
        targetValue = itemSlotSize * selectedIndex,
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "slidingGlassBubble"
    )

    GlassCapsule(
        modifier = modifier,
        cornerRadius = 999.dp
    ) {
        Row(
            modifier = Modifier.padding(pad),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box {
                // Sliding lighter clear glass bubble (white at 22% alpha + own specular rim highlight)
                Box(
                    modifier = Modifier
                        .offset(x = bubbleOffsetX)
                        .size(itemSlotSize)
                        .clip(CircleShape)
                        .background(palette.glassBubbleActive)
                        .drawWithContent {
                            // Top 40% curved inner sheen on the bubble
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = 0.20f),
                                        Color.Transparent
                                    ),
                                    startY = 0f,
                                    endY = size.height * 0.45f
                                )
                            )
                            drawContent()
                        }
                        .border(
                            width = 1.dp,
                            brush = Brush.linearGradient(
                                colorStops = arrayOf(
                                    0.0f to Color.White.copy(alpha = 0.80f),
                                    0.5f to Color.White.copy(alpha = 0.10f),
                                    1.0f to Color.White.copy(alpha = 0.32f)
                                )
                            ),
                            shape = CircleShape
                        )
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    icons.forEachIndexed { index, (icon, desc) ->
                        val interactionSource = remember { MutableInteractionSource() }
                        val isPressed by interactionSource.collectIsPressedAsState()
                        val pressScale by animateFloatAsState(
                            targetValue = if (isPressed) 0.94f else 1f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium
                            ),
                            label = "toolPressScale"
                        )
                        val pressGlow by animateFloatAsState(
                            targetValue = if (isPressed) 0.16f else 0f,
                            animationSpec = spring(stiffness = Spring.StiffnessMedium),
                            label = "toolPressGlow"
                        )
                        val isSelected = index == selectedIndex

                        Box(
                            modifier = Modifier
                                .testTag(testTags.getOrElse(index) { "tool_$index" })
                                .size(itemSlotSize)
                                .graphicsLayer {
                                    scaleX = pressScale
                                    scaleY = pressScale
                                }
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = pressGlow))
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = null,
                                    onClick = { onToolTapped(index) }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            SlateVectorIcon(
                                icon = icon,
                                contentDescription = desc,
                                size = 24.dp,
                                tint = if (isSelected) {
                                    if (palette.isDark) Color.White else Color(0xFF1C1F26)
                                } else {
                                    palette.iconTint
                                },
                                strokeWidthDp = if (isSelected) 1.95.dp else 1.65.dp
                            )
                        }
                    }
                }
            }

            if (trailingContent != null) {
                Box(
                    modifier = Modifier
                        .padding(horizontal = 2.dp)
                        .width(1.dp)
                        .height(24.dp)
                        .background(palette.iconTint.copy(alpha = 0.16f))
                )
                trailingContent()
            }
        }
    }
}

/**
 * Pressable Liquid Glass Pill button with 0.94 spring scale-down and tint brightening on press.
 */
@Composable
fun GlassPillButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    active: Boolean = false,
    isMenu: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = LocalSlatePalette.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.94f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "pillScale"
    )
    val pressBrighten by animateFloatAsState(
        targetValue = if (isPressed && enabled) palette.glassPressedBrightenAlpha else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "pillBrighten"
    )

    val clickMod = if (!enabled) {
        Modifier
    } else if (onLongClick != null) {
        Modifier.pointerInput(onClick, onLongClick) {
            detectTapGestures(
                onTap = { onClick() },
                onLongPress = { onLongClick() }
            )
        }
    } else {
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = true,
            onClick = onClick
        )
    }

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.5f
            }
            .liquidGlass(
                shape = CircleShape,
                brightenAlpha = pressBrighten,
                surfaceColorOverride = if (active) palette.glassBubbleActive else null,
                isMenu = isMenu
            )
            .then(clickMod),
        contentAlignment = Alignment.Center,
        content = content
    )
}
