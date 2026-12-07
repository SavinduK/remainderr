package com.example.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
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
import com.example.data.local.AppDatabase
import com.example.data.local.GeminiChatMessageEntity
import com.example.ui.tools.GeminiQuickAskActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private data class WidgetChatTurn(
    val id: String,
    val question: String,
    val hasImage: Boolean,
    val category: String,
    val answer: String?,
    val createdAt: Long,
)

class GeminiChatWidget : GlanceAppWidget() {

    companion object {
        const val DEST_GEMINI_CHAT = "gemini_chat"

        fun buildOpenChatAppIntent(context: Context): Intent {
            return Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                data = Uri.parse("remainderr://open/$DEST_GEMINI_CHAT")
                putExtra(RemainderrWidget.EXTRA_WIDGET_DESTINATION, DEST_GEMINI_CHAT)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
        }

        fun buildQuickAskIntent(context: Context): Intent {
            return Intent(context, GeminiQuickAskActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                data = Uri.parse("remainderr://quick_ask")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
        }
    }

    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val db = AppDatabase.getInstance(context)
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val todayIso = today.toString()

        val initialToday = withContext(Dispatchers.IO) {
            db.geminiChatMessageDao().getByDayOnce(todayIso)
        }

        provideContent {
            val todayMessages by db.geminiChatMessageDao()
                .observeByDay(todayIso)
                .collectAsState(initial = initialToday)

            val turns = pairMessagesIntoTurns(todayMessages).reversed()

            GeminiChatWidgetRoot(
                today = today,
                turns = turns,
                zone = zone,
            )
        }
    }

    private fun pairMessagesIntoTurns(
        messages: List<GeminiChatMessageEntity>,
    ): List<WidgetChatTurn> {
        val sorted = messages.sortedBy { it.createdAt }
        val turns = mutableListOf<WidgetChatTurn>()
        for (msg in sorted) {
            val cat = msg.category.trim()
            if (msg.role == GeminiChatMessageEntity.ROLE_USER) {
                turns.add(
                    WidgetChatTurn(
                        id = msg.id,
                        question = msg.content.trim(),
                        hasImage = !msg.imagePath.isNullOrBlank(),
                        category = cat,
                        answer = null,
                        createdAt = msg.createdAt,
                    ),
                )
            } else {
                val lastIdx = turns.lastIndex
                if (lastIdx >= 0 && turns[lastIdx].answer == null) {
                    val prev = turns[lastIdx]
                    turns[lastIdx] = prev.copy(
                        answer = msg.content.trim(),
                        category = cat.ifBlank { prev.category },
                    )
                } else {
                    turns.add(
                        WidgetChatTurn(
                            id = msg.id,
                            question = "",
                            hasImage = false,
                            category = cat,
                            answer = msg.content.trim(),
                            createdAt = msg.createdAt,
                        ),
                    )
                }
            }
        }
        return turns
    }

