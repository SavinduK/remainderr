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
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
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
import com.example.R
import com.example.RemainderrApplication
import com.example.data.local.AcademicSummaryEntity
import com.example.data.local.AppDatabase
import com.example.data.local.EmailBatchSummaryEntity
import com.example.data.local.ExamRegistrationEntity
import com.example.data.local.ScheduledAiRequestEntity
import com.example.data.local.ScheduledAiResultEntity
import com.example.data.local.SecureConfigStore
import com.example.data.local.TaskEntity
import com.example.notifications.DailySummaryCoordinator
import com.example.notifications.DailySummaryOutcome
import com.example.notifications.ScheduledAiCoordinator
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

private data class InitialWidgetSnapshot(
    val tasks: List<TaskEntity>,
    val registrations: List<ExamRegistrationEntity>,
    val academicSummaries: List<AcademicSummaryEntity>,
    val emailSummaries: List<EmailBatchSummaryEntity>,
    val scheduledResults: List<ScheduledAiResultEntity>,
)

class RemainderrWidget : GlanceAppWidget() {

    companion object {
        const val PAGE_TASKS = 0
        const val PAGE_EMAIL_SUMMARIES = 1
        const val PAGE_MSG_SUMMARIES = 2
        const val PAGE_SCHEDULED_AI = 3
        const val PAGE_COUNT = 4

        const val EXTRA_WIDGET_DESTINATION = "widget_destination"
        const val DEST_TASKS = "tasks"
        const val DEST_EXAMS = "exams"
        const val DEST_MSG_SUMMARIES = "msg_updates"
        const val DEST_EMAIL_TRACKING = "email_tracking"
        const val DEST_SCHEDULED_AI = "scheduled_ai"

        val KEY_WIDGET_PAGE = intPreferencesKey("widget_page")
        val KEY_IS_REFRESHING = booleanPreferencesKey("widget_is_refreshing")
        val KEY_REFRESH_STATUS = stringPreferencesKey("widget_refresh_status")
        val PARAM_TARGET_PAGE = ActionParameters.Key<Int>("target_page")

        fun buildOpenAppIntent(context: Context, destination: String): Intent {
            return Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                data = Uri.parse("remainderr://open/$destination")
                putExtra(EXTRA_WIDGET_DESTINATION, destination)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
        }
    }

    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val db = AppDatabase.getInstance(context)
        val initial = withContext(Dispatchers.IO) {
            InitialWidgetSnapshot(
                tasks = db.taskDao().getAllOnce(),
                registrations = db.examRegistrationDao().getAllOnce(),
                academicSummaries = db.academicSummaryDao().getAllOnce(),
                emailSummaries = db.emailBatchSummaryDao().getAllOnce(),
                scheduledResults = db.scheduledAiResultDao().getAllOnce(),
            )
        }

