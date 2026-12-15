package com.example.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.AddToHomeScreen
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.SecureConfigStore
import com.example.ui.theme.RemainderrTheme
import com.example.widget.AppUsageSnapshot
import com.example.widget.AppUsageStatsHelper
import com.example.widget.DeviceTotalUsageItem

@Composable
fun WidgetCustomizeScreen(
    viewModel: SettingsViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = RemainderrTheme.palette
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner, context) {
        viewModel.refreshWidgetsInfo(context)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshWidgetsInfo(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(top = 18.dp, bottom = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.widget_customize_title),
                    color = palette.title,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.5).sp,
                )
                Text(
                    text = "3 home screen widgets available",
                    color = palette.subtext,
                    fontSize = 12.5.sp,
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(palette.card)
                    .border(1.dp, palette.border, RoundedCornerShape(16.dp))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
                val activeTotal = state.overviewWidgetCount + state.chatWidgetCount + state.deviceUsageWidgetCount
                Text(
                    text = if (activeTotal > 0) "$activeTotal active" else "Not placed",
                    color = if (activeTotal > 0) palette.success else palette.subtext,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Card 1: Home Overview Widget
            HomeOverviewWidgetCard(
                placedCount = state.overviewWidgetCount,
                selectedOptionalTabs = state.widgetOptionalTabs,
                canPin = state.canPinWidgets,
                onToggleOptionalTab = { viewModel.toggleWidgetOptionalTab(it) },
                onRefresh = { viewModel.refreshSingleWidget(context, WidgetCardKind.OVERVIEW) },
                onPin = { viewModel.requestPinWidget(context, WidgetCardKind.OVERVIEW) },
            )

            // Card 2: Gemini Chat Widget
            GeminiChatWidgetCard(
                placedCount = state.chatWidgetCount,
                todayChatTurnsCount = state.todayChatTurnsCount,
                categoriesCount = state.chatCategories.size,
                isGeminiKeySaved = state.isGeminiKeySaved,
                canPin = state.canPinWidgets,
                onRefresh = { viewModel.refreshSingleWidget(context, WidgetCardKind.GEMINI_CHAT) },
                onPin = { viewModel.requestPinWidget(context, WidgetCardKind.GEMINI_CHAT) },
            )

            // Card 3: Compact 3×1 Device Usage Widget
            DeviceUsageWidgetCard(
                placedCount = state.deviceUsageWidgetCount,
                snapshot = state.appUsageSnapshot,
                deviceTotals = state.deviceUsageTotals,
                canPin = state.canPinWidgets,
                onGrantUsageAccess = {
                    runCatching {
                        context.startActivity(AppUsageStatsHelper.buildUsageAccessSettingsIntent(context))
                    }
                },
                onRefresh = { viewModel.refreshSingleWidget(context, WidgetCardKind.DEVICE_USAGE) },
                onPin = { viewModel.requestPinWidget(context, WidgetCardKind.DEVICE_USAGE) },
            )
        }
    }
}

