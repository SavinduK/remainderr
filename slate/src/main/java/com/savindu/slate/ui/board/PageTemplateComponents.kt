package com.savindu.slate.ui.board

import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint as AndroidPaint
import android.graphics.RectF as AndroidRectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.savindu.slate.R
import com.savindu.slate.model.PageTemplate
import com.savindu.slate.ui.components.SlateIconType
import com.savindu.slate.ui.components.SlateVectorIcon
import com.savindu.slate.ui.theme.LocalSlatePalette
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * World-space infinite & bounded renderers for [PageTemplate] across both interactive Compose Canvas
 * and Android Bitmap export / thumbnails.
 */
object PageTemplateRenderer {

    private const val RULED_STEP = 44f
    private const val GRID_STEP = 40f
    private const val DOT_STEP = 38f
    private const val CHECKLIST_STEP = 48f
    private const val SECTION_HEIGHT = 1120f

    fun DrawScope.drawComposePageTemplate(
        template: PageTemplate,
        zoomScale: Float,
        panOffset: Offset,
        isDarkCanvas: Boolean
    ) {
        if (template == PageTemplate.BLANK) return
        val s = zoomScale.coerceAtLeast(0.15f)
        val worldLeft = -panOffset.x / s
        val worldTop = -panOffset.y / s
        val worldRight = (size.width - panOffset.x) / s
        val worldBottom = (size.height - panOffset.y) / s
        if (!worldLeft.isFinite() || !worldTop.isFinite() || worldRight <= worldLeft || worldBottom <= worldTop) {
            return
        }

        val lineColor = if (isDarkCanvas) Color(0xFF94A3B8).copy(alpha = 0.16f) else Color(0xFF3B5278).copy(alpha = 0.17f)
        val majorLineColor = if (isDarkCanvas) Color(0xFF60A5FA).copy(alpha = 0.28f) else Color(0xFF2563EB).copy(alpha = 0.25f)
        val accentMarginColor = if (isDarkCanvas) Color(0xFFFB7185).copy(alpha = 0.34f) else Color(0xFFF43F5E).copy(alpha = 0.34f)
        val dotColor = if (isDarkCanvas) Color(0xFFCBD5E1).copy(alpha = 0.26f) else Color(0xFF334155).copy(alpha = 0.28f)

        val thinWorld = (1.15f / s).coerceIn(0.45f, 3.6f)
        val majorWorld = (1.85f / s).coerceIn(0.75f, 5.2f)

        withTransform({
            translate(panOffset.x, panOffset.y)
            scale(s, s, pivot = Offset.Zero)
        }) {
            when (template) {
                PageTemplate.BLANK -> Unit

                PageTemplate.RULED -> {
                    val step = if (RULED_STEP * s < 8f) RULED_STEP * 2f else RULED_STEP
                    val startRow = floor(worldTop / step).toLong()
                    val endRow = ceil(worldBottom / step).toLong()
                    val count = (endRow - startRow).coerceAtMost(350L)
                    for (i in 0..count) {
                        val y = (startRow + i) * step
                        drawLine(
                            color = lineColor,
                            start = Offset(worldLeft, y),
                            end = Offset(worldRight, y),
                            strokeWidth = thinWorld
                        )
                    }
                    // Classic vertical notebook left margin line at x = 104f
                    val marginX = 104f
                    if (marginX in (worldLeft - 20f)..(worldRight + 20f)) {
                        drawLine(
                            color = accentMarginColor,
                            start = Offset(marginX, worldTop),
                            end = Offset(marginX, worldBottom),
                            strokeWidth = majorWorld
                        )
                    }
                }

                PageTemplate.SQUARE_GRID -> {
                    val step = if (GRID_STEP * s < 8f) GRID_STEP * 2f else GRID_STEP
                    val startCol = floor(worldLeft / step).toLong()
                    val endCol = ceil(worldRight / step).toLong()
                    val colCount = (endCol - startCol).coerceAtMost(350L)
                    for (i in 0..colCount) {
                        val colIdx = startCol + i
                        val x = colIdx * step
                        val isMajor = colIdx % 5L == 0L
                        drawLine(
                            color = if (isMajor) majorLineColor else lineColor,
                            start = Offset(x, worldTop),
                            end = Offset(x, worldBottom),
                            strokeWidth = if (isMajor) majorWorld * 0.85f else thinWorld
                        )
                    }
                    val startRow = floor(worldTop / step).toLong()
                    val endRow = ceil(worldBottom / step).toLong()
                    val rowCount = (endRow - startRow).coerceAtMost(350L)
                    for (j in 0..rowCount) {
                        val rowIdx = startRow + j
                        val y = rowIdx * step
                        val isMajor = rowIdx % 5L == 0L
                        drawLine(
                            color = if (isMajor) majorLineColor else lineColor,
                            start = Offset(worldLeft, y),
                            end = Offset(worldRight, y),
                            strokeWidth = if (isMajor) majorWorld * 0.85f else thinWorld
                        )
                    }
                }

                PageTemplate.DOT_GRID -> {
                    val step = when {
                        DOT_STEP * s < 7f -> DOT_STEP * 4f
                        DOT_STEP * s < 13f -> DOT_STEP * 2f
                        else -> DOT_STEP
                    }
                    val dotRadius = (1.65f / s).coerceIn(0.9f, 3.8f)
                    val startCol = floor(worldLeft / step).toLong()
                    val endCol = ceil(worldRight / step).toLong()
                    val startRow = floor(worldTop / step).toLong()
                    val endRow = ceil(worldBottom / step).toLong()
                    val cols = (endCol - startCol).coerceAtMost(140L)
                    val rows = (endRow - startRow).coerceAtMost(180L)
                    for (r in 0..rows) {
                        val y = (startRow + r) * step
                        for (c in 0..cols) {
                            val x = (startCol + c) * step
                            drawCircle(
                                color = dotColor,
                                radius = dotRadius,
                                center = Offset(x, y)
                            )
                        }
                    }
                }

                PageTemplate.CORNELL -> {
                    val cueDividerX = 260f
                    val startPage = floor(worldTop / SECTION_HEIGHT).toLong()
                    val endPage = ceil(worldBottom / SECTION_HEIGHT).toLong()
                    val pageCount = (endPage - startPage).coerceAtMost(24L)

                    for (p in 0..pageCount) {
                        val pageTop = (startPage + p) * SECTION_HEIGHT
                        val headerBottom = pageTop + 104f
                        val summaryTop = pageTop + 920f
                        val pageBottom = pageTop + SECTION_HEIGHT

                        // Top header rule (Title / Topic / Date band)
                        if (headerBottom in (worldTop - 20f)..(worldBottom + 20f)) {
                            drawLine(
                                color = majorLineColor,
                                start = Offset(worldLeft, headerBottom),
                                end = Offset(worldRight, headerBottom),
                                strokeWidth = majorWorld
                            )
                        }

                        // Horizontal ruled note lines inside right note-taking zone
                        val noteLineStartX = max(worldLeft, cueDividerX)
                        if (worldRight > noteLineStartX) {
                            var y = headerBottom + 42f
                            while (y < summaryTop - 12f) {
                                if (y in worldTop..worldBottom) {
                                    drawLine(
                                        color = lineColor,
                                        start = Offset(noteLineStartX, y),
                                        end = Offset(worldRight, y),
                                        strokeWidth = thinWorld
                                    )
                                }
                                y += 42f
                            }
                        }

                        // Left Cue / Recall vertical divider
                        if (cueDividerX in (worldLeft - 20f)..(worldRight + 20f)) {
                            val segTop = max(worldTop, headerBottom)
                            val segBottom = kotlin.math.min(worldBottom, summaryTop)
                            if (segBottom > segTop) {
                                drawLine(
                                    color = accentMarginColor,
                                    start = Offset(cueDividerX, segTop),
                                    end = Offset(cueDividerX, segBottom),
                                    strokeWidth = majorWorld
                                )
                            }
                        }

                        // Summary top divider & summary ruled lines
                        if (summaryTop in (worldTop - 20f)..(worldBottom + 20f)) {
                            drawLine(
                                color = majorLineColor,
                                start = Offset(worldLeft, summaryTop),
                                end = Offset(worldRight, summaryTop),
                                strokeWidth = majorWorld
                            )
                        }
                        var sy = summaryTop + 44f
                        while (sy < pageBottom - 16f) {
                            if (sy in worldTop..worldBottom) {
                                drawLine(
                                    color = lineColor,
                                    start = Offset(worldLeft, sy),
                                    end = Offset(worldRight, sy),
                                    strokeWidth = thinWorld
                                )
                            }
                            sy += 44f
                        }

                        // Page section boundary rule
                        if (pageBottom in (worldTop - 20f)..(worldBottom + 20f)) {
                            drawLine(
                                color = majorLineColor.copy(alpha = majorLineColor.alpha * 1.25f),
                                start = Offset(worldLeft, pageBottom),
                                end = Offset(worldRight, pageBottom),
                                strokeWidth = majorWorld * 1.15f
                            )
                        }
                    }
                }

                PageTemplate.TWO_COLUMN -> {
                    val splitX = 520f
                    val startPage = floor(worldTop / SECTION_HEIGHT).toLong()
                    val endPage = ceil(worldBottom / SECTION_HEIGHT).toLong()
                    val pageCount = (endPage - startPage).coerceAtMost(24L)

                    for (p in 0..pageCount) {
                        val pageTop = (startPage + p) * SECTION_HEIGHT
                        val headerBottom = pageTop + 96f
                        val pageBottom = pageTop + SECTION_HEIGHT

                        if (headerBottom in (worldTop - 20f)..(worldBottom + 20f)) {
                            drawLine(
                                color = majorLineColor,
                                start = Offset(worldLeft, headerBottom),
                                end = Offset(worldRight, headerBottom),
                                strokeWidth = majorWorld
                            )
                        }

                        var y = headerBottom + RULED_STEP
                        while (y < pageBottom - 14f) {
                            if (y in worldTop..worldBottom) {
                                drawLine(
                                    color = lineColor,
                                    start = Offset(worldLeft, y),
                                    end = Offset(worldRight, y),
                                    strokeWidth = thinWorld
                                )
                            }
                            y += RULED_STEP
                        }

                        if (splitX in (worldLeft - 20f)..(worldRight + 20f)) {
                            val segTop = max(worldTop, headerBottom)
                            val segBottom = kotlin.math.min(worldBottom, pageBottom)
                            if (segBottom > segTop) {
                                drawLine(
                                    color = accentMarginColor,
                                    start = Offset(splitX, segTop),
                                    end = Offset(splitX, segBottom),
                                    strokeWidth = majorWorld
                                )
                            }
                        }

                        if (pageBottom in (worldTop - 20f)..(worldBottom + 20f)) {
                            drawLine(
                                color = majorLineColor,
                                start = Offset(worldLeft, pageBottom),
                                end = Offset(worldRight, pageBottom),
                                strokeWidth = majorWorld * 1.1f
                            )
                        }
                    }
                }

                PageTemplate.CHECKLIST -> {
                    val step = if (CHECKLIST_STEP * s < 9f) CHECKLIST_STEP * 2f else CHECKLIST_STEP
                    val startRow = floor(worldTop / step).toLong()
                    val endRow = ceil(worldBottom / step).toLong()
                    val count = (endRow - startRow).coerceAtMost(260L)
                    val boxX = 64f
                    val boxSize = 18f
                    val lineStartX = 102f
                    val boxStroke = Stroke(width = (1.35f / s).coerceIn(0.6f, 3.2f))

                    for (i in 0..count) {
                        val lineY = (startRow + i) * step
                        val textLineStart = if (worldLeft > lineStartX) worldLeft else max(worldLeft, lineStartX)
                        if (worldRight > textLineStart) {
                            drawLine(
                                color = lineColor,
                                start = Offset(textLineStart, lineY),
                                end = Offset(worldRight, lineY),
                                strokeWidth = thinWorld
                            )
                        }
                        if (boxX + boxSize >= worldLeft && boxX <= worldRight) {
                            drawRoundRect(
                                color = majorLineColor,
                                topLeft = Offset(boxX, lineY - boxSize - 5f),
                                size = Size(boxSize, boxSize),
                                cornerRadius = CornerRadius(4f, 4f),
                                style = boxStroke
                            )
                        }
                    }
                }
            }
        }
    }

