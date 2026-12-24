package com.savindu.slate.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.savindu.slate.R
import com.savindu.slate.model.DefaultFavourites
import com.savindu.slate.model.PageTemplate
import com.savindu.slate.model.PenType
import com.savindu.slate.model.PlacedImageItem
import com.savindu.slate.model.ShapeItem
import com.savindu.slate.model.ShapeKind
import com.savindu.slate.model.SlateDocument
import com.savindu.slate.model.SlateFolder
import com.savindu.slate.model.SlateMode
import com.savindu.slate.model.SlateSummary
import com.savindu.slate.model.StrokeItem
import com.savindu.slate.model.StrokePoint
import com.savindu.slate.model.TextBoxItem
import com.savindu.slate.model.ToolPreset
import com.savindu.slate.model.ToolType
import com.savindu.slate.sync.SlateCrdtMerger
import com.savindu.slate.ui.canvas.StrokeRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Ultra-compact binary & plain-file storage in internal storage (no Room, zero heavy libraries).
 *
 * Directory structure under context.filesDir:
 * - slates/slate_<uuid>.slate  (Compact binary v2 format with CRDT timestamps, tombstones & version counter)
 * - thumbnails/slate_<uuid>.png (Small preview thumbnail for Home grid & Drive sync)
 * - images/img_<sha256>.webp    (Content-addressed images by SHA-256 hash so each is stored & uploaded once)
 * - slate_prefs.bin             (Theme mode + 3 Favourite tool slots + Hand Draw preference)
 */
class SlateRepository(private val context: Context) {

    private val slatesDir = File(context.filesDir, "slates").apply { mkdirs() }
    private val thumbsDir = File(context.filesDir, "thumbnails").apply { mkdirs() }
    private val imagesDir = File(context.filesDir, "images").apply { mkdirs() }
    private val prefsFile = File(context.filesDir, "slate_prefs.bin")
    private val foldersFile = File(context.filesDir, "slate_folders.bin")
    private val disabledBackupFile = File(context.filesDir, "disabled_backups.bin")
    private val disabledBackupIds = java.util.Collections.synchronizedSet(HashSet<String>())
    private val noteDocsFile = File(context.filesDir, "note_docs.bin")
    private val notePreviews = java.util.Collections.synchronizedMap(HashMap<String, String>())
    private val noteCardColors = java.util.Collections.synchronizedMap(HashMap<String, Long>())
    private val noteDocsMeta = java.util.Collections.synchronizedMap(HashMap<String, NoteMetaRecord>())

    private val ioMutex = Mutex()
    private val bitmapCache = LinkedHashMap<String, Bitmap>(16, 0.75f, true)

    private data class NoteMetaRecord(
        val preview: String = "",
        val colorArgb: Long = 0L,
        val updatedAt: Long = 0L,
        val version: Long = 1L,
        val noteUpdatedAt: Long = 0L,
        val noteColorUpdatedAt: Long = 0L
    )

