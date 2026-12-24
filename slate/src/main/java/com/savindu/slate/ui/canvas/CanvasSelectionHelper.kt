package com.savindu.slate.ui.canvas

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.savindu.slate.model.PlacedImageItem
import com.savindu.slate.model.SelectionMode
import com.savindu.slate.model.ShapeItem
import com.savindu.slate.model.StrokeItem
import com.savindu.slate.model.StrokePoint
import com.savindu.slate.model.TextBoxItem
import com.savindu.slate.model.TextWorldLayout
import com.savindu.slate.model.ToolType
import java.util.UUID
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Pure geometry and canvas-item splitting/hit-testing helpers for the Select tool
 * supporting both [SelectionMode.FREEFORM] (freeform lasso) and [SelectionMode.RECTANGLE]
 * (rectangular marquee), plus exact rendered [TextWorldLayout] character coordinates.
 */
object CanvasSelectionHelper {

    data class SelectionPartitionResult(
        val updatedStrokes: List<StrokeItem>,
        val selectedStrokeIds: Set<String>,
        val updatedTexts: List<TextBoxItem>,
        val selectedTextIds: Set<String>,
        val selectedImageIds: Set<String>,
        val selectedShapeIds: Set<String> = emptySet(),
        val createdItemIds: Set<String>,
        val replacedItemIds: Set<String>,
        val selectionBoundsWorld: Rect?
    ) {
        val hasSelection: Boolean
            get() = selectedStrokeIds.isNotEmpty() ||
                selectedTextIds.isNotEmpty() ||
                selectedImageIds.isNotEmpty() ||
                selectedShapeIds.isNotEmpty()
    }

    /**
     * Even-odd ray-casting point-in-polygon test with bounding-box fast rejection.
     */
    fun isPointInPolygon(
        pt: Offset,
        polygon: List<Offset>,
        precomputedBounds: Rect? = null
    ): Boolean {
        if (polygon.size < 3) return false
        if (precomputedBounds != null && !precomputedBounds.contains(pt)) return false
        var inside = false
        var j = polygon.size - 1
        for (i in polygon.indices) {
            val pi = polygon[i]
            val pj = polygon[j]
            val intersects = ((pi.y > pt.y) != (pj.y > pt.y)) &&
                (pt.x < (pj.x - pi.x) * (pt.y - pi.y) /
                    ((pj.y - pi.y).let { if (kotlin.math.abs(it) < 1e-6f) 1e-6f else it }) + pi.x)
            if (intersects) inside = !inside
            j = i
        }
        return inside
    }

    fun polygonBounds(polygon: List<Offset>): Rect {
        if (polygon.isEmpty()) return Rect.Zero
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        for (p in polygon) {
            if (p.x < minX) minX = p.x
            if (p.y < minY) minY = p.y
            if (p.x > maxX) maxX = p.x
            if (p.y > maxY) maxY = p.y
        }
        if (!minX.isFinite() || !minY.isFinite() || !maxX.isFinite() || !maxY.isFinite()) {
            return Rect.Zero
        }
        return Rect(minX, minY, maxX, maxY)
    }

    fun resolveTextBoxBounds(
        item: TextBoxItem,
        textLayouts: Map<String, TextWorldLayout>
    ): Rect {
        val measured = textLayouts[item.id]
        if (measured != null &&
            measured.text == item.text &&
            kotlin.math.abs(measured.fontSize - item.fontSize) < 0.05f &&
            kotlin.math.abs(measured.scale - item.scale) < 0.02f
        ) {
            val dx = item.x - measured.x
            val dy = item.y - measured.y
            return measured.boxBoundsWorld.translate(dx, dy)
        }
        return item.approximateBounds()
    }