    /**
     * Renders the active [PageTemplate] onto an [AndroidCanvas] already transformed into world coordinates
     * (used by [com.savindu.slate.ui.canvas.StrokeRenderer.renderDocumentToBitmap] for solid-background PNG exports & thumbnails).
     */
    fun drawAndroidPageTemplate(
        canvas: AndroidCanvas,
        template: PageTemplate,
        worldBounds: Rect,
        isDarkCanvas: Boolean
    ) {
        if (template == PageTemplate.BLANK) return

        val linePaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            style = AndroidPaint.Style.STROKE
            strokeWidth = 1.3f
            color = if (isDarkCanvas) 0x2994A3B8 else 0x2B3B5278
        }
        val majorPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            style = AndroidPaint.Style.STROKE
            strokeWidth = 2.0f
            color = if (isDarkCanvas) 0x4760A5FA else 0x402563EB
        }
        val marginPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            style = AndroidPaint.Style.STROKE
            strokeWidth = 2.0f
            color = if (isDarkCanvas) 0x57FB7185 else 0x57F43F5E
        }
        val dotPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            style = AndroidPaint.Style.FILL
            color = if (isDarkCanvas) 0x42CBD5E1 else 0x47334155
        }

        val left = worldBounds.left
        val top = worldBounds.top
        val right = worldBounds.right
        val bottom = worldBounds.bottom

        when (template) {
            PageTemplate.BLANK -> Unit

            PageTemplate.RULED -> {
                val startRow = floor(top / RULED_STEP).toLong()
                val endRow = ceil(bottom / RULED_STEP).toLong()
                val count = (endRow - startRow).coerceAtMost(400L)
                for (i in 0..count) {
                    val y = (startRow + i) * RULED_STEP
                    canvas.drawLine(left, y, right, y, linePaint)
                }
                if (104f in left..right) {
                    canvas.drawLine(104f, top, 104f, bottom, marginPaint)
                }
            }

            PageTemplate.SQUARE_GRID -> {
                val startCol = floor(left / GRID_STEP).toLong()
                val endCol = ceil(right / GRID_STEP).toLong()
                val colCount = (endCol - startCol).coerceAtMost(400L)
                for (i in 0..colCount) {
                    val colIdx = startCol + i
                    val x = colIdx * GRID_STEP
                    canvas.drawLine(x, top, x, bottom, if (colIdx % 5L == 0L) majorPaint else linePaint)
                }
                val startRow = floor(top / GRID_STEP).toLong()
                val endRow = ceil(bottom / GRID_STEP).toLong()
                val rowCount = (endRow - startRow).coerceAtMost(400L)
                for (j in 0..rowCount) {
                    val rowIdx = startRow + j
                    val y = rowIdx * GRID_STEP
                    canvas.drawLine(left, y, right, y, if (rowIdx % 5L == 0L) majorPaint else linePaint)
                }
            }

            PageTemplate.DOT_GRID -> {
                val startCol = floor(left / DOT_STEP).toLong()
                val endCol = ceil(right / DOT_STEP).toLong()
                val startRow = floor(top / DOT_STEP).toLong()
                val endRow = ceil(bottom / DOT_STEP).toLong()
                val cols = (endCol - startCol).coerceAtMost(200L)
                val rows = (endRow - startRow).coerceAtMost(240L)
                for (r in 0..rows) {
                    val y = (startRow + r) * DOT_STEP
                    for (c in 0..cols) {
                        val x = (startCol + c) * DOT_STEP
                        canvas.drawCircle(x, y, 1.8f, dotPaint)
                    }
                }
            }

            PageTemplate.CORNELL -> {
                val cueX = 260f
                val startPage = floor(top / SECTION_HEIGHT).toLong()
                val endPage = ceil(bottom / SECTION_HEIGHT).toLong()
                val pages = (endPage - startPage).coerceAtMost(24L)
                for (p in 0..pages) {
                    val pTop = (startPage + p) * SECTION_HEIGHT
                    val hBot = pTop + 104f
                    val sTop = pTop + 920f
                    val pBot = pTop + SECTION_HEIGHT

                    canvas.drawLine(left, hBot, right, hBot, majorPaint)
                    val noteStartX = max(left, cueX)
                    if (right > noteStartX) {
                        var y = hBot + 42f
                        while (y < sTop - 12f) {
                            canvas.drawLine(noteStartX, y, right, y, linePaint)
                            y += 42f
                        }
                    }
                    if (cueX in left..right) {
                        canvas.drawLine(cueX, hBot, cueX, sTop, marginPaint)
                    }
                    canvas.drawLine(left, sTop, right, sTop, majorPaint)
                    var sy = sTop + 44f
                    while (sy < pBot - 16f) {
                        canvas.drawLine(left, sy, right, sy, linePaint)
                        sy += 44f
                    }
                    canvas.drawLine(left, pBot, right, pBot, majorPaint)
                }
            }

            PageTemplate.TWO_COLUMN -> {
                val splitX = 520f
                val startPage = floor(top / SECTION_HEIGHT).toLong()
                val endPage = ceil(bottom / SECTION_HEIGHT).toLong()
                val pages = (endPage - startPage).coerceAtMost(24L)
                for (p in 0..pages) {
                    val pTop = (startPage + p) * SECTION_HEIGHT
                    val hBot = pTop + 96f
                    val pBot = pTop + SECTION_HEIGHT
                    canvas.drawLine(left, hBot, right, hBot, majorPaint)
                    var y = hBot + RULED_STEP
                    while (y < pBot - 14f) {
                        canvas.drawLine(left, y, right, y, linePaint)
                        y += RULED_STEP
                    }
                    if (splitX in left..right) {
                        canvas.drawLine(splitX, hBot, splitX, pBot, marginPaint)
                    }
                    canvas.drawLine(left, pBot, right, pBot, majorPaint)
                }
            }

            PageTemplate.CHECKLIST -> {
                val startRow = floor(top / CHECKLIST_STEP).toLong()
                val endRow = ceil(bottom / CHECKLIST_STEP).toLong()
                val count = (endRow - startRow).coerceAtMost(300L)
                val rectF = AndroidRectF()
                for (i in 0..count) {
                    val y = (startRow + i) * CHECKLIST_STEP
                    val lStart = max(left, 102f)
                    if (right > lStart) {
                        canvas.drawLine(lStart, y, right, y, linePaint)
                    }
                    if (82f >= left && 64f <= right) {
                        rectF.set(64f, y - 23f, 82f, y - 5f)
                        canvas.drawRoundRect(rectF, 4f, 4f, majorPaint)
                    }
                }
            }
        }
    }
}