@Composable
private fun WidgetCardHeader(
    icon: ImageVector,
    accentColor: Color,
    title: String,
    subtitle: String,
    sizeLabel: String,
    placedCount: Int,
) {
    val palette = RemainderrTheme.palette
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accentColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(22.dp),
                )
            }
            Column {
                Text(
                    text = title,
                    color = palette.title,
                    fontSize = 17.5.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = subtitle,
                    color = palette.subtext,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(accentColor.copy(alpha = 0.14f))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
                Text(
                    text = sizeLabel,
                    color = accentColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (placedCount > 0) palette.success.copy(alpha = 0.14f)
                        else palette.background,
                    )
                    .border(
                        1.dp,
                        if (placedCount > 0) palette.success.copy(alpha = 0.4f) else palette.border,
                        RoundedCornerShape(10.dp),
                    )
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            ) {
                Text(
                    text = if (placedCount > 0) "On Home ($placedCount)" else "Not Added",
                    color = if (placedCount > 0) palette.success else palette.subtext,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun WidgetCardActionsRow(
    accentColor: Color,
    canPin: Boolean,
    refreshTestTag: String,
    pinTestTag: String,
    onRefresh: () -> Unit,
    onPin: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        OutlinedButton(
            onClick = onRefresh,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, palette.border),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            modifier = Modifier
                .weight(1f)
                .defaultMinSize(minHeight = 48.dp)
                .testTag(refreshTestTag),
        ) {
            Icon(
                imageVector = Icons.Filled.Refresh,
                contentDescription = null,
                tint = palette.title,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Refresh",
                color = palette.title,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        if (canPin) {
            Button(
                onClick = onPin,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag(pinTestTag),
            ) {
                Icon(
                    imageVector = Icons.Filled.AddToHomeScreen,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Add to Home",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun HomeOverviewWidgetCard(
    placedCount: Int,
    selectedOptionalTabs: List<String>,
    canPin: Boolean,
    onToggleOptionalTab: (String) -> Unit,
    onRefresh: () -> Unit,
    onPin: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    val options = listOf(
        Triple(SecureConfigStore.WIDGET_TAB_EMAIL, "Email", "Daily email summaries"),
        Triple(SecureConfigStore.WIDGET_TAB_GITHUB, "GitHub", "Repo activity graph & daily summaries"),
        Triple(SecureConfigStore.WIDGET_TAB_SCHEDULED, "Scheduled Messages", "Weekly & monthly AI search digests"),
    )

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = palette.card),
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("widget_customize_card"),
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            WidgetCardHeader(
                icon = Icons.Filled.Widgets,
                accentColor = palette.accent,
                title = "Home Overview Widget",
                subtitle = "Tasks, messages, app usage chart, and customizable tabs",
                sizeLabel = "4×3 • Resizable",
                placedCount = placedCount,
            )

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "ALWAYS SHOWN",
                    color = palette.subtext,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                )
                Text(
                    text = "Optional: ${selectedOptionalTabs.size}/2",
                    color = palette.accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf("Tasks", "Msgs", "Usage").forEach { fixedLabel ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.background)
                            .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = palette.success,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = fixedLabel,
                            color = palette.title,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = "$fixedLabel always shown",
                            tint = palette.subtext,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "CHOOSE ANY 2 OPTIONAL SECTIONS",
                color = palette.subtext,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
            )

            Spacer(modifier = Modifier.height(8.dp))

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEach { (key, title, subtitle) ->
                    val isSelected = key in selectedOptionalTabs
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 52.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (isSelected) palette.accent.copy(alpha = 0.12f) else palette.background,
                            )
                            .border(
                                1.dp,
                                if (isSelected) palette.accent else palette.border,
                                RoundedCornerShape(14.dp),
                            )
                            .clickable { onToggleOptionalTab(key) }
                            .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
                            .testTag("widget_option_${key.lowercase()}"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp),
                        ) {
                            Text(
                                text = title,
                                color = palette.title,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = subtitle,
                                color = palette.subtext,
                                fontSize = 12.sp,
                            )
                        }
                        Checkbox(
                            checked = isSelected,
                            onCheckedChange = { onToggleOptionalTab(key) },
                            colors = CheckboxDefaults.colors(
                                checkedColor = palette.accent,
                                uncheckedColor = palette.subtext,
                                checkmarkColor = Color.White,
                            ),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            WidgetCardActionsRow(
                accentColor = palette.accent,
                canPin = canPin,
                refreshTestTag = "refresh_overview_widget_btn",
                pinTestTag = "pin_overview_widget_btn",
                onRefresh = onRefresh,
                onPin = onPin,
            )
        }
    }
}

@Composable
private fun GeminiChatWidgetCard(
    placedCount: Int,
    todayChatTurnsCount: Int,
    categoriesCount: Int,
    isGeminiKeySaved: Boolean,
    canPin: Boolean,
    onRefresh: () -> Unit,
    onPin: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    val cardAccent = Color(0xFF38BDF8)

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = palette.card),
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("widget_card_gemini_chat"),
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            WidgetCardHeader(
                icon = Icons.Filled.AutoAwesome,
                accentColor = cardAccent,
                title = "Gemini Chat Widget",
                subtitle = stringResource(R.string.gemini_chat_widget_description),
                sizeLabel = "4×3 • Resizable",
                placedCount = placedCount,
            )

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "WIDGET DETAILS",
                color = palette.subtext,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                WidgetInfoMetricTile(
                    label = "Today's Q&As",
                    value = todayChatTurnsCount.toString(),
                    valueColor = palette.title,
                    modifier = Modifier.weight(1f),
                )
                WidgetInfoMetricTile(
                    label = "Categories",
                    value = categoriesCount.toString(),
                    valueColor = palette.title,
                    modifier = Modifier.weight(1f),
                )
                WidgetInfoMetricTile(
                    label = "Gemini API",
                    value = if (isGeminiKeySaved) "Ready" else "Not Set",
                    valueColor = if (isGeminiKeySaved) palette.success else Color(0xFFF59E0B),
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.background)
                    .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "• Displays today's Q&A turns with categories & timestamps",
                    color = palette.subtext,
                    fontSize = 12.sp,
                )
                Text(
                    text = "• Bottom Quick-Ask bar opens instant Gemini prompt overlay",
                    color = palette.subtext,
                    fontSize = 12.sp,
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            WidgetCardActionsRow(
                accentColor = cardAccent,
                canPin = canPin,
                refreshTestTag = "refresh_chat_widget_btn",
                pinTestTag = "pin_chat_widget_btn",
                onRefresh = onRefresh,
                onPin = onPin,
            )
        }
    }
}

