package com.example.data.remote

import com.example.data.local.GeminiChatMessageEntity
import com.example.data.local.SecureConfigStore
import com.example.data.repository.RemainderrRepository
import com.example.notifications.GeminiNotificationSummarizer
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

class GeminiChatManager(
    private val repository: RemainderrRepository,
    private val secureConfigStore: SecureConfigStore,
) {
    private val sendMutex = Mutex()

    suspend fun askQuestion(
        question: String,
        enableWebSearch: Boolean = false,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Result<Pair<GeminiChatMessageEntity, GeminiChatMessageEntity>> = sendMutex.withLock {
        val cleanQuestion = question.trim()
        if (cleanQuestion.isEmpty()) {
            return@withLock Result.failure(IllegalArgumentException("Enter a question first."))
        }

        val apiKey = secureConfigStore.getGeminiApiKey().trim()
        if (apiKey.isEmpty()) {
            return@withLock Result.failure(
                IllegalStateException("Save a Gemini API key in Settings → AI Configuration first."),
            )
        }

        val modelId = secureConfigStore.getGeminiModelId()
        val todayIso = LocalDate.now(zone).toString()
        val existingToday = repository.getGeminiChatMessagesForDayOnce(todayIso)

        val now = System.currentTimeMillis()
        val userMessage = GeminiChatMessageEntity(
            id = "chat_u_${UUID.randomUUID()}",
            dayIso = todayIso,
            role = GeminiChatMessageEntity.ROLE_USER,
            content = cleanQuestion,
            modelId = modelId,
            createdAt = now,
        )
        repository.saveGeminiChatMessage(userMessage)

        val replyResult = GeminiNotificationSummarizer.askFocusedChat(
            apiKey = apiKey,
            modelId = modelId,
            question = cleanQuestion,
            recentHistory = existingToday,
            enableWebSearch = enableWebSearch,
        )

        return@withLock replyResult.fold(
            onSuccess = { replyText ->
                val assistantMessage = GeminiChatMessageEntity(
                    id = "chat_a_${UUID.randomUUID()}",
                    dayIso = todayIso,
                    role = GeminiChatMessageEntity.ROLE_ASSISTANT,
                    content = replyText,
                    modelId = modelId,
                    createdAt = maxOf(System.currentTimeMillis(), now + 1L),
                )
                repository.saveGeminiChatMessage(assistantMessage)
                Result.success(userMessage to assistantMessage)
            },
            onFailure = { err ->
                runCatching { repository.deleteGeminiChatMessage(userMessage.id) }
                Result.failure(err)
            },
        )
    }
}