@Composable
fun pageTemplateLabel(template: PageTemplate): String {
    return when (template) {
        PageTemplate.BLANK -> stringResource(R.string.template_blank)
        PageTemplate.RULED -> stringResource(R.string.template_ruled)
        PageTemplate.SQUARE_GRID -> stringResource(R.string.template_square_grid)
        PageTemplate.DOT_GRID -> stringResource(R.string.template_dots)
        PageTemplate.CORNELL -> stringResource(R.string.template_cornell)
        PageTemplate.TWO_COLUMN -> stringResource(R.string.template_two_column)
        PageTemplate.CHECKLIST -> stringResource(R.string.template_checklist)
    }
}

/**
 * Board Settings Liquid Glass Popover (replaces the '+' button in the slate menu):
 * - New note (creates & opens a new slate)
 * - Share (opens PNG export / share sheet options)
 * - Page template shortcut (shows active template & opens template selector)
 * - Separate Horizontal Scroll Lock and Vertical Scroll Lock toggles
 */
@Composable
fun BoardSettingsGlassPopover(
    currentTemplate: PageTemplate,
    lockHorizontalScroll: Boolean,
    lockVerticalScroll: Boolean,
    showHorizontalToolbar: Boolean = true,
    backupEnabled: Boolean = true,
    onNewNoteClick: () -> Unit,
    onShareClick: () -> Unit,
    onOpenTemplatesClick: () -> Unit,
    onToggleHorizontalLock: () -> Unit,
    onToggleVerticalLock: () -> Unit,
    onToggleHorizontalToolbar: () -> Unit = {},
    onToggleBackup: (() -> Unit)? = null
) {
    val palette = LocalSlatePalette.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 520.dp)
            .verticalScroll(rememberScrollState())
            .testTag("board_settings_popover"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = stringResource(R.string.board_settings_title),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = palette.textPrimary
        )

        // 1. New Note
        BoardSettingsActionRow(
            icon = SlateIconType.PLUS,
            label = stringResource(R.string.action_new_note),
            testTag = "board_settings_new_note_button",
            onClick = onNewNoteClick
        )

        // 2. Share
        BoardSettingsActionRow(
            icon = SlateIconType.SHARE,
            label = stringResource(R.string.action_share),
            trailingIcon = SlateIconType.CHEVRON_RIGHT,
            testTag = "board_settings_share_button",
            onClick = onShareClick
        )

        // 3. Page Template shortcut
        BoardSettingsActionRow(
            icon = SlateIconType.TEMPLATE,
            label = stringResource(R.string.action_page_template),
            subtitle = pageTemplateLabel(currentTemplate),
            trailingIcon = SlateIconType.CHEVRON_RIGHT,
            testTag = "board_settings_template_button",
            onClick = onOpenTemplatesClick
        )

        // Frosted Divider
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp)
                .height(1.dp)
                .background(palette.iconTint.copy(alpha = 0.12f))
        )

        Text(
            text = stringResource(R.string.scroll_lock_section),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = palette.textSecondary
        )

        // 4. Separate Horizontal Scroll Lock
        ScrollLockToggleRow(
            icon = SlateIconType.LOCK_HORIZONTAL,
            label = stringResource(R.string.lock_horizontal_scroll),
            locked = lockHorizontalScroll,
            testTag = "settings_lock_horizontal_scroll",
            onToggle = onToggleHorizontalLock
        )

        // 5. Separate Vertical Scroll Lock
        ScrollLockToggleRow(
            icon = SlateIconType.LOCK_VERTICAL,
            label = stringResource(R.string.lock_vertical_scroll),
            locked = lockVerticalScroll,
            testTag = "settings_lock_vertical_scroll",
            onToggle = onToggleVerticalLock
        )

        // 6. Toolbar Visibility Toggle
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp)
                .height(1.dp)
                .background(palette.iconTint.copy(alpha = 0.12f))
        )

        Text(
            text = stringResource(R.string.toolbar_section),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = palette.textSecondary
        )

        ScrollLockToggleRow(
            icon = SlateIconType.SLIDERS,
            label = stringResource(R.string.horizontal_toolbar_title),
            locked = showHorizontalToolbar,
            onLabel = stringResource(R.string.toolbar_status_on),
            offLabel = stringResource(R.string.toolbar_status_off),
            testTag = "settings_horizontal_toolbar_toggle",
            onToggle = onToggleHorizontalToolbar
        )

        // 7. Per-slate Google Drive Backup Toggle
        if (onToggleBackup != null) {
            ScrollLockToggleRow(
                icon = if (backupEnabled) SlateIconType.CLOUD_DONE else SlateIconType.CLOUD_OFF,
                label = stringResource(R.string.slate_backup_title),
                locked = backupEnabled,
                onLabel = stringResource(R.string.toolbar_status_on),
                offLabel = stringResource(R.string.toolbar_status_off),
                testTag = "settings_slate_backup_toggle",
                onToggle = onToggleBackup
            )
        }
    }
}

