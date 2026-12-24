package com.savindu.slate.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint as AndroidPaint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.ui.geometry.Rect
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.savindu.slate.R
import com.savindu.slate.model.SlateDocument
import com.savindu.slate.model.SlateMode
import com.savindu.slate.ui.board.PageTemplateRenderer
import com.savindu.slate.ui.canvas.StrokeRenderer
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Handles multi-format export & import for Slate:
 * 1. Original `.slate` binary format (with backward-compatible `SAST` embedded image trailer).
 * 2. One-page vector PDF for drawing boards (`SlateMode.CANVAS`) with `14,400 pt` safety cap,
 *    one-by-one image downscaling/recycling (`120 DPI`, `180 DPI`, `Original`), vector strokes,
 *    and `StaticLayout` text boxes.
 * 3. Multi-page ISO A4 PDF (`595 x 842` pt) for text notes (`SlateMode.NOTE`).
 * 4. Google Drive shared file link parsing (`https://drive.google.com/file/d/<fileId>/...`).
 */
object SlateExportManager {

    const val A4_WIDTH_PT = 595
    const val A4_HEIGHT_PT = 842
    private const val A4_ASPECT_H_OVER_W = 842f / 595f
    private const val DEFAULT_A4_WORLD_WIDTH = 792f
    private const val MAX_PDF_PAGES = 50

    const val SINGLE_PAGE_MARGIN_WORLD_PX = 24f
    const val MAX_PDF_PAGE_SIDE_PT = 14_400f
    private const val FALLBACK_RASTER_MAX_SIDE_PX = 2048

    private const val ASSET_TRAILER_MAGIC = 0x53415354 // "SAST"
    private const val ASSET_TRAILER_VERSION = 1

    enum class PdfImageQuality(val dpi: Int?) {
        STANDARD_120(120),
        HIGH_180(180),
        ORIGINAL(null)
    }

    enum class PdfExportStage {
        MEASURING,
        PREPARING_IMAGES,
        DRAWING,
        WRITING
    }

    data class PdfExportProgress(
        val stage: PdfExportStage,
        val fraction: Float,
        val currentItem: Int = 0,
        val totalItems: Int = 0
    )

    data class SinglePagePdfLayout(
        val worldBounds: Rect,
        val pageWidthPt: Int,
        val pageHeightPt: Int,
        val rawWidthPt: Float,
        val rawHeightPt: Float,
        val pxToPtScale: Float,
        val wasScaledDown: Boolean
    )

    data class DecodedSlateBundle(
        val document: SlateDocument,
        val embeddedImages: Map<String, ByteArray>
    )

    fun sanitizeExportFileStem(title: String, fallback: String = "slate_export"): String {
        return title
            .replace(Regex("[^a-zA-Z0-9_\\- ]"), "")
            .trim()
            .replace(Regex("\\s+"), "_")
            .take(64)
            .ifEmpty { fallback }
    }

    /**
     * Serializes [document] in Slate's native V5 `.slate` binary format and appends any referenced
     * content-addressed image files (`img_h_*.webp`) in an optional `SAST` trailer so recipients
     * receive placed images seamlessly while standard V5 readers remain 100% compatible.
     */
    fun encodeSlateWithEmbeddedAssets(
        document: SlateDocument,
        imageBytesLookup: (fileName: String) -> ByteArray?
    ): ByteArray {
        val coreBytes = SlateRepository.serializeDocumentToBytes(document)
        val distinctFileNames = document.images
            .asSequence()
            .map { it.fileName }
            .filter { it.isNotBlank() }
            .distinct()
            .toList()

        val availableAssets = ArrayList<Pair<String, ByteArray>>(distinctFileNames.size)
        for (name in distinctFileNames) {
            val bytes = imageBytesLookup(name)
            if (bytes != null && bytes.isNotEmpty()) {
                availableAssets.add(name to bytes)
            }
        }
        if (availableAssets.isEmpty()) return coreBytes

        val outBuffer = ByteArrayOutputStream(coreBytes.size + availableAssets.sumOf { it.second.size + 32 })
        outBuffer.write(coreBytes)
        DataOutputStream(outBuffer).use { out ->
            out.writeInt(ASSET_TRAILER_MAGIC)
            out.writeInt(ASSET_TRAILER_VERSION)
            out.writeInt(availableAssets.size)
            for ((fileName, rawBytes) in availableAssets) {
                out.writeUTF(fileName)
                out.writeInt(rawBytes.size)
                out.write(rawBytes)
            }
        }
        return outBuffer.toByteArray()
    }

    /**
     * Decodes a `.slate` byte payload along with any optional `SAST` embedded image assets.
     */
    fun decodeSlateWithEmbeddedAssets(bytes: ByteArray): DecodedSlateBundle? {
        if (bytes.isEmpty()) return null
        return try {
            val bais = ByteArrayInputStream(bytes)
            DataInputStream(bais).use { inp ->
                val doc = SlateRepository.readDocumentFromDataInput(inp) ?: return null
                val assets = LinkedHashMap<String, ByteArray>()
                if (inp.available() >= 12) {
                    try {
                        val magic = inp.readInt()
                        val ver = inp.readInt()
                        if (magic == ASSET_TRAILER_MAGIC && ver == ASSET_TRAILER_VERSION) {
                            val count = inp.readInt().coerceIn(0, 200)
                            repeat(count) {
                                val fileName = inp.readUTF()
                                val len = inp.readInt()
                                if (fileName.isNotBlank() && len in 1..(20 * 1024 * 1024) && inp.available() >= len) {
                                    val buf = ByteArray(len)
                                    inp.readFully(buf)
                                    // Sanitize filename to simple basename
                                    val cleanName = File(fileName).name
                                    if (cleanName.isNotBlank()) {
                                        assets[cleanName] = buf
                                    }
                                }
                            }
                        }
                    } catch (_: Exception) {
                        // Ignore optional trailer truncation; core SlateDocument is already parsed
                    }
                }
                DecodedSlateBundle(doc, assets)
            }
        } catch (_: Exception) {
            val fallbackDoc = SlateRepository.deserializeDocumentFromBytes(bytes) ?: return null
            DecodedSlateBundle(fallbackDoc, emptyMap())
        }
    }

