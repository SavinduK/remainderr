package com.example.widget

import android.Manifest
import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

data class AppUsageItem(
    val packageName: String,
    val appName: String,
    val durationMillis: Long,
    val colorInt: Int,
    val sessionCount: Int = 0,
)

data class AppUsageSnapshot(
    val hasPermission: Boolean = false,
    val totalMillis: Long = 0L,
    val items: List<AppUsageItem> = emptyList(),
    val topSlicesForChart: List<AppUsageItem> = emptyList(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
)

data class DailyAppUsageResult(
    val dayIso: String,
    val hasPermission: Boolean = false,
    val totalMillis: Long = 0L,
    val items: List<AppUsageItem> = emptyList(),
    val topSlicesForChart: List<AppUsageItem> = emptyList(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
)

object AppUsageStatsHelper {

    val CHART_COLORS = intArrayOf(
        Color.parseColor("#3A86FF"), // Electric Blue
        Color.parseColor("#10B981"), // Emerald
        Color.parseColor("#F59E0B"), // Amber
        Color.parseColor("#8B5CF6"), // Violet
        Color.parseColor("#F43F5E"), // Rose
        Color.parseColor("#06B6D4"), // Cyan
        Color.parseColor("#EC4899"), // Pink
        Color.parseColor("#14B8A6"), // Teal
    )

    val OTHER_SLICE_COLOR = Color.parseColor("#64748B")
    const val COMPACT_UNDER_15M_PACKAGE = "_under_15m_"
    const val UNDER_15M_THRESHOLD_MILLIS = 15L * 60L * 1000L
    private const val PRE_MIDNIGHT_LOOKBACK_MILLIS = 12L * 60L * 60L * 1000L
    private const val MAX_UNCLOSED_LIVE_SESSION_MILLIS = 4L * 60L * 60L * 1000L
    private const val MAX_UNCLOSED_PAST_SESSION_MILLIS = 30L * 60L * 1000L
    private const val MIN_DISPLAY_DURATION_MILLIS = 1_000L
    private const val EVENT_KEYGUARD_SHOWN = 17
    private const val EVENT_MOVE_TO_FOREGROUND = 1
    private const val EVENT_MOVE_TO_BACKGROUND = 2

    fun hasUsageStatsPermission(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
            ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName,
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName,
            )
        }
        return if (mode == AppOpsManager.MODE_DEFAULT) {
            context.checkCallingOrSelfPermission(Manifest.permission.PACKAGE_USAGE_STATS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            mode == AppOpsManager.MODE_ALLOWED
        }
    }

    fun buildUsageAccessSettingsIntent(context: Context): Intent {
        val pm = context.packageManager
        val pkgSpecific = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (pkgSpecific.resolveActivity(pm) != null) {
            return pkgSpecific
        }
        return Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun formatDurationShort(millis: Long): String {
        if (millis <= 0L) return "0m"
        val totalSeconds = millis / 1000L
        if (totalSeconds < 60L) return "<1m"
        val totalMinutes = totalSeconds / 60L
        val hours = totalMinutes / 60L
        val mins = totalMinutes % 60L
        return when {
            hours > 0 && mins > 0 -> "${hours}h ${mins}m"
            hours > 0 -> "${hours}h"
            else -> "${mins}m"
        }
    }

    fun formatDurationDetailed(millis: Long): String {
        if (millis <= 0L) return "0m"
        val totalSeconds = millis / 1000L
        if (totalSeconds < 60L) return "${totalSeconds}s"
        val totalMinutes = totalSeconds / 60L
        val hours = totalMinutes / 60L
        val mins = totalMinutes % 60L
        val secs = totalSeconds % 60L
        return when {
            hours > 0 && mins > 0 -> "${hours}h ${mins}m"
            hours > 0 -> "${hours}h"
            totalMinutes < 5L && secs > 0L -> "${mins}m ${secs}s"
            else -> "${mins}m"
        }
    }

    fun colorForIndex(index: Int): Int = CHART_COLORS[index % CHART_COLORS.size]

    fun colorForPackage(packageName: String): Int {
        val idx = (packageName.hashCode() and Int.MAX_VALUE) % CHART_COLORS.size
        return CHART_COLORS[idx]
    }

    fun compressUnder15mItems(items: List<AppUsageItem>): List<AppUsageItem> {
        if (items.isEmpty()) return emptyList()
        val major = mutableListOf<AppUsageItem>()
        val minorNames = linkedMapOf<String, String>()
        var minorDuration = 0L
        var minorSessions = 0

        items.forEach { item ->
            if (item.durationMillis <= 0L) return@forEach
            val isSub15m = item.packageName == COMPACT_UNDER_15M_PACKAGE ||
                item.durationMillis < UNDER_15M_THRESHOLD_MILLIS
            if (isSub15m) {
                minorDuration += item.durationMillis
                minorSessions += item.sessionCount
                if (item.packageName == COMPACT_UNDER_15M_PACKAGE) {
                    item.appName.split(",")
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .forEach { name ->
                            minorNames.putIfAbsent(name.lowercase(), name)
                        }
                } else {
                    val clean = item.appName.trim()
                    if (clean.isNotEmpty()) {
                        minorNames.putIfAbsent(clean.lowercase(), clean)
                    }
                }
            } else {
                major.add(item)
            }
        }

        val sortedMajor = major
            .sortedByDescending { it.durationMillis }
            .mapIndexed { idx, item -> item.copy(colorInt = colorForIndex(idx)) }

        if (minorDuration <= 0L) return sortedMajor

        val compressedItem = AppUsageItem(
            packageName = COMPACT_UNDER_15M_PACKAGE,
            appName = minorNames.values.joinToString(", ").ifBlank { "Other Apps" },
            durationMillis = minorDuration,
            colorInt = OTHER_SLICE_COLOR,
            sessionCount = minorSessions,
        )
        return (sortedMajor + compressedItem).sortedByDescending { it.durationMillis }
    }

    fun buildTopSlices(items: List<AppUsageItem>, maxSlices: Int = 5): List<AppUsageItem> {
        val displayNormalized = items.map { item ->
            if (item.packageName == COMPACT_UNDER_15M_PACKAGE) {
                item.copy(appName = "Apps <15m", colorInt = OTHER_SLICE_COLOR)
            } else {
                item
            }
        }
        if (displayNormalized.size <= maxSlices) return displayNormalized
        val top = displayNormalized.take(maxSlices)
        val otherMillis = displayNormalized.drop(maxSlices).sumOf { it.durationMillis }
        val otherSessions = displayNormalized.drop(maxSlices).sumOf { it.sessionCount }
        return if (otherMillis > 0L) {
            top + AppUsageItem(
                packageName = "_other_",
                appName = "Other",
                durationMillis = otherMillis,
                colorInt = OTHER_SLICE_COLOR,
                sessionCount = otherSessions,
            )
        } else {
            top
        }
    }

    fun loadTodayAppUsage(context: Context): AppUsageSnapshot {
        val today = LocalDate.now(ZoneId.systemDefault())
        val result = loadAppUsageForDate(context, today)
        return AppUsageSnapshot(
            hasPermission = result.hasPermission,
            totalMillis = result.totalMillis,
            items = result.items,
            topSlicesForChart = result.topSlicesForChart,
            updatedAtMillis = result.updatedAtMillis,
        )
    }

    fun loadRecentDaysUsage(
        context: Context,
        daysBack: Int = 7,
    ): Map<LocalDate, DailyAppUsageResult> {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val clampedDays = daysBack.coerceIn(1, 14)
        val results = linkedMapOf<LocalDate, DailyAppUsageResult>()
        if (!hasUsageStatsPermission(context)) {
            return results
        }
        for (offset in 0 until clampedDays) {
            val targetDate = today.minusDays(offset.toLong())
            results[targetDate] = loadAppUsageForDate(context, targetDate)
        }
        return results
    }

    /**
     * Improved daily usage calculator for any target [LocalDate]:
     * 1. Queries UsageEvents starting 12 hours before midnight so apps opened before
     *    00:00 and closed after midnight are accurately clamped to [dayStartMillis, dayEndMillis].
     * 2. Tracks active Activity components per package so multi-activity transitions inside the
     *    same app never prematurely drop foreground time, while still clamping overlapping periods.
     * 3. Closes all open foreground sessions on SCREEN_NON_INTERACTIVE, KEYGUARD_SHOWN, or
     *    DEVICE_SHUTDOWN, and caps unclosed tail sessions conservatively.
     * 4. Counts distinct app foreground sessions (opens) per app within the target day.
     * 5. Falls back to UsageStatsManager.queryUsageStats(INTERVAL_DAILY) for older dates when
     *    detailed UsageEvents are unavailable on the device.
     */
    fun loadAppUsageForDate(
        context: Context,
        date: LocalDate,
    ): DailyAppUsageResult {
        val nowMillis = System.currentTimeMillis()
        val dayIso = date.toString()
        if (!hasUsageStatsPermission(context)) {
            return DailyAppUsageResult(
                dayIso = dayIso,
                hasPermission = false,
                updatedAtMillis = nowMillis,
            )
        }

        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        if (date.isAfter(today)) {
            return DailyAppUsageResult(
                dayIso = dayIso,
                hasPermission = true,
                updatedAtMillis = nowMillis,
            )
        }

        val dayStartMillis = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val nextDayStartMillis = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val isToday = date == today
        val dayEndMillis = if (isToday) {
            nowMillis.coerceAtLeast(dayStartMillis)
        } else {
            nextDayStartMillis.coerceAtMost(nowMillis)
        }
        if (dayEndMillis <= dayStartMillis) {
            return DailyAppUsageResult(
                dayIso = dayIso,
                hasPermission = true,
                updatedAtMillis = nowMillis,
            )
        }

        val usageStatsManager = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return DailyAppUsageResult(
                dayIso = dayIso,
                hasPermission = true,
                updatedAtMillis = nowMillis,
            )

        val queryStartMillis = (dayStartMillis - PRE_MIDNIGHT_LOOKBACK_MILLIS).coerceAtLeast(0L)
        val totalsByPkg = mutableMapOf<String, Long>()
        val sessionsByPkg = mutableMapOf<String, Int>()
        val activeStartByPkg = mutableMapOf<String, Long>()
        val activeComponentsByPkg = mutableMapOf<String, MutableSet<String>>()
        val countedPreMidnightCrossOver = mutableSetOf<String>()

        fun closePackageSession(pkg: String, rawEndTs: Long) {
            val startTs = activeStartByPkg.remove(pkg) ?: return
            activeComponentsByPkg.remove(pkg)
            val clampedStart = maxOf(startTs, dayStartMillis)
            val clampedEnd = minOf(rawEndTs, dayEndMillis)
            val delta = clampedEnd - clampedStart
            if (delta > 0L) {
                totalsByPkg[pkg] = (totalsByPkg[pkg] ?: 0L) + delta
                if (startTs < dayStartMillis && countedPreMidnightCrossOver.add(pkg)) {
                    sessionsByPkg[pkg] = (sessionsByPkg[pkg] ?: 0) + 1
                }
            }
        }

        val events = runCatching {
            usageStatsManager.queryEvents(queryStartMillis, dayEndMillis)
        }.getOrNull()

        var anyEventsProcessed = false
        if (events != null) {
            val event = UsageEvents.Event()
            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                anyEventsProcessed = true
                val pkg = event.packageName
                val ts = event.timeStamp
                val componentKey = event.className?.takeIf { it.isNotBlank() } ?: "_root_"

                when (event.eventType) {
                    UsageEvents.Event.ACTIVITY_RESUMED,
                    EVENT_MOVE_TO_FOREGROUND,
                    -> {
                        if (pkg.isNullOrBlank()) continue
                        val activeComponents = activeComponentsByPkg.getOrPut(pkg) { mutableSetOf() }
                        val wasInactive = activeComponents.isEmpty() && !activeStartByPkg.containsKey(pkg)
                        activeComponents.add(componentKey)
                        if (wasInactive) {
                            activeStartByPkg[pkg] = ts
                            if (ts in dayStartMillis..dayEndMillis) {
                                sessionsByPkg[pkg] = (sessionsByPkg[pkg] ?: 0) + 1
                            }
                        }
                    }

                    UsageEvents.Event.ACTIVITY_PAUSED,
                    EVENT_MOVE_TO_BACKGROUND,
                    UsageEvents.Event.ACTIVITY_STOPPED,
                    -> {
                        if (pkg.isNullOrBlank()) continue
                        val activeComponents = activeComponentsByPkg[pkg]
                        if (activeComponents != null) {
                            activeComponents.remove(componentKey)
                            if (activeComponents.isEmpty()) {
                                closePackageSession(pkg, ts)
                            }
                        } else if (activeStartByPkg.containsKey(pkg)) {
                            closePackageSession(pkg, ts)
                        }
                    }

                    UsageEvents.Event.SCREEN_NON_INTERACTIVE,
                    UsageEvents.Event.DEVICE_SHUTDOWN,
                    EVENT_KEYGUARD_SHOWN,
                    -> {
                        val activePackages = activeStartByPkg.keys.toList()
                        activePackages.forEach { activePkg ->
                            closePackageSession(activePkg, ts)
                        }
                    }
                }
            }

            // Close any session still active at dayEndMillis
            val remainingPackages = activeStartByPkg.keys.toList()
            val tailCap = if (isToday) MAX_UNCLOSED_LIVE_SESSION_MILLIS else MAX_UNCLOSED_PAST_SESSION_MILLIS
            remainingPackages.forEach { activePkg ->
                val rawStart = activeStartByPkg[activePkg] ?: return@forEach
                val clampedStart = maxOf(rawStart, dayStartMillis)
                val boundedEnd = if (rawStart < dayStartMillis && !isToday) {
                    // Stale pre-midnight session with no subsequent pause event should not inflate the entire next day.
                    clampedStart
                } else {
                    minOf(dayEndMillis, clampedStart + tailCap)
                }
                closePackageSession(activePkg, boundedEnd)
            }
        }

        // Fallback to bucketed daily UsageStats if UsageEvents produced no data for this day
        if (totalsByPkg.isEmpty() && !anyEventsProcessed) {
            val stats = runCatching {
                usageStatsManager.queryUsageStats(
                    UsageStatsManager.INTERVAL_DAILY,
                    dayStartMillis,
                    dayEndMillis,
                )
            }.getOrDefault(emptyList())
            stats.forEach { stat ->
                val totalFg = stat.totalTimeInForeground
                if (totalFg >= MIN_DISPLAY_DURATION_MILLIS) {
                    val lastUsed = stat.lastTimeUsed
                    val bucketDate = Instant.ofEpochMilli(stat.firstTimeStamp)
                        .atZone(zone)
                        .toLocalDate()
                    val lastUsedDate = Instant.ofEpochMilli(lastUsed)
                        .atZone(zone)
                        .toLocalDate()
                    if (bucketDate == date || (lastUsed > dayStartMillis && lastUsedDate == date)) {
                        val pkg = stat.packageName ?: return@forEach
                        val existing = totalsByPkg[pkg] ?: 0L
                        totalsByPkg[pkg] = maxOf(existing, totalFg.coerceAtMost(24L * 60L * 60L * 1000L))
                    }
                }
            }
        }

        val pm = context.packageManager
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val launcherPackages = runCatching {
            pm.queryIntentActivities(launcherIntent, 0)
                .mapNotNull { it.activityInfo?.packageName }
                .toSet()
        }.getOrDefault(emptySet())

        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val homePackage = runCatching {
            pm.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
        }.getOrNull()

        val excludedPackages = buildSet {
            add("android")
            add("com.android.systemui")
            if (!homePackage.isNullOrBlank()) add(homePackage)
        }

        val candidateEntries = totalsByPkg.entries
            .filter { (pkg, duration) ->
                duration >= MIN_DISPLAY_DURATION_MILLIS &&
                    pkg !in excludedPackages &&
                    (launcherPackages.isEmpty() || pkg in launcherPackages)
            }
            .ifEmpty {
                totalsByPkg.entries.filter { (pkg, duration) ->
                    duration >= MIN_DISPLAY_DURATION_MILLIS && pkg !in excludedPackages
                }
            }
            .sortedByDescending { it.value }

        val items = candidateEntries.mapIndexed { index, (pkg, duration) ->
            val label = resolveAppLabel(pm, pkg)
            val count = (sessionsByPkg[pkg] ?: 0).coerceAtLeast(if (duration > 0L) 1 else 0)
            AppUsageItem(
                packageName = pkg,
                appName = label,
                durationMillis = duration,
                colorInt = colorForIndex(index),
                sessionCount = count,
            )
        }

        val compressedItems = compressUnder15mItems(items)
        val totalMillis = compressedItems.sumOf { it.durationMillis }
        val topSlices = buildTopSlices(compressedItems)

        return DailyAppUsageResult(
            dayIso = dayIso,
            hasPermission = true,
            totalMillis = totalMillis,
            items = compressedItems,
            topSlicesForChart = topSlices,
            updatedAtMillis = nowMillis,
        )
    }

    fun resolveAppLabel(context: Context, packageName: String, fallbackName: String = ""): String {
        if (packageName == COMPACT_UNDER_15M_PACKAGE || packageName == "_other_") {
            return fallbackName.ifBlank { "Apps <15m" }
        }
        val pm = context.packageManager
        val resolved = runCatching {
            val appInfo = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(appInfo).toString().trim()
        }.getOrNull()
        if (!resolved.isNullOrBlank()) return resolved
        if (fallbackName.isNotBlank()) return fallbackName
        return packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() }
    }

    private fun resolveAppLabel(pm: PackageManager, packageName: String): String {
        val label = runCatching {
            val appInfo = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(appInfo).toString().trim()
        }.getOrNull()
        if (!label.isNullOrBlank()) return label
        return packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() }
    }

    fun renderAppUsagePieChartBitmap(
        snapshot: AppUsageSnapshot,
        sizePx: Int = 460,
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val cx = sizePx / 2f
        val cy = sizePx / 2f
        val outerRadius = sizePx * 0.45f
        val innerRadius = outerRadius * 0.56f
        val oval = RectF(cx - outerRadius, cy - outerRadius, cx + outerRadius, cy + outerRadius)

        val slicePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.argb(220, 12, 14, 22)
            strokeWidth = 5f
        }
        val innerFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(235, 16, 18, 28)
        }
        val innerBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.argb(55, 255, 255, 255)
            strokeWidth = 2.5f
        }
        val pctPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = sizePx * 0.052f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            setShadowLayer(4f, 0f, 1.5f, Color.argb(160, 0, 0, 0))
        }

        val slices = snapshot.topSlicesForChart
        val total = snapshot.totalMillis

        if (slices.isEmpty() || total <= 0L) {
            slicePaint.color = Color.argb(55, 255, 255, 255)
            canvas.drawCircle(cx, cy, outerRadius, slicePaint)
        } else {
            var startAngle = -90f
            val pendingLabels = mutableListOf<Triple<Float, Float, String>>()
            slices.forEachIndexed { idx, slice ->
                val rawSweep = (slice.durationMillis.toFloat() / total.toFloat()) * 360f
                val sweep = if (idx == slices.lastIndex) {
                    (270f - startAngle).coerceAtLeast(1f)
                } else {
                    rawSweep.coerceAtLeast(2f)
                }
                slicePaint.color = slice.colorInt
                canvas.drawArc(oval, startAngle, sweep, true, slicePaint)

                if (slices.size > 1) {
                    val rad = Math.toRadians(startAngle.toDouble())
                    val ex = (cx + outerRadius * cos(rad)).toFloat()
                    val ey = (cy + outerRadius * sin(rad)).toFloat()
                    canvas.drawLine(cx, cy, ex, ey, dividerPaint)
                }

                val pct = ((slice.durationMillis.toFloat() / total.toFloat()) * 100f).roundToInt()
                if (sweep >= 40f && pct >= 10) {
                    val midAngleRad = Math.toRadians((startAngle + sweep / 2f).toDouble())
                    val labelRadius = (outerRadius + innerRadius) / 2f
                    val lx = (cx + labelRadius * cos(midAngleRad)).toFloat()
                    val ly = (cy + labelRadius * sin(midAngleRad)).toFloat() -
                        (pctPaint.descent() + pctPaint.ascent()) / 2f
                    pendingLabels.add(Triple(lx, ly, "$pct%"))
                }

                startAngle += sweep
            }

            if (slices.size > 1) {
                val endRad = Math.toRadians(-90.0)
                canvas.drawLine(
                    cx,
                    cy,
                    (cx + outerRadius * cos(endRad)).toFloat(),
                    (cy + outerRadius * sin(endRad)).toFloat(),
                    dividerPaint,
                )
            }

            pendingLabels.forEach { (lx, ly, text) ->
                canvas.drawText(text, lx, ly, pctPaint)
            }
        }

        // Inner donut center showing total time
        canvas.drawCircle(cx, cy, innerRadius, innerFillPaint)
        canvas.drawCircle(cx, cy, innerRadius, innerBorderPaint)

        val totalFormatted = formatDurationShort(total)
        val captionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(190, 148, 163, 184)
            textSize = sizePx * 0.048f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.08f
        }
        val totalTextSize = if (totalFormatted.length >= 6) sizePx * 0.115f else sizePx * 0.135f
        val totalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = totalTextSize
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val appsCountPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(195, 147, 197, 253)
            textSize = sizePx * 0.046f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
        }

        canvas.drawText("TOTAL", cx, cy - totalTextSize * 0.58f, captionPaint)
        val totalBaselineY = cy - (totalPaint.descent() + totalPaint.ascent()) / 2f + sizePx * 0.01f
        canvas.drawText(totalFormatted, cx, totalBaselineY, totalPaint)
        if (snapshot.items.isNotEmpty()) {
            val countLabel = "${snapshot.items.size} ${if (snapshot.items.size == 1) "app" else "apps"}"
            canvas.drawText(countLabel, cx, cy + totalTextSize * 0.92f, appsCountPaint)
        }

        return bitmap
    }
}
