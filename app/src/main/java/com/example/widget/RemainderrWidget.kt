package com.example.widget

import android.content.Context
import androidx.compose.runtime.Composable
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
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.example.MainActivity
import com.example.data.local.AppDatabase
import com.example.data.local.TaskEntity
import com.example.ui.exams.ExamCalculations
import com.example.ui.exams.ExamCardTone
import com.example.ui.theme.DarkPalette
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private data class WidgetExamBadge(
    val label: String,
    val color: Color,
)

class RemainderrWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val db = AppDatabase.getInstance(context)
        val incompleteTasks = db.taskDao().getAllOnce()
            .filter { !it.completed }
            .sortedBy { it.date }

        val registrations = db.examRegistrationDao().getAllOnce()
        val today = LocalDate.now()
        val nextUpcoming = ExamCalculations.selectNextUpcomingExam(registrations, today)
        val tone = ExamCalculations.topCardTone(registrations, nextUpcoming, today)
        val badgeColor = ExamCalculations.toneColor(tone, DarkPalette)
        val hasPassedIncomplete = registrations.any { reg ->
            val d = ExamCalculations.parseDate(reg.examDate)
            !reg.isCompleted && d != null && d.isBefore(today)
        }

        val badgeLabel = when {
            registrations.isEmpty() -> "No Exam"
            nextUpcoming == null -> "Exams Done"
            else -> {
                val examDate = ExamCalculations.parseDate(nextUpcoming.examDate)
                val days = examDate?.let { ChronoUnit.DAYS.between(today, it) }
                when {
                    days == null -> "Exam"
                    days < 0L -> "Overdue ${-days}d"
                    hasPassedIncomplete -> "Overdue!"
                    days == 0L -> "Exam Today"
                    else -> "Exam ${days}d"
                }
            }
        }

        val todayStr = today
            .format(DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH))
            .uppercase(Locale.ENGLISH)

        provideContent {
            WidgetContent(
                tasks = incompleteTasks,
                dateLabel = todayStr,
                examBadge = WidgetExamBadge(label = badgeLabel, color = badgeColor),
            )
        }
    }

    @Composable
    private fun WidgetContent(
        tasks: List<TaskEntity>,
        dateLabel: String,
        examBadge: WidgetExamBadge,
    ) {
        val nowInstant = Instant.now()
        val zone = ZoneId.systemDefault()

        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(Color.Black)
                .clickable(actionStartActivity<MainActivity>()),
        ) {
            // Top Row Header with Date and Exam Status Badge
            Row(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .background(Color.Black)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = dateLabel,
                    style = TextStyle(
                        color = ColorProvider(Color.White),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Start,
                    ),
                    modifier = GlanceModifier.defaultWeight(),
                    maxLines = 1,
                )

                Spacer(modifier = GlanceModifier.width(8.dp))

                Row(
                    modifier = GlanceModifier
                        .cornerRadius(12.dp)
                        .background(examBadge.color.copy(alpha = 0.22f))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = GlanceModifier
                            .size(7.dp)
                            .cornerRadius(4.dp)
                            .background(examBadge.color),
                    ) {}
                    Spacer(modifier = GlanceModifier.width(5.dp))
                    Text(
                        text = examBadge.label,
                        style = TextStyle(
                            color = ColorProvider(examBadge.color),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        maxLines = 1,
                    )
                }
            }

            Box(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(Color.White),
            ) {}

            if (tasks.isEmpty()) {
                Box(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .padding(12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "No pending tasks",
                        style = TextStyle(
                            color = ColorProvider(Color(0xFF8E8E93)),
                            fontSize = 13.sp,
                        ),
                    )
                }
            } else {
                LazyColumn(
                    modifier = GlanceModifier.fillMaxSize(),
                ) {
                    items(tasks, itemId = { it.id.hashCode().toLong() }) { item ->
                        val parsedInstant = runCatching { Instant.parse(item.date) }.getOrNull()
                        val isOverdue = parsedInstant?.isBefore(nowInstant) == true
                        val monthDay = parsedInstant
                            ?.atZone(zone)
                            ?.toLocalDate()
                            ?.format(DateTimeFormatter.ofPattern("MM-dd", Locale.US))
                            ?: item.date.take(10).drop(5)
                        val displayTitle = "$monthDay - ${item.title}"
                        val dotColor = if (isOverdue) Color(0xFFFE8080) else Color(0xFF6B82F7)

                        Row(
                            modifier = GlanceModifier
                                .fillMaxWidth()
                                .background(Color.Black)
                                .padding(12.dp)
                                .clickable(actionStartActivity<MainActivity>()),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = GlanceModifier
                                    .size(12.dp)
                                    .cornerRadius(6.dp)
                                    .background(dotColor),
                            ) {}
                            Spacer(modifier = GlanceModifier.width(10.dp))
                            Text(
                                text = displayTitle,
                                style = TextStyle(
                                    color = ColorProvider(Color.White),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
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

class RemainderrWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = RemainderrWidget()
}