    /**
     * Computes standard A4 world-space page slices (`Rect`) covering content in [document].
     * First splits the canvas into discrete standard A4 chunks, filtering to chunks that contain
     * actual content and ordering them naturally.
     */
    fun computeA4PageWorldRects(document: SlateDocument): List<Rect> {
        val rawBounds = document.contentBounds()
        val defaultH = DEFAULT_A4_WORLD_WIDTH * A4_ASPECT_H_OVER_W
        if (rawBounds == null) {
            return listOf(Rect(0f, 0f, DEFAULT_A4_WORLD_WIDTH, defaultH))
        }

        val fitsStandardPortraitWidth = rawBounds.left >= -36f &&
            rawBounds.right <= (DEFAULT_A4_WORLD_WIDTH + 36f)

        if (fitsStandardPortraitWidth) {
            val startTopWorld = if (rawBounds.top >= -24f && rawBounds.top < defaultH) {
                0f
            } else {
                kotlin.math.floor(rawBounds.top / defaultH) * defaultH
            }
            val endBottomWorld = max(startTopWorld + defaultH, kotlin.math.ceil(rawBounds.bottom / defaultH) * defaultH)
            val totalSpanH = (endBottomWorld - startTopWorld).coerceAtLeast(defaultH)
            val pageCount = kotlin.math.ceil(totalSpanH / defaultH).toInt().coerceIn(1, MAX_PDF_PAGES)

            return (0 until pageCount).map { pageIdx ->
                val top = startTopWorld + pageIdx * defaultH
                Rect(
                    left = 0f,
                    top = top,
                    right = DEFAULT_A4_WORLD_WIDTH,
                    bottom = top + defaultH
                )
            }
        }

        // Multi-column or expanded canvas: partition world space into standard A4 chunks
        val colStart = if (rawBounds.left >= -24f) 0 else kotlin.math.floor(rawBounds.left / DEFAULT_A4_WORLD_WIDTH).toInt()
        val colEnd = kotlin.math.ceil(rawBounds.right / DEFAULT_A4_WORLD_WIDTH).toInt().coerceAtLeast(colStart + 1)
        val rowStart = if (rawBounds.top >= -24f) 0 else kotlin.math.floor(rawBounds.top / defaultH).toInt()
        val rowEnd = kotlin.math.ceil(rawBounds.bottom / defaultH).toInt().coerceAtLeast(rowStart + 1)

        val candidateChunks = ArrayList<Rect>()
        for (col in colStart until colEnd) {
            for (row in rowStart until rowEnd) {
                val chunk = Rect(
                    left = col * DEFAULT_A4_WORLD_WIDTH,
                    top = row * defaultH,
                    right = (col + 1) * DEFAULT_A4_WORLD_WIDTH,
                    bottom = (row + 1) * defaultH
                )
                val hasContent = document.strokes.any { it.bounds().overlaps(chunk) } ||
                    document.texts.any { it.approximateBounds().overlaps(chunk) } ||
                    document.images.any { it.bounds().overlaps(chunk) } ||
                    document.shapes.any { it.bounds().overlaps(chunk) }

                if (hasContent || (col == 0 && row == 0 && candidateChunks.isEmpty())) {
                    candidateChunks.add(chunk)
                }
            }
        }

        return if (candidateChunks.isNotEmpty()) {
            candidateChunks.take(MAX_PDF_PAGES)
        } else {
            listOf(Rect(0f, 0f, DEFAULT_A4_WORLD_WIDTH, defaultH))
        }
    }

    /**
     * Step 1 & 2: Measures all board content (strokes, shapes, non-blank text boxes, images),
     * adds [marginPx] (default 24 px) on all four sides, converts world pixels to PDF points
     * (`1/72 in`), and scales uniformly down if either side exceeds [maxSidePt] (`14,400 pt`).
     */
    fun computeSinglePagePdfLayout(
        document: SlateDocument,
        marginPx: Float = SINGLE_PAGE_MARGIN_WORLD_PX,
        baseDpi: Float = 160f,
        maxSidePt: Float = MAX_PDF_PAGE_SIDE_PT
    ): SinglePagePdfLayout {
        val safeMargin = marginPx.coerceAtLeast(0f)
        val rawBounds = document.contentBounds()
            ?: Rect(0f, 0f, DEFAULT_A4_WORLD_WIDTH, DEFAULT_A4_WORLD_WIDTH * A4_ASPECT_H_OVER_W)
        val worldBounds = Rect(
            left = rawBounds.left - safeMargin,
            top = rawBounds.top - safeMargin,
            right = rawBounds.right + safeMargin,
            bottom = rawBounds.bottom + safeMargin
        )
        val worldW = worldBounds.width.coerceAtLeast(1f)
        val worldH = worldBounds.height.coerceAtLeast(1f)

        val effectiveDpi = if (baseDpi.isFinite() && baseDpi >= 72f) baseDpi else 160f
        val basePxToPt = 72f / effectiveDpi
        val rawWidthPt = worldW * basePxToPt
        val rawHeightPt = worldH * basePxToPt

        val maxRawSide = max(rawWidthPt, rawHeightPt)
        val safeMaxPt = maxSidePt.coerceAtLeast(1f)
        val uniformScale = if (maxRawSide > safeMaxPt) safeMaxPt / maxRawSide else 1f
        val pxToPtScale = basePxToPt * uniformScale

        val pageWidthPt = (worldW * pxToPtScale).roundToInt().coerceIn(1, safeMaxPt.roundToInt())
        val pageHeightPt = (worldH * pxToPtScale).roundToInt().coerceIn(1, safeMaxPt.roundToInt())

        return SinglePagePdfLayout(
            worldBounds = worldBounds,
            pageWidthPt = pageWidthPt,
            pageHeightPt = pageHeightPt,
            rawWidthPt = rawWidthPt,
            rawHeightPt = rawHeightPt,
            pxToPtScale = pxToPtScale,
            wasScaledDown = maxRawSide > safeMaxPt
        )
    }