@Composable
private fun DeviceUsageWidgetCard(
    placedCount: Int,
    snapshot: AppUsageSnapshot,
    deviceTotals: List<DeviceTotalUsageItem>,
    canPin: Boolean,
    onGrantUsageAccess: () -> Unit,
    onRefresh: () -> Unit,
    onPin: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    val cardAccent = Color(0xFF10B981)

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = palette.card),
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("widget_card_device_usage"),
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            WidgetCardHeader(
                icon = Icons.Filled.Devices,
                accentColor = cardAccent,
                title = "Device Usage Summary",
                subtitle = stringResource(R.string.device_usage_widget_description),
                sizeLabel = "3×1 • Compact",
                placedCount = placedCount,
            )

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "SYNCED DEVICES TODAY",
                    color = palette.subtext,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (snapshot.hasPermission) cardAccent.copy(alpha = 0.14f)
                            else Color(0xFFF59E0B).copy(alpha = 0.14f),
                        )
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = if (snapshot.hasPermission) "Usage Access Granted" else "Permission Required",
                        color = if (snapshot.hasPermission) cardAccent else Color(0xFFF59E0B),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (!snapshot.hasPermission && deviceTotals.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.background)
                        .border(1.dp, palette.border, RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Security,
                            contentDescription = null,
                            tint = Color(0xFFF59E0B),
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "Allow Usage Access in Android Settings so this 3×1 widget can display today's total screen time per device.",
                            color = palette.subtext,
                            fontSize = 12.5.sp,
                        )
                    }
                    Button(
                        onClick = onGrantUsageAccess,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = cardAccent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("grant_usage_access_btn"),
                    ) {
                        Text(
                            text = "Grant Usage Access",
                            color = Color.White,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            } else {
                val combinedMillis = deviceTotals.sumOf { it.totalMillis }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.background)
                        .border(1.dp, palette.border, RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (deviceTotals.isEmpty()) {
                        Text(
                            text = "No device usage totals recorded yet today.",
                            color = palette.subtext,
                            fontSize = 12.sp,
                        )
                    } else {
                        if (deviceTotals.size > 1) {
                            Text(
                                text = "Combined Today: ${AppUsageStatsHelper.formatDurationShort(combinedMillis)}",
                                color = palette.title,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            deviceTotals.take(3).forEach { item ->
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            if (item.isCurrentDevice) cardAccent.copy(alpha = 0.12f)
                                            else palette.card,
                                        )
                                        .border(
                                            1.dp,
                                            if (item.isCurrentDevice) cardAccent.copy(alpha = 0.45f)
                                            else palette.border,
                                            RoundedCornerShape(12.dp),
                                        )
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (item.isCurrentDevice) cardAccent else Color(0xFF60A5FA),
                                                ),
                                        )
                                        Text(
                                            text = if (item.isCurrentDevice) "${item.deviceName} (This)" else item.deviceName,
                                            color = palette.subtext,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Text(
                                        text = AppUsageStatsHelper.formatDurationShort(item.totalMillis),
                                        color = palette.title,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            WidgetCardActionsRow(
                accentColor = cardAccent,
                canPin = canPin,
                refreshTestTag = "refresh_usage_widget_btn",
                pinTestTag = "pin_usage_widget_btn",
                onRefresh = onRefresh,
                onPin = onPin,
            )
        }
    }
}

@Composable
private fun WidgetInfoMetricTile(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
) {
    val palette = RemainderrTheme.palette
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(palette.background)
            .border(1.dp, palette.border, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            color = palette.subtext,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = value,
            color = valueColor,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
