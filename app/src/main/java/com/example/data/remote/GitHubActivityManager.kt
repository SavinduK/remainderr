package com.example.data.remote

import com.example.data.local.GitHubCommitEntity
import com.example.data.local.GitHubDailySummaryEntity
import com.example.data.local.SecureConfigStore
import com.example.data.repository.RemainderrRepository
import com.example.notifications.GeminiNotificationSummarizer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

data class GitHubFetchResult(
    val username: String,
    val fetchedCommitsCount: Int,
    val activeReposCount: Int,
    val daysScanned: Int,
)

data class GitHubSummarizeResult(
    val daysSummarized: Int,
    val commitsSummarized: Int,
)

class GitHubActivityManager(
    private val repository: RemainderrRepository,
    private val secureConfigStore: SecureConfigStore,
) {
    companion object {
        private const val REST_BASE = "https://api.github.com"
        private const val GRAPHQL_ENDPOINT = "https://api.github.com/graphql"
        private const val API_VERSION = "2022-11-28"
        private const val ACCEPT_HEADER = "application/vnd.github+json"
        const val DEFAULT_SYNC_DAYS = 7
        const val AUTO_SYNC_DAYS = 2
    }

    suspend fun verifyAndSaveToken(rawToken: String): Result<String> {
        val token = rawToken.trim()
        if (token.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enter a GitHub Personal Access Token."))
        }
        return withContext(Dispatchers.IO) {
            try {
                withTimeout(25_000L) {
                    val username = fetchAuthenticatedUsername(token)
                    secureConfigStore.setGitHubToken(token)
                    secureConfigStore.setGitHubUsername(username)
                    Result.success(username)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    suspend fun fetchRecentCommits(daysBack: Int = DEFAULT_SYNC_DAYS): Result<GitHubFetchResult> {
        val token = secureConfigStore.getGitHubToken().trim()
        if (token.isEmpty()) {
            return Result.failure(IllegalStateException("Add a GitHub Personal Access Token in Settings first."))
        }

        return withContext(Dispatchers.IO) {
            try {
                withTimeout(90_000L) {
                    val username = fetchAuthenticatedUsername(token)
                    secureConfigStore.setGitHubUsername(username)

                    val zone = ZoneId.systemDefault()
                    val today = LocalDate.now(zone)
                    val totalDays = daysBack.coerceIn(1, 14)

                    val existingById = repository.getGitHubCommitsOnce().associateBy { it.id }
                    val mergedCommits = LinkedHashMap<String, GitHubCommitEntity>()
                    val activeReposSeen = linkedSetOf<String>()
                    val now = System.currentTimeMillis()

                    for (offset in 0 until totalDays) {
                        val day = today.minusDays(offset.toLong())
                        val fromInstant = day.atStartOfDay(zone).toInstant().truncatedTo(ChronoUnit.SECONDS)
                        val toInstant = day.plusDays(1).atStartOfDay(zone).minusSeconds(1).toInstant().truncatedTo(ChronoUnit.SECONDS)
                        val fromIso = DateTimeFormatter.ISO_INSTANT.format(fromInstant)
                        val toIso = DateTimeFormatter.ISO_INSTANT.format(toInstant)

                        val activeRepos = fetchActiveReposForWindow(token, fromIso, toIso)
                        for (repoFullName in activeRepos) {
                            activeReposSeen.add(repoFullName)
                            val commitsForRepo = fetchRepoCommitsForWindow(
                                token = token,
                                repoFullName = repoFullName,
                                username = username,
                                fromIso = fromIso,
                                toIso = toIso,
                                fallbackDayIso = day.toString(),
                                zone = zone,
                                fetchedAt = now,
                                existingById = existingById,
                            )
                            for (commit in commitsForRepo) {
                                mergedCommits[commit.id] = commit
                            }
                        }
                    }

                    val sortedCommits = mergedCommits.values.sortedByDescending { it.committedAt }
                    if (sortedCommits.isNotEmpty()) {
                        repository.saveGitHubCommits(sortedCommits)
                    }
                    secureConfigStore.setLastGitHubSyncAt(now)

                    Result.success(
                        GitHubFetchResult(
                            username = username,
                            fetchedCommitsCount = sortedCommits.size,
                            activeReposCount = activeReposSeen.size,
                            daysScanned = totalDays,
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    suspend fun summarizeUnsummarizedDays(
        forceRegenerateAll: Boolean = false,
    ): Result<GitHubSummarizeResult> {
        val apiKey = secureConfigStore.getGeminiApiKey().trim()
        if (apiKey.isEmpty()) {
            return Result.failure(IllegalStateException("Save a Gemini API key in Settings -> AI Config first."))
        }
        val modelId = secureConfigStore.getGeminiModelId()
        val zone = ZoneId.systemDefault()
        val allCommits = repository.getGitHubCommitsOnce()
        if (allCommits.isEmpty()) {
            return Result.success(GitHubSummarizeResult(daysSummarized = 0, commitsSummarized = 0))
        }

        val existingSummariesByDay = repository.getGitHubDailySummariesOnce()
            .associateBy { it.dayIso }
        val commitsByDay = allCommits.groupBy { commit ->
            commit.dayIso.ifBlank {
                Instant.ofEpochMilli(commit.committedAt).atZone(zone).toLocalDate().toString()
            }
        }

        val displayFmt = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.US)
        val sortedDays = commitsByDay.keys.sortedDescending()
        var daysDone = 0
        var commitsDone = 0

        for (dayIso in sortedDays) {
            val dayCommits = commitsByDay[dayIso].orEmpty().sortedByDescending { it.committedAt }
            if (dayCommits.isEmpty()) continue

            val existing = existingSummariesByDay[dayIso]
            val hasUnsummarized = dayCommits.any { !it.isSummarized }
            val countChanged = existing != null && existing.commitCount != dayCommits.size
            val needsSummary = forceRegenerateAll || existing == null || hasUnsummarized || countChanged
            if (!needsSummary) continue

            val parsedDate = runCatching { LocalDate.parse(dayIso) }.getOrNull()
            val dateLabel = parsedDate?.format(displayFmt) ?: dayIso

            val summaryRes = GeminiNotificationSummarizer.summarizeDailyGitHubCommits(
                apiKey = apiKey,
                modelId = modelId,
                dateLabel = dateLabel,
                commits = dayCommits,
                zone = zone,
            )
            val summaryText = summaryRes.getOrElse { err ->
                return if (daysDone > 0) {
                    Result.success(GitHubSummarizeResult(daysSummarized = daysDone, commitsSummarized = commitsDone))
                } else {
                    Result.failure(err)
                }
            }

            val repoBreakdown = dayCommits.groupBy { it.repoFullName.substringAfter('/') }
                .entries
                .sortedByDescending { it.value.size }
                .joinToString(" · ") { "${it.key} (${it.value.size})" }

            repository.saveGitHubDailySummary(
                GitHubDailySummaryEntity(
                    id = "gh_day_$dayIso",
                    dayIso = dayIso,
                    commitCount = dayCommits.size,
                    repoSummary = repoBreakdown,
                    summaryText = summaryText,
                    modelId = modelId,
                    createdAt = System.currentTimeMillis(),
                ),
            )
            repository.markGitHubCommitsSummarized(dayCommits.map { it.id })
            daysDone += 1
            commitsDone += dayCommits.size
        }

        return Result.success(GitHubSummarizeResult(daysSummarized = daysDone, commitsSummarized = commitsDone))
    }

    private fun fetchAuthenticatedUsername(token: String): String {
        val response = executeGet("$REST_BASE/user", token)
        val json = JSONObject(response)
        val login = json.optString("login").trim()
        if (login.isBlank()) {
            throw IllegalStateException("GitHub API did not return a username for this token.")
        }
        return login
    }

    private fun fetchActiveReposForWindow(
        token: String,
        fromIso: String,
        toIso: String,
    ): List<String> {
        val query = """
            query {
              viewer {
                contributionsCollection(from: "$fromIso", to: "$toIso") {
                  commitContributionsByRepository(maxRepositories: 100) {
                    repository {
                      nameWithOwner
                    }
                    contributions(first: 100) {
                      totalCount
                    }
                  }
                }
              }
            }
        """.trimIndent()

        val payload = JSONObject().put("query", query).toString()
        val raw = executePostJson(GRAPHQL_ENDPOINT, token, payload)
        val root = JSONObject(raw)
        val errors = root.optJSONArray("errors")
        if (errors != null && errors.length() > 0) {
            val firstMsg = errors.optJSONObject(0)?.optString("message").orEmpty()
            if (firstMsg.isNotBlank()) {
                throw IllegalStateException("GitHub GraphQL error: $firstMsg")
            }
        }

        val contributions = root
            .optJSONObject("data")
            ?.optJSONObject("viewer")
            ?.optJSONObject("contributionsCollection")
            ?.optJSONArray("commitContributionsByRepository")
            ?: return emptyList()

        val repos = linkedSetOf<String>()
        for (i in 0 until contributions.length()) {
            val item = contributions.optJSONObject(i) ?: continue
            val totalCount = item.optJSONObject("contributions")?.optInt("totalCount", 0) ?: 0
            if (totalCount <= 0) continue
            val nameWithOwner = item.optJSONObject("repository")?.optString("nameWithOwner")?.trim().orEmpty()
            if (nameWithOwner.contains('/')) {
                repos.add(nameWithOwner)
            }
        }
        return repos.toList()
    }

    private fun fetchRepoCommitsForWindow(
        token: String,
        repoFullName: String,
        username: String,
        fromIso: String,
        toIso: String,
        fallbackDayIso: String,
        zone: ZoneId,
        fetchedAt: Long,
        existingById: Map<String, GitHubCommitEntity>,
    ): List<GitHubCommitEntity> {
        val parts = repoFullName.split('/', limit = 2)
        if (parts.size != 2 || parts[0].isBlank() || parts[1].isBlank()) return emptyList()
        val ownerEnc = URLEncoder.encode(parts[0], "UTF-8")
        val repoEnc = URLEncoder.encode(parts[1], "UTF-8")
        val authorEnc = URLEncoder.encode(username, "UTF-8")
        val sinceEnc = URLEncoder.encode(fromIso, "UTF-8")
        val untilEnc = URLEncoder.encode(toIso, "UTF-8")

        val results = mutableListOf<GitHubCommitEntity>()
        var page = 1
        while (page <= 10) {
            val url = "$REST_BASE/repos/$ownerEnc/$repoEnc/commits" +
                "?author=$authorEnc&since=$sinceEnc&until=$untilEnc&per_page=100&page=$page"
            val raw = executeGet(url, token)
            val array = JSONArray(raw)
            if (array.length() == 0) break

            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val sha = item.optString("sha").trim()
                if (sha.isBlank()) continue
                val commitObj = item.optJSONObject("commit")
                val rawMessage = commitObj?.optString("message")?.trim().orEmpty()
                val titleMessage = rawMessage.ifBlank { "Commit ${sha.take(7)}" }
                val dateIso = commitObj?.optJSONObject("author")?.optString("date")?.takeIf { it.isNotBlank() }
                    ?: commitObj?.optJSONObject("committer")?.optString("date")?.takeIf { it.isNotBlank() }
                val committedAt = dateIso?.let {
                    runCatching { Instant.parse(it).toEpochMilli() }.getOrNull()
                } ?: fetchedAt
                val commitDayIso = Instant.ofEpochMilli(committedAt).atZone(zone).toLocalDate().toString()
                    .ifBlank { fallbackDayIso }
                val authorLogin = item.optJSONObject("author")?.optString("login")?.takeIf { it.isNotBlank() }
                    ?: commitObj?.optJSONObject("author")?.optString("name")?.takeIf { it.isNotBlank() }
                    ?: username
                val htmlUrl = item.optString("html_url").trim()
                val id = "${repoFullName}_$sha"
                val wasSummarized = existingById[id]?.isSummarized ?: false

                results.add(
                    GitHubCommitEntity(
                        id = id,
                        sha = sha,
                        repoFullName = repoFullName,
                        author = authorLogin,
                        message = titleMessage,
                        committedAt = committedAt,
                        dayIso = commitDayIso,
                        htmlUrl = htmlUrl,
                        fetchedAt = fetchedAt,
                        isSummarized = wasSummarized,
                    ),
                )
            }

            if (array.length() < 100) break
            page++
        }
        return results
    }

    private fun executeGet(endpoint: String, token: String): String {
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Accept", ACCEPT_HEADER)
            setRequestProperty("X-GitHub-Api-Version", API_VERSION)
        }
        return readResponseAndThrowOnError(conn)
    }

    private fun executePostJson(endpoint: String, token: String, jsonBody: String): String {
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 25_000
            doOutput = true
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Accept", ACCEPT_HEADER)
            setRequestProperty("X-GitHub-Api-Version", API_VERSION)
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        }
        conn.outputStream.use { out ->
            out.write(jsonBody.toByteArray(Charsets.UTF_8))
        }
        return readResponseAndThrowOnError(conn)
    }

    private fun readResponseAndThrowOnError(conn: HttpURLConnection): String {
        val code = conn.responseCode
        val rateLimitReset = conn.getHeaderField("X-RateLimit-Reset")
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val raw = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        conn.disconnect()

        if (code in 200..299) return raw

        if (code == 401) {
            throw IllegalStateException("GitHub token is invalid or expired (401). Update your PAT in Settings.")
        }
        if (code == 403 || code == 429) {
            val resetEpochSec = rateLimitReset?.trim()?.toLongOrNull()
            if (resetEpochSec != null && resetEpochSec > 0L) {
                val resetTime = Instant.ofEpochSecond(resetEpochSec)
                    .atZone(ZoneId.systemDefault())
                    .format(DateTimeFormatter.ofPattern("h:mm a", Locale.US))
                throw IllegalStateException("GitHub API rate limit reached (HTTP $code). Resets at $resetTime.")
            }
        }

        val apiMsg = runCatching {
            JSONObject(raw).optString("message").takeIf { it.isNotBlank() }
        }.getOrNull()
        throw IllegalStateException(apiMsg ?: "GitHub API request failed (HTTP $code).")
    }
}
