package com.example.ui.exams

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.local.AcademicSummaryEntity
import com.example.notifications.AcademicNotificationListenerService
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
    onDeleteSummary: (AcademicSummaryEntity) -> Unit,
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

    val aiSummaries = remember(state.academicSummaries) {
        state.academicSummaries.filter {
            it.id.startsWith("daily_gemini_") || it.id.startsWith("gemini_")
        }
    }
    val activeGroupCount = remember(state.trackedGroupRules) {
        state.trackedGroupRules.count { it.isEnabled }
    }
    val needsSetup = !hasNotificationAccess || !state.isGeminiKeyConfigured || activeGroupCount == 0

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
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
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp),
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

        if (needsSetup) {
            item(key = "tracked_groups_summary_status_card") {
                val accentColor = if (!hasNotificationAccess) palette.taskRed else Color(0xFFF59E0B)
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
                        Text(
                            text = when {
                                !hasNotificationAccess -> "Notification access needed"
                                activeGroupCount == 0 -> "Add tracked groups in Settings"
                                else -> "Add Gemini API key in Settings"
                            },
                            color = palette.title,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp),
                        )
                        Text(
                            text = "Setup",
                            color = palette.accent,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }

        item(key = "daily_gemini_summaries_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "AI Daily Summaries",
                    color = palette.title,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                )
                OutlinedButton(
                    onClick = onSummarizeDayWithGemini,
                    enabled = !state.isGeneratingGeminiSummary,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.65f)),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier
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
            }
        }

        if (aiSummaries.isEmpty()) {
            item(key = "empty_summaries_card") {
                AccentBarCard(
                    accentColor = palette.accent,
                    tintAlpha = 0.04f,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 26.dp, horizontal = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = "No AI summaries yet",
                            color = palette.title,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Daily midnight-to-midnight summaries appear automatically or when you tap Summarize Day.",
                            color = palette.subtext,
                            fontSize = 12.sp,
                        )
                    }
                }
            }
        } else {
            items(aiSummaries, key = { "summary_${it.id}" }) { summary ->
                AcademicSummaryCard(
                    summary = summary,
                    onDelete = { onDeleteSummary(summary) },
                )
            }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }
}

@Composable
private fun AcademicSummaryCard(
    summary: AcademicSummaryEntity,
    onDelete: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    val dateTitle = remember(summary.id, summary.windowStartMillis, summary.createdAt) {
        formatAcademicSummaryDate(summary)
    }
    val bulletLines = remember(summary.summaryText) {
        extractMessageSummaryBullets(summary.summaryText)
    }

    AccentBarCard(
        accentColor = palette.accent,
        tintAlpha = 0.05f,
        modifier = Modifier.testTag("academic_summary_${summary.id}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = dateTitle,
                    color = palette.title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                )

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

            if (bulletLines.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                bulletLines.forEachIndexed { index, bullet ->
                    if (index > 0) {
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                    Text(
                        text = bullet,
                        color = palette.text,
                        fontSize = 13.5.sp,
                        lineHeight = 19.sp,
                        modifier = Modifier.padding(end = 10.dp),
                    )
                }
            }
        }
    }
}

private fun formatAcademicSummaryDate(
    summary: AcademicSummaryEntity,
    zone: ZoneId = ZoneId.systemDefault(),
): String {
    val parsedFromId = if (summary.id.startsWith("daily_gemini_")) {
        runCatching { LocalDate.parse(summary.id.removePrefix("daily_gemini_")) }.getOrNull()
    } else {
        null
    }
    val date = parsedFromId ?: Instant.ofEpochMilli(
        summary.windowStartMillis.takeIf { it > 0L } ?: summary.createdAt,
    ).atZone(zone).toLocalDate()
    return date.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.US))
}

private fun extractMessageSummaryBullets(rawText: String): List<String> {
    val rawLines = rawText.lines().map { it.trim() }.filter { it.isNotBlank() }
    val explicitBullets = rawLines.mapNotNull { line ->
        when {
            line.startsWith("•") -> "• " + line.removePrefix("•").trim()
            line.startsWith("- ") -> "• " + line.removePrefix("- ").trim()
            line.startsWith("* ") -> "• " + line.removePrefix("* ").trim()
            line.startsWith("– ") -> "• " + line.removePrefix("– ").trim()
            else -> null
        }?.takeIf { it.length > 2 }
    }
    if (explicitBullets.isNotEmpty()) return explicitBullets
    return rawLines.map { line ->
        val cleaned = line.replace("**", "").trimStart('#').trim()
        if (cleaned.startsWith("•")) cleaned else "• $cleaned"
    }
}
