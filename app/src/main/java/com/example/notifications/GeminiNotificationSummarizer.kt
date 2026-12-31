package com.example.notifications

import android.util.Base64
import com.example.data.local.AcademicUpdateEntity
import com.example.data.local.DiaryPlace
import com.example.data.local.DiaryQaItem
import com.example.data.local.GeminiChatMessageEntity
import com.example.data.local.GitHubCommitEntity
import com.example.data.local.TrackedEmailMessageEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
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

data class ExtractedExamRegistration(
    val examName: String,
    val stream: String = "",
    val examDate: String = "",
    val deadlineDate: String = "",
    val details: String = "",
    val sourceGroup: String = "",
)

data class FocusedChatReply(
    val text: String,
    val category: String,
)

data class CompiledDiaryDraft(
    val title: String,
    val body: String,
)

data class GeminiPlaceCandidate(
    val name: String,
    val subtitle: String,
    val latitude: Double,
    val longitude: Double,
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
            maxOutputTokens = 480,
        ).map { raw ->
            sanitizeBulletSummary(raw, maxWords = 150)
        }
    }

    suspend fun summarizeDailyEmails(
        apiKey: String,
        modelId: String,
        dateLabel: String,
        emails: List<TrackedEmailMessageEntity>,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Result<String> {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return Result.failure(IllegalStateException("Gemini API key is not configured in Settings."))
        }
        if (emails.isEmpty()) {
            return Result.failure(IllegalStateException("No emails on $dateLabel to summarize."))
        }

        val resolvedModel = modelId.trim().ifBlank { "gemini-2.5-flash-lite" }
        val chunks = emails.sortedByDescending { it.receivedAt }.chunked(30)
        val combinedBullets = mutableListOf<String>()
        for (chunk in chunks) {
            val promptText = buildDailyEmailsPrompt(dateLabel, chunk, zone)
            val res = generatePlainTextSummary(
                apiKey = cleanKey,
                modelId = resolvedModel,
                promptText = promptText,
                maxOutputTokens = 700,
            )
            val chunkText = res.getOrElse { return Result.failure(it) }
            val cleaned = sanitizeBulletSummary(chunkText)
            if (cleaned.isNotBlank()) {
                combinedBullets.add(cleaned)
            }
        }
        val finalSummary = combinedBullets.joinToString("\n").trim()
        return if (finalSummary.isNotBlank()) {
            Result.success(finalSummary)
        } else {
            Result.failure(IllegalStateException("Gemini returned an empty email summary."))
        }
    }

    suspend fun summarizeOldEmailsArchive(
        apiKey: String,
        modelId: String,
        emails: List<TrackedEmailMessageEntity>,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Result<String> {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return Result.failure(IllegalStateException("Gemini API key is not configured in Settings."))
        }
        if (emails.isEmpty()) {
            return Result.failure(IllegalStateException("No older emails to summarize."))
        }

        val resolvedModel = modelId.trim().ifBlank { "gemini-2.5-flash-lite" }
        val chunks = emails.sortedByDescending { it.receivedAt }.chunked(25)
        val combinedBullets = mutableListOf<String>()
        for (chunk in chunks) {
            val promptText = buildOldEmailsArchivePrompt(chunk, zone)
            val res = generatePlainTextSummary(
                apiKey = cleanKey,
                modelId = resolvedModel,
                promptText = promptText,
                maxOutputTokens = 1100,
            )
            val chunkText = res.getOrElse { return Result.failure(it) }
            val cleaned = sanitizeBulletSummary(chunkText)
            if (cleaned.isNotBlank()) {
                combinedBullets.add(cleaned)
            }
        }
        val finalSummary = combinedBullets.joinToString("\n").trim()
        return if (finalSummary.isNotBlank()) {
            Result.success(finalSummary)
        } else {
            Result.failure(IllegalStateException("Gemini returned an empty archive summary."))
        }
    }

    suspend fun summarizeDailyGitHubCommits(
        apiKey: String,
        modelId: String,
        dateLabel: String,
        commits: List<GitHubCommitEntity>,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Result<String> {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return Result.failure(IllegalStateException("Gemini API key is not configured in Settings."))
        }
        if (commits.isEmpty()) {
            return Result.failure(IllegalStateException("No commits on $dateLabel to summarize."))
        }

        val resolvedModel = modelId.trim().ifBlank { "gemini-2.5-flash-lite" }
        val promptText = buildDailyGitHubCommitsPrompt(dateLabel, commits, zone)
        return generatePlainTextSummary(
            apiKey = cleanKey,
            modelId = resolvedModel,
            promptText = promptText,
            maxOutputTokens = 500,
        ).map { raw ->
            sanitizeBulletSummary(raw, maxWords = 150)
        }
    }

    suspend fun extractExamRegistrationDetails(
        apiKey: String,
        modelId: String,
        summaryText: String,
        groupLabel: String,
        referenceDate: String,
    ): Result<List<ExtractedExamRegistration>> {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return Result.failure(IllegalStateException("Gemini API key is not configured."))
        }
        if (summaryText.isBlank()) {
            return Result.success(emptyList())
        }

        val resolvedModel = modelId.trim().ifBlank { "gemini-2.5-flash-lite" }
        val promptText = """
            Analyze the following WhatsApp academic update summary (today is $referenceDate, source group(s): $groupLabel).
            Extract ONLY genuine exam registration notices, registration deadlines, exam application openings, or scheduled exam registration details mentioned in the text.
            If NO exam registration details appear, return [].
            Return STRICT valid JSON array ONLY (no markdown fences, no commentary). Each object must have:
            - "examName": string (required concise exam title)
            - "stream": string (subject/department/stream if mentioned, otherwise "")
            - "examDate": string (ISO yyyy-MM-dd if a specific exam date is given, otherwise "")
            - "deadlineDate": string (ISO yyyy-MM-dd or short date text if a registration deadline is given, otherwise "")
            - "details": string (1 short sentence of registration instructions/link/venue, max 120 chars)
            - "sourceGroup": string (source group if mentioned, otherwise "$groupLabel")

            Summary text:
            ${summaryText.take(2500)}
        """.trimIndent()

        val rawResult = generatePlainTextSummary(
            apiKey = cleanKey,
            modelId = resolvedModel,
            promptText = promptText,
            maxOutputTokens = 550,
            temperature = 0.1,
        )
        return rawResult.map { rawText ->
            parseExtractedExamRegistrations(rawText, fallbackGroup = groupLabel)
        }
    }

    suspend fun runScheduledSearch(
        apiKey: String,
        modelId: String,
        queryPrompt: String,
        frequencyLabel: String,
        currentDate: String,
    ): Result<String> {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return Result.failure(IllegalStateException("Save a Gemini API key in AI Config first."))
        }
        val cleanQuery = queryPrompt.trim()
        if (cleanQuery.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enter a search request prompt."))
        }

        val resolvedModel = modelId.trim().ifBlank { "gemini-2.5-flash-lite" }
        val promptText = """
            Today's date is $currentDate ($frequencyLabel scheduled update).
            Research and answer this request concisely:
            "$cleanQuery"

            Output rules:
            - Write a very short, crisp executive summary readable in 20 to 30 seconds (around 70 to 110 words max).
            - Use 4 to 5 concise bullet points starting with "• ".
            - Focus strictly on the newest, practical updates and releases relevant to the request.
            - Plain text only (no markdown # headers, no bold ** markers, no filler intro/outro).
        """.trimIndent()

        val withSearch = generatePlainTextSummary(
            apiKey = cleanKey,
            modelId = resolvedModel,
            promptText = promptText,
            maxOutputTokens = 360,
            temperature = 0.25,
            enableGoogleSearchTool = true,
        )
        if (withSearch.isSuccess) return withSearch

        // Fallback without search tool if the selected model variant rejects google_search tool payload
        return generatePlainTextSummary(
            apiKey = cleanKey,
            modelId = resolvedModel,
            promptText = promptText,
            maxOutputTokens = 360,
            temperature = 0.25,
            enableGoogleSearchTool = false,
        )
    }

    suspend fun searchPlaceCoordinates(
        apiKey: String,
        modelId: String,
        query: String,
        limit: Int = 5,
    ): Result<List<GeminiPlaceCandidate>> {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return Result.failure(IllegalStateException("Save a Gemini API key in AI Config first."))
        }
        val cleanQuery = query.trim()
        if (cleanQuery.length < 2) {
            return Result.success(emptyList())
        }

        val resolvedModel = modelId.trim().ifBlank { "gemini-2.5-flash-lite" }
        val promptText = """
            Find the real-world geographic coordinates (latitude and longitude in decimal degrees) for the place: "$cleanQuery".
            Return ONLY valid JSON with no markdown code fences and no extra explanation, matching this exact schema:
            {"places":[{"name":"Short place name","subtitle":"Region or city, Country","latitude":6.9271,"longitude":79.8612}]}

            Rules:
            - Include up to $limit real-world matches, ordered most likely first.
            - Use accurate real-world decimal degree coordinates (latitude between -90 and 90, longitude between -180 and 180).
            - Never invent placeholder coordinates like (0, 0).
            - If the place cannot be confidently located in the real world, return {"places":[]}.
        """.trimIndent()

        val withSearch = generatePlainTextSummary(
            apiKey = cleanKey,
            modelId = resolvedModel,
            promptText = promptText,
            maxOutputTokens = 360,
            temperature = 0.1,
            enableGoogleSearchTool = true,
        )
        if (withSearch.isSuccess) {
            val parsed = parseGeminiPlaceCandidates(withSearch.getOrThrow(), cleanQuery, limit)
            if (parsed != null) return Result.success(parsed)
        }

        // Fallback without google_search tool if rejected or grounded output was not valid JSON
        val withoutSearch = generatePlainTextSummary(
            apiKey = cleanKey,
            modelId = resolvedModel,
            promptText = promptText,
            maxOutputTokens = 360,
            temperature = 0.1,
            enableGoogleSearchTool = false,
        )
        if (withoutSearch.isFailure) {
            return Result.failure(withoutSearch.exceptionOrNull() ?: IllegalStateException("Gemini location lookup failed."))
        }
        val parsedFallback = parseGeminiPlaceCandidates(withoutSearch.getOrThrow(), cleanQuery, limit)
            ?: return Result.failure(IllegalStateException("Gemini returned unreadable location data."))
        return Result.success(parsedFallback)
    }

    private fun parseGeminiPlaceCandidates(
        raw: String,
        query: String,
        limit: Int,
    ): List<GeminiPlaceCandidate>? {
        val stripped = raw
            .replace(Regex("""^```(?:json)?\s*""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*```$"""), "")
            .trim()

        val arr: JSONArray = run {
            val objStart = stripped.indexOf('{')
            val objEnd = stripped.lastIndexOf('}')
            if (objStart >= 0 && objEnd > objStart) {
                val obj = runCatching { JSONObject(stripped.substring(objStart, objEnd + 1)) }.getOrNull()
                if (obj != null) {
                    val placesArr = obj.optJSONArray("places")
                    if (placesArr != null) {
                        placesArr
                    } else if (obj.has("latitude") && obj.has("longitude")) {
                        JSONArray().put(obj)
                    } else {
                        return null
                    }
                } else {
                    return null
                }
            } else {
                val arrStart = stripped.indexOf('[')
                val arrEnd = stripped.lastIndexOf(']')
                if (arrStart >= 0 && arrEnd > arrStart) {
                    runCatching { JSONArray(stripped.substring(arrStart, arrEnd + 1)) }.getOrNull()
                        ?: return null
                } else {
                    return null
                }
            }
        }

        val lowerQuery = query.lowercase(Locale.US)
        val allowNullIsland = lowerQuery.contains("null island") ||
            lowerQuery.contains("0, 0") ||
            lowerQuery.contains("0,0")

        val results = mutableListOf<GeminiPlaceCandidate>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val lat = parseCoordinate(item, "latitude", "lat") ?: continue
            val lon = parseCoordinate(item, "longitude", "lon", "lng") ?: continue
            if (!lat.isFinite() || !lon.isFinite()) continue
            if (lat !in -90.0..90.0 || lon !in -180.0..180.0) continue
            if (!allowNullIsland && lat == 0.0 && lon == 0.0) continue

            val name = item.optString("name").trim().ifBlank { query }
            val subtitle = item.optString("subtitle").trim()
            results.add(
                GeminiPlaceCandidate(
                    name = name,
                    subtitle = subtitle,
                    latitude = lat,
                    longitude = lon,
                ),
            )
            if (results.size >= limit) break
        }
        return results
    }

    private fun parseCoordinate(obj: JSONObject, vararg keys: String): Double? {
        for (key in keys) {
            if (!obj.has(key) || obj.isNull(key)) continue
            val value = obj.opt(key)
            val parsed = when (value) {
                is Number -> value.toDouble()
                is String -> value.trim().toDoubleOrNull()
                else -> null
            }
            if (parsed != null) return parsed
        }
        return null
    }

    suspend fun askFocusedChat(
        apiKey: String,
        modelId: String,
        question: String,
        recentHistory: List<GeminiChatMessageEntity> = emptyList(),
        enableWebSearch: Boolean = false,
        imagePath: String? = null,
        availableCategories: List<String> = emptyList(),
    ): Result<FocusedChatReply> {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return Result.failure(IllegalStateException("Save a Gemini API key in Settings → AI Configuration first."))
        }
        val cleanQuestion = question.trim()
            .ifBlank { if (!imagePath.isNullOrBlank()) "Analyze this image and summarize the key points." else "" }
        if (cleanQuestion.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enter a question or attach an image to ask Gemini."))
        }

        val resolvedCategories = availableCategories
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .ifEmpty { listOf("General") }
        val fallbackCategory = resolvedCategories.first()

        val encodedImageBase64 = withContext(Dispatchers.IO) {
            val file = imagePath?.takeIf { it.isNotBlank() }?.let(::File)
            if (file != null && file.exists() && file.length() > 0L) {
                runCatching { Base64.encodeToString(file.readBytes(), Base64.NO_WRAP) }.getOrNull()
            } else {
                null
            }
        }

        val resolvedModel = modelId.trim().ifBlank { "gemini-2.5-flash-lite" }
        val systemInstruction = """
            You are a focused, high-signal assistant inside a personal productivity app.
            Every response MUST follow this exact format:
            1. First line MUST be strictly: CATEGORY: <best matching category from [${resolvedCategories.joinToString(", ")}]>
            2. Next line: ONE short direct takeaway sentence answering the question or image (no greetings, no "Sure!", no filler).
            3. Follow with 2 to 5 brief bullet points starting with "• " covering the essential facts, steps, or comparison.
            4. Target 50 to 120 words total unless the user asks for an exact snippet or list.
            5. Plain text only — avoid markdown # headers and ** bold markers.
        """.trimIndent()

        val historyPairs = recentHistory
            .filter { it.content.isNotBlank() }
            .takeLast(8)
            .map { msg ->
                val geminiRole = if (msg.role == GeminiChatMessageEntity.ROLE_USER) "user" else "model"
                geminiRole to msg.content.trim().take(800)
            }

        val primary = generateFocusedChatResponse(
            apiKey = cleanKey,
            modelId = resolvedModel,
            systemInstruction = systemInstruction,
            history = historyPairs,
            currentQuestion = cleanQuestion,
            imageBase64 = encodedImageBase64,
            maxOutputTokens = 440,
            temperature = 0.25,
            enableGoogleSearchTool = enableWebSearch,
        )
        val rawResult = if (primary.isFailure && enableWebSearch) {
            generateFocusedChatResponse(
                apiKey = cleanKey,
                modelId = resolvedModel,
                systemInstruction = systemInstruction,
                history = historyPairs,
                currentQuestion = cleanQuestion,
                imageBase64 = encodedImageBase64,
                maxOutputTokens = 440,
                temperature = 0.25,
                enableGoogleSearchTool = false,
            )
        } else {
            primary
        }

        return rawResult.map { raw ->
            parseFocusedChatReply(
                raw = raw,
                allowedCategories = resolvedCategories,
                fallbackCategory = fallbackCategory,
            )
        }
    }

    fun defaultDiaryQuestions(): List<String> = listOf(
        "What was the highlight of your day?",
        "What are you grateful for today?",
        "What challenged, surprised or drained you?",
        "What did you learn or realise?",
        "What do you want to focus on tomorrow?",
    )

    suspend fun generateDiaryQuestions(
        apiKey: String,
        modelId: String,
        dateLabel: String,
        daySummaryContext: String,
    ): Result<List<String>> {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return Result.failure(IllegalStateException("Save a Gemini API key in Settings → AI Configuration first."))
        }
        val resolvedModel = modelId.trim().ifBlank { "gemini-2.5-flash-lite" }
        val contextBlock = if (daySummaryContext.isNotBlank()) {
            "Context from the user's tasks and GitHub activity on $dateLabel:\n${daySummaryContext.take(1800)}"
        } else {
            "No tasks or commits were imported yet for $dateLabel."
        }
        val prompt = """
            Generate 5 thoughtful, conversational personal journal questions for $dateLabel to help the user reflect on their day in Question & Answer mode.
            $contextBlock

            Rules:
            - Make at least 2 questions gently reference their tasks or coding/work progress if provided, and keep the remaining ones grounded in mood, moments, people, and tomorrow.
            - Keep each question concise (under 18 words), warm, and specific.
            - Return STRICT valid JSON array of 5 strings ONLY (no markdown fences, no commentary).
        """.trimIndent()

        return generatePlainTextSummary(
            apiKey = cleanKey,
            modelId = resolvedModel,
            promptText = prompt,
            maxOutputTokens = 320,
            temperature = 0.55,
        ).map { raw ->
            val parsed = parseQuestionArray(raw)
            if (parsed.isNotEmpty()) parsed else defaultDiaryQuestions()
        }
    }

    suspend fun compileDiaryEntry(
        apiKey: String,
        modelId: String,
        dateLabel: String,
        daySummary: String,
        qaPairs: List<DiaryQaItem>,
        rawNotes: String,
        compressedImagePaths: List<String> = emptyList(),
        userTitle: String = "",
        places: List<DiaryPlace> = emptyList(),
    ): Result<CompiledDiaryDraft> {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return Result.failure(IllegalStateException("Save a Gemini API key in Settings → AI Configuration first."))
        }

        val answeredQa = qaPairs.filter { it.question.isNotBlank() && it.answer.isNotBlank() }
        if (userTitle.isBlank() && daySummary.isBlank() && answeredQa.isEmpty() && rawNotes.isBlank() && compressedImagePaths.isEmpty() && places.isEmpty()) {
            return Result.failure(IllegalArgumentException("Add notes, answer at least one question, include a day summary, add a place, or attach a photo first."))
        }

        val resolvedModel = modelId.trim().ifBlank { "gemini-2.5-flash-lite" }
        val encodedImages = withContext(Dispatchers.IO) {
            compressedImagePaths.take(4).mapNotNull { path ->
                val file = File(path)
                if (file.exists() && file.length() > 0L) {
                    runCatching { Base64.encodeToString(file.readBytes(), Base64.NO_WRAP) }.getOrNull()
                } else {
                    null
                }
            }
        }

        val qaBlock = if (answeredQa.isNotEmpty()) {
            answeredQa.joinToString("\n\n") { item ->
                "Q: ${item.question.trim()}\nA: ${item.answer.trim()}"
            }
        } else {
            "(None)"
        }

        val placesBlock = if (places.isNotEmpty()) {
            places.joinToString("; ") { p ->
                if (p.subtitle.isNotBlank()) "${p.name} (${p.subtitle})" else p.name
            }
        } else {
            "(None)"
        }

        val trimmedUserTitle = userTitle.trim()
        val titleInstruction = if (trimmedUserTitle.isNotEmpty()) {
            "The user already provided the title \"$trimmedUserTitle\". Return that exact title unchanged in the \"title\" field."
        } else {
            "The user left the title blank. Write a short, natural, grounded title (3 to 7 words, plain text, no quotes or emojis) in the \"title\" field."
        }

        val promptText = """
            Compile everything below into one cohesive, authentic personal journal entry for $dateLabel written strictly in first-person ("I").

            Critical rules:
            - Do NOT invent, assume, or fabricate any events, conversations, feelings, times, or details not directly supported by the inputs or attached photos.
            - Weave the user's title, notes, answers, included day summary, places, and genuine visual details from any attached photos into natural flowing prose (1 to 4 concise paragraphs depending on how much input exists).
            - $titleInstruction

            Inputs:
            User Title: ${trimmedUserTitle.ifBlank { "(Blank)" }}
            Places Visited: $placesBlock
            Included Day Summary (Tasks & GitHub):
            ${daySummary.ifBlank { "(Not included)" }.take(2200)}

            Question & Answer Reflections:
            ${qaBlock.take(2600)}

            Notes:
            ${rawNotes.ifBlank { "(None)" }.take(2200)}

            Attached Photos: ${encodedImages.size} compressed image(s) included inline below.

            Strict output format:
            Return STRICT valid JSON object ONLY (no markdown fences) with two string fields:
            - "title": string
            - "body": string (plain text paragraphs, no markdown headings or bold)
        """.trimIndent()

        return generateMultimodalPrompt(
            apiKey = cleanKey,
            modelId = resolvedModel,
            promptText = promptText,
            imagesBase64 = encodedImages,
            maxOutputTokens = 900,
            temperature = 0.35,
        ).map { raw ->
            val parsed = parseCompiledDiaryDraft(raw, dateLabel)
            if (trimmedUserTitle.isNotEmpty()) {
                parsed.copy(title = trimmedUserTitle)
            } else {
                parsed
            }
        }
    }

    private fun parseQuestionArray(raw: String): List<String> {
        val cleaned = raw.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val start = cleaned.indexOf('[')
        val end = cleaned.lastIndexOf(']')
        if (start >= 0 && end > start) {
            runCatching {
                val arr = JSONArray(cleaned.substring(start, end + 1))
                return buildList {
                    for (i in 0 until arr.length()) {
                        val q = arr.optString(i).trim()
                        if (q.isNotBlank()) add(q.take(140))
                    }
                }.take(6)
            }
        }
        return raw.lines()
            .map { it.trim().replaceFirst(Regex("""^(\d+[.)]|[-•*])\s*"""), "") }
            .filter { it.length > 10 && it.endsWith("?") }
            .take(5)
    }

    private fun parseCompiledDiaryDraft(raw: String, dateLabel: String): CompiledDiaryDraft {
        val cleaned = raw.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        if (start >= 0 && end > start) {
            val parsed = runCatching {
                val obj = JSONObject(cleaned.substring(start, end + 1))
                val title = obj.optString("title").trim()
                val body = obj.optString("body").trim()
                if (body.isNotBlank()) {
                    CompiledDiaryDraft(
                        title = title.ifBlank { "Reflections on $dateLabel" },
                        body = body.replace("**", ""),
                    )
                } else {
                    null
                }
            }.getOrNull()
            if (parsed != null) return parsed
        }
        val lines = cleaned.lines().map { it.trim() }.filter { it.isNotBlank() }
        val fallbackTitle = lines.firstOrNull()?.take(60)?.removePrefix("#")?.trim().orEmpty()
            .ifBlank { "Reflections on $dateLabel" }
        val fallbackBody = if (lines.size > 1) lines.drop(1).joinToString("\n\n") else cleaned
        return CompiledDiaryDraft(
            title = fallbackTitle,
            body = fallbackBody.replace("**", "").trim(),
        )
    }

    private suspend fun generateMultimodalPrompt(
        apiKey: String,
        modelId: String,
        promptText: String,
        imagesBase64: List<String>,
        maxOutputTokens: Int,
        temperature: Double = 0.4,
    ): Result<String> {
        return withContext(Dispatchers.IO) {
            try {
                withTimeout(55_000L) {
                    val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent"
                    val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"
                        connectTimeout = 20_000
                        readTimeout = 50_000
                        doOutput = true
                        setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                        setRequestProperty("x-goog-api-key", apiKey)
                    }

                    val partsArray = JSONArray().apply {
                        put(JSONObject().put("text", promptText))
                        imagesBase64.forEach { b64 ->
                            put(
                                JSONObject().put(
                                    "inlineData",
                                    JSONObject().apply {
                                        put("mimeType", "image/jpeg")
                                        put("data", b64)
                                    },
                                ),
                            )
                        }
                    }

                    val payload = JSONObject().apply {
                        put(
                            "contents",
                            JSONArray().put(
                                JSONObject().apply {
                                    put("role", "user")
                                    put("parts", partsArray)
                                },
                            ),
                        )
                        put(
                            "generationConfig",
                            JSONObject().apply {
                                put("temperature", temperature)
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
                        Result.failure(IllegalStateException("Gemini returned an empty response."))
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

    private fun parseExtractedExamRegistrations(
        rawText: String,
        fallbackGroup: String,
    ): List<ExtractedExamRegistration> {
        val cleaned = rawText
            .trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val startIdx = cleaned.indexOf('[')
        val endIdx = cleaned.lastIndexOf(']')
        if (startIdx < 0 || endIdx <= startIdx) return emptyList()
        val jsonSlice = cleaned.substring(startIdx, endIdx + 1)
        return runCatching {
            val array = JSONArray(jsonSlice)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val name = obj.optString("examName").trim()
                    if (name.isBlank()) continue
                    add(
                        ExtractedExamRegistration(
                            examName = name.take(120),
                            stream = obj.optString("stream").trim().take(60),
                            examDate = obj.optString("examDate").trim().take(24),
                            deadlineDate = obj.optString("deadlineDate").trim().take(40),
                            details = obj.optString("details").trim().take(160),
                            sourceGroup = obj.optString("sourceGroup").trim().ifBlank { fallbackGroup }.take(60),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private suspend fun generatePlainTextSummary(
        apiKey: String,
        modelId: String,
        promptText: String,
        maxOutputTokens: Int,
        temperature: Double = 0.25,
        enableGoogleSearchTool: Boolean = false,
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
                        if (enableGoogleSearchTool) {
                            put(
                                "tools",
                                JSONArray().put(
                                    JSONObject().put("google_search", JSONObject()),
                                ),
                            )
                        }
                        put(
                            "generationConfig",
                            JSONObject().apply {
                                put("temperature", temperature)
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

    private suspend fun generateFocusedChatResponse(
        apiKey: String,
        modelId: String,
        systemInstruction: String,
        history: List<Pair<String, String>>,
        currentQuestion: String,
        imageBase64: String? = null,
        imageMimeType: String = "image/jpeg",
        maxOutputTokens: Int,
        temperature: Double = 0.25,
        enableGoogleSearchTool: Boolean = false,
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

                    val currentParts = JSONArray().apply {
                        put(JSONObject().put("text", currentQuestion))
                        if (!imageBase64.isNullOrBlank()) {
                            put(
                                JSONObject().put(
                                    "inlineData",
                                    JSONObject().apply {
                                        put("mimeType", imageMimeType)
                                        put("data", imageBase64)
                                    },
                                ),
                            )
                        }
                    }

                    val contentsArray = JSONArray().apply {
                        history.forEach { (role, text) ->
                            put(
                                JSONObject().apply {
                                    put("role", role)
                                    put("parts", JSONArray().put(JSONObject().put("text", text)))
                                },
                            )
                        }
                        put(
                            JSONObject().apply {
                                put("role", "user")
                                put("parts", currentParts)
                            },
                        )
                    }

                    val payload = JSONObject().apply {
                        put(
                            "systemInstruction",
                            JSONObject().apply {
                                put("parts", JSONArray().put(JSONObject().put("text", systemInstruction)))
                            },
                        )
                        put("contents", contentsArray)
                        if (enableGoogleSearchTool) {
                            put(
                                "tools",
                                JSONArray().put(JSONObject().put("google_search", JSONObject())),
                            )
                        }
                        put(
                            "generationConfig",
                            JSONObject().apply {
                                put("temperature", temperature)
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
                        Result.failure(IllegalStateException("Gemini returned an empty reply."))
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

    private fun parseFocusedChatReply(
        raw: String,
        allowedCategories: List<String>,
        fallbackCategory: String,
    ): FocusedChatReply {
        val rawLines = raw.lines()
        var detectedCategory: String? = null
        val remainingLines = mutableListOf<String>()

        for (line in rawLines) {
            val cleaned = line.replace("**", "").trim()
            if (detectedCategory == null && remainingLines.isEmpty()) {
                val match = Regex("""^(?:\[\[)?CATEGORY\s*:\s*([^\]\n]+)(?:\]\])?$""", RegexOption.IGNORE_CASE)
                    .find(cleaned)
                if (match != null) {
                    val candidate = match.groupValues[1].trim()
                    detectedCategory = allowedCategories.firstOrNull {
                        it.equals(candidate, ignoreCase = true)
                    } ?: allowedCategories.firstOrNull {
                        candidate.contains(it, ignoreCase = true) || it.contains(candidate, ignoreCase = true)
                    }
                    continue
                }
            }
            remainingLines.add(line)
        }

        val resolvedCategory = detectedCategory ?: fallbackCategory
        val sanitizedText = sanitizeFocusedChatReply(remainingLines.joinToString("\n"))
            .ifBlank { sanitizeFocusedChatReply(raw) }
        return FocusedChatReply(
            text = sanitizedText,
            category = resolvedCategory,
        )
    }

    private fun sanitizeFocusedChatReply(raw: String): String {
        val cleanedLines = raw.lines()
            .map { line ->
                line.replace("**", "")
                    .replace(Regex("""^#{1,6}\s*"""), "")
                    .trimEnd()
            }
            .filter { it.isNotBlank() }

        val formatted = cleanedLines.map { line ->
            val trimmed = line.trimStart()
            when {
                trimmed.startsWith("•") -> "• " + trimmed.removePrefix("•").trim()
                trimmed.startsWith("- ") -> "• " + trimmed.removePrefix("- ").trim()
                trimmed.startsWith("* ") -> "• " + trimmed.removePrefix("* ").trim()
                trimmed.startsWith("– ") -> "• " + trimmed.removePrefix("– ").trim()
                else -> trimmed
            }
        }
        return formatted.joinToString("\n").trim()
    }

    private fun buildPrompt(
        periodLabel: String,
        updates: List<AcademicUpdateEntity>,
        zone: ZoneId,
    ): String {
        val timeFmt = DateTimeFormatter.ofPattern("h:mm a", Locale.US)
        val sorted = updates.sortedBy { it.receivedAt }.takeLast(150)

        val digestLines = sorted.joinToString("\n") { item ->
            val timeStr = Instant.ofEpochMilli(item.receivedAt).atZone(zone).format(timeFmt)
            val body = item.body.replace(Regex("""\s+"""), " ").trim().take(300)
            val sub = item.subText.takeIf { it.isNotBlank() }?.let { " [${it.trim()}]" }.orEmpty()
            val title = item.notificationTitle.takeIf {
                it.isNotBlank() && !it.equals(item.groupName, ignoreCase = true)
            }?.let { " ($it)" }.orEmpty()
            "- [$timeStr] [${item.groupName}$title]: $body$sub"
        }

        return """
            Summarize ALL relevant tracked group messages from $periodLabel (00:00 to 23:59) in concise point form.
            Strict rules:
            - Maximum 150 words TOTAL across the entire summary.
            - Include EVERY distinct relevant message, announcement, event, schedule/venue change, deadline, reminder, link, or notice from the day — do NOT omit relevant messages or focus on only one single message.
            - Keep each bullet point brief (1 short sentence or phrase) so all relevant messages fit comfortably within 150 words.
            - Output ONLY bullet points starting with "• ".
            - Do NOT include any title, date header, group-name heading, intro/outro sentence, markdown (#), or bold (**).
            - Skip only pure noise (bare greetings like "hi", "ok", "thanks", single emojis, or exact duplicate messages).

            Messages from $periodLabel (${sorted.size}):
            $digestLines
        """.trimIndent()
    }

    private fun buildDailyEmailsPrompt(
        dateLabel: String,
        emails: List<TrackedEmailMessageEntity>,
        zone: ZoneId,
    ): String {
        val timeFmt = DateTimeFormatter.ofPattern("h:mm a", Locale.US)
        val sortedLatestFirst = emails.sortedByDescending { it.receivedAt }

        val emailLines = sortedLatestFirst.joinToString("\n\n") { mail ->
            val timeStr = Instant.ofEpochMilli(mail.receivedAt).atZone(zone).format(timeFmt)
            val subject = mail.subject.ifBlank { "(No Subject)" }.replace(Regex("""\s+"""), " ").trim().take(140)
            val content = mail.bodyText.ifBlank { mail.snippet }
                .replace(Regex("""\s+"""), " ")
                .trim()
                .take(360)
            "[$timeStr] Account/Filter: ${mail.ruleEmail} | From: ${mail.sender} | Subject: $subject\nBody: $content"
        }

        return """
            Summarize each email received on $dateLabel (00:00 to 23:59) into concise point form, ordered newest first.
            Strict rules:
            - Output ONLY bullet points starting with "• ".
            - Write ONE short, concise bullet point per important email (mention sender or topic + the key detail or action in 1 sentence).
            - Do NOT include any title, date header, intro/outro text, markdown (#), or bold (**).
            - Omit greetings, signatures, marketing clutter, and duplicate points.

            Emails from $dateLabel (${sortedLatestFirst.size}, newest first):
            $emailLines
        """.trimIndent()
    }

    private fun buildOldEmailsArchivePrompt(
        emails: List<TrackedEmailMessageEntity>,
        zone: ZoneId,
    ): String {
        val dateFmt = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.US)
        val sortedLatestFirst = emails.sortedByDescending { it.receivedAt }

        val emailLines = sortedLatestFirst.joinToString("\n\n") { mail ->
            val dateStr = Instant.ofEpochMilli(mail.receivedAt).atZone(zone).format(dateFmt)
            val subject = mail.subject.ifBlank { "(No Subject)" }.replace(Regex("""\s+"""), " ").trim().take(140)
            val content = mail.bodyText.ifBlank { mail.snippet }
                .replace(Regex("""\s+"""), " ")
                .trim()
                .take(320)
            "[$dateStr] From: ${mail.sender} | Subject: $subject\nBody: $content"
        }

        return """
            Summarize each of these older emails into concise point form, ordered newest first.
            Strict rules:
            - Output ONLY bullet points starting with "• ".
            - Format EVERY bullet as: • <d MMM yyyy> — <Topic/Sender>: <1 to 2 short sentences describing the key details>.
            - Keep each entry concise and clear (dates, deadlines, actions, approvals, announcements).
            - Do NOT include any title, date heading, section headers, markdown (#), bold (**), or intro/outro text.

            Older emails (${sortedLatestFirst.size}, newest first):
            $emailLines
        """.trimIndent()
    }

    private fun buildDailyGitHubCommitsPrompt(
        dateLabel: String,
        commits: List<GitHubCommitEntity>,
        zone: ZoneId,
    ): String {
        val timeFmt = DateTimeFormatter.ofPattern("h:mm a", Locale.US)
        val sorted = commits.sortedByDescending { it.committedAt }.take(120)

        val commitLines = sorted.joinToString("\n") { commit ->
            val timeStr = Instant.ofEpochMilli(commit.committedAt).atZone(zone).format(timeFmt)
            val msg = commit.message.replace(Regex("""\s+"""), " ").trim().take(260)
            "- [$timeStr] [${commit.repoFullName}] (${commit.sha.take(7)}): $msg"
        }

        return """
            Summarize ALL software changes and commits across GitHub repositories on $dateLabel in concise point form.
            Strict rules:
            - Maximum 150 words TOTAL across the entire summary.
            - Group or mention the repository name concisely in each bullet (e.g. "• repo-name: ...").
            - Include key features, fixes, refactors, and updates across every active repository from that day cleanly.
            - Output ONLY bullet points starting with "• ".
            - Do NOT include any title, date heading, section headers, intro/outro text, markdown (#), or bold (**).

            Commits from $dateLabel (${sorted.size}):
            $commitLines
        """.trimIndent()
    }

    private fun sanitizeBulletSummary(raw: String, maxWords: Int? = null): String {
        val cleanedLines = raw.lines()
            .map { it.replace("**", "").trim() }
            .filter { it.isNotBlank() }

        val bulletLines = cleanedLines.mapNotNull { line ->
            when {
                line.startsWith("#") -> null
                line.startsWith("•") -> "• " + line.removePrefix("•").trim()
                line.startsWith("- ") -> "• " + line.removePrefix("- ").trim()
                line.startsWith("* ") -> "• " + line.removePrefix("* ").trim()
                line.startsWith("– ") -> "• " + line.removePrefix("– ").trim()
                Regex("""^\d+\.\s+.*""").matches(line) -> "• " + line.replaceFirst(Regex("""^\d+\.\s+"""), "").trim()
                else -> null
            }
        }.filter { it.length > 2 }

        val finalBullets = if (bulletLines.isNotEmpty()) {
            bulletLines
        } else {
            cleanedLines
                .filterNot { line ->
                    line.startsWith("#") ||
                        (line.any { it.isLetter() } && line == line.uppercase(Locale.US) && line.length <= 60)
                }
                .map { "• $it" }
        }

        if (maxWords == null) {
            return finalBullets.joinToString("\n").trim()
        }

        val capped = mutableListOf<String>()
        var wordCount = 0
        for (bullet in finalBullets) {
            val words = bullet.split(Regex("""\s+""")).filter { it.isNotBlank() }
            if (capped.isEmpty()) {
                if (words.size <= maxWords) {
                    capped.add(bullet)
                    wordCount = words.size
                } else {
                    capped.add(words.take(maxWords).joinToString(" ").trimEnd('.', ',', ';') + "…")
                    break
                }
            } else if (wordCount + words.size <= maxWords) {
                capped.add(bullet)
                wordCount += words.size
            } else {
                break
            }
        }
        return capped.joinToString("\n").trim()
    }

    private fun parseApiError(raw: String): String? {
        if (raw.isBlank()) return null
        return runCatching {
            JSONObject(raw).optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }
}
