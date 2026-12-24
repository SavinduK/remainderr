package com.example.data.local

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt

@Serializable
data class DiaryQaItem(
    val question: String,
    val answer: String,
)

@Serializable
data class DiaryPlace(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val subtitle: String = "",
    val latitude: Double,
    val longitude: Double,
)

@Serializable
data class TravelScheduleItem(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val dateOrDay: String = "",
    val isDone: Boolean = false,
)

@Serializable
data class PlannedPlace(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val subtitle: String = "",
    val latitude: Double,
    val longitude: Double,
    val status: String = STATUS_DREAM,
    val targetDate: String = "",
    val notes: String = "",
    val schedule: List<TravelScheduleItem> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
) {
    companion object {
        const val STATUS_DREAM = "DREAM"
        const val STATUS_PLANNING = "PLANNING"
        const val STATUS_BOOKED = "BOOKED"
    }
}

@Serializable
data class DiaryEntryJson(
    val id: Long,
    val title: String,
    val text: String,
    val date: String,
    val images: List<String> = emptyList(),
    val summarySection: String = "",
    val qaItems: List<DiaryQaItem> = emptyList(),
    val rawNotes: String = "",
    val compiledWithGemini: Boolean = false,
    val places: List<DiaryPlace> = emptyList(),
    val compileStatus: String = DiaryEntryModel.COMPILE_NONE,
    val driveSyncPending: Boolean = false,
    val includeSummary: Boolean = false,
    val driveSyncedAt: Long = 0L,
    val driveFolderId: String = "",
    val driveTextFileId: String = "",
    val driveImageFileIds: Map<String, String> = emptyMap(),
    val updatedAt: Long = 0L,
)

data class DiaryEntryModel(
    val folderName: String,
    val folderPath: String,
    val id: Long,
    val title: String,
    val text: String,
    val dateIso: String,
    val imagePaths: List<String>,
    val summarySection: String = "",
    val qaItems: List<DiaryQaItem> = emptyList(),
    val rawNotes: String = "",
    val compiledWithGemini: Boolean = false,
    val places: List<DiaryPlace> = emptyList(),
    val compileStatus: String = COMPILE_NONE,
    val driveSyncPending: Boolean = false,
    val includeSummary: Boolean = false,
    val driveSyncedAt: Long = 0L,
    val driveFolderId: String = "",
    val driveTextFileId: String = "",
    val driveImageFileIds: Map<String, String> = emptyMap(),
    val updatedAt: Long = 0L,
) {
    companion object {
        const val COMPILE_NONE = "NONE"
        const val COMPILE_PENDING = "PENDING"
        const val COMPILE_COMPILING = "COMPILING"
        const val COMPILE_DONE = "DONE"
        const val COMPILE_FAILED = "FAILED"
    }

    val dayIso: String
        get() = runCatching {
            Instant.parse(dateIso).atZone(ZoneId.systemDefault()).toLocalDate().toString()
        }.getOrElse {
            dateIso.take(10).ifBlank { LocalDate.now().toString() }
        }
}

data class DateFilteredPickResult(
    val matched: List<StagedDiaryImage>,
    val skippedNonMatchingCount: Int,
)

data class StagedDiaryImage(
    val id: String,
    val localFilePath: String,
    val displayName: String,
    val captureDayIso: String?,
    val originalBytes: Long,
    val compressedBytes: Long,
    val matchesSelectedDay: Boolean,
    val selected: Boolean = true,
)

data class CompressedImageResult(
    val bytes: ByteArray,
    val originalBytes: Long,
)

class DiaryFileStore(private val context: Context) {