@Composable
private fun BoardSettingsActionRow(
    icon: SlateIconType,
    label: String,
    subtitle: String? = null,
    trailingIcon: SlateIconType? = null,
    testTag: String,
    onClick: () -> Unit
) {
    val palette = LocalSlatePalette.current
    Row(
        modifier = Modifier
            .testTag(testTag)
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Color.White.copy(alpha = if (palette.isDark) 0.08f else 0.20f))
            .border(1.dp, Color.White.copy(alpha = if (palette.isDark) 0.20f else 0.42f), RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SlateVectorIcon(
            icon = icon,
            contentDescription = null,
            size = 21.dp,
            tint = palette.iconTint
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailingIcon != null) {
            SlateVectorIcon(
                icon = trailingIcon,
                contentDescription = null,
                size = 16.dp,
                tint = palette.textSecondary
            )
        }
    }
}

@Composable
private fun ScrollLockToggleRow(
    icon: SlateIconType,
    label: String,
    locked: Boolean,
    testTag: String,
    onLabel: String = stringResource(R.string.scroll_status_locked),
    offLabel: String = stringResource(R.string.scroll_status_unlocked),
    onToggle: () -> Unit
) {
    val palette = LocalSlatePalette.current
    val accentBlue = if (palette.isDark) Color(0xFF60A5FA) else Color(0xFF2563EB)

    Row(
        modifier = Modifier
            .testTag(testTag)
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(
                if (locked) {
                    accentBlue.copy(alpha = if (palette.isDark) 0.18f else 0.13f)
                } else {
                    Color.White.copy(alpha = if (palette.isDark) 0.08f else 0.20f)
                }
            )
            .border(
                width = if (locked) 1.3.dp else 1.dp,
                color = if (locked) {
                    accentBlue.copy(alpha = 0.65f)
                } else {
                    Color.White.copy(alpha = if (palette.isDark) 0.20f else 0.42f)
                },
                shape = RoundedCornerShape(20.dp)
            )
            .clickable(onClick = onToggle)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SlateVectorIcon(
            icon = icon,
            contentDescription = null,
            size = 21.dp,
            tint = if (locked) accentBlue else palette.iconTint
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = if (locked) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(
                    if (locked) accentBlue.copy(alpha = 0.22f)
                    else palette.iconTint.copy(alpha = 0.10f)
                )
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Text(
                text = if (locked) onLabel else offLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = if (locked) accentBlue else palette.textSecondary
            )
        }
    }
}

