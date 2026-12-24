package com.savindu.slate.ui.canvas

import android.graphics.Bitmap
import android.graphics.BlendMode as AndroidBlendMode
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint as AndroidPaint
import android.graphics.Path as AndroidPath
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Typeface
import android.os.Build
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import com.savindu.slate.model.PenType
import com.savindu.slate.model.PlacedImageItem
import com.savindu.slate.model.ShapeItem
import com.savindu.slate.model.ShapeKind
import com.savindu.slate.model.SlateDocument
import com.savindu.slate.model.StrokeItem
import com.savindu.slate.model.StrokePoint
import com.savindu.slate.model.ToolType
import com.savindu.slate.ui.board.PageTemplateRenderer
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

object StrokeRenderer {

    /**
     * Builds a smooth quadratic Bezier Compose Path from raw/pressure points.
     */
    fun buildComposePath(points: List<StrokePoint>): Path {
        val path = Path()
        if (points.isEmpty()) return path
        if (points.size == 1) {
            val p = points[0]
            path.moveTo(p.x, p.y)
            path.lineTo(p.x + 0.1f, p.y + 0.1f)
            return path
        }
        path.moveTo(points[0].x, points[0].y)
        for (i in 1 until points.size - 1) {
            val curr = points[i]
            val next = points[i + 1]
            val midX = (curr.x + next.x) * 0.5f
            val midY = (curr.y + next.y) * 0.5f
            path.quadraticTo(curr.x, curr.y, midX, midY)
        }
        val last = points.last()
        path.lineTo(last.x, last.y)
        return path
    }

    /**
     * Builds an Android native Path with quadratic Bezier smoothing for bitmap caching & PNG export.
     */
    fun buildAndroidPath(points: List<StrokePoint>): AndroidPath {
        val path = AndroidPath()
        if (points.isEmpty()) return path
        if (points.size == 1) {
            val p = points[0]
            path.moveTo(p.x, p.y)
            path.lineTo(p.x + 0.1f, p.y + 0.1f)
            return path
        }
        path.moveTo(points[0].x, points[0].y)
        for (i in 1 until points.size - 1) {
            val curr = points[i]
            val next = points[i + 1]
            val midX = (curr.x + next.x) * 0.5f
            val midY = (curr.y + next.y) * 0.5f
            path.quadTo(curr.x, curr.y, midX, midY)
        }
        val last = points.last()
        path.lineTo(last.x, last.y)
        return path
    }

    /**
     * Deterministic spatial hash in [0f, 1f] anchored to canvas world coordinates so Pencil
     * graphite grain feels like real paper tooth and never flickers across frames or exports.
     */
    private fun graphiteHash01(ix: Int, iy: Int, salt: Int): Float {
        var h = ix * 374761393 + iy * 668265263 + salt * 1442695041
        h = (h xor (h ushr 13)) * 1274126177
        h = h xor (h ushr 16)
        return ((h and 0x7FFFFFFF).toFloat() / 2147483647f)
    }

    private fun smoothStep01(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        return c * c * (3f - 2f * c)
    }

    private fun computeBrushTaperEnvelope(segIndex: Int, totalSegments: Int): Float {
        if (totalSegments <= 1) return 0.72f
        val window = min(6, max(2, totalSegments / 3))
        val distFromStart = segIndex.toFloat() / window.toFloat()
        val distFromEnd = (totalSegments - 1 - segIndex).toFloat() / window.toFloat()
        val edge = min(distFromStart, distFromEnd)
        return if (edge >= 1f) 1f else (0.18f + 0.82f * smoothStep01(edge))
    }

    private fun computeFountainSegmentWidth(
        baseSize: Float,
        curr: StrokePoint,
        next: StrokePoint,
        segIndex: Int,
        totalSegments: Int
    ): Float {
        val dx = next.x - curr.x
        val dy = next.y - curr.y
        val dist = hypot(dx, dy)
        val rawSpeed = if (curr.speed > 0.005f || next.speed > 0.005f) {
            (curr.speed + next.speed) * 0.5f
        } else {
            (dist / 15f).coerceIn(0f, 2.6f)
        }
        // Faster strokes produce sleeker ink lines; firmer pressure spreads the split nib
        val speedFactor = (1.14f / (1f + rawSpeed * 0.65f)).coerceIn(0.42f, 1.14f)
        val p = ((curr.pressure + next.pressure) * 0.5f).coerceIn(0.08f, 1.45f)
        val pressureFactor = 0.54f + p * 0.74f
        val angle = if (dist > 0.05f) atan2(dy, dx) else 0.78f
        val nibAngleFactor = 0.86f + 0.20f * abs(sin(angle - 0.72f))
        val tipTaper = if (totalSegments >= 4 && (segIndex == 0 || segIndex == totalSegments - 1)) {
            0.70f
        } else {
            1f
        }
        return max(0.85f, baseSize * pressureFactor * speedFactor * nibAngleFactor * tipTaper)
    }

    private fun computeBrushSegmentWidth(
        baseSize: Float,
        curr: StrokePoint,
        next: StrokePoint,
        segIndex: Int,
        totalSegments: Int,
        hasPressureVariance: Boolean
    ): Float {
        val taper = computeBrushTaperEnvelope(segIndex, totalSegments)
        val p = ((curr.pressure + next.pressure) * 0.5f).coerceIn(0.05f, 1.45f)
        val pressureFactor = if (hasPressureVariance) {
            0.22f + p.pow(1.22f) * 1.52f
        } else {
            1.18f
        }
        return max(0.9f, baseSize * pressureFactor * taper)
    }

