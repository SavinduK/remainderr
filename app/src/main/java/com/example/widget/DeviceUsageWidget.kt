package com.example.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.example.R
import com.example.RemainderrApplication
import com.example.data.local.AppDatabase
import com.example.data.local.DailyAppUsageEntity
import com.example.data.local.SecureConfigStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

data class DeviceTotalUsageItem(
    val deviceId: String,
    val deviceName: String,
    val totalMillis: Long,
    val isCurrentDevice: Boolean,
)

class DeviceUsageWidget : GlanceAppWidget() {

    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val db = AppDatabase.getInstance(context)
        val zone = ZoneId.systemDefault()
        val todayIso = LocalDate.now(zone).toString()
        val configStore = SecureConfigStore(context)
        val currentDeviceId = configStore.getOrCreateDeviceId()
        val currentDeviceName = configStore.getDeviceName()

        val (initialRows, liveSnapshot) = withContext(Dispatchers.IO) {
            db.dailyAppUsageDao().getByDayOnce(todayIso) to
                AppUsageStatsHelper.loadTodayAppUsage(context)
        }

        provideContent {
            val todayRows by db.dailyAppUsageDao().observeByDay(todayIso).collectAsState(initial = initialRows)
            val deviceTotals = aggregateDeviceTotals(
                persistedRows = todayRows,
                liveSnapshot = liveSnapshot,
                currentDeviceId = currentDeviceId,
                currentDeviceName = currentDeviceName,
            )

            DeviceUsageWidgetRoot(
                deviceTotals = deviceTotals,
                hasPermission = liveSnapshot.hasPermission,
            )
        }
    }

    private fun aggregateDeviceTotals(
        persistedRows: List<DailyAppUsageEntity>,
        liveSnapshot: AppUsageSnapshot,
        currentDeviceId: String,
        currentDeviceName: String,
    ): List<DeviceTotalUsageItem> {
        val byDevice = linkedMapOf<String, Pair<String, Long>>()
        persistedRows.forEach { row ->
            val devId = row.deviceId.ifBlank { currentDeviceId }
            val devName = row.deviceName.ifBlank {
                if (devId == currentDeviceId) currentDeviceName else "Device ${devId.take(4)}"
            }
            val current = byDevice[devId]
            byDevice[devId] = devName to ((current?.second ?: 0L) + row.durationMillis)
        }

        if (liveSnapshot.hasPermission && (liveSnapshot.totalMillis > 0L || currentDeviceId !in byDevice)) {
            val existingPersisted = byDevice[currentDeviceId]?.second ?: 0L
            byDevice[currentDeviceId] = currentDeviceName to maxOf(existingPersisted, liveSnapshot.totalMillis)
        }

        return byDevice.entries
            .map { (devId, pair) ->
                DeviceTotalUsageItem(
                    deviceId = devId,
                    deviceName = pair.first,
                    totalMillis = pair.second,
                    isCurrentDevice = devId == currentDeviceId,
                )
            }
            .sortedWith(
                compareByDescending<DeviceTotalUsageItem> { it.isCurrentDevice }
                    .thenByDescending { it.totalMillis },
            )
    }

    @Composable
    private fun DeviceUsageWidgetRoot(
        deviceTotals: List<DeviceTotalUsageItem>,
        hasPermission: Boolean,
    ) {
        val context = LocalContext.current
        val openUsageAction = actionStartActivity(
            RemainderrWidget.buildOpenAppIntent(context, RemainderrWidget.DEST_APP_USAGE),
        )
        val grantAccessAction = actionStartActivity(
            AppUsageStatsHelper.buildUsageAccessSettingsIntent(context),
        )
        val combinedTotalMillis = deviceTotals.sumOf { it.totalMillis }

        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .cornerRadius(18.dp)
                .background(Color(0x5C0A0A0E))
                .clickable(openUsageAction)
                .padding(horizontal = 10.dp, vertical = 7.dp),
        ) {
            // Compact 3x1 Header
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = GlanceModifier
                        .cornerRadius(8.dp)
                        .background(Color(0x5510B981))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = "DEVICES",
                        style = TextStyle(
                            color = ColorProvider(Color(0xFF6EE7B7)),
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        maxLines = 1,
                    )
                }

                Spacer(modifier = GlanceModifier.width(6.dp))

                Text(
                    text = if (deviceTotals.size > 1) {
                        "Total: ${AppUsageStatsHelper.formatDurationShort(combinedTotalMillis)}"
                    } else {
                        "Today Screen Time"
                    },
                    style = TextStyle(
                        color = ColorProvider(Color(0xB8FFFFFF)),
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    modifier = GlanceModifier.defaultWeight(),
                    maxLines = 1,
                )

                Box(
                    modifier = GlanceModifier
                        .cornerRadius(8.dp)
                        .background(Color(0x30FFFFFF))
                        .clickable(actionRunCallback<RefreshDeviceUsageWidgetAction>())
                        .padding(horizontal = 5.dp, vertical = 3.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        provider = ImageProvider(R.drawable.ic_widget_refresh),
                        contentDescription = "Refresh device usage",
                        colorFilter = ColorFilter.tint(ColorProvider(Color.White)),
                        modifier = GlanceModifier.size(11.dp),
                    )
                }
            }

            Spacer(modifier = GlanceModifier.height(5.dp))

            // Compact 3x1 Body: per-device total screen time tiles only
            if (!hasPermission && deviceTotals.isEmpty()) {
                Box(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .defaultWeight()
                        .cornerRadius(10.dp)
                        .background(Color(0x28FFFFFF))
                        .clickable(grantAccessAction)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Grant Usage Access to track device time",
                        style = TextStyle(
                            color = ColorProvider(Color(0xFF6EE7B7)),
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                        ),
                        maxLines = 1,
                    )
                }
            } else {
                val displayItems = if (deviceTotals.size <= 3) {
                    deviceTotals
                } else {
                    val topTwo = deviceTotals.take(2)
                    val remaining = deviceTotals.drop(2)
                    topTwo + DeviceTotalUsageItem(
                        deviceId = "_more_",
                        deviceName = "+${remaining.size} more",
                        totalMillis = remaining.sumOf { it.totalMillis },
                        isCurrentDevice = false,
                    )
                }

                Row(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .defaultWeight(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    displayItems.forEachIndexed { idx, item ->
                        if (idx > 0) {
                            Spacer(modifier = GlanceModifier.width(5.dp))
                        }
                        Column(
                            modifier = GlanceModifier
                                .defaultWeight()
                                .fillMaxHeight()
                                .cornerRadius(10.dp)
                                .background(
                                    if (item.isCurrentDevice) Color(0x3010B981) else Color(0x24FFFFFF),
                                )
                                .padding(horizontal = 7.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                modifier = GlanceModifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = GlanceModifier
                                        .size(6.dp)
                                        .cornerRadius(3.dp)
                                        .background(
                                            if (item.isCurrentDevice) Color(0xFF34D399) else Color(0xFF60A5FA),
                                        ),
                                ) {}
                                Spacer(modifier = GlanceModifier.width(4.dp))
                                Text(
                                    text = item.deviceName,
                                    style = TextStyle(
                                        color = ColorProvider(Color(0xDDFFFFFF)),
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                    modifier = GlanceModifier.defaultWeight(),
                                    maxLines = 1,
                                )
                            }
                            Text(
                                text = AppUsageStatsHelper.formatDurationShort(item.totalMillis),
                                style = TextStyle(
                                    color = ColorProvider(Color.White),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

class RefreshDeviceUsageWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        withContext(Dispatchers.IO) {
            val app = context.applicationContext as? RemainderrApplication
            runCatching { app?.container?.repository?.recordUsageFromDevice(daysBack = 7) }
        }
        DeviceUsageWidget().updateAll(context)
        RemainderrWidget().updateAll(context)
    }
}

class DeviceUsageWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DeviceUsageWidget()
}