    init {
        try {
            if (disabledBackupFile.exists()) {
                DataInputStream(BufferedInputStream(FileInputStream(disabledBackupFile))).use { inp ->
                    val count = inp.readInt().coerceIn(0, 10000)
                    repeat(count) {
                        disabledBackupIds.add(inp.readUTF())
                    }
                }
            }
        } catch (_: Exception) {
        }
        try {
            if (noteDocsFile.exists()) {
                DataInputStream(BufferedInputStream(FileInputStream(noteDocsFile))).use { inp ->
                    val firstInt = inp.readInt()
                    when (firstInt) {
                        NOTE_DOCS_MAGIC_V4 -> {
                            val previewCount = inp.readInt().coerceIn(0, 10000)
                            repeat(previewCount) {
                                val id = inp.readUTF()
                                val preview = inp.readUTF()
                                if (id.isNotBlank()) {
                                    notePreviews[id] = preview
                                }
                            }
                            val colorCount = inp.readInt().coerceIn(0, 10000)
                            repeat(colorCount) {
                                val id = inp.readUTF()
                                val colorArgb = inp.readLong()
                                if (id.isNotBlank() && colorArgb != 0L) {
                                    noteCardColors[id] = colorArgb
                                }
                            }
                            val metaCount = inp.readInt().coerceIn(0, 10000)
                            repeat(metaCount) {
                                val id = inp.readUTF()
                                val updatedAt = inp.readLong()
                                val version = inp.readLong()
                                val noteUpdatedAt = inp.readLong()
                                val noteColorUpdatedAt = inp.readLong()
                                if (id.isNotBlank()) {
                                    noteDocsMeta[id] = NoteMetaRecord(
                                        preview = notePreviews[id].orEmpty(),
                                        colorArgb = noteCardColors[id] ?: 0L,
                                        updatedAt = updatedAt,
                                        version = version,
                                        noteUpdatedAt = noteUpdatedAt,
                                        noteColorUpdatedAt = noteColorUpdatedAt
                                    )
                                }
                            }
                        }
                        NOTE_DOCS_MAGIC_V3 -> {
                            val previewCount = inp.readInt().coerceIn(0, 10000)
                            repeat(previewCount) {
                                val id = inp.readUTF()
                                val preview = inp.readUTF()
                                if (id.isNotBlank()) {
                                    notePreviews[id] = preview
                                }
                            }
                            val colorCount = inp.readInt().coerceIn(0, 10000)
                            repeat(colorCount) {
                                val id = inp.readUTF()
                                val colorArgb = inp.readLong()
                                if (id.isNotBlank() && colorArgb != 0L) {
                                    noteCardColors[id] = colorArgb
                                }
                            }
                        }
                        NOTE_DOCS_MAGIC_V2 -> {
                            val count = inp.readInt().coerceIn(0, 10000)
                            repeat(count) {
                                val id = inp.readUTF()
                                val preview = inp.readUTF()
                                val colorArgb = inp.readLong()
                                if (id.isNotBlank()) {
                                    notePreviews[id] = preview
                                    if (colorArgb != 0L) {
                                        noteCardColors[id] = colorArgb
                                    }
                                }
                            }
                        }
                        else -> {
                            val count = firstInt.coerceIn(0, 10000)
                            repeat(count) {
                                val id = inp.readUTF()
                                val preview = inp.readUTF()
                                if (id.isNotBlank()) {
                                    notePreviews[id] = preview
                                }
                            }
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }
    }

    private data class FoldersIndexState(
        val folders: MutableList<SlateFolder> = ArrayList(),
        val slateFolderMap: LinkedHashMap<String, String> = LinkedHashMap()
    )

    companion object {
        private const val MAGIC = 0x534C4154 // "SLAT"
        private const val FORMAT_VERSION_V1 = 1
        private const val FORMAT_VERSION_V2 = 2
        private const val FORMAT_VERSION_V3 = 3
        private const val FORMAT_VERSION_V4 = 4
        private const val FORMAT_VERSION_V5 = 5
        private const val FORMAT_VERSION_V6 = 6
        private const val FORMAT_VERSION_V7 = 7
        private const val FORMAT_VERSION_V8 = 8
        private const val FORMAT_VERSION_V9 = 9
        private const val FORMAT_VERSION_V10 = 10
        private const val NOTE_DOCS_MAGIC_V2 = -0x534E4F54
        private const val NOTE_DOCS_MAGIC_V3 = -0x534E4F53
        private const val NOTE_DOCS_MAGIC_V4 = -0x534E4F52
        private const val PREFS_MAGIC = 0x53505246 // "SPRF"
        private const val PREFS_MAGIC_V2 = 0x53505232 // "SPR2"
        private const val FOLDERS_MAGIC = 0x53464C44 // "SFLD"
        private const val FOLDERS_VERSION = 1

        private fun decodeLegacyToolOrdinal(ord: Int, formatVersion: Int): ToolType {
            if (formatVersion <= FORMAT_VERSION_V3) {
                return when (ord) {
                    0 -> ToolType.PEN
                    1 -> ToolType.ERASER
                    2 -> ToolType.HIGHLIGHTER
                    3 -> ToolType.TEXT
                    4 -> ToolType.SELECT
                    else -> ToolType.PEN
                }
            }
            return ToolType.entries.getOrElse(ord) { ToolType.PEN }
        }

        fun slateDriveFileName(slateId: String): String = "slate_$slateId.slate"
        fun noteTxtFileName(slateId: String): String = "note_$slateId.txt"
        fun thumbDriveFileName(slateId: String): String = "slate_$slateId.png"

        fun extractSlateIdFromFileName(name: String): String? {
            if (!name.endsWith(".slate")) return null
            val stem = name.removeSuffix(".slate")
            return stem.removePrefix("slate_").takeIf { it.isNotBlank() }
        }

        fun extractNoteIdFromFileName(name: String): String? {
            if (!name.endsWith(".txt")) return null
            val stem = name.removeSuffix(".txt")
            return stem.removePrefix("note_").takeIf { it.isNotBlank() }
        }

        fun serializeDocumentToBytes(doc: SlateDocument): ByteArray {
            val baos = ByteArrayOutputStream(2048)
            DataOutputStream(baos).use { out ->
                writeDocumentStream(out, doc)
            }
            return baos.toByteArray()
        }

        fun deserializeDocumentFromBytes(bytes: ByteArray): SlateDocument? {
            return try {
                DataInputStream(ByteArrayInputStream(bytes)).use { inp ->
                    readDocumentStream(inp)
                }
            } catch (_: Exception) {
                null
            }
        }

        internal fun readDocumentFromDataInput(inp: DataInputStream): SlateDocument? =
            readDocumentStream(inp)

        private fun writeDocumentStream(out: DataOutputStream, doc: SlateDocument) {
            out.writeInt(MAGIC)
            out.writeInt(FORMAT_VERSION_V10)
            out.writeUTF(doc.id)
            out.writeUTF(doc.title)
            out.writeLong(doc.updatedAt)

            out.writeInt(doc.strokes.size)
            for (s in doc.strokes) {
                out.writeUTF(s.id)
                out.writeInt(s.tool.ordinal)
                out.writeLong(s.colorArgb)
                out.writeFloat(s.size)
                out.writeFloat(s.opacity)
                out.writeInt(s.points.size)
                for (p in s.points) {
                    out.writeFloat(p.x)
                    out.writeFloat(p.y)
                    out.writeFloat(p.pressure)
                }
            }

            out.writeInt(doc.texts.size)
            for (t in doc.texts) {
                out.writeUTF(t.id)
                out.writeUTF(t.text)
                out.writeFloat(t.x)
                out.writeFloat(t.y)
                out.writeFloat(t.fontSize)
                out.writeFloat(t.scale)
                out.writeLong(t.colorArgb)
            }

            out.writeInt(doc.images.size)
            for (img in doc.images) {
                out.writeUTF(img.id)
                out.writeUTF(img.fileName)
                out.writeFloat(img.x)
                out.writeFloat(img.y)
                out.writeFloat(img.width)
                out.writeFloat(img.height)
                out.writeFloat(img.scale)
                out.writeFloat(img.rotation)
            }

            // V2 CRDT Trailer: monotonic version, title timestamp, item timestamps, deletion tombstones
            out.writeLong(doc.version)
            out.writeLong(doc.titleUpdatedAt)
            for (s in doc.strokes) {
                out.writeLong(s.updatedAt)
            }
            for (t in doc.texts) {
                out.writeLong(t.updatedAt)
            }
            for (img in doc.images) {
                out.writeLong(img.updatedAt)
            }
            out.writeInt(doc.deletedItemIds.size)
            for ((delId, delTs) in doc.deletedItemIds) {
                out.writeUTF(delId)
                out.writeLong(delTs)
            }

            // V3 Folder Trailer: optional folderId + folderUpdatedAt
            val cleanFolderId = doc.folderId?.takeIf { it.isNotBlank() }
            out.writeBoolean(cleanFolderId != null)
            if (cleanFolderId != null) {
                out.writeUTF(cleanFolderId)
            }
            out.writeLong(doc.folderUpdatedAt)

            // V4 Shapes Trailer: geometric shapes with embedded text fields + CRDT timestamps
            out.writeInt(doc.shapes.size)
            for (sh in doc.shapes) {
                out.writeUTF(sh.id)
                out.writeUTF(sh.kind.name)
                out.writeFloat(sh.x)
                out.writeFloat(sh.y)
                out.writeFloat(sh.width)
                out.writeFloat(sh.height)
                out.writeLong(sh.strokeColorArgb)
                out.writeFloat(sh.strokeWidth)
                out.writeFloat(sh.fillAlpha)
                out.writeUTF(sh.text)
                out.writeFloat(sh.fontSize)
                out.writeLong(sh.textColorArgb)
                out.writeLong(sh.updatedAt)
            }

            // V5 Page Template Trailer: template name + CRDT LWW timestamp
            out.writeUTF(doc.pageTemplate.name)
            out.writeLong(doc.templateUpdatedAt)

            // V6 PenType & Stroke Speed Trailer
            for (s in doc.strokes) {
                out.writeUTF(s.penType.name)
                val hasSpeed = s.points.any { it.speed > 0.001f }
                out.writeBoolean(hasSpeed)
                if (hasSpeed) {
                    for (p in s.points) {
                        out.writeFloat(p.speed)
                    }
                }
            }

            // V7 Per-Slate Cloud Backup Toggle Trailer
            out.writeBoolean(doc.backupEnabled)

            // V8/V9 Text Note Mode Trailer
            out.writeUTF(doc.mode.name)
            val noteBytes = doc.noteText.toByteArray(Charsets.UTF_8)
            out.writeInt(noteBytes.size)
            out.write(noteBytes)
            out.writeLong(doc.noteUpdatedAt)

            // V10 Text Note Card Color Trailer
            out.writeLong(doc.noteColorArgb)
            out.writeLong(doc.noteColorUpdatedAt)
        }

        private fun readDocumentStream(inp: DataInputStream): SlateDocument? {
            if (inp.readInt() != MAGIC) return null
            val formatVersion = inp.readInt()
            if (formatVersion !in FORMAT_VERSION_V1..FORMAT_VERSION_V10) return null

            val docId = inp.readUTF()
            val title = inp.readUTF()
            val updatedAt = inp.readLong()

            val strokeCount = inp.readInt().coerceAtLeast(0)
            val rawStrokes = ArrayList<StrokeItem>(strokeCount)
            repeat(strokeCount) {
                val sId = inp.readUTF()
                val toolOrd = inp.readInt()
                val tool = decodeLegacyToolOrdinal(toolOrd, formatVersion)
                val color = inp.readLong()
                val size = inp.readFloat()
                val opacity = inp.readFloat()
                val ptCount = inp.readInt().coerceAtLeast(0)
                val pts = ArrayList<StrokePoint>(ptCount)
                repeat(ptCount) {
                    pts.add(
                        StrokePoint(
                            x = inp.readFloat(),
                            y = inp.readFloat(),
                            pressure = inp.readFloat()
                        )
                    )
                }
                rawStrokes.add(
                    StrokeItem(
                        id = sId,
                        tool = tool,
                        colorArgb = color,
                        size = size,
                        opacity = opacity,
                        points = pts,
                        updatedAt = updatedAt
                    )
                )
            }

            val textCount = inp.readInt().coerceAtLeast(0)
            val rawTexts = ArrayList<TextBoxItem>(textCount)
            repeat(textCount) {
                rawTexts.add(
                    TextBoxItem(
                        id = inp.readUTF(),
                        text = inp.readUTF(),
                        x = inp.readFloat(),
                        y = inp.readFloat(),
                        fontSize = inp.readFloat(),
                        scale = inp.readFloat(),
                        colorArgb = inp.readLong(),
                        updatedAt = updatedAt
                    )
                )
            }

            val imgCount = inp.readInt().coerceAtLeast(0)
            val rawImages = ArrayList<PlacedImageItem>(imgCount)
            repeat(imgCount) {
                rawImages.add(
                    PlacedImageItem(
                        id = inp.readUTF(),
                        fileName = inp.readUTF(),
                        x = inp.readFloat(),
                        y = inp.readFloat(),
                        width = inp.readFloat(),
                        height = inp.readFloat(),
                        scale = inp.readFloat(),
                        rotation = inp.readFloat(),
                        updatedAt = updatedAt
                    )
                )
            }

            if (formatVersion == FORMAT_VERSION_V1) {
                return SlateDocument(
                    id = docId,
                    title = title,
                    updatedAt = updatedAt,
                    strokes = rawStrokes,
                    texts = rawTexts,
                    images = rawImages,
                    version = 1L,
                    titleUpdatedAt = updatedAt,
                    deletedItemIds = emptyMap()
                )
            }

            // Read V2 CRDT Trailer safely
            val docVersion = inp.readLong()
            val titleUpdatedAt = inp.readLong()
            val strokes = rawStrokes.map { it.copy(updatedAt = inp.readLong()) }
            val texts = rawTexts.map { it.copy(updatedAt = inp.readLong()) }
            val images = rawImages.map { it.copy(updatedAt = inp.readLong()) }
            val tombCount = inp.readInt().coerceIn(0, 5000)
            val tombstones = LinkedHashMap<String, Long>(tombCount)
            repeat(tombCount) {
                val delId = inp.readUTF()
                val delTs = inp.readLong()
                tombstones[delId] = delTs
            }

            var folderId: String? = null
            var folderUpdatedAt = 0L
            if (formatVersion >= FORMAT_VERSION_V3) {
                try {
                    val hasFolder = inp.readBoolean()
                    if (hasFolder) {
                        folderId = inp.readUTF().takeIf { it.isNotBlank() }
                    }
                    folderUpdatedAt = inp.readLong()
                } catch (_: Exception) {
                    folderId = null
                    folderUpdatedAt = 0L
                }
            }

            val shapes = ArrayList<ShapeItem>()
            if (formatVersion >= FORMAT_VERSION_V4) {
                try {
                    val shapeCount = inp.readInt().coerceIn(0, 2000)
                    repeat(shapeCount) {
                        val sId = inp.readUTF()
                        val kindName = inp.readUTF()
                        val kind = try {
                            ShapeKind.valueOf(kindName)
                        } catch (_: Exception) {
                            ShapeKind.ROUNDED_RECT
                        }
                        val sx = inp.readFloat()
                        val sy = inp.readFloat()
                        val sw = inp.readFloat()
                        val sh = inp.readFloat()
                        val sColor = inp.readLong()
                        val sWidth = inp.readFloat()
                        val sFill = inp.readFloat()
                        val sText = inp.readUTF()
                        val sFontSize = inp.readFloat()
                        val sTextColor = inp.readLong()
                        val sUpdatedAt = inp.readLong()
                        shapes.add(
                            ShapeItem(
                                id = sId,
                                kind = kind,
                                x = sx,
                                y = sy,
                                width = sw,
                                height = sh,
                                strokeColorArgb = sColor,
                                strokeWidth = sWidth,
                                fillAlpha = sFill,
                                text = sText,
                                fontSize = sFontSize,
                                textColorArgb = sTextColor,
                                updatedAt = sUpdatedAt
                            )
                        )
                    }
                } catch (_: Exception) {
                }
            }

            var pageTemplate = PageTemplate.BLANK
            var templateUpdatedAt = 0L
            if (formatVersion >= FORMAT_VERSION_V5) {
                try {
                    val tmplName = inp.readUTF()
                    pageTemplate = try {
                        PageTemplate.valueOf(tmplName)
                    } catch (_: Exception) {
                        PageTemplate.BLANK
                    }
                    templateUpdatedAt = inp.readLong()
                } catch (_: Exception) {
                    pageTemplate = PageTemplate.BLANK
                    templateUpdatedAt = 0L
                }
            }

            var finalStrokes = strokes
            if (formatVersion >= FORMAT_VERSION_V6) {
                try {
                    val upgradedStrokes = ArrayList<StrokeItem>(strokes.size)
                    for (s in strokes) {
                        val ptName = inp.readUTF()
                        val penType = try {
                            PenType.valueOf(ptName)
                        } catch (_: Exception) {
                            PenType.PEN
                        }
                        val hasSpeed = inp.readBoolean()
                        val upgradedPts = if (hasSpeed) {
                            s.points.map { p -> p.copy(speed = inp.readFloat()) }
                        } else {
                            s.points
                        }
                        upgradedStrokes.add(s.copy(penType = penType, points = upgradedPts))
                    }
                    finalStrokes = upgradedStrokes
                } catch (_: Exception) {
                    finalStrokes = strokes
                }
            }

            var backupEnabled = true
            if (formatVersion >= FORMAT_VERSION_V7) {
                try {
                    backupEnabled = inp.readBoolean()
                } catch (_: Exception) {
                    backupEnabled = true
                }
            }

            var docMode = SlateMode.CANVAS
            var noteText = ""
            var noteUpdatedAt = updatedAt
            if (formatVersion >= FORMAT_VERSION_V8) {
                try {
                    val modeName = inp.readUTF()
                    docMode = try {
                        SlateMode.valueOf(modeName)
                    } catch (_: Exception) {
                        SlateMode.CANVAS
                    }
                    noteText = if (formatVersion >= FORMAT_VERSION_V9) {
                        val len = inp.readInt().coerceIn(0, 16 * 1024 * 1024)
                        val bytes = ByteArray(len)
                        inp.readFully(bytes)
                        String(bytes, Charsets.UTF_8)
                    } else {
                        inp.readUTF()
                    }
                    noteUpdatedAt = inp.readLong()
                } catch (_: Exception) {
                    docMode = SlateMode.CANVAS
                    noteText = ""
                    noteUpdatedAt = updatedAt
                }
            }

            var noteColorArgb = 0L
            var noteColorUpdatedAt = 0L
            if (formatVersion >= FORMAT_VERSION_V10) {
                try {
                    noteColorArgb = inp.readLong()
                    noteColorUpdatedAt = inp.readLong()
                } catch (_: Exception) {
                    noteColorArgb = 0L
                    noteColorUpdatedAt = 0L
                }
            }

            return SlateDocument(
                id = docId,
                title = title,
                updatedAt = updatedAt,
                strokes = finalStrokes,
                texts = texts,
                images = images,
                shapes = shapes,
                version = docVersion,
                titleUpdatedAt = titleUpdatedAt,
                deletedItemIds = tombstones,
                folderId = folderId,
                folderUpdatedAt = folderUpdatedAt,
                pageTemplate = pageTemplate,
                templateUpdatedAt = templateUpdatedAt,
                backupEnabled = backupEnabled,
                mode = docMode,
                noteText = noteText,
                noteUpdatedAt = noteUpdatedAt,
                noteColorArgb = noteColorArgb,
                noteColorUpdatedAt = noteColorUpdatedAt
            )
        }

        fun sha256HexPrefix(bytes: ByteArray, hexChars: Int = 32): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
            val sb = StringBuilder(digest.size * 2)
            for (b in digest) {
                sb.append(String.format("%02x", b))
            }
            return sb.substring(0, hexChars.coerceAtMost(sb.length))
        }
    }

    data class AppPreferences(
        val darkModeOverride: Boolean?, // null = follow system, true = dark, false = light
        val favourites: List<ToolPreset>,
        val activeFavouriteIndex: Int,
        val handDrawEnabled: Boolean = false,
        val lockHorizontalScroll: Boolean = false,
        val lockVerticalScroll: Boolean = false,
        val zoomLocked: Boolean = false,
        val favouritesOnLeft: Boolean = false,
        val favouritesVerticalBias: Float = 0.5f,
        val sPenHoldToErase: Boolean = true,
        val activePenType: PenType = PenType.PEN,
        val autoStraightenLines: Boolean = false,
        val showHorizontalToolbar: Boolean = true,
        val horizontalToolbarCollapsed: Boolean = false
    )

    private fun resolveExistingSlateFileUnlocked(slateId: String): File? {
        val canonical = File(slatesDir, slateDriveFileName(slateId))
        if (canonical.exists()) return canonical
        val legacy = File(slatesDir, "$slateId.slate")
        if (legacy.exists()) return legacy
        return null
    }

    private fun resolveExistingNoteTxtFileUnlocked(slateId: String): File? {
        val canonical = File(slatesDir, noteTxtFileName(slateId))
        if (canonical.exists()) return canonical
        val legacy = File(slatesDir, "$slateId.txt")
        if (legacy.exists()) return legacy
        return null
    }

    private fun resolveExistingThumbFileUnlocked(slateId: String): File? {
        val canonical = File(thumbsDir, thumbDriveFileName(slateId))
        if (canonical.exists()) return canonical
        val legacy = File(thumbsDir, "$slateId.png")
        if (legacy.exists()) return legacy
        return null
    }

    fun doesSlateExist(slateId: String): Boolean {
        return resolveExistingNoteTxtFileUnlocked(slateId) != null ||
            resolveExistingSlateFileUnlocked(slateId) != null
    }

    fun getNoteTxtFile(slateId: String): File {
        val canonical = File(slatesDir, noteTxtFileName(slateId))
        if (canonical.exists()) return canonical
        val legacy = File(slatesDir, "$slateId.txt")
        return if (legacy.exists()) legacy else canonical
    }

    fun getSlateBinaryFile(slateId: String): File {
        val canonical = File(slatesDir, slateDriveFileName(slateId))
        if (canonical.exists()) return canonical
        val legacy = File(slatesDir, "$slateId.slate")
        return if (legacy.exists()) legacy else canonical
    }

    fun getThumbnailFile(slateId: String): File {
        val canonical = File(thumbsDir, thumbDriveFileName(slateId))
        if (canonical.exists()) return canonical
        val legacy = File(thumbsDir, "$slateId.png")
        return if (legacy.exists()) legacy else canonical
    }

    fun getImageFile(fileName: String): File = File(imagesDir, fileName)

    suspend fun saveDownloadedImageBytes(fileName: String, bytes: ByteArray) =
        withContext(Dispatchers.IO) {
            ioMutex.withLock {
                val target = File(imagesDir, fileName)
                if (!target.exists() || target.length() == 0L) {
                    val tmp = File(imagesDir, "$fileName.tmp")
                    FileOutputStream(tmp).use { it.write(bytes) }
                    tmp.renameTo(target)
                }
            }
        }

    suspend fun saveDownloadedThumbnailBytes(slateId: String, bytes: ByteArray) =
        withContext(Dispatchers.IO) {
            ioMutex.withLock {
                val target = File(thumbsDir, thumbDriveFileName(slateId))
                val tmp = File(thumbsDir, "slate_$slateId.png.tmp")
                FileOutputStream(tmp).use { it.write(bytes) }
                tmp.renameTo(target)
            }
        }

    suspend fun loadPreferences(): AppPreferences = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            loadPreferencesUnlocked()
        }
    }

    private fun loadPreferencesUnlocked(): AppPreferences {
        if (!prefsFile.exists()) {
            return AppPreferences(
                darkModeOverride = false,
                favourites = DefaultFavourites,
                activeFavouriteIndex = 0,
                handDrawEnabled = false
            )
        }
        return try {
            DataInputStream(BufferedInputStream(FileInputStream(prefsFile))).use { inp ->
                val magic = inp.readInt()
                if (magic != PREFS_MAGIC && magic != PREFS_MAGIC_V2) {
                    throw IllegalStateException("Bad prefs magic")
                }
                val isV2 = magic == PREFS_MAGIC_V2
                val darkFlag = inp.readByte().toInt()
                val darkOverride = when (darkFlag) {
                    1 -> true
                    0 -> false
                    else -> null
                }
                val activeIdx = inp.readInt()
                val rawCount = inp.readInt()
                val count = rawCount.coerceIn(0, 12)
                val favs = ArrayList<ToolPreset>(count)
                repeat(count) {
                    val toolOrd = inp.readInt()
                    val tool = when (toolOrd) {
                        2 -> ToolType.HIGHLIGHTER
                        else -> ToolType.PEN
                    }
                    val color = inp.readLong()
                    val size = inp.readFloat()
                    val opacity = inp.readFloat()
                    favs.add(ToolPreset(tool, color, size, opacity))
                }
                val handDraw = try {
                    if (inp.available() > 0) inp.readBoolean() else false
                } catch (_: Exception) {
                    false
                }
                val lockHorizontal = try {
                    if (inp.available() > 0) inp.readBoolean() else false
                } catch (_: Exception) {
                    false
                }
                val lockVertical = try {
                    if (inp.available() > 0) inp.readBoolean() else false
                } catch (_: Exception) {
                    false
                }
                val zoomLocked = try {
                    if (inp.available() > 0) inp.readBoolean() else false
                } catch (_: Exception) {
                    false
                }
                val favouritesOnLeft = try {
                    if (inp.available() > 0) inp.readBoolean() else false
                } catch (_: Exception) {
                    false
                }
                val favouritesVerticalBias = try {
                    if (inp.available() > 0) inp.readFloat().coerceIn(0f, 1f) else 0.5f
                } catch (_: Exception) {
                    0.5f
                }
                val sPenHoldToErase = try {
                    if (inp.available() > 0) inp.readBoolean() else true
                } catch (_: Exception) {
                    true
                }
                val activePenType = try {
                    if (inp.available() > 0) {
                        PenType.valueOf(inp.readUTF())
                    } else {
                        PenType.PEN
                    }
                } catch (_: Exception) {
                    PenType.PEN
                }
                // Optional per-favourite PenType trailer
                try {
                    if (inp.available() > 0) {
                        val favPenCount = inp.readInt().coerceIn(0, favs.size)
                        for (i in 0 until favPenCount) {
                            val pt = try {
                                PenType.valueOf(inp.readUTF())
                            } catch (_: Exception) {
                                PenType.PEN
                            }
                            favs[i] = favs[i].copy(penType = pt)
                        }
                    }
                } catch (_: Exception) {
                }

                var autoStraighten = false
                var showHorizontalToolbar = true
                var horizontalToolbarCollapsed = false
                if (isV2) {
                    autoStraighten = try {
                        if (inp.available() > 0) inp.readBoolean() else false
                    } catch (_: Exception) {
                        false
                    }
                    showHorizontalToolbar = try {
                        if (inp.available() > 0) inp.readBoolean() else true
                    } catch (_: Exception) {
                        true
                    }
                    horizontalToolbarCollapsed = try {
                        if (inp.available() > 0) inp.readBoolean() else false
                    } catch (_: Exception) {
                        false
                    }
                } else {
                    if (inp.available() >= 2) {
                        try {
                            inp.readBoolean()
                        } catch (_: Exception) {
                        }
                    }
                    autoStraighten = try {
                        if (inp.available() > 0) inp.readBoolean() else false
                    } catch (_: Exception) {
                        false
                    }
                }

                val validFavs = if (rawCount in 0..12) favs else DefaultFavourites
                val safeIdx = if (validFavs.isEmpty()) {
                    -1
                } else {
                    activeIdx.coerceIn(-1, validFavs.lastIndex)
                }
                AppPreferences(
                    darkModeOverride = darkOverride,
                    favourites = validFavs,
                    activeFavouriteIndex = safeIdx,
                    handDrawEnabled = handDraw,
                    lockHorizontalScroll = lockHorizontal,
                    lockVerticalScroll = lockVertical,
                    zoomLocked = zoomLocked,
                    favouritesOnLeft = favouritesOnLeft,
                    favouritesVerticalBias = favouritesVerticalBias,
                    sPenHoldToErase = sPenHoldToErase,
                    activePenType = activePenType,
                    autoStraightenLines = autoStraighten,
                    showHorizontalToolbar = showHorizontalToolbar,
                    horizontalToolbarCollapsed = horizontalToolbarCollapsed
                )
            }
        } catch (_: Exception) {
            AppPreferences(false, DefaultFavourites, 0, false)
        }
    }

    suspend fun savePreferences(prefs: AppPreferences) = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            try {
                val tmp = File(context.filesDir, "slate_prefs.tmp")
                DataOutputStream(BufferedOutputStream(FileOutputStream(tmp))).use { out ->
                    out.writeInt(PREFS_MAGIC_V2)
                    val darkByte = when (prefs.darkModeOverride) {
                        true -> 1
                        false -> 0
                        null -> -1
                    }
                    out.writeByte(darkByte)
                    out.writeInt(prefs.activeFavouriteIndex)
                    out.writeInt(prefs.favourites.size)
                    for (f in prefs.favourites) {
                        val stableToolOrd = if (f.tool == ToolType.HIGHLIGHTER) 2 else 0
                        out.writeInt(stableToolOrd)
                        out.writeLong(f.colorArgb)
                        out.writeFloat(f.size)
                        out.writeFloat(f.opacity)
                    }
                    out.writeBoolean(prefs.handDrawEnabled)
                    out.writeBoolean(prefs.lockHorizontalScroll)
                    out.writeBoolean(prefs.lockVerticalScroll)
                    out.writeBoolean(prefs.zoomLocked)
                    out.writeBoolean(prefs.favouritesOnLeft)
                    out.writeFloat(prefs.favouritesVerticalBias.coerceIn(0f, 1f))
                    out.writeBoolean(prefs.sPenHoldToErase)
                    out.writeUTF(prefs.activePenType.name)
                    out.writeInt(prefs.favourites.size)
                    for (f in prefs.favourites) {
                        out.writeUTF(f.penType.name)
                    }
                    out.writeBoolean(prefs.autoStraightenLines)
                    out.writeBoolean(prefs.showHorizontalToolbar)
                    out.writeBoolean(prefs.horizontalToolbarCollapsed)
                }
                tmp.renameTo(prefsFile)
            } catch (_: Exception) {
            }
        }
    }

    private fun readFoldersIndexUnlocked(): FoldersIndexState {
        if (!foldersFile.exists()) return FoldersIndexState()
        return try {
            DataInputStream(BufferedInputStream(FileInputStream(foldersFile))).use { inp ->
                if (inp.readInt() != FOLDERS_MAGIC) return FoldersIndexState()
                val ver = inp.readInt()
                if (ver != FOLDERS_VERSION) return FoldersIndexState()

                val folderCount = inp.readInt().coerceIn(0, 1000)
                val folders = ArrayList<SlateFolder>(folderCount)
                repeat(folderCount) {
                    val id = inp.readUTF()
                    val name = inp.readUTF()
                    val hasParent = inp.readBoolean()
                    val parentId = if (hasParent) inp.readUTF().takeIf { it.isNotBlank() } else null
                    val createdAt = inp.readLong()
                    val updatedAt = inp.readLong()
                    folders.add(SlateFolder(id, name, parentId, createdAt, updatedAt))
                }

                val mapCount = inp.readInt().coerceIn(0, 5000)
                val map = LinkedHashMap<String, String>(mapCount)
                repeat(mapCount) {
                    val slateId = inp.readUTF()
                    val fId = inp.readUTF()
                    if (slateId.isNotBlank() && fId.isNotBlank()) {
                        map[slateId] = fId
                    }
                }
                FoldersIndexState(folders, map)
            }
        } catch (_: Exception) {
            FoldersIndexState()
        }
    }

    private fun writeFoldersIndexUnlocked(state: FoldersIndexState) {
        try {
            val tmp = File(context.filesDir, "slate_folders.tmp")
            DataOutputStream(BufferedOutputStream(FileOutputStream(tmp))).use { out ->
                out.writeInt(FOLDERS_MAGIC)
                out.writeInt(FOLDERS_VERSION)
                out.writeInt(state.folders.size)
                for (f in state.folders) {
                    out.writeUTF(f.id)
                    out.writeUTF(f.name)
                    val pId = f.parentId?.takeIf { it.isNotBlank() }
                    out.writeBoolean(pId != null)
                    if (pId != null) out.writeUTF(pId)
                    out.writeLong(f.createdAt)
                    out.writeLong(f.updatedAt)
                }
                out.writeInt(state.slateFolderMap.size)
                for ((slateId, folderId) in state.slateFolderMap) {
                    out.writeUTF(slateId)
                    out.writeUTF(folderId)
                }
            }
            tmp.renameTo(foldersFile)
        } catch (_: Exception) {
        }
    }

    suspend fun listFolders(): List<SlateFolder> = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            readFoldersIndexUnlocked().folders.sortedWith(
                compareBy<SlateFolder> { it.name.lowercase() }.thenBy { it.createdAt }
            )
        }
    }

    suspend fun createFolder(name: String, parentId: String? = null): SlateFolder =
        withContext(Dispatchers.IO) {
            ioMutex.withLock {
                val state = readFoldersIndexUnlocked()
                val validParent = parentId?.takeIf { pid -> state.folders.any { it.id == pid } }
                val now = System.currentTimeMillis()
                val cleanName = name.trim().ifEmpty { "New Folder" }
                val created = SlateFolder(
                    id = UUID.randomUUID().toString(),
                    name = cleanName,
                    parentId = validParent,
                    createdAt = now,
                    updatedAt = now
                )
                state.folders.add(created)
                writeFoldersIndexUnlocked(state)
                created
            }
        }

    suspend fun renameFolder(folderId: String, newName: String) = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            val state = readFoldersIndexUnlocked()
            val idx = state.folders.indexOfFirst { it.id == folderId }
            if (idx < 0) return@withLock
            val clean = newName.trim().ifEmpty { state.folders[idx].name }
            state.folders[idx] = state.folders[idx].copy(
                name = clean,
                updatedAt = System.currentTimeMillis()
            )
            writeFoldersIndexUnlocked(state)
        }
    }

    /**
     * Moves [folderId] inside [targetParentId] (`null` = Root).
     * Returns `false` if [targetParentId] is [folderId] itself or a descendant of [folderId].
     */
    suspend fun moveFolder(folderId: String, targetParentId: String?): Boolean =
        withContext(Dispatchers.IO) {
            ioMutex.withLock {
                val state = readFoldersIndexUnlocked()
                val idx = state.folders.indexOfFirst { it.id == folderId }
                if (idx < 0) return@withLock false
                val byId = state.folders.associateBy { it.id }
                val cleanTarget = targetParentId?.takeIf { it in byId }
                if (cleanTarget == folderId) return@withLock false

                // Prevent cycles: walk ancestors of cleanTarget to ensure folderId is not among them
                var cursor = cleanTarget
                val visited = HashSet<String>()
                while (cursor != null) {
                    if (!visited.add(cursor)) return@withLock false
                    if (cursor == folderId) return@withLock false
                    cursor = byId[cursor]?.parentId
                }

                state.folders[idx] = state.folders[idx].copy(
                    parentId = cleanTarget,
                    updatedAt = System.currentTimeMillis()
                )
                writeFoldersIndexUnlocked(state)
                true
            }
        }

    /**
     * Deletes [folderId] and safely moves its child subfolders and slates up to [folderId]'s parent
     * (or Root if top-level), ensuring zero user drawings are lost.
     */
    suspend fun deleteFolder(folderId: String): List<String> = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            val state = readFoldersIndexUnlocked()
            val target = state.folders.firstOrNull { it.id == folderId } ?: return@withLock emptyList()
            val fallbackParent = target.parentId?.takeIf { pid ->
                pid != folderId && state.folders.any { it.id == pid }
            }
            val now = System.currentTimeMillis()

            // Re-parent direct subfolders
            for (i in state.folders.indices) {
                val f = state.folders[i]
                if (f.parentId == folderId) {
                    state.folders[i] = f.copy(parentId = fallbackParent, updatedAt = now)
                }
            }
            state.folders.removeAll { it.id == folderId }

            // Re-parent slates assigned to folderId
            val affectedSlateIds = state.slateFolderMap
                .filterValues { it == folderId }
                .keys
                .toList()

            for (sId in affectedSlateIds) {
                if (fallbackParent != null) {
                    state.slateFolderMap[sId] = fallbackParent
                } else {
                    state.slateFolderMap.remove(sId)
                }
                val doc = loadSlateUnlocked(sId)
                if (doc != null) {
                    val updatedDoc = doc.copy(
                        folderId = fallbackParent,
                        folderUpdatedAt = now,
                        updatedAt = max(doc.updatedAt, now),
                        version = doc.version + 1L
                    )
                    writeSlateRecordUnlocked(updatedDoc)
                }
            }

            writeFoldersIndexUnlocked(state)
            affectedSlateIds
        }
    }

    suspend fun moveSlateToFolder(slateId: String, targetFolderId: String?): Boolean =
        withContext(Dispatchers.IO) {
            ioMutex.withLock {
                val state = readFoldersIndexUnlocked()
                val validFolder = targetFolderId?.takeIf { fid ->
                    state.folders.any { it.id == fid }
                }
                if (targetFolderId != null && validFolder == null) return@withLock false

                if (validFolder != null) {
                    state.slateFolderMap[slateId] = validFolder
                } else {
                    state.slateFolderMap.remove(slateId)
                }
                writeFoldersIndexUnlocked(state)

                val doc = loadSlateUnlocked(slateId)
                if (doc != null && doc.folderId != validFolder) {
                    val now = System.currentTimeMillis()
                    val updatedDoc = doc.copy(
                        folderId = validFolder,
                        folderUpdatedAt = now,
                        updatedAt = max(doc.updatedAt, now),
                        version = doc.version + 1L
                    )
                    writeSlateRecordUnlocked(updatedDoc)
                }
                true
            }
        }

    private fun writeSlateRecordUnlocked(doc: SlateDocument) {
        if (doc.mode == SlateMode.NOTE) {
            persistNoteMetadataAndTxtUnlocked(doc)
        } else {
            writeSlateBinaryOnlyUnlocked(doc)
        }
    }

    private fun writeSlateBinaryOnlyUnlocked(doc: SlateDocument) {
        val canonicalTarget = File(slatesDir, slateDriveFileName(doc.id))
        val temp = File(slatesDir, "${doc.id}.tmp")
        DataOutputStream(BufferedOutputStream(FileOutputStream(temp))).use { out ->
            writeDocumentStream(out, doc)
        }
        temp.renameTo(canonicalTarget)
    }

    private fun persistNoteMetadataAndTxtUnlocked(doc: SlateDocument) {
        val canonicalTxt = File(slatesDir, noteTxtFileName(doc.id))
        val tempTxt = File(slatesDir, "note_${doc.id}.txt.tmp")
        FileOutputStream(tempTxt).use { out ->
            out.write(doc.noteText.toByteArray(Charsets.UTF_8))
        }
        tempTxt.renameTo(canonicalTxt)

        val legacyTxt = File(slatesDir, "${doc.id}.txt")
        if (legacyTxt.exists() && legacyTxt.absolutePath != canonicalTxt.absolutePath) {
            legacyTxt.delete()
        }
        // Text notes are never stored in .slate files
        val staleCanonicalSlate = File(slatesDir, slateDriveFileName(doc.id))
        if (staleCanonicalSlate.exists()) staleCanonicalSlate.delete()
        val staleLegacySlate = File(slatesDir, "${doc.id}.slate")
        if (staleLegacySlate.exists()) staleLegacySlate.delete()

        val preview = extractNotePreviewSnippet(doc.noteText)
        notePreviews[doc.id] = preview
        if (doc.noteColorArgb != 0L) {
            noteCardColors[doc.id] = doc.noteColorArgb
        } else {
            noteCardColors.remove(doc.id)
        }
        noteDocsMeta[doc.id] = NoteMetaRecord(
            preview = preview,
            colorArgb = doc.noteColorArgb,
            updatedAt = doc.updatedAt,
            version = max(1L, doc.version),
            noteUpdatedAt = doc.noteUpdatedAt,
            noteColorUpdatedAt = doc.noteColorUpdatedAt
        )
        saveNotePreviewsUnlocked()
    }

    suspend fun listSlates(): List<SlateSummary> = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            val allFiles = slatesDir.listFiles { f ->
                f.isFile && (f.name.endsWith(".txt") || f.name.endsWith(".slate"))
            } ?: return@withLock emptyList()
            val foldersState = readFoldersIndexUnlocked()
            val validFolderIds = foldersState.folders.asSequence().map { it.id }.toHashSet()

            val byId = LinkedHashMap<String, SlateSummary>(allFiles.size)
            var indexDirty = false

            // 1. Text notes (.txt)
            for (file in allFiles) {
                if (!file.name.endsWith(".txt")) continue
                val id = extractNoteIdFromFileName(file.name) ?: continue
                val meta = noteDocsMeta[id]
                var preview = notePreviews[id]
                if (preview == null) {
                    preview = try {
                        extractNotePreviewSnippet(file.readText(Charsets.UTF_8))
                    } catch (_: Exception) {
                        ""
                    }
                    notePreviews[id] = preview
                    indexDirty = true
                }
                val updatedAt = max(meta?.updatedAt ?: 0L, file.lastModified())
                val colorArgb = noteCardColors[id] ?: meta?.colorArgb ?: 0L
                val assignedFolder = foldersState.slateFolderMap[id]?.takeIf { it in validFolderIds }
                val summary = SlateSummary(
                    id = id,
                    title = "",
                    updatedAt = updatedAt,
                    strokeCount = 0,
                    folderId = assignedFolder,
                    backupEnabled = !disabledBackupIds.contains(id),
                    mode = SlateMode.NOTE,
                    notePreview = preview,
                    noteColorArgb = colorArgb
                )
                val existing = byId[id]
                if (existing == null || summary.updatedAt >= existing.updatedAt) {
                    byId[id] = summary
                }
            }
            if (indexDirty) {
                saveNotePreviewsUnlocked()
            }

            // 2. Drawing slates (.slate)
            for (file in allFiles) {
                if (!file.name.endsWith(".slate")) continue
                val rawSummary = readSummaryQuick(file) ?: continue
                if (byId.containsKey(rawSummary.id)) continue
                val assignedFolder = foldersState.slateFolderMap[rawSummary.id]
                    ?.takeIf { it in validFolderIds }
                val summary = rawSummary.copy(folderId = assignedFolder)
                val existing = byId[summary.id]
                if (existing == null || summary.updatedAt >= existing.updatedAt) {
                    byId[summary.id] = summary
                }
            }
            byId.values.sortedByDescending { it.updatedAt }
        }
    }

    private fun readSummaryQuick(file: File): SlateSummary? {
        return try {
            DataInputStream(BufferedInputStream(FileInputStream(file))).use { inp ->
                val magic = inp.readInt()
                if (magic != MAGIC) return null
                inp.readInt() // formatVersion
                val id = inp.readUTF()
                val title = inp.readUTF()
                val updatedAt = inp.readLong()
                val strokeCount = inp.readInt()
                val notePreview = notePreviews[id]
                val noteColor = noteCardColors[id] ?: 0L
                SlateSummary(
                    id = id,
                    title = title,
                    updatedAt = updatedAt,
                    strokeCount = strokeCount,
                    backupEnabled = !disabledBackupIds.contains(id),
                    mode = if (notePreview != null) SlateMode.NOTE else SlateMode.CANVAS,
                    notePreview = notePreview.orEmpty(),
                    noteColorArgb = noteColor
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    fun isNoteSlateSync(id: String): Boolean =
        resolveExistingNoteTxtFileUnlocked(id) != null || notePreviews.containsKey(id)

    private fun extractNotePreviewSnippet(text: String): String {
        return text.trim()
            .replace(Regex("\\r\\n?"), "\n")
            .take(320)
    }

    private fun saveNotePreviewsUnlocked() {
        try {
            val tmp = File(context.filesDir, "note_docs.tmp")
            DataOutputStream(BufferedOutputStream(FileOutputStream(tmp))).use { out ->
                val snapshot = synchronized(notePreviews) { notePreviews.toMap() }
                val colorSnapshot = synchronized(noteCardColors) { noteCardColors.toMap() }
                val metaSnapshot = synchronized(noteDocsMeta) { noteDocsMeta.toMap() }
                out.writeInt(NOTE_DOCS_MAGIC_V4)
                out.writeInt(snapshot.size)
                for ((id, preview) in snapshot) {
                    out.writeUTF(id)
                    out.writeUTF(preview)
                }
                out.writeInt(colorSnapshot.size)
                for ((id, colorArgb) in colorSnapshot) {
                    out.writeUTF(id)
                    out.writeLong(colorArgb)
                }
                out.writeInt(metaSnapshot.size)
                for ((id, meta) in metaSnapshot) {
                    out.writeUTF(id)
                    out.writeLong(meta.updatedAt)
                    out.writeLong(meta.version)
                    out.writeLong(meta.noteUpdatedAt)
                    out.writeLong(meta.noteColorUpdatedAt)
                }
            }
            tmp.renameTo(noteDocsFile)
        } catch (_: Exception) {
        }
    }

    suspend fun setNoteCardColor(slateId: String, colorArgb: Long): SlateDocument? = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            val doc = loadSlateUnlocked(slateId) ?: return@withLock null
            val now = max(doc.updatedAt + 1L, System.currentTimeMillis())
            val updated = doc.copy(
                noteColorArgb = colorArgb,
                noteColorUpdatedAt = now,
                updatedAt = now,
                version = doc.version + 1L
            )
            if (updated.mode == SlateMode.NOTE) {
                persistNoteMetadataAndTxtUnlocked(updated)
            } else {
                writeSlateBinaryOnlyUnlocked(updated)
                notePreviews.remove(slateId)
                noteDocsMeta.remove(slateId)
                if (colorArgb != 0L) {
                    noteCardColors[slateId] = colorArgb
                } else {
                    noteCardColors.remove(slateId)
                }
                saveNotePreviewsUnlocked()
            }
            updated
        }
    }

    private fun saveDisabledBackupIdsUnlocked() {
        try {
            val tmp = File(context.filesDir, "disabled_backups.tmp")
            DataOutputStream(BufferedOutputStream(FileOutputStream(tmp))).use { out ->
                out.writeInt(disabledBackupIds.size)
                for (id in disabledBackupIds) {
                    out.writeUTF(id)
                }
            }
            tmp.renameTo(disabledBackupFile)
        } catch (_: Exception) {
        }
    }

    suspend fun setSlateBackupEnabled(slateId: String, enabled: Boolean): SlateDocument? = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            if (enabled) {
                disabledBackupIds.remove(slateId)
            } else {
                disabledBackupIds.add(slateId)
            }
            saveDisabledBackupIdsUnlocked()
            val doc = loadSlateUnlocked(slateId)
            if (doc != null) {
                val updated = doc.copy(backupEnabled = enabled)
                writeSlateRecordUnlocked(updated)
                updated
            } else {
                null
            }
        }
    }

    fun isSlateBackupEnabled(slateId: String): Boolean = !disabledBackupIds.contains(slateId)

    fun getFoldersIndexState(): Pair<List<SlateFolder>, Map<String, String>> {
        val s = readFoldersIndexUnlocked()
        return s.folders.toList() to s.slateFolderMap.toMap()
    }

    suspend fun importFoldersIndexFromSync(
        remoteFolders: List<SlateFolder>,
        remoteFolderMap: Map<String, String>
    ) = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            val current = readFoldersIndexUnlocked()
            val mergedFoldersById = current.folders.associateBy { it.id }.toMutableMap()
            for (rf in remoteFolders) {
                val existing = mergedFoldersById[rf.id]
                if (existing == null || rf.updatedAt >= existing.updatedAt) {
                    mergedFoldersById[rf.id] = rf
                }
            }
            current.folders.clear()
            current.folders.addAll(mergedFoldersById.values)
            for ((sId, fId) in remoteFolderMap) {
                if (fId in mergedFoldersById.keys && !current.slateFolderMap.containsKey(sId)) {
                    current.slateFolderMap[sId] = fId
                }
            }
            writeFoldersIndexUnlocked(current)
        }
    }

    suspend fun createNewSlate(
        defaultTitle: String? = null,
        folderId: String? = null,
        mode: SlateMode = SlateMode.CANVAS
    ): SlateDocument =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val resolvedTitle = if (mode == SlateMode.NOTE) "" else (defaultTitle ?: "Untitled Slate")
            val doc = SlateDocument(
                id = UUID.randomUUID().toString(),
                title = resolvedTitle,
                updatedAt = now,
                version = 1L,
                titleUpdatedAt = now,
                folderId = folderId,
                folderUpdatedAt = if (folderId != null) now else 0L,
                mode = mode,
                noteText = "",
                noteUpdatedAt = now
            )
            saveSlate(doc, isDarkCanvas = false)
            doc
        }

    suspend fun loadSlate(id: String): SlateDocument? = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            loadSlateUnlocked(id)
        }
    }

    private fun loadSlateUnlocked(id: String): SlateDocument? {
        val txtFile = resolveExistingNoteTxtFileUnlocked(id)
        if (txtFile != null) {
            return try {
                val noteText = txtFile.readText(Charsets.UTF_8)
                val meta = noteDocsMeta[id]
                val fileTs = txtFile.lastModified()
                val folderId = readFoldersIndexUnlocked().slateFolderMap[id]
                val updatedAt = max(meta?.updatedAt ?: 0L, fileTs)
                val colorArgb = noteCardColors[id] ?: meta?.colorArgb ?: 0L
                SlateDocument(
                    id = id,
                    title = "",
                    updatedAt = updatedAt,
                    version = max(1L, meta?.version ?: 1L),
                    titleUpdatedAt = 0L,
                    folderId = folderId,
                    folderUpdatedAt = if (folderId != null) updatedAt else 0L,
                    backupEnabled = !disabledBackupIds.contains(id),
                    mode = SlateMode.NOTE,
                    noteText = noteText,
                    noteUpdatedAt = meta?.noteUpdatedAt ?: fileTs,
                    noteColorArgb = colorArgb,
                    noteColorUpdatedAt = meta?.noteColorUpdatedAt ?: 0L
                )
            } catch (_: Exception) {
                null
            }
        }

        val file = resolveExistingSlateFileUnlocked(id) ?: return null
        val loaded = try {
            DataInputStream(BufferedInputStream(FileInputStream(file))).use { inp ->
                readDocumentStream(inp)
            }
        } catch (_: Exception) {
            null
        } ?: return null

        // Automatically migrate any legacy .slate text note into plain .txt storage
        if (loaded.mode == SlateMode.NOTE) {
            persistNoteMetadataAndTxtUnlocked(loaded)
        }
        return loaded
    }

    /**
     * Saves [doc] to internal storage as `slate_<uuid>.slate` and updates `slate_<uuid>.png`.
     * When [preserveExactVersion] is false (local edits), automatically diffs against the prior saved
     * document to record CRDT item deletion tombstones and increments the monotonic `version` counter.
     */
    suspend fun saveSlate(
        doc: SlateDocument,
        isDarkCanvas: Boolean,
        preserveExactVersion: Boolean = false
    ): SlateDocument = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            val hashedDoc = ensureContentAddressedImagesUnlocked(doc)
            val prevDoc = loadSlateUnlocked(hashedDoc.id)

            val docToWrite = if (preserveExactVersion) {
                hashedDoc
            } else {
                val now = max(hashedDoc.updatedAt, System.currentTimeMillis())
                val mergedTombstones = LinkedHashMap<String, Long>()
                prevDoc?.deletedItemIds?.let { mergedTombstones.putAll(it) }
                hashedDoc.deletedItemIds.forEach { (k, v) ->
                    val existing = mergedTombstones[k]
                    if (existing == null || v > existing) mergedTombstones[k] = v
                }

                // Record tombstones for any items present in prevDoc that were removed locally
                if (prevDoc != null) {
                    val curStrokeIds = hashedDoc.strokes.asSequence().map { it.id }.toHashSet()
                    val curTextIds = hashedDoc.texts.asSequence().map { it.id }.toHashSet()
                    val curImgIds = hashedDoc.images.asSequence().map { it.id }.toHashSet()
                    val curShapeIds = hashedDoc.shapes.asSequence().map { it.id }.toHashSet()

                    for (s in prevDoc.strokes) {
                        if (s.id !in curStrokeIds) mergedTombstones[s.id] = now
                    }
                    for (t in prevDoc.texts) {
                        if (t.id !in curTextIds) mergedTombstones[t.id] = now
                    }
                    for (img in prevDoc.images) {
                        if (img.id !in curImgIds) mergedTombstones[img.id] = now
                    }
                    for (sh in prevDoc.shapes) {
                        if (sh.id !in curShapeIds) mergedTombstones[sh.id] = now
                    }
                }

                // If an item was restored (e.g., via Redo), ensure its timestamp beats any old tombstone
                val activeStrokes = hashedDoc.strokes.map { s ->
                    val tomb = mergedTombstones[s.id]
                    if (tomb != null && s.updatedAt <= tomb) {
                        mergedTombstones.remove(s.id)
                        s.copy(updatedAt = now)
                    } else {
                        mergedTombstones.remove(s.id)
                        s
                    }
                }
                val activeTexts = hashedDoc.texts.map { t ->
                    val tomb = mergedTombstones[t.id]
                    if (tomb != null && t.updatedAt <= tomb) {
                        mergedTombstones.remove(t.id)
                        t.copy(updatedAt = now)
                    } else {
                        mergedTombstones.remove(t.id)
                        t
                    }
                }
                val activeImages = hashedDoc.images.map { img ->
                    val tomb = mergedTombstones[img.id]
                    if (tomb != null && img.updatedAt <= tomb) {
                        mergedTombstones.remove(img.id)
                        img.copy(updatedAt = now)
                    } else {
                        mergedTombstones.remove(img.id)
                        img
                    }
                }
                val activeShapes = hashedDoc.shapes.map { sh ->
                    val tomb = mergedTombstones[sh.id]
                    if (tomb != null && sh.updatedAt <= tomb) {
                        mergedTombstones.remove(sh.id)
                        sh.copy(updatedAt = now)
                    } else {
                        mergedTombstones.remove(sh.id)
                        sh
                    }
                }

                val titleChanged = prevDoc != null && prevDoc.title != hashedDoc.title
                val nextTitleTs = when {
                    prevDoc == null -> hashedDoc.titleUpdatedAt
                    titleChanged -> now
                    else -> max(prevDoc.titleUpdatedAt, hashedDoc.titleUpdatedAt)
                }
                val nextVersion = if (prevDoc == null) {
                    max(1L, hashedDoc.version)
                } else {
                    max(prevDoc.version + 1L, hashedDoc.version)
                }

                // Preserve existing folder assignment when caller didn't explicitly modify folderId
                val (resolvedFolderId, resolvedFolderTs) = when {
                    hashedDoc.folderUpdatedAt > (prevDoc?.folderUpdatedAt ?: 0L) ->
                        hashedDoc.folderId to hashedDoc.folderUpdatedAt
                    prevDoc != null && prevDoc.folderUpdatedAt > 0L ->
                        prevDoc.folderId to prevDoc.folderUpdatedAt
                    else ->
                        (hashedDoc.folderId ?: prevDoc?.folderId) to max(hashedDoc.folderUpdatedAt, prevDoc?.folderUpdatedAt ?: 0L)
                }

                // Preserve existing page template when caller didn't explicitly modify pageTemplate
                val (resolvedTemplate, resolvedTemplateTs) = when {
                    hashedDoc.templateUpdatedAt > (prevDoc?.templateUpdatedAt ?: 0L) ->
                        hashedDoc.pageTemplate to hashedDoc.templateUpdatedAt
                    prevDoc != null && prevDoc.templateUpdatedAt > 0L ->
                        prevDoc.pageTemplate to prevDoc.templateUpdatedAt
                    hashedDoc.pageTemplate != PageTemplate.BLANK ->
                        hashedDoc.pageTemplate to max(now, hashedDoc.templateUpdatedAt)
                    else ->
                        (prevDoc?.pageTemplate ?: PageTemplate.BLANK) to max(hashedDoc.templateUpdatedAt, prevDoc?.templateUpdatedAt ?: 0L)
                }

                val resolvedMode = if (hashedDoc.mode == SlateMode.NOTE || prevDoc?.mode == SlateMode.NOTE) {
                    hashedDoc.mode
                } else {
                    SlateMode.CANVAS
                }
                val noteChanged = prevDoc != null && prevDoc.noteText != hashedDoc.noteText
                val nextNoteTs = when {
                    prevDoc == null -> hashedDoc.noteUpdatedAt
                    noteChanged -> max(now, hashedDoc.noteUpdatedAt)
                    else -> max(prevDoc.noteUpdatedAt, hashedDoc.noteUpdatedAt)
                }

                val (resolvedNoteColor, resolvedNoteColorTs) = when {
                    hashedDoc.noteColorUpdatedAt > (prevDoc?.noteColorUpdatedAt ?: 0L) ->
                        hashedDoc.noteColorArgb to hashedDoc.noteColorUpdatedAt
                    prevDoc != null && prevDoc.noteColorUpdatedAt > 0L ->
                        prevDoc.noteColorArgb to prevDoc.noteColorUpdatedAt
                    else ->
                        hashedDoc.noteColorArgb to max(hashedDoc.noteColorUpdatedAt, prevDoc?.noteColorUpdatedAt ?: 0L)
                }

                hashedDoc.copy(
                    updatedAt = now,
                    strokes = activeStrokes,
                    texts = activeTexts,
                    images = activeImages,
                    shapes = activeShapes,
                    version = nextVersion,
                    titleUpdatedAt = nextTitleTs,
                    deletedItemIds = mergedTombstones,
                    folderId = resolvedFolderId,
                    folderUpdatedAt = resolvedFolderTs,
                    pageTemplate = resolvedTemplate,
                    templateUpdatedAt = resolvedTemplateTs,
                    mode = resolvedMode,
                    noteText = hashedDoc.noteText,
                    noteUpdatedAt = nextNoteTs,
                    noteColorArgb = resolvedNoteColor,
                    noteColorUpdatedAt = resolvedNoteColorTs
                )
            }

            // Keep slate_folders.bin index synchronized with saved document folderId
            val foldersState = readFoldersIndexUnlocked()
            val validFolderId = docToWrite.folderId?.takeIf { fid ->
                foldersState.folders.any { it.id == fid }
            }
            if (validFolderId != null) {
                if (foldersState.slateFolderMap[docToWrite.id] != validFolderId) {
                    foldersState.slateFolderMap[docToWrite.id] = validFolderId
                    writeFoldersIndexUnlocked(foldersState)
                }
            } else if (docToWrite.folderId == null && docToWrite.folderUpdatedAt > 0L) {
                if (foldersState.slateFolderMap.remove(docToWrite.id) != null) {
                    writeFoldersIndexUnlocked(foldersState)
                }
            }

            if (docToWrite.mode == SlateMode.NOTE) {
                persistNoteMetadataAndTxtUnlocked(docToWrite)
            } else {
                val canonicalTarget = File(slatesDir, slateDriveFileName(docToWrite.id))
                val temp = File(slatesDir, "${docToWrite.id}.tmp")
                DataOutputStream(BufferedOutputStream(FileOutputStream(temp))).use { out ->
                    writeDocumentStream(out, docToWrite)
                }
                temp.renameTo(canonicalTarget)

                // Clean up legacy <id>.slate filename if migrated to slate_<id>.slate
                val legacyFile = File(slatesDir, "${docToWrite.id}.slate")
                if (legacyFile.exists() && legacyFile.absolutePath != canonicalTarget.absolutePath) {
                    legacyFile.delete()
                }
                val staleTxt = File(slatesDir, noteTxtFileName(docToWrite.id))
                if (staleTxt.exists()) staleTxt.delete()
                val staleLegacyTxt = File(slatesDir, "${docToWrite.id}.txt")
                if (staleLegacyTxt.exists()) staleLegacyTxt.delete()

                notePreviews.remove(docToWrite.id)
                noteDocsMeta.remove(docToWrite.id)
                if (docToWrite.noteColorArgb != 0L) {
                    noteCardColors[docToWrite.id] = docToWrite.noteColorArgb
                } else {
                    noteCardColors.remove(docToWrite.id)
                }
                saveNotePreviewsUnlocked()
            }

            // Generate compact thumbnail slate_<uuid>.png for Home screen & Drive sync
            generateThumbnailInternal(docToWrite, isDarkCanvas)

            if (docToWrite.backupEnabled) {
                disabledBackupIds.remove(docToWrite.id)
            } else {
                disabledBackupIds.add(docToWrite.id)
            }
            saveDisabledBackupIdsUnlocked()

            docToWrite
        }
    }

    private fun ensureContentAddressedImagesUnlocked(doc: SlateDocument): SlateDocument {
        if (doc.images.isEmpty()) return doc
        var changed = false
        val updatedImages = doc.images.map { item ->
            val currentFile = File(imagesDir, item.fileName)
            if (!item.fileName.startsWith("img_h_") && currentFile.exists()) {
                try {
                    val bytes = currentFile.readBytes()
                    val hash = sha256HexPrefix(bytes, 32)
                    val hashedName = "img_h_$hash.webp"
                    val hashedFile = File(imagesDir, hashedName)
                    if (!hashedFile.exists()) {
                        currentFile.copyTo(hashedFile, overwrite = false)
                    }
                    if (currentFile.absolutePath != hashedFile.absolutePath) {
                        currentFile.delete()
                    }
                    changed = true
                    item.copy(fileName = hashedName)
                } catch (_: Exception) {
                    item
                }
            } else {
                item
            }
        }
        return if (changed) doc.copy(images = updatedImages) else doc
    }

    private fun generateThumbnailInternal(doc: SlateDocument, isDarkCanvas: Boolean) {
        val canonicalThumb = File(thumbsDir, thumbDriveFileName(doc.id))
        val legacyThumb = File(thumbsDir, "${doc.id}.png")
        if (legacyThumb.exists() && legacyThumb.absolutePath != canonicalThumb.absolutePath) {
            legacyThumb.delete()
        }

        if (doc.mode == SlateMode.NOTE) {
            if (doc.noteText.isBlank()) {
                if (canonicalThumb.exists()) canonicalThumb.delete()
                return
            }
            try {
                val w = 360
                val h = 296
                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                val canvas = android.graphics.Canvas(bmp)
                val bgColor = if (isDarkCanvas) 0xFF161B26.toInt() else 0xFFF7F8FA.toInt()
                val textColor = if (isDarkCanvas) 0xFFE8EEF8.toInt() else 0xFF1C1F26.toInt()
                canvas.drawColor(bgColor)
                val typeface: Typeface? = try {
                    ResourcesCompat.getFont(context, R.font.outfit)
                } catch (_: Exception) {
                    null
                }
                val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    color = textColor
                    textSize = 20f
                    if (typeface != null) this.typeface = typeface
                }
                val lines = doc.noteText.trim().split('\n').take(9)
                var y = 34f
                for (rawLine in lines) {
                    val trimmed = rawLine.trim().take(34)
                    canvas.drawText(trimmed, 22f, y, paint)
                    y += 28f
                    if (y > h - 18f) break
                }
                FileOutputStream(canonicalThumb).use { fos ->
                    bmp.compress(Bitmap.CompressFormat.PNG, 85, fos)
                }
                bmp.recycle()
            } catch (_: Exception) {
            }
            return
        }

        if (doc.strokes.isEmpty() &&
            doc.texts.isEmpty() &&
            doc.images.isEmpty() &&
            doc.shapes.isEmpty() &&
            doc.pageTemplate == PageTemplate.BLANK
        ) {
            if (canonicalThumb.exists()) canonicalThumb.delete()
            return
        }
        try {
            val typeface: Typeface? = try {
                ResourcesCompat.getFont(context, R.font.outfit)
            } catch (_: Exception) {
                null
            }
            val bgColor = if (isDarkCanvas) 0xFF161B26.toInt() else 0xFFF7F8FA.toInt()
            // Capture the exact top-left viewport visible when opening the slate at 100% zoom (1f)
            val viewW = context.resources.displayMetrics.widthPixels.toFloat().coerceIn(900f, 1440f)
            val viewH = viewW / 1.22f
            val topPreviewBounds = androidx.compose.ui.geometry.Rect(0f, 0f, viewW, viewH)
            val bmp = StrokeRenderer.renderDocumentToBitmap(
                document = doc,
                imageLookup = { getImageBitmapSync(it) },
                maxDimensionPx = 560,
                paddingWorld = 0f,
                solidBackgroundColorArgb = bgColor,
                isDarkCanvas = isDarkCanvas,
                customTypeface = typeface,
                fixedWorldBounds = topPreviewBounds
            )
            FileOutputStream(canonicalThumb).use { fos ->
                bmp.compress(Bitmap.CompressFormat.PNG, 85, fos)
            }
        } catch (_: Exception) {
        }
    }

    fun getThumbnailBitmapSync(slateId: String): Bitmap? {
        val file = resolveExistingThumbFileUnlocked(slateId) ?: return null
        return try {
            BitmapFactory.decodeFile(file.absolutePath)
        } catch (_: Exception) {
            null
        }
    }

    suspend fun renameSlate(id: String, newTitle: String) {
        val doc = loadSlate(id) ?: return
        val prefs = loadPreferences()
        val now = System.currentTimeMillis()
        val resolvedTitle = if (doc.mode == SlateMode.NOTE) "" else newTitle.trim().ifEmpty { "Untitled Slate" }
        saveSlate(
            doc.copy(
                title = resolvedTitle,
                updatedAt = now,
                titleUpdatedAt = now
            ),
            isDarkCanvas = prefs.darkModeOverride == true
        )
    }

    suspend fun deleteSlate(id: String) = withContext(Dispatchers.IO) {
        val doc = loadSlate(id)
        ioMutex.withLock {
            File(slatesDir, noteTxtFileName(id)).delete()
            File(slatesDir, "$id.txt").delete()
            File(slatesDir, slateDriveFileName(id)).delete()
            File(slatesDir, "$id.slate").delete()
            File(thumbsDir, thumbDriveFileName(id)).delete()
            File(thumbsDir, "$id.png").delete()

            disabledBackupIds.remove(id)
            saveDisabledBackupIdsUnlocked()
            val removedPreview = notePreviews.remove(id) != null
            val removedColor = noteCardColors.remove(id) != null
            val removedMeta = noteDocsMeta.remove(id) != null
            if (removedPreview || removedColor || removedMeta) {
                saveNotePreviewsUnlocked()
            }

            val foldersState = readFoldersIndexUnlocked()
            if (foldersState.slateFolderMap.remove(id) != null) {
                writeFoldersIndexUnlocked(foldersState)
            }

            // Reference-count content-addressed images before removing from disk
            if (doc != null && doc.images.isNotEmpty()) {
                val otherSlateFiles = slatesDir.listFiles { f -> f.isFile && f.name.endsWith(".slate") }
                    .orEmpty()
                val stillReferenced = HashSet<String>()
                for (otherFile in otherSlateFiles) {
                    val otherId = extractSlateIdFromFileName(otherFile.name) ?: continue
                    if (otherId == id) continue
                    val otherDoc = loadSlateUnlocked(otherId) ?: continue
                    otherDoc.images.forEach { stillReferenced.add(it.fileName) }
                }

                doc.images.forEach { img ->
                    if (img.fileName !in stillReferenced) {
                        synchronized(bitmapCache) {
                            bitmapCache.remove(img.fileName)
                        }
                        File(imagesDir, img.fileName).delete()
                    }
                }
            }
        }
    }

    /**
     * Imports an image from a content Uri into content-addressed storage (`img_h_<sha256>.webp`)
     * so identical images are stored on disk and uploaded to Google Drive only once.
     */
    suspend fun importImageFromUri(uri: Uri): Pair<String, Pair<Int, Int>>? =
        withContext(Dispatchers.IO) {
            try {
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, boundsOpts)
                }
                if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return@withContext null

                val maxDim = 1440
                var sampleSize = 1
                while (boundsOpts.outWidth / sampleSize > maxDim || boundsOpts.outHeight / sampleSize > maxDim) {
                    sampleSize *= 2
                }

                val decodeOpts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOpts)
                } ?: return@withContext null

                saveImportedBitmap(decoded)
            } catch (_: Exception) {
                null
            }
        }

    suspend fun importBitmapDirectly(bitmap: Bitmap): Pair<String, Pair<Int, Int>>? =
        withContext(Dispatchers.IO) {
            try {
                saveImportedBitmap(bitmap)
            } catch (_: Exception) {
                null
            }
        }

    private fun saveImportedBitmap(bitmap: Bitmap): Pair<String, Pair<Int, Int>> {
        val maxSide = max(bitmap.width, bitmap.height)
        val finalBmp = if (maxSide > 1440) {
            val ratio = 1440f / maxSide
            Bitmap.createScaledBitmap(
                bitmap,
                max(1, (bitmap.width * ratio).roundToInt()),
                max(1, (bitmap.height * ratio).roundToInt()),
                true
            )
        } else {
            bitmap
        }

        val baos = ByteArrayOutputStream(32 * 1024)
        @Suppress("DEPRECATION")
        val format = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            Bitmap.CompressFormat.WEBP
        }
        finalBmp.compress(format, 86, baos)
        val encodedBytes = baos.toByteArray()
        val contentHash = sha256HexPrefix(encodedBytes, 32)

        val fileName = "img_h_$contentHash.webp"
        val outFile = File(imagesDir, fileName)
        if (!outFile.exists() || outFile.length() == 0L) {
            val tmpFile = File(imagesDir, "$fileName.tmp")
            FileOutputStream(tmpFile).use { fos ->
                fos.write(encodedBytes)
            }
            tmpFile.renameTo(outFile)
        }

        synchronized(bitmapCache) {
            bitmapCache[fileName] = finalBmp
        }
        return fileName to (finalBmp.width to finalBmp.height)
    }

    fun getImageBitmapSync(fileName: String): Bitmap? {
        synchronized(bitmapCache) {
            bitmapCache[fileName]?.let { if (!it.isRecycled) return it }
        }
        val file = File(imagesDir, fileName)
        if (!file.exists()) return null
        return try {
            val bmp = BitmapFactory.decodeFile(file.absolutePath) ?: return null
            synchronized(bitmapCache) {
                if (bitmapCache.size > 20) {
                    val eldest = bitmapCache.entries.firstOrNull()?.key
                    if (eldest != null) bitmapCache.remove(eldest)
                }
                bitmapCache[fileName] = bmp
            }
            bmp
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Exports [document] in its original `.slate` format (including any embedded `img_h_*.webp` images)
     * to `cacheDir/exports/<Title>.slate` and returns a shareable [FileProvider] Uri.
     */
    suspend fun exportOriginalSlateToShareUri(document: SlateDocument): Uri? =
        withContext(Dispatchers.IO) {
            try {
                val bundleBytes = ioMutex.withLock {
                    val hashedDoc = ensureContentAddressedImagesUnlocked(document)
                    SlateExportManager.encodeSlateWithEmbeddedAssets(hashedDoc) { fileName ->
                        val imgFile = File(imagesDir, fileName)
                        if (imgFile.exists() && imgFile.length() > 0L) imgFile.readBytes() else null
                    }
                }
                val rawStem = if (document.mode == SlateMode.NOTE) {
                    document.noteText.trim().lines().firstOrNull { it.isNotBlank() } ?: "text_note"
                } else {
                    document.title
                }
                val safeStem = SlateExportManager.sanitizeExportFileStem(rawStem, "slate_note")
                SlateExportManager.exportBytesToShareUri(
                    context = context,
                    bytes = bundleBytes,
                    fileNameWithExt = "$safeStem.slate"
                )
            } catch (_: Exception) {
                null
            }
        }

    /**
     * Exports a drawing board ([SlateMode.CANVAS]) as a one-page vector PDF to
     * `cacheDir/exports/<Title>.pdf` using one-by-one image decoding at [imageQuality],
     * and returns the shareable [FileProvider] Uri paired with the suggested file name.
     */
    suspend fun exportBoardSinglePagePdfToShareUri(
        document: SlateDocument,
        isDarkCanvas: Boolean,
        solidBackgroundArgb: Int,
        imageQuality: SlateExportManager.PdfImageQuality = SlateExportManager.PdfImageQuality.HIGH_180,
        onProgress: ((SlateExportManager.PdfExportProgress) -> Unit)? = null
    ): Pair<Uri, String>? = withContext(Dispatchers.IO) {
        try {
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            exportDir.listFiles()?.forEach { it.delete() }
            val safeStem = SlateExportManager.sanitizeExportFileStem(document.title, "slate_board")
            val fileName = "$safeStem.pdf"
            val outFile = File(exportDir, fileName)
            SlateExportManager.renderBoardToSinglePagePdfFile(
                context = context,
                document = document,
                imageFileLookup = { name -> File(imagesDir, name).takeIf { it.exists() } },
                isDarkCanvas = isDarkCanvas,
                solidBackgroundArgb = solidBackgroundArgb,
                imageQuality = imageQuality,
                outFile = outFile,
                onProgress = onProgress
            )
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )
            uri to fileName
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Copies a cached exported PDF at [sourceUri] into a user-selected [destUri]
     * from `ActivityResultContracts.CreateDocument("application/pdf")`.
     */
    suspend fun copyExportedPdfToUri(sourceUri: Uri, destUri: Uri): Boolean =
        withContext(Dispatchers.IO) {
            try {
                val input = context.contentResolver.openInputStream(sourceUri) ?: return@withContext false
                val output = context.contentResolver.openOutputStream(destUri) ?: run {
                    input.close()
                    return@withContext false
                }
                input.use { src ->
                    output.use { dst ->
                        src.copyTo(dst)
                        dst.flush()
                    }
                }
                true
            } catch (_: Exception) {
                false
            }
        }

    /**
     * Exports [document] to `cacheDir/exports/<Title>.pdf` and returns a shareable [FileProvider] Uri.
     * Text notes (`SlateMode.NOTE`) keep multi-page ISO A4 PDF (`595 x 842` pt);
     * drawing slates (`SlateMode.CANVAS`) export as a one-page vector PDF.
     */
    suspend fun exportPdfA4ToShareUri(
        document: SlateDocument,
        isDarkCanvas: Boolean,
        solidBackgroundArgb: Int,
        imageQuality: SlateExportManager.PdfImageQuality = SlateExportManager.PdfImageQuality.HIGH_180,
        onProgress: ((SlateExportManager.PdfExportProgress) -> Unit)? = null
    ): Uri? = withContext(Dispatchers.IO) {
        try {
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            exportDir.listFiles()?.forEach { it.delete() }
            val rawStem = if (document.mode == SlateMode.NOTE) {
                document.noteText.trim().lines().firstOrNull { it.isNotBlank() } ?: "text_note"
            } else {
                document.title
            }
            val safeStem = SlateExportManager.sanitizeExportFileStem(rawStem, "slate_note")
            val outFile = File(exportDir, "$safeStem.pdf")
            SlateExportManager.renderDocumentToA4PdfFile(
                context = context,
                document = document,
                imageLookup = { getImageBitmapSync(it) },
                isDarkCanvas = isDarkCanvas,
                solidBackgroundArgb = solidBackgroundArgb,
                outFile = outFile,
                imageFileLookup = if (document.mode != SlateMode.NOTE) {
                    { name -> File(imagesDir, name).takeIf { it.exists() } }
                } else {
                    null
                },
                imageQuality = imageQuality,
                onProgress = onProgress
            )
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
     * Imports an external `.slate` file from [uri] (unpacking any embedded `SAST` images and
     * CRDT-merging if a slate with the same ID already exists locally).
     */
    suspend fun importSlateFromUri(uri: Uri, isDarkCanvas: Boolean): SlateDocument? =
        withContext(Dispatchers.IO) {
            try {
                val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: return@withContext null
                importSlateFromBytes(rawBytes, isDarkCanvas)
            } catch (_: Exception) {
                null
            }
        }

    suspend fun importSlateFromBytes(rawBytes: ByteArray, isDarkCanvas: Boolean): SlateDocument? =
        withContext(Dispatchers.IO) {
            val bundle = SlateExportManager.decodeSlateWithEmbeddedAssets(rawBytes)
                ?: return@withContext null
            for ((imgName, imgBytes) in bundle.embeddedImages) {
                saveDownloadedImageBytes(imgName, imgBytes)
            }
            val existing = loadSlate(bundle.document.id)
            val docToSave = if (existing != null) {
                SlateCrdtMerger.mergeDocuments(existing, bundle.document)
            } else {
                // Clear foreign folder ID that may not exist on this device
                bundle.document.copy(folderId = null, folderUpdatedAt = 0L)
            }
            saveSlate(
                doc = docToSave,
                isDarkCanvas = isDarkCanvas,
                preserveExactVersion = existing == null
            )
        }
}
