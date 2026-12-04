package com.example.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.updateAll
import com.example.data.local.AppDatabase
import com.example.data.local.ScheduledAiRequestEntity
import com.example.data.local.ScheduledAiResultEntity
import com.example.data.local.SecureConfigStore
import com.example.widget.RemainderrWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import java.util.UUID

object ScheduledAiScheduler {

    private const val REQUEST_CODE_SCHEDULED_AI = 6002
    const val ACTION_CHECK_SCHEDULED_AI = "com.example.notifications.ACTION_CHECK_SCHEDULED_AI"

    fun scheduleDailyCheck(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val zone = ZoneId.systemDefault()
        val now = ZonedDateTime.now(zone)
        var nextCheck = now.toLocalDate().atTime(9, 0).atZone(zone)
        if (!now.isBefore(nextCheck)) {
            nextCheck = nextCheck.plusDays(1)
        }

        val intent = Intent(context, ScheduledAiReceiver::class.java).apply {
            action = ACTION_CHECK_SCHEDULED_AI
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_SCHEDULED_AI,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        runCatching {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                nextCheck.toInstant().toEpochMilli(),
                pendingIntent,
            )
        }
    }
}

object ScheduledAiCoordinator {

    private val runMutex = Mutex()
    private val weekDateFmt = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)

    fun weekLabelFor(millis: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val date = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
        val weekStart = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        return "Week of ${weekStart.format(weekDateFmt)}"
    }

    fun nextRunMillisFor(
        frequency: String,
        fromMillis: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Long {
        val zdt = Instant.ofEpochMilli(fromMillis).atZone(zone)
        val nextZdt = if (frequency == ScheduledAiRequestEntity.FREQ_MONTHLY) {
            zdt.plusDays(30)
        } else {
            zdt.plusDays(7)
        }
        return nextZdt.toInstant().toEpochMilli()
    }

    suspend fun runDueRequestsIfNeeded(context: Context): Int = runMutex.withLock {
        val appContext = context.applicationContext
        val config = SecureConfigStore(appContext)
        val apiKey = config.getGeminiApiKey()
        if (apiKey.isBlank()) return@withLock 0

        val db = AppDatabase.getInstance(appContext)
        val zone = ZoneId.systemDefault()
        val nowMillis = System.currentTimeMillis()

        val recentRuns = config.getScheduledAiRunTimestampsLast7Days(nowMillis)
        var remainingBudget = (SecureConfigStore.MAX_SCHEDULED_AI_RUNS_PER_WEEK - recentRuns.size)
            .coerceAtLeast(0)
        if (remainingBudget == 0) return@withLock 0

        val dueRequests = db.scheduledAiRequestDao()
            .getAllOnce()
            .filter { it.isEnabled && it.nextRunAt <= nowMillis }
            .sortedBy { it.nextRunAt }
            .take(minOf(2, remainingBudget))

        if (dueRequests.isEmpty()) return@withLock 0

        val modelId = config.getGeminiModelId()
        val todayStr = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate().toString()
        var completedCount = 0

        for (req in dueRequests) {
            if (remainingBudget <= 0) break
            val freqLabel = if (req.frequency == ScheduledAiRequestEntity.FREQ_MONTHLY) "Monthly" else "Weekly"
            val result = GeminiNotificationSummarizer.runScheduledSearch(
                apiKey = apiKey,
                modelId = modelId,
                queryPrompt = req.queryPrompt,
                frequencyLabel = freqLabel,
                currentDate = todayStr,
            )
            result.onSuccess { summaryText ->
                val finishedAt = System.currentTimeMillis()
                val nextRun = nextRunMillisFor(req.frequency, finishedAt, zone)
                val entity = ScheduledAiResultEntity(
                    id = "sched_res_${UUID.randomUUID()}",
                    requestId = req.id,
                    queryPrompt = req.queryPrompt,
                    frequency = req.frequency,
                    weekLabel = weekLabelFor(finishedAt, zone),
                    summaryText = summaryText,
                    modelId = modelId,
                    createdAt = finishedAt,
                )
                db.scheduledAiResultDao().insert(entity)
                db.scheduledAiRequestDao().updateRunSchedule(req.id, finishedAt, nextRun)
                config.recordScheduledAiRunTimestamp(finishedAt)
                remainingBudget -= 1
                completedCount += 1
            }
        }
        if (completedCount > 0) {
            runCatching { RemainderrWidget().updateAll(appContext) }
        }
        completedCount
    }

    suspend fun runSingleRequestNow(
        context: Context,
        requestId: String,
    ): Result<ScheduledAiResultEntity> = runMutex.withLock {
        val appContext = context.applicationContext
        val config = SecureConfigStore(appContext)
        val apiKey = config.getGeminiApiKey()
        if (apiKey.isBlank()) {
            return@withLock Result.failure(IllegalStateException("Save a Gemini API key in AI Config first."))
        }

        val nowMillis = System.currentTimeMillis()
        val recentRuns = config.getScheduledAiRunTimestampsLast7Days(nowMillis)
        if (recentRuns.size >= SecureConfigStore.MAX_SCHEDULED_AI_RUNS_PER_WEEK) {
            return@withLock Result.failure(
                IllegalStateException(
                    "Weekly AI limit reached (${SecureConfigStore.MAX_SCHEDULED_AI_RUNS_PER_WEEK} runs per 7 days) to protect quota.",
                ),
            )
        }

        val db = AppDatabase.getInstance(appContext)
        val req = db.scheduledAiRequestDao().getAllOnce().firstOrNull { it.id == requestId }
            ?: return@withLock Result.failure(IllegalStateException("Scheduled request not found."))

        if (req.lastRunAt > 0L && nowMillis - req.lastRunAt < 60_000L) {
            return@withLock Result.failure(
                IllegalStateException("Wait a minute before re-running the same request."),
            )
        }

        val zone = ZoneId.systemDefault()
        val modelId = config.getGeminiModelId()
        val freqLabel = if (req.frequency == ScheduledAiRequestEntity.FREQ_MONTHLY) "Monthly" else "Weekly"
        val todayStr = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate().toString()

        val result = GeminiNotificationSummarizer.runScheduledSearch(
            apiKey = apiKey,
            modelId = modelId,
            queryPrompt = req.queryPrompt,
            frequencyLabel = freqLabel,
            currentDate = todayStr,
        )

        return@withLock result.map { summaryText ->
            val finishedAt = System.currentTimeMillis()
            val nextRun = nextRunMillisFor(req.frequency, finishedAt, zone)
            val entity = ScheduledAiResultEntity(
                id = "sched_res_${UUID.randomUUID()}",
                requestId = req.id,
                queryPrompt = req.queryPrompt,
                frequency = req.frequency,
                weekLabel = weekLabelFor(finishedAt, zone),
                summaryText = summaryText,
                modelId = modelId,
                createdAt = finishedAt,
            )
            db.scheduledAiResultDao().insert(entity)
            db.scheduledAiRequestDao().updateRunSchedule(req.id, finishedAt, nextRun)
            config.recordScheduledAiRunTimestamp(finishedAt)
            runCatching { RemainderrWidget().updateAll(appContext) }
            entity
        }
    }
}

class ScheduledAiReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action.orEmpty()
        ScheduledAiScheduler.scheduleDailyCheck(context)

        if (action == ScheduledAiScheduler.ACTION_CHECK_SCHEDULED_AI ||
            action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_TIME_CHANGED ||
            action == Intent.ACTION_TIMEZONE_CHANGED
        ) {
            val pendingResult = goAsync()
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                try {
                    ScheduledAiCoordinator.runDueRequestsIfNeeded(context)
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }
}
