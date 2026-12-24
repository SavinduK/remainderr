package com.savindu.slate.sync

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Lightweight plain-file JSON persistence (`drive_sync_meta.json`) tracking:
 * - Signed-in Google account (`signedInEmail`, `displayName`) and short-lived OAuth2 token cache
 * - `"Slate"` folder ID, Drive file IDs, remote `modifiedTime`, local `version`, and uploaded image hashes
 * - Offline dirty queue + slate deletion tombstones (`deletedSlates`) + pending Drive trash operations
 */
class SyncMetadataStore(context: Context) {

    private val metaFile = File(context.filesDir, "drive_sync_meta.json")
    private val mutex = Mutex()

    data class SlateSyncRecord(
        val slateId: String,
        val driveFileId: String? = null,
        val thumbDriveFileId: String? = null,
        val lastSyncedLocalVersion: Long = 0L,
        val lastSyncedRemoteModifiedMs: Long = 0L,
        val dirtyOffline: Boolean = false,
        val isSharedExternal: Boolean = false
    )

    data class PersistedSyncState(
        val signedInEmail: String? = null,
        val displayName: String? = null,
        val lastSyncedAccountEmail: String? = null,
        val cachedAccessToken: String? = null,
        val cachedTokenExpiresAtMs: Long = 0L,
        val lastSyncedAt: Long = 0L,
        val slateFolderId: String? = null,
        val tombstoneFileId: String? = null,
        val records: Map<String, SlateSyncRecord> = emptyMap(),
        val uploadedImages: Map<String, String> = emptyMap(), // fileName (img_h_<hash>.webp) -> driveFileId
        val deletedSlates: Map<String, Long> = emptyMap(),    // slateId -> deletedAtEpochMs
        val pendingTrashFileIds: Set<String> = emptySet()     // Drive file IDs queued for trash while offline
    )

    @Volatile
    private var cachedState: PersistedSyncState? = null

    suspend fun readState(): PersistedSyncState = withContext(Dispatchers.IO) {
        mutex.withLock {
            cachedState?.let { return@withLock it }
            val loaded = readFromDiskUnlocked()
            cachedState = loaded
            loaded
        }
    }

