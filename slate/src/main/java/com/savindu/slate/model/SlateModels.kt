package com.savindu.slate.model

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Rect
import kotlin.math.max
import kotlin.math.min

enum class ToolType {
    PEN, ERASER, HIGHLIGHTER, TEXT, SHAPE, SELECT
}

enum class PenType {
    PEN,
    FOUNTAIN_PEN,
    BRUSH,
    PENCIL,
    MARKER
}

enum class ShapeKind {
    RECTANGLE,
    ROUNDED_RECT,
    CIRCLE,
    DIAMOND,
    TRIANGLE
}

enum class EraserMode {
    AREA, LINE
}

enum class SelectionMode {
    FREEFORM, RECTANGLE
}

enum class PageTemplate {
    BLANK,
    RULED,
    SQUARE_GRID,
    DOT_GRID,
    CORNELL,
    TWO_COLUMN,
    CHECKLIST
}

enum class SlateMode {
    CANVAS,
    NOTE
}

enum class SyncStatus {
    SIGNED_OUT,
    SYNCED,
    SYNCING,
    OFFLINE,
    ERROR
}

@Immutable
data class DriveSyncUiState(
    val signedInEmail: String? = null,
    val displayName: String? = null,
    val status: SyncStatus = SyncStatus.SIGNED_OUT,
    val lastSyncedAt: Long = 0L,
    val errorMessage: String? = null
) {
    val isSignedIn: Boolean get() = !signedInEmail.isNullOrBlank()
    val isSyncActive: Boolean
        get() = isSignedIn && (status == SyncStatus.SYNCED || status == SyncStatus.SYNCING)
}

@Immutable
data class StrokePoint(
    val x: Float,
    val y: Float,
    val pressure: Float = 1f,
    val speed: Float = 0f
)

@Immutable
data class StrokeItem(
    val id: String,
    val tool: ToolType, // PEN, HIGHLIGHTER, or ERASER (when AREA mode erases pixels on stroke layer)
    val colorArgb: Long, // e.g. 0xFF1A1E26
    val size: Float,
    val opacity: Float,
    val points: List<StrokePoint>,
    val updatedAt: Long = System.currentTimeMillis(),
    val penType: PenType = PenType.PEN
) {
    fun bounds(): Rect {
        if (points.isEmpty()) return Rect.Zero
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        val widthMultiplier = when {
            tool != ToolType.PEN -> 0.75f
            penType == PenType.BRUSH -> 1.05f
            penType == PenType.MARKER -> 0.90f
            else -> 0.75f
        }
        val pad = size * widthMultiplier + 4f
        for (p in points) {
            if (p.x < minX) minX = p.x
            if (p.y < minY) minY = p.y
            if (p.x > maxX) maxX = p.x
            if (p.y > maxY) maxY = p.y
        }
        return Rect(minX - pad, minY - pad, maxX + pad, maxY + pad)
    }
}

@Immutable
data class TextBoxItem(
    val id: String,
    val text: String,
    val x: Float,
    val y: Float,
    val fontSize: Float = 22f,
    val scale: Float = 1f,
    val colorArgb: Long = 0xFF1A1F2C,
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun approximateBounds(): Rect {
        val lines = text.ifEmpty { "Type note…" }.split('\n')
        val maxChars = max(4, lines.maxOfOrNull { it.length } ?: 6)
        val charW = fontSize * scale * 0.6f
        val lineH = fontSize * scale * 1.35f
        val w = max(90f, maxChars * charW + 24f)
        val h = max(44f, lines.size * lineH + 16f)
        return Rect(x, y, x + w, y + h)
    }
}

@Immutable
data class TextWorldLayout(
    val text: String,
    val x: Float,
    val y: Float,
    val fontSize: Float,
    val scale: Float,
    val boxBoundsWorld: Rect,
    val padLeftWorld: Float,
    val padTopWorld: Float,
    val charBoundsWorld: List<Rect>
)

