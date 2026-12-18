package com.example.data.local

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Locale

@Serializable
data class SyncTombstonesPayload(
    val deletions: Map<String, Map<String, Long>> = emptyMap(),
    val revivals: Map<String, Map<String, Long>> = emptyMap(),
)

class SyncTombstoneStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE,
    )

    companion object {
        private const val PREFS_NAME = "remainderr_sync_tombstones"
        private const val KEY_PAYLOAD = "tombstones_payload_v1"
        private const val MAX_AGE_MILLIS = 180L * 24L * 60L * 60L * 1000L
        private const val MAX_ENTRIES_PER_BUCKET = 1500

        private val lock = Any()
        private val json = Json {
            ignoreUnknownKeys = true
            prettyPrint = false
            encodeDefaults = false
        }

        const val BUCKET_NOTES = "notes"
        const val BUCKET_NOTE_CATEGORIES = "note_categories"
        const val BUCKET_TASKS = "tasks"
        const val BUCKET_TASKS_UNPINNED = "tasks_unpinned"
        const val BUCKET_TRANSACTIONS = "transactions"
        const val BUCKET_CREDIT_CARDS = "credit_cards"
        const val BUCKET_PASSWORDS = "passwords"
        const val BUCKET_EXAM_REGISTRATIONS = "exam_registrations"
        const val BUCKET_EXAM_STREAMS = "exam_streams"
        const val BUCKET_EXAM_RESULTS = "exam_results"
        const val BUCKET_EXAM_SUBJECT_MARKS = "exam_subject_marks"
        const val BUCKET_EXAM_YEAR_CONFIGS = "exam_year_configs"
        const val BUCKET_ACADEMIC_SUMMARIES = "academic_summaries"
        const val BUCKET_EMAIL_SUMMARIES = "email_summaries"
        const val BUCKET_GITHUB_SUMMARIES = "github_summaries"
        const val BUCKET_GEMINI_CHAT_MESSAGES = "gemini_chat_messages"
        const val BUCKET_GEMINI_CHAT_CATEGORIES = "gemini_chat_categories"
        const val BUCKET_DOCUMENT_FOLDERS = "document_folders"
        const val BUCKET_VAULT_DOCUMENTS = "vault_documents"
        const val BUCKET_DIARY_ENTRIES = "diary_entries"

        private val ALWAYS_RECORD_REVIVAL_BUCKETS = setOf(
            BUCKET_NOTE_CATEGORIES,
            BUCKET_TASKS_UNPINNED,
            BUCKET_EXAM_YEAR_CONFIGS,
            BUCKET_ACADEMIC_SUMMARIES,
            BUCKET_EMAIL_SUMMARIES,
            BUCKET_GITHUB_SUMMARIES,
            BUCKET_GEMINI_CHAT_CATEGORIES,
        )

        fun normalizeCategoryKey(name: String): String =
            name.trim().lowercase(Locale.US)
    }

    fun recordDeletion(bucket: String, id: String, atMillis: Long = System.currentTimeMillis()) {
        val cleanId = id.trim()
        if (cleanId.isEmpty()) return
        recordDeletions(bucket, listOf(cleanId), atMillis)
    }

    fun recordDeletions(
        bucket: String,
        ids: Collection<String>,
        atMillis: Long = System.currentTimeMillis(),
    ) {
        val cleanIds = ids.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (cleanIds.isEmpty()) return
        synchronized(lock) {
            val current = readLocked()
            val deletions = toMutableNestedMap(current.deletions)
            val revivals = toMutableNestedMap(current.revivals)

            val bucketDeletions = deletions.getOrPut(bucket) { linkedMapOf() }
            val bucketRevivals = revivals[bucket]

            for (id in cleanIds) {
                val existingDel = bucketDeletions[id] ?: 0L
                val ts = maxOf(atMillis, existingDel)
                bucketDeletions[id] = ts
                bucketRevivals?.remove(id)
            }

            writeLocked(pruneAndNormalize(SyncTombstonesPayload(deletions, revivals), atMillis))
        }
    }

    fun recordRevival(bucket: String, id: String, atMillis: Long = System.currentTimeMillis()) {
        val cleanId = id.trim()
        if (cleanId.isEmpty()) return
        recordRevivals(bucket, listOf(cleanId), atMillis)
    }

    fun recordRevivals(
        bucket: String,
        ids: Collection<String>,
        atMillis: Long = System.currentTimeMillis(),
    ) {
        val cleanIds = ids.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (cleanIds.isEmpty()) return
        synchronized(lock) {
            val current = readLocked()
            val deletions = toMutableNestedMap(current.deletions)
            val revivals = toMutableNestedMap(current.revivals)

            val bucketDeletions = deletions[bucket]
            val alwaysRecord = bucket in ALWAYS_RECORD_REVIVAL_BUCKETS
            var modified = false

            for (id in cleanIds) {
                val hadDeletion = bucketDeletions?.remove(id) != null
                if (hadDeletion) modified = true
                if (hadDeletion || alwaysRecord) {
                    val bucketRevivals = revivals.getOrPut(bucket) { linkedMapOf() }
                    val existingRev = bucketRevivals[id] ?: 0L
                    bucketRevivals[id] = maxOf(atMillis, existingRev)
                    modified = true
                }
            }

            if (modified) {
                writeLocked(pruneAndNormalize(SyncTombstonesPayload(deletions, revivals), atMillis))
            }
        }
    }

    fun getSnapshot(): SyncTombstonesPayload = synchronized(lock) {
        pruneAndNormalize(readLocked(), System.currentTimeMillis())
    }

    fun mergeWithRemote(remote: SyncTombstonesPayload?): SyncTombstonesPayload = synchronized(lock) {
        val now = System.currentTimeMillis()
        val local = readLocked()
        if (remote == null) {
            val cleaned = pruneAndNormalize(local, now)
            writeLocked(cleaned)
            return@synchronized cleaned
        }

        val mergedDeletions = toMutableNestedMap(local.deletions)
        remote.deletions.forEach { (bucket, entries) ->
            val target = mergedDeletions.getOrPut(bucket) { linkedMapOf() }
            entries.forEach { (id, ts) ->
                val cleanId = id.trim()
                if (cleanId.isNotEmpty()) {
                    target[cleanId] = maxOf(target[cleanId] ?: 0L, ts)
                }
            }
        }

        val mergedRevivals = toMutableNestedMap(local.revivals)
        remote.revivals.forEach { (bucket, entries) ->
            val target = mergedRevivals.getOrPut(bucket) { linkedMapOf() }
            entries.forEach { (id, ts) ->
                val cleanId = id.trim()
                if (cleanId.isNotEmpty()) {
                    target[cleanId] = maxOf(target[cleanId] ?: 0L, ts)
                }
            }
        }

        val result = pruneAndNormalize(
            SyncTombstonesPayload(deletions = mergedDeletions, revivals = mergedRevivals),
            now,
        )
        writeLocked(result)
        result
    }

    fun markRestoredFromDrive(
        bucketIds: Map<String, Collection<String>>,
        atMillis: Long = System.currentTimeMillis(),
    ) {
        synchronized(lock) {
            val current = readLocked()
            val deletions = toMutableNestedMap(current.deletions)
            val revivals = toMutableNestedMap(current.revivals)

            bucketIds.forEach { (bucket, ids) ->
                val cleanIds = ids.map { it.trim() }.filter { it.isNotEmpty() }
                val bucketDeletions = deletions[bucket]
                val bucketRevivals = revivals.getOrPut(bucket) { linkedMapOf() }
                cleanIds.forEach { id ->
                    bucketDeletions?.remove(id)
                    bucketRevivals[id] = maxOf(bucketRevivals[id] ?: 0L, atMillis)
                }
            }

            writeLocked(pruneAndNormalize(SyncTombstonesPayload(deletions, revivals), atMillis))
        }
    }

    fun activeDeletedMap(
        payload: SyncTombstonesPayload,
        bucket: String,
    ): Map<String, Long> {
        val delMap = payload.deletions[bucket].orEmpty()
        if (delMap.isEmpty()) return emptyMap()
        val revMap = payload.revivals[bucket].orEmpty()
        return delMap.filter { (id, delTs) ->
            val revTs = revMap[id] ?: 0L
            delTs > revTs
        }
    }

    fun isDeleted(
        activeDeletions: Map<String, Long>,
        id: String,
        itemUpdatedAtMillis: Long = 0L,
    ): Boolean {
        val delTs = activeDeletions[id] ?: return false
        return itemUpdatedAtMillis <= 0L || delTs >= itemUpdatedAtMillis
    }

    private fun readLocked(): SyncTombstonesPayload {
        val raw = prefs.getString(KEY_PAYLOAD, null) ?: return SyncTombstonesPayload()
        return runCatching { json.decodeFromString<SyncTombstonesPayload>(raw) }
            .getOrDefault(SyncTombstonesPayload())
    }

    private fun writeLocked(payload: SyncTombstonesPayload) {
        prefs.edit().putString(KEY_PAYLOAD, json.encodeToString(payload)).apply()
    }

    private fun toMutableNestedMap(
        source: Map<String, Map<String, Long>>,
    ): MutableMap<String, MutableMap<String, Long>> {
        val out = linkedMapOf<String, MutableMap<String, Long>>()
        source.forEach { (bucket, inner) ->
            val innerMap = linkedMapOf<String, Long>()
            inner.forEach { (k, v) ->
                val clean = k.trim()
                if (clean.isNotEmpty()) innerMap[clean] = v
            }
            if (innerMap.isNotEmpty()) out[bucket] = innerMap
        }
        return out
    }

    private fun pruneAndNormalize(
        payload: SyncTombstonesPayload,
        nowMillis: Long,
    ): SyncTombstonesPayload {
        val minAllowedTs = (nowMillis - MAX_AGE_MILLIS).coerceAtLeast(1L)
        val deletions = toMutableNestedMap(payload.deletions)
        val revivals = toMutableNestedMap(payload.revivals)

        val allBuckets = (deletions.keys + revivals.keys).toSet()
        for (bucket in allBuckets) {
            val dMap = deletions[bucket]
            val rMap = revivals[bucket]

            if (dMap != null && rMap != null) {
                val delKeys = dMap.keys.toList()
                for (id in delKeys) {
                    val dTs = dMap[id] ?: continue
                    val rTs = rMap[id] ?: continue
                    if (rTs >= dTs) {
                        dMap.remove(id)
                    } else {
                        rMap.remove(id)
                    }
                }
            }

            dMap?.entries?.removeIf { it.value < minAllowedTs }
            rMap?.entries?.removeIf { it.value < minAllowedTs }

            if (dMap != null && dMap.size > MAX_ENTRIES_PER_BUCKET) {
                val kept = dMap.entries.sortedByDescending { it.value }.take(MAX_ENTRIES_PER_BUCKET)
                dMap.clear()
                kept.forEach { dMap[it.key] = it.value }
            }
            if (rMap != null && rMap.size > MAX_ENTRIES_PER_BUCKET) {
                val kept = rMap.entries.sortedByDescending { it.value }.take(MAX_ENTRIES_PER_BUCKET)
                rMap.clear()
                kept.forEach { rMap[it.key] = it.value }
            }

            if (dMap.isNullOrEmpty()) deletions.remove(bucket)
            if (rMap.isNullOrEmpty()) revivals.remove(bucket)
        }

        return SyncTombstonesPayload(
            deletions = deletions,
            revivals = revivals,
        )
    }
}
