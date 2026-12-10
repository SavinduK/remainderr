package com.example.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.local.AppDatabase
import com.example.data.local.EmailBatchSummaryEntity
import com.example.data.local.SecureConfigStore
import com.example.data.local.SyncTombstoneStore
import com.example.data.local.TrackedEmailMessageEntity
import com.example.widget.RemainderrWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

object MorningDigestScheduler {

    private const val REQUEST_CODE_DAILY_7AM = 6003
    const val ACTION_MORNING_DIGEST_7AM = "com.example.notifications.ACTION_MORNING_DIGEST_7AM"

    fun scheduleNext7Am(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val zone = ZoneId.systemDefault()
        val now = ZonedDateTime.now(zone)
        var next7Am = now.toLocalDate().atTime(7, 0).atZone(zone)
        if (!now.isBefore(next7Am)) {
            next7Am = next7Am.plusDays(1)
        }

        val intent = Intent(context, MorningDigestReceiver::class.java).apply {
            action = ACTION_MORNING_DIGEST_7AM
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_DAILY_7AM,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        runCatching {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                next7Am.toInstant().toEpochMilli(),
                pendingIntent,
            )
        }
    }
}

object MorningDigestCoordinator {

    private const val CHANNEL_ID = "remainderr_morning_digest"
    private const val NOTIFICATION_ID = 7001
    private val digestMutex = Mutex()
    private val DATE_FMT = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.US)

    suspend fun sendMorningDigestIfNeeded(context: Context): Boolean = digestMutex.withLock {
        val appContext = context.applicationContext
        if (!canPostNotifications(appContext)) return@withLock false

        val config = SecureConfigStore(appContext)
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        if (config.getLastMorningDigestDate() == today.toString()) {
            return@withLock false
        }

        val yesterday = today.minusDays(1)
        val yesterdayLabel = yesterday.format(DATE_FMT)
        val db = AppDatabase.getInstance(appContext)

        // Ensure yesterday's WhatsApp notifications are summarized if Gemini is configured
        runCatching {
            DailySummaryCoordinator.generateDailySummaryIfNeeded(
                context = appContext,
                forceManual = false,
            )
        }

        val whatsappSummary = db.academicSummaryDao()
            .getAllOnce()
            .firstOrNull { it.id == "daily_gemini_$yesterday" }
            ?.summaryText
            ?.trim()
            .orEmpty()
            .ifBlank { "No WhatsApp updates from $yesterdayLabel." }

        val emailSummary = resolveYesterdayEmailSummary(
            appContext = appContext,
            db = db,
            config = config,
            yesterday = yesterday,
            yesterdayLabel = yesterdayLabel,
            zone = zone,
        ).ifBlank { "No email updates from $yesterdayLabel." }

        val fullBody = buildString {
            append("WhatsApp Summary\n")
            append(whatsappSummary)
            append("\n\nEmail Summary\n")
            append(emailSummary)
        }

        ensureNotificationChannel(appContext)

        val openIntent = RemainderrWidget.buildOpenAppIntent(
            context = appContext,
            destination = RemainderrWidget.DEST_MSG_SUMMARIES,
        )
        val contentIntent = PendingIntent.getActivity(
            appContext,
            NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val previewLine = (whatsappSummary.lines().firstOrNull { it.isNotBlank() } ?: emailSummary)
            .removePrefix("•")
            .trim()
            .take(90)

        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_digest)
            .setContentTitle("Yesterday's Recap • $yesterdayLabel")
            .setContentText(previewLine)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .setBigContentTitle("Yesterday's Recap • $yesterdayLabel")
                    .bigText(fullBody),
            )
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()

        val posted = runCatching {
            NotificationManagerCompat.from(appContext).notify(NOTIFICATION_ID, notification)
            true
        }.getOrDefault(false)

        if (posted) {
            config.setLastMorningDigestDate(today.toString())
        }
        posted
    }

    private suspend fun resolveYesterdayEmailSummary(
        appContext: Context,
        db: AppDatabase,
        config: SecureConfigStore,
        yesterday: LocalDate,
        yesterdayLabel: String,
        zone: ZoneId,
    ): String {
        val existingSummaries = db.emailBatchSummaryDao().getAllOnce()
        val directDaySummary = existingSummaries.firstOrNull { it.id == "email_day_$yesterday" }
        if (directDaySummary != null && directDaySummary.summaryText.isNotBlank()) {
            return directDaySummary.summaryText.trim()
        }

        val allEmails = db.trackedEmailMessageDao().getAllOnce()
        val enabledAccounts = config.getGmailAccounts()
            .filter { it.isEnabled }
            .map { it.email.trim().lowercase(Locale.US) }
            .toSet()
        val enabledRules = db.trackedEmailRuleDao().getAllOnce()
            .filter { it.isEnabled }
            .map { it.emailAddress.trim().lowercase(Locale.US) }
            .toSet()
        val enabledEmails = if (enabledRules.isNotEmpty()) enabledRules else enabledAccounts

        val yesterdayEmails = allEmails.filter { mail ->
            val mailDate = Instant.ofEpochMilli(mail.receivedAt).atZone(zone).toLocalDate()
            if (mailDate != yesterday) return@filter false
            if (enabledEmails.isEmpty()) return@filter true
            val ruleMatch = mail.ruleEmail.lowercase(Locale.US) in enabledEmails
            val senderLower = mail.sender.lowercase(Locale.US)
            val recipientLower = mail.recipient.lowercase(Locale.US)
            val accountPrefixMatch = enabledAccounts.any { acct -> mail.id.startsWith("${acct}_") }
            val senderOrRecipientMatch = enabledEmails.any { tracked ->
                senderLower.contains(tracked) || recipientLower.contains(tracked)
            }
            if (enabledRules.isNotEmpty()) {
                ruleMatch || senderOrRecipientMatch
            } else {
                ruleMatch || accountPrefixMatch || senderOrRecipientMatch
            }
        }.sortedByDescending { it.receivedAt }

        if (yesterdayEmails.isEmpty()) {
            val archiveLines = extractYesterdayLinesFromArchive(existingSummaries, yesterdayLabel)
            return archiveLines.joinToString("\n")
        }

        val apiKey = config.getGeminiApiKey().trim()
        if (apiKey.isNotBlank()) {
            val modelId = config.getGeminiModelId()
            val aiResult = GeminiNotificationSummarizer.summarizeDailyEmails(
                apiKey = apiKey,
                modelId = modelId,
                dateLabel = yesterdayLabel,
                emails = yesterdayEmails,
                zone = zone,
            )
            val summaryText = aiResult.getOrNull()?.trim().orEmpty()
            if (summaryText.isNotBlank()) {
                val dayStartMillis = yesterday.atStartOfDay(zone).toInstant().toEpochMilli()
                val dayEndMillis = yesterday.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1L
                val trackedLabel = yesterdayEmails.map { it.ruleEmail.trim() }
                    .filter { it.isNotBlank() }
                    .distinct()
                    .take(3)
                    .joinToString(", ")
                val now = System.currentTimeMillis()
                val summaryId = "email_day_$yesterday"
                db.emailBatchSummaryDao().insert(
                    EmailBatchSummaryEntity(
                        id = summaryId,
                        batchStartMillis = dayStartMillis,
                        batchEndMillis = dayEndMillis,
                        trackedEmailsLabel = trackedLabel,
                        emailCount = yesterdayEmails.size,
                        summaryText = summaryText,
                        modelId = modelId,
                        createdAt = now,
                    ),
                )
                SyncTombstoneStore(appContext).recordRevival(
                    SyncTombstoneStore.BUCKET_EMAIL_SUMMARIES,
                    summaryId,
                )
                yesterdayEmails.map { it.id }.chunked(200).forEach { chunk ->
                    db.trackedEmailMessageDao().markSummarized(chunk)
                }
                return summaryText
            }
        }

        val archiveLines = extractYesterdayLinesFromArchive(existingSummaries, yesterdayLabel)
        if (archiveLines.isNotEmpty()) {
            return archiveLines.joinToString("\n")
        }

        return formatFallbackEmailBullets(yesterdayEmails)
    }

    private fun extractYesterdayLinesFromArchive(
        summaries: List<EmailBatchSummaryEntity>,
        yesterdayLabel: String,
    ): List<String> {
        val archive = summaries.firstOrNull { it.id == "email_old_archive" } ?: return emptyList()
        return archive.summaryText.lines()
            .map { it.trim() }
            .filter { it.contains(yesterdayLabel, ignoreCase = true) }
    }

    private fun formatFallbackEmailBullets(emails: List<TrackedEmailMessageEntity>): String {
        return emails.take(5).joinToString("\n") { mail ->
            val sender = mail.sender.substringBefore("<").trim().ifBlank { mail.ruleEmail }
            "• $sender: ${mail.subject.take(80)}"
        }
    }

    private fun canPostNotifications(context: Context): Boolean {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            val existing = manager.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Morning Digest (7 AM)",
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply {
                    description = "Daily 7 AM notification summarizing yesterday's WhatsApp and email updates"
                }
                manager.createNotificationChannel(channel)
            }
        }
    }
}

class MorningDigestReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action.orEmpty()
        MorningDigestScheduler.scheduleNext7Am(context)

        if (action == MorningDigestScheduler.ACTION_MORNING_DIGEST_7AM) {
            val pendingResult = goAsync()
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                try {
                    MorningDigestCoordinator.sendMorningDigestIfNeeded(context)
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }
}
