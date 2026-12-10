package com.example.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.updateAll
import com.example.data.local.AcademicSummaryEntity
import com.example.data.local.AppDatabase
import com.example.data.local.SecureConfigStore
import com.example.data.local.SyncTombstoneStore
import com.example.data.local.TrackedUpdateRuleEntity
import com.example.widget.RemainderrWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

sealed interface DailySummaryOutcome {
    data class Created(
        val summary: AcademicSummaryEntity,
        val updatedDaysCount: Int = 1,
    ) : DailySummaryOutcome
    data object AlreadyDoneToday : DailySummaryOutcome
    data class Skipped(val reason: String) : DailySummaryOutcome
    data class Error(val message: String) : DailySummaryOutcome
}

object DailySummaryScheduler {

    private const val REQUEST_CODE_DAILY_6AM = 6001
    const val ACTION_DAILY_SUMMARY_6AM = "com.example.notifications.ACTION_DAILY_SUMMARY_6AM"

    fun scheduleNext6Am(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val zone = ZoneId.systemDefault()
        val now = ZonedDateTime.now(zone)
        var next6Am = now.toLocalDate().atTime(6, 0).atZone(zone)
        if (!now.isBefore(next6Am)) {
            next6Am = next6Am.plusDays(1)
        }

        val intent = Intent(context, DailySummaryReceiver::class.java).apply {
            action = ACTION_DAILY_SUMMARY_6AM
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_DAILY_6AM,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        runCatching {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                next6Am.toInstant().toEpochMilli(),
                pendingIntent,
            )
        }
    }
}

object DailySummaryCoordinator {