@Immutable
data class PlacedImageItem(
    val id: String,
    val fileName: String, // Stored by SHA-256 content hash inside filesDir/images/
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val scale: Float = 1f,
    val rotation: Float = 0f,
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun bounds(): Rect {
        val cx = x + width / 2f
        val cy = y + height / 2f
        val hw = (width * scale) / 2f
        val hh = (height * scale) / 2f
        val rad = Math.toRadians(rotation.toDouble())
        val cos = kotlin.math.abs(kotlin.math.cos(rad)).toFloat()
        val sin = kotlin.math.abs(kotlin.math.sin(rad)).toFloat()
        val rx = hw * cos + hh * sin
        val ry = hw * sin + hh * cos
        return Rect(cx - rx, cy - ry, cx + rx, cy + ry)
    }
}

@Immutable
data class ShapeItem(
    val id: String,
    val kind: ShapeKind = ShapeKind.ROUNDED_RECT,
    val x: Float,
    val y: Float,
    val width: Float = 210f,
    val height: Float = 128f,
    val strokeColorArgb: Long = 0xFF181C24L,
    val strokeWidth: Float = 3.2f,
    val fillAlpha: Float = 0.08f,
    val text: String = "",
    val fontSize: Float = 20f,
    val textColorArgb: Long = 0xFF181C24L,
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun bounds(): Rect {
        val pad = strokeWidth * 0.5f + 2f
        return Rect(x - pad, y - pad, x + width + pad, y + height + pad)
    }

    fun rect(): Rect = Rect(x, y, x + width, y + height)
}

@Immutable
data class ToolPreset(
    val tool: ToolType, // PEN or HIGHLIGHTER
    val colorArgb: Long,
    val size: Float,
    val opacity: Float,
    val penType: PenType = PenType.PEN
) {
    fun matches(other: ToolPreset): Boolean {
        val penTypeMatches = tool != ToolType.PEN || penType == other.penType
        return tool == other.tool &&
            penTypeMatches &&
            (colorArgb and 0x00FFFFFFL) == (other.colorArgb and 0x00FFFFFFL) &&
            kotlin.math.abs(size - other.size) < 0.35f &&
            kotlin.math.abs(opacity - other.opacity) < 0.03f
    }
}