    /**
     * Draws a single StrokeItem on a Compose DrawScope (used for active live stroke & moving selections).
     * Implements all 5 PenTypes (Pen, Fountain Pen, Brush, Pencil, Marker) plus Highlighter & Eraser.
     */
    fun DrawScope.drawComposeStroke(stroke: StrokeItem, isDarkCanvas: Boolean) {
        if (stroke.points.isEmpty()) return

        when (stroke.tool) {
            ToolType.ERASER -> {
                val path = buildComposePath(stroke.points)
                drawPath(
                    path = path,
                    color = Color.Transparent,
                    style = Stroke(
                        width = stroke.size,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    ),
                    blendMode = BlendMode.Clear
                )
            }
            ToolType.HIGHLIGHTER -> {
                val baseColor = Color(stroke.colorArgb.toInt()).copy(alpha = stroke.opacity.coerceIn(0.05f, 1f))
                val path = buildComposePath(stroke.points)
                drawPath(
                    path = path,
                    color = baseColor,
                    style = Stroke(
                        width = stroke.size,
                        cap = StrokeCap.Butt,
                        join = StrokeJoin.Bevel,
                        miter = 2f
                    ),
                    blendMode = if (isDarkCanvas) BlendMode.Plus else BlendMode.Multiply
                )
            }
            else -> {
                val rawColor = Color(stroke.colorArgb.toInt())
                val clampedOpacity = stroke.opacity.coerceIn(0.05f, 1f)

                when (stroke.penType) {
                    PenType.PEN -> {
                        // Even line that stays strictly consistent whatever pressure or speed is used
                        val baseColor = rawColor.copy(alpha = clampedOpacity)
                        val path = buildComposePath(stroke.points)
                        drawPath(
                            path = path,
                            color = baseColor,
                            style = Stroke(
                                width = max(1f, stroke.size),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                    }

                    PenType.FOUNTAIN_PEN -> {
                        val inkColor = rawColor.copy(alpha = clampedOpacity)
                        if (stroke.points.size == 1) {
                            val p0 = stroke.points[0]
                            val r = max(0.8f, stroke.size * (0.35f + p0.pressure.coerceIn(0.1f, 1.4f) * 0.25f))
                            drawCircle(color = inkColor, radius = r, center = Offset(p0.x, p0.y))
                        } else {
                            val segCount = stroke.points.size - 1
                            var prevMid = Offset(stroke.points[0].x, stroke.points[0].y)
                            var smoothedW = computeFountainSegmentWidth(
                                stroke.size,
                                stroke.points[0],
                                stroke.points[1],
                                0,
                                segCount
                            )
                            for (i in 1 until stroke.points.size) {
                                val curr = stroke.points[i - 1]
                                val next = stroke.points[i]
                                val mid = if (i < stroke.points.size - 1) {
                                    Offset((curr.x + next.x) * 0.5f, (curr.y + next.y) * 0.5f)
                                } else {
                                    Offset(next.x, next.y)
                                }
                                val targetW = computeFountainSegmentWidth(
                                    stroke.size,
                                    curr,
                                    next,
                                    i - 1,
                                    segCount
                                )
                                smoothedW = smoothedW * 0.42f + targetW * 0.58f
                                val segPath = Path().apply {
                                    moveTo(prevMid.x, prevMid.y)
                                    quadraticTo(curr.x, curr.y, mid.x, mid.y)
                                }
                                drawPath(
                                    path = segPath,
                                    color = inkColor,
                                    style = Stroke(
                                        width = smoothedW,
                                        cap = StrokeCap.Round,
                                        join = StrokeJoin.Round
                                    )
                                )
                                prevMid = mid
                            }
                        }
                    }

                    PenType.BRUSH -> {
                        val hasPressureVariance = stroke.points.size > 2 &&
                            (stroke.points.maxOf { it.pressure } - stroke.points.minOf { it.pressure }) > 0.05f
                        if (stroke.points.size == 1) {
                            val p0 = stroke.points[0]
                            val r = max(1f, stroke.size * (0.28f + p0.pressure.coerceIn(0.1f, 1.4f) * 0.55f))
                            drawCircle(
                                color = rawColor.copy(alpha = clampedOpacity * 0.24f),
                                radius = r * 1.22f,
                                center = Offset(p0.x, p0.y)
                            )
                            drawCircle(
                                color = rawColor.copy(alpha = clampedOpacity * 0.94f),
                                radius = r,
                                center = Offset(p0.x, p0.y)
                            )
                        } else {
                            val segCount = stroke.points.size - 1
                            var prevMid = Offset(stroke.points[0].x, stroke.points[0].y)
                            var smoothedW = computeBrushSegmentWidth(
                                stroke.size,
                                stroke.points[0],
                                stroke.points[1],
                                0,
                                segCount,
                                hasPressureVariance
                            )
                            val softHaloColor = rawColor.copy(alpha = (clampedOpacity * 0.20f).coerceIn(0.02f, 0.45f))
                            val coreBrushColor = rawColor.copy(alpha = (clampedOpacity * 0.94f).coerceIn(0.05f, 1f))

                            for (i in 1 until stroke.points.size) {
                                val curr = stroke.points[i - 1]
                                val next = stroke.points[i]
                                val mid = if (i < stroke.points.size - 1) {
                                    Offset((curr.x + next.x) * 0.5f, (curr.y + next.y) * 0.5f)
                                } else {
                                    Offset(next.x, next.y)
                                }
                                val targetW = computeBrushSegmentWidth(
                                    stroke.size,
                                    curr,
                                    next,
                                    i - 1,
                                    segCount,
                                    hasPressureVariance
                                )
                                smoothedW = smoothedW * 0.38f + targetW * 0.62f
                                val segPath = Path().apply {
                                    moveTo(prevMid.x, prevMid.y)
                                    quadraticTo(curr.x, curr.y, mid.x, mid.y)
                                }
                                // Soft feathered bristle edge + rich tapered core
                                drawPath(
                                    path = segPath,
                                    color = softHaloColor,
                                    style = Stroke(
                                        width = smoothedW * 1.24f,
                                        cap = StrokeCap.Round,
                                        join = StrokeJoin.Round
                                    )
                                )
                                drawPath(
                                    path = segPath,
                                    color = coreBrushColor,
                                    style = Stroke(
                                        width = smoothedW,
                                        cap = StrokeCap.Round,
                                        join = StrokeJoin.Round
                                    )
                                )
                                prevMid = mid
                            }
                        }
                    }

                    PenType.PENCIL -> {
                        drawComposePencilStroke(stroke, rawColor, clampedOpacity)
                    }

                    PenType.MARKER -> {
                        drawComposeMarkerStroke(stroke, rawColor, clampedOpacity)
                    }
                }
            }
        }
    }

    private fun DrawScope.drawComposePencilStroke(
        stroke: StrokeItem,
        rawColor: Color,
        clampedOpacity: Float
    ) {
        val cellSize = max(1.8f, stroke.size * 0.34f)
        if (stroke.points.size == 1) {
            val p0 = stroke.points[0]
            val pNorm = p0.pressure.coerceIn(0.05f, 1.35f)
            val darkness = (0.18f + 0.82f * pNorm.pow(1.22f)).coerceIn(0.14f, 1f)
            val r = max(0.8f, stroke.size * 0.46f)
            drawCircle(
                color = rawColor.copy(alpha = (clampedOpacity * darkness * 0.68f).coerceIn(0.04f, 1f)),
                radius = r,
                center = Offset(p0.x, p0.y)
            )
            return
        }

        var prevMid = Offset(stroke.points[0].x, stroke.points[0].y)
        for (i in 1 until stroke.points.size) {
            val curr = stroke.points[i - 1]
            val next = stroke.points[i]
            val mid = if (i < stroke.points.size - 1) {
                Offset((curr.x + next.x) * 0.5f, (curr.y + next.y) * 0.5f)
            } else {
                Offset(next.x, next.y)
            }
            val pNorm = ((curr.pressure + next.pressure) * 0.5f).coerceIn(0.05f, 1.35f)
            // Lighter strokes look faded; harder presses look darker and denser
            val darkness = (0.18f + 0.82f * pNorm.pow(1.25f)).coerceIn(0.14f, 1f)
            val segWidth = max(1.1f, stroke.size * (0.80f + 0.28f * pNorm))

            val segPath = Path().apply {
                moveTo(prevMid.x, prevMid.y)
                quadraticTo(curr.x, curr.y, mid.x, mid.y)
            }
            // Soft dry graphite base wash
            drawPath(
                path = segPath,
                color = rawColor.copy(alpha = (clampedOpacity * darkness * 0.36f).coerceIn(0.03f, 0.92f)),
                style = Stroke(
                    width = segWidth,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )

            // Deterministic grainy graphite flecks anchored to paper world grid
            val dx = mid.x - prevMid.x
            val dy = mid.y - prevMid.y
            val segLen = hypot(dx, dy)
            val step = max(1.6f, stroke.size * 0.36f)
            val steps = max(1, (segLen / step).toInt().coerceAtMost(48))
            val nx = if (segLen > 0.01f) -dy / segLen else 0f
            val ny = if (segLen > 0.01f) dx / segLen else 1f
            val strands = if (segWidth >= 6f) 3 else 2

            for (sIdx in 0..steps) {
                val t = sIdx.toFloat() / steps.toFloat()
                val invT = 1f - t
                val bx = invT * invT * prevMid.x + 2f * invT * t * curr.x + t * t * mid.x
                val by = invT * invT * prevMid.y + 2f * invT * t * curr.y + t * t * mid.y
                val gx = floor(bx / cellSize).toInt()
                val gy = floor(by / cellSize).toInt()

                for (strand in 0 until strands) {
                    val hPresence = graphiteHash01(gx, gy, strand * 31 + 7)
                    // Harder press fills more paper tooth valleys
                    val threshold = (0.56f - 0.38f * pNorm).coerceIn(0.12f, 0.62f)
                    if (hPresence >= threshold) {
                        val spread = (graphiteHash01(gx, gy, strand * 17 + 3) - 0.5f) * segWidth * 0.82f
                        val jitterAlong = (graphiteHash01(gx, gy, strand * 13 + 11) - 0.5f) * step * 0.6f
                        val px = bx + nx * spread + (if (segLen > 0.01f) (dx / segLen) * jitterAlong else 0f)
                        val py = by + ny * spread + (if (segLen > 0.01f) (dy / segLen) * jitterAlong else 0f)
                        val fleckRadius = max(0.55f, segWidth * (0.14f + 0.16f * graphiteHash01(gx, gy, strand + 29)))
                        val fleckAlpha = (clampedOpacity * darkness * (0.45f + 0.52f * hPresence)).coerceIn(0.04f, 1f)
                        drawCircle(
                            color = rawColor.copy(alpha = fleckAlpha),
                            radius = fleckRadius,
                            center = Offset(px, py)
                        )
                    }
                }
            }
            prevMid = mid
        }
    }

    private fun DrawScope.drawComposeMarkerStroke(
        stroke: StrokeItem,
        rawColor: Color,
        clampedOpacity: Float
    ) {
        // Thick, bold, opaque line with an angled flat-tip chisel feel
        val markerAlpha = (0.55f + clampedOpacity * 0.45f).coerceIn(0.55f, 1f)
        val markerColor = rawColor.copy(alpha = markerAlpha)
        val boldWidth = max(2.4f, stroke.size * 1.35f)
        // 32-degree angled flat chisel nib vector
        val halfNib = boldWidth * 0.5f
        val nibDx = halfNib * 0.848f
        val nibDy = -halfNib * 0.530f

        if (stroke.points.size == 1) {
            val p = stroke.points[0]
            val cap = Path().apply {
                moveTo(p.x - nibDx - nibDy * 0.32f, p.y - nibDy + nibDx * 0.32f)
                lineTo(p.x + nibDx - nibDy * 0.32f, p.y + nibDy + nibDx * 0.32f)
                lineTo(p.x + nibDx + nibDy * 0.32f, p.y + nibDy - nibDx * 0.32f)
                lineTo(p.x - nibDx + nibDy * 0.32f, p.y - nibDy - nibDx * 0.32f)
                close()
            }
            drawPath(path = cap, color = markerColor)
            return
        }

        val ribbon = Path()
        var prevX = stroke.points[0].x
        var prevY = stroke.points[0].y
        for (i in 1 until stroke.points.size) {
            val curr = stroke.points[i - 1]
            val next = stroke.points[i]
            val endX = if (i < stroke.points.size - 1) (curr.x + next.x) * 0.5f else next.x
            val endY = if (i < stroke.points.size - 1) (curr.y + next.y) * 0.5f else next.y
            val subSteps = max(1, (hypot(endX - prevX, endY - prevY) / max(2.5f, boldWidth * 0.30f)).toInt().coerceAtMost(16))
            var sx = prevX
            var sy = prevY
            for (s in 1..subSteps) {
                val t = s.toFloat() / subSteps.toFloat()
                val invT = 1f - t
                val tx = invT * invT * prevX + 2f * invT * t * curr.x + t * t * endX
                val ty = invT * invT * prevY + 2f * invT * t * curr.y + t * t * endY
                ribbon.moveTo(sx - nibDx, sy - nibDy)
                ribbon.lineTo(sx + nibDx, sy + nibDy)
                ribbon.lineTo(tx + nibDx, ty + nibDy)
                ribbon.lineTo(tx - nibDx, ty - nibDy)
                ribbon.close()
                sx = tx
                sy = ty
            }
            prevX = endX
            prevY = endY
        }
        drawPath(path = ribbon, color = markerColor)
        // Thin core pass seals any sub-pixel polygon seams cleanly
        drawPath(
            path = buildComposePath(stroke.points),
            color = markerColor,
            style = Stroke(
                width = max(1.4f, boldWidth * 0.42f),
                cap = StrokeCap.Square,
                join = StrokeJoin.Bevel
            )
        )
    }

    /**
     * Draws a StrokeItem onto an Android native Canvas (used for offscreen bitmap layer cache,
     * thumbnails, crisp PNG exports, and multi-page A4 PDF exports).
     */
    fun drawAndroidStroke(
        canvas: AndroidCanvas,
        stroke: StrokeItem,
        isDarkCanvas: Boolean,
        paint: AndroidPaint,
        solidEraserColorArgb: Int? = null
    ) {
        if (stroke.points.isEmpty()) return
        paint.reset()
        paint.isAntiAlias = true
        paint.style = AndroidPaint.Style.STROKE

        when (stroke.tool) {
            ToolType.ERASER -> {
                paint.strokeWidth = stroke.size
                paint.strokeCap = AndroidPaint.Cap.ROUND
                paint.strokeJoin = AndroidPaint.Join.ROUND
                if (solidEraserColorArgb != null) {
                    // Vector PDF pages have no transparent offscreen layer; paint eraser with paper color
                    paint.color = solidEraserColorArgb
                    paint.xfermode = null
                    canvas.drawPath(buildAndroidPath(stroke.points), paint)
                } else {
                    paint.color = android.graphics.Color.TRANSPARENT
                    paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
                    canvas.drawPath(buildAndroidPath(stroke.points), paint)
                    paint.xfermode = null
                }
            }
            ToolType.HIGHLIGHTER -> {
                val raw = stroke.colorArgb.toInt()
                val alpha = (stroke.opacity.coerceIn(0.05f, 1f) * 255f).roundToInt().coerceIn(1, 255)
                paint.color = (raw and 0x00FFFFFF) or (alpha shl 24)
                paint.strokeWidth = stroke.size
                paint.strokeCap = AndroidPaint.Cap.SQUARE
                paint.strokeJoin = AndroidPaint.Join.BEVEL
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    paint.blendMode = if (isDarkCanvas) AndroidBlendMode.PLUS else AndroidBlendMode.MULTIPLY
                } else {
                    paint.xfermode = PorterDuffXfermode(
                        if (isDarkCanvas) PorterDuff.Mode.ADD else PorterDuff.Mode.MULTIPLY
                    )
                }
                canvas.drawPath(buildAndroidPath(stroke.points), paint)
                paint.xfermode = null
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    paint.blendMode = null
                }
            }
            else -> {
                val rawRgb = stroke.colorArgb.toInt() and 0x00FFFFFF
                val clampedOpacity = stroke.opacity.coerceIn(0.05f, 1f)

                when (stroke.penType) {
                    PenType.PEN -> {
                        val alpha = (clampedOpacity * 255f).roundToInt().coerceIn(1, 255)
                        paint.color = rawRgb or (alpha shl 24)
                        paint.strokeCap = AndroidPaint.Cap.ROUND
                        paint.strokeJoin = AndroidPaint.Join.ROUND
                        paint.strokeWidth = max(1f, stroke.size)
                        canvas.drawPath(buildAndroidPath(stroke.points), paint)
                    }

                    PenType.FOUNTAIN_PEN -> {
                        val alpha = (clampedOpacity * 255f).roundToInt().coerceIn(1, 255)
                        paint.color = rawRgb or (alpha shl 24)
                        if (stroke.points.size == 1) {
                            val p0 = stroke.points[0]
                            val r = max(0.8f, stroke.size * (0.35f + p0.pressure.coerceIn(0.1f, 1.4f) * 0.25f))
                            paint.style = AndroidPaint.Style.FILL
                            canvas.drawCircle(p0.x, p0.y, r, paint)
                        } else {
                            paint.style = AndroidPaint.Style.STROKE
                            paint.strokeCap = AndroidPaint.Cap.ROUND
                            paint.strokeJoin = AndroidPaint.Join.ROUND
                            val segCount = stroke.points.size - 1
                            var prevMidX = stroke.points[0].x
                            var prevMidY = stroke.points[0].y
                            var smoothedW = computeFountainSegmentWidth(
                                stroke.size,
                                stroke.points[0],
                                stroke.points[1],
                                0,
                                segCount
                            )
                            val seg = AndroidPath()
                            for (i in 1 until stroke.points.size) {
                                val curr = stroke.points[i - 1]
                                val next = stroke.points[i]
                                val midX = if (i < stroke.points.size - 1) (curr.x + next.x) * 0.5f else next.x
                                val midY = if (i < stroke.points.size - 1) (curr.y + next.y) * 0.5f else next.y
                                val targetW = computeFountainSegmentWidth(
                                    stroke.size,
                                    curr,
                                    next,
                                    i - 1,
                                    segCount
                                )
                                smoothedW = smoothedW * 0.42f + targetW * 0.58f
                                seg.reset()
                                seg.moveTo(prevMidX, prevMidY)
                                seg.quadTo(curr.x, curr.y, midX, midY)
                                paint.strokeWidth = smoothedW
                                canvas.drawPath(seg, paint)
                                prevMidX = midX
                                prevMidY = midY
                            }
                        }
                    }

                    PenType.BRUSH -> {
                        val hasPressureVariance = stroke.points.size > 2 &&
                            (stroke.points.maxOf { it.pressure } - stroke.points.minOf { it.pressure }) > 0.05f
                        val haloAlpha = (clampedOpacity * 0.20f * 255f).roundToInt().coerceIn(4, 115)
                        val coreAlpha = (clampedOpacity * 0.94f * 255f).roundToInt().coerceIn(12, 255)

                        if (stroke.points.size == 1) {
                            val p0 = stroke.points[0]
                            val r = max(1f, stroke.size * (0.28f + p0.pressure.coerceIn(0.1f, 1.4f) * 0.55f))
                            paint.style = AndroidPaint.Style.FILL
                            paint.color = rawRgb or (haloAlpha shl 24)
                            canvas.drawCircle(p0.x, p0.y, r * 1.22f, paint)
                            paint.color = rawRgb or (coreAlpha shl 24)
                            canvas.drawCircle(p0.x, p0.y, r, paint)
                        } else {
                            paint.style = AndroidPaint.Style.STROKE
                            paint.strokeCap = AndroidPaint.Cap.ROUND
                            paint.strokeJoin = AndroidPaint.Join.ROUND
                            val segCount = stroke.points.size - 1
                            var prevMidX = stroke.points[0].x
                            var prevMidY = stroke.points[0].y
                            var smoothedW = computeBrushSegmentWidth(
                                stroke.size,
                                stroke.points[0],
                                stroke.points[1],
                                0,
                                segCount,
                                hasPressureVariance
                            )
                            val seg = AndroidPath()
                            for (i in 1 until stroke.points.size) {
                                val curr = stroke.points[i - 1]
                                val next = stroke.points[i]
                                val midX = if (i < stroke.points.size - 1) (curr.x + next.x) * 0.5f else next.x
                                val midY = if (i < stroke.points.size - 1) (curr.y + next.y) * 0.5f else next.y
                                val targetW = computeBrushSegmentWidth(
                                    stroke.size,
                                    curr,
                                    next,
                                    i - 1,
                                    segCount,
                                    hasPressureVariance
                                )
                                smoothedW = smoothedW * 0.38f + targetW * 0.62f
                                seg.reset()
                                seg.moveTo(prevMidX, prevMidY)
                                seg.quadTo(curr.x, curr.y, midX, midY)

                                paint.color = rawRgb or (haloAlpha shl 24)
                                paint.strokeWidth = smoothedW * 1.24f
                                canvas.drawPath(seg, paint)

                                paint.color = rawRgb or (coreAlpha shl 24)
                                paint.strokeWidth = smoothedW
                                canvas.drawPath(seg, paint)

                                prevMidX = midX
                                prevMidY = midY
                            }
                        }
                    }

                    PenType.PENCIL -> {
                        drawAndroidPencilStroke(canvas, stroke, rawRgb, clampedOpacity, paint)
                    }

                    PenType.MARKER -> {
                        drawAndroidMarkerStroke(canvas, stroke, rawRgb, clampedOpacity, paint)
                    }
                }
            }
        }
    }

    private fun drawAndroidPencilStroke(
        canvas: AndroidCanvas,
        stroke: StrokeItem,
        rawRgb: Int,
        clampedOpacity: Float,
        paint: AndroidPaint
    ) {
        val cellSize = max(1.8f, stroke.size * 0.34f)
        if (stroke.points.size == 1) {
            val p0 = stroke.points[0]
            val pNorm = p0.pressure.coerceIn(0.05f, 1.35f)
            val darkness = (0.18f + 0.82f * pNorm.pow(1.22f)).coerceIn(0.14f, 1f)
            val alpha = (clampedOpacity * darkness * 0.68f * 255f).roundToInt().coerceIn(8, 255)
            paint.style = AndroidPaint.Style.FILL
            paint.color = rawRgb or (alpha shl 24)
            canvas.drawCircle(p0.x, p0.y, max(0.8f, stroke.size * 0.46f), paint)
            return
        }

        val seg = AndroidPath()
        var prevMidX = stroke.points[0].x
        var prevMidY = stroke.points[0].y
        for (i in 1 until stroke.points.size) {
            val curr = stroke.points[i - 1]
            val next = stroke.points[i]
            val midX = if (i < stroke.points.size - 1) (curr.x + next.x) * 0.5f else next.x
            val midY = if (i < stroke.points.size - 1) (curr.y + next.y) * 0.5f else next.y
            val pNorm = ((curr.pressure + next.pressure) * 0.5f).coerceIn(0.05f, 1.35f)
            val darkness = (0.18f + 0.82f * pNorm.pow(1.25f)).coerceIn(0.14f, 1f)
            val segWidth = max(1.1f, stroke.size * (0.80f + 0.28f * pNorm))

            seg.reset()
            seg.moveTo(prevMidX, prevMidY)
            seg.quadTo(curr.x, curr.y, midX, midY)

            val baseAlpha = (clampedOpacity * darkness * 0.36f * 255f).roundToInt().coerceIn(6, 235)
            paint.style = AndroidPaint.Style.STROKE
            paint.strokeCap = AndroidPaint.Cap.ROUND
            paint.strokeJoin = AndroidPaint.Join.ROUND
            paint.strokeWidth = segWidth
            paint.color = rawRgb or (baseAlpha shl 24)
            canvas.drawPath(seg, paint)

            val dx = midX - prevMidX
            val dy = midY - prevMidY
            val segLen = hypot(dx, dy)
            val step = max(1.6f, stroke.size * 0.36f)
            val steps = max(1, (segLen / step).toInt().coerceAtMost(48))
            val nx = if (segLen > 0.01f) -dy / segLen else 0f
            val ny = if (segLen > 0.01f) dx / segLen else 1f
            val strands = if (segWidth >= 6f) 3 else 2

            paint.style = AndroidPaint.Style.FILL
            for (sIdx in 0..steps) {
                val t = sIdx.toFloat() / steps.toFloat()
                val invT = 1f - t
                val bx = invT * invT * prevMidX + 2f * invT * t * curr.x + t * t * midX
                val by = invT * invT * prevMidY + 2f * invT * t * curr.y + t * t * midY
                val gx = floor(bx / cellSize).toInt()
                val gy = floor(by / cellSize).toInt()

                for (strand in 0 until strands) {
                    val hPresence = graphiteHash01(gx, gy, strand * 31 + 7)
                    val threshold = (0.56f - 0.38f * pNorm).coerceIn(0.12f, 0.62f)
                    if (hPresence >= threshold) {
                        val spread = (graphiteHash01(gx, gy, strand * 17 + 3) - 0.5f) * segWidth * 0.82f
                        val jitterAlong = (graphiteHash01(gx, gy, strand * 13 + 11) - 0.5f) * step * 0.6f
                        val px = bx + nx * spread + (if (segLen > 0.01f) (dx / segLen) * jitterAlong else 0f)
                        val py = by + ny * spread + (if (segLen > 0.01f) (dy / segLen) * jitterAlong else 0f)
                        val fleckRadius = max(0.55f, segWidth * (0.14f + 0.16f * graphiteHash01(gx, gy, strand + 29)))
                        val fleckAlpha = (clampedOpacity * darkness * (0.45f + 0.52f * hPresence) * 255f)
                            .roundToInt()
                            .coerceIn(10, 255)
                        paint.color = rawRgb or (fleckAlpha shl 24)
                        canvas.drawCircle(px, py, fleckRadius, paint)
                    }
                }
            }
            prevMidX = midX
            prevMidY = midY
        }
    }

    private fun drawAndroidMarkerStroke(
        canvas: AndroidCanvas,
        stroke: StrokeItem,
        rawRgb: Int,
        clampedOpacity: Float,
        paint: AndroidPaint
    ) {
        val markerAlpha = ((0.55f + clampedOpacity * 0.45f).coerceIn(0.55f, 1f) * 255f)
            .roundToInt()
            .coerceIn(140, 255)
        val colorInt = rawRgb or (markerAlpha shl 24)
        val boldWidth = max(2.4f, stroke.size * 1.35f)
        val halfNib = boldWidth * 0.5f
        val nibDx = halfNib * 0.848f
        val nibDy = -halfNib * 0.530f

        if (stroke.points.size == 1) {
            val p = stroke.points[0]
            val cap = AndroidPath().apply {
                moveTo(p.x - nibDx - nibDy * 0.32f, p.y - nibDy + nibDx * 0.32f)
                lineTo(p.x + nibDx - nibDy * 0.32f, p.y + nibDy + nibDx * 0.32f)
                lineTo(p.x + nibDx + nibDy * 0.32f, p.y + nibDy - nibDx * 0.32f)
                lineTo(p.x - nibDx + nibDy * 0.32f, p.y - nibDy - nibDx * 0.32f)
                close()
            }
            paint.style = AndroidPaint.Style.FILL
            paint.color = colorInt
            canvas.drawPath(cap, paint)
            return
        }

        val ribbon = AndroidPath()
        var prevX = stroke.points[0].x
        var prevY = stroke.points[0].y
        for (i in 1 until stroke.points.size) {
            val curr = stroke.points[i - 1]
            val next = stroke.points[i]
            val endX = if (i < stroke.points.size - 1) (curr.x + next.x) * 0.5f else next.x
            val endY = if (i < stroke.points.size - 1) (curr.y + next.y) * 0.5f else next.y
            val subSteps = max(1, (hypot(endX - prevX, endY - prevY) / max(2.5f, boldWidth * 0.30f)).toInt().coerceAtMost(16))
            var sx = prevX
            var sy = prevY
            for (s in 1..subSteps) {
                val t = s.toFloat() / subSteps.toFloat()
                val invT = 1f - t
                val tx = invT * invT * prevX + 2f * invT * t * curr.x + t * t * endX
                val ty = invT * invT * prevY + 2f * invT * t * curr.y + t * t * endY
                ribbon.moveTo(sx - nibDx, sy - nibDy)
                ribbon.lineTo(sx + nibDx, sy + nibDy)
                ribbon.lineTo(tx + nibDx, ty + nibDy)
                ribbon.lineTo(tx - nibDx, ty - nibDy)
                ribbon.close()
                sx = tx
                sy = ty
            }
            prevX = endX
            prevY = endY
        }

        paint.style = AndroidPaint.Style.FILL
        paint.color = colorInt
        canvas.drawPath(ribbon, paint)

        paint.style = AndroidPaint.Style.STROKE
        paint.strokeCap = AndroidPaint.Cap.SQUARE
        paint.strokeJoin = AndroidPaint.Join.BEVEL
        paint.strokeWidth = max(1.4f, boldWidth * 0.42f)
        paint.color = colorInt
        canvas.drawPath(buildAndroidPath(stroke.points), paint)
    }

    /**
     * Draws a geometric [ShapeItem] (fill + crisp stroke) on a Compose [DrawScope].
     */
    fun DrawScope.drawComposeShape(shape: ShapeItem, offsetShift: Offset = Offset.Zero) {
        val left = shape.x + offsetShift.x
        val top = shape.y + offsetShift.y
        val w = max(8f, shape.width)
        val h = max(8f, shape.height)
        val baseColor = Color(shape.strokeColorArgb.toInt())
        val fillAlpha = shape.fillAlpha.coerceIn(0f, 0.90f)
        val strokeStyle = Stroke(
            width = max(1.2f, shape.strokeWidth),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )

        when (shape.kind) {
            ShapeKind.RECTANGLE -> {
                val cr = CornerRadius(4f, 4f)
                if (fillAlpha > 0.005f) {
                    drawRoundRect(
                        color = baseColor.copy(alpha = fillAlpha),
                        topLeft = Offset(left, top),
                        size = Size(w, h),
                        cornerRadius = cr
                    )
                }
                drawRoundRect(
                    color = baseColor,
                    topLeft = Offset(left, top),
                    size = Size(w, h),
                    cornerRadius = cr,
                    style = strokeStyle
                )
            }
            ShapeKind.ROUNDED_RECT -> {
                val r = min(w, h) * 0.22f
                val cr = CornerRadius(r, r)
                if (fillAlpha > 0.005f) {
                    drawRoundRect(
                        color = baseColor.copy(alpha = fillAlpha),
                        topLeft = Offset(left, top),
                        size = Size(w, h),
                        cornerRadius = cr
                    )
                }
                drawRoundRect(
                    color = baseColor,
                    topLeft = Offset(left, top),
                    size = Size(w, h),
                    cornerRadius = cr,
                    style = strokeStyle
                )
            }
            ShapeKind.CIRCLE -> {
                if (fillAlpha > 0.005f) {
                    drawOval(
                        color = baseColor.copy(alpha = fillAlpha),
                        topLeft = Offset(left, top),
                        size = Size(w, h)
                    )
                }
                drawOval(
                    color = baseColor,
                    topLeft = Offset(left, top),
                    size = Size(w, h),
                    style = strokeStyle
                )
            }
            ShapeKind.DIAMOND -> {
                val path = Path().apply {
                    moveTo(left + w * 0.5f, top)
                    lineTo(left + w, top + h * 0.5f)
                    lineTo(left + w * 0.5f, top + h)
                    lineTo(left, top + h * 0.5f)
                    close()
                }
                if (fillAlpha > 0.005f) {
                    drawPath(path = path, color = baseColor.copy(alpha = fillAlpha))
                }
                drawPath(path = path, color = baseColor, style = strokeStyle)
            }
            ShapeKind.TRIANGLE -> {
                val path = Path().apply {
                    moveTo(left + w * 0.5f, top)
                    lineTo(left + w, top + h)
                    lineTo(left, top + h)
                    close()
                }
                if (fillAlpha > 0.005f) {
                    drawPath(path = path, color = baseColor.copy(alpha = fillAlpha))
                }
                drawPath(path = path, color = baseColor, style = strokeStyle)
            }
        }
    }

    /**
     * Draws a geometric [ShapeItem] + its centered wrapped text onto an Android native Canvas
     * for thumbnails and PNG exports.
     */
    internal fun drawAndroidShapeWithText(
        canvas: AndroidCanvas,
        shape: ShapeItem,
        shapePaint: AndroidPaint,
        textPaint: AndroidPaint
    ) {
        val left = shape.x
        val top = shape.y
        val w = max(8f, shape.width)
        val h = max(8f, shape.height)
        val rectF = android.graphics.RectF(left, top, left + w, top + h)
        val rawRgb = shape.strokeColorArgb.toInt() and 0x00FFFFFF
        val fillAlphaInt = (shape.fillAlpha.coerceIn(0f, 0.90f) * 255f).roundToInt().coerceIn(0, 230)
        val fillColor = rawRgb or (fillAlphaInt shl 24)
        val strokeColor = rawRgb or (0xFF shl 24)

        val path: AndroidPath? = when (shape.kind) {
            ShapeKind.DIAMOND -> AndroidPath().apply {
                moveTo(left + w * 0.5f, top)
                lineTo(left + w, top + h * 0.5f)
                lineTo(left + w * 0.5f, top + h)
                lineTo(left, top + h * 0.5f)
                close()
            }
            ShapeKind.TRIANGLE -> AndroidPath().apply {
                moveTo(left + w * 0.5f, top)
                lineTo(left + w, top + h)
                lineTo(left, top + h)
                close()
            }
            else -> null
        }

        if (fillAlphaInt > 2) {
            shapePaint.reset()
            shapePaint.isAntiAlias = true
            shapePaint.style = AndroidPaint.Style.FILL
            shapePaint.color = fillColor
            when (shape.kind) {
                ShapeKind.RECTANGLE -> canvas.drawRoundRect(rectF, 4f, 4f, shapePaint)
                ShapeKind.ROUNDED_RECT -> {
                    val r = min(w, h) * 0.22f
                    canvas.drawRoundRect(rectF, r, r, shapePaint)
                }
                ShapeKind.CIRCLE -> canvas.drawOval(rectF, shapePaint)
                ShapeKind.DIAMOND, ShapeKind.TRIANGLE -> if (path != null) canvas.drawPath(path, shapePaint)
            }
        }

        shapePaint.reset()
        shapePaint.isAntiAlias = true
        shapePaint.style = AndroidPaint.Style.STROKE
        shapePaint.strokeWidth = max(1.2f, shape.strokeWidth)
        shapePaint.strokeCap = AndroidPaint.Cap.ROUND
        shapePaint.strokeJoin = AndroidPaint.Join.ROUND
        shapePaint.color = strokeColor
        when (shape.kind) {
            ShapeKind.RECTANGLE -> canvas.drawRoundRect(rectF, 4f, 4f, shapePaint)
            ShapeKind.ROUNDED_RECT -> {
                val r = min(w, h) * 0.22f
                canvas.drawRoundRect(rectF, r, r, shapePaint)
            }
            ShapeKind.CIRCLE -> canvas.drawOval(rectF, shapePaint)
            ShapeKind.DIAMOND, ShapeKind.TRIANGLE -> if (path != null) canvas.drawPath(path, shapePaint)
        }

        if (shape.text.isNotBlank()) {
            textPaint.color = shape.textColorArgb.toInt()
            textPaint.textSize = shape.fontSize.coerceIn(10f, 64f)
            textPaint.textAlign = AndroidPaint.Align.CENTER
            val maxTextW = max(32f, w * 0.78f)
            val wrappedLines = wrapAndroidTextLines(shape.text, textPaint, maxTextW)
            val lineHeight = textPaint.textSize * 1.30f
            val totalBlockH = wrappedLines.size * lineHeight
            val centerYOffset = if (shape.kind == ShapeKind.TRIANGLE) h * 0.62f else h * 0.50f
            var baselineY = top + centerYOffset - totalBlockH * 0.5f + textPaint.textSize * 0.85f
            val centerX = left + w * 0.5f
            for (line in wrappedLines) {
                canvas.drawText(line, centerX, baselineY, textPaint)
                baselineY += lineHeight
            }
            textPaint.textAlign = AndroidPaint.Align.LEFT
        }
    }

    private fun wrapAndroidTextLines(
        text: String,
        paint: AndroidPaint,
        maxWidth: Float
    ): List<String> {
        val out = ArrayList<String>()
        for (paragraph in text.split('\n')) {
            if (paragraph.isEmpty()) {
                out.add("")
                continue
            }
            val words = paragraph.split(' ')
            val current = StringBuilder()
            for (word in words) {
                val candidate = if (current.isEmpty()) word else "$current $word"
                if (paint.measureText(candidate) <= maxWidth || current.isEmpty()) {
                    current.clear()
                    current.append(candidate)
                } else {
                    out.add(current.toString())
                    current.clear()
                    current.append(word)
                }
            }
            if (current.isNotEmpty()) {
                out.add(current.toString())
            }
        }
        return out
    }

    /**
     * Checks if a line eraser circle at (cx, cy) with radius hits a stroke.
     */
    fun hitTestStroke(stroke: StrokeItem, cx: Float, cy: Float, eraserRadius: Float): Boolean {
        if (stroke.tool == ToolType.ERASER || stroke.points.isEmpty()) return false
        val strokeHalfWidth = when {
            stroke.tool != ToolType.PEN -> stroke.size * 0.5f
            stroke.penType == PenType.BRUSH -> stroke.size * 0.80f
            stroke.penType == PenType.MARKER -> stroke.size * 0.70f
            else -> stroke.size * 0.5f
        }
        val threshold = eraserRadius + strokeHalfWidth
        if (!stroke.bounds().inflate(eraserRadius).contains(Offset(cx, cy))) return false

        if (stroke.points.size == 1) {
            return hypot(stroke.points[0].x - cx, stroke.points[0].y - cy) <= threshold
        }
        for (i in 0 until stroke.points.size - 1) {
            val a = stroke.points[i]
            val b = stroke.points[i + 1]
            if (distancePointToSegment(cx, cy, a.x, a.y, b.x, b.y) <= threshold) {
                return true
            }
        }
        return false
    }

    private fun distancePointToSegment(
        px: Float, py: Float,
        x1: Float, y1: Float,
        x2: Float, y2: Float
    ): Float {
        val dx = x2 - x1
        val dy = y2 - y1
        if (dx == 0f && dy == 0f) return hypot(px - x1, py - y1)
        val t = (((px - x1) * dx + (py - y1) * dy) / (dx * dx + dy * dy)).coerceIn(0f, 1f)
        val projX = x1 + t * dx
        val projY = y1 + t * dy
        return hypot(px - projX, py - projY)
    }

    /**
     * Renders an entire SlateDocument (images, strokes with offscreen alpha/clear layer, and texts)
     * into a cropped Bitmap for thumbnail generation or PNG Share export.
     */
    fun renderDocumentToBitmap(
        document: SlateDocument,
        imageLookup: (String) -> Bitmap?,
        maxDimensionPx: Int,
        paddingWorld: Float,
        solidBackgroundColorArgb: Int?, // null = transparent PNG
        isDarkCanvas: Boolean,
        customTypeface: Typeface? = null,
        fixedWorldBounds: Rect? = null
    ): Bitmap {
        val padded = fixedWorldBounds ?: run {
            val rawBounds = document.contentBounds() ?: Rect(0f, 0f, 800f, 600f)
            Rect(
                rawBounds.left - paddingWorld,
                rawBounds.top - paddingWorld,
                rawBounds.right + paddingWorld,
                rawBounds.bottom + paddingWorld
            )
        }
        val worldW = max(120f, padded.width)
        val worldH = max(120f, padded.height)

        val scale = min(
            maxDimensionPx.toFloat() / max(worldW, worldH),
            2.5f
        ).coerceAtLeast(0.15f)

        val outW = max(64, (worldW * scale).roundToInt())
        val outH = max(64, (worldH * scale).roundToInt())

        val bitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = AndroidCanvas(bitmap)

        if (solidBackgroundColorArgb != null) {
            canvas.drawColor(solidBackgroundColorArgb)
        }

        canvas.save()
        canvas.scale(scale, scale)
        canvas.translate(-padded.left, -padded.top)

        // 0. Page Template (rendered on solid-background PNG exports & thumbnails; omitted on transparent PNGs)
        if (solidBackgroundColorArgb != null) {
            PageTemplateRenderer.drawAndroidPageTemplate(
                canvas = canvas,
                template = document.pageTemplate,
                worldBounds = padded,
                isDarkCanvas = isDarkCanvas
            )
        }

        val imgPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.FILTER_BITMAP_FLAG)

        // 1. Placed Images
        for (img in document.images) {
            val bmp = imageLookup(img.fileName) ?: continue
            canvas.save()
            val cx = img.x + img.width / 2f
            val cy = img.y + img.height / 2f
            canvas.translate(cx, cy)
            canvas.rotate(img.rotation)
            canvas.scale(img.scale, img.scale)
            val dst = android.graphics.RectF(
                -img.width / 2f,
                -img.height / 2f,
                img.width / 2f,
                img.height / 2f
            )
            canvas.drawBitmap(bmp, null, dst, imgPaint)
            canvas.restore()
        }

        // 1b. Geometric Shapes + Embedded Shape Text Fields
        val shapePaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG)
        val textPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            if (customTypeface != null) typeface = customTypeface
        }
        for (shape in document.shapes) {
            drawAndroidShapeWithText(canvas, shape, shapePaint, textPaint)
        }

        // 2. Strokes on an isolated saveLayer so Area Eraser (CLEAR) only erases strokes, not background or images!
        val layerCount = canvas.saveLayer(
            padded.left - 100f,
            padded.top - 100f,
            padded.right + 100f,
            padded.bottom + 100f,
            null
        )
        val strokePaint = AndroidPaint()
        for (stroke in document.strokes) {
            drawAndroidStroke(canvas, stroke, isDarkCanvas, strokePaint)
        }
        canvas.restoreToCount(layerCount)

        // 3. Text boxes
        textPaint.textAlign = AndroidPaint.Align.LEFT
        for (txt in document.texts) {
            if (txt.text.isBlank()) continue
            textPaint.color = txt.colorArgb.toInt()
            textPaint.textSize = txt.fontSize * txt.scale
            val lineHeight = textPaint.textSize * 1.32f
            val lines = txt.text.split('\n')
            var currY = txt.y + textPaint.textSize + 4f
            for (line in lines) {
                canvas.drawText(line, txt.x + 8f, currY, textPaint)
                currY += lineHeight
            }
        }

        canvas.restore()
        return bitmap
    }
}

