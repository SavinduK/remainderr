package com.example.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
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
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.example.MainActivity
import com.example.data.local.AppDatabase
import com.example.data.local.ExamRegistrationEntity
import com.example.data.local.TaskEntity
import com.example.ui.exams.ExamCalculations
import com.example.ui.exams.ExamCardTone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private data class WidgetExamSummary(
    val label: String,
    val textColor: Color,
    val pillColor: Color,
)

class RemainderrWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val db = AppDatabase.getInstance(context)
        val (initialTasks, initialRegistrations) = withContext(Dispatchers.IO) {
            db.taskDao().getAllOnce() to db.examRegistrationDao().getAllOnce()
        }

        provideContent {
            val allTasks by db.taskDao().observeAll().collectAsState(initial = initialTasks)
            val registrations by db.examRegistrationDao().observeAll().collectAsState(initial = initialRegistrations)

            val zone = ZoneId.systemDefault()
            val today = LocalDate.now(zone)

            val topPinnedTask = allTasks
                .filter { it.isPinned }
                .sortedWith(
                    compareBy<TaskEntity>(
                        { it.completed },
                        { parseTaskLocalDate(it.date, zone) ?: LocalDate.MAX },
                        { parseTaskLocalTime(it.startTime, zone) ?: parseTaskLocalTime(it.endTime, zone) ?: LocalTime.MAX },
                        { it.title.lowercase(Locale.US) },
                    ),
                )
                .firstOrNull()

            val visibleTasks = allTasks
                .filter { task ->
                    task.id != topPinnedTask?.id &&
                        (task.isPinned || parseTaskLocalDate(task.date, zone) == today)
                }
                .sortedWith(
                    compareBy<TaskEntity>(
                        { it.completed },
                        { !it.isPinned },
                        { parseTaskLocalTime(it.startTime, zone) ?: parseTaskLocalTime(it.endTime, zone) ?: LocalTime.MAX },
                        { it.title.lowercase(Locale.US) },
                    ),
                )

            val examSummary = buildExamSummary(registrations, today)

            WidgetContent(
                today = today,
                topPinnedTask = topPinnedTask,
                tasks = visibleTasks,
                examSummary = examSummary,
                zone = zone,
            )
        }
    }

    private fun buildExamSummary(
        registrations: List<ExamRegistrationEntity>,
        today: LocalDate,
    ): WidgetExamSummary {
        val nextUpcoming = ExamCalculations.selectNextUpcomingExam(registrations, today)
        val tone = ExamCalculations.topCardTone(registrations, nextUpcoming, today)

        val (textColor, pillColor) = when (tone) {
            ExamCardTone.GREEN -> Color(0xFF7CF0A8) to Color(0x5516402B)
            ExamCardTone.YELLOW -> Color(0xFFFDE047) to Color(0x5542310A)
            ExamCardTone.RED -> Color(0xFFFF8E8E) to Color(0x5545161A)
        }

        val label = when {
            registrations.isEmpty() -> "No Exam"
            nextUpcoming == null -> "Exams Done"
            else -> {
                val shortName = shortenExamName(nextUpcoming.examName, maxChars = 16)
                val examDate = ExamCalculations.parseDate(nextUpcoming.examDate)
                val days = examDate?.let { ChronoUnit.DAYS.between(today, it) }
                when {
                    days == null -> shortName
                    days < 0L -> "$shortName • ${-days}d overdue"
                    days == 0L -> "$shortName • Today"
                    else -> "$shortName • ${days}d"
                }
            }
        }

        return WidgetExamSummary(
            label = label,
            textColor = textColor,
            pillColor = pillColor,
        )
    }

    private fun shortenExamName(name: String, maxChars: Int): String {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return "Exam"
        if (trimmed.length <= maxChars) return trimmed
        return trimmed.take(maxChars - 1).trimEnd() + "…"
    }

    @Composable
    private fun WidgetContent(
        today: LocalDate,
        topPinnedTask: TaskEntity?,
        tasks: List<TaskEntity>,
        examSummary: WidgetExamSummary,
        zone: ZoneId,
    ) {
        val dateLabel = today
            .format(DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH))
            .uppercase(Locale.ENGLISH)

        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .cornerRadius(20.dp)
                .background(Color(0x5C0A0A0E))
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            // Minimal Header: Today's date + Exam name & days to come
            Row(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .clickable(actionStartActivity<MainActivity>())
                    .padding(bottom = if (topPinnedTask != null) 8.dp else 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = GlanceModifier
                        .cornerRadius(10.dp)
                        .background(Color(0x663A86FF))
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = dateLabel,
                        style = TextStyle(
                            color = ColorProvider(Color(0xFFDCEBFF)),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Start,
                        ),
                        maxLines = 1,
                    )
                }

                Spacer(modifier = GlanceModifier.width(10.dp))

                Box(
                    modifier = GlanceModifier.defaultWeight(),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Box(
                        modifier = GlanceModifier
                            .cornerRadius(10.dp)
                            .background(examSummary.pillColor)
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = examSummary.label,
                            style = TextStyle(
                                color = ColorProvider(examSummary.textColor),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.End,
                            ),
                            maxLines = 1,
                        )
                    }
                }
            }

            if (topPinnedTask != null) {
                val pinnedDateLabel = parseTaskLocalDate(topPinnedTask.date, zone)
                    ?.format(DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH))
                    ?.uppercase(Locale.ENGLISH)
                    ?: topPinnedTask.date.take(10)
                val pinnedTimeLabel = formatTaskTimeOnly(topPinnedTask.startTime, topPinnedTask.endTime, zone)

                Box(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                ) {
                    Row(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .cornerRadius(24.dp)
                            .background(Color(0x423A86FF))
                            .clickable(actionStartActivity<MainActivity>())
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = GlanceModifier
                                .cornerRadius(14.dp)
                                .background(Color(0x753A86FF))
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            Text(
                                text = pinnedDateLabel,
                                style = TextStyle(
                                    color = ColorProvider(Color(0xFFEAF2FF)),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                                maxLines = 1,
                            )
                        }

                        Spacer(modifier = GlanceModifier.width(8.dp))

                        Text(
                            text = topPinnedTask.title,
                            style = TextStyle(
                                color = ColorProvider(
                                    if (topPinnedTask.completed) Color(0x99FFFFFF) else Color.White,
                                ),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            modifier = GlanceModifier.defaultWeight(),
                            maxLines = 1,
                        )

                        if (pinnedTimeLabel != null) {
                            Spacer(modifier = GlanceModifier.width(8.dp))
                            Text(
                                text = pinnedTimeLabel,
                                style = TextStyle(
                                    color = ColorProvider(Color(0xCCDAE6FF)),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    textAlign = TextAlign.End,
                                ),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            if (tasks.isEmpty()) {
                val emptyText = if (topPinnedTask != null && parseTaskLocalDate(topPinnedTask.date, zone) == today) {
                    "No other tasks today"
                } else {
                    "No tasks today"
                }
                Box(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .clickable(actionStartActivity<MainActivity>()),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = emptyText,
                        style = TextStyle(
                            color = ColorProvider(Color(0xB8FFFFFF)),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                    )
                }
            } else {
                LazyColumn(
                    modifier = GlanceModifier.fillMaxSize(),
                ) {
                    items(tasks) { item ->
                        val timeText = formatTaskTimeOrDate(item.date, item.startTime, item.endTime, zone)
                        val titleColor = if (item.completed) Color(0x88FFFFFF) else Color.White
                        val timeColor = if (item.completed) Color(0x66FFFFFF) else Color(0xCCDAE6FF)

                        Row(
                            modifier = GlanceModifier
                                .fillMaxWidth()
                                .clickable(actionStartActivity<MainActivity>())
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = item.title,
                                style = TextStyle(
                                    color = ColorProvider(titleColor),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                                modifier = GlanceModifier.defaultWeight(),
                                maxLines = 1,
                            )

                            Spacer(modifier = GlanceModifier.width(12.dp))

                            Text(
                                text = timeText,
                                style = TextStyle(
                                    color = ColorProvider(timeColor),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Normal,
                                    textAlign = TextAlign.End,
                                ),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }

    private fun parseTaskLocalDate(iso: String, zone: ZoneId): LocalDate? {
        return runCatching { Instant.parse(iso).atZone(zone).toLocalDate() }.getOrNull()
            ?: runCatching { LocalDate.parse(iso.take(10)) }.getOrNull()
    }

    private fun parseTaskLocalTime(iso: String?, zone: ZoneId): LocalTime? {
        if (iso.isNullOrBlank()) return null
        return runCatching { Instant.parse(iso).atZone(zone).toLocalTime() }.getOrNull()
    }

    private fun formatTaskTimeOrDate(
        dateIso: String,
        startIso: String?,
        endIso: String?,
        zone: ZoneId,
    ): String {
        return formatTaskTimeOnly(startIso, endIso, zone)
            ?: parseTaskLocalDate(dateIso, zone)
                ?.format(DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH))
            ?: ""
    }

    private fun formatTaskTimeOnly(
        startIso: String?,
        endIso: String?,
        zone: ZoneId,
    ): String? {
        val start = parseTaskLocalTime(startIso, zone)
        val end = parseTaskLocalTime(endIso, zone)
        val timeFmt = DateTimeFormatter.ofPattern("h:mm a", Locale.US)
        val noPeriodFmt = DateTimeFormatter.ofPattern("h:mm", Locale.US)
        return when {
            start != null && end != null -> {
                val startAmPm = start.hour < 12
                val endAmPm = end.hour < 12
                if (startAmPm == endAmPm) {
                    "${start.format(noPeriodFmt)}–${end.format(timeFmt)}"
                } else {
                    "${start.format(timeFmt)}–${end.format(timeFmt)}"
                }
            }
            start != null -> start.format(timeFmt)
            end != null -> end.format(timeFmt)
            else -> null
        }
    }
}

class RemainderrWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = RemainderrWidget()
}
