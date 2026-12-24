package com.savindu.slate.sync

import com.savindu.slate.model.PlacedImageItem
import com.savindu.slate.model.ShapeItem
import com.savindu.slate.model.SlateDocument
import com.savindu.slate.model.SlateMode
import com.savindu.slate.model.StrokeItem
import com.savindu.slate.model.TextBoxItem
import kotlin.math.max

/**
 * State-based CRDT merger for [SlateDocument]:
 * - Merges strokes, text boxes, and placed images by unique item ID (observed-remove set union).
 * - Applies per-item deletion tombstones (`deletedItemIds: Map<String, Long>`) so erased/removed items
 *   do not resurrect when merging concurrent edits across devices or collaborators.
 * - Uses Last-Writer-Wins (LWW) by `updatedAt` (with deterministic tie-breakers) for mutable properties
 *   such as text edits, move (`x`, `y`), `scale`, `rotation`, `colorArgb`, and board `title`.
 */
object SlateCrdtMerger {

    private const val MAX_TOMBSTONES_PER_DOC = 2000

    fun mergeDocuments(local: SlateDocument, remote: SlateDocument): SlateDocument {
        // 1. Merge item tombstones (max deletion timestamp wins)
        val rawTombstones = HashMap<String, Long>(
            local.deletedItemIds.size + remote.deletedItemIds.size
        )
        for ((id, ts) in local.deletedItemIds) {
            rawTombstones[id] = ts
        }
        for ((id, ts) in remote.deletedItemIds) {
            val prev = rawTombstones[id]
            if (prev == null || ts > prev) {
                rawTombstones[id] = ts
            }
        }
        val mergedTombstones: Map<String, Long> = if (rawTombstones.size > MAX_TOMBSTONES_PER_DOC) {
            rawTombstones.entries
                .sortedByDescending { it.value }
                .take(MAX_TOMBSTONES_PER_DOC)
                .associate { it.key to it.value }
        } else {
            rawTombstones
        }

        // 2. Merge Strokes (set union by ID, tombstone filtering, chronological z-order preserved)
        val strokeMap = LinkedHashMap<String, Pair<StrokeItem, Int>>()
        var orderCounter = 0
        for (s in local.strokes) {
            strokeMap[s.id] = s to orderCounter++
        }
        for (s in remote.strokes) {
            val existing = strokeMap[s.id]
            if (existing == null) {
                strokeMap[s.id] = s to orderCounter++
            } else if (s.updatedAt > existing.first.updatedAt) {
                strokeMap[s.id] = s to existing.second
            }
        }
        val mergedStrokes = strokeMap.values
            .filter { (stroke, _) ->
                val tombTs = mergedTombstones[stroke.id] ?: Long.MIN_VALUE
                stroke.updatedAt > tombTs
            }
            .sortedWith(
                compareBy<Pair<StrokeItem, Int>> { it.first.updatedAt }
                    .thenBy { it.second }
                    .thenBy { it.first.id }
            )
            .map { it.first }

        // 3. Merge Text Boxes (set union by ID, LWW for move/scale/content, tombstone filtering)
        val textMap = LinkedHashMap<String, TextBoxItem>()
        for (t in local.texts) {
            textMap[t.id] = t
        }
        for (r in remote.texts) {
            val l = textMap[r.id]
            if (l == null || pickRemoteText(l, r)) {
                textMap[r.id] = r
            }
        }
        val mergedTexts = textMap.values
            .filter { t ->
                val tombTs = mergedTombstones[t.id] ?: Long.MIN_VALUE
                t.updatedAt > tombTs
            }
            .sortedWith(compareBy<TextBoxItem> { it.updatedAt }.thenBy { it.id })

        // 4. Merge Placed Images (set union by ID, LWW for move/scale/rotation, tombstone filtering)
        val imageMap = LinkedHashMap<String, PlacedImageItem>()
        for (img in local.images) {
            imageMap[img.id] = img
        }
        for (r in remote.images) {
            val l = imageMap[r.id]
            if (l == null || pickRemoteImage(l, r)) {
                imageMap[r.id] = r
            }
        }
        val mergedImages = imageMap.values
            .filter { img ->
                val tombTs = mergedTombstones[img.id] ?: Long.MIN_VALUE
                img.updatedAt > tombTs
            }
            .sortedWith(compareBy<PlacedImageItem> { it.updatedAt }.thenBy { it.id })

        // 4b. Merge Shapes (set union by ID, LWW for text/move/resize/style, tombstone filtering)
        val shapeMap = LinkedHashMap<String, ShapeItem>()
        for (sh in local.shapes) {
            shapeMap[sh.id] = sh
        }
        for (r in remote.shapes) {
            val l = shapeMap[r.id]
            if (l == null || pickRemoteShape(l, r)) {
                shapeMap[r.id] = r
            }
        }
        val mergedShapes = shapeMap.values
            .filter { sh ->
                val tombTs = mergedTombstones[sh.id] ?: Long.MIN_VALUE
                sh.updatedAt > tombTs
            }
            .sortedWith(compareBy<ShapeItem> { it.updatedAt }.thenBy { it.id })

        // 5. Merge Board Title (LWW by titleUpdatedAt with deterministic tie-breaker)
        val chooseRemoteTitle = when {
            remote.titleUpdatedAt > local.titleUpdatedAt -> true
            remote.titleUpdatedAt < local.titleUpdatedAt -> false
            else -> remote.title > local.title
        }
        val mergedTitle = if (chooseRemoteTitle) remote.title else local.title
        val mergedTitleTs = max(local.titleUpdatedAt, remote.titleUpdatedAt)

        // 6. Merge Folder Assignment (LWW by folderUpdatedAt with deterministic tie-breaker)
        val chooseRemoteFolder = when {
            remote.folderUpdatedAt > local.folderUpdatedAt -> true
            remote.folderUpdatedAt < local.folderUpdatedAt -> false
            else -> (remote.folderId.orEmpty()) > (local.folderId.orEmpty())
        }
        val mergedFolderId = if (chooseRemoteFolder) remote.folderId else local.folderId
        val mergedFolderTs = max(local.folderUpdatedAt, remote.folderUpdatedAt)

        // 7. Merge Page Template (LWW by templateUpdatedAt with deterministic tie-breaker)
        val chooseRemoteTemplate = when {
            remote.templateUpdatedAt > local.templateUpdatedAt -> true
            remote.templateUpdatedAt < local.templateUpdatedAt -> false
            else -> remote.pageTemplate.name > local.pageTemplate.name
        }
        val mergedTemplate = if (chooseRemoteTemplate) remote.pageTemplate else local.pageTemplate
        val mergedTemplateTs = max(local.templateUpdatedAt, remote.templateUpdatedAt)

        // 8. Merge Note Mode & Text Note Content (LWW by noteUpdatedAt with deterministic tie-breaker)
        val mergedMode = when {
            local.mode == SlateMode.NOTE && remote.mode == SlateMode.NOTE -> SlateMode.NOTE
            local.mode != remote.mode -> {
                if (remote.noteUpdatedAt > local.noteUpdatedAt ||
                    (remote.noteUpdatedAt == local.noteUpdatedAt && remote.updatedAt > local.updatedAt)
                ) {
                    remote.mode
                } else {
                    local.mode
                }
            }
            else -> SlateMode.CANVAS
        }
        val chooseRemoteNoteText = when {
            remote.noteUpdatedAt > local.noteUpdatedAt -> true
            remote.noteUpdatedAt < local.noteUpdatedAt -> false
            else -> remote.noteText > local.noteText
        }
        val mergedNoteText = if (chooseRemoteNoteText) remote.noteText else local.noteText
        val mergedNoteUpdatedAt = max(local.noteUpdatedAt, remote.noteUpdatedAt)

        // 9. Merge Text Note Card Color (LWW by noteColorUpdatedAt with deterministic tie-breaker)
        val chooseRemoteNoteColor = when {
            remote.noteColorUpdatedAt > local.noteColorUpdatedAt -> true
            remote.noteColorUpdatedAt < local.noteColorUpdatedAt -> false
            else -> remote.noteColorArgb > local.noteColorArgb
        }
        val mergedNoteColor = if (chooseRemoteNoteColor) remote.noteColorArgb else local.noteColorArgb
        val mergedNoteColorUpdatedAt = max(local.noteColorUpdatedAt, remote.noteColorUpdatedAt)

        val mergedVersion = max(local.version, remote.version) + 1L
        val mergedUpdatedAt = max(local.updatedAt, remote.updatedAt)

        return SlateDocument(
            id = local.id,
            title = mergedTitle,
            updatedAt = mergedUpdatedAt,
            strokes = mergedStrokes,
            texts = mergedTexts,
            images = mergedImages,
            shapes = mergedShapes,
            version = mergedVersion,
            titleUpdatedAt = mergedTitleTs,
            deletedItemIds = mergedTombstones,
            folderId = mergedFolderId,
            folderUpdatedAt = mergedFolderTs,
            pageTemplate = mergedTemplate,
            templateUpdatedAt = mergedTemplateTs,
            backupEnabled = local.backupEnabled,
            mode = mergedMode,
            noteText = mergedNoteText,
            noteUpdatedAt = mergedNoteUpdatedAt,
            noteColorArgb = mergedNoteColor,
            noteColorUpdatedAt = mergedNoteColorUpdatedAt
        )
    }

