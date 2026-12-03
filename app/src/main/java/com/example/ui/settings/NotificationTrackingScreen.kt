package com.example.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Tune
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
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
import androidx.compose.runtime.rememberCoroutineScope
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
import com.example.ui.theme.RemainderrTheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch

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
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 22.dp, end = 10.dp, top = 12.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.notification_tracking_title),
                color = palette.title,
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.5).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = { settingsPanelOpen = true },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("notification_tracker_settings_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Tune,
                    contentDescription = "Settings",
                    tint = if (!hasNotificationAccess) palette.taskRed else palette.accent,
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 10.dp),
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
                                .width(72.dp)
                                .height(2.5.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(palette.accent),
                        )
                    } else {
                        Spacer(modifier = Modifier.height(2.5.dp))
                    }
                }
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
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
                        EmptyNotificationsState(
                            text = "No group notifications",
                            onConfigure = { settingsPanelOpen = true },
                        )
                    }
                } else {
                    items(filteredGroupUpdates, key = { "group_update_${it.id}" }) { update ->
                        SavedNotificationCard(
                            titleLabel = update.groupName.ifBlank { update.appName },
                            subtitleLabel = update.notificationTitle.takeIf {
                                it.isNotBlank() && !it.equals(update.groupName, ignoreCase = true)
                            },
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
                        EmptyNotificationsState(
                            text = "No app notifications",
                            onConfigure = { settingsPanelOpen = true },
                        )
                    }
                } else {
                    items(filteredAppUpdates, key = { "app_update_${it.id}" }) { update ->
                        SavedNotificationCard(
                            titleLabel = update.appName,
                            subtitleLabel = update.notificationTitle.takeIf {
                                it.isNotBlank() && !it.equals(update.appName, ignoreCase = true)
                            },
                            update = update,
                            onDelete = { viewModel.deleteUpdate(update.id) },
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }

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
                onRestoreRule = { viewModel.restoreRule(it) },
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
    onRestoreRule: (TrackedUpdateRuleEntity) -> Unit,
    onClose: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    var isGroupsEditMode by rememberSaveable { mutableStateOf(false) }
    var isAppsEditMode by rememberSaveable { mutableStateOf(false) }

    val handleDeleteWithUndo: (TrackedUpdateRuleEntity) -> Unit = { rule ->
        onDeleteRule(rule)
        val itemLabel = rule.groupName.ifBlank { rule.appName }
        coroutineScope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = "Removed $itemLabel",
                actionLabel = "Undo",
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) {
                onRestoreRule(rule)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight(0.88f),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 12.dp, top = 4.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Settings",
                    color = palette.title,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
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
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.weight(1f),
            ) {
                if (state.statusMessage != null) {
                    item(key = "panel_status_feedback") {
                        AnimatedVisibility(visible = state.statusMessage != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(palette.background)
                                    .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                                    .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = state.statusMessage.orEmpty(),
                                    color = palette.title,
                                    fontSize = 13.sp,
                                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                                )
                                IconButton(
                                    onClick = onDismissStatus,
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Dismiss",
                                        tint = palette.subtext,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                // Notification Access & Cleanup Options
                item(key = "panel_system_and_cleanup") {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = palette.background),
                        border = BorderStroke(1.dp, palette.border),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 52.dp)
                                    .clickable(onClick = onOpenSystemNotificationAccess)
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                                    .testTag(
                                        if (hasNotificationAccess) {
                                            "settings_notification_access_active"
                                        } else {
                                            "settings_grant_notification_access_button"
                                        },
                                    ),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Notification access",
                                    color = palette.title,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = if (hasNotificationAccess) "Allowed" else "Enable",
                                    color = if (hasNotificationAccess) palette.taskGreen else palette.taskRed,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }

                            HorizontalDivider(color = palette.border)

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 52.dp)
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Auto-clear monthly",
                                    color = palette.title,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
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

                            HorizontalDivider(color = palette.border)

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 52.dp)
                                    .clickable(onClick = onRemoveDuplicatesNow)
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                                    .testTag("remove_duplicate_notifications_button"),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Remove duplicates",
                                    color = palette.accent,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }

                // Tracked Groups
                item(key = "panel_tracked_groups_header") {
                    SectionActionHeader(
                        title = "Tracked Groups",
                        isEditing = isGroupsEditMode,
                        editButtonTag = "edit_tracked_groups_button",
                        addButtonTag = "add_tracked_group_button",
                        onToggleEdit = { isGroupsEditMode = !isGroupsEditMode },
                        onAddClick = onAddGroupClick,
                    )
                }

                if (state.groupRules.isEmpty()) {
                    item(key = "panel_empty_groups") {
                        Text(
                            text = "None",
                            color = palette.subtext,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                } else {
                    items(state.groupRules, key = { "panel_group_rule_${it.id}" }) { rule ->
                        TrackedRuleRow(
                            ruleId = rule.id,
                            title = rule.groupName,
                            subtitle = rule.appName,
                            isEnabled = rule.isEnabled,
                            isEditing = isGroupsEditMode,
                            onToggle = { onToggleRule(rule) },
                            onDelete = { handleDeleteWithUndo(rule) },
                        )
                    }
                }

                // Tracked Apps
                item(key = "panel_tracked_apps_header") {
                    SectionActionHeader(
                        title = "Tracked Apps",
                        isEditing = isAppsEditMode,
                        editButtonTag = "edit_tracked_apps_button",
                        addButtonTag = "add_tracked_app_button",
                        onToggleEdit = { isAppsEditMode = !isAppsEditMode },
                        onAddClick = onAddAppClick,
                    )
                }

                if (state.appRules.isEmpty()) {
                    item(key = "panel_empty_apps") {
                        Text(
                            text = "None",
                            color = palette.subtext,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                } else {
                    items(state.appRules, key = { "panel_app_rule_${it.id}" }) { rule ->
                        TrackedRuleRow(
                            ruleId = rule.id,
                            title = rule.appName,
                            subtitle = null,
                            isEnabled = rule.isEnabled,
                            isEditing = isAppsEditMode,
                            onToggle = { onToggleRule(rule) },
                            onDelete = { handleDeleteWithUndo(rule) },
                        )
                    }
                }

                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) { data ->
            Snackbar(
                snackbarData = data,
                containerColor = palette.secondarySurface,
                contentColor = palette.title,
                actionColor = palette.accent,
                shape = RoundedCornerShape(14.dp),
            )
        }
    }
}

@Composable
private fun EmptyNotificationsState(
    text: String,
    onConfigure: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp, horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = text,
            color = palette.subtext,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
        )
        Spacer(modifier = Modifier.height(8.dp))
        TextButton(
            onClick = onConfigure,
            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
        ) {
            Text(
                text = "Configure",
                color = palette.accent,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun SectionActionHeader(
    title: String,
    isEditing: Boolean,
    editButtonTag: String,
    addButtonTag: String,
    onToggleEdit: () -> Unit,
    onAddClick: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            color = palette.title,
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onToggleEdit,
                modifier = Modifier
                    .size(48.dp)
                    .testTag(editButtonTag),
            ) {
                Icon(
                    imageVector = if (isEditing) Icons.Filled.Check else Icons.Filled.Edit,
                    contentDescription = if (isEditing) "Done editing $title" else "Edit $title",
                    tint = palette.accent,
                    modifier = Modifier.size(20.dp),
                )
            }
            IconButton(
                onClick = onAddClick,
                modifier = Modifier
                    .size(48.dp)
                    .testTag(addButtonTag),
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = "Add to $title",
                    tint = palette.accent,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

@Composable
private fun TrackedRuleRow(
    ruleId: String,
    title: String,
    subtitle: String?,
    isEnabled: Boolean,
    isEditing: Boolean,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = palette.background),
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
            ) {
                Text(
                    text = title,
                    color = palette.title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        color = palette.subtext,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Crossfade(
                targetState = isEditing,
                animationSpec = tween(durationMillis = 180),
                label = "tracked_rule_action_swap",
            ) { editing ->
                Box(
                    modifier = Modifier.defaultMinSize(minWidth = 52.dp, minHeight = 48.dp),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    if (editing) {
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("delete_tracked_rule_$ruleId"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = "Delete $title",
                                tint = palette.delete,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    } else {
                        Switch(
                            checked = isEnabled,
                            onCheckedChange = { onToggle() },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = palette.accent,
                                uncheckedThumbColor = palette.subtext,
                                uncheckedTrackColor = palette.secondarySurface,
                            ),
                            modifier = Modifier.padding(end = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SavedNotificationCard(
    titleLabel: String,
    subtitleLabel: String?,
    update: AcademicUpdateEntity,
    onDelete: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    val timeLabel = remember(update.receivedAt) { formatNotificationTimestamp(update.receivedAt) }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = palette.card),
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = titleLabel,
                    color = palette.accent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = timeLabel,
                        color = palette.subtext,
                        fontSize = 11.sp,
                    )
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Delete",
                            tint = palette.subtext,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
            }

            if (!subtitleLabel.isNullOrBlank()) {
                Text(
                    text = subtitleLabel,
                    color = palette.subtext,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = 10.dp),
                )
                Spacer(modifier = Modifier.height(4.dp))
            }

            Text(
                text = update.body,
                color = palette.title,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                modifier = Modifier.padding(end = 10.dp),
            )

            if (update.subText.isNotBlank() && !update.subText.equals(update.body, ignoreCase = true)) {
                Spacer(modifier = Modifier.height(4.dp))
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
            .defaultMinSize(minHeight = 36.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(if (selected) palette.accent.copy(alpha = 0.14f) else palette.card)
            .border(1.dp, if (selected) palette.accent else palette.border, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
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
                text = if (isGroupMode) "Add Group" else "Add App",
                color = palette.title,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.background)
                        .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                        .clickable {
                            appSearchQuery = ""
                            appPickerOpen = true
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .testTag("select_app_dropdown"),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        text = if (useCustomPackage) "Custom package" else selectedApp.appName,
                        color = palette.title,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (useCustomPackage) {
                    OutlinedTextField(
                        value = customPackage,
                        onValueChange = {
                            customPackage = it
                            errorMsg = null
                        },
                        label = { Text("Package name") },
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
                        label = { Text("Group name") },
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
                        errorMsg = "Select or enter an app."
                    } else if (isGroupMode && groupName.isBlank()) {
                        errorMsg = "Enter a group name."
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
                    text = stringResource(R.string.action_save),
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
                    text = "Select App",
                    color = palette.title,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = appSearchQuery,
                        onValueChange = { appSearchQuery = it },
                        placeholder = { Text("Search apps...") },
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
                            Box(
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
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                Text(
                                    text = option.appName,
                                    color = if (isSelected) palette.accent else palette.title,
                                    fontSize = 14.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        item(key = "custom_pkg_option") {
                            Box(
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
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                Text(
                                    text = "Custom package",
                                    color = if (useCustomPackage) palette.accent else palette.title,
                                    fontSize = 14.sp,
                                    fontWeight = if (useCustomPackage) FontWeight.Bold else FontWeight.Medium,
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

private fun formatNotificationTimestamp(millis: Long): String {
    val zone = ZoneId.systemDefault()
    val dateTime = Instant.ofEpochMilli(millis).atZone(zone)
    val today = LocalDate.now(zone)
    val timeStr = dateTime.format(DateTimeFormatter.ofPattern("h:mm a", Locale.US))
    return when (dateTime.toLocalDate()) {
        today -> timeStr
        today.minusDays(1) -> "Yesterday, $timeStr"
        else -> "$timeStr • ${dateTime.format(DateTimeFormatter.ofPattern("MMM d", Locale.US))}"
    }
}
