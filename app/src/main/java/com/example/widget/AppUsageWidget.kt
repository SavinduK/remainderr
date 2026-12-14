package com.example.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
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
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

class AppUsageWidget : GlanceAppWidget() {

    companion object {
        const val DEST_WIDGET_CUSTOMIZE = "widget_customize"
        const val DEST_APP_USAGE = "app_usage"

        fun buildOpenAppUsageIntent(context: Context): Intent {
            return Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                data = Uri.parse("remainderr://open/$DEST_APP_USAGE")
                putExtra(RemainderrWidget.EXTRA_WIDGET_DESTINATION, DEST_APP_USAGE)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
        }

        fun buildOpenWidgetCustomizeIntent(context: Context): Intent {
            return Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                data = Uri.parse("remainderr://open/$DEST_WIDGET_CUSTOMIZE")
                putExtra(RemainderrWidget.EXTRA_WIDGET_DESTINATION, DEST_WIDGET_CUSTOMIZE)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
        }
    }

    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)

        val snapshot = withContext(Dispatchers.IO) {
            AppUsageStatsHelper.loadTodayAppUsage(context)
        }
        val pieBitmap = withContext(Dispatchers.Default) {
            AppUsageStatsHelper.renderAppUsagePieChartBitmap(snapshot, sizePx = 460)
        }

        provideContent {
            AppUsageWidgetRoot(
                today = today,
                snapshot = snapshot,
                pieBitmap = pieBitmap,
            )
        }
    }

    @Composable
    private fun AppUsageWidgetRoot(
        today: LocalDate,
        snapshot: AppUsageSnapshot,
        pieBitmap: android.graphics.Bitmap,
    ) {
        val context = LocalContext.current
        val openSettingsAction = actionStartActivity(buildOpenAppUsageIntent(context))
        val grantAccessAction = actionStartActivity(AppUsageStatsHelper.buildUsageAccessSettingsIntent(context))
        val dateLabel = "TODAY • ${
            today.format(DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH))
                .uppercase(Locale.ENGLISH)
        }"

        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .cornerRadius(20.dp)
                .background(Color(0x5C0A0A0E))
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            // Header
            Row(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = GlanceModifier
                        .cornerRadius(10.dp)
                        .background(Color(0x5510B981))
                        .clickable(openSettingsAction)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = "APP USAGE",
                        style = TextStyle(
                            color = ColorProvider(Color(0xFF6EE7B7)),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        maxLines = 1,
                    )
                }

                Spacer(modifier = GlanceModifier.width(8.dp))

                Text(
                    text = dateLabel,
                    style = TextStyle(
                        color = ColorProvider(Color(0xB8FFFFFF)),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    modifier = GlanceModifier.defaultWeight(),
                    maxLines = 1,
                )

                if (snapshot.hasPermission) {
                    Box(
                        modifier = GlanceModifier
                            .cornerRadius(8.dp)
                            .background(Color(0x28FFFFFF))
                            .padding(horizontal = 7.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = AppUsageStatsHelper.formatDurationShort(snapshot.totalMillis),
                            style = TextStyle(
                                color = ColorProvider(Color.White),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            maxLines = 1,
                        )
                    }
                    Spacer(modifier = GlanceModifier.width(6.dp))
                }

                Box(
                    modifier = GlanceModifier
                        .cornerRadius(10.dp)
                        .background(Color(0x30FFFFFF))
                        .clickable(actionRunCallback<RefreshAppUsageWidgetAction>())
                        .padding(horizontal = 7.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        provider = ImageProvider(R.drawable.ic_widget_refresh),
                        contentDescription = "Refresh app usage chart",
                        colorFilter = ColorFilter.tint(ColorProvider(Color.White)),
                        modifier = GlanceModifier.size(13.dp),
                    )
                }
            }

            // Body
            Box(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .defaultWeight(),
            ) {
                if (!snapshot.hasPermission) {
                    Column(
                        modifier = GlanceModifier
                            .fillMaxSize()
                            .cornerRadius(14.dp)
                            .background(Color(0x24FFFFFF))
                            .padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Usage Access Needed",
                            style = TextStyle(
                                color = ColorProvider(Color.White),
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                            ),
                        )
                        Spacer(modifier = GlanceModifier.height(4.dp))
                        Text(
                            text = "Grant Usage Access to show today's app time pie chart.",
                            style = TextStyle(
                                color = ColorProvider(Color(0xB8FFFFFF)),
                                fontSize = 11.sp,
                                textAlign = TextAlign.Center,
                            ),
                            maxLines = 2,
                        )
                        Spacer(modifier = GlanceModifier.height(10.dp))
                        Box(
                            modifier = GlanceModifier
                                .cornerRadius(10.dp)
                                .background(Color(0xFF10B981))
                                .clickable(grantAccessAction)
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                        ) {
                            Text(
                                text = "Grant Usage Access",
                                style = TextStyle(
                                    color = ColorProvider(Color.White),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = GlanceModifier
                            .fillMaxSize()
                            .cornerRadius(14.dp)
                            .background(Color(0x20FFFFFF))
                            .clickable(openSettingsAction)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Image(
                            provider = ImageProvider(pieBitmap),
                            contentDescription = "Today's app usage pie chart",
                            modifier = GlanceModifier.size(124.dp),
                        )

                        Spacer(modifier = GlanceModifier.width(10.dp))

                        if (snapshot.topSlicesForChart.isEmpty() || snapshot.totalMillis <= 0L) {
                            Column(
                                modifier = GlanceModifier.defaultWeight(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "No usage yet today",
                                    style = TextStyle(
                                        color = ColorProvider(Color.White),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                )
                                Spacer(modifier = GlanceModifier.height(4.dp))
                                Text(
                                    text = "App foreground times appear here as you use apps.",
                                    style = TextStyle(
                                        color = ColorProvider(Color(0xA6FFFFFF)),
                                        fontSize = 10.5.sp,
                                    ),
                                    maxLines = 3,
                                )
                            }
                        } else {
                            Column(
                                modifier = GlanceModifier.defaultWeight(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                snapshot.topSlicesForChart.forEach { slice ->
                                    val pct = if (snapshot.totalMillis > 0L) {
                                        ((slice.durationMillis.toFloat() / snapshot.totalMillis.toFloat()) * 100f)
                                            .roundToInt()
                                    } else {
                                        0
                                    }
                                    Row(
                                        modifier = GlanceModifier
                                            .fillMaxWidth()
                                            .padding(vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(
                                            modifier = GlanceModifier
                                                .size(8.dp)
                                                .cornerRadius(4.dp)
                                                .background(Color(slice.colorInt)),
                                        ) {}
                                        Spacer(modifier = GlanceModifier.width(6.dp))
                                        Text(
                                            text = slice.appName,
                                            style = TextStyle(
                                                color = ColorProvider(Color.White),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Medium,
                                            ),
                                            modifier = GlanceModifier.defaultWeight(),
                                            maxLines = 1,
                                        )
                                        Spacer(modifier = GlanceModifier.width(6.dp))
                                        Text(
                                            text = AppUsageStatsHelper.formatDurationShort(slice.durationMillis),
                                            style = TextStyle(
                                                color = ColorProvider(Color(0xFF93C5FD)),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                            ),
                                            maxLines = 1,
                                        )
                                        Spacer(modifier = GlanceModifier.width(4.dp))
                                        Text(
                                            text = "${pct}%",
                                            style = TextStyle(
                                                color = ColorProvider(Color(0x99FFFFFF)),
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.Normal,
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
        }
    }
}

class RefreshAppUsageWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        AppUsageWidget().updateAll(context)
    }
}

class AppUsageWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = AppUsageWidget()
}