    @Composable
    private fun GeminiChatWidgetRoot(
        today: LocalDate,
        turns: List<WidgetChatTurn>,
        zone: ZoneId,
    ) {
        val context = LocalContext.current
        val openChatAction = actionStartActivity(buildOpenChatAppIntent(context))
        val quickAskAction = actionStartActivity(buildQuickAskIntent(context))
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
                        .background(Color(0x553A86FF))
                        .clickable(openChatAction)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = "GEMINI CHAT",
                        style = TextStyle(
                            color = ColorProvider(Color(0xFF93C5FD)),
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

                Spacer(modifier = GlanceModifier.width(6.dp))

                Box(
                    modifier = GlanceModifier
                        .cornerRadius(10.dp)
                        .background(Color(0x30FFFFFF))
                        .clickable(actionRunCallback<RefreshGeminiChatWidgetAction>())
                        .padding(horizontal = 7.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        provider = ImageProvider(R.drawable.ic_widget_refresh),
                        contentDescription = "Refresh today's chats",
                        colorFilter = ColorFilter.tint(ColorProvider(Color.White)),
                        modifier = GlanceModifier.size(13.dp),
                    )
                }
            }

            // Body: Today's chats
            Box(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .defaultWeight(),
            ) {
                if (turns.isEmpty()) {
                    Box(
                        modifier = GlanceModifier
                            .fillMaxSize()
                            .clickable(quickAskAction),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "No Gemini chats today.\nTap below to ask a focused question.",
                            style = TextStyle(
                                color = ColorProvider(Color(0xB8FFFFFF)),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center,
                            ),
                        )
                    }
                } else {
                    val timeFmt = DateTimeFormatter.ofPattern("h:mm a", Locale.US)
                    LazyColumn(modifier = GlanceModifier.fillMaxSize()) {
                        items(turns) { turn ->
                            val timeStr = runCatching {
                                Instant.ofEpochMilli(turn.createdAt).atZone(zone).format(timeFmt)
                            }.getOrDefault("")
                            Column(
                                modifier = GlanceModifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp),
                            ) {
                                Column(
                                    modifier = GlanceModifier
                                        .fillMaxWidth()
                                        .cornerRadius(12.dp)
                                        .background(Color(0x28FFFFFF))
                                        .clickable(openChatAction)
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                ) {
                                    if (turn.question.isNotBlank() || turn.hasImage) {
                                        val qPrefix = if (turn.hasImage) "Q [Photo]: " else "Q: "
                                        val qText = turn.question.ifBlank { "Shared image" }
                                        val metaLabel = buildString {
                                            if (turn.category.isNotBlank()) {
                                                append(turn.category)
                                            }
                                            if (timeStr.isNotBlank()) {
                                                if (isNotEmpty()) append(" • ")
                                                append(timeStr)
                                            }
                                        }
                                        Row(
                                            modifier = GlanceModifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = "$qPrefix$qText",
                                                style = TextStyle(
                                                    color = ColorProvider(Color(0xFF93C5FD)),
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                ),
                                                modifier = GlanceModifier.defaultWeight(),
                                                maxLines = 2,
                                            )
                                            if (metaLabel.isNotBlank()) {
                                                Spacer(modifier = GlanceModifier.width(6.dp))
                                                Text(
                                                    text = metaLabel,
                                                    style = TextStyle(
                                                        color = ColorProvider(Color(0xA6FFFFFF)),
                                                        fontSize = 9.5.sp,
                                                        fontWeight = FontWeight.Medium,
                                                    ),
                                                    maxLines = 1,
                                                )
                                            }
                                        }
                                        Spacer(modifier = GlanceModifier.height(4.dp))
                                    }

                                    Text(
                                        text = turn.answer ?: "Waiting for summarized reply…",
                                        style = TextStyle(
                                            color = ColorProvider(
                                                if (turn.answer != null) Color.White else Color(0x99FFFFFF),
                                            ),
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Normal,
                                        ),
                                        maxLines = 10,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = GlanceModifier.height(8.dp))

            // Bottom Quick-Ask Input Bar
            Row(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .cornerRadius(14.dp)
                    .background(Color(0x32FFFFFF))
                    .clickable(quickAskAction)
                    .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Ask Gemini a question…",
                    style = TextStyle(
                        color = ColorProvider(Color(0xCCFFFFFF)),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    modifier = GlanceModifier.defaultWeight(),
                    maxLines = 1,
                )

                Spacer(modifier = GlanceModifier.width(8.dp))

                Row(
                    modifier = GlanceModifier
                        .cornerRadius(10.dp)
                        .background(Color(0xFF0A84FF))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(
                        provider = ImageProvider(R.drawable.ic_widget_send),
                        contentDescription = "Ask Gemini",
                        colorFilter = ColorFilter.tint(ColorProvider(Color.White)),
                        modifier = GlanceModifier.size(13.dp),
                    )
                    Spacer(modifier = GlanceModifier.width(4.dp))
                    Text(
                        text = "Ask",
                        style = TextStyle(
                            color = ColorProvider(Color.White),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

class RefreshGeminiChatWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        GeminiChatWidget().updateAll(context)
    }
}

class GeminiChatWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GeminiChatWidget()
}
