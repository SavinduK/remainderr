package com.example.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt

class DocumentVaultStore(private val context: Context) {

    companion object {
        private const val VAULT_DIR_NAME = "document_vault"
        private const val MAX_IMAGE_DIM = 1920
        private const val JPEG_QUALITY = 82
        private const val PDF_MIN_BYTES_FOR_COMPRESSION = 160_000L
        private const val PDF_MAX_PAGES_FOR_COMPRESSION = 40
        private const val PDF_RENDER_TARGET_DIM = 1350
        private const val PDF_JPEG_QUALITY = 78

        val SUPPORTED_MIME_TYPES = arrayOf(
            "application/pdf",
            "image/jpeg",
            "image/png",
            "image/heic",
            "image/heif",
        )

        fun formatFileSize(bytes: Long): String {
            if (bytes <= 0L) return "0 B"
            val kb = bytes / 1024.0
            if (kb < 1.0) return "$bytes B"
            val mb = kb / 1024.0
            if (mb < 1.0) return "${kb.roundToInt()} KB"
            return String.format(Locale.US, "%.1f MB", mb)
        }

        fun md5Hex(bytes: ByteArray): String {
            val digest = MessageDigest.getInstance("MD5").digest(bytes)
            return digest.joinToString("") { "%02x".format(it) }
        }
    }

    fun getVaultDir(): File = File(context.filesDir, VAULT_DIR_NAME).apply { mkdirs() }

    suspend fun importAndCompress(
        uri: Uri,
        folderId: String?,
    ): Result<VaultDocumentEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val (displayName, mimeType, ext) = resolveFileMeta(uri)
            val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: throw IllegalStateException("Unable to read selected file.")
            if (rawBytes.isEmpty()) {
                throw IllegalStateException("Selected file is empty.")
            }

            val originalSize = rawBytes.size.toLong()
            val docId = UUID.randomUUID().toString()
            val cleanBaseName = displayName
                .substringBeforeLast('.')
                .replace(Regex("[^a-zA-Z0-9._ -]"), "_")
                .trim()
                .ifBlank { "Document_${System.currentTimeMillis()}" }

            val processed: ProcessedDocument = when {
                mimeType == "application/pdf" || ext == "pdf" -> {
                    compressPdfBytes(rawBytes)
                }
                ext in setOf("jpg", "jpeg", "png", "heic", "heif") ||
                    mimeType in setOf("image/jpeg", "image/jpg", "image/png", "image/heic", "image/heif") -> {
                    compressImageBytes(uri, rawBytes, ext, mimeType)
                }
                else -> {
                    throw IllegalArgumentException("Unsupported format ($displayName). Please choose PDF, JPG, PNG, or HEIC.")
                }
            }

            val safeExt = processed.extension.lowercase(Locale.US)
            val storedFileName = "${cleanBaseName.take(48).replace(' ', '_')}_${docId.take(6)}.$safeExt"
            val destFile = File(getVaultDir(), storedFileName)
            destFile.writeBytes(processed.bytes)

