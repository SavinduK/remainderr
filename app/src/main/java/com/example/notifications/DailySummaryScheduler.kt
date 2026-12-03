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
import com.example.data.local.TrackedUpdateRuleEntity
import com.example.widget.RemainderrWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

sealed interface DailySummaryOutcome {
    data class Created(val summary: AcademicSummaryEntity) : DailySummaryOutcome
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
    private val SIX_AM: LocalTime = LocalTime.of(6, 0)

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

        if (!forceManual) {
            // Only auto-generate at 6:00 AM or on the first open of that day after 6:00 AM
            if (nowZdt.toLocalTime().isBefore(SIX_AM)) {
                return@withLock DailySummaryOutcome.Skipped("Scheduled for 6:00 AM")
            }
            if (config.getLastDailyGeminiSummaryDate() == today.toString()) {
                return@withLock DailySummaryOutcome.AlreadyDoneToday
            }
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

        val windowStartMillis: Long
        val periodLabel: String
        val targetUpdates = if (forceManual) {
            val todayStart = today.atStartOfDay(zone).toInstant().toEpochMilli()
            val todayItems = allGroupUpdates.filter { it.receivedAt in todayStart..nowMillis }
            if (todayItems.isNotEmpty()) {
                windowStartMillis = todayStart
                periodLabel = "${today.format(DateTimeFormatter.ofPattern("MMM d", Locale.US))} (Today)"
                todayItems
            } else {
                val rolling24h = nowMillis - 24L * 60L * 60L * 1000L
                windowStartMillis = rolling24h
                periodLabel = "Last 24 hours"
                allGroupUpdates.filter { it.receivedAt in rolling24h..nowMillis }
            }
        } else {
            // Auto 6:00 AM / first-open digest covers the past day up to now (yesterday 00:00 -> now)
            val yesterdayStart = today.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            windowStartMillis = yesterdayStart
            periodLabel = today.minusDays(1).format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US))
            allGroupUpdates.filter { it.receivedAt in yesterdayStart..nowMillis }
        }

        if (targetUpdates.isEmpty()) {
            return@withLock DailySummaryOutcome.Skipped(
                if (forceManual) {
                    "No tracked group notifications from the past 24 hours to summarize."
                } else {
                    "No tracked group notifications to summarize today."
                },
            )
        }

        val modelId = config.getGeminiModelId()
        val result = GeminiNotificationSummarizer.summarizeDailyNotifications(
            apiKey = apiKey,
            modelId = modelId,
            periodLabel = periodLabel,
            updates = targetUpdates,
            zone = zone,
        )

        return@withLock result.fold(
            onSuccess = { summaryText ->
                val groups = targetUpdates.map { it.groupName.trim() }
                    .filter { it.isNotBlank() }
                    .distinctBy { it.lowercase(Locale.US) }
                val groupLabel = if (groups.isEmpty()) "Tracked Groups" else groups.joinToString(", ")

                val summaryId = if (forceManual) {
                    "gemini_${today}_${nowMillis}_${UUID.randomUUID().toString().take(4)}"
                } else {
                    "daily_gemini_$today"
                }

                val entity = AcademicSummaryEntity(
                    id = summaryId,
                    windowStartMillis = windowStartMillis,
                    windowEndMillis = nowMillis,
                    groupSummary = groupLabel,
                    messageCount = targetUpdates.size,
                    summaryText = summaryText,
                    isManual = forceManual,
                    createdAt = nowMillis,
                )
                db.academicSummaryDao().insert(entity)
                if (!forceManual) {
                    config.setLastDailyGeminiSummaryDate(today.toString())
                }
                runCatching {
                    ExamRegistrationDetector.scanSummary(appContext, entity)
                }
                runCatching {
                    RemainderrWidget().updateAll(appContext)
                }
                DailySummaryOutcome.Created(entity)
            },
            onFailure = { err ->
                DailySummaryOutcome.Error(err.message ?: "Failed to generate Gemini summary.")
            },
        )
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
