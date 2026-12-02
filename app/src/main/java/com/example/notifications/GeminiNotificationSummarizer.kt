package com.example.notifications

import com.example.data.local.AcademicUpdateEntity
import com.example.data.local.TrackedEmailMessageEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class GeminiModelOption(
    val id: String,
    val displayName: String,
    val description: String,
)

object GeminiNotificationSummarizer {

    val defaultMiniModels25: List<GeminiModelOption> = listOf(
        GeminiModelOption(
            id = "gemini-3.5-flash-lite",
            displayName = "Gemini 3.5 Flash-Lite",
            description = "Fastest 3.5 model for daily & email batch summaries",
        ),
        GeminiModelOption(
            id = "gemini-3.5-flash",
            displayName = "Gemini 3.5 Flash",
            description = "Balanced 3.5 model with deeper reasoning",
        ),
        GeminiModelOption(
            id = "gemini-2.5-flash-lite",
            displayName = "Gemini 2.5 Flash-Lite",
            description = "Fastest mini 2.5 model for daily notification summaries",
        ),
        GeminiModelOption(
            id = "gemini-2.5-flash",
            displayName = "Gemini 2.5 Flash",
            description = "Balanced fast 2.5 model with deeper reasoning",
        ),
    )

    suspend fun fetchAvailableMiniModels25(apiKey: String): Result<List<GeminiModelOption>> {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enter a Gemini API key first."))
        }
        return withContext(Dispatchers.IO) {
            try {
                withTimeout(25_000L) {
                    val url = URL("https://generativelanguage.googleapis.com/v1beta/models")
                    val conn = (url.openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 15_000
                        readTimeout = 20_000
                        setRequestProperty("x-goog-api-key", cleanKey)
                    }
                    val code = conn.responseCode
                    val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                    val raw = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                    conn.disconnect()

                    if (code !in 200..299) {
                        val errMsg = parseApiError(raw) ?: "HTTP $code from Gemini API"
                        return@withTimeout Result.failure(IllegalStateException(errMsg))
                    }

                    val json = JSONObject(raw)
                    val modelsArray = json.optJSONArray("models") ?: JSONArray()
                    val discovered = mutableListOf<GeminiModelOption>()
                    for (i in 0 until modelsArray.length()) {
                        val obj = modelsArray.optJSONObject(i) ?: continue
                        val fullName = obj.optString("name") // e.g. "models/gemini-3.5-flash-lite"
                        val id = fullName.removePrefix("models/").trim()
                        val isSupportedGeneration = id.contains("3.5") || id.contains("3.6") || id.contains("2.5")
                        if (!isSupportedGeneration) continue
                        val isMiniTier = id.contains("flash", ignoreCase = true) ||
                            id.contains("lite", ignoreCase = true) ||
                            id.contains("mini", ignoreCase = true)
                        if (!isMiniTier) continue

                        val methods = obj.optJSONArray("supportedGenerationMethods")
                        val supportsGenerate = (0 until (methods?.length() ?: 0)).any { idx ->
                            methods?.optString(idx) == "generateContent"
                        }
                        if (!supportsGenerate) continue

                        val displayName = obj.optString("displayName").ifBlank { id }
                        val desc = obj.optString("description")
                            .ifBlank { "Gemini flash/lite model" }
                            .take(90)
                        discovered.add(GeminiModelOption(id = id, displayName = displayName, description = desc))
                    }

                    val merged = LinkedHashMap<String, GeminiModelOption>()
                    defaultMiniModels25.forEach { merged[it.id] = it }
                    discovered.forEach { option ->
                        if (!merged.containsKey(option.id)) {
                            merged[option.id] = option
                        }
                    }
                    Result.success(merged.values.toList())
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    suspend fun summarizeDailyNotifications(
        apiKey: String,
        modelId: String,
        periodLabel: String,
        updates: List<AcademicUpdateEntity>,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Result<String> {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return Result.failure(IllegalStateException("Gemini API key is not configured in Settings."))
        }
        if (updates.isEmpty()) {
            return Result.failure(IllegalStateException("No tracked group notifications to summarize."))
        }

        val resolvedModel = modelId.trim().ifBlank { "gemini-2.5-flash-lite" }
        val promptText = buildPrompt(periodLabel, updates, zone)
        return generatePlainTextSummary(
            apiKey = cleanKey,
            modelId = resolvedModel,
            promptText = promptText,
            maxOutputTokens = 700,
        )
    }

    suspend fun summarizeEmailBatch(
        apiKey: String,
        modelId: String,
        batchWindowLabel: String,
        trackedEmailsLabel: String,
        emails: List<TrackedEmailMessageEntity>,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Result<String> {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return Result.failure(IllegalStateException("Gemini API key is not configured in Settings."))
        }
        if (emails.isEmpty()) {
            return Result.failure(IllegalStateException("No emails in this 14-day batch to summarize."))
        }

        val resolvedModel = modelId.trim().ifBlank { "gemini-2.5-flash-lite" }
        val promptText = buildEmailBatchPrompt(
            batchWindowLabel = batchWindowLabel,
            trackedEmailsLabel = trackedEmailsLabel,
            emails = emails,
            zone = zone,
        )
        return generatePlainTextSummary(
            apiKey = cleanKey,
            modelId = resolvedModel,
            promptText = promptText,
            maxOutputTokens = 1000,
        )
    }

    private suspend fun generatePlainTextSummary(
        apiKey: String,
        modelId: String,
        promptText: String,
        maxOutputTokens: Int,
    ): Result<String> {
        return withContext(Dispatchers.IO) {
            try {
                withTimeout(50_000L) {
                    val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent"
                    val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"
                        connectTimeout = 20_000
                        readTimeout = 45_000
                        doOutput = true
                        setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                        setRequestProperty("x-goog-api-key", apiKey)
                    }

                    val payload = JSONObject().apply {
                        put(
                            "contents",
                            JSONArray().put(
                                JSONObject().apply {
                                    put("role", "user")
                                    put(
                                        "parts",
                                        JSONArray().put(JSONObject().put("text", promptText)),
                                    )
                                },
                            ),
                        )
                        put(
                            "generationConfig",
                            JSONObject().apply {
                                put("temperature", 0.25)
                                put("maxOutputTokens", maxOutputTokens)
                            },
                        )
                    }

                    conn.outputStream.use { out ->
                        out.write(payload.toString().toByteArray(Charsets.UTF_8))
                    }

                    val code = conn.responseCode
                    val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                    val raw = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                    conn.disconnect()

                    if (code !in 200..299) {
                        val errMsg = parseApiError(raw) ?: "Gemini API error (HTTP $code)"
                        return@withTimeout Result.failure(IllegalStateException(errMsg))
                    }

                    val responseJson = JSONObject(raw)
                    val candidates = responseJson.optJSONArray("candidates")
                    val firstCandidate = candidates?.optJSONObject(0)
                    val parts = firstCandidate?.optJSONObject("content")?.optJSONArray("parts")
                    val text = buildString {
                        if (parts != null) {
                            for (i in 0 until parts.length()) {
                                val partText = parts.optJSONObject(i)?.optString("text").orEmpty()
                                if (partText.isNotBlank()) {
                                    if (isNotEmpty()) append("\n")
                                    append(partText.trim())
                                }
                            }
                        }
                    }.trim()

                    if (text.isBlank()) {
                        Result.failure(IllegalStateException("Gemini returned an empty summary."))
                    } else {
                        Result.success(text)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    private fun buildPrompt(
        periodLabel: String,
        updates: List<AcademicUpdateEntity>,
        zone: ZoneId,
    ): String {
        val timeFmt = DateTimeFormatter.ofPattern("MMM d, h:mm a", Locale.US)
        val sorted = updates.sortedBy { it.receivedAt }.takeLast(120)

        val digestLines = sorted.joinToString("\n") { item ->
            val timeStr = Instant.ofEpochMilli(item.receivedAt).atZone(zone).format(timeFmt)
            val body = item.body.replace(Regex("""\s+"""), " ").trim().take(260)
            val sub = item.subText.takeIf { it.isNotBlank() }?.let { " [${it.trim()}]" }.orEmpty()
            val title = item.notificationTitle.takeIf {
                it.isNotBlank() && !it.equals(item.groupName, ignoreCase = true)
            }?.let { " ($it)" }.orEmpty()
            "- [$timeStr] [${item.groupName}$title]: $body$sub"
        }

        return """
            You are summarizing a student's academic group notifications for $periodLabel.
            Produce a concise, well-organized daily summary grouped by topic or tracked group.
            Highlight exam dates, deadlines, schedule changes, required actions, and important announcements using short bullet points (•).
            Omit casual chatter or duplicate points. Keep it clear and scannable in plain text (no markdown # headers).

            Tracked group notifications (${sorted.size}):
            $digestLines
        """.trimIndent()
    }

    private fun buildEmailBatchPrompt(
        batchWindowLabel: String,
        trackedEmailsLabel: String,
        emails: List<TrackedEmailMessageEntity>,
        zone: ZoneId,
    ): String {
        val timeFmt = DateTimeFormatter.ofPattern("MMM d, h:mm a", Locale.US)
        val sorted = emails.sortedBy { it.receivedAt }.takeLast(80)

        val emailLines = sorted.joinToString("\n\n") { mail ->
            val timeStr = Instant.ofEpochMilli(mail.receivedAt).atZone(zone).format(timeFmt)
            val subject = mail.subject.ifBlank { "(No Subject)" }.replace(Regex("""\s+"""), " ").trim().take(140)
            val content = mail.bodyText.ifBlank { mail.snippet }
                .replace(Regex("""\s+"""), " ")
                .trim()
                .take(420)
            "[$timeStr] Tracked: ${mail.ruleEmail} | From: ${mail.sender} | Subject: $subject\nBody: $content"
        }

        return """
            You are summarizing a 14-day email batch ($batchWindowLabel) for tracked email(s): $trackedEmailsLabel.
            Produce a clear, well-structured chronological summary of the important updates, deadlines, action items, receipts, or announcements across these emails.
            Group related threads cleanly and use short bullet points (•).
            Omit email signatures, boilerplate footers, and repetitive clutter. Plain text only (no markdown # headers).

            Emails in this 14-day window (${sorted.size}):
            $emailLines
        """.trimIndent()
    }

    private fun parseApiError(raw: String): String? {
        if (raw.isBlank()) return null
        return runCatching {
            JSONObject(raw).optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }
}