/**
 * Page Template Selection Menu Popover:
 * - Standard templates: Blank, Normal ruled, Square ruled, Dots
 * - Special note-taking templates: Cornell notes, Two-column, Checklist
 */
@Composable
fun PageTemplateGlassPopover(
    selectedTemplate: PageTemplate,
    onSelectTemplate: (PageTemplate) -> Unit
) {
    val palette = LocalSlatePalette.current
    val standardTemplates = listOf(
        PageTemplate.BLANK,
        PageTemplate.RULED,
        PageTemplate.SQUARE_GRID,
        PageTemplate.DOT_GRID
    )
    val specialTemplates = listOf(
        PageTemplate.CORNELL,
        PageTemplate.TWO_COLUMN,
        PageTemplate.CHECKLIST
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 420.dp)
            .verticalScroll(rememberScrollState())
            .testTag("page_template_popover"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = stringResource(R.string.page_templates_title),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = palette.textPrimary
        )

        Text(
            text = stringResource(R.string.templates_section_standard),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = palette.textSecondary
        )

        TemplateGridPairs(
            templates = standardTemplates,
            selectedTemplate = selectedTemplate,
            onSelectTemplate = onSelectTemplate
        )

        Spacer(modifier = Modifier.height(2.dp))

        Text(
            text = stringResource(R.string.templates_section_special),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = palette.textSecondary
        )

        TemplateGridPairs(
            templates = specialTemplates,
            selectedTemplate = selectedTemplate,
            onSelectTemplate = onSelectTemplate
        )
    }
}