            val now = System.currentTimeMillis()
            VaultDocumentEntity(
                id = docId,
                folderId = folderId,
                title = cleanBaseName,
                fileName = storedFileName,
                mimeType = processed.mimeType,
                localPath = destFile.absolutePath,
                originalSizeBytes = originalSize,
                compressedSizeBytes = processed.bytes.size.toLong(),
                pageCount = processed.pageCount,
                fileMd5 = md5Hex(processed.bytes),
                driveFileId = "",
                createdAt = now,
                updatedAt = now,
            )
        }
    }

    suspend fun saveDownloadedBytes(
        docId: String,
        preferredFileName: String,
        bytes: ByteArray,
    ): Pair<String, String> = withContext(Dispatchers.IO) {
        val safeName = preferredFileName
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .ifBlank { "doc_${docId.take(8)}" }
        val destFile = File(getVaultDir(), "${docId.take(8)}_$safeName")
        destFile.writeBytes(bytes)
        destFile.absolutePath to md5Hex(bytes)
    }

    fun deleteLocalFile(localPath: String?) {
        if (localPath.isNullOrBlank()) return
        runCatching {
            val file = File(localPath)
            val vaultRoot = getVaultDir().absolutePath
            if (file.absolutePath.startsWith(vaultRoot) && file.exists()) {
                file.delete()
            }
        }
    }

    suspend fun renderPdfPreviewPages(
        filePath: String,
        maxPages: Int = 12,
        targetWidthPx: Int = 1080,
    ): List<Bitmap> = withContext(Dispatchers.IO) {
        val file = File(filePath)
        if (!file.exists()) return@withContext emptyList()
        runCatching {
            val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            pfd.use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    val count = renderer.pageCount.coerceAtMost(maxPages)
                    buildList {
                        for (index in 0 until count) {
                            renderer.openPage(index).use { page ->
                                val w = page.width.coerceAtLeast(1)
                                val h = page.height.coerceAtLeast(1)
                                val outW = targetWidthPx.coerceAtMost(1400)
                                val outH = ((h.toFloat() / w.toFloat()) * outW).roundToInt().coerceAtLeast(1)
                                val bmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
                                bmp.eraseColor(Color.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                add(bmp)
                            }
                        }
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private data class FileMeta(
        val displayName: String,
        val mimeType: String,
        val ext: String,
    )

    private data class ProcessedDocument(
        val bytes: ByteArray,
        val mimeType: String,
        val extension: String,
        val pageCount: Int,
    )

    private data class CompressedPdfPage(
        val pageWidthPt: Int,
        val pageHeightPt: Int,
        val imgW: Int,
        val imgH: Int,
        val jpegBytes: ByteArray,
    )

    private fun resolveFileMeta(uri: Uri): FileMeta {
        var displayName = ""
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) displayName = c.getString(idx).orEmpty()
                }
            }
        }
        val rawMime = context.contentResolver.getType(uri)?.lowercase(Locale.US).orEmpty()
        val extFromName = displayName.substringAfterLast('.', "").lowercase(Locale.US)
        val extFromMime = MimeTypeMap.getSingleton().getExtensionFromMimeType(rawMime)?.lowercase(Locale.US).orEmpty()
        val resolvedExt = extFromName.ifBlank { extFromMime }
        val resolvedMime = when {
            rawMime.isNotBlank() && rawMime != "application/octet-stream" -> rawMime
            resolvedExt == "pdf" -> "application/pdf"
            resolvedExt in setOf("jpg", "jpeg") -> "image/jpeg"
            resolvedExt == "png" -> "image/png"
            resolvedExt == "heic" -> "image/heic"
            resolvedExt == "heif" -> "image/heif"
            else -> rawMime
        }
        val safeName = displayName.ifBlank {
            "document.${resolvedExt.ifBlank { "bin" }}"
        }
        return FileMeta(displayName = safeName, mimeType = resolvedMime, ext = resolvedExt)
    }

    private fun compressImageBytes(
        uri: Uri,
        rawBytes: ByteArray,
        ext: String,
        mimeType: String,
    ): ProcessedDocument {
        val originalMime = when {
            mimeType.isNotBlank() -> mimeType
            ext == "png" -> "image/png"
            ext == "heic" -> "image/heic"
            ext == "heif" -> "image/heif"
            else -> "image/jpeg"
        }
        val originalExt = when (ext) {
            "jpeg", "jpg" -> "jpg"
            "png", "heic", "heif" -> ext
            else -> "jpg"
        }

        val (decoded, origMaxDim) = decodeScaledBitmap(uri, rawBytes) ?: return ProcessedDocument(
            bytes = rawBytes,
            mimeType = originalMime,
            extension = originalExt,
            pageCount = 1,
        )

        val keepPngAlpha = (originalExt == "png") && hasTransparentPixels(decoded)
        val outFormat = if (keepPngAlpha) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
        val outQuality = if (keepPngAlpha) 100 else JPEG_QUALITY
        val targetMime = if (keepPngAlpha) "image/png" else "image/jpeg"
        val targetExt = if (keepPngAlpha) "png" else "jpg"

        val baos = ByteArrayOutputStream()
        decoded.compress(outFormat, outQuality, baos)
        decoded.recycle()
        val encodedBytes = baos.toByteArray()

        val useOriginal = origMaxDim <= MAX_IMAGE_DIM &&
            originalExt != "heic" &&
            originalExt != "heif" &&
            rawBytes.size <= encodedBytes.size

        return if (useOriginal) {
            ProcessedDocument(
                bytes = rawBytes,
                mimeType = originalMime,
                extension = originalExt,
                pageCount = 1,
            )
        } else {
            ProcessedDocument(
                bytes = if (encodedBytes.size < rawBytes.size || origMaxDim > MAX_IMAGE_DIM || originalExt in setOf("heic", "heif")) {
                    encodedBytes
                } else {
                    rawBytes
                },
                mimeType = if (encodedBytes.size < rawBytes.size || origMaxDim > MAX_IMAGE_DIM || originalExt in setOf("heic", "heif")) {
                    targetMime
                } else {
                    originalMime
                },
                extension = if (encodedBytes.size < rawBytes.size || origMaxDim > MAX_IMAGE_DIM || originalExt in setOf("heic", "heif")) {
                    targetExt
                } else {
                    originalExt
                },
                pageCount = 1,
            )
        }
    }

    private fun decodeScaledBitmap(uri: Uri, rawBytes: ByteArray): Pair<Bitmap, Int>? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            var origMaxDim = 0
            val bmp = runCatching {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    val w = info.size.width
                    val h = info.size.height
                    origMaxDim = maxOf(w, h)
                    if (origMaxDim > MAX_IMAGE_DIM) {
                        val scale = MAX_IMAGE_DIM.toFloat() / origMaxDim.toFloat()
                        decoder.setTargetSize(
                            (w * scale).roundToInt().coerceAtLeast(1),
                            (h * scale).roundToInt().coerceAtLeast(1),
                        )
                    }
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
            }.getOrNull()
            if (bmp != null) return bmp to origMaxDim
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
        val w = bounds.outWidth
        val h = bounds.outHeight
        if (w <= 0 || h <= 0) return null
        val origMax = maxOf(w, h)

        var sampleSize = 1
        while ((w / sampleSize) > MAX_IMAGE_DIM * 2 || (h / sampleSize) > MAX_IMAGE_DIM * 2) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, opts) ?: return null
        val curMax = maxOf(decoded.width, decoded.height)
        val finalBmp = if (curMax > MAX_IMAGE_DIM) {
            val scale = MAX_IMAGE_DIM.toFloat() / curMax.toFloat()
            Bitmap.createScaledBitmap(
                decoded,
                (decoded.width * scale).roundToInt().coerceAtLeast(1),
                (decoded.height * scale).roundToInt().coerceAtLeast(1),
                true,
            ).also {
                if (it != decoded) decoded.recycle()
            }
        } else {
            decoded
        }
        return finalBmp to origMax
    }

    private fun hasTransparentPixels(bitmap: Bitmap): Boolean {
        if (!bitmap.hasAlpha()) return false
        val stepX = (bitmap.width / 16).coerceAtLeast(1)
        val stepY = (bitmap.height / 16).coerceAtLeast(1)
        var y = 0
        while (y < bitmap.height) {
            var x = 0
            while (x < bitmap.width) {
                if (Color.alpha(bitmap.getPixel(x, y)) < 250) return true
                x += stepX
            }
            y += stepY
        }
        return false
    }

    private fun compressPdfBytes(rawBytes: ByteArray): ProcessedDocument {
        val tempFile = File.createTempFile("pdf_in_", ".pdf", context.cacheDir)
        try {
            tempFile.writeBytes(rawBytes)
            val pfd = ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY)
            val pageCount: Int
            val compressedPages = mutableListOf<CompressedPdfPage>()

            pfd.use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    pageCount = renderer.pageCount.coerceAtLeast(1)
                    val shouldAttemptCompression = rawBytes.size.toLong() > PDF_MIN_BYTES_FOR_COMPRESSION &&
                        renderer.pageCount in 1..PDF_MAX_PAGES_FOR_COMPRESSION
                    if (!shouldAttemptCompression) {
                        return ProcessedDocument(
                            bytes = rawBytes,
                            mimeType = "application/pdf",
                            extension = "pdf",
                            pageCount = pageCount,
                        )
                    }

                    for (idx in 0 until renderer.pageCount) {
                        renderer.openPage(idx).use { page ->
                            val ptW = page.width.coerceAtLeast(1)
                            val ptH = page.height.coerceAtLeast(1)
                            val maxPt = maxOf(ptW, ptH).toFloat()
                            val scale = (PDF_RENDER_TARGET_DIM.toFloat() / maxPt).coerceIn(0.4f, 2.2f)
                            val imgW = (ptW * scale).roundToInt().coerceIn(200, 1600)
                            val imgH = (ptH * scale).roundToInt().coerceIn(200, 1600)

                            val bmp = Bitmap.createBitmap(imgW, imgH, Bitmap.Config.ARGB_8888)
                            Canvas(bmp).drawColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                            val jpegOut = ByteArrayOutputStream()
                            bmp.compress(Bitmap.CompressFormat.JPEG, PDF_JPEG_QUALITY, jpegOut)
                            bmp.recycle()

                            compressedPages.add(
                                CompressedPdfPage(
                                    pageWidthPt = ptW,
                                    pageHeightPt = ptH,
                                    imgW = imgW,
                                    imgH = imgH,
                                    jpegBytes = jpegOut.toByteArray(),
                                ),
                            )
                        }
                    }
                }
            }

            if (compressedPages.isEmpty()) {
                return ProcessedDocument(
                    bytes = rawBytes,
                    mimeType = "application/pdf",
                    extension = "pdf",
                    pageCount = pageCount,
                )
            }

            val compressedPdf = buildJpegPdf(compressedPages)
            val useCompressed = compressedPdf.isNotEmpty() && compressedPdf.size < (rawBytes.size * 0.96).toInt()
            return ProcessedDocument(
                bytes = if (useCompressed) compressedPdf else rawBytes,
                mimeType = "application/pdf",
                extension = "pdf",
                pageCount = pageCount,
            )
        } catch (_: Throwable) {
            return ProcessedDocument(
                bytes = rawBytes,
                mimeType = "application/pdf",
                extension = "pdf",
                pageCount = 1,
            )
        } finally {
            runCatching { tempFile.delete() }
        }
    }

    private fun buildJpegPdf(pages: List<CompressedPdfPage>): ByteArray {
        val baos = ByteArrayOutputStream()
        fun writeAscii(s: String) {
            baos.write(s.toByteArray(Charsets.US_ASCII))
        }

        // Standard PDF 1.4 header + binary comment bytes
        writeAscii("%PDF-1.4\n")
        baos.write(byteArrayOf(0x25, 0xE2.toByte(), 0xE3.toByte(), 0xCF.toByte(), 0xD3.toByte(), 0x0A))

        val totalObjects = 1 + 2 + pages.size * 3 // 0 unused + Catalog(1) + Pages(2) + 3 per page
        val offsets = IntArray(totalObjects)
        val pageObjIds = List(pages.size) { index -> 3 + index * 3 }

        // Object 1: Catalog
        offsets[1] = baos.size()
        writeAscii("1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n")

        // Object 2: Pages
        offsets[2] = baos.size()
        val kidsRef = pageObjIds.joinToString(" ") { "$it 0 R" }
        writeAscii("2 0 obj\n<< /Type /Pages /Kids [$kidsRef] /Count ${pages.size} >>\nendobj\n")

        pages.forEachIndexed { idx, p ->
            val pageObjId = 3 + idx * 3
            val imgObjId = 4 + idx * 3
            val contentObjId = 5 + idx * 3

            // Page object
            offsets[pageObjId] = baos.size()
            writeAscii(
                "$pageObjId 0 obj\n" +
                    "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 ${p.pageWidthPt} ${p.pageHeightPt}] " +
                    "/Resources << /XObject << /Im0 $imgObjId 0 R >> >> " +
                    "/Contents $contentObjId 0 R >>\n" +
                    "endobj\n",
            )

            // Image XObject (DCTDecode JPEG)
            offsets[imgObjId] = baos.size()
            writeAscii(
                "$imgObjId 0 obj\n" +
                    "<< /Type /XObject /Subtype /Image /Width ${p.imgW} /Height ${p.imgH} " +
                    "/ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length ${p.jpegBytes.size} >>\n" +
                    "stream\n",
            )
            baos.write(p.jpegBytes)
            writeAscii("\nendstream\nendobj\n")

            // Content stream drawing image scaled to page MediaBox
            val cmd = "q ${p.pageWidthPt} 0 0 ${p.pageHeightPt} 0 0 cm /Im0 Do Q"
            val cmdBytes = cmd.toByteArray(Charsets.US_ASCII)
            offsets[contentObjId] = baos.size()
            writeAscii("$contentObjId 0 obj\n<< /Length ${cmdBytes.size} >>\nstream\n")
            baos.write(cmdBytes)
            writeAscii("\nendstream\nendobj\n")
        }

        val xrefOffset = baos.size()
        writeAscii("xref\n0 $totalObjects\n")
        writeAscii("0000000000 65535 f \n")
        for (objId in 1 until totalObjects) {
            writeAscii(String.format(Locale.US, "%010d 00000 n \n", offsets[objId]))
        }
        writeAscii("trailer\n<< /Size $totalObjects /Root 1 0 R >>\nstartxref\n$xrefOffset\n%%EOF\n")

        return baos.toByteArray()
    }
}