    /**
     * Evaluates a freeform lasso path or rectangle marquee and partitions strokes, typed text parts,
     * and placed images into selected vs unselected items.
     */
    fun partitionSelectionByLasso(
        rawLassoPoints: List<Offset>,
        strokes: List<StrokeItem>,
        texts: List<TextBoxItem>,
        images: List<PlacedImageItem>,
        shapes: List<ShapeItem> = emptyList(),
        selectionMode: SelectionMode = SelectionMode.FREEFORM,
        textLayouts: Map<String, TextWorldLayout> = emptyMap(),
        nowMs: Long = System.currentTimeMillis()
    ): SelectionPartitionResult {
        val emptyResult = SelectionPartitionResult(
            updatedStrokes = strokes,
            selectedStrokeIds = emptySet(),
            updatedTexts = texts,
            selectedTextIds = emptySet(),
            selectedImageIds = emptySet(),
            selectedShapeIds = emptySet(),
            createdItemIds = emptySet(),
            replacedItemIds = emptySet(),
            selectionBoundsWorld = null
        )
        if (rawLassoPoints.size < 2) return emptyResult

        val isRectMode = selectionMode == SelectionMode.RECTANGLE
        val selectionRect: Rect
        val polygon: List<Offset>

        if (isRectMode) {
            val first = rawLassoPoints.first()
            val last = rawLassoPoints.last()
            selectionRect = Rect(
                left = min(first.x, last.x),
                top = min(first.y, last.y),
                right = max(first.x, last.x),
                bottom = max(first.y, last.y)
            )
            if (selectionRect.width < 3f && selectionRect.height < 3f) {
                return emptyResult
            }
            polygon = listOf(
                Offset(selectionRect.left, selectionRect.top),
                Offset(selectionRect.right, selectionRect.top),
                Offset(selectionRect.right, selectionRect.bottom),
                Offset(selectionRect.left, selectionRect.bottom)
            )
        } else {
            polygon = normalizeFreeformPolygon(rawLassoPoints)
            if (polygon.size < 3) return emptyResult
            selectionRect = polygonBounds(polygon)
            if (selectionRect.width < 3f && selectionRect.height < 3f) {
                return emptyResult
            }
        }

        val testInside: (Offset) -> Boolean = if (isRectMode) {
            { pt -> selectionRect.contains(pt) }
        } else {
            { pt -> isPointInPolygon(pt, polygon, selectionRect) }
        }

        val outStrokes = ArrayList<StrokeItem>(strokes.size + 4)
        val selectedStrokeIds = LinkedHashSet<String>()
        val createdIds = LinkedHashSet<String>()
        val replacedIds = LinkedHashSet<String>()

        // 1. Partition ink strokes (supports partial stroke splitting at selection boundary)
        for (stroke in strokes) {
            if (stroke.tool == ToolType.ERASER || stroke.points.isEmpty()) {
                outStrokes.add(stroke)
                continue
            }
            val sb = stroke.bounds()
            if (!sb.overlaps(selectionRect)) {
                outStrokes.add(stroke)
                continue
            }

            val densePoints = densifyStrokePoints(stroke.points, maxStep = 8f, maxTotalPoints = 480)
            val flags = BooleanArray(densePoints.size) { idx ->
                val pt = densePoints[idx]
                testInside(Offset(pt.x, pt.y))
            }

            val anyInside = flags.any { it }
            val allInside = flags.all { it }

            if (!anyInside) {
                val midpointHit = checkMidpointCrossings(densePoints, testInside)
                if (midpointHit) {
                    outStrokes.add(stroke)
                    selectedStrokeIds.add(stroke.id)
                } else {
                    outStrokes.add(stroke)
                }
            } else if (allInside) {
                outStrokes.add(stroke)
                selectedStrokeIds.add(stroke.id)
            } else {
                // Partial stroke selection: split into contiguous inside/outside sub-strokes
                replacedIds.add(stroke.id)
                var runStart = 0
                while (runStart < densePoints.size) {
                    val runInside = flags[runStart]
                    var runEnd = runStart
                    while (runEnd + 1 < densePoints.size && flags[runEnd + 1] == runInside) {
                        runEnd++
                    }
                    // Include boundary anchor point so split strokes join seamlessly with zero gap
                    val sliceStart = if (runStart > 0) runStart - 1 else runStart
                    val sliceEndExclusive = (runEnd + 1).coerceAtMost(densePoints.size)
                    val subPoints = densePoints.subList(sliceStart, sliceEndExclusive)
                    if (subPoints.isNotEmpty()) {
                        val subId = UUID.randomUUID().toString()
                        val subStroke = stroke.copy(
                            id = subId,
                            points = ArrayList(subPoints),
                            updatedAt = nowMs
                        )
                        outStrokes.add(subStroke)
                        createdIds.add(subId)
                        if (runInside) {
                            selectedStrokeIds.add(subId)
                        }
                    }
                    runStart = runEnd + 1
                }
            }
        }

        // 2. Partition typed TextBoxItems (whole text box OR partial word/substring selection)
        val outTexts = ArrayList<TextBoxItem>(texts.size + 4)
        val selectedTextIds = LinkedHashSet<String>()

        for (textItem in texts) {
            if (textItem.text.isBlank()) {
                outTexts.add(textItem)
                continue
            }
            val tb = resolveTextBoxBounds(textItem, textLayouts)
            if (!tb.overlaps(selectionRect)) {
                outTexts.add(textItem)
                continue
            }

            val measured = textLayouts[textItem.id]?.takeIf {
                it.text == textItem.text &&
                    kotlin.math.abs(it.fontSize - textItem.fontSize) < 0.05f &&
                    kotlin.math.abs(it.scale - textItem.scale) < 0.02f
            }

            val splitResult = splitTextBoxByRegion(
                item = textItem,
                boxBounds = tb,
                measuredLayout = measured,
                testInside = testInside,
                nowMs = nowMs
            )
            when (splitResult) {
                is TextSplitOutcome.NoneSelected -> {
                    outTexts.add(textItem)
                }
                is TextSplitOutcome.WholeSelected -> {
                    outTexts.add(textItem)
                    selectedTextIds.add(textItem.id)
                }
                is TextSplitOutcome.PartialSplit -> {
                    replacedIds.add(textItem.id)
                    for (unselectedPart in splitResult.unselectedBoxes) {
                        outTexts.add(unselectedPart)
                        createdIds.add(unselectedPart.id)
                    }
                    for (selectedPart in splitResult.selectedBoxes) {
                        outTexts.add(selectedPart)
                        createdIds.add(selectedPart.id)
                        selectedTextIds.add(selectedPart.id)
                    }
                }
            }
        }

        // 3. Select PlacedImageItems whose center or >= 2 corners fall inside the selection region
        val selectedImageIds = LinkedHashSet<String>()
        for (img in images) {
            val ib = img.bounds()
            if (!ib.overlaps(selectionRect)) continue
            if (testInside(ib.center) || (isRectMode && selectionRect.overlaps(ib))) {
                selectedImageIds.add(img.id)
            }
        }

        // 4. Select ShapeItems whose center or >= 2 corners/overlap fall inside the selection region
        val selectedShapeIds = LinkedHashSet<String>()
        for (shape in shapes) {
            val sb = shape.bounds()
            if (!sb.overlaps(selectionRect)) continue
            val cornersIn = listOf(sb.topLeft, sb.topRight, sb.bottomLeft, sb.bottomRight)
                .count { testInside(it) }
            if (testInside(sb.center) || cornersIn >= 2 || (isRectMode && selectionRect.overlaps(sb))) {
                selectedShapeIds.add(shape.id)
            }
        }

        val combinedBounds = computeSelectionBounds(
            strokes = outStrokes,
            selectedStrokeIds = selectedStrokeIds,
            texts = outTexts,
            selectedTextIds = selectedTextIds,
            images = images,
            selectedImageIds = selectedImageIds,
            shapes = shapes,
            selectedShapeIds = selectedShapeIds,
            textLayouts = textLayouts
        )

        return SelectionPartitionResult(
            updatedStrokes = outStrokes,
            selectedStrokeIds = selectedStrokeIds,
            updatedTexts = outTexts,
            selectedTextIds = selectedTextIds,
            selectedImageIds = selectedImageIds,
            selectedShapeIds = selectedShapeIds,
            createdItemIds = createdIds,
            replacedItemIds = replacedIds,
            selectionBoundsWorld = combinedBounds
        )
    }

