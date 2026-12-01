package com.example.ui.exams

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import com.example.data.local.AcademicSummaryEntity
import com.example.data.local.AcademicUpdateEntity
import com.example.notifications.AcademicNotificationListenerService
import com.example.notifications.AcademicSummaryBuilder
import com.example.ui.theme.RemainderrTheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun UpdatesTabContent(
    state: ExamsUiState,
    onOpenNotificationTracking: () -> Unit,
    onOpenGeminiSettings: () -> Unit,
    onSummarizeDayWithGemini: () -> Unit,
    onAddEntryClick: () -> Unit,
    onDeleteSummary: (AcademicSummaryEntity) -> Unit,
    onDeleteUpdate: (AcademicUpdateEntity) -> Unit,
    onClearAllUpdates: () -> Unit,
    onDismissFeedback: () -> Unit,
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

    val availableGroups = remember(state.trackedGroupUpdates, state.trackedGroupRules) {
        (state.trackedGroupRules.map { it.groupName } + state.trackedGroupUpdates.map { it.groupName })
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase(Locale.US) }
    }

    val filteredUpdates = remember(state.trackedGroupUpdates, selectedGroupFilter) {
        val filter = selectedGroupFilter
        if (filter == null) {
            state.trackedGroupUpdates
        } else {
            state.trackedGroupUpdates.filter { it.groupName.equals(filter, ignoreCase = true) }
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        // Feedback message banner
        if (state.updatesFeedbackMessage != null) {
            item(key = "updates_feedback_banner") {
                AnimatedVisibility(visible = state.updatesFeedbackMessage != null) {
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
                                text = state.updatesFeedbackMessage,
                                color = palette.title,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                            )
                            IconButton(
                                onClick = onDismissFeedback,
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Dismiss feedback",
                                    tint = palette.subtext,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Compact Status & Settings Shortcut Card
        item(key = "tracked_groups_summary_status_card") {
            val activeGroupCount = state.trackedGroupRules.count { it.isEnabled }
            val accentColor = when {
                !hasNotificationAccess -> palette.taskRed
                !state.isGeminiKeyConfigured || activeGroupCount == 0 -> Color(0xFFF59E0B)
                else -> palette.taskGreen
            }
            AccentBarCard(
                accentColor = accentColor,
                tintAlpha = 0.06f,
                onClick = {
                    if (hasNotificationAccess && !state.isGeminiKeyConfigured) {
                        onOpenGeminiSettings()
                    } else {
                        onOpenNotificationTracking()
                    }
                },
                modifier = Modifier.testTag("exams_updates_manage_settings_card"),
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
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                    ) {
                        Icon(
                            imageVector = if (hasNotificationAccess) Icons.Filled.NotificationsActive else Icons.Filled.NotificationsOff,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(20.dp),
                        )
                        Column {
                            Text(
                                text = when {
                                    !hasNotificationAccess -> "Notification access needed"
                                    activeGroupCount == 0 -> "No tracked groups configured"
                                    !state.isGeminiKeyConfigured -> "Add Gemini API key in Settings"
                                    else -> "Daily Gemini Digest ($activeGroupCount groups)"
                                },
                                color = palette.title,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "${state.selectedGeminiModelId} • Summarizes at 6:00 AM or first open",
                                color = palette.subtext,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Text(
                        text = "Manage",
                        color = palette.accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        // Daily Gemini Summaries & Entries Header + Action Row
        item(key = "daily_gemini_summaries_header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Daily Gemini Summaries",
                    color = palette.title,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onSummarizeDayWithGemini,
                        enabled = !state.isGeneratingGeminiSummary,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.65f)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("summarize_day_gemini_button"),
                    ) {
                        if (state.isGeneratingGeminiSummary) {
                            CircularProgressIndicator(
                                color = palette.accent,
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (state.isGeneratingGeminiSummary) "Summarizing..." else "Summarize Day",
                            color = palette.accent,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }

                    Button(
                        onClick = onAddEntryClick,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("add_summary_entry_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Add entry",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        if (state.academicSummaries.isEmpty()) {
            item(key = "empty_summaries_card") {
                AccentBarCard(
                    accentColor = palette.accent,
                    tintAlpha = 0.04f,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 22.dp, horizontal = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = palette.subtext,
                            modifier = Modifier.size(30.dp),
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "No daily summaries yet",
                            color = palette.title,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Gemini summarizes your tracked-group notifications daily at 6:00 AM (or first app open), or tap \"Summarize Day\".",
                            color = palette.subtext,
                            fontSize = 12.sp,
                        )
                    }
                }
            }
        } else {
            items(state.academicSummaries, key = { "summary_${it.id}" }) { summary ->
                AcademicSummaryCard(
                    summary = summary,
                    onDelete = { onDeleteSummary(summary) },
                )
            }
        }

        // Tracked Group Updates Feed Header
        item(key = "updates_feed_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Tracked Group Updates",
                    color = palette.title,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                if (state.trackedGroupUpdates.isNotEmpty()) {
                    TextButton(
                        onClick = { confirmClearAll = true },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("clear_academic_updates_button"),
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

        if (availableGroups.size > 1 && state.trackedGroupUpdates.isNotEmpty()) {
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
                            text = "No tracked group updates yet",
                            color = palette.title,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Configure tracked groups in Settings -> Notification Tracking. Only tracked-group messages are shown here.",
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
                    text = "Clear Tracked Group Updates?",
                    color = palette.title,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    text = "Remove all ${state.trackedGroupUpdates.size} tracked-group update(s) from the log? Saved summaries and App Messages in Settings remain intact.",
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
private fun AcademicSummaryCard(
    summary: AcademicSummaryEntity,
    onDelete: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    val isPureManualEntry = summary.isManual && summary.messageCount == 0
    val isGeminiSummary = summary.id.startsWith("daily_gemini_") || summary.id.startsWith("gemini_")
    val accentColor = if (isPureManualEntry) palette.taskGreen else palette.accent
    val pillLabel = when {
        isPureManualEntry -> "Entry"
        isGeminiSummary -> "Gemini Summary"
        else -> "Summary"
    }
    val windowLabel = remember(summary.id, summary.windowStartMillis, summary.windowEndMillis, summary.createdAt) {
        if (isPureManualEntry) {
            formatUpdateTimestamp(summary.createdAt)
        } else {
            AcademicSummaryBuilder.formatWindowRangeLabel(summary.windowStartMillis, summary.windowEndMillis)
        }
    }

    AccentBarCard(
        accentColor = accentColor,
        tintAlpha = 0.06f,
        modifier = Modifier.testTag("academic_summary_${summary.id}"),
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
                        text = pillLabel,
                        color = accentColor,
                    )
                    if (summary.messageCount > 0) {
                        StatusPill(
                            text = "${summary.messageCount} ${if (summary.messageCount == 1) "msg" else "msgs"}",
                            color = palette.subtext,
                        )
                    }
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Delete summary",
                        tint = palette.subtext,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Text(
                text = summary.groupSummary,
                color = palette.title,
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 10.dp),
            )

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = windowLabel,
                color = palette.subtext,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = summary.summaryText,
                color = palette.text,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                modifier = Modifier.padding(end = 10.dp),
            )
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
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Delete update",
                            tint = palette.subtext,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            if (update.notificationTitle.isNotBlank() &&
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
private fun FilterChipPill(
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
fun AddSummaryEntryDialog(
    suggestedGroups: List<String>,
    onDismiss: () -> Unit,
    onSave: (groupLabel: String, summaryText: String) -> Unit,
) {
    val palette = RemainderrTheme.palette
    var groupLabel by remember { mutableStateOf(suggestedGroups.firstOrNull().orEmpty()) }
    var summaryText by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = {
            Text(
                text = "Add Summary Entry",
                color = palette.title,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (suggestedGroups.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        suggestedGroups.forEach { suggestion ->
                            FilterChipPill(
                                label = suggestion,
                                selected = groupLabel.equals(suggestion, ignoreCase = true),
                                onClick = { groupLabel = suggestion },
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = groupLabel,
                    onValueChange = { groupLabel = it },
                    label = { Text("Group or subject") },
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
                        .testTag("summary_entry_group_input"),
                )

                OutlinedTextField(
                    value = summaryText,
                    onValueChange = {
                        summaryText = it
                        errorMsg = null
                    },
                    label = { Text("Summary note") },
                    placeholder = { Text("Write key academic update or deadline...") },
                    minLines = 3,
                    maxLines = 6,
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
                        .testTag("summary_entry_text_input"),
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
                    if (summaryText.isBlank()) {
                        errorMsg = "Please enter summary details."
                    } else {
                        onSave(groupLabel.trim(), summaryText.trim())
                        onDismiss()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                modifier = Modifier.testTag("save_summary_entry_button"),
            ) {
                Text(stringResource(R.string.action_save), color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
    )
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
