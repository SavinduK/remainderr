package com.example.ui.tools

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.theme.RemainderrTheme
import com.example.widget.AppUsageItem
import com.example.widget.AppUsageStatsHelper
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun AppUsageScreen(
    viewModel: AppUsageViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = RemainderrTheme.palette
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissionState()
                viewModel.refreshAndRecord(silent = true)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val emerald = palette.taskGreen

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding(),
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(top = 18.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.app_usage_title),
                    color = palette.title,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.5).sp,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.CloudDone,
                        contentDescription = null,
                        tint = emerald,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "${state.totalRecordedDays} ${if (state.totalRecordedDays == 1) "day" else "days"} recorded • Synced via Drive",
                        color = palette.subtext,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            IconButton(
                onClick = { viewModel.refreshAndRecord(silent = false) },
                enabled = !state.isRefreshing,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.card)
                    .border(1.dp, palette.border, RoundedCornerShape(14.dp))
                    .testTag("refresh_usage_button"),
            ) {
                if (state.isRefreshing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = emerald,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = "Refresh and record usage",
                        tint = palette.title,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        // Mode Switcher Pills (Daily Calculator vs Weekly Report)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 12.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(palette.card)
                .border(1.dp, palette.border, RoundedCornerShape(16.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            UsageTabPill(
                label = "Daily Calculator",
                icon = Icons.Filled.PieChart,
                selected = state.selectedTab == UsageReportTab.DAILY,
                accentColor = emerald,
                testTag = "tab_daily_usage",
                onClick = { viewModel.selectTab(UsageReportTab.DAILY) },
                modifier = Modifier.weight(1f),
            )
            UsageTabPill(
                label = "Weekly Report",
                icon = Icons.Filled.BarChart,
                selected = state.selectedTab == UsageReportTab.WEEKLY,
                accentColor = palette.accent,
                testTag = "tab_weekly_report",
                onClick = { viewModel.selectTab(UsageReportTab.WEEKLY) },
                modifier = Modifier.weight(1f),
            )
        }

        if (state.availableDevices.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.availableDevices.forEach { dev ->
                    val selected = dev.deviceId == state.selectedDeviceId
                    val pillAccent = if (dev.isCurrentDevice) emerald else palette.accent
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) pillAccent.copy(alpha = 0.16f) else palette.card)
                            .border(
                                width = 1.dp,
                                color = if (selected) pillAccent else palette.border,
                                shape = RoundedCornerShape(12.dp),
                            )
                            .clickable { viewModel.selectDevice(dev.deviceId) }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("usage_device_chip_${dev.deviceId}"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PhoneAndroid,
                            contentDescription = null,
                            tint = if (selected) pillAccent else palette.subtext,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = if (dev.isCurrentDevice) "${dev.deviceName} (This)" else dev.deviceName,
                            color = if (selected) palette.title else palette.subtext,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        // Body
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            AnimatedVisibility(visible = !state.hasPermission) {
                UsagePermissionBanner(
                    onGrantAccess = {
                        runCatching {
                            context.startActivity(AppUsageStatsHelper.buildUsageAccessSettingsIntent(context))
                        }
                    },
                )
            }

            state.statusMessage?.let { msg ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = emerald.copy(alpha = 0.14f)),
                    border = BorderStroke(1.dp, emerald.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.clearStatusMessage() },
                ) {
                    Text(
                        text = msg,
                        color = palette.title,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
            }

            when (state.selectedTab) {
                UsageReportTab.DAILY -> {
                    DailyUsageCalculatorContent(
                        selectedDate = state.selectedDate,
                        recordedDayIsos = state.recordedDayIsos,
                        summary = state.dailySummary,
                        hasPermission = state.hasPermission,
                        onPreviousDay = { viewModel.previousDay() },
                        onNextDay = { viewModel.nextDay() },
                        onSelectDate = { viewModel.selectDate(it) },
                        onJumpToday = { viewModel.jumpToToday() },
                    )
                }

                UsageReportTab.WEEKLY -> {
                    WeeklyUsageReportContent(
                        report = state.weeklyReport,
                        onPreviousWeek = { viewModel.previousWeek() },
                        onNextWeek = { viewModel.nextWeek() },
                        onJumpCurrentWeek = { viewModel.jumpToCurrentWeek() },
                        onInspectDay = { viewModel.openDayInDailyCalculator(it) },
                    )
                }
            }
        }
    }
}

@Composable
private fun UsageTabPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    accentColor: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = RemainderrTheme.palette
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) accentColor.copy(alpha = 0.16f) else Color.Transparent)
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) accentColor else palette.subtext,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = label,
                color = if (selected) palette.title else palette.subtext,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun UsagePermissionBanner(
    onGrantAccess: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    val amber = Color(0xFFF59E0B)
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = palette.card),
        border = BorderStroke(1.dp, amber.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(amber.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.LockOpen,
                        contentDescription = null,
                        tint = amber,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Usage Access Needed",
                        color = palette.title,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Allow Usage Access to calculate today's screen time and automatically record daily history.",
                        color = palette.subtext,
                        fontSize = 12.sp,
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = onGrantAccess,
                colors = ButtonDefaults.buttonColors(containerColor = amber),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("grant_usage_access_button"),
            ) {
                Text(
                    text = "Grant Usage Access",
                    color = Color.Black,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun DailyUsageCalculatorContent(
    selectedDate: LocalDate,
    recordedDayIsos: Set<String>,
    summary: DailyUsageUiSummary,
    hasPermission: Boolean,
    onPreviousDay: () -> Unit,
    onNextDay: () -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    onJumpToday: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    val today = LocalDate.now()
    val yesterday = today.minusDays(1)
    val canGoNext = selectedDate.isBefore(today)

    val headlineDate = when (selectedDate) {
        today -> "Today • ${selectedDate.format(DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH))}"
        yesterday -> "Yesterday • ${selectedDate.format(DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH))}"
        else -> selectedDate.format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.ENGLISH))
    }

    // Date Navigator Card + 7-Day Quick Selector Strip
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = palette.card),
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onPreviousDay,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("usage_prev_day_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = "Previous day",
                        tint = palette.title,
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onJumpToday() }
                        .padding(vertical = 4.dp),
                ) {
                    Text(
                        text = headlineDate,
                        color = palette.title,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    if (selectedDate != today) {
                        Text(
                            text = "Tap to jump to Today",
                            color = palette.accent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }

                IconButton(
                    onClick = onNextDay,
                    enabled = canGoNext,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("usage_next_day_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Next day",
                        tint = if (canGoNext) palette.title else palette.subtext.copy(alpha = 0.35f),
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // 7-day rolling strip ending at today (or centered around older selected date)
            val stripEnd = if (selectedDate.isBefore(today.minusDays(6))) selectedDate else today
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (offset in 6 downTo 0) {
                    val date = stripEnd.minusDays(offset.toLong())
                    val isSelected = date == selectedDate
                    val hasRecorded = date.toString() in recordedDayIsos
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (isSelected) palette.taskGreen.copy(alpha = 0.18f)
                                else palette.background.copy(alpha = 0.55f),
                            )
                            .border(
                                width = 1.dp,
                                color = if (isSelected) palette.taskGreen else palette.border,
                                shape = RoundedCornerShape(12.dp),
                            )
                            .clickable { onSelectDate(date) }
                            .padding(vertical = 6.dp),
                    ) {
                        Text(
                            text = date.format(DateTimeFormatter.ofPattern("EEEEE", Locale.ENGLISH)),
                            color = if (isSelected) palette.taskGreen else palette.subtext,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = date.dayOfMonth.toString(),
                            color = palette.title,
                            fontSize = 13.sp,
                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        hasRecorded -> palette.taskGreen
                                        else -> Color.Transparent
                                    },
                                ),
                        )
                    }
                }
            }
        }
    }

    // Hero Donut Pie Chart Card
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = palette.card),
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("daily_usage_chart_card"),
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Screen Time Breakdown",
                    color = palette.title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            if (summary.isPersistedInDb) palette.taskGreen.copy(alpha = 0.14f)
                            else palette.subtext.copy(alpha = 0.12f),
                        )
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (summary.isPersistedInDb) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = palette.taskGreen,
                                modifier = Modifier.size(12.dp),
                            )
                        }
                        Text(
                            text = if (summary.isPersistedInDb) "Recorded" else "Live",
                            color = if (summary.isPersistedInDb) palette.taskGreen else palette.subtext,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (summary.items.isEmpty() || summary.totalMillis <= 0L) {
                EmptyUsageState(
                    title = if (hasPermission) "No Recorded Usage" else "No Data For This Day",
                    subtitle = if (hasPermission) {
                        "No foreground app usage was recorded for $headlineDate."
                    } else {
                        "Grant Usage Access above or sync previously recorded days from Google Drive."
                    },
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    UsageDonutPieChart(
                        slices = summary.topSlices,
                        totalMillis = summary.totalMillis,
                        centerSubtitle = "${summary.items.size} apps • ${summary.totalSessions} opens",
                        modifier = Modifier.size(164.dp),
                    )

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        summary.topSlices.forEach { slice ->
                            val pct = if (summary.totalMillis > 0L) {
                                ((slice.durationMillis.toFloat() / summary.totalMillis.toFloat()) * 100f)
                                    .roundToInt()
                            } else {
                                0
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(Color(slice.colorInt)),
                                )
                                Text(
                                    text = slice.appName,
                                    color = palette.title,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = AppUsageStatsHelper.formatDurationShort(slice.durationMillis),
                                    color = palette.accent,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = "$pct%",
                                    color = palette.subtext,
                                    fontSize = 10.5.sp,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // All Apps Detailed List
    if (summary.items.isNotEmpty() && summary.totalMillis > 0L) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = palette.card),
            border = BorderStroke(1.dp, palette.border),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text(
                    text = "Apps Used (${summary.items.size})",
                    color = palette.title,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.height(12.dp))

                summary.items.forEachIndexed { idx, item ->
                    val isSub15m = item.packageName == AppUsageStatsHelper.COMPACT_UNDER_15M_PACKAGE
                    val fraction = (item.durationMillis.toFloat() / summary.totalMillis.toFloat()).coerceIn(0f, 1f)
                    val pct = (fraction * 100f).roundToInt()
                    val opensText = if (item.sessionCount > 0) {
                        "${item.sessionCount} ${if (item.sessionCount == 1) "open" else "opens"}"
                    } else {
                        ""
                    }
                    AppUsageBreakdownRow(
                        rank = idx + 1,
                        appName = if (isSub15m) "Apps (< 15m)" else item.appName,
                        durationText = AppUsageStatsHelper.formatDurationDetailed(item.durationMillis),
                        secondaryMeta = if (isSub15m) {
                            listOf(opensText, item.appName).filter { it.isNotBlank() }.joinToString(" • ")
                        } else {
                            opensText
                        },
                        pctText = "$pct%",
                        fraction = fraction,
                        sliceColor = Color(item.colorInt),
                        wrapSecondaryMeta = isSub15m,
                    )
                    if (idx < summary.items.lastIndex) {
                        HorizontalDivider(
                            color = palette.border.copy(alpha = 0.55f),
                            modifier = Modifier.padding(vertical = 10.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WeeklyUsageReportContent(
    report: WeeklyUsageReport,
    onPreviousWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onJumpCurrentWeek: () -> Unit,
    onInspectDay: (LocalDate) -> Unit,
) {
    val palette = RemainderrTheme.palette
    val currentWeekMonday = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val canGoNext = report.weekStart.isBefore(currentWeekMonday)

    val rangeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
    val weekPrefix = when (report.weekStart) {
        currentWeekMonday -> "This Week • "
        currentWeekMonday.minusWeeks(1) -> "Last Week • "
        else -> ""
    }
    val weekRangeLabel = "$weekPrefix${report.weekStart.format(rangeFormatter)} – ${report.weekEnd.format(rangeFormatter)}"

    // Week Navigator Card
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = palette.card),
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onPreviousWeek,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("weekly_prev_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = "Previous week",
                    tint = palette.title,
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onJumpCurrentWeek() }
                    .padding(vertical = 4.dp),
            ) {
                Text(
                    text = weekRangeLabel,
                    color = palette.title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                )
                if (report.weekStart != currentWeekMonday) {
                    Text(
                        text = "Tap to jump to This Week",
                        color = palette.accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }

            IconButton(
                onClick = onNextWeek,
                enabled = canGoNext,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("weekly_next_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Next week",
                    tint = if (canGoNext) palette.title else palette.subtext.copy(alpha = 0.35f),
                )
            }
        }
    }

    // 2x2 Key Weekly Summary Cards
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val deltaText = when {
            report.deltaPercentVsPreviousWeek != null && report.deltaPercentVsPreviousWeek > 0 ->
                "+${report.deltaPercentVsPreviousWeek}% vs prev wk"
            report.deltaPercentVsPreviousWeek != null && report.deltaPercentVsPreviousWeek < 0 ->
                "${report.deltaPercentVsPreviousWeek}% vs prev wk"
            report.deltaMillisLabelAvailable() -> "Same as prev wk"
            else -> "${report.totalSessions} total opens"
        }
        val deltaColor = when {
            report.deltaPercentVsPreviousWeek != null && report.deltaPercentVsPreviousWeek > 0 ->
                Color(0xFFF59E0B)
            report.deltaPercentVsPreviousWeek != null && report.deltaPercentVsPreviousWeek < 0 ->
                palette.taskGreen
            else -> palette.subtext
        }
        WeeklyStatCard(
            title = "Weekly Total",
            value = AppUsageStatsHelper.formatDurationShort(report.weeklyTotalMillis),
            subtitle = deltaText,
            subtitleColor = deltaColor,
            accentColor = palette.accent,
            modifier = Modifier.weight(1f),
        )
        WeeklyStatCard(
            title = "Daily Average",
            value = AppUsageStatsHelper.formatDurationShort(report.dailyAverageMillis),
            subtitle = "${report.activeDaysCount}/7 days tracked",
            subtitleColor = palette.subtext,
            accentColor = palette.taskGreen,
            modifier = Modifier.weight(1f),
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        WeeklyStatCard(
            title = "Peak Day",
            value = report.peakDay?.shortLabel ?: "—",
            subtitle = report.peakDay?.let { AppUsageStatsHelper.formatDurationShort(it.totalMillis) } ?: "No data",
            subtitleColor = palette.subtext,
            accentColor = Color(0xFFF59E0B),
            modifier = Modifier.weight(1f),
        )
        val topAppPct = if (report.topApp != null) {
            "${(report.topApp.shareFraction * 100f).roundToInt()}% share"
        } else {
            "No data"
        }
        val topAppDisplay = report.topApp?.let { top ->
            if (top.packageName == AppUsageStatsHelper.COMPACT_UNDER_15M_PACKAGE) "Apps <15m" else top.appName
        } ?: "—"
        WeeklyStatCard(
            title = "Top App",
            value = topAppDisplay,
            subtitle = if (report.topApp != null) {
                "${AppUsageStatsHelper.formatDurationShort(report.topApp.totalMillis)} • $topAppPct"
            } else {
                "No data"
            },
            subtitleColor = palette.subtext,
            accentColor = Color(0xFF8B5CF6),
            modifier = Modifier.weight(1f),
        )
    }

    // 7-Day Activity Bar Chart
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = palette.card),
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("weekly_bar_chart_card"),
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "7-Day Screen Time",
                    color = palette.title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Tap a day to inspect",
                    color = palette.subtext,
                    fontSize = 11.sp,
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (report.weeklyTotalMillis <= 0L) {
                EmptyUsageState(
                    title = "No Weekly Usage Recorded",
                    subtitle = "Usage is recorded automatically every day. Open Daily Calculator or sync with Google Drive.",
                )
            } else {
                WeeklyDayBarChart(
                    dayBars = report.dayBars,
                    averageMillis = report.dailyAverageMillis,
                    peakMillis = report.peakDay?.totalMillis ?: 0L,
                    onSelectDay = onInspectDay,
                )
            }
        }
    }

    // Weekly App Distribution & Ranked Apps
    if (report.rankedApps.isNotEmpty() && report.weeklyTotalMillis > 0L) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = palette.card),
            border = BorderStroke(1.dp, palette.border),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("weekly_apps_card"),
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text(
                    text = "Weekly App Distribution (${report.rankedApps.size})",
                    color = palette.title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    UsageDonutPieChart(
                        slices = report.topSlicesForChart,
                        totalMillis = report.weeklyTotalMillis,
                        centerSubtitle = "${report.rankedApps.size} apps this week",
                        modifier = Modifier.size(152.dp),
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        report.topSlicesForChart.forEach { slice ->
                            val pct = ((slice.durationMillis.toFloat() / report.weeklyTotalMillis.toFloat()) * 100f)
                                .roundToInt()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(Color(slice.colorInt)),
                                )
                                Text(
                                    text = slice.appName,
                                    color = palette.title,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = AppUsageStatsHelper.formatDurationShort(slice.durationMillis),
                                    color = palette.accent,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = "$pct%",
                                    color = palette.subtext,
                                    fontSize = 10.5.sp,
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(color = palette.border)
                Spacer(modifier = Modifier.height(14.dp))

                report.rankedApps.forEachIndexed { idx, app ->
                    val isSub15m = app.packageName == AppUsageStatsHelper.COMPACT_UNDER_15M_PACKAGE
                    val pct = (app.shareFraction * 100f).roundToInt()
                    val avgText = AppUsageStatsHelper.formatDurationShort(app.dailyAvgMillis)
                    val meta = buildString {
                        append("${app.activeDays}d")
                        if (app.sessionCount > 0) append(" • ${app.sessionCount} opens")
                        append(" • $avgText/day")
                        if (isSub15m && app.appName.isNotBlank()) {
                            append(" • ${app.appName}")
                        }
                    }
                    AppUsageBreakdownRow(
                        rank = idx + 1,
                        appName = if (isSub15m) "Apps (< 15m)" else app.appName,
                        durationText = AppUsageStatsHelper.formatDurationShort(app.totalMillis),
                        secondaryMeta = meta,
                        pctText = "$pct%",
                        fraction = app.shareFraction,
                        sliceColor = Color(app.colorInt),
                        wrapSecondaryMeta = isSub15m,
                    )
                    if (idx < report.rankedApps.lastIndex) {
                        HorizontalDivider(
                            color = palette.border.copy(alpha = 0.55f),
                            modifier = Modifier.padding(vertical = 10.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun WeeklyUsageReport.deltaMillisLabelAvailable(): Boolean =
    deltaVsPreviousWeekMillis == 0L && previousWeekTotalMillis > 0L

@Composable
private fun WeeklyStatCard(
    title: String,
    value: String,
    subtitle: String,
    subtitleColor: Color,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val palette = RemainderrTheme.palette
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = palette.card),
        border = BorderStroke(1.dp, palette.border),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(accentColor),
                )
                Text(
                    text = title,
                    color = palette.subtext,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = value,
                color = palette.title,
                fontSize = 19.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = subtitleColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun WeeklyDayBarChart(
    dayBars: List<WeeklyDayBar>,
    averageMillis: Long,
    peakMillis: Long,
    onSelectDay: (LocalDate) -> Unit,
) {
    val palette = RemainderrTheme.palette
    val maxMillis = peakMillis.coerceAtLeast(1L)
    val barBrush = Brush.verticalGradient(
        colors = listOf(palette.taskGreen, palette.accent),
    )
    val peakColor = Color(0xFFF59E0B)
    val gridColor = palette.border
    val avgColor = palette.accent.copy(alpha = 0.55f)

    Column(modifier = Modifier.fillMaxWidth()) {
        // Duration values above each bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            dayBars.forEach { bar ->
                Text(
                    text = if (bar.totalMillis > 0L) AppUsageStatsHelper.formatDurationShort(bar.totalMillis) else "",
                    color = if (bar.totalMillis == peakMillis && peakMillis > 0L) peakColor else palette.subtext,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp),
        ) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f || dayBars.isEmpty()) return@Canvas

            // Baseline and mid gridline
            drawLine(
                color = gridColor,
                start = Offset(0f, h - 1f),
                end = Offset(w, h - 1f),
                strokeWidth = 2f,
            )
            drawLine(
                color = gridColor.copy(alpha = 0.5f),
                start = Offset(0f, h * 0.5f),
                end = Offset(w, h * 0.5f),
                strokeWidth = 1.5f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
            )

            // Daily average dashed guide line
            if (averageMillis > 0L && averageMillis <= maxMillis) {
                val avgFraction = (averageMillis.toFloat() / maxMillis.toFloat()).coerceIn(0.05f, 1f)
                val avgY = h - (h * 0.92f * avgFraction)
                drawLine(
                    color = avgColor,
                    start = Offset(0f, avgY),
                    end = Offset(w, avgY),
                    strokeWidth = 2.5f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 8f)),
                )
            }

            val slotWidth = w / dayBars.size.toFloat()
            val barWidth = (slotWidth * 0.46f).coerceIn(14.dp.toPx(), 34.dp.toPx())

            dayBars.forEachIndexed { idx, bar ->
                val centerX = slotWidth * idx + slotWidth / 2f
                val left = centerX - barWidth / 2f

                // Track background pill
                drawRoundRect(
                    color = gridColor.copy(alpha = 0.25f),
                    topLeft = Offset(left, 4f),
                    size = Size(barWidth, (h - 6f).coerceAtLeast(1f)),
                    cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
                )

                if (bar.totalMillis > 0L) {
                    val fraction = (bar.totalMillis.toFloat() / maxMillis.toFloat()).coerceIn(0.06f, 1f)
                    val barHeight = (h - 6f) * fraction
                    val topY = h - barHeight - 2f
                    val isPeak = bar.totalMillis == peakMillis && peakMillis > 0L

                    if (isPeak) {
                        drawRoundRect(
                            color = peakColor,
                            topLeft = Offset(left, topY),
                            size = Size(barWidth, barHeight),
                            cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
                        )
                    } else {
                        drawRoundRect(
                            brush = barBrush,
                            topLeft = Offset(left, topY),
                            size = Size(barWidth, barHeight),
                            cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Interactive Day Buttons row below the Canvas
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            dayBars.forEach { bar ->
                val isToday = bar.isToday
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (isToday) palette.accent.copy(alpha = 0.14f) else Color.Transparent,
                        )
                        .clickable { onSelectDay(bar.date) }
                        .testTag("weekly_day_button_${bar.dayIso}"),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = bar.shortLabel,
                            color = if (isToday) palette.accent else palette.title,
                            fontSize = 11.5.sp,
                            fontWeight = if (isToday) FontWeight.ExtraBold else FontWeight.SemiBold,
                        )
                        Text(
                            text = bar.date.dayOfMonth.toString(),
                            color = palette.subtext,
                            fontSize = 10.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UsageDonutPieChart(
    slices: List<AppUsageItem>,
    totalMillis: Long,
    centerSubtitle: String,
    modifier: Modifier = Modifier,
) {
    val palette = RemainderrTheme.palette
    val trackColor = palette.border

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = (size.minDimension * 0.17f).coerceIn(18.dp.toPx(), 32.dp.toPx())
            val inset = strokePx / 2f + 4.dp.toPx()
            val arcSize = Size(
                width = (size.width - inset * 2f).coerceAtLeast(1f),
                height = (size.height - inset * 2f).coerceAtLeast(1f),
            )
            val topLeft = Offset(inset, inset)

            if (slices.isEmpty() || totalMillis <= 0L) {
                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx),
                )
            } else {
                val gapDegrees = if (slices.size > 1) 2.5f else 0f
                var startAngle = -90f
                slices.forEachIndexed { idx, slice ->
                    val rawSweep = (slice.durationMillis.toFloat() / totalMillis.toFloat()) * 360f
                    val sweep = if (idx == slices.lastIndex) {
                        (270f - startAngle - gapDegrees).coerceAtLeast(2f)
                    } else {
                        (rawSweep - gapDegrees).coerceAtLeast(2f)
                    }
                    drawArc(
                        color = Color(slice.colorInt),
                        startAngle = startAngle,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Butt),
                    )
                    startAngle += rawSweep
                }
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 18.dp),
        ) {
            Text(
                text = "TOTAL",
                color = palette.subtext,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
            )
            Text(
                text = AppUsageStatsHelper.formatDurationShort(totalMillis),
                color = palette.title,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
            )
            Text(
                text = centerSubtitle,
                color = palette.subtext,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun AppUsageBreakdownRow(
    rank: Int,
    appName: String,
    durationText: String,
    secondaryMeta: String,
    pctText: String,
    fraction: Float,
    sliceColor: Color,
    wrapSecondaryMeta: Boolean = false,
) {
    val palette = RemainderrTheme.palette
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(sliceColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = rank.toString(),
                    color = sliceColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = appName,
                    color = palette.title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (secondaryMeta.isNotEmpty()) {
                    Text(
                        text = secondaryMeta,
                        color = palette.subtext,
                        fontSize = 11.sp,
                        maxLines = if (wrapSecondaryMeta) 4 else 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = durationText,
                    color = palette.title,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = pctText,
                    color = palette.subtext,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(palette.border.copy(alpha = 0.45f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction.coerceIn(0.02f, 1f))
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(sliceColor),
            )
        }
    }
}

@Composable
private fun EmptyUsageState(
    title: String,
    subtitle: String,
) {
    val palette = RemainderrTheme.palette
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 18.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(palette.accent.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Schedule,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(24.dp),
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = title,
            color = palette.title,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = subtitle,
            color = palette.subtext,
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
        )
    }
}
