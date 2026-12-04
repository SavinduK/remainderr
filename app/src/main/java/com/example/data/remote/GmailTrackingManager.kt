package com.example.data.remote

import android.accounts.Account
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.util.Base64
import androidx.core.text.HtmlCompat
import com.example.data.local.EmailBatchSummaryEntity
import com.example.data.local.SecureConfigStore
import com.example.data.local.SignedInGmailAccount
import com.example.data.local.TrackedEmailMessageEntity
import com.example.data.local.TrackedEmailRuleEntity
import com.example.data.repository.RemainderrRepository
import com.example.notifications.GeminiNotificationSummarizer
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class EmailFetchResult(
    val connectedEmail: String,
    val newlyStoredCount: Int,
    val totalStoredCount: Int,
    val syncedAt: Long,
)

data class EmailBatchSummarizeResult(
    val batchesGenerated: Int,
    val totalEmailsProcessed: Int,
    val skippedAlreadySummarized: Int = 0,
    val modelId: String,
)

class GmailTrackingManager(
    private val context: Context,
    private val repository: RemainderrRepository,
    private val secureConfigStore: SecureConfigStore,
) {
    companion object {
        val REQUIRED_SCOPES: List<Scope> = listOf(
            Scope("https://www.googleapis.com/auth/gmail.readonly"),
            Scope("https://www.googleapis.com/auth/userinfo.email"),
        )

        private val EMAIL_REGEX = Regex("^[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}$")
        private const val MAX_RESULTS_PER_RULE = 40

        fun isValidEmail(raw: String): Boolean = EMAIL_REGEX.matches(raw.trim())
    }

    private val json = Json {
        ignoreUnknownKeys = true
    }

    suspend fun requestAuthorization(
        activity: Activity,
        accountEmail: String? = null,
    ): AuthorizationResult =
        suspendCancellableCoroutine { cont ->
            val builder = AuthorizationRequest.builder()
                .setRequestedScopes(REQUIRED_SCOPES)
            val cleanAccount = accountEmail?.trim().orEmpty()
            if (cleanAccount.isNotBlank() && isValidEmail(cleanAccount)) {
                builder.setAccount(Account(cleanAccount, "com.google"))
            }
            val request = builder.build()
            Identity.getAuthorizationClient(activity)
                .authorize(request)
                .addOnSuccessListener { result ->
                    if (cont.isActive) cont.resume(result)
                }
                .addOnFailureListener { error ->
                    if (cont.isActive) cont.resumeWithException(error)
                }
        }

    fun getAuthorizationResultFromIntent(activity: Activity, data: Intent?): AuthorizationResult {
        return Identity.getAuthorizationClient(activity).getAuthorizationResultFromIntent(data)
    }

    suspend fun refreshAccountInfo(
        accessToken: String,
        expectedEmail: String? = null,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val fetched = fetchUserEmail(accessToken).trim()
            val resolved = fetched.ifBlank { expectedEmail?.trim().orEmpty() }
            if (resolved.isNotBlank() && isValidEmail(resolved)) {
                secureConfigStore.upsertGmailAccount(resolved, isEnabled = true)
            }
            resolved
        }
    }

    suspend fun fetchEmailsForAccount(
        accessToken: String,
        expectedEmail: String? = null,
    ): Result<EmailFetchResult> =
        withContext(Dispatchers.IO) {
            try {
                val fetchedEmail = fetchUserEmail(accessToken).trim()
                val accountEmail = fetchedEmail.ifBlank { expectedEmail?.trim().orEmpty() }
                if (!isValidEmail(accountEmail)) {
                    return@withContext Result.failure(
                        IllegalStateException("Could not determine signed-in Gmail address."),
                    )
                }
                val accountLower = accountEmail.lowercase(Locale.US)
                secureConfigStore.upsertGmailAccount(accountEmail, isEnabled = true)

                val enabledRules = repository.getTrackedEmailRulesOnce()
                    .filter { it.isEnabled && isValidEmail(it.emailAddress) }

                val existingIds = repository.getTrackedEmailsOnce().mapTo(HashSet()) { it.id }
                val fetchedMessages = LinkedHashMap<String, TrackedEmailMessageEntity>()
                val now = System.currentTimeMillis()

                // Pair of (gmail search query, ruleEmail label stored on TrackedEmailMessageEntity)
                val queryTargets: List<Pair<String, String>> = if (enabledRules.isNotEmpty()) {
                    enabledRules.map { rule ->
                        val normalizedRule = rule.emailAddress.trim().lowercase(Locale.US)
                        "(from:$normalizedRule OR to:$normalizedRule)" to normalizedRule
                    }
                } else {
                    listOf("in:inbox" to accountLower)
                }

                for ((query, ruleTag) in queryTargets) {
                    val listUrl = URL(
                        "https://gmail.googleapis.com/gmail/v1/users/me/messages" +
                            "?q=${URLEncoder.encode(query, "UTF-8")}&maxResults=$MAX_RESULTS_PER_RULE",
                    )
                    val listResp = executeGet(listUrl, accessToken)
                    val messageIds = parseMessageIds(listResp)

                    for (msgId in messageIds) {
                        val compositeId = "${accountLower}_$msgId"
                        if (compositeId in existingIds ||
                            msgId in existingIds ||
                            fetchedMessages.containsKey(compositeId)
                        ) {
                            continue
                        }
                        val detailUrl = URL(
                            "https://gmail.googleapis.com/gmail/v1/users/me/messages/$msgId?format=full",
                        )
                        val detailResp = executeGet(detailUrl, accessToken)
                        val parsed = parseGmailMessage(
                            rawJson = detailResp,
                            compositeId = compositeId,
                            ruleEmail = ruleTag,
                            accountEmail = accountLower,
                            fetchedAt = now,
                        )
                        if (parsed != null) {
                            fetchedMessages[compositeId] = parsed
                        }
                    }
                }

                val newList = fetchedMessages.values.toList()
                if (newList.isNotEmpty()) {
                    repository.saveTrackedEmails(newList)
                }
                secureConfigStore.setLastEmailSyncAt(now)
                val totalStored = repository.getTrackedEmailsOnce().size

                Result.success(
                    EmailFetchResult(
                        connectedEmail = accountEmail,
                        newlyStoredCount = newList.size,
                        totalStoredCount = totalStored,
                        syncedAt = now,
                    ),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun summarizeIn14DayBatches(
        zone: ZoneId = ZoneId.systemDefault(),
    ): Result<EmailBatchSummarizeResult> = withContext(Dispatchers.IO) {
        try {
            val apiKey = secureConfigStore.getGeminiApiKey().trim()
            if (apiKey.isEmpty()) {
                return@withContext Result.failure(
                    IllegalStateException("Save a Gemini API key in Settings first."),
                )
            }
            val modelId = secureConfigStore.getGeminiModelId()

            val enabledSignedInEmails = secureConfigStore.getGmailAccounts()
                .filter { it.isEnabled && isValidEmail(it.email) }
                .map { it.email.trim().lowercase(Locale.US) }
                .toSet()

            val enabledRuleEmails = repository.getTrackedEmailRulesOnce()
                .filter { it.isEnabled && isValidEmail(it.emailAddress) }
                .map { it.emailAddress.trim().lowercase(Locale.US) }
                .toSet()

            val enabledEmails = if (enabledRuleEmails.isNotEmpty()) {
                enabledRuleEmails
            } else {
                enabledSignedInEmails
            }

            if (enabledEmails.isEmpty()) {
                return@withContext Result.failure(
                    IllegalStateException("Sign in with and enable at least one Gmail account first."),
                )
            }

            if (!secureConfigStore.isEmailDailyV2Migrated()) {
                repository.clearAllEmailBatchSummaries()
                secureConfigStore.setEmailDailyV2Migrated(true)
            }

            val allStored = repository.getTrackedEmailsOnce()
            val matchingEmails = allStored.filter { mail ->
                val ruleMatch = mail.ruleEmail.lowercase(Locale.US) in enabledEmails
                val senderLower = mail.sender.lowercase(Locale.US)
                val recipientLower = mail.recipient.lowercase(Locale.US)
                val accountPrefixMatch = enabledSignedInEmails.any { acct ->
                    mail.id.startsWith("${acct}_")
                }
                val senderOrRecipientMatch = enabledEmails.any { tracked ->
                    senderLower.contains(tracked) || recipientLower.contains(tracked)
                }
                if (enabledRuleEmails.isNotEmpty()) {
                    ruleMatch || senderOrRecipientMatch
                } else {
                    ruleMatch || accountPrefixMatch || senderOrRecipientMatch
                }
            }.sortedByDescending { it.receivedAt }

            if (matchingEmails.isEmpty()) {
                return@withContext Result.failure(
                    IllegalStateException("No matching emails stored yet. Fetch mails first."),
                )
            }

            val today = java.time.LocalDate.now(zone)
            val existingById = repository.getEmailBatchSummariesOnce().associateBy { it.id }
            val groupedByDate = matchingEmails.groupBy { mail ->
                Instant.ofEpochMilli(mail.receivedAt).atZone(zone).toLocalDate()
            }

            val dailyDates = groupedByDate.keys
                .filter { date -> !date.isBefore(today) || existingById.containsKey("email_day_$date") }
                .sortedDescending()

            val oldEmails = groupedByDate.entries
                .filter { (date, _) -> date.isBefore(today) && !existingById.containsKey("email_day_$date") }
                .flatMap { it.value }
                .sortedByDescending { it.receivedAt }

            val dateFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.US)
            var summariesUpdated = 0
            var processedEmails = 0

            // 1. Summarize/update each active day (midnight to next midnight), updating same-day entry in place
            for (date in dailyDates) {
                val dayEmails = groupedByDate[date].orEmpty().sortedByDescending { it.receivedAt }
                val summaryId = "email_day_$date"
                val existing = existingById[summaryId]
                val needsUpdate = dayEmails.any { !it.isSummarized } ||
                    (existing != null && dayEmails.size != existing.emailCount) ||
                    existing == null
                if (!needsUpdate) continue

                val dayLabel = date.format(dateFormatter)
                val runStartedAt = System.currentTimeMillis()
                val summaryResult = GeminiNotificationSummarizer.summarizeDailyEmails(
                    apiKey = apiKey,
                    modelId = modelId,
                    dateLabel = dayLabel,
                    emails = dayEmails,
                    zone = zone,
                )
                val summaryText = summaryResult.getOrElse { err ->
                    return@withContext Result.failure(err)
                }

                val dayStartMillis = date.atStartOfDay(zone).toInstant().toEpochMilli()
                val dayEndMillis = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1L
                val trackedLabel = buildTrackedEmailsLabel(dayEmails, enabledEmails)

                val entity = EmailBatchSummaryEntity(
                    id = summaryId,
                    batchStartMillis = dayStartMillis,
                    batchEndMillis = dayEndMillis,
                    trackedEmailsLabel = trackedLabel,
                    emailCount = dayEmails.size,
                    summaryText = summaryText,
                    modelId = modelId,
                    createdAt = runStartedAt,
                )
                repository.saveEmailBatchSummary(entity)
                repository.markTrackedEmailsSummarized(dayEmails.map { it.id })
                summariesUpdated++
                processedEmails += dayEmails.size
            }

            // 2. Summarize all older emails into ONE archive summary card
            if (oldEmails.isNotEmpty()) {
                val archiveId = "email_old_archive"
                val existingArchive = existingById[archiveId]
                val archiveNeedsUpdate = oldEmails.any { !it.isSummarized } ||
                    (existingArchive != null && oldEmails.size != existingArchive.emailCount)
                if (archiveNeedsUpdate) {
                    val runStartedAt = System.currentTimeMillis()
                    val archiveResult = GeminiNotificationSummarizer.summarizeOldEmailsArchive(
                        apiKey = apiKey,
                        modelId = modelId,
                        emails = oldEmails,
                        zone = zone,
                    )
                    val archiveText = archiveResult.getOrElse { err ->
                        return@withContext Result.failure(err)
                    }

                    val earliestMillis = oldEmails.minOf { it.receivedAt }
                    val latestMillis = oldEmails.maxOf { it.receivedAt }
                    val trackedLabel = buildTrackedEmailsLabel(oldEmails, enabledEmails)

                    val archiveEntity = EmailBatchSummaryEntity(
                        id = archiveId,
                        batchStartMillis = earliestMillis,
                        batchEndMillis = latestMillis,
                        trackedEmailsLabel = trackedLabel,
                        emailCount = oldEmails.size,
                        summaryText = archiveText,
                        modelId = modelId,
                        createdAt = runStartedAt,
                    )
                    repository.saveEmailBatchSummary(archiveEntity)
                    repository.markTrackedEmailsSummarized(oldEmails.map { it.id })
                    summariesUpdated++
                    processedEmails += oldEmails.size
                }
            }

            if (summariesUpdated == 0) {
                return@withContext Result.failure(
                    IllegalStateException("All ${matchingEmails.size} matching email(s) are already summarized."),
                )
            }

            Result.success(
                EmailBatchSummarizeResult(
                    batchesGenerated = summariesUpdated,
                    totalEmailsProcessed = processedEmails,
                    skippedAlreadySummarized = (matchingEmails.size - processedEmails).coerceAtLeast(0),
                    modelId = modelId,
                ),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun buildTrackedEmailsLabel(
        emails: List<TrackedEmailMessageEntity>,
        fallbackEnabled: Set<String>,
    ): String {
        val batchRuleEmails = emails.map { it.ruleEmail.trim() }
            .filter { it.isNotBlank() }
            .distinct()
        return when {
            batchRuleEmails.isEmpty() -> fallbackEnabled.take(3).joinToString(", ")
            batchRuleEmails.size <= 3 -> batchRuleEmails.joinToString(", ")
            else -> "${batchRuleEmails.take(3).joinToString(", ")} +${batchRuleEmails.size - 3} more"
        }
    }

    fun disconnectAccount(email: String): List<SignedInGmailAccount> {
        return secureConfigStore.removeGmailAccount(email)
    }

    fun disconnectAll() {
        secureConfigStore.clearGmailAccount()
    }

    private fun fetchUserEmail(accessToken: String): String {
        val url = URL("https://www.googleapis.com/oauth2/v2/userinfo")
        val body = executeGet(url, accessToken)
        return runCatching {
            json.parseToJsonElement(body).jsonObject["email"]?.jsonPrimitive?.contentOrNull.orEmpty()
        }.getOrDefault("")
    }

    private fun parseMessageIds(rawJson: String): List<String> {
        return runCatching {
            val arr = json.parseToJsonElement(rawJson).jsonObject["messages"]?.jsonArray
                ?: return emptyList()
            arr.mapNotNull { elem ->
                elem.jsonObject["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            }
        }.getOrDefault(emptyList())
    }

    private fun parseGmailMessage(
        rawJson: String,
        compositeId: String,
        ruleEmail: String,
        accountEmail: String,
        fetchedAt: Long,
    ): TrackedEmailMessageEntity? {
        return runCatching {
            val root = json.parseToJsonElement(rawJson).jsonObject
            root["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
            val receivedAt = root["internalDate"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: fetchedAt
            val rawSnippet = root["snippet"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val snippet = decodeHtmlToPlainText(rawSnippet).take(400)

            val payload = root["payload"]?.jsonObject
            val headers = parseHeaders(payload)
            val sender = headers["from"].orEmpty().ifBlank { ruleEmail }
            val recipient = headers["to"].orEmpty().ifBlank { accountEmail }
            val subject = headers["subject"].orEmpty().ifBlank { "(No Subject)" }

            val bodyPlain = payload?.let { extractPlainTextFromPayload(it) }.orEmpty().trim()
            val cleanBody = if (bodyPlain.isNotBlank()) bodyPlain.take(4000) else snippet

            TrackedEmailMessageEntity(
                id = compositeId,
                ruleEmail = ruleEmail,
                sender = sender,
                recipient = recipient,
                subject = subject,
                snippet = snippet,
                bodyText = cleanBody,
                receivedAt = receivedAt,
                fetchedAt = fetchedAt,
            )
        }.getOrNull()
    }

    private fun parseHeaders(payload: JsonObject?): Map<String, String> {
        if (payload == null) return emptyMap()
        val headersArray = payload["headers"]?.jsonArray ?: return emptyMap()
        val map = HashMap<String, String>()
        for (item in headersArray) {
            val obj = item.jsonObject
            val name = obj["name"]?.jsonPrimitive?.contentOrNull?.lowercase(Locale.US) ?: continue
            val value = obj["value"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (name.isNotBlank() && value.isNotBlank()) {
                map[name] = value
            }
        }
        return map
    }

    private fun extractPlainTextFromPayload(payload: JsonObject): String {
        val plainParts = mutableListOf<String>()
        val htmlParts = mutableListOf<String>()

        fun walk(part: JsonObject) {
            val mime = part["mimeType"]?.jsonPrimitive?.contentOrNull.orEmpty().lowercase(Locale.US)
            val bodyObj = part["body"]?.jsonObject
            val encodedData = bodyObj?.get("data")?.jsonPrimitive?.contentOrNull
            if (!encodedData.isNullOrBlank()) {
                val decoded = decodeBase64Url(encodedData)
                if (decoded.isNotBlank()) {
                    when {
                        mime.startsWith("text/plain") -> plainParts.add(decoded)
                        mime.startsWith("text/html") -> htmlParts.add(decoded)
                    }
                }
            }
            val subParts = part["parts"]?.jsonArray
            if (subParts != null) {
                for (child in subParts) {
                    runCatching { walk(child.jsonObject) }
                }
            }
        }

        walk(payload)
        if (plainParts.isNotEmpty()) {
            return plainParts.joinToString("\n")
                .replace(Regex("\r\n?"), "\n")
                .replace(Regex("\n{3,}"), "\n\n")
                .trim()
        }
        if (htmlParts.isNotEmpty()) {
            return decodeHtmlToPlainText(htmlParts.joinToString("\n"))
        }
        return ""
    }

    private fun decodeBase64Url(encoded: String): String {
        return runCatching {
            val bytes = Base64.decode(encoded, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
            String(bytes, Charsets.UTF_8)
        }.getOrDefault("")
    }

    private fun decodeHtmlToPlainText(htmlOrText: String): String {
        if (htmlOrText.isBlank()) return ""
        val sanitized = htmlOrText
            .replace(Regex("(?is)<style.*?>.*?</style>"), " ")
            .replace(Regex("(?is)<script.*?>.*?</script>"), " ")
        return runCatching {
            HtmlCompat.fromHtml(sanitized, HtmlCompat.FROM_HTML_MODE_LEGACY)
                .toString()
                .replace('\u00A0', ' ')
                .replace(Regex("[ \t]+"), " ")
                .replace(Regex("\n{3,}"), "\n\n")
                .trim()
        }.getOrElse {
            sanitized.replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ").trim()
        }
    }

    private fun executeGet(url: URL, accessToken: String): String {
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 20_000
            readTimeout = 30_000
            setRequestProperty("Authorization", "Bearer $accessToken")
        }
        val code = conn.responseCode
        val resp = (if (code in 200..299) conn.inputStream else conn.errorStream)
            ?.bufferedReader()?.use { it.readText() }.orEmpty()
        conn.disconnect()
        if (code !in 200..299) {
            throw IllegalStateException("Gmail API error ($code): ${extractGoogleError(resp)}")
        }
        return resp
    }

    private fun extractGoogleError(raw: String): String {
        return runCatching {
            json.parseToJsonElement(raw).jsonObject["error"]?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull
        }.getOrNull() ?: raw.ifBlank { "Unknown Gmail API error" }
    }
}