    /**
     * Computes the world-space bounding rectangle around all currently selected strokes, texts, images, and shapes.
     */
    fun computeSelectionBounds(
        strokes: List<StrokeItem>,
        selectedStrokeIds: Set<String>,
        texts: List<TextBoxItem>,
        selectedTextIds: Set<String>,
        images: List<PlacedImageItem>,
        selectedImageIds: Set<String>,
        shapes: List<ShapeItem> = emptyList(),
        selectedShapeIds: Set<String> = emptySet(),
        textLayouts: Map<String, TextWorldLayout> = emptyMap()
    ): Rect? {
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var any = false

        if (selectedStrokeIds.isNotEmpty()) {
            for (s in strokes) {
                if (s.id in selectedStrokeIds && s.points.isNotEmpty()) {
                    val b = s.bounds()
                    minX = min(minX, b.left)
                    minY = min(minY, b.top)
                    maxX = max(maxX, b.right)
                    maxY = max(maxY, b.bottom)
                    any = true
                }
            }
        }
        if (selectedTextIds.isNotEmpty()) {
            for (t in texts) {
                if (t.id in selectedTextIds && t.text.isNotBlank()) {
                    val b = resolveTextBoxBounds(t, textLayouts)
                    minX = min(minX, b.left)
                    minY = min(minY, b.top)
                    maxX = max(maxX, b.right)
                    maxY = max(maxY, b.bottom)
                    any = true
                }
            }
        }
        if (selectedImageIds.isNotEmpty()) {
            for (img in images) {
                if (img.id in selectedImageIds) {
                    val b = img.bounds()
                    minX = min(minX, b.left)
                    minY = min(minY, b.top)
                    maxX = max(maxX, b.right)
                    maxY = max(maxY, b.bottom)
                    any = true
                }
            }
        }
        if (selectedShapeIds.isNotEmpty()) {
            for (sh in shapes) {
                if (sh.id in selectedShapeIds) {
                    val b = sh.bounds()
                    minX = min(minX, b.left)
                    minY = min(minY, b.top)
                    maxX = max(maxX, b.right)
                    maxY = max(maxY, b.bottom)
                    any = true
                }
            }
        }

        if (!any || !minX.isFinite() || !minY.isFinite() || !maxX.isFinite() || !maxY.isFinite()) {
            return null
        }
        return Rect(minX - 6f, minY - 6f, maxX + 6f, maxY + 6f)
    }