/**
 * Viewport-aware bitmap cache for completed strokes on large boards.
 * Keeps zooming sharp and panning at 60-120fps even with hundreds of strokes.
 */
class StrokeBitmapCache {
    var bitmap: Bitmap? = null
        private set
    var cachedStrokeCount: Int = 0
        private set
    var cachedLastStrokeId: String? = null
        private set
    var cachedScale: Float = 0f
        private set
    var cachedOffsetX: Float = 0f
        private set
    var cachedOffsetY: Float = 0f
        private set
    var cachedWidth: Int = 0
        private set
    var cachedHeight: Int = 0
        private set
    var cachedIsDark: Boolean = false
        private set

    private var cachedStrokesDigest: Int = 0
    private val paint = AndroidPaint()

    private fun computeStrokesDigest(strokes: List<StrokeItem>): Int {
        var h = strokes.size
        for (s in strokes) {
            h = 31 * h + s.id.hashCode()
            h = 31 * h + s.tool.ordinal
            h = 31 * h + s.penType.ordinal
            h = 31 * h + s.colorArgb.hashCode()
            h = 31 * h + s.size.toRawBits()
            h = 31 * h + s.opacity.toRawBits()
            h = 31 * h + s.points.size
            val first = s.points.firstOrNull()
            val last = s.points.lastOrNull()
            if (first != null) {
                h = 31 * h + first.x.toRawBits()
                h = 31 * h + first.y.toRawBits()
            }
            if (last != null) {
                h = 31 * h + last.x.toRawBits()
                h = 31 * h + last.y.toRawBits()
            }
        }
        return h
    }

