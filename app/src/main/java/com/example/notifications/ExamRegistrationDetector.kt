package com.example.notifications

import android.content.Context
import com.example.data.local.AcademicSummaryEntity
import com.example.data.local.AppDatabase
import com.example.data.local.DetectedExamRegistrationEntity
import com.example.data.local.SecureConfigStore
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.util.Locale
import java.util.UUID

object ExamRegistrationDetector {

    private val scanMutex = Mutex()

    suspend fun scanSummary(
        context: Context,
        summary: AcademicSummaryEntity,
    ): Int = scanMutex.withLock {
        scanSummaryLocked(context.applicationContext, summary)
    }

    suspend fun scanUnscannedSummaries(context: Context): Int = scanMutex.withLock {
        val appContext = context.applicationContext
        val config = SecureConfigStore(appContext)
        if (config.getGeminiApiKey().isBlank()) return@withLock 0

        val db = AppDatabase.getInstance(appContext)
        val scannedIds = config.getScannedExamSummaryIds()
        val unscannedAiSummaries = db.academicSummaryDao()
            .getAllOnce()
            .filter {
                (it.id.startsWith("daily_gemini_") || it.id.startsWith("gemini_")) &&
                    scanSignature(it) !in scannedIds &&
                    it.summaryText.isNotBlank()
            }
            .take(5)

        var totalFound = 0
        for (summary in unscannedAiSummaries) {
            totalFound += scanSummaryLocked(appContext, summary)
        }
        totalFound
    }

    private fun scanSignature(summary: AcademicSummaryEntity): String =
        "${summary.id}_${summary.messageCount}_${summary.createdAt}"

    private suspend fun scanSummaryLocked(
        appContext: Context,
        summary: AcademicSummaryEntity,
    ): Int {
        val config = SecureConfigStore(appContext)
        val apiKey = config.getGeminiApiKey()
        if (apiKey.isBlank() || summary.summaryText.isBlank()) return 0

        val sig = scanSignature(summary)
        val scannedIds = config.getScannedExamSummaryIds()
        if (sig in scannedIds) return 0

        val result = GeminiNotificationSummarizer.extractExamRegistrationDetails(
            apiKey = apiKey,
            modelId = config.getGeminiModelId(),
            summaryText = summary.summaryText,
            groupLabel = summary.groupSummary,
            referenceDate = LocalDate.now().toString(),
        )

        val extracted = result.getOrNull() ?: return 0
        val db = AppDatabase.getInstance(appContext)
        val existingKeys = db.detectedExamRegistrationDao()
            .getAllOnce()
            .map { dedupeKey(it.examName, it.examDate, it.deadlineDate) }
            .toMutableSet()

        val now = System.currentTimeMillis()
        val toInsert = mutableListOf<DetectedExamRegistrationEntity>()
        for (item in extracted) {
            val key = dedupeKey(item.examName, item.examDate, item.deadlineDate)
            if (existingKeys.add(key)) {
                toInsert.add(
                    DetectedExamRegistrationEntity(
                        id = "det_reg_${UUID.randomUUID()}",
                        examName = item.examName,
                        stream = item.stream,
                        examDate = item.examDate,
                        deadlineDate = item.deadlineDate,
                        details = item.details,
                        sourceGroup = item.sourceGroup.ifBlank { summary.groupSummary },
                        sourceSummaryId = summary.id,
                        isAddedToExams = false,
                        createdAt = now,
                    ),
                )
            }
        }

        if (toInsert.isNotEmpty()) {
            db.detectedExamRegistrationDao().insertAll(toInsert)
        }
        config.markExamSummaryScanned(sig)
        return toInsert.size
    }

    private fun dedupeKey(
        examName: String,
        examDate: String,
        deadlineDate: String,
    ): String {
        val normName = examName.lowercase(Locale.US).replace(Regex("""\s+"""), " ").trim()
        val normDate = examDate.ifBlank { deadlineDate }.lowercase(Locale.US).trim()
        return "$normName|$normDate"
    }
}
