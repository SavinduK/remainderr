package com.example.data.local

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class SignedInGmailAccount(
    val email: String,
    val isEnabled: Boolean = true,
)

class SecureConfigStore(context: Context) {
    private val prefs = context.getSharedPreferences("remainderr_secure_prefs", Context.MODE_PRIVATE)
    private val tombstoneStore = SyncTombstoneStore(context)
    private val json = Json { ignoreUnknownKeys = true }

    companion object {
        private const val KEY_ALIAS = "remainderr_sync_aes_key"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val PREF_DRIVE_EMAIL = "enc_drive_email"
        private const val PREF_DRIVE_FOLDER_ID = "enc_drive_folder_id"
        private const val PREF_LAST_SYNCED_AT = "drive_last_synced_at"
        private const val PREF_DRIVE_UPLOADED_HASHES = "drive_uploaded_hashes"
        private const val PREF_AUTO_CLEAR_NOTIFS_MONTHLY = "auto_clear_notifications_monthly"
        private const val PREF_LAST_NOTIFS_AUTO_CLEARED_AT = "last_notifications_auto_cleared_at"
        private const val PREF_LAST_SUMMARY_WINDOW_END = "last_academic_summary_window_end"
        private const val PREF_GEMINI_API_KEY = "enc_gemini_api_key"
        private const val PREF_GEMINI_MODEL_ID = "gemini_model_id"
        private const val PREF_LAST_DAILY_GEMINI_SUMMARY_DATE = "last_daily_gemini_summary_date"
        private const val PREF_GMAIL_EMAIL = "enc_gmail_email"
        private const val PREF_GMAIL_ACCOUNTS = "enc_gmail_accounts"
        private const val PREF_LAST_EMAIL_SYNC_AT = "gmail_last_synced_at"
        private const val PREF_SCANNED_EXAM_SUMMARY_IDS = "scanned_exam_summary_ids"
        private const val PREF_SCHEDULED_AI_RUN_TIMESTAMPS = "scheduled_ai_run_timestamps"
        private const val PREF_DAILY_MSG_SUMMARY_V2_MIGRATED = "daily_msg_summary_v2_migrated"
        private const val PREF_DAILY_MSG_SUMMARY_V3_MIGRATED = "daily_msg_summary_v3_migrated"
        private const val PREF_DISMISSED_MSG_SUMMARY_DAYS = "dismissed_msg_summary_days"
        private const val PREF_EMAIL_DAILY_V2_MIGRATED = "email_daily_v2_migrated"
        private const val PREF_LAST_AUTO_EMAIL_ATTEMPT_AT = "last_auto_email_attempt_at"
        private const val PREF_LAST_MORNING_DIGEST_DATE = "last_morning_digest_7am_date"
        private const val PREF_REQUESTED_POST_NOTIFICATIONS = "requested_post_notifications"
        private const val PREF_GITHUB_PAT = "enc_github_pat"
        private const val PREF_GITHUB_USERNAME = "enc_github_username"
        private const val PREF_LAST_GITHUB_SYNC_AT = "github_last_synced_at"
        private const val PREF_LAST_AUTO_GITHUB_ATTEMPT_AT = "last_auto_github_attempt_at"
        private const val PREF_WIDGET_OPTIONAL_TABS = "widget_optional_tabs"
        private const val PREF_CHAT_CATEGORIES = "gemini_chat_categories"
        private const val PREF_DRIVE_SYNC_ENABLED_ITEMS = "drive_sync_enabled_items"
        private const val PREF_USAGE_DEVICE_ID = "usage_sync_device_id"
        const val SYNC_KEY_NOTES = "NOTES"
        const val SYNC_KEY_TASKS = "TASKS"
        const val SYNC_KEY_TRANSACTIONS = "TRANSACTIONS"
        const val SYNC_KEY_PASSWORDS = "PASSWORDS"
        const val SYNC_KEY_EXAMS = "EXAMS"
        const val SYNC_KEY_ACADEMIC_SUMMARIES = "ACADEMIC_SUMMARIES"
        const val SYNC_KEY_EMAIL_SUMMARIES = "EMAIL_SUMMARIES"
        const val SYNC_KEY_GITHUB_SUMMARIES = "GITHUB_SUMMARIES"
        const val SYNC_KEY_GEMINI_CHAT = "GEMINI_CHAT"
        const val SYNC_KEY_APP_USAGE = "APP_USAGE"
        const val SYNC_KEY_DOCUMENTS = "DOCUMENTS"
        const val SYNC_KEY_DIARY = "DIARY"
        val ALL_DRIVE_SYNC_KEYS = listOf(
            SYNC_KEY_NOTES,
            SYNC_KEY_TASKS,
            SYNC_KEY_TRANSACTIONS,
            SYNC_KEY_PASSWORDS,
            SYNC_KEY_EXAMS,
            SYNC_KEY_ACADEMIC_SUMMARIES,
            SYNC_KEY_EMAIL_SUMMARIES,
            SYNC_KEY_GITHUB_SUMMARIES,
            SYNC_KEY_GEMINI_CHAT,
            SYNC_KEY_APP_USAGE,
            SYNC_KEY_DOCUMENTS,
            SYNC_KEY_DIARY,
        )
        const val DEFAULT_CHAT_CATEGORY = "General"
        val DEFAULT_CHAT_CATEGORIES = listOf(DEFAULT_CHAT_CATEGORY, "Study", "Coding", "Work", "Ideas")
        const val WIDGET_TAB_EMAIL = "EMAIL"
        const val WIDGET_TAB_GITHUB = "GITHUB"
        const val WIDGET_TAB_SCHEDULED = "SCHEDULED"
        val ALLOWED_WIDGET_OPTIONAL_TABS = listOf(WIDGET_TAB_EMAIL, WIDGET_TAB_GITHUB, WIDGET_TAB_SCHEDULED)
        val DEFAULT_WIDGET_OPTIONAL_TABS = listOf(WIDGET_TAB_EMAIL, WIDGET_TAB_GITHUB)
        const val DEFAULT_GEMINI_MODEL_ID = "gemini-2.5-flash-lite"
        const val MAX_SCHEDULED_AI_REQUESTS = 5
        const val MAX_SCHEDULED_AI_RUNS_PER_WEEK = 8
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        keyStore.getKey(KEY_ALIAS, null)?.let { return it as SecretKey }

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun encrypt(plainText: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(encrypted, Base64.NO_WRAP)
    }

    private fun decrypt(payload: String): String {
        val parts = payload.split(":")
        if (parts.size != 2) return ""
        val iv = Base64.decode(parts[0], Base64.NO_WRAP)
        val encrypted = Base64.decode(parts[1], Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(encrypted), Charsets.UTF_8)
    }

    fun getDriveEmail(): String {
        val stored = prefs.getString(PREF_DRIVE_EMAIL, null) ?: return ""
        return runCatching { decrypt(stored) }.getOrDefault("")
    }

    fun setDriveEmail(email: String) {
        if (email.isBlank()) {
            prefs.edit().remove(PREF_DRIVE_EMAIL).apply()
        } else {
            prefs.edit().putString(PREF_DRIVE_EMAIL, encrypt(email.trim())).apply()
        }
    }

    fun getDriveFolderId(): String {
        val stored = prefs.getString(PREF_DRIVE_FOLDER_ID, null) ?: return ""
        return runCatching { decrypt(stored) }.getOrDefault("")
    }

    fun setDriveFolderId(folderId: String) {
        if (folderId.isBlank()) {
            prefs.edit().remove(PREF_DRIVE_FOLDER_ID).apply()
        } else {
            prefs.edit().putString(PREF_DRIVE_FOLDER_ID, encrypt(folderId.trim())).apply()
        }
    }

    fun getLastSyncedAt(): Long = prefs.getLong(PREF_LAST_SYNCED_AT, 0L)

    fun setLastSyncedAt(epochMillis: Long) {
        if (epochMillis <= 0L) {
            prefs.edit().remove(PREF_LAST_SYNCED_AT).apply()
        } else {
            prefs.edit().putLong(PREF_LAST_SYNCED_AT, epochMillis).apply()
        }
    }

    fun getDriveUploadedHashes(): Map<String, String> {
        val raw = prefs.getString(PREF_DRIVE_UPLOADED_HASHES, null) ?: return emptyMap()
        return runCatching { json.decodeFromString<Map<String, String>>(raw) }.getOrDefault(emptyMap())
    }

    fun setDriveUploadedHashes(hashes: Map<String, String>) {
        prefs.edit().putString(PREF_DRIVE_UPLOADED_HASHES, json.encodeToString(hashes)).apply()
    }

    fun clearDriveSyncMetadata() {
        prefs.edit()
            .remove(PREF_DRIVE_EMAIL)
            .remove(PREF_DRIVE_FOLDER_ID)
            .remove(PREF_LAST_SYNCED_AT)
            .remove(PREF_DRIVE_UPLOADED_HASHES)
            .apply()
    }

    fun isAutoClearNotificationsMonthly(): Boolean =
        prefs.getBoolean(PREF_AUTO_CLEAR_NOTIFS_MONTHLY, false)

    fun setAutoClearNotificationsMonthly(enabled: Boolean) {
        prefs.edit().putBoolean(PREF_AUTO_CLEAR_NOTIFS_MONTHLY, enabled).apply()
    }

    fun getLastNotificationsAutoClearedAt(): Long =
        prefs.getLong(PREF_LAST_NOTIFS_AUTO_CLEARED_AT, 0L)

    fun setLastNotificationsAutoClearedAt(epochMillis: Long) {
        prefs.edit().putLong(PREF_LAST_NOTIFS_AUTO_CLEARED_AT, epochMillis).apply()
    }

    fun getLastSummaryWindowEnd(): Long =
        prefs.getLong(PREF_LAST_SUMMARY_WINDOW_END, 0L)

    fun setLastSummaryWindowEnd(epochMillis: Long) {
        prefs.edit().putLong(PREF_LAST_SUMMARY_WINDOW_END, epochMillis).apply()
    }

    fun getGeminiApiKey(): String {
        val stored = prefs.getString(PREF_GEMINI_API_KEY, null) ?: return ""
        return runCatching { decrypt(stored) }.getOrDefault("")
    }

    fun setGeminiApiKey(apiKey: String) {
        val clean = apiKey.trim()
        if (clean.isEmpty()) {
            prefs.edit().remove(PREF_GEMINI_API_KEY).apply()
        } else {
            prefs.edit().putString(PREF_GEMINI_API_KEY, encrypt(clean)).apply()
        }
    }

    fun getGeminiModelId(): String =
        prefs.getString(PREF_GEMINI_MODEL_ID, DEFAULT_GEMINI_MODEL_ID)
            ?.takeIf { it.isNotBlank() }
            ?: DEFAULT_GEMINI_MODEL_ID

    fun setGeminiModelId(modelId: String) {
        val clean = modelId.trim().ifBlank { DEFAULT_GEMINI_MODEL_ID }
        prefs.edit().putString(PREF_GEMINI_MODEL_ID, clean).apply()
    }

    fun getLastDailyGeminiSummaryDate(): String =
        prefs.getString(PREF_LAST_DAILY_GEMINI_SUMMARY_DATE, "") ?: ""

    fun setLastDailyGeminiSummaryDate(isoDate: String) {
        prefs.edit().putString(PREF_LAST_DAILY_GEMINI_SUMMARY_DATE, isoDate.trim()).apply()
    }

    fun getGmailAccounts(): List<SignedInGmailAccount> {
        val stored = prefs.getString(PREF_GMAIL_ACCOUNTS, null)
        if (!stored.isNullOrBlank()) {
            val decrypted = runCatching { decrypt(stored) }.getOrDefault("")
            if (decrypted.isNotBlank()) {
                val parsed = runCatching {
                    json.decodeFromString<List<SignedInGmailAccount>>(decrypted)
                }.getOrDefault(emptyList())
                val deduped = parsed
                    .mapNotNull { acct ->
                        val clean = acct.email.trim()
                        if (clean.isBlank()) null else acct.copy(email = clean)
                    }
                    .distinctBy { it.email.lowercase(Locale.US) }
                if (deduped.isNotEmpty()) return deduped
            }
        }
        val legacy = getGmailEmail().trim()
        if (legacy.isNotBlank()) {
            val migrated = listOf(SignedInGmailAccount(email = legacy, isEnabled = true))
            saveGmailAccounts(migrated)
            return migrated
        }
        return emptyList()
    }

    fun saveGmailAccounts(accounts: List<SignedInGmailAccount>) {
        val cleaned = accounts
            .mapNotNull { acct ->
                val clean = acct.email.trim()
                if (clean.isBlank()) null else acct.copy(email = clean)
            }
            .distinctBy { it.email.lowercase(Locale.US) }
        if (cleaned.isEmpty()) {
            prefs.edit()
                .remove(PREF_GMAIL_ACCOUNTS)
                .remove(PREF_GMAIL_EMAIL)
                .apply()
        } else {
            val encoded = json.encodeToString(cleaned)
            prefs.edit()
                .putString(PREF_GMAIL_ACCOUNTS, encrypt(encoded))
                .putString(PREF_GMAIL_EMAIL, encrypt(cleaned.first().email))
                .apply()
        }
    }

    fun upsertGmailAccount(email: String, isEnabled: Boolean = true): List<SignedInGmailAccount> {
        val clean = email.trim()
        if (clean.isBlank()) return getGmailAccounts()
        val current = getGmailAccounts().toMutableList()
        val existingIdx = current.indexOfFirst { it.email.equals(clean, ignoreCase = true) }
        if (existingIdx >= 0) {
            current[existingIdx] = current[existingIdx].copy(email = clean, isEnabled = isEnabled)
        } else {
            current.add(SignedInGmailAccount(email = clean, isEnabled = isEnabled))
        }
        saveGmailAccounts(current)
        return current
    }

    fun setGmailAccountEnabled(email: String, isEnabled: Boolean): List<SignedInGmailAccount> {
        val clean = email.trim()
        val updated = getGmailAccounts().map { acct ->
            if (acct.email.equals(clean, ignoreCase = true)) {
                acct.copy(isEnabled = isEnabled)
            } else {
                acct
            }
        }
        saveGmailAccounts(updated)
        return updated
    }

    fun removeGmailAccount(email: String): List<SignedInGmailAccount> {
        val clean = email.trim()
        val updated = getGmailAccounts().filterNot { it.email.equals(clean, ignoreCase = true) }
        saveGmailAccounts(updated)
        if (updated.isEmpty()) {
            prefs.edit().remove(PREF_LAST_EMAIL_SYNC_AT).apply()
        }
        return updated
    }

    fun getGmailEmail(): String {
        val stored = prefs.getString(PREF_GMAIL_EMAIL, null) ?: return ""
        return runCatching { decrypt(stored) }.getOrDefault("")
    }

    fun setGmailEmail(email: String) {
        if (email.isBlank()) {
            prefs.edit().remove(PREF_GMAIL_EMAIL).apply()
        } else {
            upsertGmailAccount(email, isEnabled = true)
        }
    }

    fun getLastEmailSyncAt(): Long = prefs.getLong(PREF_LAST_EMAIL_SYNC_AT, 0L)

    fun setLastEmailSyncAt(epochMillis: Long) {
        if (epochMillis <= 0L) {
            prefs.edit().remove(PREF_LAST_EMAIL_SYNC_AT).apply()
        } else {
            prefs.edit().putLong(PREF_LAST_EMAIL_SYNC_AT, epochMillis).apply()
        }
    }

    fun clearGmailAccount() {
        prefs.edit()
            .remove(PREF_GMAIL_ACCOUNTS)
            .remove(PREF_GMAIL_EMAIL)
            .remove(PREF_LAST_EMAIL_SYNC_AT)
            .apply()
    }

    fun getScannedExamSummaryIds(): Set<String> {
        val raw = prefs.getString(PREF_SCANNED_EXAM_SUMMARY_IDS, null) ?: return emptySet()
        return runCatching { json.decodeFromString<Set<String>>(raw) }.getOrDefault(emptySet())
    }

    fun markExamSummaryScanned(summaryId: String) {
        val current = getScannedExamSummaryIds().toMutableSet()
        if (current.add(summaryId)) {
            val trimmed = if (current.size > 200) current.toList().takeLast(200).toSet() else current
            prefs.edit().putString(PREF_SCANNED_EXAM_SUMMARY_IDS, json.encodeToString(trimmed)).apply()
        }
    }

    fun getScheduledAiRunTimestampsLast7Days(nowMillis: Long = System.currentTimeMillis()): List<Long> {
        val weekAgo = nowMillis - 7L * 24L * 60L * 60L * 1000L
        val raw = prefs.getString(PREF_SCHEDULED_AI_RUN_TIMESTAMPS, null) ?: return emptyList()
        val parsed = runCatching { json.decodeFromString<List<Long>>(raw) }.getOrDefault(emptyList())
        return parsed.filter { it in weekAgo..nowMillis }
    }

    fun recordScheduledAiRunTimestamp(nowMillis: Long = System.currentTimeMillis()) {
        val recent = getScheduledAiRunTimestampsLast7Days(nowMillis).toMutableList()
        recent.add(nowMillis)
        prefs.edit().putString(PREF_SCHEDULED_AI_RUN_TIMESTAMPS, json.encodeToString(recent)).apply()
    }

    fun isDailyMsgSummaryV2Migrated(): Boolean =
        prefs.getBoolean(PREF_DAILY_MSG_SUMMARY_V2_MIGRATED, false)

    fun setDailyMsgSummaryV2Migrated(migrated: Boolean) {
        prefs.edit().putBoolean(PREF_DAILY_MSG_SUMMARY_V2_MIGRATED, migrated).apply()
    }

    fun isDailyMsgSummaryV3Migrated(): Boolean =
        prefs.getBoolean(PREF_DAILY_MSG_SUMMARY_V3_MIGRATED, false)

    fun setDailyMsgSummaryV3Migrated(migrated: Boolean) {
        prefs.edit().putBoolean(PREF_DAILY_MSG_SUMMARY_V3_MIGRATED, migrated).apply()
    }

    fun getDismissedMsgSummaryDays(): Map<String, Long> {
        val raw = prefs.getString(PREF_DISMISSED_MSG_SUMMARY_DAYS, null) ?: return emptyMap()
        return runCatching { json.decodeFromString<Map<String, Long>>(raw) }.getOrDefault(emptyMap())
    }

    fun markMsgSummaryDayDismissed(isoDate: String, dismissedAt: Long = System.currentTimeMillis()) {
        val updated = getDismissedMsgSummaryDays().toMutableMap()
        updated[isoDate] = dismissedAt
        prefs.edit().putString(PREF_DISMISSED_MSG_SUMMARY_DAYS, json.encodeToString(updated)).apply()
    }

    fun clearDismissedMsgSummaryDays() {
        prefs.edit().remove(PREF_DISMISSED_MSG_SUMMARY_DAYS).apply()
    }

    fun isEmailDailyV2Migrated(): Boolean =
        prefs.getBoolean(PREF_EMAIL_DAILY_V2_MIGRATED, false)

    fun setEmailDailyV2Migrated(migrated: Boolean) {
        prefs.edit().putBoolean(PREF_EMAIL_DAILY_V2_MIGRATED, migrated).apply()
    }

    fun getLastAutoEmailAttemptAt(): Long =
        prefs.getLong(PREF_LAST_AUTO_EMAIL_ATTEMPT_AT, 0L)

    fun setLastAutoEmailAttemptAt(epochMillis: Long) {
        prefs.edit().putLong(PREF_LAST_AUTO_EMAIL_ATTEMPT_AT, epochMillis).apply()
    }

    fun getLastMorningDigestDate(): String =
        prefs.getString(PREF_LAST_MORNING_DIGEST_DATE, "") ?: ""

    fun setLastMorningDigestDate(isoDate: String) {
        prefs.edit().putString(PREF_LAST_MORNING_DIGEST_DATE, isoDate.trim()).apply()
    }

    fun hasRequestedPostNotifications(): Boolean =
        prefs.getBoolean(PREF_REQUESTED_POST_NOTIFICATIONS, false)

    fun setRequestedPostNotifications(requested: Boolean) {
        prefs.edit().putBoolean(PREF_REQUESTED_POST_NOTIFICATIONS, requested).apply()
    }

    fun getGitHubToken(): String {
        val stored = prefs.getString(PREF_GITHUB_PAT, null) ?: return ""
        return runCatching { decrypt(stored) }.getOrDefault("")
    }

    fun setGitHubToken(token: String) {
        val clean = token.trim()
        if (clean.isEmpty()) {
            prefs.edit().remove(PREF_GITHUB_PAT).apply()
        } else {
            prefs.edit().putString(PREF_GITHUB_PAT, encrypt(clean)).apply()
        }
    }

    fun getGitHubUsername(): String {
        val stored = prefs.getString(PREF_GITHUB_USERNAME, null) ?: return ""
        return runCatching { decrypt(stored) }.getOrDefault("")
    }

    fun setGitHubUsername(username: String) {
        val clean = username.trim()
        if (clean.isEmpty()) {
            prefs.edit().remove(PREF_GITHUB_USERNAME).apply()
        } else {
            prefs.edit().putString(PREF_GITHUB_USERNAME, encrypt(clean)).apply()
        }
    }

    fun getLastGitHubSyncAt(): Long = prefs.getLong(PREF_LAST_GITHUB_SYNC_AT, 0L)

    fun setLastGitHubSyncAt(epochMillis: Long) {
        if (epochMillis <= 0L) {
            prefs.edit().remove(PREF_LAST_GITHUB_SYNC_AT).apply()
        } else {
            prefs.edit().putLong(PREF_LAST_GITHUB_SYNC_AT, epochMillis).apply()
        }
    }

    fun getLastAutoGitHubAttemptAt(): Long = prefs.getLong(PREF_LAST_AUTO_GITHUB_ATTEMPT_AT, 0L)

    fun setLastAutoGitHubAttemptAt(epochMillis: Long) {
        prefs.edit().putLong(PREF_LAST_AUTO_GITHUB_ATTEMPT_AT, epochMillis).apply()
    }

    fun clearGitHubConfig() {
        prefs.edit()
            .remove(PREF_GITHUB_PAT)
            .remove(PREF_GITHUB_USERNAME)
            .remove(PREF_LAST_GITHUB_SYNC_AT)
            .remove(PREF_LAST_AUTO_GITHUB_ATTEMPT_AT)
            .apply()
    }

    fun getWidgetOptionalTabs(): List<String> {
        val raw = prefs.getString(PREF_WIDGET_OPTIONAL_TABS, null)
            ?: return DEFAULT_WIDGET_OPTIONAL_TABS
        val parsed = runCatching { json.decodeFromString<List<String>>(raw) }
            .getOrDefault(DEFAULT_WIDGET_OPTIONAL_TABS)
        val cleaned = parsed
            .map { it.trim().uppercase(Locale.US) }
            .filter { it in ALLOWED_WIDGET_OPTIONAL_TABS }
            .distinct()
            .take(2)
        return cleaned.ifEmpty { DEFAULT_WIDGET_OPTIONAL_TABS }
    }

    fun setWidgetOptionalTabs(tabs: List<String>) {
        val cleaned = tabs
            .map { it.trim().uppercase(Locale.US) }
            .filter { it in ALLOWED_WIDGET_OPTIONAL_TABS }
            .distinct()
            .take(2)
        prefs.edit().putString(PREF_WIDGET_OPTIONAL_TABS, json.encodeToString(cleaned)).apply()
    }

    fun getChatCategories(): List<String> {
        val raw = prefs.getString(PREF_CHAT_CATEGORIES, null)
            ?: return DEFAULT_CHAT_CATEGORIES
        val parsed = runCatching { json.decodeFromString<List<String>>(raw) }
            .getOrDefault(DEFAULT_CHAT_CATEGORIES)
        val cleaned = buildList {
            add(DEFAULT_CHAT_CATEGORY)
            parsed.map { it.trim() }
                .filter { it.isNotBlank() && !it.equals(DEFAULT_CHAT_CATEGORY, ignoreCase = true) }
                .forEach { cat ->
                    if (none { it.equals(cat, ignoreCase = true) }) add(cat)
                }
        }
        return cleaned
    }

    fun saveChatCategories(categories: List<String>): List<String> {
        val cleaned = buildList {
            add(DEFAULT_CHAT_CATEGORY)
            categories.map { it.trim().take(32) }
                .filter { it.isNotBlank() && !it.equals(DEFAULT_CHAT_CATEGORY, ignoreCase = true) }
                .forEach { cat ->
                    if (none { it.equals(cat, ignoreCase = true) }) add(cat)
                }
        }
        prefs.edit().putString(PREF_CHAT_CATEGORIES, json.encodeToString(cleaned)).apply()
        return cleaned
    }

    fun addChatCategory(name: String): List<String> {
        val clean = name.trim().take(32)
        if (clean.isBlank()) return getChatCategories()
        tombstoneStore.recordRevival(
            SyncTombstoneStore.BUCKET_GEMINI_CHAT_CATEGORIES,
            SyncTombstoneStore.normalizeCategoryKey(clean),
        )
        val current = getChatCategories()
        if (current.any { it.equals(clean, ignoreCase = true) }) return current
        return saveChatCategories(current + clean)
    }

    fun removeChatCategory(name: String): List<String> {
        val clean = name.trim()
        if (clean.isBlank() || clean.equals(DEFAULT_CHAT_CATEGORY, ignoreCase = true)) {
            return getChatCategories()
        }
        tombstoneStore.recordDeletion(
            SyncTombstoneStore.BUCKET_GEMINI_CHAT_CATEGORIES,
            SyncTombstoneStore.normalizeCategoryKey(clean),
        )
        val updated = getChatCategories().filterNot { it.equals(clean, ignoreCase = true) }
        return saveChatCategories(updated)
    }

    fun getEnabledDriveSyncItems(): Set<String> {
        val raw = prefs.getString(PREF_DRIVE_SYNC_ENABLED_ITEMS, null)
            ?: return ALL_DRIVE_SYNC_KEYS.toSet()
        val parsed = runCatching { json.decodeFromString<List<String>>(raw) }
            .getOrDefault(ALL_DRIVE_SYNC_KEYS)
        return parsed.map { it.trim().uppercase(Locale.US) }
            .filter { it in ALL_DRIVE_SYNC_KEYS }
            .toSet()
    }

    fun setEnabledDriveSyncItems(items: Set<String>): Set<String> {
        val cleaned = items.map { it.trim().uppercase(Locale.US) }
            .filter { it in ALL_DRIVE_SYNC_KEYS }
            .toSet()
        prefs.edit().putString(PREF_DRIVE_SYNC_ENABLED_ITEMS, json.encodeToString(cleaned.toList())).apply()
        return cleaned
    }

    fun getOrCreateDeviceId(): String {
        val existing = prefs.getString(PREF_USAGE_DEVICE_ID, null)?.trim().orEmpty()
        if (existing.isNotEmpty()) return existing
        val generated = java.util.UUID.randomUUID().toString().replace("-", "").take(10)
        prefs.edit().putString(PREF_USAGE_DEVICE_ID, generated).apply()
        return generated
    }

    fun getDeviceName(): String {
        val model = android.os.Build.MODEL?.trim().orEmpty()
        val manufacturer = android.os.Build.MANUFACTURER?.trim().orEmpty()
        val raw = when {
            model.isNotEmpty() && manufacturer.isNotEmpty() &&
                !model.startsWith(manufacturer, ignoreCase = true) -> "$manufacturer $model"
            model.isNotEmpty() -> model
            manufacturer.isNotEmpty() -> manufacturer
            else -> "This Device"
        }
        return raw.replaceFirstChar {
            if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString()
        }.take(28)
    }
}