    private val summaryMutex = Mutex()
    private val DATE_FMT = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.US)

    suspend fun generateDailySummaryIfNeeded(
        context: Context,
        forceManual: Boolean,
    ): DailySummaryOutcome = summaryMutex.withLock {
        val appContext = context.applicationContext
        val db = AppDatabase.getInstance(appContext)
        val config = SecureConfigStore(appContext)
        val zone = ZoneId.systemDefault()
        val nowZdt = ZonedDateTime.now(zone)
        val today = nowZdt.toLocalDate()
        val nowMillis = nowZdt.toInstant().toEpochMilli()

        if (config.isAutoClearNotificationsMonthly()) {
            val cutoff = nowMillis - AcademicNotificationListenerService.THIRTY_DAYS_MILLIS
            db.academicUpdateDao().deleteOlderThan(cutoff)
            config.setLastNotificationsAutoClearedAt(nowMillis)
        }

        val apiKey = config.getGeminiApiKey()
        if (apiKey.isBlank()) {
            return@withLock if (forceManual) {
                DailySummaryOutcome.Error("Add your Gemini API key in Settings to generate AI summaries.")
            } else {
                DailySummaryOutcome.Skipped("Gemini API key not set")
            }
        }

        val allGroupUpdates = db.academicUpdateDao()
            .getAllBySourceTypeOnce(TrackedUpdateRuleEntity.RULE_TYPE_GROUP)

        val needsV2Migration = !config.isDailyMsgSummaryV2Migrated()
        val needsV3Refresh = !config.isDailyMsgSummaryV3Migrated()
        if (allGroupUpdates.isEmpty()) {
            if (needsV2Migration) {
                cleanupLegacyAiSummaries(appContext, db, keepCanonicalDaily = false)
                config.clearDismissedMsgSummaryDays()
                config.setDailyMsgSummaryV2Migrated(true)
            }
            if (needsV3Refresh) {
                config.setDailyMsgSummaryV3Migrated(true)
            }
            return@withLock DailySummaryOutcome.Skipped("No tracked group messages to summarize.")
        }

        if (needsV2Migration) {
            config.clearDismissedMsgSummaryDays()
        }

        val groupedByDay = allGroupUpdates.groupBy { item ->
            Instant.ofEpochMilli(item.receivedAt).atZone(zone).toLocalDate()
        }.toSortedMap(compareByDescending { it })

        val existingSummaries = db.academicSummaryDao().getAllOnce().associateBy { it.id }
        val dismissedDays = config.getDismissedMsgSummaryDays()
        val modelId = config.getGeminiModelId()

        var latestCreated: AcademicSummaryEntity? = null
        var updatedDaysCount = 0
        var firstError: String? = null

        for ((day, dayUpdates) in groupedByDay) {
            val summaryId = "daily_gemini_$day"
            val existing = existingSummaries[summaryId]
            val latestMsgAt = dayUpdates.maxOf { it.receivedAt }
            val dismissedAt = dismissedDays[day.toString()]

            val shouldGenerate = when {
                needsV2Migration -> true
                existing == null -> forceManual || dismissedAt == null || latestMsgAt > dismissedAt
                needsV3Refresh -> true
                else -> dayUpdates.size != existing.messageCount || latestMsgAt > existing.createdAt
            }
            if (!shouldGenerate) continue

            val dayStartMillis = day.atStartOfDay(zone).toInstant().toEpochMilli()
            val dayEndMillis = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1L
            val dateLabel = day.format(DATE_FMT)
            val runStartedAt = System.currentTimeMillis()

            val result = GeminiNotificationSummarizer.summarizeDailyNotifications(
                apiKey = apiKey,
                modelId = modelId,
                periodLabel = dateLabel,
                updates = dayUpdates,
                zone = zone,
            )

            val summaryText = result.getOrElse { err ->
                firstError = err.message ?: "Failed to generate Gemini summary."
                break
            }

            val groups = dayUpdates.map { it.groupName.trim() }
                .filter { it.isNotBlank() }
                .distinctBy { it.lowercase(Locale.US) }
            val groupLabel = if (groups.isEmpty()) "Tracked Groups" else groups.joinToString(", ")

            val entity = AcademicSummaryEntity(
                id = summaryId,
                windowStartMillis = dayStartMillis,
                windowEndMillis = dayEndMillis,
                groupSummary = groupLabel,
                messageCount = dayUpdates.size,
                summaryText = summaryText,
                isManual = false,
                createdAt = runStartedAt,
            )
            db.academicSummaryDao().insert(entity)
            SyncTombstoneStore(appContext).recordRevival(
                SyncTombstoneStore.BUCKET_ACADEMIC_SUMMARIES,
                entity.id,
            )
            runCatching {
                ExamRegistrationDetector.scanSummary(appContext, entity)
            }
            latestCreated = entity
            updatedDaysCount++
        }

        if (firstError != null && updatedDaysCount == 0) {
            return@withLock DailySummaryOutcome.Error(firstError)
        }

        if (needsV2Migration && firstError == null) {
            cleanupLegacyAiSummaries(appContext, db, keepCanonicalDaily = true)
            config.setDailyMsgSummaryV2Migrated(true)
        }
        if (needsV3Refresh && firstError == null) {
            config.setDailyMsgSummaryV3Migrated(true)
        }

        if (updatedDaysCount > 0 && latestCreated != null) {
            config.setLastDailyGeminiSummaryDate(today.toString())
            runCatching {
                RemainderrWidget().updateAll(appContext)
            }
            return@withLock DailySummaryOutcome.Created(
                summary = latestCreated,
                updatedDaysCount = updatedDaysCount,
            )
        }

        return@withLock if (forceManual) {
            DailySummaryOutcome.Skipped("All daily message summaries are already up to date.")
        } else {
            DailySummaryOutcome.AlreadyDoneToday
        }
    }

    private suspend fun cleanupLegacyAiSummaries(
        appContext: Context,
        db: AppDatabase,
        keepCanonicalDaily: Boolean,
    ) {
        val tombstoneStore = SyncTombstoneStore(appContext)
        val all = db.academicSummaryDao().getAllOnce()
        for (item in all) {
            val isManual = item.id.startsWith("manual_")
            val isCanonicalDaily = item.id.startsWith("daily_gemini_")
            if (!isManual && !(keepCanonicalDaily && isCanonicalDaily)) {
                db.academicSummaryDao().deleteById(item.id)
                tombstoneStore.recordDeletion(
                    SyncTombstoneStore.BUCKET_ACADEMIC_SUMMARIES,
                    item.id,
                )
            }
        }
    }
}

class DailySummaryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action.orEmpty()
        DailySummaryScheduler.scheduleNext6Am(context)

        if (action == DailySummaryScheduler.ACTION_DAILY_SUMMARY_6AM ||
            action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_TIME_CHANGED ||
            action == Intent.ACTION_TIMEZONE_CHANGED
        ) {
            val pendingResult = goAsync()
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                try {
                    DailySummaryCoordinator.generateDailySummaryIfNeeded(
                        context = context,
                        forceManual = false,
                    )
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }
}
