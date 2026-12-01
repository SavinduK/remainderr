package com.example.notifications

import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.data.local.AcademicUpdateEntity
import com.example.data.local.AppDatabase
import com.example.data.local.SecureConfigStore
import com.example.data.local.TrackedUpdateRuleEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

data class SelectableAppOption(
    val appName: String,
    val packageName: String,
    val isInstalled: Boolean,
)

class AcademicNotificationListenerService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val processMutex = Mutex()

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val statusBarNotification = sbn ?: return
        val notification = statusBarNotification.notification ?: return
        val pkg = statusBarNotification.packageName ?: return

        if (pkg == packageName) return
        if (statusBarNotification.isOngoing) return
        if ((notification.flags and Notification.FLAG_ONGOING_EVENT) != 0) return
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return

        val extras = notification.extras ?: return
        val extracted = extractNotificationPayload(extras) ?: return
        val receivedAt = statusBarNotification.postTime.takeIf { it > 0L } ?: System.currentTimeMillis()

        serviceScope.launch {
            processMutex.withLock {
                val db = AppDatabase.getInstance(applicationContext)
                val config = SecureConfigStore(applicationContext)

                if (config.isAutoClearNotificationsMonthly()) {
                    val thirtyDaysAgo = System.currentTimeMillis() - THIRTY_DAYS_MILLIS
                    db.academicUpdateDao().deleteOlderThan(thirtyDaysAgo)
                    config.setLastNotificationsAutoClearedAt(System.currentTimeMillis())
                }

                val enabledRulesForPkg = db.trackedUpdateRuleDao().getAllOnce()
                    .filter { it.isEnabled && it.packageName.equals(pkg, ignoreCase = true) }

                if (enabledRulesForPkg.isEmpty()) return@withLock

                // 1. Check Tracked Group Rules
                val matchingGroupRule = enabledRulesForPkg
                    .filter { it.ruleType == TrackedUpdateRuleEntity.RULE_TYPE_GROUP }
                    .firstOrNull { rule ->
                        val needle = rule.groupName.trim()
                        needle.isNotEmpty() && extracted.titleCandidates.any { candidate ->
                            candidate.contains(needle, ignoreCase = true)
                        }
                    }

                if (matchingGroupRule != null) {
                    val recentGroupUpdates = db.academicUpdateDao()
                        .getRecentBySourceTypeOnce(TrackedUpdateRuleEntity.RULE_TYPE_GROUP, 200)
                    val isDup = NotificationDuplicateDetector.isDuplicate(
                        packageName = pkg,
                        sourceType = TrackedUpdateRuleEntity.RULE_TYPE_GROUP,
                        groupName = matchingGroupRule.groupName,
                        notificationTitle = extracted.primaryTitle,
                        body = extracted.body,
                        subText = extracted.subText,
                        recentUpdates = recentGroupUpdates,
                    )
                    if (!isDup) {
                        db.academicUpdateDao().insert(
                            AcademicUpdateEntity(
                                id = UUID.randomUUID().toString(),
                                ruleId = matchingGroupRule.id,
                                appName = matchingGroupRule.appName,
                                packageName = pkg,
                                groupName = matchingGroupRule.groupName,
                                notificationTitle = extracted.primaryTitle,
                                body = extracted.body,
                                subText = extracted.subText,
                                receivedAt = receivedAt,
                                isRead = false,
                                sourceType = TrackedUpdateRuleEntity.RULE_TYPE_GROUP,
                            ),
                        )
                    }
                }

                // 2. Check All-App-Messages Rules
                val matchingAppRule = enabledRulesForPkg
                    .firstOrNull { it.ruleType == TrackedUpdateRuleEntity.RULE_TYPE_APP }

                if (matchingAppRule != null) {
                    val recentAppUpdates = db.academicUpdateDao()
                        .getRecentBySourceTypeOnce(TrackedUpdateRuleEntity.RULE_TYPE_APP, 200)
                    val isDup = NotificationDuplicateDetector.isDuplicate(
                        packageName = pkg,
                        sourceType = TrackedUpdateRuleEntity.RULE_TYPE_APP,
                        groupName = "",
                        notificationTitle = extracted.primaryTitle,
                        body = extracted.body,
                        subText = extracted.subText,
                        recentUpdates = recentAppUpdates,
                    )
                    if (!isDup) {
                        db.academicUpdateDao().insert(
                            AcademicUpdateEntity(
                                id = UUID.randomUUID().toString(),
                                ruleId = matchingAppRule.id,
                                appName = matchingAppRule.appName,
                                packageName = pkg,
                                groupName = extracted.primaryTitle,
                                notificationTitle = extracted.primaryTitle,
                                body = extracted.body,
                                subText = extracted.subText,
                                receivedAt = receivedAt,
                                isRead = false,
                                sourceType = TrackedUpdateRuleEntity.RULE_TYPE_APP,
                            ),
                        )
                    }
                }
            }
        }
    }

    private data class ExtractedPayload(
        val primaryTitle: String,
        val titleCandidates: List<String>,
        val body: String,
        val subText: String,
    )

    private fun extractNotificationPayload(extras: Bundle): ExtractedPayload? {
        val conversationTitle = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()?.trim().orEmpty()
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val bigTitle = extras.getCharSequence(Notification.EXTRA_TITLE_BIG)?.toString()?.trim().orEmpty()
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim().orEmpty()

        val titleCandidates = listOf(conversationTitle, title, bigTitle, subText)
            .filter { it.isNotBlank() }
            .distinct()
        if (titleCandidates.isEmpty()) return null

        val primaryTitle = conversationTitle.ifBlank { title.ifBlank { bigTitle.ifBlank { subText } } }

        val messageBody = extractLatestMessagingStyleText(extras)
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val textLinesLast = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.lastOrNull()?.toString()?.trim().orEmpty()

        val body = when {
            !messageBody.isNullOrBlank() -> messageBody
            bigText.isNotBlank() -> bigText
            text.isNotBlank() -> text
            textLinesLast.isNotBlank() -> textLinesLast
            else -> ""
        }

        if (body.isBlank() && subText.isBlank()) return null
        if (isGenericNoiseBody(body)) return null

        val cleanedSubText = if (
            subText.isNotBlank() &&
            !subText.equals(primaryTitle, ignoreCase = true) &&
            !subText.equals(body, ignoreCase = true)
        ) {
            subText
        } else {
            ""
        }

        return ExtractedPayload(
            primaryTitle = primaryTitle,
            titleCandidates = titleCandidates,
            body = body.ifBlank { cleanedSubText },
            subText = cleanedSubText,
        )
    }

    @Suppress("DEPRECATION")
    private fun extractLatestMessagingStyleText(extras: Bundle): String? {
        val rawMessages = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            extras.getParcelableArray(Notification.EXTRA_MESSAGES, Bundle::class.java)
        } else {
            extras.getParcelableArray(Notification.EXTRA_MESSAGES)
        } ?: return null

        val lastBundle = rawMessages.lastOrNull() as? Bundle ?: return null
        val text = lastBundle.getCharSequence("text")?.toString()?.trim().orEmpty()
        val sender = lastBundle.getCharSequence("sender")?.toString()?.trim().orEmpty()
        return when {
            text.isBlank() -> null
            sender.isNotBlank() -> "$sender: $text"
            else -> text
        }
    }

    private fun isGenericNoiseBody(body: String): Boolean {
        val lower = body.trim().lowercase()
        if (lower.isBlank()) return false
        return lower == "checking for new messages" ||
            lower == "checking for messages" ||
            lower.startsWith("backup in progress") ||
            lower.startsWith("restoring messages") ||
            lower.matches(Regex("""\d+\s+new\s+messages?"""))
    }

    companion object {
        const val THIRTY_DAYS_MILLIS: Long = 30L * 24L * 60L * 60L * 1000L

        private val knownMessagingApps = listOf(
            "WhatsApp" to "com.whatsapp",
            "WhatsApp Business" to "com.whatsapp.w4b",
            "Telegram" to "org.telegram.messenger",
            "Discord" to "com.discord",
            "Slack" to "com.Slack",
            "Microsoft Teams" to "com.microsoft.teams",
            "Google Messages" to "com.google.android.apps.messaging",
            "Messenger" to "com.facebook.orca",
            "Viber" to "com.viber.voip",
            "LINE" to "jp.naver.line.android",
        )

        fun isNotificationAccessEnabled(context: Context): Boolean {
            val component = ComponentName(context, AcademicNotificationListenerService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                if (nm != null) {
                    val granted = runCatching { nm.isNotificationListenerAccessGranted(component) }.getOrNull()
                    if (granted == true) return true
                }
            }
            val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
                ?: return false
            val fullName = component.flattenToString()
            val shortName = component.flattenToShortString()
            return flat.split(':').any {
                it.equals(fullName, ignoreCase = true) || it.equals(shortName, ignoreCase = true)
            }
        }

        fun openNotificationAccessSettings(context: Context) {
            val component = ComponentName(context, AcademicNotificationListenerService::class.java)
            val detailIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).apply {
                    putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, component.flattenToString())
                }
            } else {
                null
            }
            val fallbackIntent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            val launchIntent = (detailIntent ?: fallbackIntent).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val started = runCatching { context.startActivity(launchIntent) }.isSuccess
            if (!started) {
                runCatching {
                    context.startActivity(
                        fallbackIntent.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) },
                    )
                }
            }
        }

        fun getSelectableApps(context: Context): List<SelectableAppOption> {
            val pm = context.packageManager
            val map = linkedMapOf<String, SelectableAppOption>()

            // 1. All installed launchable apps on the device (via <queries> MAIN + LAUNCHER)
            val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val launchable = runCatching {
                pm.queryIntentActivities(launcherIntent, PackageManager.MATCH_ALL)
            }.getOrDefault(emptyList())

            for (info in launchable) {
                val pkg = info.activityInfo?.packageName ?: continue
                if (pkg == context.packageName) continue
                if (!map.containsKey(pkg)) {
                    val label = info.loadLabel(pm).toString().trim().ifBlank { pkg }
                    map[pkg] = SelectableAppOption(
                        appName = label,
                        packageName = pkg,
                        isInstalled = true,
                    )
                }
            }

            // 2. Also check known messaging apps (ensures messaging presets appear even if uninstalled)
            for ((label, pkg) in knownMessagingApps) {
                if (!map.containsKey(pkg)) {
                    val appInfo = runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull()
                    val resolvedName = appInfo?.let { pm.getApplicationLabel(it).toString() } ?: label
                    map[pkg] = SelectableAppOption(
                        appName = resolvedName,
                        packageName = pkg,
                        isInstalled = appInfo != null,
                    )
                }
            }

            // 3. Also check share-sheet apps (ACTION_SEND text/plain)
            val shareIntent = Intent(Intent.ACTION_SEND).apply { type = "text/plain" }
            val resolved = runCatching {
                pm.queryIntentActivities(shareIntent, PackageManager.MATCH_DEFAULT_ONLY)
            }.getOrDefault(emptyList())

            for (info in resolved) {
                val pkg = info.activityInfo?.packageName ?: continue
                if (pkg == context.packageName) continue
                if (!map.containsKey(pkg)) {
                    val label = info.loadLabel(pm).toString().trim().ifBlank { pkg }
                    map[pkg] = SelectableAppOption(
                        appName = label,
                        packageName = pkg,
                        isInstalled = true,
                    )
                }
            }

            return map.values.sortedWith(
                compareByDescending<SelectableAppOption> { it.packageName == "com.whatsapp" }
                    .thenByDescending { it.packageName == "com.whatsapp.w4b" }
                    .thenByDescending { it.isInstalled }
                    .thenBy { it.appName.lowercase() },
            )
        }
    }
}
