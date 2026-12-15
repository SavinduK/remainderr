package com.example.ui.tools

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.DailyAppUsageEntity
import com.example.data.local.SecureConfigStore
import com.example.data.repository.RemainderrRepository
import com.example.widget.AppUsageItem
import com.example.widget.AppUsageStatsHelper
import com.example.widget.DailyAppUsageResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.roundToInt

enum class UsageReportTab {
    DAILY,
    WEEKLY,
}

data class UsageDeviceOption(
    val deviceId: String,
    val deviceName: String,
    val isCurrentDevice: Boolean,
)

data class DailyUsageUiSummary(
    val dayIso: String = LocalDate.now().toString(),
    val totalMillis: Long = 0L,
    val totalSessions: Int = 0,
    val items: List<AppUsageItem> = emptyList(),
    val topSlices: List<AppUsageItem> = emptyList(),
    val isPersistedInDb: Boolean = false,
    val lastRecordedAt: Long = 0L,
)

data class WeeklyDayBar(
    val date: LocalDate,
    val dayIso: String,
    val shortLabel: String,
    val fullLabel: String,
    val totalMillis: Long,
    val sessionCount: Int,
    val isToday: Boolean,
)

data class WeeklyAppSummary(
    val packageName: String,
    val appName: String,
    val totalMillis: Long,
    val dailyAvgMillis: Long,
    val activeDays: Int,
    val sessionCount: Int,
    val colorInt: Int,
    val shareFraction: Float,
)

data class WeeklyUsageReport(
    val weekStart: LocalDate = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)),
    val weekEnd: LocalDate = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).plusDays(6),
    val dayBars: List<WeeklyDayBar> = emptyList(),
    val weeklyTotalMillis: Long = 0L,
    val dailyAverageMillis: Long = 0L,
    val activeDaysCount: Int = 0,
    val totalSessions: Int = 0,
    val peakDay: WeeklyDayBar? = null,
    val topApp: WeeklyAppSummary? = null,
    val previousWeekTotalMillis: Long = 0L,
    val deltaVsPreviousWeekMillis: Long? = null,
    val deltaPercentVsPreviousWeek: Int? = null,
    val topSlicesForChart: List<AppUsageItem> = emptyList(),
    val rankedApps: List<WeeklyAppSummary> = emptyList(),
)

data class AppUsageUiState(
    val selectedTab: UsageReportTab = UsageReportTab.DAILY,
    val selectedDate: LocalDate = LocalDate.now(),
    val selectedWeekStart: LocalDate = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)),
    val hasPermission: Boolean = false,
    val isRefreshing: Boolean = false,
    val currentDeviceId: String = "",
    val selectedDeviceId: String = "",
    val availableDevices: List<UsageDeviceOption> = emptyList(),
    val recordedDayIsos: Set<String> = emptySet(),
    val totalRecordedDays: Int = 0,
    val dailySummary: DailyUsageUiSummary = DailyUsageUiSummary(),
    val weeklyReport: WeeklyUsageReport = WeeklyUsageReport(),
    val statusMessage: String? = null,
)