    private sealed interface TextSplitOutcome {
        data object NoneSelected : TextSplitOutcome
        data object WholeSelected : TextSplitOutcome
        data class PartialSplit(
            val unselectedBoxes: List<TextBoxItem>,
            val selectedBoxes: List<TextBoxItem>
        ) : TextSplitOutcome
    }

    private data class WordSpan(
        val text: String,
        val x: Float,
        val y: Float,
        val inside: Boolean
    )

    /**
     * Breaks a [TextBoxItem] into line/word/character spans using exact rendered [TextWorldLayout]
     * glyph coordinates when available (falling back to geometric estimates in headless unit tests).
     */
    private fun splitTextBoxByRegion(
        item: TextBoxItem,
        boxBounds: Rect,
        measuredLayout: TextWorldLayout?,
        testInside: (Offset) -> Boolean,
        nowMs: Long
    ): TextSplitOutcome {
        if (measuredLayout != null && measuredLayout.charBoundsWorld.size == item.text.length) {
            return splitMeasuredTextBox(item, boxBounds, measuredLayout, testInside, nowMs)
        }

        val charW = item.fontSize * item.scale * 0.56f
        val lineH = item.fontSize * item.scale * 1.32f
        val padLeft = 10f
        val padTop = 6f

        val lines = item.text.split('\n')
        val lineSpans = ArrayList<List<WordSpan>>(lines.size)
        var anyInside = false
        var anyOutside = false

        val tokenRegex = Regex("\\S+\\s*|\\s+")

        for ((lineIdx, line) in lines.withIndex()) {
            if (line.isBlank()) continue
            val lineY = item.y + lineIdx * lineH
            val spansForLine = ArrayList<WordSpan>()
            val tokens = tokenRegex.findAll(line).toList()

            if (tokens.size == 1 && line.trim().length >= 3) {
                val charInside = BooleanArray(line.length) { cIdx ->
                    val cx = item.x + padLeft + (cIdx + 0.5f) * charW
                    val cy = lineY + padTop + lineH * 0.45f
                    testInside(Offset(cx, cy))
                }
                val cAnyIn = charInside.any { it }
                val cAnyOut = charInside.any { !it }
                if (cAnyIn && cAnyOut) {
                    var start = 0
                    while (start < line.length) {
                        val flag = charInside[start]
                        var end = start
                        while (end + 1 < line.length && charInside[end + 1] == flag) {
                            end++
                        }
                        val sub = line.substring(start, end + 1)
                        if (sub.isNotBlank()) {
                            val spanX = item.x + start * charW
                            spansForLine.add(WordSpan(sub, spanX, lineY, flag))
                            if (flag) anyInside = true else anyOutside = true
                        }
                        start = end + 1
                    }
                    if (spansForLine.isNotEmpty()) {
                        lineSpans.add(spansForLine)
                    }
                    continue
                }
            }

            for (match in tokens) {
                val rawToken = match.value
                if (rawToken.isBlank()) continue
                val startCol = match.range.first
                val visibleLen = rawToken.trimEnd().length.coerceAtLeast(1)
                val tokenX = item.x + startCol * charW
                val cx = item.x + padLeft + (startCol + visibleLen * 0.5f) * charW
                val cy = lineY + padTop + lineH * 0.45f
                val inside = testInside(Offset(cx, cy))
                if (inside) anyInside = true else anyOutside = true
                spansForLine.add(WordSpan(rawToken, tokenX, lineY, inside))
            }
            if (spansForLine.isNotEmpty()) {
                lineSpans.add(spansForLine)
            }
        }

        if (!anyInside) {
            return if (testInside(boxBounds.center)) {
                TextSplitOutcome.WholeSelected
            } else {
                TextSplitOutcome.NoneSelected
            }
        }
        if (!anyOutside) {
            return TextSplitOutcome.WholeSelected
        }

        return assembleSplitOutcome(item, lineSpans, nowMs)
    }