    private fun pickRemoteText(local: TextBoxItem, remote: TextBoxItem): Boolean {
        if (remote.updatedAt != local.updatedAt) {
            return remote.updatedAt > local.updatedAt
        }
        val localSig = "${local.text}|${local.x}|${local.y}|${local.scale}|${local.fontSize}|${local.colorArgb}"
        val remoteSig = "${remote.text}|${remote.x}|${remote.y}|${remote.scale}|${remote.fontSize}|${remote.colorArgb}"
        return remoteSig > localSig
    }

    private fun pickRemoteImage(local: PlacedImageItem, remote: PlacedImageItem): Boolean {
        if (remote.updatedAt != local.updatedAt) {
            return remote.updatedAt > local.updatedAt
        }
        val localSig = "${local.fileName}|${local.x}|${local.y}|${local.scale}|${local.rotation}"
        val remoteSig = "${remote.fileName}|${remote.x}|${remote.y}|${remote.scale}|${remote.rotation}"
        return remoteSig > localSig
    }

    private fun pickRemoteShape(local: ShapeItem, remote: ShapeItem): Boolean {
        if (remote.updatedAt != local.updatedAt) {
            return remote.updatedAt > local.updatedAt
        }
        val localSig = "${local.kind.name}|${local.text}|${local.x}|${local.y}|${local.width}|${local.height}|${local.strokeColorArgb}"
        val remoteSig = "${remote.kind.name}|${remote.text}|${remote.x}|${remote.y}|${remote.width}|${remote.height}|${remote.strokeColorArgb}"
        return remoteSig > localSig
    }

    /**
     * Checks whether two documents have identical visible content & tombstones so sync avoids
     * redundant re-uploads when CRDT merge produces no net change over remote.
     */
    fun hasContentDifference(a: SlateDocument, b: SlateDocument): Boolean {
        if (a.title != b.title) return true
        if (a.mode != b.mode) return true
        if (a.noteText != b.noteText) return true
        if (a.noteColorArgb != b.noteColorArgb) return true
        if (a.folderId != b.folderId) return true
        if (a.pageTemplate != b.pageTemplate) return true
        if (a.strokes.size != b.strokes.size) return true
        if (a.texts.size != b.texts.size) return true
        if (a.images.size != b.images.size) return true
        if (a.shapes.size != b.shapes.size) return true
        if (a.deletedItemIds != b.deletedItemIds) return true
        if (a.strokes != b.strokes) return true
        if (a.texts != b.texts) return true
        if (a.images != b.images) return true
        if (a.shapes != b.shapes) return true
        return false
    }
}
