package com.example.ui.exams

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.example.R
import com.example.data.local.AcademicUpdateEntity
import com.example.data.local.TrackedUpdateRuleEntity
import com.example.notifications.AcademicNotificationListenerService
import com.example.notifications.SelectableAppOption
import com.example.ui.theme.RemainderrTheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun UpdatesTabContent(
    state: ExamsUiState,
    onAddRuleClick: () -> Unit,
    onToggleRule: (TrackedUpdateRuleEntity) -> Unit,
    onDeleteRule: (TrackedUpdateRuleEntity) -> Unit,
    onDeleteUpdate: (AcademicUpdateEntity) -> Unit,
    onClearAllUpdates: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasNotificationAccess by remember {
        mutableStateOf(AcademicNotificationListenerService.isNotificationAccessEnabled(context))
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotificationAccess = AcademicNotificationListenerService.isNotificationAccessEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var selectedGroupFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmClearAll by rememberSaveable { mutableStateOf(false) }

    val availableGroups = remember(state.academicUpdates, state.trackedUpdateRules) {
        (state.trackedUpdateRules.map { it.groupName } + state.academicUpdates.map { it.groupName })
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase(Locale.US) }
    }

    val filteredUpdates = remember(state.academicUpdates, selectedGroupFilter) {
        val filter = selectedGroupFilter
        if (filter == null) {
            state.academicUpdates
        } else {
            state.academicUpdates.filter { it.groupName.equals(filter, ignoreCase = true) }
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        // Notification Access Status Card
        item(key = "notification_access_card") {
            if (!hasNotificationAccess) {
                AccentBarCard(
                    accentColor = palette.taskRed,
                    tintAlpha = 0.09f,
                    modifier = Modifier.testTag("notification_access_required_card"),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.taskRed.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.NotificationsOff,
                                    contentDescription = null,
                                    tint = palette.taskRed,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Notification Access Required",
                                    color = palette.title,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                                Text(
                                    text = "Grant notification viewing so Remainderr can capture academic updates from your tracked WhatsApp groups.",
                                    color = palette.subtext,
                                    fontSize = 12.sp,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = { AcademicNotificationListenerService.openNotificationAccessSettings(context) },
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .testTag("grant_notification_access_button"),
                        ) {
                            Text(
                                text = "Enable Notification Access",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            } else {
                AccentBarCard(
                    accentColor = palette.taskGreen,
                    tintAlpha = 0.06f,
                    onClick = { AcademicNotificationListenerService.openNotificationAccessSettings(context) },
                    modifier = Modifier.testTag("notification_access_active_card"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = palette.taskGreen,
                                modifier = Modifier.size(20.dp),
                            )
                            Column {
                                Text(
                                    text = "Notification Listener Active",
                                    color = palette.title,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                val activeCount = state.trackedUpdateRules.count { it.isEnabled }
                                Text(
                                    text = "$activeCount ${if (activeCount == 1) "group" else "groups"} tracked • Local only",
                                    color = palette.subtext,
                                    fontSize = 12.sp,
                                )
                            }
                        }
                        Text(
                            text = "Settings",
                            color = palette.accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }

        // Tracked Groups Header
        item(key = "tracked_groups_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Tracked Groups",
                    color = palette.title,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                OutlinedButton(
                    onClick = onAddRuleClick,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.65f)),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 40.dp)
                        .testTag("add_tracked_group_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Add group",
                        color = palette.accent,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        if (state.trackedUpdateRules.isEmpty()) {
            item(key = "empty_tracked_groups") {
                AccentBarCard(
                    accentColor = palette.accent,
                    tintAlpha = 0.04f,
                    onClick = onAddRuleClick,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.NotificationsActive,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(22.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "No groups tracked yet",
                                color = palette.title,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "Select WhatsApp (or another app) and add a group title to monitor.",
                                color = palette.subtext,
                                fontSize = 12.sp,
                            )
                        }
                    }
                }
            }
        } else {
            items(state.trackedUpdateRules, key = { "rule_${it.id}" }) { rule ->
                TrackedRuleCard(
                    rule = rule,
                    onToggle = { onToggleRule(rule) },
                    onDelete = { onDeleteRule(rule) },
                )
            }
        }

        // Academic Updates Feed Header
        item(key = "updates_feed_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Academic Updates",
                    color = palette.title,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                if (state.academicUpdates.isNotEmpty()) {
                    TextButton(
                        onClick = { confirmClearAll = true },
                        modifier = Modifier.testTag("clear_academic_updates_button"),
                    ) {
                        Text(
                            text = "Clear all",
                            color = palette.delete,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }

        if (availableGroups.size > 1 && state.academicUpdates.isNotEmpty()) {
            item(key = "updates_group_filters") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChipPill(
                        label = "All",
                        selected = selectedGroupFilter == null,
                        onClick = { selectedGroupFilter = null },
                    )
                    availableGroups.forEach { group ->
                        FilterChipPill(
                            label = group,
                            selected = selectedGroupFilter.equals(group, ignoreCase = true),
                            onClick = {
                                selectedGroupFilter = if (selectedGroupFilter.equals(group, ignoreCase = true)) {
                                    null
                                } else {
                                    group
                                }
                            },
                        )
                    }
                }
            }
        }

        if (filteredUpdates.isEmpty()) {
            item(key = "empty_updates_feed") {
                AccentBarCard(
                    accentColor = palette.subtext,
                    tintAlpha = 0.03f,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp, horizontal = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.NotificationsNone,
                            contentDescription = null,
                            tint = palette.subtext,
                            modifier = Modifier.size(36.dp),
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "No academic updates captured yet",
                            color = palette.title,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Matching notifications with your tracked group name in the title will show up here automatically.",
                            color = palette.subtext,
                            fontSize = 12.sp,
                        )
                    }
                }
            }
        } else {
            items(filteredUpdates, key = { "update_${it.id}" }) { update ->
                AcademicUpdateCard(
                    update = update,
                    onDelete = { onDeleteUpdate(update) },
                )
            }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }

    if (confirmClearAll) {
        AlertDialog(
            onDismissRequest = { confirmClearAll = false },
            containerColor = palette.card,
            title = {
                Text(
                    text = "Clear Academic Updates?",
                    color = palette.title,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    text = "Remove all ${state.academicUpdates.size} captured update(s) from this log?",
                    color = palette.subtext,
                )
            },
            dismissButton = {
                TextButton(onClick = { confirmClearAll = false }) {
                    Text(stringResource(R.string.action_cancel), color = palette.subtext)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmClearAll = false
                        onClearAllUpdates()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.delete),
                ) {
                    Text("Clear", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
        )
    }
}

@Composable
private fun TrackedRuleCard(
    rule: TrackedUpdateRuleEntity,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    val accentColor = if (rule.isEnabled) palette.accent else palette.subtext

    AccentBarCard(
        accentColor = accentColor,
        tintAlpha = if (rule.isEnabled) 0.05f else 0.02f,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                StatusPill(
                    text = rule.appName,
                    color = accentColor,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = rule.groupName,
                    color = palette.title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(
                    checked = rule.isEnabled,
                    onCheckedChange = { onToggle() },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = palette.accent,
                        uncheckedThumbColor = palette.subtext,
                        uncheckedTrackColor = palette.secondarySurface,
                    ),
                )
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Delete tracked group",
                        tint = palette.delete,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun AcademicUpdateCard(
    update: AcademicUpdateEntity,
    onDelete: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    val timeLabel = remember(update.receivedAt) { formatUpdateTimestamp(update.receivedAt) }

    AccentBarCard(
        accentColor = palette.accent,
        tintAlpha = 0.04f,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    StatusPill(
                        text = update.groupName,
                        color = palette.accent,
                    )
                    Text(
                        text = update.appName,
                        color = palette.subtext,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = timeLabel,
                        color = palette.subtext,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Delete update",
                            tint = palette.subtext,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            if (update.notificationTitle.isNotBlank() &&
                !update.notificationTitle.equals(update.groupName, ignoreCase = true)
            ) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = update.notificationTitle,
                    color = palette.subtext,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = 10.dp),
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = update.body,
                color = palette.title,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(end = 10.dp),
            )

            if (update.subText.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = update.subText,
                    color = palette.subtext,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(end = 10.dp),
                )
            }
        }
    }
}

@Composable
private fun FilterChipPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    val color = if (selected) palette.accent else palette.subtext
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(if (selected) palette.accent.copy(alpha = 0.16f) else palette.card)
            .border(1.dp, if (selected) palette.accent else palette.border, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
    ) {
        Text(
            text = label,
            color = color,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
fun AddTrackedUpdateRuleDialog(
    onDismiss: () -> Unit,
    onSave: (appName: String, packageName: String, groupName: String) -> Unit,
) {
    val palette = RemainderrTheme.palette
    val context = LocalContext.current
    val appOptions = remember(context) { AcademicNotificationListenerService.getSelectableApps(context) }

    val defaultApp = remember(appOptions) {
        appOptions.firstOrNull { it.packageName == "com.whatsapp" }
            ?: appOptions.firstOrNull()
            ?: SelectableAppOption("WhatsApp", "com.whatsapp", false)
    }

    var selectedApp by remember { mutableStateOf(defaultApp) }
    var useCustomPackage by remember { mutableStateOf(false) }
    var customPackage by remember { mutableStateOf("") }
    var groupName by remember { mutableStateOf("") }
    var appPickerOpen by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = {
            Text(
                text = "Track Academic Group",
                color = palette.title,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "App to monitor",
                    color = palette.subtext,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 52.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.background)
                        .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                        .clickable { appPickerOpen = true }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("select_app_dropdown"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Apps,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(20.dp),
                        )
                        Column {
                            Text(
                                text = if (useCustomPackage) "Custom Package" else selectedApp.appName,
                                color = palette.title,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = if (useCustomPackage) {
                                    customPackage.ifBlank { "Enter package name below" }
                                } else {
                                    selectedApp.packageName + if (selectedApp.isInstalled) " • Installed" else ""
                                },
                                color = palette.subtext,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.Filled.ChevronRight,
                        contentDescription = "Choose app",
                        tint = palette.subtext,
                    )
                }

                if (useCustomPackage) {
                    OutlinedTextField(
                        value = customPackage,
                        onValueChange = {
                            customPackage = it
                            errorMsg = null
                        },
                        label = { Text("App package name") },
                        placeholder = { Text("e.g. com.whatsapp") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = palette.background,
                            unfocusedContainerColor = palette.background,
                            focusedBorderColor = palette.accent,
                            unfocusedBorderColor = palette.border,
                            focusedTextColor = palette.title,
                            unfocusedTextColor = palette.title,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                OutlinedTextField(
                    value = groupName,
                    onValueChange = {
                        groupName = it
                        errorMsg = null
                    },
                    label = { Text("Group name in notification title") },
                    placeholder = { Text("e.g. MBBS 2026 Notices") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = palette.background,
                        unfocusedContainerColor = palette.background,
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.border,
                        focusedTextColor = palette.title,
                        unfocusedTextColor = palette.title,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tracked_group_name_input"),
                )

                Text(
                    text = "Notifications from this app whose title contains this group name will be logged locally (never synced to Drive), with duplicates automatically filtered.",
                    color = palette.subtext,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                )

                errorMsg?.let { err ->
                    Text(
                        text = err,
                        color = palette.taskRed,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), color = palette.subtext)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val pkg = if (useCustomPackage) customPackage.trim() else selectedApp.packageName
                    val appLabel = if (useCustomPackage) pkg else selectedApp.appName
                    when {
                        pkg.isBlank() -> errorMsg = "Please select or enter an app package."
                        groupName.isBlank() -> errorMsg = "Please enter the group name to track."
                        else -> {
                            onSave(appLabel, pkg, groupName.trim())
                            onDismiss()
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                modifier = Modifier.testTag("save_tracked_rule_button"),
            ) {
                Text("Track Group", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
    )

    if (appPickerOpen) {
        AlertDialog(
            onDismissRequest = { appPickerOpen = false },
            containerColor = palette.card,
            title = {
                Text(
                    text = "Select App",
                    color = palette.title,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(appOptions, key = { it.packageName }) { option ->
                        val isSelected = !useCustomPackage && selectedApp.packageName == option.packageName
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSelected) palette.accent.copy(alpha = 0.14f) else palette.background)
                                .border(
                                    1.dp,
                                    if (isSelected) palette.accent else palette.border,
                                    RoundedCornerShape(10.dp),
                                )
                                .clickable {
                                    useCustomPackage = false
                                    selectedApp = option
                                    appPickerOpen = false
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = option.appName,
                                    color = palette.title,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = option.packageName + if (option.isInstalled) " • Installed" else "",
                                    color = palette.subtext,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = "Selected",
                                    tint = palette.accent,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }

                    item(key = "custom_pkg_option") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (useCustomPackage) palette.accent.copy(alpha = 0.14f) else palette.background)
                                .border(
                                    1.dp,
                                    if (useCustomPackage) palette.accent else palette.border,
                                    RoundedCornerShape(10.dp),
                                )
                                .clickable {
                                    useCustomPackage = true
                                    appPickerOpen = false
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Custom Package Name",
                                    color = palette.title,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = "Enter any app package manually",
                                    color = palette.subtext,
                                    fontSize = 11.sp,
                                )
                            }
                            if (useCustomPackage) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = "Selected",
                                    tint = palette.accent,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { appPickerOpen = false }) {
                    Text(stringResource(R.string.action_cancel), color = palette.subtext)
                }
            },
        )
    }
}

private fun formatUpdateTimestamp(millis: Long): String {
    val zone = ZoneId.systemDefault()
    val dateTime = Instant.ofEpochMilli(millis).atZone(zone)
    val today = LocalDate.now(zone)
    val timeStr = dateTime.format(DateTimeFormatter.ofPattern("h:mm a", Locale.US))
    return when (dateTime.toLocalDate()) {
        today -> "Today, $timeStr"
        today.minusDays(1) -> "Yesterday, $timeStr"
        else -> "$timeStr • ${dateTime.format(DateTimeFormatter.ofPattern("MMM d", Locale.US))}"
    }
}
