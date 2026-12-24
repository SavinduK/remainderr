package com.savindu.slate.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.savindu.slate.model.PenType
import com.savindu.slate.ui.theme.LocalSlatePalette
import kotlin.math.cos
import kotlin.math.sin

enum class SlateIconType {
    BACK,
    PEN,
    ERASER,
    HIGHLIGHTER,
    TEXT,
    IMAGE,
    SHARE,
    PLUS,
    UNDO,
    REDO,
    CHECK,
    TRASH,
    EDIT,
    SUN,
    MOON,
    CLIPBOARD,
    PHOTO,
    CLOSE,
    SETTINGS,
    HAND,
    CLOUD_SYNC,
    SYNC_ARROWS,
    LOGOUT,
    SELECT,
    SELECT_RECT,
    STAR,
    STAR_FILLED,
    SLIDERS,
    FOLDER,
    FOLDER_PLUS,
    FOLDER_MOVE,
    CHEVRON_RIGHT,
    COPY,
    SHAPES,
    SHAPE_RECT,
    SHAPE_ROUNDED,
    SHAPE_CIRCLE,
    SHAPE_DIAMOND,
    SHAPE_TRIANGLE,
    MENU,
    HOME,
    NOTEBOOK,
    FOLDER_FILLED,
    FOLDERS_STACK,
    CHEVRON_DOWN,
    TEMPLATE,
    LOCK_HORIZONTAL,
    LOCK_VERTICAL,
    LOCK,
    UNLOCK,
    FILE_SLATE,
    PDF_DOC,
    LINK,
    SPEN_BUTTON,
    PEN_FOUNTAIN,
    PEN_BRUSH,
    PEN_PENCIL,
    PEN_MARKER,
    CLOUD_OFF,
    CLOUD_DONE,
    RULER_STRAIGHT,
    NOTE_TEXT,
    EYE,
    LIST_BULLET,
    CHECK_SQUARE,
    HEADING,
    MORE_VERT,
    PALETTE
}

fun penTypeToIcon(penType: PenType): SlateIconType = when (penType) {
    PenType.PEN -> SlateIconType.PEN
    PenType.FOUNTAIN_PEN -> SlateIconType.PEN_FOUNTAIN
    PenType.BRUSH -> SlateIconType.PEN_BRUSH
    PenType.PENCIL -> SlateIconType.PEN_PENCIL
    PenType.MARKER -> SlateIconType.PEN_MARKER
}

/**
 * Draws custom thin-stroke minimalist vector icons with adaptive light/dark tint
 * and zero icon-library bloat. Default icon size increased to 24.dp for crisp visibility.
 */
@Composable
fun SlateVectorIcon(
    icon: SlateIconType,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    tint: Color = LocalSlatePalette.current.iconTint,
    strokeWidthDp: Dp = 1.75.dp
) {
    val semMod = if (contentDescription != null) {
        modifier.semantics { this.contentDescription = contentDescription }
    } else {
        modifier
    }

    Canvas(modifier = semMod.size(size)) {
        val sw = strokeWidthDp.toPx()
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val w = this.size.width
        val h = this.size.height

        when (icon) {
            SlateIconType.BACK -> drawBack(w, h, tint, stroke)
            SlateIconType.PEN -> drawPen(w, h, tint, stroke)
            SlateIconType.ERASER -> drawEraser(w, h, tint, stroke)
            SlateIconType.HIGHLIGHTER -> drawHighlighter(w, h, tint, stroke)
            SlateIconType.TEXT -> drawTextIcon(w, h, tint, stroke)
            SlateIconType.IMAGE -> drawImageIcon(w, h, tint, stroke)
            SlateIconType.SHARE -> drawShare(w, h, tint, stroke)
            SlateIconType.PLUS -> drawPlus(w, h, tint, stroke)
            SlateIconType.UNDO -> drawUndo(w, h, tint, stroke)
            SlateIconType.REDO -> drawRedo(w, h, tint, stroke)
            SlateIconType.CHECK -> drawCheck(w, h, tint, stroke)
            SlateIconType.TRASH -> drawTrash(w, h, tint, stroke)
            SlateIconType.EDIT -> drawEdit(w, h, tint, stroke)
            SlateIconType.SUN -> drawSun(w, h, tint, stroke, sw)
            SlateIconType.MOON -> drawMoon(w, h, tint, stroke)
            SlateIconType.CLIPBOARD -> drawClipboard(w, h, tint, stroke)
            SlateIconType.PHOTO -> drawImageIcon(w, h, tint, stroke)
            SlateIconType.CLOSE -> drawClose(w, h, tint, stroke)
            SlateIconType.SETTINGS -> drawSettings(w, h, tint, stroke, sw)
            SlateIconType.HAND -> drawHandDraw(w, h, tint, stroke)
            SlateIconType.CLOUD_SYNC -> drawCloudSync(w, h, tint, stroke)
            SlateIconType.SYNC_ARROWS -> drawSyncArrows(w, h, tint, stroke)
            SlateIconType.LOGOUT -> drawLogout(w, h, tint, stroke)
            SlateIconType.SELECT -> drawSelectLasso(w, h, tint, stroke, sw)
            SlateIconType.SELECT_RECT -> drawSelectRect(w, h, tint, stroke, sw)
            SlateIconType.STAR -> drawStar(w, h, tint, stroke, filled = false)
            SlateIconType.STAR_FILLED -> drawStar(w, h, tint, stroke, filled = true)
            SlateIconType.SLIDERS -> drawSliders(w, h, tint, stroke, sw)
            SlateIconType.FOLDER -> drawFolder(w, h, tint, stroke)
            SlateIconType.FOLDER_PLUS -> drawFolderPlus(w, h, tint, stroke, sw)
            SlateIconType.FOLDER_MOVE -> drawFolderMove(w, h, tint, stroke, sw)
            SlateIconType.CHEVRON_RIGHT -> drawChevronRight(w, h, tint, stroke)
            SlateIconType.COPY -> drawCopy(w, h, tint, stroke)
            SlateIconType.SHAPES -> drawShapesCluster(w, h, tint, stroke)
            SlateIconType.SHAPE_RECT -> drawShapeRect(w, h, tint, stroke)
            SlateIconType.SHAPE_ROUNDED -> drawShapeRounded(w, h, tint, stroke)
            SlateIconType.SHAPE_CIRCLE -> drawShapeCircle(w, h, tint, stroke)
            SlateIconType.SHAPE_DIAMOND -> drawShapeDiamond(w, h, tint, stroke)
            SlateIconType.SHAPE_TRIANGLE -> drawShapeTriangle(w, h, tint, stroke)
            SlateIconType.MENU -> drawMenu(w, h, tint, stroke)
            SlateIconType.HOME -> drawHome(w, h, tint, stroke)
            SlateIconType.NOTEBOOK -> drawNotebook(w, h, tint, stroke)
            SlateIconType.FOLDER_FILLED -> drawFolderFilled(w, h, tint)
            SlateIconType.FOLDERS_STACK -> drawFoldersStack(w, h, tint, stroke)
            SlateIconType.CHEVRON_DOWN -> drawChevronDown(w, h, tint, stroke)
            SlateIconType.TEMPLATE -> drawTemplateIcon(w, h, tint, stroke)
            SlateIconType.LOCK_HORIZONTAL -> drawLockHorizontal(w, h, tint, stroke)
            SlateIconType.LOCK_VERTICAL -> drawLockVertical(w, h, tint, stroke)
            SlateIconType.LOCK -> drawPadlockClosed(w, h, tint, stroke)
            SlateIconType.UNLOCK -> drawPadlockOpen(w, h, tint, stroke)
            SlateIconType.FILE_SLATE -> drawFileSlate(w, h, tint, stroke)
            SlateIconType.PDF_DOC -> drawPdfDoc(w, h, tint, stroke)
            SlateIconType.LINK -> drawChainLink(w, h, tint, stroke)
            SlateIconType.SPEN_BUTTON -> drawSPenButton(w, h, tint, stroke)
            SlateIconType.PEN_FOUNTAIN -> drawFountainPen(w, h, tint, stroke)
            SlateIconType.PEN_BRUSH -> drawBrushPen(w, h, tint, stroke)
            SlateIconType.PEN_PENCIL -> drawPencil(w, h, tint, stroke)
            SlateIconType.PEN_MARKER -> drawMarkerPen(w, h, tint, stroke)
            SlateIconType.CLOUD_OFF -> drawCloudOff(w, h, tint, stroke)
            SlateIconType.CLOUD_DONE -> drawCloudDone(w, h, tint, stroke)
            SlateIconType.RULER_STRAIGHT -> drawRulerStraight(w, h, tint, stroke)
            SlateIconType.NOTE_TEXT -> drawNoteTextDoc(w, h, tint, stroke)
            SlateIconType.EYE -> drawEye(w, h, tint, stroke)
            SlateIconType.LIST_BULLET -> drawListBullet(w, h, tint, stroke)
            SlateIconType.CHECK_SQUARE -> drawCheckSquare(w, h, tint, stroke)
            SlateIconType.HEADING -> drawHeadingH(w, h, tint, stroke)
            SlateIconType.MORE_VERT -> drawMoreVert(w, h, tint, sw)
            SlateIconType.PALETTE -> drawPalette(w, h, tint, stroke, sw)
        }
    }
}