    suspend fun updateState(transform: (PersistedSyncState) -> PersistedSyncState): PersistedSyncState =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val current = cachedState ?: readFromDiskUnlocked()
                val updated = transform(current)
                cachedState = updated
                writeToDiskUnlocked(updated)
                updated
            }
        }

    suspend fun bindAuthorizedAccount(
        email: String,
        displayName: String?,
        accessToken: String,
        tokenExpiresAtMs: Long
    ): PersistedSyncState = updateState { prev ->
        val switchedAccount = !prev.lastSyncedAccountEmail.isNullOrBlank() &&
            email.contains("@") &&
            !prev.lastSyncedAccountEmail.equals(email, ignoreCase = true)

        if (switchedAccount) {
            // Different Google account: clear previous account's Drive file IDs so all local slates upload fresh
            prev.copy(
                signedInEmail = email,
                displayName = displayName ?: prev.displayName,
                lastSyncedAccountEmail = email,
                cachedAccessToken = accessToken,
                cachedTokenExpiresAtMs = tokenExpiresAtMs,
                slateFolderId = null,
                tombstoneFileId = null,
                records = emptyMap(),
                uploadedImages = emptyMap(),
                pendingTrashFileIds = emptySet()
            )
        } else {
            prev.copy(
                signedInEmail = email,
                displayName = displayName ?: prev.displayName,
                lastSyncedAccountEmail = if (email.contains("@")) email else prev.lastSyncedAccountEmail,
                cachedAccessToken = accessToken,
                cachedTokenExpiresAtMs = tokenExpiresAtMs
            )
        }
    }

    suspend fun cacheToken(accessToken: String?, expiresAtMs: Long) {
        updateState {
            it.copy(
                cachedAccessToken = accessToken,
                cachedTokenExpiresAtMs = if (accessToken.isNullOrBlank()) 0L else expiresAtMs
            )
        }
    }

    suspend fun markSlateDirty(slateId: String) {
        updateState { state ->
            val existing = state.records[slateId] ?: SlateSyncRecord(slateId = slateId)
            state.copy(
                records = state.records + (slateId to existing.copy(dirtyOffline = true)),
                deletedSlates = state.deletedSlates - slateId
            )
        }
    }

    suspend fun recordLocalSlateDeletion(slateId: String, deletedAtMs: Long = System.currentTimeMillis()) {
        updateState { state ->
            val rec = state.records[slateId]
            val extraTrash = buildSet {
                addAll(state.pendingTrashFileIds)
                if (rec != null && !rec.isSharedExternal) {
                    rec.driveFileId?.let { add(it) }
                    rec.thumbDriveFileId?.let { add(it) }
                }
            }
            state.copy(
                records = state.records - slateId,
                deletedSlates = state.deletedSlates + (slateId to deletedAtMs),
                pendingTrashFileIds = extraTrash
            )
        }
    }

    private fun readFromDiskUnlocked(): PersistedSyncState {
        if (!metaFile.exists()) return PersistedSyncState()
        return try {
            val root = JSONObject(metaFile.readText(Charsets.UTF_8))
            // Support seamless migration from earlier `driveFileSpace` layout while ignoring `appDataSpace`
            val spaceObj = root.optJSONObject("space")
                ?: root.optJSONObject("driveFileSpace")
                ?: root

            val recordsObj = spaceObj.optJSONObject("records")
            val records = LinkedHashMap<String, SlateSyncRecord>()
            if (recordsObj != null) {
                val keys = recordsObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val r = recordsObj.optJSONObject(k) ?: continue
                    records[k] = SlateSyncRecord(
                        slateId = k,
                        driveFileId = r.optString("driveFileId", "").ifBlank { null },
                        thumbDriveFileId = r.optString("thumbDriveFileId", "").ifBlank { null },
                        lastSyncedLocalVersion = r.optLong("lastSyncedLocalVersion", 0L),
                        lastSyncedRemoteModifiedMs = r.optLong("lastSyncedRemoteModifiedMs", 0L),
                        dirtyOffline = r.optBoolean("dirtyOffline", false),
                        isSharedExternal = r.optBoolean("isSharedExternal", false)
                    )
                }
            }

            val imagesObj = spaceObj.optJSONObject("uploadedImages")
            val images = LinkedHashMap<String, String>()
            if (imagesObj != null) {
                val keys = imagesObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = imagesObj.optString(k, "")
                    if (v.isNotBlank()) images[k] = v
                }
            }

            val deletedObj = spaceObj.optJSONObject("deletedSlates")
            val deleted = LinkedHashMap<String, Long>()
            if (deletedObj != null) {
                val keys = deletedObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    deleted[k] = deletedObj.optLong(k, 0L)
                }
            }

            val trashArr = spaceObj.optJSONArray("pendingTrashFileIds")
            val trashSet = LinkedHashSet<String>()
            if (trashArr != null) {
                for (i in 0 until trashArr.length()) {
                    val id = trashArr.optString(i, "")
                    if (id.isNotBlank()) trashSet.add(id)
                }
            }

            val signedInEmail = root.optString("signedInEmail", "").ifBlank { null }
            PersistedSyncState(
                signedInEmail = signedInEmail,
                displayName = root.optString("displayName", "").ifBlank { null },
                lastSyncedAccountEmail = root.optString("lastSyncedAccountEmail", "")
                    .ifBlank { signedInEmail?.takeIf { it.contains("@") } },
                cachedAccessToken = root.optString("cachedAccessToken", "").ifBlank { null },
                cachedTokenExpiresAtMs = root.optLong("cachedTokenExpiresAtMs", 0L),
                lastSyncedAt = root.optLong("lastSyncedAt", 0L),
                slateFolderId = spaceObj.optString("slateFolderId", "").ifBlank { null },
                tombstoneFileId = spaceObj.optString("tombstoneFileId", "").ifBlank { null },
                records = records,
                uploadedImages = images,
                deletedSlates = deleted,
                pendingTrashFileIds = trashSet
            )
        } catch (_: Exception) {
            PersistedSyncState()
        }
    }

    private fun writeToDiskUnlocked(state: PersistedSyncState) {
        try {
            val recordsObj = JSONObject()
            for ((k, r) in state.records) {
                recordsObj.put(
                    k,
                    JSONObject().apply {
                        put("driveFileId", r.driveFileId ?: "")
                        put("thumbDriveFileId", r.thumbDriveFileId ?: "")
                        put("lastSyncedLocalVersion", r.lastSyncedLocalVersion)
                        put("lastSyncedRemoteModifiedMs", r.lastSyncedRemoteModifiedMs)
                        put("dirtyOffline", r.dirtyOffline)
                        put("isSharedExternal", r.isSharedExternal)
                    }
                )
            }
            val imagesObj = JSONObject()
            for ((k, v) in state.uploadedImages) {
                imagesObj.put(k, v)
            }
            val deletedObj = JSONObject()
            for ((k, v) in state.deletedSlates) {
                deletedObj.put(k, v)
            }

            val spaceJson = JSONObject().apply {
                put("slateFolderId", state.slateFolderId ?: "")
                put("tombstoneFileId", state.tombstoneFileId ?: "")
                put("records", recordsObj)
                put("uploadedImages", imagesObj)
                put("deletedSlates", deletedObj)
                put("pendingTrashFileIds", JSONArray(state.pendingTrashFileIds.toList()))
            }

            val root = JSONObject().apply {
                put("signedInEmail", state.signedInEmail ?: "")
                put("displayName", state.displayName ?: "")
                put("lastSyncedAccountEmail", state.lastSyncedAccountEmail ?: "")
                put("cachedAccessToken", state.cachedAccessToken ?: "")
                put("cachedTokenExpiresAtMs", state.cachedTokenExpiresAtMs)
                put("lastSyncedAt", state.lastSyncedAt)
                put("space", spaceJson)
            }

            val tmp = File(metaFile.parentFile, "drive_sync_meta.tmp")
            tmp.writeText(root.toString(), Charsets.UTF_8)
            if (!tmp.renameTo(metaFile)) {
                metaFile.writeText(root.toString(), Charsets.UTF_8)
                tmp.delete()
            }
        } catch (_: Exception) {
        }
    }
}
