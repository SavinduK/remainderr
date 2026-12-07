package com.example.data.remote

import android.net.Uri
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
        imageUri: Uri? = null,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Result<Pair<GeminiChatMessageEntity, GeminiChatMessageEntity>> = sendMutex.withLock {
        val cleanQuestion = question.trim()
        if (cleanQuestion.isEmpty() && imageUri == null) {
            return@withLock Result.failure(IllegalArgumentException("Enter a question or attach an image first."))
        }

        val apiKey = secureConfigStore.getGeminiApiKey().trim()
        if (apiKey.isEmpty()) {
            return@withLock Result.failure(
                IllegalStateException("Save a Gemini API key in Settings → AI Configuration first."),
            )
        }

        val savedImagePath = if (imageUri != null) {
            repository.saveChatImageFromUri(imageUri)
                ?: return@withLock Result.failure(IllegalStateException("Could not read the selected image."))
        } else {
            null
        }

        val displayQuestion = cleanQuestion.ifBlank { "Analyze this image and summarize the key points." }
        val modelId = secureConfigStore.getGeminiModelId()
        val categories = secureConfigStore.getChatCategories()
        val todayIso = LocalDate.now(zone).toString()
        val existingToday = repository.getGeminiChatMessagesForDayOnce(todayIso)

        val now = System.currentTimeMillis()
        val userMessage = GeminiChatMessageEntity(
            id = "chat_u_${UUID.randomUUID()}",
            dayIso = todayIso,
            role = GeminiChatMessageEntity.ROLE_USER,
            content = displayQuestion,
            modelId = modelId,
            imagePath = savedImagePath,
            category = SecureConfigStore.DEFAULT_CHAT_CATEGORY,
            createdAt = now,
        )
        repository.saveGeminiChatMessage(userMessage)

        val replyResult = GeminiNotificationSummarizer.askFocusedChat(
            apiKey = apiKey,
            modelId = modelId,
            question = displayQuestion,
            recentHistory = existingToday,
            enableWebSearch = enableWebSearch,
            imagePath = savedImagePath,
            availableCategories = categories,
        )

        return@withLock replyResult.fold(
            onSuccess = { reply ->
                val categorizedUser = userMessage.copy(category = reply.category)
                val assistantMessage = GeminiChatMessageEntity(
                    id = "chat_a_${UUID.randomUUID()}",
                    dayIso = todayIso,
                    role = GeminiChatMessageEntity.ROLE_ASSISTANT,
                    content = reply.text,
                    modelId = modelId,
                    imagePath = null,
                    category = reply.category,
                    createdAt = maxOf(System.currentTimeMillis(), now + 1L),
                )
                repository.saveGeminiChatMessages(listOf(categorizedUser, assistantMessage))
                Result.success(categorizedUser to assistantMessage)
            },
            onFailure = { err ->
                runCatching { repository.deleteGeminiChatMessage(userMessage.id) }
                Result.failure(err)
            },
        )
    }
}