    /**
     * Computes the largest power-of-two `inSampleSize` so decoded dimensions stay >= target size.
     */
    internal fun computeInSampleSize(
        srcWidth: Int,
        srcHeight: Int,
        reqWidth: Int,
        reqHeight: Int
    ): Int {
        if (srcWidth <= 0 || srcHeight <= 0 || reqWidth <= 0 || reqHeight <= 0) return 1
        var inSampleSize = 1
        if (srcHeight > reqHeight || srcWidth > reqWidth) {
            val halfHeight = srcHeight / 2
            val halfWidth = srcWidth / 2
            while ((halfHeight / inSampleSize) >= reqHeight && (halfWidth / inSampleSize) >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }

    /**
     * Step 3: Decodes one image file downscaled to its target PDF display resolution using
     * `inSampleSize` followed by a resize (never upscaling past original dimensions).
     * Caller MUST call `recycle()` on the returned bitmap immediately after drawing it.
     */
    internal fun decodeAndScaleImageForPdf(
        file: File,
        targetWidthPx: Int,
        targetHeightPx: Int,
        quality: PdfImageQuality
    ): Bitmap? {
        if (!file.exists() || !file.isFile) return null
        return try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, boundsOpts)
            val srcW = boundsOpts.outWidth
            val srcH = boundsOpts.outHeight
            if (srcW <= 0 || srcH <= 0) return null

            val dpi = quality.dpi
            val finalW = if (dpi == null) srcW else targetWidthPx.coerceIn(1, srcW)
            val finalH = if (dpi == null) srcH else targetHeightPx.coerceIn(1, srcH)

            val sampleSize = if (dpi == null) {
                1
            } else {
                computeInSampleSize(srcW, srcH, finalW, finalH)
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = BitmapFactory.decodeFile(file.absolutePath, decodeOpts) ?: return null
            if (dpi == null || (decoded.width <= finalW && decoded.height <= finalH)) {
                return decoded
            }
            val resized = Bitmap.createScaledBitmap(decoded, finalW, finalH, true)
            if (resized !== decoded) {
                decoded.recycle()
            }
            resized
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Exports a drawing board ([SlateMode.CANVAS]) as a single-page vector PDF using the 6-step
     * pipeline: measure + 24px margin, pt sizing capped at `14,400 pt`, one-by-one image decode &
     * recycle at [imageQuality], vector z-order drawing (template, images, shapes, vector strokes,
     * `StaticLayout` text boxes), and writing [outFile] with progress reporting.
     *
     * Returns the number of pages written (always `1`).
     */
    fun renderBoardToSinglePagePdfFile(
        context: Context,
        document: SlateDocument,
        imageFileLookup: (String) -> File?,
        isDarkCanvas: Boolean,
        solidBackgroundArgb: Int,
        imageQuality: PdfImageQuality = PdfImageQuality.HIGH_180,
        outFile: File,
        onProgress: ((PdfExportProgress) -> Unit)? = null
    ): Int {
        val typeface: Typeface? = try {
            ResourcesCompat.getFont(context, R.font.outfit)
        } catch (_: Exception) {
            null
        }

        // Step 1 & 2: Measure board (+ 24 px margin) and pick PDF page size (<= 14,400 pt)
        onProgress?.invoke(PdfExportProgress(PdfExportStage.MEASURING, 0.08f))
        val displayDpi = context.resources.displayMetrics.densityDpi.toFloat().let {
            if (it >= 72f) it else 160f
        }
        val layout = computeSinglePagePdfLayout(
            document = document,
            marginPx = SINGLE_PAGE_MARGIN_WORLD_PX,
            baseDpi = displayDpi,
            maxSidePt = MAX_PDF_PAGE_SIDE_PT
        )

        val imgPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.FILTER_BITMAP_FLAG)
        val shapePaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG)
        val textPaint = TextPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            if (typeface != null) this.typeface = typeface
        }
        val strokePaint = AndroidPaint()

        // Step 4: Create PdfDocument with one page of that exact size
        var useSoftwarePdfWriter = false
        val pdfDocument = PdfDocument()
        try {
            val pageInfo = PdfDocument.PageInfo.Builder(
                layout.pageWidthPt,
                layout.pageHeightPt,
                1
            ).create()
            val page = try {
                pdfDocument.startPage(pageInfo)
            } catch (_: IllegalStateException) {
                useSoftwarePdfWriter = true
                null
            }

            if (page != null) {
                drawSinglePageBoardContent(
                    canvas = page.canvas,
                    scaleToCanvas = layout.pxToPtScale,
                    layout = layout,
                    document = document,
                    imageFileLookup = imageFileLookup,
                    imageQuality = imageQuality,
                    isDarkCanvas = isDarkCanvas,
                    solidBackgroundArgb = solidBackgroundArgb,
                    imgPaint = imgPaint,
                    shapePaint = shapePaint,
                    textPaint = textPaint,
                    strokePaint = strokePaint,
                    onProgress = onProgress
                )
                onProgress?.invoke(PdfExportProgress(PdfExportStage.WRITING, 0.90f))
                pdfDocument.finishPage(page)

                // Step 5: Write file to cache directory
                outFile.parentFile?.mkdirs()
                FileOutputStream(outFile).use { fos ->
                    pdfDocument.writeTo(fos)
                }
                onProgress?.invoke(PdfExportProgress(PdfExportStage.WRITING, 1f))
                return 1
            }
        } finally {
            try {
                pdfDocument.close()
            } catch (_: Exception) {
            }
        }

        // Pure-Kotlin single-page PDF-1.4 fallback for headless JVM/Robolectric without native Skia JNI
        if (useSoftwarePdfWriter) {
            onProgress?.invoke(PdfExportProgress(PdfExportStage.WRITING, 0.90f))
            writeSinglePagePdfFallback(
                pageWidthPt = layout.pageWidthPt,
                pageHeightPt = layout.pageHeightPt,
                outFile = outFile
            ) { pageCanvas, rasterScale ->
                drawSinglePageBoardContent(
                    canvas = pageCanvas,
                    scaleToCanvas = layout.pxToPtScale * rasterScale,
                    layout = layout,
                    document = document,
                    imageFileLookup = imageFileLookup,
                    imageQuality = imageQuality,
                    isDarkCanvas = isDarkCanvas,
                    solidBackgroundArgb = solidBackgroundArgb,
                    imgPaint = imgPaint,
                    shapePaint = shapePaint,
                    textPaint = textPaint,
                    strokePaint = strokePaint,
                    onProgress = onProgress
                )
            }
            onProgress?.invoke(PdfExportProgress(PdfExportStage.WRITING, 1f))
        }
        return 1
    }