    fun getOrRender(
        strokes: List<StrokeItem>,
        viewportWidth: Int,
        viewportHeight: Int,
        scale: Float,
        offsetX: Float,
        offsetY: Float,
        isDarkCanvas: Boolean
    ): Bitmap? {
        if (viewportWidth <= 0 || viewportHeight <= 0 || strokes.isEmpty()) {
            return null
        }

        val lastId = strokes.lastOrNull()?.id
        val prefixDigest = if (strokes.size > 1) computeStrokesDigest(strokes.subList(0, strokes.size - 1)) else 0
        val fullDigest = computeStrokesDigest(strokes)
        val canAppendIncrementally = bitmap != null &&
            cachedWidth == viewportWidth &&
            cachedHeight == viewportHeight &&
            cachedScale == scale &&
            cachedOffsetX == offsetX &&
            cachedOffsetY == offsetY &&
            cachedIsDark == isDarkCanvas &&
            strokes.size == cachedStrokeCount + 1 &&
            cachedStrokesDigest == prefixDigest

        if (bitmap != null &&
            cachedWidth == viewportWidth &&
            cachedHeight == viewportHeight &&
            cachedScale == scale &&
            cachedOffsetX == offsetX &&
            cachedOffsetY == offsetY &&
            cachedIsDark == isDarkCanvas &&
            cachedStrokeCount == strokes.size &&
            cachedLastStrokeId == lastId &&
            cachedStrokesDigest == fullDigest
        ) {
            return bitmap
        }

        val targetBitmap = if (bitmap != null && cachedWidth == viewportWidth && cachedHeight == viewportHeight) {
            bitmap!!
        } else {
            bitmap?.recycle()
            Bitmap.createBitmap(viewportWidth, viewportHeight, Bitmap.Config.ARGB_8888).also {
                bitmap = it
            }
        }

        val canvas = AndroidCanvas(targetBitmap)
        if (canAppendIncrementally) {
            canvas.save()
            canvas.translate(offsetX, offsetY)
            canvas.scale(scale, scale)
            StrokeRenderer.drawAndroidStroke(canvas, strokes.last(), isDarkCanvas, paint)
            canvas.restore()
        } else {
            targetBitmap.eraseColor(android.graphics.Color.TRANSPARENT)
            canvas.save()
            canvas.translate(offsetX, offsetY)
            canvas.scale(scale, scale)
            for (s in strokes) {
                StrokeRenderer.drawAndroidStroke(canvas, s, isDarkCanvas, paint)
            }
            canvas.restore()
        }

        cachedStrokeCount = strokes.size
        cachedLastStrokeId = lastId
        cachedStrokesDigest = fullDigest
        cachedScale = scale
        cachedOffsetX = offsetX
        cachedOffsetY = offsetY
        cachedWidth = viewportWidth
        cachedHeight = viewportHeight
        cachedIsDark = isDarkCanvas
        return targetBitmap
    }
}
