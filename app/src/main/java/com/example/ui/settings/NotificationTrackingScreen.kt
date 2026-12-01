package com.example.ui.settings

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoDelete
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.AcademicUpdateEntity
import com.example.data.local.TrackedUpdateRuleEntity
import com.example.notifications.AcademicNotificationListenerService
import com.example.notifications.SelectableAppOption
import com.example.ui.exams.AccentBarCard
import com.example.ui.exams.StatusPill
import com.example.ui.theme.RemainderrTheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationTrackingScreen(
    viewModel: NotificationTrackingViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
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
                viewModel.runMonthlyPruneIfNeeded()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var settingsPanelOpen by rememberSaveable { mutableStateOf(false) }
    var addGroupDialogOpen by remember { mutableStateOf(false) }
    var addAppDialogOpen by remember { mutableStateOf(false) }
    var confirmClearSourceType by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedGroupFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedAppFilter by rememberSaveable { mutableStateOf<String?>(null) }

    val availableGroups = remember(state.groupUpdates) {
        state.groupUpdates.map { it.groupName.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase(Locale.US) }
    }

    val availableApps = remember(state.appUpdates) {
        state.appUpdates.map { it.appName.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase(Locale.US) }
    }

    val filteredGroupUpdates = remember(state.groupUpdates, selectedGroupFilter) {
        val filter = selectedGroupFilter
        if (filter == null) state.groupUpdates
        else state.groupUpdates.filter { it.groupName.equals(filter, ignoreCase = true) }
    }

    val filteredAppUpdates = remember(state.appUpdates, selectedAppFilter) {
        val filter = selectedAppFilter
        if (filter == null) state.appUpdates
        else state.appUpdates.filter { it.appName.equals(filter, ignoreCase = true) }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding(),
    ) {
        // Header with dedicated Settings/Config panel button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 25.dp, vertical = 15.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.notification_tracking_title),
                color = palette.title,
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.5).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 12.dp),
            )
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(palette.card)
                    .border(
                        1.dp,
                        if (!hasNotificationAccess) palette.taskRed.copy(alpha = 0.7f) else palette.accent.copy(alpha = 0.6f),
                        CircleShape,
                    )
                    .clickable { settingsPanelOpen = true }
                    .testTag("notification_tracker_settings_button"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Tune,
                    contentDescription = "Notification tracker configuration",
                    tint = if (!hasNotificationAccess) palette.taskRed else palette.accent,
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        // Top Tabs: Tracked Groups / App Messages (Notification details only)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            val tabs = listOf(
                NotificationTrackingSection.TRACKED_GROUPS to stringResource(R.string.notification_tracking_tab_groups),
                NotificationTrackingSection.APP_MESSAGES to stringResource(R.string.notification_tracking_tab_apps),
            )
            tabs.forEach { (section, label) ->
                val active = state.activeSection == section
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .clickable { viewModel.setSection(section) }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .testTag("notification_section_${section.name.lowercase()}"),
                ) {
                    Text(
                        text = label,
                        color = if (active) palette.accent else palette.subtext,
                        fontSize = 15.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    if (active) {
                        Box(
                            modifier = Modifier
                                .width(84.dp)
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(palette.accent),
                        )
                    } else {
                        Spacer(modifier = Modifier.height(3.dp))
                    }
                }
            }
        }

        // Main Notification Feed (ONLY notification details in the corresponding section)
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f),
        ) {
            if (state.activeSection == NotificationTrackingSection.TRACKED_GROUPS) {
                if (availableGroups.size > 1 && state.groupUpdates.isNotEmpty()) {
                    item(key = "group_filter_chips") {
                        FilterChipsRow(
                            options = availableGroups,
                            selected = selectedGroupFilter,
                            onSelect = { selectedGroupFilter = it },
                        )
                    }
                }

                if (filteredGroupUpdates.isEmpty()) {
                    item(key = "empty_group_updates") {
                        EmptyNotificationsDetailCard(
                            title = "No tracked group notifications",
                            message = if (state.groupRules.isEmpty()) {
                                "Open Tracker Settings to enable notification access and choose a group to monitor."
                            } else {
                                "Captured messages matching your tracked groups will appear here automatically."
                            },
                            onOpenSettings = { settingsPanelOpen = true },
                        )
                    }
                } else {
                    items(filteredGroupUpdates, key = { "group_update_${it.id}" }) { update ->
                        SavedNotificationCard(
                            badgeLabel = update.groupName,
                            secondaryLabel = update.appName,
                            update = update,
                            onDelete = { viewModel.deleteUpdate(update.id) },
                        )
                    }
                }
            } else {
                if (availableApps.size > 1 && state.appUpdates.isNotEmpty()) {
                    item(key = "app_filter_chips") {
                        FilterChipsRow(
                            options = availableApps,
                            selected = selectedAppFilter,
                            onSelect = { selectedAppFilter = it },
                        )
                    }
                }

                if (filteredAppUpdates.isEmpty()) {
                    item(key = "empty_app_updates") {
                        EmptyNotificationsDetailCard(
                            title = "No app notifications saved",
                            message = if (state.appRules.isEmpty()) {
                                "Open Tracker Settings to select any installed app on your device."
                            } else {
                                "All incoming notifications from your selected apps will appear here automatically."
                            },
                            onOpenSettings = { settingsPanelOpen = true },
                        )
                    }
                } else {
                    items(filteredAppUpdates, key = { "app_update_${it.id}" }) { update ->
                        SavedNotificationCard(
                            badgeLabel = update.appName,
                            secondaryLabel = update.notificationTitle,
                            update = update,
                            onDelete = { viewModel.deleteUpdate(update.id) },
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }

    // Separate Configuration & Settings Panel
    if (settingsPanelOpen) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { settingsPanelOpen = false },
            sheetState = sheetState,
            containerColor = palette.card,
            modifier = Modifier.testTag("notification_tracker_settings_panel"),
        ) {
            NotificationTrackerSettingsPanelContent(
                state = state,
                hasNotificationAccess = hasNotificationAccess,
                onOpenSystemNotificationAccess = {
                    AcademicNotificationListenerService.openNotificationAccessSettings(context)
                },
                onDismissStatus = { viewModel.dismissStatusMessage() },
                onToggleAutoClearMonthly = { viewModel.setAutoClearMonthly(it) },
                onRemoveDuplicatesNow = { viewModel.removeDuplicatesNow() },
                onAddGroupClick = { addGroupDialogOpen = true },
                onAddAppClick = { addAppDialogOpen = true },
                onToggleRule = { viewModel.toggleRule(it) },
                onDeleteRule = { viewModel.deleteRule(it.id) },
                onClearGroupMessages = {
                    confirmClearSourceType = TrackedUpdateRuleEntity.RULE_TYPE_GROUP
                },
                onClearAppMessages = {
                    confirmClearSourceType = TrackedUpdateRuleEntity.RULE_TYPE_APP
                },
                onClose = { settingsPanelOpen = false },
            )
        }
    }

    if (addGroupDialogOpen) {
        AddTrackedRuleDialog(
            isGroupMode = true,
            onDismiss = { addGroupDialogOpen = false },
            onSaveGroup = { appName, packageName, groupName ->
                viewModel.saveGroupRule(appName, packageName, groupName)
            },
            onSaveApp = { _, _ -> },
        )
    }

    if (addAppDialogOpen) {
        AddTrackedRuleDialog(
            isGroupMode = false,
            onDismiss = { addAppDialogOpen = false },
            onSaveGroup = { _, _, _ -> },
            onSaveApp = { appName, packageName ->
                viewModel.saveAppRule(appName, packageName)
            },
        )
    }

    confirmClearSourceType?.let { sourceType ->
        val isGroup = sourceType == TrackedUpdateRuleEntity.RULE_TYPE_GROUP
        val count = if (isGroup) state.groupUpdates.size else state.appUpdates.size
        AlertDialog(
            onDismissRequest = { confirmClearSourceType = null },
            containerColor = palette.card,
            title = {
                Text(
                    text = if (isGroup) "Clear Saved Group Messages?" else "Clear Saved App Messages?",
                    color = palette.title,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    text = "Remove all $count saved message(s) from this section?",
                    color = palette.subtext,
                )
            },
            dismissButton = {
                TextButton(onClick = { confirmClearSourceType = null }) {
                    Text(stringResource(R.string.action_cancel), color = palette.subtext)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmClearSourceType = null
                        viewModel.clearSectionUpdates(sourceType)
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
private fun NotificationTrackerSettingsPanelContent(
    state: NotificationTrackingUiState,
    hasNotificationAccess: Boolean,
    onOpenSystemNotificationAccess: () -> Unit,
    onDismissStatus: () -> Unit,
    onToggleAutoClearMonthly: (Boolean) -> Unit,
    onRemoveDuplicatesNow: () -> Unit,
    onAddGroupClick: () -> Unit,
    onAddAppClick: () -> Unit,
    onToggleRule: (TrackedUpdateRuleEntity) -> Unit,
    onDeleteRule: (TrackedUpdateRuleEntity) -> Unit,
    onClearGroupMessages: () -> Unit,
    onClearAppMessages: () -> Unit,
    onClose: () -> Unit,
) {
    val palette = RemainderrTheme.palette

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight(0.9f),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Tracker Configuration",
                    color = palette.title,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                Text(
                    text = "Apps, tracked groups, cleanup & permissions",
                    color = palette.subtext,
                    fontSize = 12.sp,
                )
            }
            TextButton(
                onClick = onClose,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            ) {
                Text(
                    text = stringResource(R.string.action_done),
                    color = palette.accent,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        HorizontalDivider(color = palette.border)

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f),
        ) {
            if (state.statusMessage != null) {
                item(key = "panel_status_feedback") {
                    AnimatedVisibility(visible = state.statusMessage != null) {
                        AccentBarCard(
                            accentColor = palette.accent,
                            tintAlpha = 0.08f,
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = state.statusMessage.orEmpty(),
                                    color = palette.title,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                                )
                                IconButton(
                                    onClick = onDismissStatus,
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Dismiss status",
                                        tint = palette.subtext,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Notification Access Banner
            item(key = "panel_notification_access") {
                if (!hasNotificationAccess) {
                    AccentBarCard(
                        accentColor = palette.taskRed,
                        tintAlpha = 0.09f,
                        modifier = Modifier.testTag("settings_notification_access_required"),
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
                                Icon(
                                    imageVector = Icons.Filled.NotificationsOff,
                                    contentDescription = null,
                                    tint = palette.taskRed,
                                    modifier = Modifier.size(20.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Notification Access Required",
                                        color = palette.title,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                    )
                                    Text(
                                        text = "Grant notification viewing so Remainderr can save tracked messages locally.",
                                        color = palette.subtext,
                                        fontSize = 12.sp,
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = onOpenSystemNotificationAccess,
                                colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("settings_grant_notification_access_button"),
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
                        onClick = onOpenSystemNotificationAccess,
                        modifier = Modifier.testTag("settings_notification_access_active"),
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
                                    val totalEnabled =
                                        state.groupRules.count { it.isEnabled } + state.appRules.count { it.isEnabled }
                                    Text(
                                        text = "$totalEnabled active rule(s) • Saved locally only",
                                        color = palette.subtext,
                                        fontSize = 12.sp,
                                    )
                                }
                            }
                            Text(
                                text = "System",
                                color = palette.accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }

            // Monthly Auto-Clear & Duplicate Removal Card
            item(key = "panel_cleanup_controls") {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = palette.background),
                    border = BorderStroke(1.dp, palette.border),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(palette.accent.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AutoDelete,
                                        contentDescription = null,
                                        tint = palette.accent,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                Column {
                                    Text(
                                        text = "Auto-clear once a month",
                                        color = palette.title,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = if (state.autoClearMonthly) {
                                            "Removes saved messages older than 30 days"
                                        } else {
                                            "Keep saved notifications until cleared manually"
                                        },
                                        color = palette.subtext,
                                        fontSize = 12.sp,
                                    )
                                }
                            }
                            Switch(
                                checked = state.autoClearMonthly,
                                onCheckedChange = onToggleAutoClearMonthly,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = palette.accent,
                                    uncheckedThumbColor = palette.subtext,
                                    uncheckedTrackColor = palette.secondarySurface,
                                ),
                                modifier = Modifier.testTag("auto_clear_monthly_switch"),
                            )
                        }

                        OutlinedButton(
                            onClick = onRemoveDuplicatesNow,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.55f)),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("remove_duplicate_notifications_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CleaningServices,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Check & Remove Duplicate Messages",
                                color = palette.accent,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }

            // Tracked Groups Configuration Section
            item(key = "panel_tracked_groups_header") {
                SectionActionHeader(
                    title = "Tracked Groups",
                    actionLabel = "Add group",
                    buttonTag = "add_tracked_group_button",
                    onActionClick = onAddGroupClick,
                )
            }

            if (state.groupRules.isEmpty()) {
                item(key = "panel_empty_groups") {
                    Text(
                        text = "No group rules added yet. Tracked groups also feed daily Gemini summaries in Exams.",
                        color = palette.subtext,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            } else {
                items(state.groupRules, key = { "panel_group_rule_${it.id}" }) { rule ->
                    TrackedNotificationRuleCard(
                        primaryTitle = rule.groupName,
                        appLabel = rule.appName,
                        subtitle = "Title match • Summarized in Exams",
                        isEnabled = rule.isEnabled,
                        onToggle = { onToggleRule(rule) },
                        onDelete = { onDeleteRule(rule) },
                    )
                }
            }

            if (state.groupUpdates.isNotEmpty()) {
                item(key = "panel_clear_group_messages") {
                    TextButton(
                        onClick = onClearGroupMessages,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("clear_group_updates_button"),
                    ) {
                        Text(
                            text = "Clear Saved Group Messages (${state.groupUpdates.size})",
                            color = palette.delete,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            // App Messages Configuration Section
            item(key = "panel_tracked_apps_header") {
                SectionActionHeader(
                    title = "All App Messages",
                    actionLabel = "Add app",
                    buttonTag = "add_tracked_app_button",
                    onActionClick = onAddAppClick,
                )
            }

            if (state.appRules.isEmpty()) {
                item(key = "panel_empty_apps") {
                    Text(
                        text = "No app-wide rules added yet. Select any installed app to log all its messages.",
                        color = palette.subtext,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            } else {
                items(state.appRules, key = { "panel_app_rule_${it.id}" }) { rule ->
                    TrackedNotificationRuleCard(
                        primaryTitle = rule.appName,
                        appLabel = "All Messages",
                        subtitle = rule.packageName,
                        isEnabled = rule.isEnabled,
                        onToggle = { onToggleRule(rule) },
                        onDelete = { onDeleteRule(rule) },
                    )
                }
            }

            if (state.appUpdates.isNotEmpty()) {
                item(key = "panel_clear_app_messages") {
                    TextButton(
                        onClick = onClearAppMessages,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("clear_app_updates_button"),
                    ) {
                        Text(
                            text = "Clear Saved App Messages (${state.appUpdates.size})",
                            color = palette.delete,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun EmptyNotificationsDetailCard(
    title: String,
    message: String,
    onOpenSettings: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    AccentBarCard(
        accentColor = palette.subtext,
        tintAlpha = 0.03f,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 26.dp, horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = Icons.Outlined.NotificationsNone,
                contentDescription = null,
                tint = palette.subtext,
                modifier = Modifier.size(34.dp),
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = title,
                color = palette.title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = message,
                color = palette.subtext,
                fontSize = 12.sp,
            )
            Spacer(modifier = Modifier.height(14.dp))
            OutlinedButton(
                onClick = onOpenSettings,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.65f)),
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Tune,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Open Tracker Settings",
                    color = palette.accent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun SectionActionHeader(
    title: String,
    actionLabel: String,
    buttonTag: String,
    onActionClick: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            color = palette.title,
            fontSize = 16.sp,
            fontWeight = FontWeight.ExtraBold,
        )
        OutlinedButton(
            onClick = onActionClick,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.65f)),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            modifier = Modifier
                .defaultMinSize(minHeight = 48.dp)
                .testTag(buttonTag),
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = actionLabel,
                color = palette.accent,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun TrackedNotificationRuleCard(
    primaryTitle: String,
    appLabel: String,
    subtitle: String,
    isEnabled: Boolean,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    val accentColor = if (isEnabled) palette.accent else palette.subtext

    AccentBarCard(
        accentColor = accentColor,
        tintAlpha = if (isEnabled) 0.05f else 0.02f,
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
                    text = appLabel,
                    color = accentColor,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = primaryTitle,
                    color = palette.title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    color = palette.subtext,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(
                    checked = isEnabled,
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
                        contentDescription = "Delete tracking rule",
                        tint = palette.delete,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SavedNotificationCard(
    badgeLabel: String,
    secondaryLabel: String,
    update: AcademicUpdateEntity,
    onDelete: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    val timeLabel = remember(update.receivedAt) { formatNotificationTimestamp(update.receivedAt) }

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
                        text = badgeLabel.ifBlank { update.appName },
                        color = palette.accent,
                    )
                    if (secondaryLabel.isNotBlank() && !secondaryLabel.equals(badgeLabel, ignoreCase = true)) {
                        Text(
                            text = secondaryLabel,
                            color = palette.subtext,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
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
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Delete saved message",
                            tint = palette.subtext,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            if (update.sourceType == TrackedUpdateRuleEntity.RULE_TYPE_GROUP &&
                update.notificationTitle.isNotBlank() &&
                !update.notificationTitle.equals(update.groupName, ignoreCase = true)
            ) {
                Spacer(modifier = Modifier.height(4.dp))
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
private fun FilterChipsRow(
    options: List<String>,
    selected: String?,
    onSelect: (String?) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        NotificationFilterChip(
            label = "All",
            selected = selected == null,
            onClick = { onSelect(null) },
        )
        options.forEach { option ->
            val isSelected = selected.equals(option, ignoreCase = true)
            NotificationFilterChip(
                label = option,
                selected = isSelected,
                onClick = { onSelect(if (isSelected) null else option) },
            )
        }
    }
}

@Composable
private fun NotificationFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    val color = if (selected) palette.accent else palette.subtext
    Box(
        modifier = Modifier
            .defaultMinSize(minHeight = 38.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(if (selected) palette.accent.copy(alpha = 0.16f) else palette.card)
            .border(1.dp, if (selected) palette.accent else palette.border, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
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
private fun AddTrackedRuleDialog(
    isGroupMode: Boolean,
    onDismiss: () -> Unit,
    onSaveGroup: (appName: String, packageName: String, groupName: String) -> Unit,
    onSaveApp: (appName: String, packageName: String) -> Unit,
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
    var appSearchQuery by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = {
            Text(
                text = if (isGroupMode) "Track Academic Group" else "Track Installed App",
                color = palette.title,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "App to monitor (${appOptions.count { it.isInstalled }} installed)",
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
                        .clickable {
                            appSearchQuery = ""
                            appPickerOpen = true
                        }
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

                if (isGroupMode) {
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
                }

                Text(
                    text = if (isGroupMode) {
                        "Saves matching group messages locally and uses Gemini to create daily summaries in Exams."
                    } else {
                        "Saves all incoming messages from this installed app locally with duplicate filtering."
                    },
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
                    if (pkg.isBlank()) {
                        errorMsg = "Please select or enter an app package."
                    } else if (isGroupMode && groupName.isBlank()) {
                        errorMsg = "Please enter the group name to track."
                    } else {
                        if (isGroupMode) {
                            onSaveGroup(appLabel, pkg, groupName.trim())
                        } else {
                            onSaveApp(appLabel, pkg)
                        }
                        onDismiss()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                modifier = Modifier.testTag("save_tracked_rule_button"),
            ) {
                Text(
                    text = if (isGroupMode) "Track Group" else "Track App",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                )
            }
        },
    )

    if (appPickerOpen) {
        val filteredApps = remember(appOptions, appSearchQuery) {
            val q = appSearchQuery.trim()
            if (q.isEmpty()) appOptions
            else appOptions.filter {
                it.appName.contains(q, ignoreCase = true) ||
                    it.packageName.contains(q, ignoreCase = true)
            }
        }
        AlertDialog(
            onDismissRequest = { appPickerOpen = false },
            containerColor = palette.card,
            title = {
                Text(
                    text = "Select Installed App",
                    color = palette.title,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = appSearchQuery,
                        onValueChange = { appSearchQuery = it },
                        placeholder = { Text("Search installed apps...") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = null,
                                tint = palette.subtext,
                            )
                        },
                        trailingIcon = if (appSearchQuery.isNotEmpty()) {
                            {
                                IconButton(onClick = { appSearchQuery = "" }) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Clear search",
                                        tint = palette.subtext,
                                    )
                                }
                            }
                        } else {
                            null
                        },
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
                            .testTag("installed_app_search_input"),
                    )

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 300.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(filteredApps, key = { it.packageName }) { option ->
                            val isSelected = !useCustomPackage && selectedApp.packageName == option.packageName
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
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
                                    .defaultMinSize(minHeight = 48.dp)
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

private fun formatNotificationTimestamp(millis: Long): String {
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