    /**
     * Renders [document] to PDF at [outFile].
     * - Text notes (`SlateMode.NOTE`) keep multi-page ISO A4 PDF (`595 x 842` pt per page).
     * - Drawing slates (`SlateMode.CANVAS`) export as a **one-page** vector PDF.
     *
     * Returns the number of pages written (always >= 1).
     */
    fun renderDocumentToA4PdfFile(
        context: Context,
        document: SlateDocument,
        imageLookup: (String) -> Bitmap?,
        isDarkCanvas: Boolean,
        solidBackgroundArgb: Int,
        outFile: File,
        imageFileLookup: ((String) -> File?)? = null,
        imageQuality: PdfImageQuality = PdfImageQuality.HIGH_180,
        onProgress: ((PdfExportProgress) -> Unit)? = null
    ): Int {
        if (document.mode != SlateMode.NOTE) {
            if (imageFileLookup != null) {
                return renderBoardToSinglePagePdfFile(
                    context = context,
                    document = document,
                    imageFileLookup = imageFileLookup,
                    isDarkCanvas = isDarkCanvas,
                    solidBackgroundArgb = solidBackgroundArgb,
                    imageQuality = imageQuality,
                    outFile = outFile,
                    onProgress = onProgress
                )
            }
            return renderBoardToSinglePagePdfFileWithBitmapLookup(
                context = context,
                document = document,
                imageLookup = imageLookup,
                isDarkCanvas = isDarkCanvas,
                solidBackgroundArgb = solidBackgroundArgb,
                imageQuality = imageQuality,
                outFile = outFile,
                onProgress = onProgress
            )
        }

        val typeface: Typeface? = try {
            ResourcesCompat.getFont(context, R.font.outfit)
        } catch (_: Exception) {
            null
        }
        return renderTextNoteToA4PdfFile(
            typeface = typeface,
            document = document,
            isDarkCanvas = isDarkCanvas,
            solidBackgroundArgb = solidBackgroundArgb,
            outFile = outFile
        )
    }