    companion object {
        private const val MAX_IMAGE_DIM = 1600
        private const val JPEG_QUALITY = 80
        private const val STAGING_DIR_NAME = "diary_staging"
        private const val PLANNED_PLACES_FILE_NAME = "planned_places.json"

        fun formatByteSize(bytes: Long): String {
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

        fun sanitizeDriveFileBaseName(raw: String, fallback: String): String {
            val cleaned = raw.trim()
                .replace(Regex("[^a-zA-Z0-9._ -]"), "_")
                .replace(Regex("\\s+"), "_")
                .trim('_')
                .take(48)
            return cleaned.ifBlank { fallback }
        }

        fun formatEntryAsPlainText(entry: DiaryEntryModel): String = buildString {
            val displayDate = runCatching {
                Instant.parse(entry.dateIso)
                    .atZone(ZoneId.systemDefault())
                    .toLocalDate()
                    .format(DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy", Locale.US))
            }.getOrDefault(entry.dayIso)

            appendLine(entry.title.ifBlank { "Journal Entry — ${entry.dayIso}" })
            appendLine("Date: $displayDate (${entry.dayIso})")
            if (entry.compiledWithGemini) {
                appendLine("Compiled with Gemini AI")
            }
            if (entry.places.isNotEmpty()) {
                appendLine(
                    "Places: " + entry.places.joinToString(" | ") { p ->
                        if (p.subtitle.isNotBlank()) "${p.name} (${p.subtitle})" else p.name
                    },
                )
            }
            appendLine("==================================================")
            appendLine()

            if (entry.text.isNotBlank()) {
                appendLine(entry.text.trim())
                appendLine()
            }

            if (entry.summarySection.isNotBlank()) {
                appendLine("DAILY ACTIVITY SUMMARY (TASKS & GITHUB)")
                appendLine("--------------------------------------------------")
                appendLine(entry.summarySection.trim())
                appendLine()
            }

            val answeredQa = entry.qaItems.filter { it.answer.isNotBlank() }
            if (answeredQa.isNotEmpty()) {
                appendLine("DAILY Q&A REFLECTIONS")
                appendLine("--------------------------------------------------")
                answeredQa.forEachIndexed { idx, item ->
                    appendLine("Q${idx + 1}: ${item.question.trim()}")
                    appendLine("A: ${item.answer.trim()}")
                    appendLine()
                }
            }

            if (entry.rawNotes.isNotBlank() && entry.rawNotes.trim() != entry.text.trim()) {
                appendLine("NOTES")
                appendLine("--------------------------------------------------")
                appendLine(entry.rawNotes.trim())
                appendLine()
            }

            if (entry.imagePaths.isNotEmpty()) {
                val names = entry.imagePaths.map { File(it).name }
                appendLine("ATTACHED COMPRESSED IMAGES (${names.size})")
                names.forEach { appendLine("- $it") }
            }
        }.trimEnd()
    }

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    fun getAppDir(): File {
        val dir = File(context.filesDir, "App")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun getStagingDir(): File {
        val dir = File(context.cacheDir, STAGING_DIR_NAME)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    suspend fun clearStagingDir() = withContext(Dispatchers.IO) {
        runCatching {
            val dir = getStagingDir()
            dir.listFiles()?.forEach { it.delete() }
        }
        Unit
    }

    suspend fun loadEntries(): List<DiaryEntryModel> = withContext(Dispatchers.IO) {
        val appDir = getAppDir()
        val folders = appDir.listFiles { file -> file.isDirectory } ?: return@withContext emptyList()
        folders.mapNotNull { entryDir ->
            loadEntryInternal(entryDir)
        }.sortedWith(
            compareByDescending<DiaryEntryModel> { it.dayIso }
                .thenByDescending { it.id },
        )
    }

    suspend fun loadEntry(folderPath: String): DiaryEntryModel? = withContext(Dispatchers.IO) {
        loadEntryInternal(File(folderPath))
    }

    private fun loadEntryInternal(entryDir: File): DiaryEntryModel? {
        val dataFile = File(entryDir, "data.json")
        if (!entryDir.exists() || !dataFile.exists()) return null
        return runCatching {
            val parsed = json.decodeFromString<DiaryEntryJson>(dataFile.readText())
            val imgsDir = File(entryDir, "imgs")
            val absoluteImagePaths = parsed.images.mapNotNull { fileName ->
                val imgFile = File(imgsDir, fileName)
                if (imgFile.exists()) imgFile.absolutePath else null
            }
            DiaryEntryModel(
                folderName = entryDir.name,
                folderPath = entryDir.absolutePath,
                id = parsed.id,
                title = parsed.title,
                text = parsed.text,
                dateIso = parsed.date,
                imagePaths = absoluteImagePaths,
                summarySection = parsed.summarySection,
                qaItems = parsed.qaItems,
                rawNotes = parsed.rawNotes,
                compiledWithGemini = parsed.compiledWithGemini,
                places = parsed.places,
                compileStatus = parsed.compileStatus,
                driveSyncPending = parsed.driveSyncPending,
                includeSummary = parsed.includeSummary,
                driveSyncedAt = parsed.driveSyncedAt,
                driveFolderId = parsed.driveFolderId,
                driveTextFileId = parsed.driveTextFileId,
                driveImageFileIds = parsed.driveImageFileIds,
                updatedAt = if (parsed.updatedAt > 0L) parsed.updatedAt else parsed.id,
            )
        }.getOrNull()
    }

    /**
     * Best-effort zero-permission scan for images belonging to [targetDate] inside scoped MediaStore
     * (app-owned media) and app-private folders (Gemini chat photos & Document Vault images).
     * For full gallery access without broad storage permissions, the UI pairs this with Photo Picker.
     */
    suspend fun discoverDayImagesFromAppScope(targetDate: LocalDate): List<StagedDiaryImage> =
        withContext(Dispatchers.IO) {
            val zone = ZoneId.systemDefault()
            val targetIso = targetDate.toString()
            val stagingDir = getStagingDir()
            val discovered = mutableListOf<StagedDiaryImage>()
            val seenPaths = mutableSetOf<String>()

            // 1. Zero-permission MediaStore query (returns app-owned media cleanly)
            runCatching {
                val projection = arrayOf(
                    MediaStore.Images.Media._ID,
                    MediaStore.Images.Media.DISPLAY_NAME,
                    MediaStore.Images.Media.DATE_TAKEN,
                    MediaStore.Images.Media.DATE_ADDED,
                    MediaStore.Images.Media.SIZE,
                )
                val dayStartMillis = targetDate.atStartOfDay(zone).toInstant().toEpochMilli()
                val dayEndMillis = targetDate.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
                context.contentResolver.query(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    projection,
                    null,
                    null,
                    "${MediaStore.Images.Media.DATE_ADDED} DESC",
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                    val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                    val takenCol = cursor.getColumnIndex(MediaStore.Images.Media.DATE_TAKEN)
                    val addedCol = cursor.getColumnIndex(MediaStore.Images.Media.DATE_ADDED)
                    var scanned = 0
                    while (cursor.moveToNext() && scanned < 60 && discovered.size < 16) {
                        scanned++
                        val mediaId = cursor.getLong(idCol)
                        val name = cursor.getString(nameCol) ?: "Photo_$mediaId.jpg"
                        val takenMs = if (takenCol >= 0) cursor.getLong(takenCol) else 0L
                        val addedMs = if (addedCol >= 0) cursor.getLong(addedCol) * 1000L else 0L
                        val bestMs = if (takenMs > 0L) takenMs else addedMs
                        if (bestMs in dayStartMillis until dayEndMillis) {
                            val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, mediaId)
                            stageUriCompressed(uri, targetDate, stagingDir, preselected = false)?.let { staged ->
                                if (seenPaths.add(staged.localFilePath)) {
                                    discovered.add(staged.copy(displayName = name))
                                }
                            }
                        }
                    }
                }
            }

            // 2. App-internal image folders (Gemini Chat attachments & Document Vault images created on targetDate)
            val appSubDirs = listOf(
                File(context.filesDir, "gemini_chat_images"),
                File(context.filesDir, "document_vault"),
            )
            for (dir in appSubDirs) {
                if (!dir.exists()) continue
                dir.listFiles()?.forEach { file ->
                    if (!file.isFile) return@forEach
                    val ext = file.extension.lowercase(Locale.US)
                    if (ext !in setOf("jpg", "jpeg", "png", "webp", "heic", "heif")) return@forEach
                    val fileDay = Instant.ofEpochMilli(file.lastModified()).atZone(zone).toLocalDate()
                    if (fileDay == targetDate && discovered.size < 20) {
                        val compressedResult = compressFileBytes(file)
                        if (compressedResult != null) {
                            val outFile = File(stagingDir, "day_${UUID.randomUUID()}.jpg")
                            outFile.writeBytes(compressedResult.bytes)
                            if (seenPaths.add(outFile.absolutePath)) {
                                discovered.add(
                                    StagedDiaryImage(
                                        id = UUID.randomUUID().toString(),
                                        localFilePath = outFile.absolutePath,
                                        displayName = file.name,
                                        captureDayIso = targetIso,
                                        originalBytes = compressedResult.originalBytes,
                                        compressedBytes = compressedResult.bytes.size.toLong(),
                                        matchesSelectedDay = true,
                                        selected = false,
                                    ),
                                )
                            }
                        }
                    }
                }
            }

            discovered
        }

    suspend fun stageAndCompressPickedUris(
        uris: List<Uri>,
        targetDate: LocalDate,
    ): List<StagedDiaryImage> = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) return@withContext emptyList()
        val stagingDir = getStagingDir()
        uris.mapNotNull { uri ->
            stageUriCompressed(uri, targetDate, stagingDir, preselected = true)
        }
    }

    /**
     * Zero-permission date-filtered pick: compresses chosen URIs and keeps ONLY photos whose
     * capture/EXIF/MediaStore/filename date matches [targetDate].
     */
    suspend fun stageAndCompressUrisForDateOnly(
        uris: List<Uri>,
        targetDate: LocalDate,
    ): DateFilteredPickResult = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) return@withContext DateFilteredPickResult(emptyList(), 0)
        val stagingDir = getStagingDir()
        val matched = mutableListOf<StagedDiaryImage>()
        var skipped = 0
        uris.forEach { uri ->
            val staged = stageUriCompressed(uri, targetDate, stagingDir, preselected = true)
            if (staged != null && staged.matchesSelectedDay) {
                matched.add(staged)
            } else {
                staged?.localFilePath?.let { path -> runCatching { File(path).delete() } }
                skipped++
            }
        }
        DateFilteredPickResult(matched = matched, skippedNonMatchingCount = skipped)
    }

    private fun stageUriCompressed(
        uri: Uri,
        targetDate: LocalDate,
        stagingDir: File,
        preselected: Boolean,
    ): StagedDiaryImage? {
        return runCatching {
            val displayName = resolveDisplayName(uri)
            val captureDate = resolveImageDate(uri, displayName)
            val compressed = compressUriToJpeg(uri) ?: return@runCatching null
            val outFile = File(stagingDir, "staged_${UUID.randomUUID()}.jpg")
            outFile.writeBytes(compressed.bytes)
            val captureIso = captureDate?.toString()
            StagedDiaryImage(
                id = UUID.randomUUID().toString(),
                localFilePath = outFile.absolutePath,
                displayName = displayName,
                captureDayIso = captureIso,
                originalBytes = compressed.originalBytes,
                compressedBytes = compressed.bytes.size.toLong(),
                matchesSelectedDay = captureDate == targetDate,
                selected = preselected,
            )
        }.getOrNull()
    }

    suspend fun createEntry(
        title: String,
        text: String,
        dateIso: String,
        imageSources: List<String>, // either local staging/file paths or content:// URIs
        summarySection: String = "",
        qaItems: List<DiaryQaItem> = emptyList(),
        rawNotes: String = "",
        compiledWithGemini: Boolean = false,
        places: List<DiaryPlace> = emptyList(),
        compileStatus: String = DiaryEntryModel.COMPILE_NONE,
        driveSyncPending: Boolean = true,
        includeSummary: Boolean = false,
    ): DiaryEntryModel = withContext(Dispatchers.IO) {
        val timestampString = Instant.now().toString().replace(":", "-").replace(".", "-")
        val entryDir = File(getAppDir(), timestampString).apply { mkdirs() }
        val imgsDir = File(entryDir, "imgs").apply { mkdirs() }

        val savedFilenames = saveCompressedImageSources(imageSources, imgsDir, entryDir.absolutePath)

        val now = System.currentTimeMillis()
        val data = DiaryEntryJson(
            id = now,
            title = title.trim(),
            text = text.trim(),
            date = dateIso,
            images = savedFilenames,
            summarySection = summarySection.trim(),
            qaItems = qaItems.filter { it.question.isNotBlank() && it.answer.isNotBlank() },
            rawNotes = rawNotes.trim(),
            compiledWithGemini = compiledWithGemini,
            places = places,
            compileStatus = compileStatus,
            driveSyncPending = driveSyncPending,
            includeSummary = includeSummary,
            updatedAt = now,
        )
        File(entryDir, "data.json").writeText(json.encodeToString(data))

        DiaryEntryModel(
            folderName = entryDir.name,
            folderPath = entryDir.absolutePath,
            id = now,
            title = data.title,
            text = data.text,
            dateIso = dateIso,
            imagePaths = savedFilenames.map { File(imgsDir, it).absolutePath },
            summarySection = data.summarySection,
            qaItems = data.qaItems,
            rawNotes = data.rawNotes,
            compiledWithGemini = data.compiledWithGemini,
            places = data.places,
            compileStatus = data.compileStatus,
            driveSyncPending = data.driveSyncPending,
            includeSummary = data.includeSummary,
            updatedAt = now,
        )
    }

    suspend fun updateEntry(
        folderPath: String,
        existingId: Long,
        title: String,
        text: String,
        dateIso: String,
        currentSources: List<String>, // existing entry file path, staging file path, or content:// URI
        summarySection: String = "",
        qaItems: List<DiaryQaItem> = emptyList(),
        rawNotes: String = "",
        compiledWithGemini: Boolean = false,
        places: List<DiaryPlace> = emptyList(),
        compileStatus: String? = null,
        driveSyncPending: Boolean = true,
        includeSummary: Boolean? = null,
    ): DiaryEntryModel = withContext(Dispatchers.IO) {
        val entryDir = File(folderPath)
        if (!entryDir.exists()) entryDir.mkdirs()
        val imgsDir = File(entryDir, "imgs").apply { mkdirs() }

        val previous = loadEntryInternal(entryDir)
        val savedFilenames = saveCompressedImageSources(currentSources, imgsDir, entryDir.absolutePath)

        // Remove unreferenced images in imgsDir
        imgsDir.listFiles()?.forEach { file ->
            if (file.name !in savedFilenames) {
                file.delete()
            }
        }

        val now = System.currentTimeMillis()
        val keptImageIds = previous?.driveImageFileIds
            ?.filterKeys { it in savedFilenames }
            .orEmpty()

        val resolvedCompileStatus = compileStatus ?: previous?.compileStatus ?: DiaryEntryModel.COMPILE_NONE
        val resolvedIncludeSummary = includeSummary ?: previous?.includeSummary ?: summarySection.isNotBlank()

        val data = DiaryEntryJson(
            id = existingId,
            title = title.trim(),
            text = text.trim(),
            date = dateIso,
            images = savedFilenames,
            summarySection = summarySection.trim(),
            qaItems = qaItems.filter { it.question.isNotBlank() && it.answer.isNotBlank() },
            rawNotes = rawNotes.trim(),
            compiledWithGemini = compiledWithGemini,
            places = places,
            compileStatus = resolvedCompileStatus,
            driveSyncPending = driveSyncPending,
            includeSummary = resolvedIncludeSummary,
            driveSyncedAt = previous?.driveSyncedAt ?: 0L,
            driveFolderId = previous?.driveFolderId ?: "",
            driveTextFileId = previous?.driveTextFileId ?: "",
            driveImageFileIds = keptImageIds,
            updatedAt = now,
        )
        File(entryDir, "data.json").writeText(json.encodeToString(data))

        loadEntryInternal(entryDir) ?: DiaryEntryModel(
            folderName = entryDir.name,
            folderPath = entryDir.absolutePath,
            id = existingId,
            title = data.title,
            text = data.text,
            dateIso = dateIso,
            imagePaths = savedFilenames.map { File(imgsDir, it).absolutePath },
            summarySection = data.summarySection,
            qaItems = data.qaItems,
            rawNotes = data.rawNotes,
            compiledWithGemini = data.compiledWithGemini,
            places = data.places,
            compileStatus = resolvedCompileStatus,
            driveSyncPending = driveSyncPending,
            includeSummary = resolvedIncludeSummary,
            driveSyncedAt = data.driveSyncedAt,
            driveFolderId = data.driveFolderId,
            driveTextFileId = data.driveTextFileId,
            driveImageFileIds = keptImageIds,
            updatedAt = now,
        )
    }

    suspend fun updateCompileStatus(
        folderPath: String,
        status: String,
    ): DiaryEntryModel? = withContext(Dispatchers.IO) {
        val entryDir = File(folderPath)
        val dataFile = File(entryDir, "data.json")
        if (!dataFile.exists()) return@withContext null
        val existing = runCatching { json.decodeFromString<DiaryEntryJson>(dataFile.readText()) }.getOrNull()
            ?: return@withContext null
        val updated = existing.copy(compileStatus = status)
        dataFile.writeText(json.encodeToString(updated))
        loadEntryInternal(entryDir)
    }

    suspend fun applyCompiledResult(
        folderPath: String,
        title: String,
        compiledBody: String,
        driveSyncPending: Boolean = true,
    ): DiaryEntryModel? = withContext(Dispatchers.IO) {
        val entryDir = File(folderPath)
        val dataFile = File(entryDir, "data.json")
        if (!dataFile.exists()) return@withContext null
        val existing = runCatching { json.decodeFromString<DiaryEntryJson>(dataFile.readText()) }.getOrNull()
            ?: return@withContext null
        val updated = existing.copy(
            title = title.trim().ifBlank { existing.title },
            text = compiledBody.trim(),
            compiledWithGemini = true,
            compileStatus = DiaryEntryModel.COMPILE_DONE,
            driveSyncPending = driveSyncPending,
            updatedAt = System.currentTimeMillis(),
        )
        dataFile.writeText(json.encodeToString(updated))
        loadEntryInternal(entryDir)
    }

    suspend fun updateDriveSyncPending(
        folderPath: String,
        pending: Boolean,
    ): DiaryEntryModel? = withContext(Dispatchers.IO) {
        val entryDir = File(folderPath)
        val dataFile = File(entryDir, "data.json")
        if (!dataFile.exists()) return@withContext null
        val existing = runCatching { json.decodeFromString<DiaryEntryJson>(dataFile.readText()) }.getOrNull()
            ?: return@withContext null
        val updated = existing.copy(driveSyncPending = pending)
        dataFile.writeText(json.encodeToString(updated))
        loadEntryInternal(entryDir)
    }

    suspend fun loadPlannedPlaces(): List<PlannedPlace> = withContext(Dispatchers.IO) {
        val file = File(getAppDir(), PLANNED_PLACES_FILE_NAME)
        if (!file.exists()) return@withContext emptyList()
        runCatching {
            json.decodeFromString<List<PlannedPlace>>(file.readText())
        }.getOrDefault(emptyList())
            .sortedByDescending { it.updatedAt }
    }

    suspend fun savePlannedPlaces(places: List<PlannedPlace>) = withContext(Dispatchers.IO) {
        val file = File(getAppDir(), PLANNED_PLACES_FILE_NAME)
        file.writeText(json.encodeToString(places))
    }

    suspend fun updateDriveSyncMetadata(
        folderPath: String,
        driveSyncedAt: Long,
        driveFolderId: String,
        driveTextFileId: String,
        driveImageFileIds: Map<String, String>,
    ): DiaryEntryModel? = withContext(Dispatchers.IO) {
        val entryDir = File(folderPath)
        val dataFile = File(entryDir, "data.json")
        if (!dataFile.exists()) return@withContext null
        val existing = runCatching { json.decodeFromString<DiaryEntryJson>(dataFile.readText()) }.getOrNull()
            ?: return@withContext null
        val updated = existing.copy(
            driveSyncedAt = driveSyncedAt,
            driveSyncPending = false,
            driveFolderId = driveFolderId,
            driveTextFileId = driveTextFileId,
            driveImageFileIds = driveImageFileIds,
        )
        dataFile.writeText(json.encodeToString(updated))
        loadEntryInternal(entryDir)
    }

    suspend fun upsertRestoredEntryFromDrive(
        entryJson: DiaryEntryJson,
        imageBytesByFilename: Map<String, ByteArray>,
    ): DiaryEntryModel = withContext(Dispatchers.IO) {
        val all = loadEntries()
        val existing = all.firstOrNull { it.id == entryJson.id }
        val entryDir = if (existing != null) {
            File(existing.folderPath)
        } else {
            val safeFolder = "drive_${entryJson.date.take(10)}_${entryJson.id}"
            File(getAppDir(), safeFolder).apply { mkdirs() }
        }
        val imgsDir = File(entryDir, "imgs").apply { mkdirs() }
        val savedFilenames = mutableListOf<String>()
        entryJson.images.forEach { fileName ->
            val targetFile = File(imgsDir, fileName)
            val bytes = imageBytesByFilename[fileName]
            if (bytes != null && bytes.isNotEmpty()) {
                targetFile.writeBytes(bytes)
                savedFilenames.add(fileName)
            } else if (targetFile.exists()) {
                savedFilenames.add(fileName)
            }
        }
        val normalized = entryJson.copy(images = savedFilenames)
        File(entryDir, "data.json").writeText(json.encodeToString(normalized))
        loadEntryInternal(entryDir)!!
    }

    suspend fun deleteEntry(folderPath: String) = withContext(Dispatchers.IO) {
        File(folderPath).deleteRecursively()
        Unit
    }

    private fun saveCompressedImageSources(
        sources: List<String>,
        imgsDir: File,
        entryDirAbsPath: String,
    ): List<String> {
        val savedFilenames = mutableListOf<String>()
        sources.forEachIndexed { index, source ->
            val trimmed = source.trim()
            if (trimmed.isEmpty()) return@forEachIndexed

            if (trimmed.startsWith(entryDirAbsPath)) {
                val existingFile = File(trimmed)
                if (existingFile.exists() && existingFile.length() > 0L) {
                    savedFilenames.add(existingFile.name)
                }
            } else if (trimmed.startsWith("/")) {
                val srcFile = File(trimmed)
                if (srcFile.exists() && srcFile.length() > 0L) {
                    val filename = "img_${index}_${System.currentTimeMillis()}.jpg"
                    val destFile = File(imgsDir, filename)
                    val isAlreadyStagedJpeg = srcFile.absolutePath.startsWith(getStagingDir().absolutePath) &&
                        srcFile.extension.equals("jpg", ignoreCase = true)
                    if (isAlreadyStagedJpeg) {
                        srcFile.copyTo(destFile, overwrite = true)
                    } else {
                        val compressed = compressFileBytes(srcFile)
                        if (compressed != null) {
                            destFile.writeBytes(compressed.bytes)
                        } else {
                            srcFile.copyTo(destFile, overwrite = true)
                        }
                    }
                    savedFilenames.add(filename)
                }
            } else {
                val uri = Uri.parse(trimmed)
                val filename = "img_${index}_${System.currentTimeMillis()}.jpg"
                val destFile = File(imgsDir, filename)
                val compressed = compressUriToJpeg(uri)
                if (compressed != null) {
                    destFile.writeBytes(compressed.bytes)
                    savedFilenames.add(filename)
                } else {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        destFile.outputStream().use { output -> input.copyTo(output) }
                        savedFilenames.add(filename)
                    }
                }
            }
        }
        return savedFilenames
    }

    private fun compressUriToJpeg(uri: Uri): CompressedImageResult? {
        val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
        if (rawBytes.isEmpty()) return null
        val originalSize = rawBytes.size.toLong()

        val bitmap: Bitmap? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    val w = info.size.width
                    val h = info.size.height
                    val maxDim = maxOf(w, h)
                    if (maxDim > MAX_IMAGE_DIM) {
                        val scale = MAX_IMAGE_DIM.toFloat() / maxDim.toFloat()
                        decoder.setTargetSize(
                            (w * scale).roundToInt().coerceAtLeast(1),
                            (h * scale).roundToInt().coerceAtLeast(1),
                        )
                    }
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
            }.getOrNull()
        } else {
            null
        } ?: decodeAndScaleWithExif(rawBytes)

        if (bitmap == null) {
            return CompressedImageResult(rawBytes, originalSize)
        }

        return try {
            val scaled = scaleBitmapIfNeeded(bitmap)
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            if (scaled != bitmap) scaled.recycle()
            val compressedBytes = out.toByteArray()
            val chosen = if (compressedBytes.size < rawBytes.size || compressedBytes.isNotEmpty()) {
                compressedBytes
            } else {
                rawBytes
            }
            CompressedImageResult(chosen, originalSize)
        } finally {
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }

    private fun compressFileBytes(file: File): CompressedImageResult? {
        if (!file.exists() || file.length() <= 0L) return null
        val rawBytes = runCatching { file.readBytes() }.getOrNull() ?: return null
        val originalSize = rawBytes.size.toLong()
        val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                val source = ImageDecoder.createSource(file)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    val w = info.size.width
                    val h = info.size.height
                    val maxDim = maxOf(w, h)
                    if (maxDim > MAX_IMAGE_DIM) {
                        val scale = MAX_IMAGE_DIM.toFloat() / maxDim.toFloat()
                        decoder.setTargetSize(
                            (w * scale).roundToInt().coerceAtLeast(1),
                            (h * scale).roundToInt().coerceAtLeast(1),
                        )
                    }
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
            }.getOrNull()
        } else {
            null
        } ?: decodeAndScaleWithExif(rawBytes)

        if (bitmap == null) {
            return CompressedImageResult(rawBytes, originalSize)
        }

        return try {
            val scaled = scaleBitmapIfNeeded(bitmap)
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            if (scaled != bitmap) scaled.recycle()
            val compressedBytes = out.toByteArray()
            CompressedImageResult(
                bytes = if (compressedBytes.isNotEmpty()) compressedBytes else rawBytes,
                originalBytes = originalSize,
            )
        } finally {
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }

    private fun decodeAndScaleWithExif(rawBytes: ByteArray): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, boundsOpts)
        val w = boundsOpts.outWidth
        val h = boundsOpts.outHeight
        if (w <= 0 || h <= 0) return null

        var sampleSize = 1
        while (maxOf(w / sampleSize, h / sampleSize) > MAX_IMAGE_DIM * 2) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts) ?: return null

        val orientation = runCatching {
            rawBytes.inputStream().use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            }
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val rotationDegrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (rotationDegrees == 0f) return decoded

        val matrix = Matrix().apply { postRotate(rotationDegrees) }
        val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        if (rotated != decoded) decoded.recycle()
        return rotated
    }

    private fun scaleBitmapIfNeeded(bitmap: Bitmap): Bitmap {
        val maxDim = maxOf(bitmap.width, bitmap.height)
        if (maxDim <= MAX_IMAGE_DIM) return bitmap
        val scale = MAX_IMAGE_DIM.toFloat() / maxDim.toFloat()
        val targetW = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
        val targetH = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    private fun resolveDisplayName(uri: Uri): String {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = cursor.getString(idx)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: "photo_${System.currentTimeMillis()}.jpg"
    }

    private fun resolveImageDate(uri: Uri, displayName: String): LocalDate? {
        val zone = ZoneId.systemDefault()

        // 1. Check MediaStore DATE_TAKEN / DATE_MODIFIED / DATE_ADDED if provider exposes it
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(
                    MediaStore.MediaColumns.DATE_TAKEN,
                    MediaStore.MediaColumns.DATE_ADDED,
                    MediaStore.MediaColumns.DATE_MODIFIED,
                ),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val takenIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_TAKEN)
                    if (takenIdx >= 0) {
                        val taken = cursor.getLong(takenIdx)
                        if (taken > 1_000_000_000_000L) {
                            return Instant.ofEpochMilli(taken).atZone(zone).toLocalDate()
                        }
                    }
                    val modifiedIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
                    if (modifiedIdx >= 0) {
                        val mod = cursor.getLong(modifiedIdx)
                        if (mod > 1_000_000_000L) {
                            return Instant.ofEpochSecond(mod).atZone(zone).toLocalDate()
                        }
                    }
                    val addedIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED)
                    if (addedIdx >= 0) {
                        val added = cursor.getLong(addedIdx)
                        if (added > 1_000_000_000L) {
                            return Instant.ofEpochSecond(added).atZone(zone).toLocalDate()
                        }
                    }
                }
            }
        }

        // 2. Check EXIF capture timestamp
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                val rawDate = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                    ?: exif.getAttribute(ExifInterface.TAG_DATETIME_DIGITIZED)
                    ?: exif.getAttribute(ExifInterface.TAG_DATETIME)
                if (!rawDate.isNullOrBlank()) {
                    val parsed = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).parse(rawDate.trim())
                    if (parsed != null) {
                        return Instant.ofEpochMilli(parsed.time).atZone(zone).toLocalDate()
                    }
                }
            }
        }

        // 3. Fallback: parse IMG_20261217_... or PXL_20261217_... style filenames
        val match = Regex("""(20\d{2})[-_]?([01]\d)[-_]?([0-3]\d)""").find(displayName)
        if (match != null) {
            return runCatching {
                LocalDate.of(
                    match.groupValues[1].toInt(),
                    match.groupValues[2].toInt(),
                    match.groupValues[3].toInt(),
                )
            }.getOrNull()
        }

        return null
    }
}