@Composable
private fun TemplateGridPairs(
    templates: List<PageTemplate>,
    selectedTemplate: PageTemplate,
    onSelectTemplate: (PageTemplate) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        templates.chunked(2).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (tmpl in rowItems) {
                    TemplatePreviewCard(
                        template = tmpl,
                        selected = tmpl == selectedTemplate,
                        onClick = { onSelectTemplate(tmpl) },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (rowItems.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun TemplatePreviewCard(
    template: PageTemplate,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSlatePalette.current
    val accentBlue = if (palette.isDark) Color(0xFF60A5FA) else Color(0xFF2563EB)
    val sheetBg = if (palette.isDark) Color(0xFF171C28) else Color(0xFFFDFEFF)
    val label = pageTemplateLabel(template)

    Column(
        modifier = modifier
            .testTag("template_option_${template.name.lowercase()}")
            .defaultMinSize(minHeight = 92.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(
                if (selected) accentBlue.copy(alpha = if (palette.isDark) 0.18f else 0.13f)
                else Color.White.copy(alpha = if (palette.isDark) 0.07f else 0.18f)
            )
            .border(
                width = if (selected) 1.6.dp else 1.dp,
                color = if (selected) accentBlue else Color.White.copy(alpha = if (palette.isDark) 0.18f else 0.40f),
                shape = RoundedCornerShape(18.dp)
            )
            .clickable(onClick = onClick)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(sheetBg)
                .border(0.8.dp, palette.iconTint.copy(alpha = 0.14f), RoundedCornerShape(11.dp))
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                drawMiniTemplatePreview(template = template, isDark = palette.isDark)
            }
            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(accentBlue),
                    contentAlignment = Alignment.Center
                ) {
                    SlateVectorIcon(
                        icon = SlateIconType.CHECK,
                        contentDescription = null,
                        size = 10.dp,
                        tint = Color.White,
                        strokeWidthDp = 2.dp
                    )
                }
            }
        }

        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = if (selected) accentBlue else palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun DrawScope.drawMiniTemplatePreview(template: PageTemplate, isDark: Boolean) {
    val w = size.width
    val h = size.height
    val ruleCol = if (isDark) Color(0xFF94A3B8).copy(alpha = 0.34f) else Color(0xFF475569).copy(alpha = 0.28f)
    val majorCol = if (isDark) Color(0xFF60A5FA).copy(alpha = 0.55f) else Color(0xFF2563EB).copy(alpha = 0.45f)
    val roseCol = if (isDark) Color(0xFFFB7185).copy(alpha = 0.58f) else Color(0xFFF43F5E).copy(alpha = 0.52f)
    val sw = 1.dp.toPx()

    when (template) {
        PageTemplate.BLANK -> Unit

        PageTemplate.RULED -> {
            val rows = 4
            for (i in 1..rows) {
                val y = h * (i / (rows + 1f))
                drawLine(ruleCol, Offset(0f, y), Offset(w, y), strokeWidth = sw)
            }
            drawLine(roseCol, Offset(w * 0.20f, 0f), Offset(w * 0.20f, h), strokeWidth = sw * 1.15f)
        }

        PageTemplate.SQUARE_GRID -> {
            val step = (h / 4.2f).coerceAtLeast(6f)
            val cols = (w / step).roundToInt()
            for (c in 1..cols) {
                val x = c * step
                if (x < w) drawLine(ruleCol, Offset(x, 0f), Offset(x, h), strokeWidth = sw)
            }
            for (r in 1..4) {
                val y = r * step
                if (y < h) drawLine(ruleCol, Offset(0f, y), Offset(w, y), strokeWidth = sw)
            }
        }

        PageTemplate.DOT_GRID -> {
            val step = (h / 4f).coerceAtLeast(6f)
            val cols = (w / step).roundToInt()
            for (r in 1..3) {
                for (c in 1 until cols) {
                    val x = c * step
                    val y = r * step
                    if (x < w - 3f && y < h - 3f) {
                        drawCircle(ruleCol.copy(alpha = 0.55f), radius = 1.3.dp.toPx(), center = Offset(x, y))
                    }
                }
            }
        }

        PageTemplate.CORNELL -> {
            val headerY = h * 0.22f
            val summaryY = h * 0.78f
            val cueX = w * 0.30f
            drawLine(majorCol, Offset(0f, headerY), Offset(w, headerY), strokeWidth = sw * 1.25f)
            drawLine(roseCol, Offset(cueX, headerY), Offset(cueX, summaryY), strokeWidth = sw * 1.2f)
            drawLine(majorCol, Offset(0f, summaryY), Offset(w, summaryY), strokeWidth = sw * 1.25f)
            drawLine(ruleCol, Offset(cueX, h * 0.41f), Offset(w, h * 0.41f), strokeWidth = sw)
            drawLine(ruleCol, Offset(cueX, h * 0.60f), Offset(w, h * 0.60f), strokeWidth = sw)
        }

        PageTemplate.TWO_COLUMN -> {
            val headerY = h * 0.22f
            val midX = w * 0.50f
            drawLine(majorCol, Offset(0f, headerY), Offset(w, headerY), strokeWidth = sw * 1.25f)
            drawLine(roseCol, Offset(midX, headerY), Offset(midX, h), strokeWidth = sw * 1.2f)
            for (frac in floatArrayOf(0.42f, 0.62f, 0.82f)) {
                drawLine(ruleCol, Offset(0f, h * frac), Offset(w, h * frac), strokeWidth = sw)
            }
        }

        PageTemplate.CHECKLIST -> {
            val boxSize = 5.5.dp.toPx()
            val boxX = w * 0.12f
            val lineX = w * 0.28f
            for (frac in floatArrayOf(0.28f, 0.54f, 0.80f)) {
                val y = h * frac
                drawRoundRect(
                    color = majorCol,
                    topLeft = Offset(boxX, y - boxSize * 0.8f),
                    size = Size(boxSize, boxSize),
                    cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx()),
                    style = Stroke(width = sw)
                )
                drawLine(ruleCol, Offset(lineX, y), Offset(w * 0.90f, y), strokeWidth = sw)
            }
        }
    }
}