    private fun splitMeasuredTextBox(
        item: TextBoxItem,
        boxBounds: Rect,
        measured: TextWorldLayout,
        testInside: (Offset) -> Boolean,
        nowMs: Long
    ): TextSplitOutcome {
        val dx = item.x - measured.x
        val dy = item.y - measured.y
        val padLeftW = measured.padLeftWorld
        val padTopW = measured.padTopWorld

        val text = item.text
        val lines = text.split('\n')
        val lineSpans = ArrayList<List<WordSpan>>(lines.size)
        var anyInside = false
        var anyOutside = false
        val tokenRegex = Regex("\\S+\\s*|\\s+")

        var globalLineOffset = 0
        for (line in lines) {
            val lineLen = line.length
            if (line.isBlank()) {
                globalLineOffset += lineLen + 1
                continue
            }
            val spansForLine = ArrayList<WordSpan>()
            val tokens = tokenRegex.findAll(line).toList()

            if (tokens.size == 1 && line.trim().length >= 3) {
                val charInside = BooleanArray(lineLen) { cIdx ->
                    val rect = measured.charBoundsWorld[globalLineOffset + cIdx].translate(dx, dy)
                    testInside(rect.center)
                }
                if (charInside.any { it } && charInside.any { !it }) {
                    var start = 0
                    while (start < lineLen) {
                        val flag = charInside[start]
                        var end = start
                        while (end + 1 < lineLen && charInside[end + 1] == flag) {
                            end++
                        }
                        val sub = line.substring(start, end + 1)
                        if (sub.isNotBlank()) {
                            val firstCharRect = measured.charBoundsWorld[globalLineOffset + start].translate(dx, dy)
                            val spanX = firstCharRect.left - padLeftW
                            val spanY = firstCharRect.top - padTopW
                            spansForLine.add(WordSpan(sub, spanX, spanY, flag))
                            if (flag) anyInside = true else anyOutside = true
                        }
                        start = end + 1
                    }
                    if (spansForLine.isNotEmpty()) {
                        lineSpans.add(spansForLine)
                    }
                    globalLineOffset += lineLen + 1
                    continue
                }
            }

            for (match in tokens) {
                val rawToken = match.value
                if (rawToken.isBlank()) continue
                val startCol = match.range.first
                val visibleEndCol = (startCol + rawToken.trimEnd().length - 1).coerceAtLeast(startCol)
                val firstRect = measured.charBoundsWorld[globalLineOffset + startCol].translate(dx, dy)
                val lastRect = measured.charBoundsWorld[globalLineOffset + visibleEndCol].translate(dx, dy)
                val tokenCenter = Offset(
                    x = (firstRect.left + lastRect.right) * 0.5f,
                    y = (firstRect.top + firstRect.bottom) * 0.5f
                )
                val inside = testInside(tokenCenter)
                if (inside) anyInside = true else anyOutside = true
                spansForLine.add(
                    WordSpan(
                        text = rawToken,
                        x = firstRect.left - padLeftW,
                        y = firstRect.top - padTopW,
                        inside = inside
                    )
                )
            }
            if (spansForLine.isNotEmpty()) {
                lineSpans.add(spansForLine)
            }
            globalLineOffset += lineLen + 1
        }

        if (!anyInside) {
            return if (testInside(boxBounds.center)) {
                TextSplitOutcome.WholeSelected
            } else {
                TextSplitOutcome.NoneSelected
            }
        }
        if (!anyOutside) {
            return TextSplitOutcome.WholeSelected
        }

        return assembleSplitOutcome(item, lineSpans, nowMs)
    }