@Immutable
data class SlateFolder(
    val id: String,
    val name: String,
    val parentId: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Immutable
data class SlateSummary(
    val id: String,
    val title: String,
    val updatedAt: Long,
    val strokeCount: Int,
    val previewColorBgDark: Boolean = false,
    val version: Long = 1L,
    val folderId: String? = null,
    val backupEnabled: Boolean = true,
    val mode: SlateMode = SlateMode.CANVAS,
    val notePreview: String = "",
    val noteColorArgb: Long = 0L
)

@Immutable
data class SlateDocument(
    val id: String,
    val title: String,
    val updatedAt: Long,
    val strokes: List<StrokeItem> = emptyList(),
    val texts: List<TextBoxItem> = emptyList(),
    val images: List<PlacedImageItem> = emptyList(),
    val shapes: List<ShapeItem> = emptyList(),
    val version: Long = 1L,
    val titleUpdatedAt: Long = updatedAt,
    val deletedItemIds: Map<String, Long> = emptyMap(),
    val folderId: String? = null,
    val folderUpdatedAt: Long = 0L,
    val pageTemplate: PageTemplate = PageTemplate.BLANK,
    val templateUpdatedAt: Long = 0L,
    val backupEnabled: Boolean = true,
    val mode: SlateMode = SlateMode.CANVAS,
    val noteText: String = "",
    val noteUpdatedAt: Long = updatedAt,
    val noteColorArgb: Long = 0L,
    val noteColorUpdatedAt: Long = 0L
) {
    fun contentBounds(): Rect? {
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var hasAny = false

        for (s in strokes) {
            if (s.tool == ToolType.ERASER) continue
            if (s.points.isEmpty()) continue
            val b = s.bounds()
            minX = min(minX, b.left)
            minY = min(minY, b.top)
            maxX = max(maxX, b.right)
            maxY = max(maxY, b.bottom)
            hasAny = true
        }
        for (t in texts) {
            if (t.text.isBlank()) continue
            val b = t.approximateBounds()
            minX = min(minX, b.left)
            minY = min(minY, b.top)
            maxX = max(maxX, b.right)
            maxY = max(maxY, b.bottom)
            hasAny = true
        }
        for (img in images) {
            val b = img.bounds()
            minX = min(minX, b.left)
            minY = min(minY, b.top)
            maxX = max(maxX, b.right)
            maxY = max(maxY, b.bottom)
            hasAny = true
        }
        for (sh in shapes) {
            val b = sh.bounds()
            minX = min(minX, b.left)
            minY = min(minY, b.top)
            maxX = max(maxX, b.right)
            maxY = max(maxY, b.bottom)
            hasAny = true
        }

        return if (hasAny) Rect(minX, minY, maxX, maxY) else null
    }
}

@Immutable
data class BoardSnapshot(
    val strokes: List<StrokeItem>,
    val texts: List<TextBoxItem>,
    val images: List<PlacedImageItem>,
    val shapes: List<ShapeItem> = emptyList()
)

val DefaultColorSwatches = listOf(
    0xFF181C24L, // Obsidian Ink
    0xFFF4F7FCL, // Pure Chalk White
    0xFF2563EBL, // Cobalt Blue
    0xFF0EA5E9L, // Sky Cyan
    0xFF10B981L, // Emerald Mint
    0xFFF59E0BL, // Amber Gold
    0xFFF43F5EL, // Coral Rose
    0xFF8B5CF6L  // Electric Violet
)

val DefaultFavourites = listOf(
    ToolPreset(ToolType.PEN, 0xFF181C24L, 5f, 1.0f, PenType.PEN),
    ToolPreset(ToolType.PEN, 0xFF2563EBL, 3.5f, 0.95f, PenType.FOUNTAIN_PEN),
    ToolPreset(ToolType.HIGHLIGHTER, 0xFFF59E0BL, 24f, 0.40f)
)

/**
 * Curated translucent pastel & clear glass swatches for Text Note home cards (`0L` = Clear Glass).
 */
val NoteCardColorOptions = listOf(
    0L,           // Clear Glass
    0xFFDCE775L,  // Lime
    0xFFFFAB91L,  // Peach Coral
    0xFFFFCC80L,  // Warm Amber
    0xFF81D4FAL,  // Sky Blue
    0xFFCE93D8L,  // Lavender
    0xFF80CBC4L   // Soft Mint
)

/**
 * Rearranges Home cards so Drawing Slates ([SlateMode.CANVAS]) always fill complete [columns]-wide
 * rows whenever enough slates exist rather than leaving empty gaps next to full-width Text Notes.
 * Any leftover `< columns` slates that cannot form a full row are placed at the end after Notes.
 */
fun arrangeSlatesForGrid(slates: List<SlateSummary>, columns: Int): List<SlateSummary> {
    if (columns <= 1 || slates.size <= 1) return slates
    val remaining = slates.toMutableList()
    val arranged = ArrayList<SlateSummary>(slates.size)
    val trailingSlates = ArrayList<SlateSummary>()

    while (remaining.isNotEmpty()) {
        val head = remaining.removeAt(0)
        if (head.mode == SlateMode.NOTE) {
            arranged.add(head)
        } else {
            val neededPeers = columns - 1
            val peerIndices = ArrayList<Int>(neededPeers)
            for (i in remaining.indices) {
                if (remaining[i].mode != SlateMode.NOTE) {
                    peerIndices.add(i)
                    if (peerIndices.size == neededPeers) break
                }
            }
            if (peerIndices.size == neededPeers) {
                arranged.add(head)
                val peers = peerIndices.map { remaining[it] }
                for (j in peerIndices.indices.reversed()) {
                    remaining.removeAt(peerIndices[j])
                }
                arranged.addAll(peers)
            } else {
                trailingSlates.add(head)
            }
        }
    }
    arranged.addAll(trailingSlates)
    return arranged
}

/**
 * Returns true when [title] is blank or matches the default placeholder name ("Untitled Slate" / "Untitled Note" / "Untitled Slide")
 * so starting a rename automatically clears it for immediate typing.
 */
fun isDefaultUntitledSlateTitle(title: String): Boolean {
    val trimmed = title.trim()
    return trimmed.isEmpty() ||
        trimmed.equals("Untitled Slate", ignoreCase = true) ||
        trimmed.equals("Untitled Note", ignoreCase = true) ||
        trimmed.equals("Untitled Slide", ignoreCase = true)
}

fun initialRenameDraftForTitle(title: String): String {
    return if (isDefaultUntitledSlateTitle(title)) "" else title
}

/**
 * Straightens hand-drawn pen strokes into crisp geometric lines with intelligent snapping
 * for horizontal, vertical, and diagonal alignments.
 */
fun straightenStrokePoints(rawPoints: List<StrokePoint>): List<StrokePoint> {
    if (rawPoints.size < 2) return rawPoints
    val first = rawPoints.first()
    val last = rawPoints.last()
    val dx = last.x - first.x
    val dy = last.y - first.y
    val dist = kotlin.math.hypot(dx, dy)
    if (dist < 6f) return rawPoints

    val angleRad = kotlin.math.atan2(dy, dx)
    val angleDeg = Math.toDegrees(angleRad.toDouble()).toFloat()
    val absAngle = kotlin.math.abs(angleDeg)

    // Snap to pure horizontal if within 12 degrees
    val snappedLast = when {
        absAngle < 12f -> StrokePoint(first.x + dist, first.y, last.pressure, last.speed)
        absAngle > 168f -> StrokePoint(first.x - dist, first.y, last.pressure, last.speed)
        kotlin.math.abs(absAngle - 90f) < 12f -> {
            val signY = if (dy >= 0f) 1f else -1f
            StrokePoint(first.x, first.y + dist * signY, last.pressure, last.speed)
        }
        kotlin.math.abs(absAngle - 45f) < 8f -> {
            val signX = if (dx >= 0f) 1f else -1f
            val signY = if (dy >= 0f) 1f else -1f
            val diag = dist * 0.7071f
            StrokePoint(first.x + diag * signX, first.y + diag * signY, last.pressure, last.speed)
        }
        kotlin.math.abs(absAngle - 135f) < 8f -> {
            val signX = if (dx >= 0f) 1f else -1f
            val signY = if (dy >= 0f) 1f else -1f
            val diag = dist * 0.7071f
            StrokePoint(first.x + diag * signX, first.y + diag * signY, last.pressure, last.speed)
        }
        else -> last
    }

    val stepPx = 16f
    val steps = max(2, (dist / stepPx).toInt().coerceAtMost(60))
    val avgPressure = rawPoints.map { it.pressure }.average().toFloat()
    val avgSpeed = rawPoints.map { it.speed }.average().toFloat()

    val out = ArrayList<StrokePoint>(steps + 1)
    for (i in 0..steps) {
        val t = i.toFloat() / steps.toFloat()
        val curPressure = first.pressure + (snappedLast.pressure - first.pressure) * t
        val curSpeed = first.speed + (snappedLast.speed - first.speed) * t
        out.add(
            StrokePoint(
                x = first.x + (snappedLast.x - first.x) * t,
                y = first.y + (snappedLast.y - first.y) * t,
                pressure = (curPressure * 0.5f + avgPressure * 0.5f).coerceIn(0.1f, 1.5f),
                speed = (curSpeed * 0.5f + avgSpeed * 0.5f).coerceAtLeast(0f)
            )
        )
    }
    return out
}