class AppUsageViewModel(
    private val appContext: Context,
    private val repository: RemainderrRepository,
) : ViewModel() {

    companion object {
        const val ALL_DEVICES_ID = "_ALL_"
    }

    private val configStore = SecureConfigStore(appContext)
    private val currentDeviceId = configStore.getOrCreateDeviceId()
    private val currentDeviceName = configStore.getDeviceName()

    private data class SelectionState(
        val tab: UsageReportTab = UsageReportTab.DAILY,
        val date: LocalDate = LocalDate.now(),
        val weekStart: LocalDate = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)),
        val deviceId: String = "",
        val hasPermission: Boolean = false,
        val isRefreshing: Boolean = false,
        val statusMessage: String? = null,
    )

    private val selectionState = MutableStateFlow(
        SelectionState(
            deviceId = currentDeviceId,
            hasPermission = AppUsageStatsHelper.hasUsageStatsPermission(appContext),
        ),
    )
    private val liveDailyOverride = MutableStateFlow<DailyAppUsageResult?>(null)

    private val shortDayFormatter = DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH)
    private val fullDayFormatter = DateTimeFormatter.ofPattern("EEEE, d MMM", Locale.ENGLISH)

    val uiState: StateFlow<AppUsageUiState> = combine(
        repository.dailyAppUsage,
        selectionState,
        liveDailyOverride,
    ) { allRecords, sel, liveOverride ->
        val deviceNames = linkedMapOf<String, String>()
        deviceNames[currentDeviceId] = currentDeviceName
        allRecords.forEach { record ->
            val devId = record.deviceId.ifBlank { currentDeviceId }
            val devName = record.deviceName.ifBlank {
                if (devId == currentDeviceId) currentDeviceName else "Device ${devId.take(6)}"
            }
            if (devId == currentDeviceId) {
                deviceNames[devId] = currentDeviceName
            } else {
                deviceNames.putIfAbsent(devId, devName)
            }
        }

        val deviceOptions = buildList {
            add(
                UsageDeviceOption(
                    deviceId = currentDeviceId,
                    deviceName = currentDeviceName,
                    isCurrentDevice = true,
                ),
            )
            deviceNames.entries
                .filter { it.key != currentDeviceId }
                .sortedBy { it.value.lowercase(Locale.US) }
                .forEach { (id, name) ->
                    add(
                        UsageDeviceOption(
                            deviceId = id,
                            deviceName = name,
                            isCurrentDevice = false,
                        ),
                    )
                }
            if (size > 1) {
                add(
                    UsageDeviceOption(
                        deviceId = ALL_DEVICES_ID,
                        deviceName = "All Devices",
                        isCurrentDevice = false,
                    ),
                )
            }
        }

        val validIds = deviceOptions.map { it.deviceId }.toSet()
        val effectiveDeviceId = if (sel.deviceId in validIds) sel.deviceId else currentDeviceId

        val filteredRecords = if (effectiveDeviceId == ALL_DEVICES_ID) {
            allRecords
        } else {
            allRecords.filter {
                val dev = it.deviceId.ifBlank { currentDeviceId }
                dev == effectiveDeviceId
            }
        }

        val byDay = filteredRecords.groupBy { it.dayIso }
        val recordedDayIsos = byDay.keys.toSet()

        val selectedDayIso = sel.date.toString()
        val persistedForDay = byDay[selectedDayIso].orEmpty()
        val dailySummary = buildDailySummary(
            dayIso = selectedDayIso,
            effectiveDeviceId = effectiveDeviceId,
            persisted = persistedForDay,
            liveFallback = liveOverride?.takeIf { it.dayIso == selectedDayIso },
        )

        val weeklyReport = buildWeeklyReport(
            weekStart = sel.weekStart,
            byDay = byDay,
        )

        AppUsageUiState(
            selectedTab = sel.tab,
            selectedDate = sel.date,
            selectedWeekStart = sel.weekStart,
            hasPermission = sel.hasPermission,
            isRefreshing = sel.isRefreshing,
            currentDeviceId = currentDeviceId,
            selectedDeviceId = effectiveDeviceId,
            availableDevices = deviceOptions,
            recordedDayIsos = recordedDayIsos,
            totalRecordedDays = recordedDayIsos.size,
            dailySummary = dailySummary,
            weeklyReport = weeklyReport,
            statusMessage = sel.statusMessage,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppUsageUiState(
            currentDeviceId = currentDeviceId,
            selectedDeviceId = currentDeviceId,
            hasPermission = AppUsageStatsHelper.hasUsageStatsPermission(appContext),
        ),
    )

    init {
        refreshAndRecord(silent = true)
    }

    fun selectTab(tab: UsageReportTab) {
        selectionState.value = selectionState.value.copy(tab = tab)
    }

    fun selectDevice(deviceId: String) {
        selectionState.value = selectionState.value.copy(deviceId = deviceId)
    }

    fun selectDate(date: LocalDate) {
        val today = LocalDate.now()
        val clamped = if (date.isAfter(today)) today else date
        selectionState.value = selectionState.value.copy(date = clamped)
        loadSpecificDateIfNeeded(clamped)
    }

    fun openDayInDailyCalculator(date: LocalDate) {
        val today = LocalDate.now()
        val clamped = if (date.isAfter(today)) today else date
        selectionState.value = selectionState.value.copy(
            tab = UsageReportTab.DAILY,
            date = clamped,
        )
        loadSpecificDateIfNeeded(clamped)
    }

    fun previousDay() {
        selectDate(selectionState.value.date.minusDays(1))
    }

    fun nextDay() {
        val next = selectionState.value.date.plusDays(1)
        if (!next.isAfter(LocalDate.now())) {
            selectDate(next)
        }
    }

    fun jumpToToday() {
        selectDate(LocalDate.now())
    }

    fun previousWeek() {
        val current = selectionState.value.weekStart
        selectionState.value = selectionState.value.copy(weekStart = current.minusWeeks(1))
    }

    fun nextWeek() {
        val currentWeekMonday = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val candidate = selectionState.value.weekStart.plusWeeks(1)
        if (!candidate.isAfter(currentWeekMonday)) {
            selectionState.value = selectionState.value.copy(weekStart = candidate)
        }
    }

    fun jumpToCurrentWeek() {
        val currentWeekMonday = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        selectionState.value = selectionState.value.copy(weekStart = currentWeekMonday)
    }

    fun refreshPermissionState() {
        val granted = AppUsageStatsHelper.hasUsageStatsPermission(appContext)
        val prev = selectionState.value.hasPermission
        selectionState.value = selectionState.value.copy(hasPermission = granted)
        if (granted && !prev) {
            refreshAndRecord(silent = true)
        }
    }

    fun refreshAndRecord(silent: Boolean = false) {
        if (selectionState.value.isRefreshing) return
        viewModelScope.launch {
            val granted = AppUsageStatsHelper.hasUsageStatsPermission(appContext)
            selectionState.value = selectionState.value.copy(
                hasPermission = granted,
                isRefreshing = true,
                statusMessage = null,
            )
            if (!granted) {
                selectionState.value = selectionState.value.copy(
                    isRefreshing = false,
                    statusMessage = if (silent) null else "Grant Usage Access to calculate and record device usage.",
                )
                return@launch
            }

            val recorded = runCatching { repository.recordUsageFromDevice(daysBack = 7) }.getOrDefault(false)
            val selectedDate = selectionState.value.date
            val liveResult = withContext(Dispatchers.IO) {
                AppUsageStatsHelper.loadAppUsageForDate(appContext, selectedDate)
            }
            liveDailyOverride.value = liveResult
            selectionState.value = selectionState.value.copy(
                isRefreshing = false,
                statusMessage = when {
                    silent -> null
                    recorded -> "Recorded latest daily usage from $currentDeviceName."
                    else -> "Usage stats refreshed."
                },
            )
        }
    }

    private fun loadSpecificDateIfNeeded(date: LocalDate) {
        viewModelScope.launch {
            if (!AppUsageStatsHelper.hasUsageStatsPermission(appContext)) return@launch
            val result = withContext(Dispatchers.IO) {
                AppUsageStatsHelper.loadAppUsageForDate(appContext, date)
            }
            liveDailyOverride.value = result
        }
    }

    fun clearStatusMessage() {
        selectionState.value = selectionState.value.copy(statusMessage = null)
    }

    private fun buildDailySummary(
        dayIso: String,
        effectiveDeviceId: String,
        persisted: List<DailyAppUsageEntity>,
        liveFallback: DailyAppUsageResult?,
    ): DailyUsageUiSummary {
        val todayIso = LocalDate.now().toString()
        if (effectiveDeviceId == ALL_DEVICES_ID) {
            val otherDevicesRows = persisted.filter {
                val dev = it.deviceId.ifBlank { currentDeviceId }
                dev != currentDeviceId
            }
            val currentDevicePersisted = persisted.filter {
                val dev = it.deviceId.ifBlank { currentDeviceId }
                dev == currentDeviceId
            }
            val currentItems = if (
                liveFallback != null &&
                liveFallback.items.isNotEmpty() &&
                (currentDevicePersisted.isEmpty() || dayIso == todayIso || liveFallback.totalMillis > currentDevicePersisted.sumOf { it.durationMillis })
            ) {
                liveFallback.items
            } else {
                entitiesToItems(currentDevicePersisted)
            }
            val combinedRaw = currentItems + entitiesToItems(otherDevicesRows)
            val mergedByPkg = combinedRaw
                .filter { it.durationMillis > 0L }
                .groupBy { it.packageName }
                .entries
                .map { (pkg, list) ->
                    val mergedName = if (pkg == AppUsageStatsHelper.COMPACT_UNDER_15M_PACKAGE) {
                        mergeSub15mNames(list.map { it.appName })
                    } else {
                        list.firstOrNull { it.appName.isNotBlank() }?.appName ?: pkg
                    }
                    AppUsageItem(
                        packageName = pkg,
                        appName = mergedName,
                        durationMillis = list.sumOf { it.durationMillis },
                        colorInt = list.first().colorInt,
                        sessionCount = list.sumOf { it.sessionCount },
                    )
                }
            val compressed = AppUsageStatsHelper.compressUnder15mItems(mergedByPkg)
            return DailyUsageUiSummary(
                dayIso = dayIso,
                totalMillis = compressed.sumOf { it.durationMillis },
                totalSessions = compressed.sumOf { it.sessionCount },
                items = compressed,
                topSlices = AppUsageStatsHelper.buildTopSlices(compressed),
                isPersistedInDb = persisted.isNotEmpty(),
                lastRecordedAt = persisted.maxOfOrNull { it.updatedAt } ?: (liveFallback?.updatedAtMillis ?: 0L),
            )
        }

        val isCurrentDevice = effectiveDeviceId == currentDeviceId
        val persistedTotal = persisted.sumOf { it.durationMillis }
        val useLive = isCurrentDevice &&
            liveFallback != null &&
            liveFallback.items.isNotEmpty() &&
            (persisted.isEmpty() || dayIso == todayIso || liveFallback.totalMillis > persistedTotal)

        if (useLive && liveFallback != null) {
            return DailyUsageUiSummary(
                dayIso = dayIso,
                totalMillis = liveFallback.totalMillis,
                totalSessions = liveFallback.items.sumOf { it.sessionCount },
                items = liveFallback.items,
                topSlices = liveFallback.topSlicesForChart,
                isPersistedInDb = persisted.isNotEmpty(),
                lastRecordedAt = persisted.maxOfOrNull { it.updatedAt } ?: liveFallback.updatedAtMillis,
            )
        }

        val items = AppUsageStatsHelper.compressUnder15mItems(entitiesToItems(persisted))
        return DailyUsageUiSummary(
            dayIso = dayIso,
            totalMillis = items.sumOf { it.durationMillis },
            totalSessions = items.sumOf { it.sessionCount },
            items = items,
            topSlices = AppUsageStatsHelper.buildTopSlices(items),
            isPersistedInDb = persisted.isNotEmpty(),
            lastRecordedAt = persisted.maxOfOrNull { it.updatedAt } ?: 0L,
        )
    }

    private fun entitiesToItems(entities: List<DailyAppUsageEntity>): List<AppUsageItem> {
        return entities
            .filter { it.durationMillis > 0L }
            .sortedByDescending { it.durationMillis }
            .mapIndexed { index, entity ->
                val resolvedColor = when {
                    entity.packageName == AppUsageStatsHelper.COMPACT_UNDER_15M_PACKAGE ->
                        AppUsageStatsHelper.OTHER_SLICE_COLOR
                    entity.colorInt != 0 -> entity.colorInt
                    else -> AppUsageStatsHelper.colorForIndex(index)
                }
                val resolvedName = AppUsageStatsHelper.resolveAppLabel(
                    context = appContext,
                    packageName = entity.packageName,
                    fallbackName = entity.appName,
                )
                AppUsageItem(
                    packageName = entity.packageName,
                    appName = resolvedName,
                    durationMillis = entity.durationMillis,
                    colorInt = resolvedColor,
                    sessionCount = entity.sessionCount,
                )
            }
    }

    private fun mergeSub15mNames(namesList: List<String>): String {
        val unique = linkedMapOf<String, String>()
        namesList.forEach { raw ->
            raw.split(",")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .forEach { name ->
                    unique.putIfAbsent(name.lowercase(Locale.US), name)
                }
        }
        return unique.values.joinToString(", ").ifBlank { "Apps <15m" }
    }

    private fun buildWeeklyReport(
        weekStart: LocalDate,
        byDay: Map<String, List<DailyAppUsageEntity>>,
    ): WeeklyUsageReport {
        val today = LocalDate.now()
        val weekEnd = weekStart.plusDays(6)

        val dayBars = (0L..6L).map { offset ->
            val date = weekStart.plusDays(offset)
            val iso = date.toString()
            val records = byDay[iso].orEmpty()
            WeeklyDayBar(
                date = date,
                dayIso = iso,
                shortLabel = date.format(shortDayFormatter),
                fullLabel = date.format(fullDayFormatter),
                totalMillis = records.sumOf { it.durationMillis },
                sessionCount = records.sumOf { it.sessionCount },
                isToday = date == today,
            )
        }

        val weeklyTotalMillis = dayBars.sumOf { it.totalMillis }
        val activeDaysCount = dayBars.count { it.totalMillis > 0L }
        val dailyAverageMillis = if (activeDaysCount > 0) weeklyTotalMillis / activeDaysCount else 0L
        val totalSessions = dayBars.sumOf { it.sessionCount }
        val peakDay = dayBars.filter { it.totalMillis > 0L }.maxByOrNull { it.totalMillis }

        val prevWeekStart = weekStart.minusWeeks(1)
        val prevWeekTotalMillis = (0L..6L).sumOf { offset ->
            val iso = prevWeekStart.plusDays(offset).toString()
            byDay[iso].orEmpty().sumOf { it.durationMillis }
        }
        val deltaMillis = if (prevWeekTotalMillis > 0L && weeklyTotalMillis > 0L) {
            weeklyTotalMillis - prevWeekTotalMillis
        } else {
            null
        }
        val deltaPercent = if (deltaMillis != null && prevWeekTotalMillis > 0L) {
            ((deltaMillis.toDouble() / prevWeekTotalMillis.toDouble()) * 100.0).roundToInt()
        } else {
            null
        }

        // Aggregate per package across all 7 days of the selected week
        val weekRecords = (0L..6L).flatMap { offset ->
            byDay[weekStart.plusDays(offset).toString()].orEmpty()
        }.filter { it.durationMillis > 0L }

        val groupedByPkg = weekRecords.groupBy { it.packageName }
        val rawRanked = groupedByPkg.entries
            .map { (pkg, entries) ->
                val sumMillis = entries.sumOf { it.durationMillis }
                val sumSessions = entries.sumOf { it.sessionCount }
                val appActiveDays = entries.map { it.dayIso }.distinct().size
                val label = if (pkg == AppUsageStatsHelper.COMPACT_UNDER_15M_PACKAGE) {
                    mergeSub15mNames(entries.map { it.appName })
                } else {
                    val fallbackName = entries.maxByOrNull { it.updatedAt }?.appName.orEmpty()
                    AppUsageStatsHelper.resolveAppLabel(appContext, pkg, fallbackName)
                }
                Triple(pkg, label, Triple(sumMillis, appActiveDays, sumSessions))
            }
            .sortedByDescending { it.third.first }

        val rankedApps = rawRanked.mapIndexed { index, (pkg, label, stats) ->
            val (sumMillis, appActiveDays, sumSessions) = stats
            val share = if (weeklyTotalMillis > 0L) {
                (sumMillis.toFloat() / weeklyTotalMillis.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
            val colorInt = if (pkg == AppUsageStatsHelper.COMPACT_UNDER_15M_PACKAGE) {
                AppUsageStatsHelper.OTHER_SLICE_COLOR
            } else {
                AppUsageStatsHelper.colorForIndex(index)
            }
            WeeklyAppSummary(
                packageName = pkg,
                appName = label,
                totalMillis = sumMillis,
                dailyAvgMillis = if (activeDaysCount > 0) sumMillis / activeDaysCount else sumMillis,
                activeDays = appActiveDays,
                sessionCount = sumSessions,
                colorInt = colorInt,
                shareFraction = share,
            )
        }

        val weeklyItems = rankedApps.map { app ->
            AppUsageItem(
                packageName = app.packageName,
                appName = app.appName,
                durationMillis = app.totalMillis,
                colorInt = app.colorInt,
                sessionCount = app.sessionCount,
            )
        }

        return WeeklyUsageReport(
            weekStart = weekStart,
            weekEnd = weekEnd,
            dayBars = dayBars,
            weeklyTotalMillis = weeklyTotalMillis,
            dailyAverageMillis = dailyAverageMillis,
            activeDaysCount = activeDaysCount,
            totalSessions = totalSessions,
            peakDay = peakDay,
            topApp = rankedApps.firstOrNull(),
            previousWeekTotalMillis = prevWeekTotalMillis,
            deltaVsPreviousWeekMillis = deltaMillis,
            deltaPercentVsPreviousWeek = deltaPercent,
            topSlicesForChart = AppUsageStatsHelper.buildTopSlices(weeklyItems),
            rankedApps = rankedApps,
        )
    }

    class Factory(
        private val appContext: Context,
        private val repository: RemainderrRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AppUsageViewModel(appContext.applicationContext, repository) as T
        }
    }
}