    private fun assembleSplitOutcome(
        item: TextBoxItem,
        lineSpans: List<List<WordSpan>>,
        nowMs: Long
    ): TextSplitOutcome {
        val unselectedBoxes = ArrayList<TextBoxItem>()
        val selectedBoxes = ArrayList<TextBoxItem>()

        for (spans in lineSpans) {
            var i = 0
            while (i < spans.size) {
                val flag = spans[i].inside
                val startSpan = spans[i]
                val sb = StringBuilder(startSpan.text)
                var j = i + 1
                while (j < spans.size && spans[j].inside == flag) {
                    sb.append(spans[j].text)
                    j++
                }
                val combinedText = sb.toString().trimEnd()
                if (combinedText.isNotBlank()) {
                    val partBox = item.copy(
                        id = UUID.randomUUID().toString(),
                        text = combinedText,
                        x = startSpan.x,
                        y = startSpan.y,
                        updatedAt = nowMs
                    )
                    if (flag) {
                        selectedBoxes.add(partBox)
                    } else {
                        unselectedBoxes.add(partBox)
                    }
                }
                i = j
            }
        }

        if (selectedBoxes.isEmpty()) return TextSplitOutcome.NoneSelected
        if (unselectedBoxes.isEmpty()) return TextSplitOutcome.WholeSelected
        return TextSplitOutcome.PartialSplit(
            unselectedBoxes = unselectedBoxes,
            selectedBoxes = selectedBoxes
        )
    }

    private fun normalizeFreeformPolygon(raw: List<Offset>): List<Offset> {
        if (raw.size < 2) return emptyList()
        if (raw.size == 2) {
            val a = raw[0]
            val b = raw[1]
            return listOf(
                Offset(min(a.x, b.x), min(a.y, b.y)),
                Offset(max(a.x, b.x), min(a.y, b.y)),
                Offset(max(a.x, b.x), max(a.y, b.y)),
                Offset(min(a.x, b.x), max(a.y, b.y))
            )
        }
        // Downsample long freeform paths to <= 96 vertices for sub-millisecond ray-casting
        if (raw.size <= 96) return raw
        val step = raw.size.toFloat() / 96f
        val simplified = ArrayList<Offset>(97)
        for (i in 0 until 96) {
            simplified.add(raw[(i * step).toInt().coerceIn(0, raw.lastIndex)])
        }
        simplified.add(raw.last())
        return simplified
    }

    private fun densifyStrokePoints(
        points: List<StrokePoint>,
        maxStep: Float,
        maxTotalPoints: Int
    ): List<StrokePoint> {
        if (points.size <= 1 || points.size >= maxTotalPoints) return points
        val out = ArrayList<StrokePoint>(min(maxTotalPoints + 16, points.size * 2))
        out.add(points[0])
        for (i in 1 until points.size) {
            val a = points[i - 1]
            val b = points[i]
            val dist = hypot(b.x - a.x, b.y - a.y)
            if (dist > maxStep && out.size < maxTotalPoints) {
                val remainingBudget = (maxTotalPoints - out.size).coerceAtLeast(1)
                val steps = (dist / maxStep).toInt().coerceIn(1, min(24, remainingBudget))
                for (s in 1..steps) {
                    val t = s.toFloat() / (steps + 1).toFloat()
                    out.add(
                        StrokePoint(
                            x = a.x + (b.x - a.x) * t,
                            y = a.y + (b.y - a.y) * t,
                            pressure = a.pressure + (b.pressure - a.pressure) * t,
                            speed = a.speed + (b.speed - a.speed) * t
                        )
                    )
                }
            }
            out.add(b)
        }
        return out
    }

    private fun checkMidpointCrossings(
        points: List<StrokePoint>,
        testInside: (Offset) -> Boolean
    ): Boolean {
        for (i in 0 until points.size - 1) {
            val mid = Offset(
                (points[i].x + points[i + 1].x) * 0.5f,
                (points[i].y + points[i + 1].y) * 0.5f
            )
            if (testInside(mid)) return true
        }
        return false
    }
}
