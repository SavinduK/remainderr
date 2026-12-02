package com.example.ui.settings

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import com.example.data.local.ScheduledAiRequestEntity
import com.example.data.local.ScheduledAiResultEntity
import com.example.ui.theme.RemainderrTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val EXAMPLE_ANDROID_AI_PROMPT =
    "Find any new updates on new Android app development tools, frameworks and AI related workflows"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduledAiRequestsScreen(
    viewModel: ScheduledAiRequestsViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = RemainderrTheme.palette
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshConfig()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var manageSheetOpen by rememberSaveable { mutableStateOf(false) }
    var addDialogOpen by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding(),
    ) {
        // Minimal Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 22.dp, end = 10.dp, top = 12.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.scheduled_ai_title),
                    color = palette.title,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.5).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${state.weeklyRunsUsed}/${state.maxWeeklyRuns} weekly runs · ${state.requests.size}/${state.maxRequests} schedules",
                    color = palette.subtext,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
            IconButton(
                onClick = { manageSheetOpen = true },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("scheduled_ai_manage_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Tune,
                    contentDescription = "Manage scheduled searches",
                    tint = palette.accent,
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f),
        ) {
            state.statusMessage?.let { msg ->
                item(key = "scheduled_ai_status") {
                    val accentColor = if (state.isStatusError) palette.taskRed else palette.accent
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(accentColor.copy(alpha = 0.12f))
                            .border(1.dp, accentColor.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                            .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = msg,
                            color = palette.title,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp),
                        )
                        IconButton(
                            onClick = { viewModel.dismissStatus() },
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

            // Compact Quick Actions Row
            item(key = "scheduled_ai_actions") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = { addDialogOpen = true },
                        enabled = state.requests.size < state.maxRequests,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("add_scheduled_ai_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(17.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "New Request",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    OutlinedButton(
                        onClick = { viewModel.runDueNow() },
                        enabled = !state.isRunning && state.requests.isNotEmpty() &&
                            state.weeklyRunsUsed < state.maxWeeklyRuns,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.55f)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("run_due_scheduled_ai_button"),
                    ) {
                        if (state.isRunning && state.runningRequestId == null) {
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
                                modifier = Modifier.size(17.dp),
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Run Due",
                            color = palette.accent,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            if (state.weeklyDigests.isEmpty()) {
                item(key = "scheduled_ai_empty") {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = palette.card),
                        border = BorderStroke(1.dp, palette.border),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 26.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(28.dp),
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = if (state.requests.isEmpty()) {
                                    "No scheduled AI searches yet"
                                } else {
                                    "No saved digests yet"
                                },
                                color = palette.title,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Schedule weekly or monthly AI searches saved locally as short 20–30s digests.",
                                color = palette.subtext,
                                fontSize = 13.sp,
                            )
                        }
                    }
                }
            } else {
                state.weeklyDigests.forEach { group ->
                    item(key = "week_${group.weekLabel}") {
                        Text(
                            text = group.weekLabel,
                            color = palette.subtext,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                        )
                    }
                    items(group.results, key = { it.id }) { result ->
                        ScheduledAiResultCard(
                            result = result,
                            onDelete = { viewModel.deleteResult(result.id) },
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }

    if (manageSheetOpen) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { manageSheetOpen = false },
            sheetState = sheetState,
            containerColor = palette.background,
            contentColor = palette.title,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
                    .testTag("scheduled_ai_manage_sheet"),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = "Schedules & Limits",
                            color = palette.title,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        Text(
                            text = "Max ${state.maxRequests} schedules · ${state.weeklyRunsUsed}/${state.maxWeeklyRuns} weekly runs · ${state.activeModelId}",
                            color = palette.subtext,
                            fontSize = 12.sp,
                        )
                    }
                    IconButton(
                        onClick = { manageSheetOpen = false },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close schedules panel",
                            tint = palette.subtext,
                        )
                    }
                }

                if (state.requests.isEmpty()) {
                    Text(
                        text = "No schedules configured.",
                        color = palette.subtext,
                        fontSize = 13.sp,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        state.requests.forEach { req ->
                            ScheduledRequestManageRow(
                                request = req,
                                isRunningThis = state.isRunning && state.runningRequestId == req.id,
                                canRun = !state.isRunning && state.weeklyRunsUsed < state.maxWeeklyRuns,
                                onToggle = { viewModel.toggleRequestEnabled(req) },
                                onRunNow = { viewModel.runNow(req.id) },
                                onDelete = { viewModel.deleteRequest(req.id) },
                            )
                        }
                    }
                }

                HorizontalDivider(color = palette.border)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    TextButton(
                        onClick = { viewModel.clearAllResults() },
                        enabled = state.weeklyDigests.isNotEmpty(),
                    ) {
                        Text(
                            text = "Clear Digests",
                            color = if (state.weeklyDigests.isNotEmpty()) palette.delete else palette.subtext,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Button(
                        onClick = { addDialogOpen = true },
                        enabled = state.requests.size < state.maxRequests,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                        modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                    ) {
                        Text(
                            text = "Add Schedule",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }

    if (addDialogOpen) {
        AddScheduledRequestDialog(
            onDismiss = { addDialogOpen = false },
            onSave = { prompt, freq ->
                viewModel.addRequest(prompt, freq)
                addDialogOpen = false
            },
        )
    }
}

@Composable
private fun ScheduledAiResultCard(
    result: ScheduledAiResultEntity,
    onDelete: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    val zone = remember { ZoneId.systemDefault() }
    val dateStr = remember(result.createdAt) {
        Instant.ofEpochMilli(result.createdAt)
            .atZone(zone)
            .format(DateTimeFormatter.ofPattern("MMM d, h:mm a", Locale.US))
    }
    val freqLabel = if (result.frequency == ScheduledAiRequestEntity.FREQ_MONTHLY) "Monthly" else "Weekly"

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = palette.card),
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("scheduled_ai_result_${result.id}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(palette.accent.copy(alpha = 0.14f))
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            Text(
                                text = freqLabel,
                                color = palette.accent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Text(
                            text = dateStr,
                            color = palette.subtext,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = result.queryPrompt,
                        color = palette.title,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Delete digest",
                        tint = palette.subtext,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = result.summaryText,
                color = palette.text,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                modifier = Modifier.padding(end = 10.dp),
            )
        }
    }
}

@Composable
private fun ScheduledRequestManageRow(
    request: ScheduledAiRequestEntity,
    isRunningThis: Boolean,
    canRun: Boolean,
    onToggle: () -> Unit,
    onRunNow: () -> Unit,
    onDelete: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    val zone = remember { ZoneId.systemDefault() }
    val nextLabel = remember(request.nextRunAt) {
        if (request.nextRunAt <= 0L) {
            "Ready"
        } else {
            "Next: " + Instant.ofEpochMilli(request.nextRunAt)
                .atZone(zone)
                .format(DateTimeFormatter.ofPattern("MMM d", Locale.US))
        }
    }
    val freqLabel = if (request.frequency == ScheduledAiRequestEntity.FREQ_MONTHLY) "Monthly" else "Weekly"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(palette.card)
            .border(1.dp, palette.border, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = request.queryPrompt,
                    color = palette.title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "$freqLabel · $nextLabel",
                    color = palette.subtext,
                    fontSize = 12.sp,
                )
            }
            Switch(
                checked = request.isEnabled,
                onCheckedChange = { onToggle() },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = palette.accent,
                ),
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onDelete) {
                Text("Remove", color = palette.delete, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.width(6.dp))
            OutlinedButton(
                onClick = onRunNow,
                enabled = canRun,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.6f)),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier
                    .defaultMinSize(minHeight = 36.dp)
                    .testTag("run_scheduled_ai_${request.id}"),
            ) {
                if (isRunningThis) {
                    CircularProgressIndicator(
                        color = palette.accent,
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(15.dp),
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Text("Run Now", color = palette.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun AddScheduledRequestDialog(
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
) {
    val palette = RemainderrTheme.palette
    var prompt by remember { mutableStateOf("") }
    var frequency by remember { mutableStateOf(ScheduledAiRequestEntity.FREQ_WEEKLY) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = {
            Text(
                text = "New Scheduled Search",
                color = palette.title,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    placeholder = {
                        Text(
                            text = EXAMPLE_ANDROID_AI_PROMPT,
                            color = palette.subtext.copy(alpha = 0.6f),
                            fontSize = 12.sp,
                        )
                    },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = palette.secondarySurface,
                        unfocusedContainerColor = palette.secondarySurface,
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.border,
                        focusedTextColor = palette.title,
                        unfocusedTextColor = palette.title,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("scheduled_ai_prompt_input"),
                )

                Text(
                    text = "Use Android & AI example",
                    color = palette.accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { prompt = EXAMPLE_ANDROID_AI_PROMPT }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    listOf(
                        ScheduledAiRequestEntity.FREQ_WEEKLY to "Once a week",
                        ScheduledAiRequestEntity.FREQ_MONTHLY to "Once a month",
                    ).forEach { (value, label) ->
                        val selected = frequency == value
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (selected) palette.accent.copy(alpha = 0.16f) else palette.secondarySurface,
                                )
                                .border(
                                    1.dp,
                                    if (selected) palette.accent else palette.border,
                                    RoundedCornerShape(12.dp),
                                )
                                .clickable { frequency = value }
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                color = if (selected) palette.accent else palette.title,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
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
                onClick = { onSave(prompt, frequency) },
                enabled = prompt.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                modifier = Modifier.testTag("confirm_add_scheduled_ai"),
            ) {
                Text(stringResource(R.string.action_save), color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
    )
}
