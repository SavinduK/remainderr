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
)

data class AppUsageSnapshot(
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

    private val OTHER_SLICE_COLOR = Color.parseColor("#64748B")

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

    fun loadTodayAppUsage(context: Context): AppUsageSnapshot {
        val nowMillis = System.currentTimeMillis()
        if (!hasUsageStatsPermission(context)) {
            return AppUsageSnapshot(
                hasPermission = false,
                updatedAtMillis = nowMillis,
            )
        }

        val usageStatsManager = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return AppUsageSnapshot(hasPermission = true, updatedAtMillis = nowMillis)

        val zone = ZoneId.systemDefault()
        val startOfDayMillis = LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli()

        val activeStartByPkg = mutableMapOf<String, Long>()
        val totalsByPkg = mutableMapOf<String, Long>()

        val events = runCatching {
            usageStatsManager.queryEvents(startOfDayMillis, nowMillis)
        }.getOrNull()

        if (events != null) {
            val event = UsageEvents.Event()
            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                val pkg = event.packageName ?: continue
                when (event.eventType) {
                    UsageEvents.Event.ACTIVITY_RESUMED -> {
                        activeStartByPkg.putIfAbsent(pkg, event.timeStamp)
                    }
                    UsageEvents.Event.ACTIVITY_PAUSED,
                    UsageEvents.Event.ACTIVITY_STOPPED,
                    -> {
                        val start = activeStartByPkg.remove(pkg)
                        if (start != null) {
                            val delta = (event.timeStamp - start).coerceAtLeast(0L)
                            if (delta > 0L) {
                                totalsByPkg[pkg] = (totalsByPkg[pkg] ?: 0L) + delta
                            }
                        }
                    }
                    UsageEvents.Event.SCREEN_NON_INTERACTIVE,
                    UsageEvents.Event.DEVICE_SHUTDOWN,
                    -> {
                        activeStartByPkg.forEach { (activePkg, start) ->
                            val delta = (event.timeStamp - start).coerceAtLeast(0L)
                            if (delta > 0L) {
                                totalsByPkg[activePkg] = (totalsByPkg[activePkg] ?: 0L) + delta
                            }
                        }
                        activeStartByPkg.clear()
                    }
                }
            }
            // Close any session still active right now (up to a sensible 4h cap in case pause was missed)
            activeStartByPkg.forEach { (activePkg, start) ->
                val delta = (nowMillis - start).coerceIn(0L, 4L * 60L * 60L * 1000L)
                if (delta > 0L) {
                    totalsByPkg[activePkg] = (totalsByPkg[activePkg] ?: 0L) + delta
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
                duration >= 1_000L &&
                    pkg !in excludedPackages &&
                    (launcherPackages.isEmpty() || pkg in launcherPackages)
            }
            .ifEmpty {
                totalsByPkg.entries.filter { (pkg, duration) ->
                    duration >= 1_000L && pkg !in excludedPackages
                }
            }
            .sortedByDescending { it.value }

        val items = candidateEntries.mapIndexed { index, (pkg, duration) ->
            val label = resolveAppLabel(pm, pkg)
            AppUsageItem(
                packageName = pkg,
                appName = label,
                durationMillis = duration,
                colorInt = CHART_COLORS[index % CHART_COLORS.size],
            )
        }

        val totalMillis = items.sumOf { it.durationMillis }
        val topSlices = if (items.size <= 5) {
            items
        } else {
            val top5 = items.take(5)
            val otherMillis = items.drop(5).sumOf { it.durationMillis }
            if (otherMillis > 0L) {
                top5 + AppUsageItem(
                    packageName = "_other_",
                    appName = "Other",
                    durationMillis = otherMillis,
                    colorInt = OTHER_SLICE_COLOR,
                )
            } else {
                top5
            }
        }

        return AppUsageSnapshot(
            hasPermission = true,
            totalMillis = totalMillis,
            items = items,
            topSlicesForChart = topSlices,
            updatedAtMillis = nowMillis,
        )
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
