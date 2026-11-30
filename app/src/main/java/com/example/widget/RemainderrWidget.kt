package com.example.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.currentState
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

private data class WidgetExamBadge(
    val label: String,
    val dotColor: Color,
    val textColor: Color,
    val backgroundColor: Color,
)

class RemainderrWidget : GlanceAppWidget() {

    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    companion object {
        val KEY_SELECTED_DATE = stringPreferencesKey("widget_selected_date")
    }

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val db = AppDatabase.getInstance(context)
        val (initialTasks, initialRegistrations) = withContext(Dispatchers.IO) {
            db.taskDao().getAllOnce() to db.examRegistrationDao().getAllOnce()
        }

        provideContent {
            val prefs = currentState<Preferences>()
            val allTasks by db.taskDao().observeAll().collectAsState(initial = initialTasks)
            val registrations by db.examRegistrationDao().observeAll().collectAsState(initial = initialRegistrations)

            val zone = ZoneId.systemDefault()
            val today = LocalDate.now(zone)
            val selectedDate = prefs[KEY_SELECTED_DATE]
                ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                ?: today

            val dayTasks = allTasks
                .filter { parseTaskLocalDate(it.date, zone) == selectedDate }
                .sortedWith(
                    compareBy<TaskEntity>(
                        { it.completed },
                        { parseTaskLocalTime(it.startTime, zone) ?: parseTaskLocalTime(it.endTime, zone) ?: LocalTime.MAX },
                        { it.title.lowercase(Locale.US) },
                    ),
                )

            val examBadge = buildExamBadge(registrations, today)

            WidgetContent(
                selectedDate = selectedDate,
                today = today,
                tasks = dayTasks,
                examBadge = examBadge,
                zone = zone,
            )
        }
    }

    private fun buildExamBadge(
        registrations: List<ExamRegistrationEntity>,
        today: LocalDate,
    ): WidgetExamBadge {
        val nextUpcoming = ExamCalculations.selectNextUpcomingExam(registrations, today)
        val tone = ExamCalculations.topCardTone(registrations, nextUpcoming, today)
        val hasPassedIncomplete = registrations.any { reg ->
            val d = ExamCalculations.parseDate(reg.examDate)
            !reg.isCompleted && d != null && d.isBefore(today)
        }

        val (dotColor, textColor, bgColor) = when (tone) {
            ExamCardTone.GREEN -> Triple(Color(0xFF2ECC71), Color(0xFF5CE092), Color(0xFF123020))
            ExamCardTone.YELLOW -> Triple(Color(0xFFF59E0B), Color(0xFFFBBF24), Color(0xFF33260B))
            ExamCardTone.RED -> Triple(Color(0xFFFF4D4D), Color(0xFFFF7A7A), Color(0xFF351316))
        }

        val label = when {
            registrations.isEmpty() -> "No Exam"
            hasPassedIncomplete -> "Exam Overdue"
            nextUpcoming == null -> "Exams Done"
            else -> {
                val examDate = ExamCalculations.parseDate(nextUpcoming.examDate)
                val days = examDate?.let { ChronoUnit.DAYS.between(today, it) }
                val regPrefix = if (nextUpcoming.isRegistered) "Reg" else "Unreg"
                when {
                    days == null -> regPrefix
                    days < 0L -> "$regPrefix • ${-days}d ago"
                    days == 0L -> "$regPrefix • Today"
                    else -> "$regPrefix • ${days}d"
                }
            }
        }

        return WidgetExamBadge(
            label = label,
            dotColor = dotColor,
            textColor = textColor,
            backgroundColor = bgColor,
        )
    }

    @Composable
    private fun WidgetContent(
        selectedDate: LocalDate,
        today: LocalDate,
        tasks: List<TaskEntity>,
        examBadge: WidgetExamBadge,
        zone: ZoneId,
    ) {
        val nowInstant = Instant.now()
        val isToday = selectedDate == today
        val dateTitle = when (selectedDate) {
            today -> "TODAY • ${selectedDate.format(DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)).uppercase(Locale.ENGLISH)}"
            today.plusDays(1) -> "TOMORROW • ${selectedDate.format(DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)).uppercase(Locale.ENGLISH)}"
            today.minusDays(1) -> "YESTERDAY • ${selectedDate.format(DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)).uppercase(Locale.ENGLISH)}"
            else -> selectedDate.format(DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH)).uppercase(Locale.ENGLISH)
        }

        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(Color(0xFF000000)),
        ) {
            // Top Bar: Date switcher + Exam registration badge
            Row(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .background(Color(0xFF000000))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = GlanceModifier
                        .size(28.dp)
                        .cornerRadius(14.dp)
                        .background(Color(0xFF1C1C1E))
                        .clickable(
                            actionRunCallback<ShiftWidgetDateAction>(
                                actionParametersOf(ShiftWidgetDateAction.KEY_DELTA_DAYS to -1L),
                            ),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "‹",
                        style = TextStyle(
                            color = ColorProvider(Color.White),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                }

                Spacer(modifier = GlanceModifier.width(6.dp))

                Column(
                    modifier = GlanceModifier
                        .defaultWeight()
                        .clickable(
                            if (isToday) {
                                actionStartActivity<MainActivity>()
                            } else {
                                actionRunCallback<ResetWidgetDateAction>()
                            },
                        ),
                    horizontalAlignment = Alignment.Start,
                ) {
                    Text(
                        text = dateTitle,
                        style = TextStyle(
                            color = ColorProvider(if (isToday) Color.White else Color(0xFF3A86FF)),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Start,
                        ),
                        maxLines = 1,
                    )
                    if (!isToday) {
                        Text(
                            text = "Tap for Today",
                            style = TextStyle(
                                color = ColorProvider(Color(0xFF8E8E93)),
                                fontSize = 10.sp,
                            ),
                            maxLines = 1,
                        )
                    }
                }

                Box(
                    modifier = GlanceModifier
                        .size(28.dp)
                        .cornerRadius(14.dp)
                        .background(Color(0xFF1C1C1E))
                        .clickable(
                            actionRunCallback<ShiftWidgetDateAction>(
                                actionParametersOf(ShiftWidgetDateAction.KEY_DELTA_DAYS to 1L),
                            ),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "›",
                        style = TextStyle(
                            color = ColorProvider(Color.White),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                }

                Spacer(modifier = GlanceModifier.width(6.dp))

                // Exam registration status badge
                Row(
                    modifier = GlanceModifier
                        .cornerRadius(12.dp)
                        .background(examBadge.backgroundColor)
                        .clickable(actionStartActivity<MainActivity>())
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = GlanceModifier
                            .size(7.dp)
                            .cornerRadius(4.dp)
                            .background(examBadge.dotColor),
                    ) {}
                    Spacer(modifier = GlanceModifier.width(5.dp))
                    Text(
                        text = examBadge.label,
                        style = TextStyle(
                            color = ColorProvider(examBadge.textColor),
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
                    .background(Color(0xFF2C2C2E)),
            ) {}

            if (tasks.isEmpty()) {
                Box(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .padding(12.dp)
                        .clickable(actionStartActivity<MainActivity>()),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "No tasks for ${selectedDate.format(DateTimeFormatter.ofPattern("MMM d", Locale.US))}",
                            style = TextStyle(
                                color = ColorProvider(Color(0xFFD2D2E2)),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                        Spacer(modifier = GlanceModifier.height(4.dp))
                        Text(
                            text = "Tap to open Tasks or switch date",
                            style = TextStyle(
                                color = ColorProvider(Color(0xFF8E8E93)),
                                fontSize = 11.sp,
                            ),
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                ) {
                    items(tasks) { item ->
                        val startTimeText = formatWidgetTime(item.startTime, zone)
                        val endTimeText = formatWidgetTime(item.endTime, zone)
                        val isOverdue = !item.completed && isTaskOverdue(item, selectedDate, today, nowInstant)
                        val accentColor = when {
                            item.completed -> Color(0xFF2ECC71)
                            isOverdue -> Color(0xFFFF4D4D)
                            else -> Color(0xFF3A86FF)
                        }
                        val titleColor = if (item.completed) Color(0xFF8E8E93) else Color.White
                        val timeColor = when {
                            item.completed -> Color(0xFF636366)
                            isOverdue -> Color(0xFFFF7A7A)
                            else -> Color(0xFF3A86FF)
                        }

                        Box(
                            modifier = GlanceModifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp),
                        ) {
                            Row(
                                modifier = GlanceModifier
                                    .fillMaxWidth()
                                    .cornerRadius(12.dp)
                                    .background(Color(0xFF1C1C1E))
                                    .padding(horizontal = 10.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                // Left colored accent bar
                                Box(
                                    modifier = GlanceModifier
                                        .width(3.dp)
                                        .height(26.dp)
                                        .cornerRadius(2.dp)
                                        .background(accentColor),
                                ) {}

                                Spacer(modifier = GlanceModifier.width(9.dp))

                                // Completion toggle button
                                Box(
                                    modifier = GlanceModifier
                                        .size(20.dp)
                                        .cornerRadius(10.dp)
                                        .background(
                                            if (item.completed) Color(0xFF2ECC71) else Color(0xFF2C2C2E),
                                        )
                                        .clickable(
                                            actionRunCallback<ToggleWidgetTaskAction>(
                                                actionParametersOf(
                                                    ToggleWidgetTaskAction.KEY_TASK_ID to item.id,
                                                    ToggleWidgetTaskAction.KEY_COMPLETED to item.completed,
                                                ),
                                            ),
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (item.completed) {
                                        Text(
                                            text = "✓",
                                            style = TextStyle(
                                                color = ColorProvider(Color.White),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                            ),
                                        )
                                    }
                                }

                                Spacer(modifier = GlanceModifier.width(9.dp))

                                // Title & optional description
                                Column(
                                    modifier = GlanceModifier
                                        .defaultWeight()
                                        .clickable(actionStartActivity<MainActivity>()),
                                ) {
                                    Text(
                                        text = item.title,
                                        style = TextStyle(
                                            color = ColorProvider(titleColor),
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                        ),
                                        maxLines = 1,
                                    )
                                    if (item.description.isNotBlank()) {
                                        Text(
                                            text = item.description,
                                            style = TextStyle(
                                                color = ColorProvider(Color(0xFF8E8E93)),
                                                fontSize = 11.sp,
                                            ),
                                            maxLines = 1,
                                        )
                                    }
                                }

                                Spacer(modifier = GlanceModifier.width(8.dp))

                                // Task time column
                                Column(
                                    modifier = GlanceModifier.clickable(actionStartActivity<MainActivity>()),
                                    horizontalAlignment = Alignment.End,
                                ) {
                                    when {
                                        startTimeText != null && endTimeText != null -> {
                                            Text(
                                                text = startTimeText,
                                                style = TextStyle(
                                                    color = ColorProvider(timeColor),
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                ),
                                                maxLines = 1,
                                            )
                                            Text(
                                                text = endTimeText,
                                                style = TextStyle(
                                                    color = ColorProvider(Color(0xFF8E8E93)),
                                                    fontSize = 10.sp,
                                                ),
                                                maxLines = 1,
                                            )
                                        }
                                        startTimeText != null -> {
                                            Text(
                                                text = startTimeText,
                                                style = TextStyle(
                                                    color = ColorProvider(timeColor),
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                ),
                                                maxLines = 1,
                                            )
                                        }
                                        endTimeText != null -> {
                                            Text(
                                                text = endTimeText,
                                                style = TextStyle(
                                                    color = ColorProvider(timeColor),
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                ),
                                                maxLines = 1,
                                            )
                                        }
                                        else -> {
                                            Text(
                                                text = "All day",
                                                style = TextStyle(
                                                    color = ColorProvider(Color(0xFF8E8E93)),
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Medium,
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

    private fun formatWidgetTime(iso: String?, zone: ZoneId): String? {
        val time = parseTaskLocalTime(iso, zone) ?: return null
        return time.format(DateTimeFormatter.ofPattern("h:mm a", Locale.US))
    }

    private fun isTaskOverdue(
        task: TaskEntity,
        taskDate: LocalDate,
        today: LocalDate,
        nowInstant: Instant,
    ): Boolean {
        val timeInstant = (task.endTime ?: task.startTime)
            ?.let { runCatching { Instant.parse(it) }.getOrNull() }
        if (timeInstant != null) {
            return timeInstant.isBefore(nowInstant)
        }
        return taskDate.isBefore(today)
    }
}

class ShiftWidgetDateAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val deltaDays = parameters[KEY_DELTA_DAYS] ?: 0L
        if (deltaDays == 0L) return
        val today = LocalDate.now(ZoneId.systemDefault())
        updateAppWidgetState(context, glanceId) { prefs ->
            val current = prefs[RemainderrWidget.KEY_SELECTED_DATE]
                ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                ?: today
            val nextDate = current.plusDays(deltaDays)
            if (nextDate == today) {
                prefs.remove(RemainderrWidget.KEY_SELECTED_DATE)
            } else {
                prefs[RemainderrWidget.KEY_SELECTED_DATE] = nextDate.toString()
            }
        }
        RemainderrWidget().update(context, glanceId)
    }

    companion object {
        val KEY_DELTA_DAYS = ActionParameters.Key<Long>("delta_days")
    }
}

class ResetWidgetDateAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        updateAppWidgetState(context, glanceId) { prefs ->
            prefs.remove(RemainderrWidget.KEY_SELECTED_DATE)
        }
        RemainderrWidget().update(context, glanceId)
    }
}

class ToggleWidgetTaskAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val taskId = parameters[KEY_TASK_ID] ?: return
        val currentCompleted = parameters[KEY_COMPLETED] ?: false
        withContext(Dispatchers.IO) {
            AppDatabase.getInstance(context).taskDao().updateCompleted(taskId, !currentCompleted)
        }
        RemainderrWidget().updateAll(context)
    }

    companion object {
        val KEY_TASK_ID = ActionParameters.Key<String>("task_id")
        val KEY_COMPLETED = ActionParameters.Key<Boolean>("completed")
    }
}

class RemainderrWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = RemainderrWidget()
}