        provideContent {
            val prefs = currentState<Preferences>()
            val rawPage = prefs[KEY_WIDGET_PAGE] ?: PAGE_TASKS
            val currentPage = ((rawPage % PAGE_COUNT) + PAGE_COUNT) % PAGE_COUNT
            val isRefreshing = prefs[KEY_IS_REFRESHING] ?: false
            val refreshStatus = prefs[KEY_REFRESH_STATUS].orEmpty()

            val allTasks by db.taskDao().observeAll().collectAsState(initial = initial.tasks)
            val registrations by db.examRegistrationDao().observeAll().collectAsState(initial = initial.registrations)
            val academicSummaries by db.academicSummaryDao().observeAll().collectAsState(initial = initial.academicSummaries)
            val emailSummaries by db.emailBatchSummaryDao().observeAll().collectAsState(initial = initial.emailSummaries)
            val scheduledResults by db.scheduledAiResultDao().observeAll().collectAsState(initial = initial.scheduledResults)

            val zone = ZoneId.systemDefault()
            val today = LocalDate.now(zone)

            val headerTask = allTasks.firstOrNull { it.isHeaderPinned }

            val normalPinnedTasks = allTasks
                .filter { it.isPinned && !it.isHeaderPinned }
                .sortedWith(
                    compareBy<TaskEntity>(
                        { it.completed },
                        { parseTaskLocalDate(it.date, zone) ?: LocalDate.MAX },
                        { parseTaskLocalTime(it.startTime, zone) ?: parseTaskLocalTime(it.endTime, zone) ?: LocalTime.MAX },
                        { it.title.lowercase(Locale.US) },
                    ),
                )

            val dailyTasks = allTasks
                .filter { task ->
                    !task.isPinned && !task.isHeaderPinned && parseTaskLocalDate(task.date, zone) == today
                }
                .sortedWith(
                    compareBy<TaskEntity>(
                        { it.completed },
                        { parseTaskLocalTime(it.startTime, zone) ?: parseTaskLocalTime(it.endTime, zone) ?: LocalTime.MAX },
                        { it.title.lowercase(Locale.US) },
                    ),
                )

            val combinedTasks = normalPinnedTasks + dailyTasks

            val latestMsgSummaries = academicSummaries
                .filter { it.id.startsWith("daily_gemini_") || it.id.startsWith("gemini_") }
                .sortedByDescending { maxOf(it.windowEndMillis, it.createdAt) }
                .take(8)

            val latestEmailSummaries = emailSummaries
                .sortedByDescending { maxOf(it.batchEndMillis, it.createdAt) }
                .take(8)

            val latestScheduledResults = scheduledResults
                .sortedWith(
                    compareBy<ScheduledAiResultEntity>(
                        { it.queryPrompt.trim().lowercase(Locale.US) },
                        { -it.createdAt },
                    ),
                )
                .take(8)

            val examSummary = buildExamSummary(registrations, today)

            WidgetRoot(
                currentPage = currentPage,
                today = today,
                headerTask = headerTask,
                tasks = combinedTasks,
                examSummary = examSummary,
                msgSummaries = latestMsgSummaries,
                emailSummaries = latestEmailSummaries,
                scheduledResults = latestScheduledResults,
                isRefreshing = isRefreshing,
                refreshStatus = refreshStatus,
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
    private fun WidgetRoot(
        currentPage: Int,
        today: LocalDate,
        headerTask: TaskEntity?,
        tasks: List<TaskEntity>,
        examSummary: WidgetExamSummary,
        msgSummaries: List<AcademicSummaryEntity>,
        emailSummaries: List<EmailBatchSummaryEntity>,
        scheduledResults: List<ScheduledAiResultEntity>,
        isRefreshing: Boolean,
        refreshStatus: String,
        zone: ZoneId,
    ) {
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .cornerRadius(20.dp)
                .background(Color(0x5C0A0A0E))
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Box(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .defaultWeight(),
            ) {
                when (currentPage) {
                    PAGE_MSG_SUMMARIES -> MsgSummariesPage(
                        summaries = msgSummaries,
                        isRefreshing = isRefreshing,
                        refreshStatus = refreshStatus,
                        zone = zone,
                    )
                    PAGE_EMAIL_SUMMARIES -> EmailSummariesPage(
                        summaries = emailSummaries,
                        isRefreshing = isRefreshing,
                        refreshStatus = refreshStatus,
                        zone = zone,
                    )
                    PAGE_SCHEDULED_AI -> ScheduledAiPage(
                        results = scheduledResults,
                        isRefreshing = isRefreshing,
                        refreshStatus = refreshStatus,
                        zone = zone,
                    )
                    else -> TasksPage(
                        today = today,
                        headerTask = headerTask,
                        tasks = tasks,
                        examSummary = examSummary,
                        zone = zone,
                    )
                }
            }

            Spacer(modifier = GlanceModifier.height(8.dp))

            WidgetBottomNavBar(
                currentPage = currentPage,
                isRefreshing = isRefreshing,
            )
        }
    }

    @Composable
    private fun TasksPage(
        today: LocalDate,
        headerTask: TaskEntity?,
        tasks: List<TaskEntity>,
        examSummary: WidgetExamSummary,
        zone: ZoneId,
    ) {
        val context = LocalContext.current
        val openTasksAction = actionStartActivity(buildOpenAppIntent(context, DEST_TASKS))
        val openExamsAction = actionStartActivity(buildOpenAppIntent(context, DEST_EXAMS))
        val dateLabel = today
            .format(DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH))
            .uppercase(Locale.ENGLISH)

        Column(modifier = GlanceModifier.fillMaxSize()) {
            // Header: Today's date + optional light green Header-pinned task pill + Exam label
            Row(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = GlanceModifier
                        .cornerRadius(10.dp)
                        .background(Color(0x663A86FF))
                        .clickable(openTasksAction)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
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

                if (headerTask != null) {
                    val pinnedDateLabel = parseTaskLocalDate(headerTask.date, zone)
                        ?.format(DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH))
                        ?.uppercase(Locale.ENGLISH)
                        ?: headerTask.date.take(10)

                    Spacer(modifier = GlanceModifier.width(6.dp))

                    Box(
                        modifier = GlanceModifier
                            .defaultWeight()
                            .cornerRadius(24.dp)
                            .background(Color(0x4534C759))
                            .clickable(openTasksAction)
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text(
                            text = "$pinnedDateLabel • ${headerTask.title}",
                            style = TextStyle(
                                color = ColorProvider(
                                    if (headerTask.completed) Color(0x99DCFCE7) else Color(0xFFE6FFEF),
                                ),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            maxLines = 1,
                        )
                    }

                    Spacer(modifier = GlanceModifier.width(6.dp))
                } else {
                    Spacer(
                        modifier = GlanceModifier
                            .defaultWeight()
                            .clickable(openTasksAction),
                    )
                }

                Box(
                    modifier = GlanceModifier
                        .cornerRadius(10.dp)
                        .background(examSummary.pillColor)
                        .clickable(openExamsAction)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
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

            if (tasks.isEmpty()) {
                val emptyText = if (headerTask != null && parseTaskLocalDate(headerTask.date, zone) == today) {
                    "No other tasks today"
                } else {
                    "No tasks today"
                }
                Box(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .clickable(openTasksAction),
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
                                .clickable(openTasksAction)
                                .padding(vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (item.isPinned) {
                                Image(
                                    provider = ImageProvider(R.drawable.ic_widget_pin),
                                    contentDescription = "Pinned",
                                    colorFilter = ColorFilter.tint(
                                        ColorProvider(if (item.completed) Color(0x778FB8FF) else Color(0xFF8FB8FF)),
                                    ),
                                    modifier = GlanceModifier.size(13.dp),
                                )
                                Spacer(modifier = GlanceModifier.width(6.dp))
                            }

                            Text(
                                text = item.title,
                                style = TextStyle(
                                    color = ColorProvider(titleColor),
                                    fontSize = 13.sp,
                                    fontWeight = if (item.isPinned) FontWeight.Bold else FontWeight.Medium,
                                ),
                                modifier = GlanceModifier.defaultWeight(),
                                maxLines = 1,
                            )

                            Spacer(modifier = GlanceModifier.width(10.dp))

                            Text(
                                text = timeText,
                                style = TextStyle(
                                    color = ColorProvider(timeColor),
                                    fontSize = 11.sp,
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

    @Composable
    private fun MsgSummariesPage(
        summaries: List<AcademicSummaryEntity>,
        isRefreshing: Boolean,
        refreshStatus: String,
        zone: ZoneId,
    ) {
        val context = LocalContext.current
        val openMsgsAction = actionStartActivity(buildOpenAppIntent(context, DEST_MSG_SUMMARIES))

        Column(modifier = GlanceModifier.fillMaxSize()) {
            SummaryPageHeader(
                title = "MSG UPDATES",
                pillColor = Color(0x663A86FF),
                titleColor = Color(0xFFDCEBFF),
                destination = DEST_MSG_SUMMARIES,
                isRefreshing = isRefreshing,
                refreshStatus = refreshStatus,
            )

            if (summaries.isEmpty()) {
                Box(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .clickable(openMsgsAction),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "No message summaries yet.\nTap Refresh to summarize new updates.",
                        style = TextStyle(
                            color = ColorProvider(Color(0xB8FFFFFF)),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                        ),
                    )
                }
            } else {
                LazyColumn(
                    modifier = GlanceModifier.fillMaxSize(),
                ) {
                    items(summaries) { item ->
                        val dateLabel = formatWidgetAcademicDate(item, zone)
                        val bodyText = sortSummaryBulletsAlphabetically(item.summaryText)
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
                                    .clickable(openMsgsAction)
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                            ) {
                                Text(
                                    text = dateLabel,
                                    style = TextStyle(
                                        color = ColorProvider(Color(0xFF93C5FD)),
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    maxLines = 1,
                                )
                                Spacer(modifier = GlanceModifier.height(4.dp))
                                Text(
                                    text = bodyText,
                                    style = TextStyle(
                                        color = ColorProvider(Color.White),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Normal,
                                    ),
                                    maxLines = 14,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun EmailSummariesPage(
        summaries: List<EmailBatchSummaryEntity>,
        isRefreshing: Boolean,
        refreshStatus: String,
        zone: ZoneId,
    ) {
        val context = LocalContext.current
        val openEmailsAction = actionStartActivity(buildOpenAppIntent(context, DEST_EMAIL_TRACKING))

        Column(modifier = GlanceModifier.fillMaxSize()) {
            SummaryPageHeader(
                title = "EMAIL BRIEFS",
                pillColor = Color(0x5516402B),
                titleColor = Color(0xFF7CF0A8),
                destination = DEST_EMAIL_TRACKING,
                isRefreshing = isRefreshing,
                refreshStatus = refreshStatus,
            )

            if (summaries.isEmpty()) {
                Box(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .clickable(openEmailsAction),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "No email summaries yet.\nFetch mails in Settings → Email Tracking, then tap Refresh.",
                        style = TextStyle(
                            color = ColorProvider(Color(0xB8FFFFFF)),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                        ),
                    )
                }
            } else {
                LazyColumn(
                    modifier = GlanceModifier.fillMaxSize(),
                ) {
                    items(summaries) { item ->
                        val dateLabel = formatWidgetEmailDate(item, zone)
                        val bodyText = sortSummaryBulletsAlphabetically(item.summaryText)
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
                                    .clickable(openEmailsAction)
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                            ) {
                                Text(
                                    text = dateLabel,
                                    style = TextStyle(
                                        color = ColorProvider(Color(0xFF7CF0A8)),
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    maxLines = 1,
                                )
                                Spacer(modifier = GlanceModifier.height(4.dp))
                                Text(
                                    text = bodyText,
                                    style = TextStyle(
                                        color = ColorProvider(Color.White),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Normal,
                                    ),
                                    maxLines = 14,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun ScheduledAiPage(
        results: List<ScheduledAiResultEntity>,
        isRefreshing: Boolean,
        refreshStatus: String,
        zone: ZoneId,
    ) {
        val context = LocalContext.current
        val openScheduledAction = actionStartActivity(buildOpenAppIntent(context, DEST_SCHEDULED_AI))

        Column(modifier = GlanceModifier.fillMaxSize()) {
            SummaryPageHeader(
                title = "SCHEDULED",
                pillColor = Color(0x557C3AED),
                titleColor = Color(0xFFD8B4FE),
                destination = DEST_SCHEDULED_AI,
                isRefreshing = isRefreshing,
                refreshStatus = refreshStatus,
            )

            if (results.isEmpty()) {
                Box(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .clickable(openScheduledAction),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "No scheduled digests yet.\nAdd schedules in Settings → Scheduled AI, then tap Refresh.",
                        style = TextStyle(
                            color = ColorProvider(Color(0xB8FFFFFF)),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                        ),
                    )
                }
            } else {
                val dateFmt = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.US)
                LazyColumn(
                    modifier = GlanceModifier.fillMaxSize(),
                ) {
                    items(results) { item ->
                        val dateLabel = Instant.ofEpochMilli(item.createdAt)
                            .atZone(zone)
                            .toLocalDate()
                            .format(dateFmt)
                        val freqLabel = if (item.frequency == ScheduledAiRequestEntity.FREQ_MONTHLY) {
                            "Monthly"
                        } else {
                            "Weekly"
                        }
                        val bodyText = sortSummaryBulletsAlphabetically(item.summaryText)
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
                                    .clickable(openScheduledAction)
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                            ) {
                                Text(
                                    text = "$dateLabel • $freqLabel",
                                    style = TextStyle(
                                        color = ColorProvider(Color(0xFFD8B4FE)),
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    maxLines = 1,
                                )
                                Spacer(modifier = GlanceModifier.height(3.dp))
                                Text(
                                    text = item.queryPrompt,
                                    style = TextStyle(
                                        color = ColorProvider(Color(0xFFE5E7EB)),
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    maxLines = 2,
                                )
                                Spacer(modifier = GlanceModifier.height(4.dp))
                                Text(
                                    text = bodyText,
                                    style = TextStyle(
                                        color = ColorProvider(Color.White),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Normal,
                                    ),
                                    maxLines = 14,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun SummaryPageHeader(
        title: String,
        pillColor: Color,
        titleColor: Color,
        destination: String,
        isRefreshing: Boolean,
        refreshStatus: String,
    ) {
        val context = LocalContext.current
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = GlanceModifier
                    .cornerRadius(10.dp)
                    .background(pillColor)
                    .clickable(actionStartActivity(buildOpenAppIntent(context, destination)))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Text(
                    text = title,
                    style = TextStyle(
                        color = ColorProvider(titleColor),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                )
            }

            Spacer(modifier = GlanceModifier.width(6.dp))

            val statusLabel = when {
                isRefreshing -> "Refreshing…"
                refreshStatus.isNotBlank() -> refreshStatus
                else -> ""
            }
            Text(
                text = statusLabel,
                style = TextStyle(
                    color = ColorProvider(Color(0xA8FFFFFF)),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                ),
                modifier = GlanceModifier.defaultWeight(),
                maxLines = 1,
            )

            Spacer(modifier = GlanceModifier.width(6.dp))

            Row(
                modifier = GlanceModifier
                    .cornerRadius(12.dp)
                    .background(Color(0x38FFFFFF))
                    .clickable(actionRunCallback<RefreshWidgetSummariesAction>())
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    provider = ImageProvider(R.drawable.ic_widget_refresh),
                    contentDescription = "Refresh summaries",
                    colorFilter = ColorFilter.tint(ColorProvider(Color.White)),
                    modifier = GlanceModifier.size(13.dp),
                )
                Spacer(modifier = GlanceModifier.width(4.dp))
                Text(
                    text = if (isRefreshing) "…" else "Refresh",
                    style = TextStyle(
                        color = ColorProvider(Color.White),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                )
            }
        }
    }

    @Composable
    private fun WidgetBottomNavBar(
        currentPage: Int,
        isRefreshing: Boolean,
    ) {
        val prevPage = (currentPage - 1 + PAGE_COUNT) % PAGE_COUNT
        val nextPage = (currentPage + 1) % PAGE_COUNT

        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = GlanceModifier
                    .cornerRadius(10.dp)
                    .background(Color(0x30FFFFFF))
                    .clickable(
                        actionRunCallback<SwitchWidgetPageAction>(
                            actionParametersOf(PARAM_TARGET_PAGE to prevPage),
                        ),
                    )
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    provider = ImageProvider(R.drawable.ic_widget_chevron_left),
                    contentDescription = "Previous widget screen",
                    colorFilter = ColorFilter.tint(ColorProvider(Color.White)),
                    modifier = GlanceModifier.size(15.dp),
                )
            }

            Spacer(modifier = GlanceModifier.defaultWeight())

            PageTabChip(
                label = "Tasks",
                selected = currentPage == PAGE_TASKS,
                targetPage = PAGE_TASKS,
            )
            Spacer(modifier = GlanceModifier.width(4.dp))
            PageTabChip(
                label = "Emails",
                selected = currentPage == PAGE_EMAIL_SUMMARIES,
                targetPage = PAGE_EMAIL_SUMMARIES,
            )
            Spacer(modifier = GlanceModifier.width(4.dp))
            PageTabChip(
                label = "Msgs",
                selected = currentPage == PAGE_MSG_SUMMARIES,
                targetPage = PAGE_MSG_SUMMARIES,
            )
            Spacer(modifier = GlanceModifier.width(4.dp))
            PageTabChip(
                label = "Scheduled",
                selected = currentPage == PAGE_SCHEDULED_AI,
                targetPage = PAGE_SCHEDULED_AI,
            )

            Spacer(modifier = GlanceModifier.defaultWeight())

            if (currentPage == PAGE_TASKS) {
                Box(
                    modifier = GlanceModifier
                        .cornerRadius(10.dp)
                        .background(Color(0x28FFFFFF))
                        .clickable(actionRunCallback<RefreshWidgetSummariesAction>())
                        .padding(horizontal = 7.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        provider = ImageProvider(R.drawable.ic_widget_refresh),
                        contentDescription = if (isRefreshing) "Refreshing summaries" else "Refresh summaries",
                        colorFilter = ColorFilter.tint(ColorProvider(Color(0xDDFFFFFF))),
                        modifier = GlanceModifier.size(14.dp),
                    )
                }
                Spacer(modifier = GlanceModifier.width(4.dp))
            }

            Box(
                modifier = GlanceModifier
                    .cornerRadius(10.dp)
                    .background(Color(0x30FFFFFF))
                    .clickable(
                        actionRunCallback<SwitchWidgetPageAction>(
                            actionParametersOf(PARAM_TARGET_PAGE to nextPage),
                        ),
                    )
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    provider = ImageProvider(R.drawable.ic_widget_chevron_right),
                    contentDescription = "Next widget screen",
                    colorFilter = ColorFilter.tint(ColorProvider(Color.White)),
                    modifier = GlanceModifier.size(15.dp),
                )
            }
        }
    }

    @Composable
    private fun PageTabChip(
        label: String,
        selected: Boolean,
        targetPage: Int,
    ) {
        Box(
            modifier = GlanceModifier
                .cornerRadius(10.dp)
                .background(if (selected) Color(0x883A86FF) else Color(0x22FFFFFF))
                .clickable(
                    actionRunCallback<SwitchWidgetPageAction>(
                        actionParametersOf(PARAM_TARGET_PAGE to targetPage),
                    ),
                )
                .padding(horizontal = 6.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = TextStyle(
                    color = ColorProvider(if (selected) Color.White else Color(0xB8FFFFFF)),
                    fontSize = 9.5.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                ),
                maxLines = 1,
            )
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

    private fun formatWidgetAcademicDate(
        summary: AcademicSummaryEntity,
        zone: ZoneId,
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

    private fun formatWidgetEmailDate(
        summary: EmailBatchSummaryEntity,
        zone: ZoneId,
    ): String {
        val fullFmt = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.US)
        if (summary.id.startsWith("email_day_")) {
            val parsed = runCatching { LocalDate.parse(summary.id.removePrefix("email_day_")) }.getOrNull()
            if (parsed != null) return parsed.format(fullFmt)
        }
        val start = Instant.ofEpochMilli(
            summary.batchStartMillis.takeIf { it > 0L } ?: summary.createdAt,
        ).atZone(zone).toLocalDate()
        val end = Instant.ofEpochMilli(
            summary.batchEndMillis.takeIf { it > 0L } ?: summary.createdAt,
        ).atZone(zone).toLocalDate()
        return when {
            start == end -> start.format(fullFmt)
            start.year == end.year -> {
                val shortFmt = DateTimeFormatter.ofPattern("d MMM", Locale.US)
                "${start.format(shortFmt)} – ${end.format(fullFmt)}"
            }
            else -> "${start.format(fullFmt)} – ${end.format(fullFmt)}"
        }
    }

    private fun sortSummaryBulletsAlphabetically(rawText: String): String {
        val lines = rawText.trim().lines()
        if (lines.size <= 1) return rawText.trim()

        val result = mutableListOf<String>()
        val bulletBuffer = mutableListOf<String>()

        fun isBulletLine(line: String): Boolean {
            val trimmed = line.trimStart()
            return trimmed.startsWith("•") || trimmed.startsWith("- ") || trimmed.startsWith("* ")
        }

        fun bulletSortKey(line: String): String {
            return line.trimStart()
                .removePrefix("•")
                .removePrefix("-")
                .removePrefix("*")
                .trim()
                .lowercase(Locale.US)
        }

        fun flushBullets() {
            if (bulletBuffer.isNotEmpty()) {
                result.addAll(bulletBuffer.sortedBy { bulletSortKey(it) })
                bulletBuffer.clear()
            }
        }

        val hasAnyBullet = lines.any { isBulletLine(it) }
        if (!hasAnyBullet) {
            return lines
                .filter { it.isNotBlank() }
                .sortedBy { it.trim().lowercase(Locale.US) }
                .joinToString("\n")
        }

        for (line in lines) {
            if (isBulletLine(line)) {
                bulletBuffer.add(line.trim())
            } else {
                flushBullets()
                if (line.isNotBlank() || result.isNotEmpty()) {
                    result.add(line.trimEnd())
                }
            }
        }
        flushBullets()
        return result.joinToString("\n").trim()
    }
}

class SwitchWidgetPageAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val target = parameters[RemainderrWidget.PARAM_TARGET_PAGE] ?: RemainderrWidget.PAGE_TASKS
        val clamped = ((target % RemainderrWidget.PAGE_COUNT) + RemainderrWidget.PAGE_COUNT) % RemainderrWidget.PAGE_COUNT
        updateAppWidgetState(context, glanceId) { prefs ->
            prefs[RemainderrWidget.KEY_WIDGET_PAGE] = clamped
        }
        RemainderrWidget().update(context, glanceId)
    }
}

class RefreshWidgetSummariesAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        updateAppWidgetState(context, glanceId) { prefs ->
            prefs[RemainderrWidget.KEY_IS_REFRESHING] = true
        }
        RemainderrWidget().update(context, glanceId)

        val statusNote = withContext(Dispatchers.IO) {
            var createdAny = false
            val msgOutcome = runCatching {
                DailySummaryCoordinator.generateDailySummaryIfNeeded(
                    context = context.applicationContext,
                    forceManual = true,
                )
            }.getOrNull()
            if (msgOutcome is DailySummaryOutcome.Created) {
                createdAny = true
            }

            val app = context.applicationContext as? RemainderrApplication
            val db = AppDatabase.getInstance(context.applicationContext)
            val config = SecureConfigStore(context.applicationContext)
            if (app != null && config.getGeminiApiKey().isNotBlank()) {
                if (!config.isEmailDailyV2Migrated()) {
                    runCatching {
                        app.container.repository.clearAllEmailBatchSummaries()
                        config.setEmailDailyV2Migrated(true)
                    }
                }
                val hasUnsummarizedEmails = runCatching {
                    db.trackedEmailMessageDao().getAllOnce().any { !it.isSummarized }
                }.getOrDefault(false)
                if (hasUnsummarizedEmails) {
                    val emailRes = runCatching {
                        app.container.gmailTrackingManager.summarizeIn14DayBatches()
                    }.getOrNull()
                    if (emailRes?.isSuccess == true && (emailRes.getOrNull()?.batchesGenerated ?: 0) > 0) {
                        createdAny = true
                    }
                }
            }

            val scheduledDone = runCatching {
                ScheduledAiCoordinator.runDueRequestsIfNeeded(context.applicationContext)
            }.getOrDefault(0)
            if (scheduledDone > 0) {
                createdAny = true
            }

            val timeLabel = LocalTime.now().format(DateTimeFormatter.ofPattern("h:mm a", Locale.US))
            if (createdAny) "New • $timeLabel" else "Synced $timeLabel"
        }

        updateAppWidgetState(context, glanceId) { prefs ->
            prefs[RemainderrWidget.KEY_IS_REFRESHING] = false
            prefs[RemainderrWidget.KEY_REFRESH_STATUS] = statusNote
        }
        RemainderrWidget().updateAll(context)
    }
}

class RemainderrWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = RemainderrWidget()
}