    private fun renderBoardToSinglePagePdfFileWithBitmapLookup(
        context: Context,
        document: SlateDocument,
        imageLookup: (String) -> Bitmap?,
        isDarkCanvas: Boolean,
        solidBackgroundArgb: Int,
        imageQuality: PdfImageQuality,
        outFile: File,
        onProgress: ((PdfExportProgress) -> Unit)?
    ): Int {
        val typeface: Typeface? = try {
            ResourcesCompat.getFont(context, R.font.outfit)
        } catch (_: Exception) {
            null
        }
        onProgress?.invoke(PdfExportProgress(PdfExportStage.MEASURING, 0.08f))
        val displayDpi = context.resources.displayMetrics.densityDpi.toFloat().let {
            if (it >= 72f) it else 160f
        }
        val layout = computeSinglePagePdfLayout(
            document = document,
            marginPx = SINGLE_PAGE_MARGIN_WORLD_PX,
            baseDpi = displayDpi,
            maxSidePt = MAX_PDF_PAGE_SIDE_PT
        )
        val imgPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.FILTER_BITMAP_FLAG)
        val shapePaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG)
        val textPaint = TextPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            if (typeface != null) this.typeface = typeface
        }
        val strokePaint = AndroidPaint()

        var useSoftwarePdfWriter = false
        val pdfDocument = PdfDocument()
        try {
            val pageInfo = PdfDocument.PageInfo.Builder(layout.pageWidthPt, layout.pageHeightPt, 1).create()
            val page = try {
                pdfDocument.startPage(pageInfo)
            } catch (_: IllegalStateException) {
                useSoftwarePdfWriter = true
                null
            }
            if (page != null) {
                drawSinglePageBoardContent(
                    canvas = page.canvas,
                    scaleToCanvas = layout.pxToPtScale,
                    layout = layout,
                    document = document,
                    imageFileLookup = null,
                    borrowedBitmapLookup = imageLookup,
                    imageQuality = imageQuality,
                    isDarkCanvas = isDarkCanvas,
                    solidBackgroundArgb = solidBackgroundArgb,
                    imgPaint = imgPaint,
                    shapePaint = shapePaint,
                    textPaint = textPaint,
                    strokePaint = strokePaint,
                    onProgress = onProgress
                )
                onProgress?.invoke(PdfExportProgress(PdfExportStage.WRITING, 0.90f))
                pdfDocument.finishPage(page)
                outFile.parentFile?.mkdirs()
                FileOutputStream(outFile).use { fos -> pdfDocument.writeTo(fos) }
                onProgress?.invoke(PdfExportProgress(PdfExportStage.WRITING, 1f))
                return 1
            }
        } finally {
            try {
                pdfDocument.close()
            } catch (_: Exception) {
            }
        }

        if (useSoftwarePdfWriter) {
            onProgress?.invoke(PdfExportProgress(PdfExportStage.WRITING, 0.90f))
            writeSinglePagePdfFallback(
                pageWidthPt = layout.pageWidthPt,
                pageHeightPt = layout.pageHeightPt,
                outFile = outFile
            ) { pageCanvas, rasterScale ->
                drawSinglePageBoardContent(
                    canvas = pageCanvas,
                    scaleToCanvas = layout.pxToPtScale * rasterScale,
                    layout = layout,
                    document = document,
                    imageFileLookup = null,
                    borrowedBitmapLookup = imageLookup,
                    imageQuality = imageQuality,
                    isDarkCanvas = isDarkCanvas,
                    solidBackgroundArgb = solidBackgroundArgb,
                    imgPaint = imgPaint,
                    shapePaint = shapePaint,
                    textPaint = textPaint,
                    strokePaint = strokePaint,
                    onProgress = onProgress
                )
            }
            onProgress?.invoke(PdfExportProgress(PdfExportStage.WRITING, 1f))
        }
        return 1
    }

    private data class PdfNoteLine(
        val text: String,
        val isHeading: Boolean = false
    )

    private fun paginateTextNoteForA4(
        document: SlateDocument,
        headingPaint: AndroidPaint,
        bodyPaint: AndroidPaint
    ): List<List<PdfNoteLine>> {
        val marginX = 48f
        val maxLineW = A4_WIDTH_PT - marginX * 2f
        val usableH = A4_HEIGHT_PT - 96f

        val wrappedLines = ArrayList<PdfNoteLine>()

        fun wrapLine(raw: String, paint: AndroidPaint, isHeading: Boolean) {
            if (raw.isEmpty()) {
                wrappedLines.add(PdfNoteLine("", isHeading = isHeading))
                return
            }
            val words = raw.split(' ')
            val cur = StringBuilder()
            for (word in words) {
                val cand = if (cur.isEmpty()) word else "$cur $word"
                if (paint.measureText(cand) <= maxLineW || cur.isEmpty()) {
                    cur.clear()
                    cur.append(cand)
                } else {
                    wrappedLines.add(PdfNoteLine(cur.toString(), isHeading = isHeading))
                    cur.clear()
                    cur.append(word)
                }
            }
            if (cur.isNotEmpty()) {
                wrappedLines.add(PdfNoteLine(cur.toString(), isHeading = isHeading))
            }
        }

        val bodyRawLines = document.noteText.split('\n')
        for (raw in bodyRawLines) {
            val trimmed = raw.trimEnd()
            when {
                trimmed.startsWith("### ") -> wrapLine(trimmed.removePrefix("### "), headingPaint, isHeading = true)
                trimmed.startsWith("## ") -> wrapLine(trimmed.removePrefix("## "), headingPaint, isHeading = true)
                trimmed.startsWith("# ") -> wrapLine(trimmed.removePrefix("# "), headingPaint, isHeading = true)
                trimmed.startsWith("- [x] ") || trimmed.startsWith("- [X] ") ->
                    wrapLine("[x] " + trimmed.drop(6), bodyPaint, isHeading = false)
                trimmed.startsWith("- [ ] ") ->
                    wrapLine("[ ] " + trimmed.drop(6), bodyPaint, isHeading = false)
                else -> wrapLine(trimmed, bodyPaint, isHeading = false)
            }
        }

        val pages = ArrayList<List<PdfNoteLine>>()
        var currentPage = ArrayList<PdfNoteLine>()
        var yOffset = 0f
        for (line in wrappedLines) {
            val stepH = if (line.isHeading) 24f else 18f
            if (yOffset + stepH > usableH && currentPage.isNotEmpty()) {
                pages.add(currentPage)
                currentPage = ArrayList()
                yOffset = 0f
            }
            currentPage.add(line)
            yOffset += stepH
        }
        if (currentPage.isNotEmpty()) {
            pages.add(currentPage)
        }
        if (pages.isEmpty()) {
            pages.add(listOf(PdfNoteLine("")))
        }
        return pages.take(MAX_PDF_PAGES)
    }

    private fun renderTextNoteToA4PdfFile(
        typeface: Typeface?,
        document: SlateDocument,
        isDarkCanvas: Boolean,
        solidBackgroundArgb: Int,
        outFile: File
    ): Int {
        val inkColor = if (isDarkCanvas) 0xFFF3F6FC.toInt() else 0xFF1C1F26.toInt()
        val headingPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            color = inkColor
            textSize = 15f
            isFakeBoldText = true
            if (typeface != null) this.typeface = typeface
        }
        val bodyPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            color = inkColor
            textSize = 12f
            if (typeface != null) this.typeface = typeface
        }

        val pages = paginateTextNoteForA4(document, headingPaint, bodyPaint)
        val marginX = 48f

        fun drawPage(canvas: AndroidCanvas, lines: List<PdfNoteLine>) {
            canvas.drawColor(solidBackgroundArgb)
            var y = 56f
            for (line in lines) {
                if (line.isHeading) {
                    canvas.drawText(line.text, marginX, y, headingPaint)
                    y += 24f
                } else {
                    if (line.text.isNotEmpty()) {
                        canvas.drawText(line.text, marginX, y, bodyPaint)
                    }
                    y += 18f
                }
            }
        }

        var useSoftware = false
        val pdfDocument = PdfDocument()
        try {
            pages.forEachIndexed { idx, pageLines ->
                val info = PdfDocument.PageInfo.Builder(A4_WIDTH_PT, A4_HEIGHT_PT, idx + 1).create()
                val page = try {
                    pdfDocument.startPage(info)
                } catch (_: IllegalStateException) {
                    useSoftware = true
                    return@forEachIndexed
                }
                drawPage(page.canvas, pageLines)
                pdfDocument.finishPage(page)
            }
            if (!useSoftware) {
                outFile.parentFile?.mkdirs()
                FileOutputStream(outFile).use { fos -> pdfDocument.writeTo(fos) }
                return pages.size
            }
        } finally {
            try {
                pdfDocument.close()
            } catch (_: Exception) {
            }
        }

        val dummyRects = pages.indices.map { Rect(0f, 0f, A4_WIDTH_PT.toFloat(), A4_HEIGHT_PT.toFloat()) }
        var pageIndex = 0
        writeIsoA4PdfFallback(pageRects = dummyRects, outFile = outFile) { _, pageCanvas, _ ->
            val lines = pages.getOrElse(pageIndex++) { emptyList() }
            drawPage(pageCanvas, lines)
        }
        return pages.size
    }

    /**
     * Draws all drawing-board layers onto a single PDF page canvas in strict z-order:
     * 1. Page template (ruled, grid, dots, Cornell, two-column, checklist)
     * 2. Images (decoded one at a time, downscaled to [imageQuality], drawn with transform, recycled immediately)
     * 3. Geometric shapes (with embedded shape text)
     * 4. Strokes as pure vector `Path`s (pressure-varying segments & ribbons)
     * 5. Text boxes using `StaticLayout`
     */
    private fun drawSinglePageBoardContent(
        canvas: AndroidCanvas,
        scaleToCanvas: Float,
        layout: SinglePagePdfLayout,
        document: SlateDocument,
        imageFileLookup: ((String) -> File?)?,
        borrowedBitmapLookup: ((String) -> Bitmap?)? = null,
        imageQuality: PdfImageQuality,
        isDarkCanvas: Boolean,
        solidBackgroundArgb: Int,
        imgPaint: AndroidPaint,
        shapePaint: AndroidPaint,
        textPaint: TextPaint,
        strokePaint: AndroidPaint,
        onProgress: ((PdfExportProgress) -> Unit)?
    ) {
        val worldBounds = layout.worldBounds

        // 0. Solid canvas paper background
        canvas.drawColor(solidBackgroundArgb)

        canvas.save()
        canvas.scale(scaleToCanvas, scaleToCanvas)
        canvas.translate(-worldBounds.left, -worldBounds.top)
        canvas.clipRect(worldBounds.left, worldBounds.top, worldBounds.right, worldBounds.bottom)

        // 1. Page template
        PageTemplateRenderer.drawAndroidPageTemplate(
            canvas = canvas,
            template = document.pageTemplate,
            worldBounds = worldBounds,
            isDarkCanvas = isDarkCanvas
        )

        // 2. Images: decode -> draw with saved pos/rotation/scale -> recycle one at a time
        val totalImages = document.images.size
        for ((idx, img) in document.images.withIndex()) {
            val imageFrac = if (totalImages > 0) {
                0.15f + (idx.toFloat() / totalImages.toFloat()) * 0.45f
            } else {
                0.55f
            }
            onProgress?.invoke(
                PdfExportProgress(
                    stage = PdfExportStage.PREPARING_IMAGES,
                    fraction = imageFrac,
                    currentItem = idx + 1,
                    totalItems = totalImages
                )
            )

            val shouldRecycle: Boolean
            val bmp: Bitmap? = if (imageFileLookup != null) {
                val file = imageFileLookup(img.fileName)
                if (file != null) {
                    val dispWPt = max(1f, img.width * img.scale * layout.pxToPtScale)
                    val dispHPt = max(1f, img.height * img.scale * layout.pxToPtScale)
                    val dpi = imageQuality.dpi
                    val targetW = if (dpi != null) ((dispWPt / 72f) * dpi).roundToInt().coerceAtLeast(1) else Int.MAX_VALUE
                    val targetH = if (dpi != null) ((dispHPt / 72f) * dpi).roundToInt().coerceAtLeast(1) else Int.MAX_VALUE
                    shouldRecycle = true
                    decodeAndScaleImageForPdf(file, targetW, targetH, imageQuality)
                } else {
                    shouldRecycle = false
                    null
                }
            } else {
                shouldRecycle = false
                borrowedBitmapLookup?.invoke(img.fileName)
            }

            if (bmp != null) {
                try {
                    if (!bmp.isRecycled) {
                        canvas.save()
                        val cx = img.x + img.width / 2f
                        val cy = img.y + img.height / 2f
                        canvas.translate(cx, cy)
                        canvas.rotate(img.rotation)
                        canvas.scale(img.scale, img.scale)
                        val dst = RectF(
                            -img.width / 2f,
                            -img.height / 2f,
                            img.width / 2f,
                            img.height / 2f
                        )
                        canvas.drawBitmap(bmp, null, dst, imgPaint)
                        canvas.restore()
                    }
                } finally {
                    if (shouldRecycle && !bmp.isRecycled) {
                        bmp.recycle()
                    }
                }
            }
        }

        // 3. Shapes
        onProgress?.invoke(PdfExportProgress(PdfExportStage.DRAWING, 0.65f))
        for (shape in document.shapes) {
            StrokeRenderer.drawAndroidShapeWithText(canvas, shape, shapePaint, textPaint)
        }

        // 4. Strokes as pure vector Path objects (pressure handled via variable-width segments/ribbons)
        onProgress?.invoke(PdfExportProgress(PdfExportStage.DRAWING, 0.74f))
        for (stroke in document.strokes) {
            StrokeRenderer.drawAndroidStroke(
                canvas = canvas,
                stroke = stroke,
                isDarkCanvas = isDarkCanvas,
                paint = strokePaint,
                solidEraserColorArgb = solidBackgroundArgb
            )
        }

        // 5. Text boxes rendered with StaticLayout
        onProgress?.invoke(PdfExportProgress(PdfExportStage.DRAWING, 0.84f))
        textPaint.textAlign = AndroidPaint.Align.LEFT
        for (txt in document.texts) {
            if (txt.text.isBlank()) continue
            drawStaticLayoutTextBox(
                canvas = canvas,
                text = txt.text,
                x = txt.x + 8f,
                y = txt.y + 4f,
                textSizePx = (txt.fontSize * txt.scale).coerceAtLeast(1f),
                colorArgb = txt.colorArgb.toInt(),
                textPaint = textPaint
            )
        }

        canvas.restore()
    }

    private fun drawStaticLayoutTextBox(
        canvas: AndroidCanvas,
        text: String,
        x: Float,
        y: Float,
        textSizePx: Float,
        colorArgb: Int,
        textPaint: TextPaint
    ) {
        textPaint.color = colorArgb
        textPaint.textSize = textSizePx
        textPaint.textAlign = AndroidPaint.Align.LEFT
        val maxLineW = text.split('\n')
            .maxOfOrNull { line -> textPaint.measureText(line.ifEmpty { " " }) }
            ?: textSizePx
        val layoutWidth = max(16, ceil(maxLineW + 8f).toInt())

        val staticLayout = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            StaticLayout.Builder.obtain(text, 0, text.length, textPaint, layoutWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(0f, 1.18f)
                .setIncludePad(false)
                .build()
        } else {
            @Suppress("DEPRECATION")
            StaticLayout(text, textPaint, layoutWidth, Layout.Alignment.ALIGN_NORMAL, 1.18f, 0f, false)
        }
        canvas.save()
        canvas.translate(x, y)
        staticLayout.draw(canvas)
        canvas.restore()
    }

    /**
     * Standards-compliant single-page PDF-1.4 writer with arbitrary `MediaBox [0 0 W H]` used if
     * native Skia `PdfDocument` JNI is unavailable (e.g. headless Robolectric JVM tests).
     */
    private fun writeSinglePagePdfFallback(
        pageWidthPt: Int,
        pageHeightPt: Int,
        outFile: File,
        renderPage: (canvas: AndroidCanvas, rasterScale: Float) -> Unit
    ) {
        val safeW = pageWidthPt.coerceAtLeast(1)
        val safeH = pageHeightPt.coerceAtLeast(1)
        val maxPt = max(safeW, safeH).toFloat()
        val rasterScale = if (maxPt > FALLBACK_RASTER_MAX_SIDE_PX) {
            FALLBACK_RASTER_MAX_SIDE_PX.toFloat() / maxPt
        } else {
            1f
        }
        val bmpW = (safeW * rasterScale).roundToInt().coerceIn(1, FALLBACK_RASTER_MAX_SIDE_PX)
        val bmpH = (safeH * rasterScale).roundToInt().coerceIn(1, FALLBACK_RASTER_MAX_SIDE_PX)

        val pageBmp = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
        val pageCanvas = AndroidCanvas(pageBmp)
        val pixels = IntArray(bmpW * bmpH)
        val rgbBytes = ByteArray(bmpW * bmpH * 3)

        val totalObjects = 5
        val offsets = LongArray(totalObjects + 1)
        try {
            outFile.parentFile?.mkdirs()
            FileOutputStream(outFile).use { rawFos ->
                var bytesWritten = 0L
                fun writeAscii(str: String) {
                    val b = str.toByteArray(Charsets.US_ASCII)
                    rawFos.write(b)
                    bytesWritten += b.size
                }
                fun writeRaw(b: ByteArray) {
                    rawFos.write(b)
                    bytesWritten += b.size
                }

                writeAscii("%PDF-1.4\n%\u00E2\u00E3\u00CF\u00D3\n")
                offsets[1] = bytesWritten
                writeAscii("1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n")

                offsets[2] = bytesWritten
                writeAscii("2 0 obj\n<< /Type /Pages /Kids [ 3 0 R ] /Count 1 >>\nendobj\n")

                pageBmp.eraseColor(AndroidColor.WHITE)
                pageCanvas.drawColor(AndroidColor.WHITE, android.graphics.PorterDuff.Mode.SRC)
                renderPage(pageCanvas, rasterScale)
                pageBmp.getPixels(pixels, 0, bmpW, 0, 0, bmpW, bmpH)
                var outIdx = 0
                for (px in pixels) {
                    rgbBytes[outIdx++] = ((px shr 16) and 0xFF).toByte()
                    rgbBytes[outIdx++] = ((px shr 8) and 0xFF).toByte()
                    rgbBytes[outIdx++] = (px and 0xFF).toByte()
                }
                val compressed = ByteArrayOutputStream().use { baos ->
                    java.util.zip.DeflaterOutputStream(baos).use { def ->
                        def.write(rgbBytes)
                    }
                    baos.toByteArray()
                }

                offsets[3] = bytesWritten
                writeAscii(
                    "3 0 obj\n" +
                        "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 $safeW $safeH] " +
                        "/Resources << /XObject << /Im0 5 0 R >> >> " +
                        "/Contents 4 0 R >>\nendobj\n"
                )

                val contentCmd = "q $safeW 0 0 $safeH 0 0 cm /Im0 Do Q\n"
                val contentBytes = contentCmd.toByteArray(Charsets.US_ASCII)
                offsets[4] = bytesWritten
                writeAscii("4 0 obj\n<< /Length ${contentBytes.size} >>\nstream\n")
                writeRaw(contentBytes)
                writeAscii("endstream\nendobj\n")

                offsets[5] = bytesWritten
                writeAscii(
                    "5 0 obj\n" +
                        "<< /Type /XObject /Subtype /Image /Width $bmpW /Height $bmpH " +
                        "/ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /FlateDecode " +
                        "/Length ${compressed.size} >>\nstream\n"
                )
                writeRaw(compressed)
                writeAscii("\nendstream\nendobj\n")

                val xrefOffset = bytesWritten
                writeAscii("xref\n0 ${totalObjects + 1}\n")
                writeAscii("0000000000 65535 f \n")
                for (objId in 1..totalObjects) {
                    writeAscii(String.format(java.util.Locale.US, "%010d 00000 n \n", offsets[objId]))
                }
                writeAscii(
                    "trailer\n<< /Size ${totalObjects + 1} /Root 1 0 R >>\n" +
                        "startxref\n$xrefOffset\n%%EOF\n"
                )
            }
        } finally {
            pageBmp.recycle()
        }
    }

    /**
     * Standards-compliant multi-page ISO A4 (`595 x 842` pt) PDF-1.4 writer used if native
     * Skia `PdfDocument` JNI is unavailable (kept for multi-page text notes).
     */
    private fun writeIsoA4PdfFallback(
        pageRects: List<Rect>,
        outFile: File,
        renderPage: (pageWorld: Rect, canvas: AndroidCanvas, widthPx: Int) -> Unit
    ) {
        val bmpW = A4_WIDTH_PT
        val bmpH = A4_HEIGHT_PT
        val pageBmp = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
        val pageCanvas = AndroidCanvas(pageBmp)
        val pixels = IntArray(bmpW * bmpH)
        val rgbBytes = ByteArray(bmpW * bmpH * 3)

        val pageCount = pageRects.size
        val totalObjects = 2 + pageCount * 3
        val offsets = LongArray(totalObjects + 1)

        try {
            outFile.parentFile?.mkdirs()
            FileOutputStream(outFile).use { rawFos ->
                var bytesWritten = 0L
                fun writeAscii(str: String) {
                    val b = str.toByteArray(Charsets.US_ASCII)
                    rawFos.write(b)
                    bytesWritten += b.size
                }
                fun writeRaw(b: ByteArray) {
                    rawFos.write(b)
                    bytesWritten += b.size
                }

                writeAscii("%PDF-1.4\n%\u00E2\u00E3\u00CF\u00D3\n")
                offsets[1] = bytesWritten
                writeAscii("1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n")

                val kidsRefs = (0 until pageCount).joinToString(" ") { "${3 + it * 3} 0 R" }
                offsets[2] = bytesWritten
                writeAscii("2 0 obj\n<< /Type /Pages /Kids [ $kidsRefs ] /Count $pageCount >>\nendobj\n")

                pageRects.forEachIndexed { idx, pageWorld ->
                    val pageObjId = 3 + idx * 3
                    val contentObjId = 4 + idx * 3
                    val imgObjId = 5 + idx * 3

                    pageBmp.eraseColor(android.graphics.Color.WHITE)
                    pageCanvas.drawColor(android.graphics.Color.WHITE, android.graphics.PorterDuff.Mode.SRC)
                    renderPage(pageWorld, pageCanvas, bmpW)
                    pageBmp.getPixels(pixels, 0, bmpW, 0, 0, bmpW, bmpH)
                    var outIdx = 0
                    for (px in pixels) {
                        rgbBytes[outIdx++] = ((px shr 16) and 0xFF).toByte()
                        rgbBytes[outIdx++] = ((px shr 8) and 0xFF).toByte()
                        rgbBytes[outIdx++] = (px and 0xFF).toByte()
                    }
                    val compressed = ByteArrayOutputStream().use { baos ->
                        java.util.zip.DeflaterOutputStream(baos).use { def ->
                            def.write(rgbBytes)
                        }
                        baos.toByteArray()
                    }

                    offsets[pageObjId] = bytesWritten
                    writeAscii(
                        "$pageObjId 0 obj\n" +
                            "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 $A4_WIDTH_PT $A4_HEIGHT_PT] " +
                            "/Resources << /XObject << /Im0 $imgObjId 0 R >> >> " +
                            "/Contents $contentObjId 0 R >>\nendobj\n"
                    )

                    val contentCmd = "q $A4_WIDTH_PT 0 0 $A4_HEIGHT_PT 0 0 cm /Im0 Do Q\n"
                    val contentBytes = contentCmd.toByteArray(Charsets.US_ASCII)
                    offsets[contentObjId] = bytesWritten
                    writeAscii("$contentObjId 0 obj\n<< /Length ${contentBytes.size} >>\nstream\n")
                    writeRaw(contentBytes)
                    writeAscii("endstream\nendobj\n")

                    offsets[imgObjId] = bytesWritten
                    writeAscii(
                        "$imgObjId 0 obj\n" +
                            "<< /Type /XObject /Subtype /Image /Width $bmpW /Height $bmpH " +
                            "/ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /FlateDecode " +
                            "/Length ${compressed.size} >>\nstream\n"
                    )
                    writeRaw(compressed)
                    writeAscii("\nendstream\nendobj\n")
                }

                val xrefOffset = bytesWritten
                writeAscii("xref\n0 ${totalObjects + 1}\n")
                writeAscii("0000000000 65535 f \n")
                for (objId in 1..totalObjects) {
                    writeAscii(String.format(java.util.Locale.US, "%010d 00000 n \n", offsets[objId]))
                }
                writeAscii(
                    "trailer\n<< /Size ${totalObjects + 1} /Root 1 0 R >>\n" +
                        "startxref\n$xrefOffset\n%%EOF\n"
                )
            }
        } finally {
            pageBmp.recycle()
        }
    }

    fun exportBytesToShareUri(
        context: Context,
        bytes: ByteArray,
        fileNameWithExt: String
    ): Uri? {
        return try {
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            exportDir.listFiles()?.forEach { it.delete() }
            val outFile = File(exportDir, fileNameWithExt)
            FileOutputStream(outFile).use { it.write(bytes) }
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Extracts a Google Drive `fileId` from a shared Drive URL or raw file ID.
     * Supports:
     * - `https://drive.google.com/file/d/<fileId>/view?usp=sharing`
     * - `https://drive.google.com/open?id=<fileId>`
     * - `https://drive.google.com/uc?id=<fileId>`
     * - `slate://drive/<fileId>`
     * - Raw Drive file ID (`[a-zA-Z0-9_-]{18,120}`)
     */
    fun extractDriveFileId(rawInput: String): String? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null

        // Extract first URL if pasted with surrounding message text
        val urlCandidate = Regex("https?://\\S+|slate://drive/\\S+")
            .find(trimmed)
            ?.value
            ?.trimEnd('.', ',', ')', ']', '>', '"', '\'')
            ?: trimmed

        // 1. /file/d/{id} or /d/{id}
        val pathMatch = Regex("/d/([a-zA-Z0-9_-]{15,120})").find(urlCandidate)
        if (pathMatch != null) {
            return pathMatch.groupValues[1]
        }

        // 2. slate://drive/{id}
        val customSchemeMatch = Regex("^slate://drive/([a-zA-Z0-9_-]{15,120})").find(urlCandidate)
        if (customSchemeMatch != null) {
            return customSchemeMatch.groupValues[1]
        }

        // 3. ?id={id} or &id={id}
        val queryMatch = Regex("[?&]id=([a-zA-Z0-9_-]{15,120})").find(urlCandidate)
        if (queryMatch != null) {
            return queryMatch.groupValues[1]
        }

        // 4. Raw Drive file ID
        if (Regex("^[a-zA-Z0-9_-]{18,120}$").matches(urlCandidate)) {
            return urlCandidate
        }
        return null
    }
}