private fun DrawScope.drawBack(w: Float, h: Float, tint: Color, stroke: Stroke) {
    val path = Path().apply {
        moveTo(w * 0.62f, h * 0.22f)
        lineTo(w * 0.28f, h * 0.50f)
        lineTo(w * 0.62f, h * 0.78f)
    }
    drawPath(path, tint, style = stroke)
    drawLine(
        color = tint,
        start = Offset(w * 0.30f, h * 0.50f),
        end = Offset(w * 0.80f, h * 0.50f),
        strokeWidth = stroke.width,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawPen(w: Float, h: Float, tint: Color, stroke: Stroke) {
    val path = Path().apply {
        moveTo(w * 0.18f, h * 0.82f)
        lineTo(w * 0.25f, h * 0.59f)
        lineTo(w * 0.66f, h * 0.18f)
        quadraticTo(w * 0.74f, h * 0.12f, w * 0.82f, h * 0.20f)
        quadraticTo(w * 0.88f, h * 0.28f, w * 0.80f, h * 0.36f)
        lineTo(w * 0.39f, h * 0.77f)
        close()
    }
    drawPath(path, tint, style = stroke)
    drawLine(
        color = tint,
        start = Offset(w * 0.57f, h * 0.27f),
        end = Offset(w * 0.73f, h * 0.43f),
        strokeWidth = stroke.width,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawEraser(w: Float, h: Float, tint: Color, stroke: Stroke) {
    val path = Path().apply {
        moveTo(w * 0.35f, h * 0.80f)
        lineTo(w * 0.16f, h * 0.61f)
        quadraticTo(w * 0.12f, h * 0.56f, w * 0.17f, h * 0.51f)
        lineTo(w * 0.54f, h * 0.17f)
        quadraticTo(w * 0.60f, h * 0.12f, w * 0.66f, h * 0.18f)
        lineTo(w * 0.84f, h * 0.36f)
        quadraticTo(w * 0.89f, h * 0.42f, w * 0.83f, h * 0.48f)
        lineTo(w * 0.50f, h * 0.80f)
        close()
    }
    drawPath(path, tint, style = stroke)
    drawLine(
        color = tint,
        start = Offset(w * 0.36f, h * 0.35f),
        end = Offset(w * 0.65f, h * 0.64f),
        strokeWidth = stroke.width,
        cap = StrokeCap.Round
    )
    drawLine(
        color = tint,
        start = Offset(w * 0.46f, h * 0.80f),
        end = Offset(w * 0.85f, h * 0.80f),
        strokeWidth = stroke.width,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawHighlighter(w: Float, h: Float, tint: Color, stroke: Stroke) {
    val body = Path().apply {
        moveTo(w * 0.34f, h * 0.62f)
        lineTo(w * 0.64f, h * 0.20f)
        lineTo(w * 0.83f, h * 0.35f)
        lineTo(w * 0.50f, h * 0.74f)
        close()
    }
    drawPath(body, tint, style = stroke)
    val chisel = Path().apply {
        moveTo(w * 0.34f, h * 0.62f)
        lineTo(w * 0.19f, h * 0.80f)
        lineTo(w * 0.36f, h * 0.80f)
        lineTo(w * 0.50f, h * 0.74f)
    }
    drawPath(chisel, tint, style = stroke)
    drawLine(
        color = tint,
        start = Offset(w * 0.17f, h * 0.86f),
        end = Offset(w * 0.55f, h * 0.86f),
        strokeWidth = stroke.width,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawTextIcon(w: Float, h: Float, tint: Color, stroke: Stroke) {
    val path = Path().apply {
        moveTo(w * 0.20f, h * 0.28f)
        lineTo(w * 0.20f, h * 0.19f)
        lineTo(w * 0.80f, h * 0.19f)
        lineTo(w * 0.80f, h * 0.28f)
    }
    drawPath(path, tint, style = stroke)
    drawLine(
        color = tint,
        start = Offset(w * 0.50f, h * 0.19f),
        end = Offset(w * 0.50f, h * 0.82f),
        strokeWidth = stroke.width,
        cap = StrokeCap.Round
    )
    drawLine(
        color = tint,
        start = Offset(w * 0.36f, h * 0.82f),
        end = Offset(w * 0.64f, h * 0.82f),
        strokeWidth = stroke.width,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawImageIcon(w: Float, h: Float, tint: Color, stroke: Stroke) {
    drawRoundRect(
        color = tint,
        topLeft = Offset(w * 0.15f, h * 0.19f),
        size = Size(w * 0.70f, h * 0.62f),
        cornerRadius = CornerRadius(w * 0.12f, w * 0.12f),
        style = stroke
    )
    drawCircle(
        color = tint,
        radius = w * 0.068f,
        center = Offset(w * 0.35f, h * 0.38f),
        style = stroke
    )
    val mountain = Path().apply {
        moveTo(w * 0.19f, h * 0.74f)
        lineTo(w * 0.44f, h * 0.51f)
        lineTo(w * 0.60f, h * 0.66f)
        lineTo(w * 0.72f, h * 0.56f)
        lineTo(w * 0.84f, h * 0.73f)
    }
    drawPath(mountain, tint, style = stroke)
}

private fun DrawScope.drawShare(w: Float, h: Float, tint: Color, stroke: Stroke) {
    val arrow = Path().apply {
        moveTo(w * 0.32f, h * 0.36f)
        lineTo(w * 0.50f, h * 0.17f)
        lineTo(w * 0.68f, h * 0.36f)
    }
    drawPath(arrow, tint, style = stroke)
    drawLine(
        color = tint,
        start = Offset(w * 0.50f, h * 0.18f),
        end = Offset(w * 0.50f, h * 0.62f),
        strokeWidth = stroke.width,
        cap = StrokeCap.Round
    )
    val tray = Path().apply {
        moveTo(w * 0.20f, h * 0.54f)
        lineTo(w * 0.20f, h * 0.75f)
        quadraticTo(w * 0.20f, h * 0.83f, w * 0.29f, h * 0.83f)
        lineTo(w * 0.71f, h * 0.83f)
        quadraticTo(w * 0.80f, h * 0.83f, w * 0.80f, h * 0.75f)
        lineTo(w * 0.80f, h * 0.54f)
    }
    drawPath(tray, tint, style = stroke)
}

private fun DrawScope.drawPlus(w: Float, h: Float, tint: Color, stroke: Stroke) {
    drawLine(
        color = tint,
        start = Offset(w * 0.50f, h * 0.19f),
        end = Offset(w * 0.50f, h * 0.81f),
        strokeWidth = stroke.width,
        cap = StrokeCap.Round
    )
    drawLine(
        color = tint,
        start = Offset(w * 0.19f, h * 0.50f),
        end = Offset(w * 0.81f, h * 0.50f),
        strokeWidth = stroke.width,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawUndo(w: Float, h: Float, tint: Color, stroke: Stroke) {
    val head = Path().apply {
        moveTo(w * 0.38f, h * 0.25f)
        lineTo(w * 0.19f, h * 0.42f)
        lineTo(w * 0.38f, h * 0.59f)
    }
    drawPath(head, tint, style = stroke)
    val curve = Path().apply {
        moveTo(w * 0.21f, h * 0.42f)
        lineTo(w * 0.58f, h * 0.42f)
        quadraticTo(w * 0.81f, h * 0.42f, w * 0.81f, h * 0.61f)
        quadraticTo(w * 0.81f, h * 0.79f, w * 0.56f, h * 0.79f)
        lineTo(w * 0.38f, h * 0.79f)
    }
    drawPath(curve, tint, style = stroke)
}

private fun DrawScope.drawRedo(w: Float, h: Float, tint: Color, stroke: Stroke) {
    val head = Path().apply {
        moveTo(w * 0.62f, h * 0.25f)
        lineTo(w * 0.81f, h * 0.42f)
        lineTo(w * 0.62f, h * 0.59f)
    }
    drawPath(head, tint, style = stroke)
    val curve = Path().apply {
        moveTo(w * 0.79f, h * 0.42f)
        lineTo(w * 0.42f, h * 0.42f)
        quadraticTo(w * 0.19f, h * 0.42f, w * 0.19f, h * 0.61f)
        quadraticTo(w * 0.19f, h * 0.79f, w * 0.44f, h * 0.79f)
        lineTo(w * 0.62f, h * 0.79f)
    }
    drawPath(curve, tint, style = stroke)
}

private fun DrawScope.drawCheck(w: Float, h: Float, tint: Color, stroke: Stroke) {
    val path = Path().apply {
        moveTo(w * 0.19f, h * 0.52f)
        lineTo(w * 0.42f, h * 0.75f)
        lineTo(w * 0.81f, h * 0.27f)
    }
    drawPath(path, tint, style = stroke)
}

private fun DrawScope.drawTrash(w: Float, h: Float, tint: Color, stroke: Stroke) {
    drawLine(
        color = tint,
        start = Offset(w * 0.20f, h * 0.28f),
        end = Offset(w * 0.80f, h * 0.28f),
        strokeWidth = stroke.width,
        cap = StrokeCap.Round
    )
    val capPath = Path().apply {
        moveTo(w * 0.38f, h * 0.28f)
        lineTo(w * 0.38f, h * 0.19f)
        lineTo(w * 0.62f, h * 0.19f)
        lineTo(w * 0.62f, h * 0.28f)
    }
    drawPath(capPath, tint, style = stroke)
    val bin = Path().apply {
        moveTo(w * 0.27f, h * 0.28f)
        lineTo(w * 0.31f, h * 0.78f)
        quadraticTo(w * 0.32f, h * 0.84f, w * 0.39f, h * 0.84f)
        lineTo(w * 0.61f, h * 0.84f)
        quadraticTo(w * 0.68f, h * 0.84f, w * 0.69f, h * 0.78f)
        lineTo(w * 0.73f, h * 0.28f)
    }
    drawPath(bin, tint, style = stroke)
}

private fun DrawScope.drawEdit(w: Float, h: Float, tint: Color, stroke: Stroke) {
    drawPen(w, h, tint, stroke)
}

private fun DrawScope.drawSun(w: Float, h: Float, tint: Color, stroke: Stroke, sw: Float) {
    drawCircle(
        color = tint,
        radius = w * 0.20f,
        center = Offset(w * 0.50f, h * 0.50f),
        style = stroke
    )
    for (i in 0 until 8) {
        val angle = Math.toRadians((i * 45).toDouble())
        val c = cos(angle).toFloat()
        val s = sin(angle).toFloat()
        drawLine(
            color = tint,
            start = Offset(w * 0.5f + c * w * 0.30f, h * 0.5f + s * h * 0.30f),
            end = Offset(w * 0.5f + c * w * 0.40f, h * 0.5f + s * h * 0.40f),
            strokeWidth = sw,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawMoon(w: Float, h: Float, tint: Color, stroke: Stroke) {
    val path = Path().apply {
        moveTo(w * 0.66f, h * 0.20f)
        quadraticTo(w * 0.44f, h * 0.28f, w * 0.44f, h * 0.52f)
        quadraticTo(w * 0.44f, h * 0.74f, w * 0.74f, h * 0.74f)
        quadraticTo(w * 0.60f, h * 0.86f, w * 0.42f, h * 0.82f)
        quadraticTo(w * 0.20f, h * 0.76f, w * 0.20f, h * 0.52f)
        quadraticTo(w * 0.20f, h * 0.26f, w * 0.46f, h * 0.20f)
        quadraticTo(w * 0.56f, h * 0.18f, w * 0.66f, h * 0.20f)
    }
    drawPath(path, tint, style = stroke)
}

private fun DrawScope.drawClipboard(w: Float, h: Float, tint: Color, stroke: Stroke) {
    drawRoundRect(
        color = tint,
        topLeft = Offset(w * 0.24f, h * 0.24f),
        size = Size(w * 0.52f, h * 0.58f),
        cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
        style = stroke
    )
    drawRoundRect(
        color = tint,
        topLeft = Offset(w * 0.37f, h * 0.16f),
        size = Size(w * 0.26f, h * 0.14f),
        cornerRadius = CornerRadius(w * 0.05f, w * 0.05f),
        style = stroke
    )
}

private fun DrawScope.drawClose(w: Float, h: Float, tint: Color, stroke: Stroke) {
    drawLine(
        color = tint,
        start = Offset(w * 0.28f, h * 0.28f),
        end = Offset(w * 0.72f, h * 0.72f),
        strokeWidth = stroke.width,
        cap = StrokeCap.Round
    )
    drawLine(
        color = tint,
        start = Offset(w * 0.72f, h * 0.28f),
        end = Offset(w * 0.28f, h * 0.72f),
        strokeWidth = stroke.width,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawSettings(w: Float, h: Float, tint: Color, stroke: Stroke, sw: Float) {
    // Minimalist precision gear icon: inner ring + outer cog ring with 6 smooth teeth
    val cx = w * 0.50f
    val cy = h * 0.50f
    drawCircle(
        color = tint,
        radius = w * 0.14f,
        center = Offset(cx, cy),
        style = stroke
    )
    drawCircle(
        color = tint,
        radius = w * 0.28f,
        center = Offset(cx, cy),
        style = stroke
    )
    for (i in 0 until 6) {
        val angle = Math.toRadians((i * 60).toDouble())
        val c = cos(angle).toFloat()
        val s = sin(angle).toFloat()
        drawLine(
            color = tint,
            start = Offset(cx + c * w * 0.28f, cy + s * h * 0.28f),
            end = Offset(cx + c * w * 0.40f, cy + s * h * 0.40f),
            strokeWidth = sw * 1.15f,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawHandDraw(w: Float, h: Float, tint: Color, stroke: Stroke) {
    // Elegant index-finger touch-draw gesture icon with a subtle ripple arc at the tip
    val arc = Path().apply {
        moveTo(w * 0.34f, h * 0.27f)
        quadraticTo(w * 0.50f, h * 0.13f, w * 0.66f, h * 0.27f)
    }
    drawPath(arc, tint, style = stroke)
    val finger = Path().apply {
        moveTo(w * 0.43f, h * 0.56f)
        lineTo(w * 0.43f, h * 0.34f)
        quadraticTo(w * 0.43f, h * 0.26f, w * 0.50f, h * 0.26f)
        quadraticTo(w * 0.57f, h * 0.26f, w * 0.57f, h * 0.34f)
        lineTo(w * 0.57f, h * 0.52f)
        quadraticTo(w * 0.74f, h * 0.52f, w * 0.74f, h * 0.66f)
        quadraticTo(w * 0.74f, h * 0.83f, w * 0.52f, h * 0.83f)
        quadraticTo(w * 0.30f, h * 0.83f, w * 0.30f, h * 0.64f)
        quadraticTo(w * 0.30f, h * 0.56f, w * 0.43f, h * 0.56f)
    }
    drawPath(finger, tint, style = stroke)
}

private fun DrawScope.drawCloudSync(w: Float, h: Float, tint: Color, stroke: Stroke) {
    val cloud = Path().apply {
        moveTo(w * 0.27f, h * 0.72f)
        quadraticTo(w * 0.13f, h * 0.72f, w * 0.13f, h * 0.57f)
        quadraticTo(w * 0.13f, h * 0.43f, w * 0.27f, h * 0.42f)
        quadraticTo(w * 0.31f, h * 0.24f, w * 0.50f, h * 0.24f)
        quadraticTo(w * 0.68f, h * 0.24f, w * 0.73f, h * 0.40f)
        quadraticTo(w * 0.87f, h * 0.41f, w * 0.87f, h * 0.56f)
        quadraticTo(w * 0.87f, h * 0.72f, w * 0.71f, h * 0.72f)
        lineTo(w * 0.27f, h * 0.72f)
    }
    drawPath(cloud, tint, style = stroke)
    val arrow = Path().apply {
        moveTo(w * 0.40f, h * 0.54f)
        lineTo(w * 0.50f, h * 0.44f)
        lineTo(w * 0.60f, h * 0.54f)
    }
    drawPath(arrow, tint, style = stroke)
    drawLine(
        color = tint,
        start = Offset(w * 0.50f, h * 0.45f),
        end = Offset(w * 0.50f, h * 0.65f),
        strokeWidth = stroke.width,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawCloudOff(w: Float, h: Float, tint: Color, stroke: Stroke) {
    val cloud = Path().apply {
        moveTo(w * 0.27f, h * 0.72f)
        quadraticTo(w * 0.13f, h * 0.72f, w * 0.13f, h * 0.57f)
        quadraticTo(w * 0.13f, h * 0.43f, w * 0.27f, h * 0.42f)
        quadraticTo(w * 0.31f, h * 0.24f, w * 0.50f, h * 0.24f)
        quadraticTo(w * 0.68f, h * 0.24f, w * 0.73f, h * 0.40f)
        quadraticTo(w * 0.87f, h * 0.41f, w * 0.87f, h * 0.56f)
        quadraticTo(w * 0.87f, h * 0.72f, w * 0.71f, h * 0.72f)
        lineTo(w * 0.27f, h * 0.72f)
    }
    drawPath(cloud, tint.copy(alpha = 0.55f), style = stroke)
    // Clean diagonal slash through the cloud
    drawLine(
        color = tint,
        start = Offset(w * 0.22f, h * 0.22f),
        end = Offset(w * 0.78f, h * 0.78f),
        strokeWidth = stroke.width * 1.25f,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawCloudDone(w: Float, h: Float, tint: Color, stroke: Stroke) {
    val cloud = Path().apply {
        moveTo(w * 0.27f, h * 0.72f)
        quadraticTo(w * 0.13f, h * 0.72f, w * 0.13f, h * 0.57f)
        quadraticTo(w * 0.13f, h * 0.43f, w * 0.27f, h * 0.42f)
        quadraticTo(w * 0.31f, h * 0.24f, w * 0.50f, h * 0.24f)
        quadraticTo(w * 0.68f, h * 0.24f, w * 0.73f, h * 0.40f)
        quadraticTo(w * 0.87f, h * 0.41f, w * 0.87f, h * 0.56f)
        quadraticTo(w * 0.87f, h * 0.72f, w * 0.71f, h * 0.72f)
        lineTo(w * 0.27f, h * 0.72f)
    }
    drawPath(cloud, tint, style = stroke)
    val check = Path().apply {
        moveTo(w * 0.38f, h * 0.54f)
        lineTo(w * 0.47f, h * 0.62f)
        lineTo(w * 0.62f, h * 0.44f)
    }
    drawPath(check, tint, style = Stroke(width = stroke.width * 1.15f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}


private fun DrawScope.drawRulerStraight(w: Float, h: Float, tint: Color, stroke: Stroke) {
    // 45-degree angled crisp straight line ruler with perpendicular hash markings
    val p1 = Offset(w * 0.20f, h * 0.78f)
    val p2 = Offset(w * 0.80f, h * 0.22f)
    drawLine(
        color = tint,
        start = p1,
        end = p2,
        strokeWidth = stroke.width * 1.2f,
        cap = StrokeCap.Round
    )
    val dx = p2.x - p1.x
    val dy = p2.y - p1.y
    val len = kotlin.math.hypot(dx, dy)
    val nx = -dy / len
    val ny = dx / len
    val tickCount = 4
    for (i in 1..tickCount) {
        val t = i.toFloat() / (tickCount + 1).toFloat()
        val cx = p1.x + dx * t
        val cy = p1.y + dy * t
        val tickLen = if (i == 2 || i == 3) w * 0.16f else w * 0.10f
        drawLine(
            color = tint,
            start = Offset(cx, cy),
            end = Offset(cx + nx * tickLen, cy + ny * tickLen),
            strokeWidth = stroke.width,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawSyncArrows(w: Float, h: Float, tint: Color, stroke: Stroke) {
    val topArc = Path().apply {
        moveTo(w * 0.22f, h * 0.46f)
        quadraticTo(w * 0.26f, h * 0.20f, w * 0.52f, h * 0.20f)
        quadraticTo(w * 0.72f, h * 0.20f, w * 0.78f, h * 0.38f)
    }
    drawPath(topArc, tint, style = stroke)
    val topTip = Path().apply {
        moveTo(w * 0.65f, h * 0.38f)
        lineTo(w * 0.79f, h * 0.40f)
        lineTo(w * 0.80f, h * 0.26f)
    }
    drawPath(topTip, tint, style = stroke)

    val botArc = Path().apply {
        moveTo(w * 0.78f, h * 0.54f)
        quadraticTo(w * 0.74f, h * 0.80f, w * 0.48f, h * 0.80f)
        quadraticTo(w * 0.28f, h * 0.80f, w * 0.22f, h * 0.62f)
    }
    drawPath(botArc, tint, style = stroke)
    val botTip = Path().apply {
        moveTo(w * 0.35f, h * 0.62f)
        lineTo(w * 0.21f, h * 0.60f)
        lineTo(w * 0.20f, h * 0.74f)
    }
    drawPath(botTip, tint, style = stroke)
}

private fun DrawScope.drawLogout(w: Float, h: Float, tint: Color, stroke: Stroke) {
    val door = Path().apply {
        moveTo(w * 0.46f, h * 0.20f)
        lineTo(w * 0.26f, h * 0.20f)
        quadraticTo(w * 0.19f, h * 0.20f, w * 0.19f, h * 0.28f)
        lineTo(w * 0.19f, h * 0.72f)
        quadraticTo(w * 0.19f, h * 0.80f, w * 0.26f, h * 0.80f)
        lineTo(w * 0.46f, h * 0.80f)
    }
    drawPath(door, tint, style = stroke)
    drawLine(
        color = tint,
        start = Offset(w * 0.38f, h * 0.50f),
        end = Offset(w * 0.82f, h * 0.50f),
        strokeWidth = stroke.width,
        cap = StrokeCap.Round
    )
    val tip = Path().apply {
        moveTo(w * 0.66f, h * 0.34f)
        lineTo(w * 0.83f, h * 0.50f)
        lineTo(w * 0.66f, h * 0.66f)
    }
    drawPath(tip, tint, style = stroke)
}

private fun DrawScope.drawSelectLasso(w: Float, h: Float, tint: Color, stroke: Stroke, sw: Float) {
    // Organic freeform lasso loop with knot & tail at bottom-left
    val loop = Path().apply {
        moveTo(w * 0.30f, h * 0.68f)
        quadraticTo(w * 0.14f, h * 0.56f, w * 0.18f, h * 0.38f)
        quadraticTo(w * 0.23f, h * 0.17f, w * 0.52f, h * 0.18f)
        quadraticTo(w * 0.84f, h * 0.19f, w * 0.84f, h * 0.46f)
        quadraticTo(w * 0.84f, h * 0.72f, w * 0.50f, h * 0.70f)
        quadraticTo(w * 0.38f, h * 0.69f, w * 0.30f, h * 0.68f)
    }
    drawPath(loop, tint, style = stroke)

    // Small lasso knot ring + tail
    drawCircle(
        color = tint,
        radius = w * 0.065f,
        center = Offset(w * 0.31f, h * 0.69f),
        style = Stroke(width = sw)
    )
    val tail = Path().apply {
        moveTo(w * 0.27f, h * 0.74f)
        quadraticTo(w * 0.20f, h * 0.83f, w * 0.34f, h * 0.86f)
    }
    drawPath(tail, tint, style = stroke)
}

private fun DrawScope.drawSelectRect(w: Float, h: Float, tint: Color, stroke: Stroke, sw: Float) {
    // Dashed selection marquee corners + crisp pointer cursor arrow at bottom-right
    val l = w * 0.16f
    val t = h * 0.16f
    val r = w * 0.78f
    val b = h * 0.76f
    val arm = w * 0.14f

    // Top-left corner
    val tl = Path().apply {
        moveTo(l, t + arm)
        lineTo(l, t + arm * 0.4f)
        quadraticTo(l, t, l + arm * 0.4f, t)
        lineTo(l + arm, t)
    }
    drawPath(tl, tint, style = stroke)

    // Top dash
    drawLine(tint, Offset(w * 0.42f, t), Offset(w * 0.54f, t), sw, StrokeCap.Round)

    // Top-right corner
    val tr = Path().apply {
        moveTo(r - arm, t)
        lineTo(r - arm * 0.4f, t)
        quadraticTo(r, t, r, t + arm * 0.4f)
        lineTo(r, t + arm)
    }
    drawPath(tr, tint, style = stroke)

    // Left dash
    drawLine(tint, Offset(l, h * 0.41f), Offset(l, h * 0.53f), sw, StrokeCap.Round)

    // Bottom-left corner
    val bl = Path().apply {
        moveTo(l, b - arm)
        lineTo(l, b - arm * 0.4f)
        quadraticTo(l, b, l + arm * 0.4f, b)
        lineTo(l + arm, b)
    }
    drawPath(bl, tint, style = stroke)

    // Selection cursor arrow at bottom-right
    val cursor = Path().apply {
        moveTo(w * 0.53f, h * 0.50f)
        lineTo(w * 0.57f, h * 0.85f)
        lineTo(w * 0.67f, h * 0.74f)
        lineTo(w * 0.78f, h * 0.86f)
        lineTo(w * 0.84f, h * 0.80f)
        lineTo(w * 0.73f, h * 0.68f)
        lineTo(w * 0.86f, h * 0.63f)
        close()
    }
    drawPath(cursor, tint, style = stroke)
}

private fun DrawScope.drawStar(w: Float, h: Float, tint: Color, stroke: Stroke, filled: Boolean) {
    val cx = w * 0.50f
    val cy = h * 0.52f
    val outerR = w * 0.35f
    val innerR = w * 0.16f
    val path = Path()
    for (i in 0 until 10) {
        val angleDeg = -90.0 + i * 36.0
        val rad = Math.toRadians(angleDeg)
        val r = if (i % 2 == 0) outerR else innerR
        val x = cx + (cos(rad) * r).toFloat()
        val y = cy + (sin(rad) * r).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    if (filled) {
        drawPath(path, tint.copy(alpha = 0.28f))
    }
    drawPath(path, tint, style = stroke)
}

private fun DrawScope.drawSliders(w: Float, h: Float, tint: Color, stroke: Stroke, sw: Float) {
    val y1 = h * 0.32f
    val y2 = h * 0.68f
    drawLine(tint, Offset(w * 0.18f, y1), Offset(w * 0.44f, y1), sw, StrokeCap.Round)
    drawLine(tint, Offset(w * 0.64f, y1), Offset(w * 0.82f, y1), sw, StrokeCap.Round)
    drawCircle(tint, radius = w * 0.09f, center = Offset(w * 0.54f, y1), style = stroke)

    drawLine(tint, Offset(w * 0.18f, y2), Offset(w * 0.34f, y2), sw, StrokeCap.Round)
    drawLine(tint, Offset(w * 0.54f, y2), Offset(w * 0.82f, y2), sw, StrokeCap.Round)
    drawCircle(tint, radius = w * 0.09f, center = Offset(w * 0.44f, y2), style = stroke)
}

private fun DrawScope.drawFolderOutlinePath(w: Float, h: Float): Path {
    return Path().apply {
        moveTo(w * 0.14f, h * 0.30f)
        quadraticTo(w * 0.14f, h * 0.21f, w * 0.23f, h * 0.21f)
        lineTo(w * 0.39f, h * 0.21f)
        lineTo(w * 0.47f, h * 0.31f)
        lineTo(w * 0.77f, h * 0.31f)
        quadraticTo(w * 0.86f, h * 0.31f, w * 0.86f, h * 0.40f)
        lineTo(w * 0.86f, h * 0.72f)
        quadraticTo(w * 0.86f, h * 0.81f, w * 0.77f, h * 0.81f)
        lineTo(w * 0.23f, h * 0.81f)
        quadraticTo(w * 0.14f, h * 0.81f, w * 0.14f, h * 0.72f)
        close()
    }
}

private fun DrawScope.drawFolder(w: Float, h: Float, tint: Color, stroke: Stroke) {
    drawPath(drawFolderOutlinePath(w, h), tint, style = stroke)
}

private fun DrawScope.drawFolderPlus(w: Float, h: Float, tint: Color, stroke: Stroke, sw: Float) {
    drawPath(drawFolderOutlinePath(w, h), tint, style = stroke)
    drawLine(tint, Offset(w * 0.50f, h * 0.45f), Offset(w * 0.50f, h * 0.67f), sw, StrokeCap.Round)
    drawLine(tint, Offset(w * 0.39f, h * 0.56f), Offset(w * 0.61f, h * 0.56f), sw, StrokeCap.Round)
}

private fun DrawScope.drawFolderMove(w: Float, h: Float, tint: Color, stroke: Stroke, sw: Float) {
    drawPath(drawFolderOutlinePath(w, h), tint, style = stroke)
    drawLine(tint, Offset(w * 0.36f, h * 0.56f), Offset(w * 0.63f, h * 0.56f), sw, StrokeCap.Round)
    val tip = Path().apply {
        moveTo(w * 0.53f, h * 0.46f)
        lineTo(w * 0.64f, h * 0.56f)
        lineTo(w * 0.53f, h * 0.66f)
    }
    drawPath(tip, tint, style = stroke)
}

private fun DrawScope.drawChevronRight(w: Float, h: Float, tint: Color, stroke: Stroke) {
    val path = Path().apply {
        moveTo(w * 0.38f, h * 0.24f)
        lineTo(w * 0.64f, h * 0.50f)
        lineTo(w * 0.38f, h * 0.76f)
    }
    drawPath(path, tint, style = stroke)
}

private fun DrawScope.drawCopy(w: Float, h: Float, tint: Color, stroke: Stroke) {
    drawRoundRect(
        color = tint,
        topLeft = Offset(w * 0.32f, h * 0.30f),
        size = Size(w * 0.48f, h * 0.52f),
        cornerRadius = CornerRadius(w * 0.09f, w * 0.09f),
        style = stroke
    )
    val backSheet = Path().apply {
        moveTo(w * 0.64f, h * 0.24f)
        lineTo(w * 0.64f, h * 0.22f)
        quadraticTo(w * 0.64f, h * 0.16f, w * 0.56f, h * 0.16f)
        lineTo(w * 0.28f, h * 0.16f)
        quadraticTo(w * 0.20f, h * 0.16f, w * 0.20f, h * 0.24f)
        lineTo(w * 0.20f, h * 0.64f)
        quadraticTo(w * 0.20f, h * 0.70f, w * 0.26f, h * 0.70f)
    }
    drawPath(backSheet, tint, style = stroke)
}

private fun DrawScope.drawShapesCluster(w: Float, h: Float, tint: Color, stroke: Stroke) {
    // Interlocking geometric square + circle icon for the Shapes tool
    drawRoundRect(
        color = tint,
        topLeft = Offset(w * 0.16f, h * 0.18f),
        size = Size(w * 0.44f, h * 0.44f),
        cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
        style = stroke
    )
    drawCircle(
        color = tint,
        radius = w * 0.23f,
        center = Offset(w * 0.62f, h * 0.62f),
        style = stroke
    )
}

private fun DrawScope.drawShapeRect(w: Float, h: Float, tint: Color, stroke: Stroke) {
    drawRoundRect(
        color = tint,
        topLeft = Offset(w * 0.16f, h * 0.22f),
        size = Size(w * 0.68f, h * 0.56f),
        cornerRadius = CornerRadius(w * 0.03f, w * 0.03f),
        style = stroke
    )
}

private fun DrawScope.drawShapeRounded(w: Float, h: Float, tint: Color, stroke: Stroke) {
    drawRoundRect(
        color = tint,
        topLeft = Offset(w * 0.16f, h * 0.22f),
        size = Size(w * 0.68f, h * 0.56f),
        cornerRadius = CornerRadius(w * 0.18f, w * 0.18f),
        style = stroke
    )
}

private fun DrawScope.drawShapeCircle(w: Float, h: Float, tint: Color, stroke: Stroke) {
    drawCircle(
        color = tint,
        radius = w * 0.32f,
        center = Offset(w * 0.50f, h * 0.50f),
        style = stroke
    )
}

private fun DrawScope.drawShapeDiamond(w: Float, h: Float, tint: Color, stroke: Stroke) {
    val path = Path().apply {
        moveTo(w * 0.50f, h * 0.15f)
        lineTo(w * 0.85f, h * 0.50f)
        lineTo(w * 0.50f, h * 0.85f)
        lineTo(w * 0.15f, h * 0.50f)
        close()
    }
    drawPath(path, tint, style = stroke)
}

private fun DrawScope.drawShapeTriangle(w: Float, h: Float, tint: Color, stroke: Stroke) {
    val path = Path().apply {
        moveTo(w * 0.50f, h * 0.17f)
        lineTo(w * 0.85f, h * 0.80f)
        lineTo(w * 0.15f, h * 0.80f)
        close()
    }
    drawPath(path, tint, style = stroke)
}

private fun DrawScope.drawMenu(w: Float, h: Float, tint: Color, stroke: Stroke) {
    val rows = floatArrayOf(0.28f, 0.50f, 0.72f)
    for (ry in rows) {
        drawLine(
            color = tint,
            start = Offset(w * 0.18f, h * ry),
            end = Offset(w * 0.82f, h * ry),
            strokeWidth = stroke.width,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawHome(w: Float, h: Float, tint: Color, stroke: Stroke) {
    // Filled-style rounded house with arched doorway cutout (matching breadcrumb home icon)
    val house = Path().apply {
        moveTo(w * 0.50f, h * 0.16f)
        lineTo(w * 0.84f, h * 0.45f)
        lineTo(w * 0.84f, h * 0.78f)
        quadraticTo(w * 0.84f, h * 0.85f, w * 0.76f, h * 0.85f)
        lineTo(w * 0.60f, h * 0.85f)
        lineTo(w * 0.60f, h * 0.60f)
        quadraticTo(w * 0.60f, h * 0.52f, w * 0.50f, h * 0.52f)
        quadraticTo(w * 0.40f, h * 0.52f, w * 0.40f, h * 0.60f)
        lineTo(w * 0.40f, h * 0.85f)
        lineTo(w * 0.24f, h * 0.85f)
        quadraticTo(w * 0.16f, h * 0.85f, w * 0.16f, h * 0.78f)
        lineTo(w * 0.16f, h * 0.45f)
        close()
    }
    drawPath(house, tint)
    drawPath(house, tint, style = Stroke(width = stroke.width * 0.65f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun DrawScope.drawNotebook(w: Float, h: Float, tint: Color, stroke: Stroke) {
    // Solid/crisp rounded notebook icon with left-edge ring notches ("All slates")
    drawRoundRect(
        color = tint,
        topLeft = Offset(w * 0.24f, h * 0.15f),
        size = Size(w * 0.56f, h * 0.70f),
        cornerRadius = CornerRadius(w * 0.12f, w * 0.12f),
        style = stroke
    )
    val ticks = floatArrayOf(0.32f, 0.50f, 0.68f)
    for (ty in ticks) {
        drawLine(
            color = tint,
            start = Offset(w * 0.16f, h * ty),
            end = Offset(w * 0.30f, h * ty),
            strokeWidth = stroke.width,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawFolderFilled(w: Float, h: Float, tint: Color) {
    val path = Path().apply {
        moveTo(w * 0.14f, h * 0.30f)
        quadraticTo(w * 0.14f, h * 0.22f, w * 0.22f, h * 0.22f)
        lineTo(w * 0.41f, h * 0.22f)
        lineTo(w * 0.49f, h * 0.32f)
        lineTo(w * 0.78f, h * 0.32f)
        quadraticTo(w * 0.86f, h * 0.32f, w * 0.86f, h * 0.40f)
        lineTo(w * 0.86f, h * 0.73f)
        quadraticTo(w * 0.86f, h * 0.81f, w * 0.78f, h * 0.81f)
        lineTo(w * 0.22f, h * 0.81f)
        quadraticTo(w * 0.14f, h * 0.81f, w * 0.14f, h * 0.73f)
        close()
    }
    drawPath(path, tint)
}

private fun DrawScope.drawFoldersStack(w: Float, h: Float, tint: Color, stroke: Stroke) {
    // Folder outline with downward chevron inside (matching "Folders" section header)
    val folderPath = Path().apply {
        moveTo(w * 0.14f, h * 0.30f)
        quadraticTo(w * 0.14f, h * 0.22f, w * 0.22f, h * 0.22f)
        lineTo(w * 0.41f, h * 0.22f)
        lineTo(w * 0.49f, h * 0.32f)
        lineTo(w * 0.78f, h * 0.32f)
        quadraticTo(w * 0.86f, h * 0.32f, w * 0.86f, h * 0.40f)
        lineTo(w * 0.86f, h * 0.73f)
        quadraticTo(w * 0.86f, h * 0.81f, w * 0.78f, h * 0.81f)
        lineTo(w * 0.22f, h * 0.81f)
        quadraticTo(w * 0.14f, h * 0.81f, w * 0.14f, h * 0.73f)
        close()
    }
    drawPath(folderPath, tint, style = stroke)
    val innerChevron = Path().apply {
        moveTo(w * 0.38f, h * 0.52f)
        lineTo(w * 0.50f, h * 0.64f)
        lineTo(w * 0.62f, h * 0.52f)
    }
    drawPath(innerChevron, tint, style = stroke)
}

private fun DrawScope.drawChevronDown(w: Float, h: Float, tint: Color, stroke: Stroke) {
    val path = Path().apply {
        moveTo(w * 0.27f, h * 0.38f)
        lineTo(w * 0.50f, h * 0.62f)
        lineTo(w * 0.73f, h * 0.38f)
    }
    drawPath(path, tint, style = stroke)
}

private fun DrawScope.drawTemplateIcon(w: Float, h: Float, tint: Color, stroke: Stroke) {
    // Crisp note page outline with Cornell/grid guide lines inside
    drawRoundRect(
        color = tint,
        topLeft = Offset(w * 0.18f, h * 0.14f),
        size = Size(w * 0.64f, h * 0.72f),
        cornerRadius = CornerRadius(w * 0.11f, w * 0.11f),
        style = stroke
    )
    // Header horizontal rule
    drawLine(
        color = tint,
        start = Offset(w * 0.19f, h * 0.33f),
        end = Offset(w * 0.81f, h * 0.33f),
        strokeWidth = stroke.width * 0.90f,
        cap = StrokeCap.Round
    )
    // Left margin / cue vertical divider
    drawLine(
        color = tint,
        start = Offset(w * 0.38f, h * 0.33f),
        end = Offset(w * 0.38f, h * 0.85f),
        strokeWidth = stroke.width * 0.85f,
        cap = StrokeCap.Round
    )
    // Subtle ruled lines on right side
    drawLine(
        color = tint,
        start = Offset(w * 0.47f, h * 0.50f),
        end = Offset(w * 0.72f, h * 0.50f),
        strokeWidth = stroke.width * 0.85f,
        cap = StrokeCap.Round
    )
    drawLine(
        color = tint,
        start = Offset(w * 0.47f, h * 0.67f),
        end = Offset(w * 0.72f, h * 0.67f),
        strokeWidth = stroke.width * 0.85f,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawLockHorizontal(w: Float, h: Float, tint: Color, stroke: Stroke) {
    // Horizontal axis arrows + center vertical lock bar
    drawLine(
        color = tint,
        start = Offset(w * 0.14f, h * 0.50f),
        end = Offset(w * 0.37f, h * 0.50f),
        strokeWidth = stroke.width,
        cap = StrokeCap.Round
    )
    val leftHead = Path().apply {
        moveTo(w * 0.26f, h * 0.36f)
        lineTo(w * 0.13f, h * 0.50f)
        lineTo(w * 0.26f, h * 0.64f)
    }
    drawPath(leftHead, tint, style = stroke)

    drawLine(
        color = tint,
        start = Offset(w * 0.63f, h * 0.50f),
        end = Offset(w * 0.86f, h * 0.50f),
        strokeWidth = stroke.width,
        cap = StrokeCap.Round
    )
    val rightHead = Path().apply {
        moveTo(w * 0.74f, h * 0.36f)
        lineTo(w * 0.87f, h * 0.50f)
        lineTo(w * 0.74f, h * 0.64f)
    }
    drawPath(rightHead, tint, style = stroke)

    // Center padlock body
    drawRoundRect(
        color = tint,
        topLeft = Offset(w * 0.40f, h * 0.44f),
        size = Size(w * 0.20f, h * 0.22f),
        cornerRadius = CornerRadius(w * 0.04f, w * 0.04f),
        style = stroke
    )
    val shackle = Path().apply {
        moveTo(w * 0.44f, h * 0.44f)
        lineTo(w * 0.44f, h * 0.36f)
        quadraticTo(w * 0.50f, h * 0.28f, w * 0.56f, h * 0.36f)
        lineTo(w * 0.56f, h * 0.44f)
    }
    drawPath(shackle, tint, style = stroke)
}

private fun DrawScope.drawLockVertical(w: Float, h: Float, tint: Color, stroke: Stroke) {
    // Vertical axis arrows + center padlock
    drawLine(
        color = tint,
        start = Offset(w * 0.50f, h * 0.13f),
        end = Offset(w * 0.50f, h * 0.33f),
        strokeWidth = stroke.width,
        cap = StrokeCap.Round
    )
    val topHead = Path().apply {
        moveTo(w * 0.36f, h * 0.25f)
        lineTo(w * 0.50f, h * 0.12f)
        lineTo(w * 0.64f, h * 0.25f)
    }
    drawPath(topHead, tint, style = stroke)

    drawLine(
        color = tint,
        start = Offset(w * 0.50f, h * 0.69f),
        end = Offset(w * 0.50f, h * 0.87f),
        strokeWidth = stroke.width,
        cap = StrokeCap.Round
    )
    val bottomHead = Path().apply {
        moveTo(w * 0.36f, h * 0.75f)
        lineTo(w * 0.50f, h * 0.88f)
        lineTo(w * 0.64f, h * 0.75f)
    }
    drawPath(bottomHead, tint, style = stroke)

    // Center padlock body
    drawRoundRect(
        color = tint,
        topLeft = Offset(w * 0.39f, h * 0.45f),
        size = Size(w * 0.22f, h * 0.19f),
        cornerRadius = CornerRadius(w * 0.04f, w * 0.04f),
        style = stroke
    )
    val shackle = Path().apply {
        moveTo(w * 0.44f, h * 0.45f)
        lineTo(w * 0.44f, h * 0.39f)
        quadraticTo(w * 0.50f, h * 0.33f, w * 0.56f, h * 0.39f)
        lineTo(w * 0.56f, h * 0.45f)
    }
    drawPath(shackle, tint, style = stroke)
}

private fun DrawScope.drawPadlockClosed(w: Float, h: Float, tint: Color, stroke: Stroke) {
    drawRoundRect(
        color = tint,
        topLeft = Offset(w * 0.23f, h * 0.44f),
        size = Size(w * 0.54f, h * 0.40f),
        cornerRadius = CornerRadius(w * 0.10f, w * 0.10f),
        style = stroke
    )
    val shackle = Path().apply {
        moveTo(w * 0.33f, h * 0.44f)
        lineTo(w * 0.33f, h * 0.31f)
        quadraticTo(w * 0.33f, h * 0.16f, w * 0.50f, h * 0.16f)
        quadraticTo(w * 0.67f, h * 0.16f, w * 0.67f, h * 0.31f)
        lineTo(w * 0.67f, h * 0.44f)
    }
    drawPath(shackle, tint, style = stroke)
    drawLine(
        color = tint,
        start = Offset(w * 0.50f, h * 0.59f),
        end = Offset(w * 0.50f, h * 0.69f),
        strokeWidth = stroke.width * 1.1f,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawPadlockOpen(w: Float, h: Float, tint: Color, stroke: Stroke) {
    drawRoundRect(
        color = tint,
        topLeft = Offset(w * 0.23f, h * 0.46f),
        size = Size(w * 0.54f, h * 0.38f),
        cornerRadius = CornerRadius(w * 0.10f, w * 0.10f),
        style = stroke
    )
    val shackle = Path().apply {
        moveTo(w * 0.34f, h * 0.46f)
        lineTo(w * 0.34f, h * 0.30f)
        quadraticTo(w * 0.34f, h * 0.15f, w * 0.52f, h * 0.15f)
        quadraticTo(w * 0.69f, h * 0.15f, w * 0.70f, h * 0.29f)
    }
    drawPath(shackle, tint, style = stroke)
    drawCircle(
        color = tint,
        radius = stroke.width * 0.72f,
        center = Offset(w * 0.50f, h * 0.65f)
    )
}

private fun DrawScope.drawFileSlate(w: Float, h: Float, tint: Color, stroke: Stroke) {
    val page = Path().apply {
        moveTo(w * 0.24f, h * 0.16f)
        lineTo(w * 0.58f, h * 0.16f)
        lineTo(w * 0.76f, h * 0.34f)
        lineTo(w * 0.76f, h * 0.84f)
        lineTo(w * 0.24f, h * 0.84f)
        close()
    }
    drawPath(page, tint, style = stroke)
    val fold = Path().apply {
        moveTo(w * 0.57f, h * 0.16f)
        lineTo(w * 0.57f, h * 0.34f)
        lineTo(w * 0.76f, h * 0.34f)
    }
    drawPath(fold, tint, style = stroke)
    // Signature ink wave inside the .slate file icon
    val wave = Path().apply {
        moveTo(w * 0.34f, h * 0.62f)
        quadraticTo(w * 0.44f, h * 0.47f, w * 0.52f, h * 0.58f)
        quadraticTo(w * 0.60f, h * 0.69f, w * 0.66f, h * 0.52f)
    }
    drawPath(wave, tint, style = stroke)
}

private fun DrawScope.drawPdfDoc(w: Float, h: Float, tint: Color, stroke: Stroke) {
    val page = Path().apply {
        moveTo(w * 0.24f, h * 0.15f)
        lineTo(w * 0.58f, h * 0.15f)
        lineTo(w * 0.76f, h * 0.33f)
        lineTo(w * 0.76f, h * 0.85f)
        lineTo(w * 0.24f, h * 0.85f)
        close()
    }
    drawPath(page, tint, style = stroke)
    val fold = Path().apply {
        moveTo(w * 0.57f, h * 0.15f)
        lineTo(w * 0.57f, h * 0.33f)
        lineTo(w * 0.76f, h * 0.33f)
    }
    drawPath(fold, tint, style = stroke)
    // A4 ruled lines indicator inside PDF page
    drawLine(
        color = tint,
        start = Offset(w * 0.35f, h * 0.48f),
        end = Offset(w * 0.65f, h * 0.48f),
        strokeWidth = stroke.width * 0.9f,
        cap = StrokeCap.Round
    )
    drawLine(
        color = tint,
        start = Offset(w * 0.35f, h * 0.60f),
        end = Offset(w * 0.65f, h * 0.60f),
        strokeWidth = stroke.width * 0.9f,
        cap = StrokeCap.Round
    )
    drawLine(
        color = tint,
        start = Offset(w * 0.35f, h * 0.72f),
        end = Offset(w * 0.54f, h * 0.72f),
        strokeWidth = stroke.width * 0.9f,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawChainLink(w: Float, h: Float, tint: Color, stroke: Stroke) {
    val leftLoop = Path().apply {
        moveTo(w * 0.44f, h * 0.62f)
        lineTo(w * 0.34f, h * 0.72f)
        quadraticTo(w * 0.22f, h * 0.84f, w * 0.16f, h * 0.72f)
        quadraticTo(w * 0.10f, h * 0.60f, w * 0.22f, h * 0.48f)
        lineTo(w * 0.34f, h * 0.36f)
        quadraticTo(w * 0.44f, h * 0.26f, w * 0.54f, h * 0.36f)
    }
    drawPath(leftLoop, tint, style = stroke)

    val rightLoop = Path().apply {
        moveTo(w * 0.56f, h * 0.38f)
        lineTo(w * 0.66f, h * 0.28f)
        quadraticTo(w * 0.78f, h * 0.16f, w * 0.84f, h * 0.28f)
        quadraticTo(w * 0.90f, h * 0.40f, w * 0.78f, h * 0.52f)
        lineTo(w * 0.66f, h * 0.64f)
        quadraticTo(w * 0.56f, h * 0.74f, w * 0.46f, h * 0.64f)
    }
    drawPath(rightLoop, tint, style = stroke)

    drawLine(
        color = tint,
        start = Offset(w * 0.39f, h * 0.61f),
        end = Offset(w * 0.61f, h * 0.39f),
        strokeWidth = stroke.width,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawSPenButton(w: Float, h: Float, tint: Color, stroke: Stroke) {
    // Sleek tilted stylus body
    val body = Path().apply {
        moveTo(w * 0.16f, h * 0.84f)
        lineTo(w * 0.24f, h * 0.62f)
        lineTo(w * 0.68f, h * 0.18f)
        quadraticTo(w * 0.76f, h * 0.12f, w * 0.84f, h * 0.20f)
        quadraticTo(w * 0.90f, h * 0.28f, w * 0.82f, h * 0.36f)
        lineTo(w * 0.38f, h * 0.80f)
        close()
    }
    drawPath(body, tint, style = stroke)

    // Raised S-Pen side button pill along the upper edge of the barrel
    drawLine(
        color = tint,
        start = Offset(w * 0.43f, h * 0.34f),
        end = Offset(w * 0.56f, h * 0.21f),
        strokeWidth = stroke.width * 1.35f,
        cap = StrokeCap.Round
    )

    // Subtle dashed erase indicator line beneath the stylus tip
    drawLine(
        color = tint,
        start = Offset(w * 0.44f, h * 0.84f),
        end = Offset(w * 0.80f, h * 0.84f),
        strokeWidth = stroke.width * 0.95f,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawFountainPen(w: Float, h: Float, tint: Color, stroke: Stroke) {
    // Upper fountain barrel collar
    val collar = Path().apply {
        moveTo(w * 0.56f, h * 0.22f)
        lineTo(w * 0.72f, h * 0.16f)
        lineTo(w * 0.84f, h * 0.28f)
        lineTo(w * 0.78f, h * 0.44f)
        close()
    }
    drawPath(collar, tint, style = stroke)

    // Classic diamond fountain nib tapering to fine split point
    val nib = Path().apply {
        moveTo(w * 0.56f, h * 0.22f)
        lineTo(w * 0.32f, h * 0.36f)
        lineTo(w * 0.17f, h * 0.83f)
        lineTo(w * 0.64f, h * 0.68f)
        lineTo(w * 0.78f, h * 0.44f)
        close()
    }
    drawPath(nib, tint, style = stroke)

    // Central capillary slit from nib tip to breather hole
    drawLine(
        color = tint,
        start = Offset(w * 0.19f, h * 0.81f),
        end = Offset(w * 0.43f, h * 0.57f),
        strokeWidth = stroke.width * 0.88f,
        cap = StrokeCap.Round
    )

    // Classic circular breather hole
    drawCircle(
        color = tint,
        radius = w * 0.055f,
        center = Offset(w * 0.48f, h * 0.52f),
        style = Stroke(width = stroke.width * 0.88f)
    )
}

private fun DrawScope.drawBrushPen(w: Float, h: Float, tint: Color, stroke: Stroke) {
    // Sleek brush handle & metal ferrule
    val handle = Path().apply {
        moveTo(w * 0.46f, h * 0.38f)
        lineTo(w * 0.73f, h * 0.15f)
        quadraticTo(w * 0.82f, h * 0.12f, w * 0.86f, h * 0.20f)
        quadraticTo(w * 0.88f, h * 0.28f, w * 0.82f, h * 0.34f)
        lineTo(w * 0.60f, h * 0.54f)
        close()
    }
    drawPath(handle, tint, style = stroke)

    // Ferrule ring accent
    drawLine(
        color = tint,
        start = Offset(w * 0.52f, h * 0.33f),
        end = Offset(w * 0.66f, h * 0.47f),
        strokeWidth = stroke.width * 0.88f,
        cap = StrokeCap.Round
    )

    // Soft flexible S-tapered calligraphy brush bristles
    val brushTip = Path().apply {
        moveTo(w * 0.46f, h * 0.38f)
        quadraticTo(w * 0.26f, h * 0.49f, w * 0.25f, h * 0.69f)
        quadraticTo(w * 0.24f, h * 0.80f, w * 0.15f, h * 0.85f)
        quadraticTo(w * 0.36f, h * 0.84f, w * 0.50f, h * 0.70f)
        quadraticTo(w * 0.60f, h * 0.61f, w * 0.60f, h * 0.54f)
        close()
    }
    drawPath(brushTip, tint, style = stroke)
}

private fun DrawScope.drawPencil(w: Float, h: Float, tint: Color, stroke: Stroke) {
    // Hexagonal pencil body + sharpened wood cone
    val body = Path().apply {
        moveTo(w * 0.17f, h * 0.83f)
        lineTo(w * 0.26f, h * 0.56f)
        lineTo(w * 0.65f, h * 0.17f)
        lineTo(w * 0.83f, h * 0.35f)
        lineTo(w * 0.44f, h * 0.74f)
        close()
    }
    drawPath(body, tint, style = stroke)

    // Sharpened wood cone collar
    val collar = Path().apply {
        moveTo(w * 0.26f, h * 0.56f)
        quadraticTo(w * 0.35f, h * 0.60f, w * 0.44f, h * 0.74f)
    }
    drawPath(collar, tint, style = stroke)

    // Central hexagonal facet ridge along barrel
    drawLine(
        color = tint,
        start = Offset(w * 0.36f, h * 0.64f),
        end = Offset(w * 0.72f, h * 0.28f),
        strokeWidth = stroke.width * 0.82f,
        cap = StrokeCap.Round
    )

    // Eraser ferrule band near top
    drawLine(
        color = tint,
        start = Offset(w * 0.57f, h * 0.25f),
        end = Offset(w * 0.75f, h * 0.43f),
        strokeWidth = stroke.width * 0.90f,
        cap = StrokeCap.Round
    )

    // Filled graphite lead tip
    val lead = Path().apply {
        moveTo(w * 0.17f, h * 0.83f)
        lineTo(w * 0.22f, h * 0.69f)
        lineTo(w * 0.31f, h * 0.78f)
        close()
    }
    drawPath(lead, tint)
}

private fun DrawScope.drawMarkerPen(w: Float, h: Float, tint: Color, stroke: Stroke) {
    // Broad bold marker barrel
    val barrel = Path().apply {
        moveTo(w * 0.31f, h * 0.56f)
        lineTo(w * 0.62f, h * 0.16f)
        lineTo(w * 0.85f, h * 0.36f)
        lineTo(w * 0.52f, h * 0.73f)
        close()
    }
    drawPath(barrel, tint, style = stroke)

    // Barrel cap seam
    drawLine(
        color = tint,
        start = Offset(w * 0.48f, h * 0.34f),
        end = Offset(w * 0.70f, h * 0.53f),
        strokeWidth = stroke.width * 0.9f,
        cap = StrokeCap.Round
    )

    // Broad flat-tip angled marker nib (filled accent + outline)
    val flatTip = Path().apply {
        moveTo(w * 0.31f, h * 0.56f)
        lineTo(w * 0.17f, h * 0.75f)
        lineTo(w * 0.35f, h * 0.81f)
        lineTo(w * 0.52f, h * 0.73f)
        close()
    }
    drawPath(flatTip, tint.copy(alpha = 0.24f))
    drawPath(flatTip, tint, style = stroke)

    // Bold flat-tip underline stroke
    drawLine(
        color = tint,
        start = Offset(w * 0.18f, h * 0.87f),
        end = Offset(w * 0.66f, h * 0.87f),
        strokeWidth = stroke.width * 1.35f,
        cap = StrokeCap.Square
    )
}

private fun DrawScope.drawNoteTextDoc(w: Float, h: Float, tint: Color, stroke: Stroke) {
    drawRoundRect(
        color = tint,
        topLeft = Offset(w * 0.20f, h * 0.14f),
        size = Size(w * 0.60f, h * 0.72f),
        cornerRadius = CornerRadius(w * 0.12f, w * 0.12f),
        style = stroke
    )
    drawLine(
        color = tint,
        start = Offset(w * 0.34f, h * 0.34f),
        end = Offset(w * 0.66f, h * 0.34f),
        strokeWidth = stroke.width,
        cap = StrokeCap.Round
    )
    drawLine(
        color = tint,
        start = Offset(w * 0.34f, h * 0.50f),
        end = Offset(w * 0.66f, h * 0.50f),
        strokeWidth = stroke.width,
        cap = StrokeCap.Round
    )
    drawLine(
        color = tint,
        start = Offset(w * 0.34f, h * 0.66f),
        end = Offset(w * 0.54f, h * 0.66f),
        strokeWidth = stroke.width,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawEye(w: Float, h: Float, tint: Color, stroke: Stroke) {
    val topArc = Path().apply {
        moveTo(w * 0.12f, h * 0.50f)
        quadraticTo(w * 0.50f, h * 0.16f, w * 0.88f, h * 0.50f)
        quadraticTo(w * 0.50f, h * 0.84f, w * 0.12f, h * 0.50f)
        close()
    }
    drawPath(topArc, tint, style = stroke)
    drawCircle(
        color = tint,
        radius = w * 0.12f,
        center = Offset(w * 0.50f, h * 0.50f),
        style = stroke
    )
}

private fun DrawScope.drawListBullet(w: Float, h: Float, tint: Color, stroke: Stroke) {
    val rows = floatArrayOf(0.28f, 0.50f, 0.72f)
    for (ry in rows) {
        drawCircle(
            color = tint,
            radius = stroke.width * 0.9f,
            center = Offset(w * 0.22f, h * ry)
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.37f, h * ry),
            end = Offset(w * 0.82f, h * ry),
            strokeWidth = stroke.width,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawCheckSquare(w: Float, h: Float, tint: Color, stroke: Stroke) {
    drawRoundRect(
        color = tint,
        topLeft = Offset(w * 0.17f, h * 0.17f),
        size = Size(w * 0.66f, h * 0.66f),
        cornerRadius = CornerRadius(w * 0.14f, w * 0.14f),
        style = stroke
    )
    val check = Path().apply {
        moveTo(w * 0.32f, h * 0.52f)
        lineTo(w * 0.46f, h * 0.65f)
        lineTo(w * 0.69f, h * 0.36f)
    }
    drawPath(check, tint, style = stroke)
}

private fun DrawScope.drawHeadingH(w: Float, h: Float, tint: Color, stroke: Stroke) {
    drawLine(
        color = tint,
        start = Offset(w * 0.28f, h * 0.22f),
        end = Offset(w * 0.28f, h * 0.78f),
        strokeWidth = stroke.width * 1.1f,
        cap = StrokeCap.Round
    )
    drawLine(
        color = tint,
        start = Offset(w * 0.72f, h * 0.22f),
        end = Offset(w * 0.72f, h * 0.78f),
        strokeWidth = stroke.width * 1.1f,
        cap = StrokeCap.Round
    )
    drawLine(
        color = tint,
        start = Offset(w * 0.28f, h * 0.50f),
        end = Offset(w * 0.72f, h * 0.50f),
        strokeWidth = stroke.width * 1.1f,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawMoreVert(w: Float, h: Float, tint: Color, sw: Float) {
    val r = (w * 0.075f).coerceAtLeast(sw * 0.85f)
    val ys = floatArrayOf(0.24f, 0.50f, 0.76f)
    for (yRatio in ys) {
        drawCircle(
            color = tint,
            radius = r,
            center = Offset(w * 0.50f, h * yRatio)
        )
    }
}

private fun DrawScope.drawPalette(w: Float, h: Float, tint: Color, stroke: Stroke, sw: Float) {
    val body = Path().apply {
        moveTo(w * 0.50f, h * 0.14f)
        cubicTo(w * 0.24f, h * 0.14f, w * 0.14f, h * 0.34f, w * 0.14f, h * 0.52f)
        cubicTo(w * 0.14f, h * 0.74f, w * 0.30f, h * 0.86f, w * 0.46f, h * 0.86f)
        cubicTo(w * 0.53f, h * 0.86f, w * 0.57f, h * 0.81f, w * 0.57f, h * 0.75f)
        cubicTo(w * 0.57f, h * 0.72f, w * 0.55f, h * 0.69f, w * 0.54f, h * 0.67f)
        cubicTo(w * 0.53f, h * 0.64f, w * 0.56f, h * 0.60f, w * 0.61f, h * 0.60f)
        lineTo(w * 0.70f, h * 0.60f)
        cubicTo(w * 0.81f, h * 0.60f, w * 0.86f, h * 0.52f, w * 0.86f, h * 0.42f)
        cubicTo(w * 0.86f, h * 0.25f, w * 0.71f, h * 0.14f, w * 0.50f, h * 0.14f)
        close()
    }
    drawPath(body, tint, style = stroke)
    val dotR = (w * 0.055f).coerceAtLeast(sw * 0.65f)
    drawCircle(tint, radius = dotR, center = Offset(w * 0.34f, h * 0.44f))
    drawCircle(tint, radius = dotR, center = Offset(w * 0.46f, h * 0.31f))
    drawCircle(tint, radius = dotR, center = Offset(w * 0.65f, h * 0.34f))
    drawCircle(tint, radius = dotR, center = Offset(w * 0.36f, h * 0.64f))
}



