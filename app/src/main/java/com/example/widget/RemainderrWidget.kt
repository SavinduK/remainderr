package com.example.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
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
import com.example.data.local.DailyAppUsageEntity
import com.example.data.local.EmailBatchSummaryEntity
import com.example.data.local.ExamRegistrationEntity
import com.example.data.local.GitHubCommitEntity
import com.example.data.local.GitHubDailySummaryEntity
import com.example.data.local.ScheduledAiRequestEntity
import com.example.data.local.ScheduledAiResultEntity
import com.example.data.local.SecureConfigStore
import com.example.data.local.TaskEntity
import com.example.data.remote.GitHubActivityManager
import com.example.notifications.DailySummaryCoordinator
import com.example.notifications.DailySummaryOutcome
import com.example.notifications.ScheduledAiCoordinator
import com.example.ui.exams.ExamCalculations
import com.example.ui.exams.ExamCardTone
import androidx.glance.layout.ContentScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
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
    val gitHubCommits: List<GitHubCommitEntity>,
    val gitHubSummaries: List<GitHubDailySummaryEntity>,
    val dailyAppUsage: List<DailyAppUsageEntity>,
    val liveUsageSnapshot: AppUsageSnapshot,
)

class RemainderrWidget : GlanceAppWidget() {

    companion object {
        const val PAGE_TASKS = 0
        const val PAGE_EMAIL_SUMMARIES = 1
        const val PAGE_MSG_SUMMARIES = 2
        const val PAGE_SCHEDULED_AI = 3
        const val PAGE_GITHUB_SUMMARIES = 4
        const val PAGE_USAGE = 5
        const val PAGE_COUNT = 6

        const val EXTRA_WIDGET_DESTINATION = "widget_destination"
        const val DEST_TASKS = "tasks"
        const val DEST_NOTES = "notes"
        const val DEST_EXAMS = "exams"
        const val DEST_MSG_SUMMARIES = "msg_updates"
        const val DEST_EMAIL_TRACKING = "email_tracking"
        const val DEST_GITHUB_ACTIVITY = "github_activity"
        const val DEST_SCHEDULED_AI = "scheduled_ai"
        const val DEST_APP_USAGE = "app_usage"
        const val DEST_WIDGET_CUSTOMIZE = "widget_customize"

        private val widgetRepoColors = listOf(
            Color(0xFF3B82F6),
            Color(0xFF10B981),
            Color(0xFFF59E0B),
            Color(0xFFA78BFA),
            Color(0xFFF43F5E),
            Color(0xFF06B6D4),
            Color(0xFFFB923C),
            Color(0xFF84CC16),
            Color(0xFFEC4899),
            Color(0xFF818CF8),
        )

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
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val todayIso = today.toString()
        val configStore = SecureConfigStore(context)
        val currentDeviceId = configStore.getOrCreateDeviceId()
        val currentDeviceName = configStore.getDeviceName()

        val initial = withContext(Dispatchers.IO) {
            InitialWidgetSnapshot(
                tasks = db.taskDao().getAllOnce(),
                registrations = db.examRegistrationDao().getAllOnce(),
                academicSummaries = db.academicSummaryDao().getAllOnce(),
                emailSummaries = db.emailBatchSummaryDao().getAllOnce(),
                scheduledResults = db.scheduledAiResultDao().getAllOnce(),
                gitHubCommits = db.gitHubCommitDao().getAllOnce(),
                gitHubSummaries = db.gitHubDailySummaryDao().getAllOnce(),
                dailyAppUsage = db.dailyAppUsageDao().getByDayOnce(todayIso),
                liveUsageSnapshot = AppUsageStatsHelper.loadTodayAppUsage(context),
            )
        }
        val optionalTabs = configStore.getWidgetOptionalTabs()
        val visiblePages = buildList {
            add(PAGE_TASKS)
            add(PAGE_MSG_SUMMARIES)
            add(PAGE_USAGE)
            if (SecureConfigStore.WIDGET_TAB_EMAIL in optionalTabs) add(PAGE_EMAIL_SUMMARIES)
            if (SecureConfigStore.WIDGET_TAB_GITHUB in optionalTabs) add(PAGE_GITHUB_SUMMARIES)
            if (SecureConfigStore.WIDGET_TAB_SCHEDULED in optionalTabs) add(PAGE_SCHEDULED_AI)
        }

        provideContent {
            val prefs = currentState<Preferences>()
            val rawPage = prefs[KEY_WIDGET_PAGE] ?: PAGE_TASKS
            val currentPage = if (rawPage in visiblePages) rawPage else PAGE_TASKS
            val isRefreshing = prefs[KEY_IS_REFRESHING] ?: false
            val refreshStatus = prefs[KEY_REFRESH_STATUS].orEmpty()

            val allTasks by db.taskDao().observeAll().collectAsState(initial = initial.tasks)
            val registrations by db.examRegistrationDao().observeAll().collectAsState(initial = initial.registrations)
            val academicSummaries by db.academicSummaryDao().observeAll().collectAsState(initial = initial.academicSummaries)
            val emailSummaries by db.emailBatchSummaryDao().observeAll().collectAsState(initial = initial.emailSummaries)
            val scheduledResults by db.scheduledAiResultDao().observeAll().collectAsState(initial = initial.scheduledResults)
            val gitHubCommits by db.gitHubCommitDao().observeAll().collectAsState(initial = initial.gitHubCommits)
            val gitHubSummaries by db.gitHubDailySummaryDao().observeAll().collectAsState(initial = initial.gitHubSummaries)
            val todayUsageRows by db.dailyAppUsageDao().observeByDay(todayIso).collectAsState(initial = initial.dailyAppUsage)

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

            val latestGitHubSummaries = gitHubSummaries
                .sortedByDescending { it.dayIso }
                .take(8)

            val examSummary = buildExamSummary(registrations, today)

            val usageSnapshot = buildWidgetUsageSnapshot(
                context = context,
                liveSnapshot = initial.liveUsageSnapshot,
                persistedRows = todayUsageRows,
                currentDeviceId = currentDeviceId,
            )
            val syncedDeviceTotals = buildSyncedDeviceTotals(
                persistedRows = todayUsageRows,
                liveSnapshot = initial.liveUsageSnapshot,
                currentDeviceId = currentDeviceId,
                currentDeviceName = currentDeviceName,
            )

            WidgetRoot(
                currentPage = currentPage,
                visiblePages = visiblePages,
                today = today,
                headerTask = headerTask,
                tasks = combinedTasks,
                examSummary = examSummary,
                msgSummaries = latestMsgSummaries,
                emailSummaries = latestEmailSummaries,
                scheduledResults = latestScheduledResults,
                gitHubCommits = gitHubCommits,
                gitHubSummaries = latestGitHubSummaries,
                usageSnapshot = usageSnapshot,
                syncedDeviceTotals = syncedDeviceTotals,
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
        visiblePages: List<Int>,
        today: LocalDate,
        headerTask: TaskEntity?,
        tasks: List<TaskEntity>,
        examSummary: WidgetExamSummary,
        msgSummaries: List<AcademicSummaryEntity>,
        emailSummaries: List<EmailBatchSummaryEntity>,
        scheduledResults: List<ScheduledAiResultEntity>,
        gitHubCommits: List<GitHubCommitEntity>,
        gitHubSummaries: List<GitHubDailySummaryEntity>,
        usageSnapshot: AppUsageSnapshot,
        syncedDeviceTotals: List<Pair<String, Long>>,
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
                    PAGE_USAGE -> UsagePage(
                        today = today,
                        snapshot = usageSnapshot,
                        syncedDeviceTotals = syncedDeviceTotals,
                        isRefreshing = isRefreshing,
                        refreshStatus = refreshStatus,
                    )
                    PAGE_EMAIL_SUMMARIES -> EmailSummariesPage(
                        summaries = emailSummaries,
                        isRefreshing = isRefreshing,
                        refreshStatus = refreshStatus,
                        zone = zone,
                    )
                    PAGE_GITHUB_SUMMARIES -> GitHubSummariesPage(
                        today = today,
                        commits = gitHubCommits,
                        summaries = gitHubSummaries,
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
                visiblePages = visiblePages,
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
        val openNotesAction = actionStartActivity(buildOpenAppIntent(context, DEST_NOTES))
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

                Spacer(modifier = GlanceModifier.width(6.dp))

                Row(
                    modifier = GlanceModifier
                        .cornerRadius(10.dp)
                        .background(Color(0x553A86FF))
                        .clickable(openNotesAction)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(
                        provider = ImageProvider(R.drawable.ic_widget_write),
                        contentDescription = "Open Notes",
                        colorFilter = ColorFilter.tint(ColorProvider(Color(0xFFDCEBFF))),
                        modifier = GlanceModifier.size(13.dp),
                    )
                    Spacer(modifier = GlanceModifier.width(4.dp))
                    Text(
                        text = "Write",
                        style = TextStyle(
                            color = ColorProvider(Color(0xFFDCEBFF)),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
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
    private fun GitHubSummariesPage(
        today: LocalDate,
        commits: List<GitHubCommitEntity>,
        summaries: List<GitHubDailySummaryEntity>,
        isRefreshing: Boolean,
        refreshStatus: String,
        zone: ZoneId,
    ) {
        val context = LocalContext.current
        val openGitHubAction = actionStartActivity(buildOpenAppIntent(context, DEST_GITHUB_ACTIVITY))

        Column(modifier = GlanceModifier.fillMaxSize()) {
            SummaryPageHeader(
                title = "GITHUB",
                pillColor = Color(0x55064E63),
                titleColor = Color(0xFF67E8F9),
                destination = DEST_GITHUB_ACTIVITY,
                isRefreshing = isRefreshing,
                refreshStatus = refreshStatus,
            )

            if (commits.isEmpty() && summaries.isEmpty()) {
                Box(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .clickable(openGitHubAction),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "No GitHub activity yet.\nAdd your token in Settings → GitHub Sync, then tap Refresh.",
                        style = TextStyle(
                            color = ColorProvider(Color(0xB8FFFFFF)),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                        ),
                    )
                }
            } else {
                val dayIsoSet = (6 downTo 0).map { today.minusDays(it.toLong()).toString() }.toSet()
                val activeRepos = commits
                    .filter { commit ->
                        val day = commit.dayIso.ifBlank {
                            Instant.ofEpochMilli(commit.committedAt).atZone(zone).toLocalDate().toString()
                        }
                        day in dayIsoSet
                    }
                    .map { it.repoFullName }
                    .distinct()
                    .sorted()
                val repoColors = activeRepos.mapIndexed { idx, repo ->
                    repo to widgetRepoColors[idx % widgetRepoColors.size]
                }.toMap()
                val chartBitmap = renderGitHubActivityBitmap(
                    today = today,
                    commits = commits,
                    repoColors = repoColors,
                    zone = zone,
                )

                LazyColumn(
                    modifier = GlanceModifier.fillMaxSize(),
                ) {
                    item {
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
                                    .clickable(openGitHubAction)
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                            ) {
                                Text(
                                    text = "Repo Activity",
                                    style = TextStyle(
                                        color = ColorProvider(Color(0xFF67E8F9)),
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    maxLines = 1,
                                )
                                Spacer(modifier = GlanceModifier.height(6.dp))
                                Image(
                                    provider = ImageProvider(chartBitmap),
                                    contentDescription = "GitHub repository activity chart",
                                    contentScale = ContentScale.FillBounds,
                                    modifier = GlanceModifier
                                        .fillMaxWidth()
                                        .height(88.dp),
                                )
                                if (activeRepos.isNotEmpty()) {
                                    Spacer(modifier = GlanceModifier.height(6.dp))
                                    activeRepos.chunked(2).forEach { pair ->
                                        Row(
                                            modifier = GlanceModifier
                                                .fillMaxWidth()
                                                .padding(bottom = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            pair.forEachIndexed { idx, repo ->
                                                if (idx > 0) {
                                                    Spacer(modifier = GlanceModifier.width(8.dp))
                                                }
                                                Row(
                                                    modifier = GlanceModifier.defaultWeight(),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Box(
                                                        modifier = GlanceModifier
                                                            .size(7.dp)
                                                            .cornerRadius(4.dp)
                                                            .background(repoColors[repo] ?: widgetRepoColors[0]),
                                                    ) {}
                                                    Spacer(modifier = GlanceModifier.width(4.dp))
                                                    Text(
                                                        text = repo.substringAfter('/'),
                                                        style = TextStyle(
                                                            color = ColorProvider(Color(0xFFD1D5DB)),
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.Medium,
                                                        ),
                                                        maxLines = 1,
                                                    )
                                                }
                                            }
                                            if (pair.size == 1) {
                                                Spacer(modifier = GlanceModifier.defaultWeight())
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    items(summaries) { item ->
                        val dateLabel = formatWidgetGitHubDate(item.dayIso)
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
                                    .clickable(openGitHubAction)
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                            ) {
                                Text(
                                    text = dateLabel,
                                    style = TextStyle(
                                        color = ColorProvider(Color(0xFF67E8F9)),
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
    private fun UsagePage(
        today: LocalDate,
        snapshot: AppUsageSnapshot,
        syncedDeviceTotals: List<Pair<String, Long>>,
        isRefreshing: Boolean,
        refreshStatus: String,
    ) {
        val context = LocalContext.current
        val openUsageAction = actionStartActivity(buildOpenAppIntent(context, DEST_APP_USAGE))
        val grantAccessAction = actionStartActivity(AppUsageStatsHelper.buildUsageAccessSettingsIntent(context))
        val pieBitmap = AppUsageStatsHelper.renderAppUsagePieChartBitmap(snapshot, sizePx = 380)
        val totalDevicesMillis = syncedDeviceTotals.sumOf { it.second }
        val statusText = refreshStatus.ifBlank {
            val dateShort = today.format(DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH))
            if (totalDevicesMillis > 0L && syncedDeviceTotals.size > 1) {
                "$dateShort • ${syncedDeviceTotals.size} devices (${AppUsageStatsHelper.formatDurationShort(totalDevicesMillis)})"
            } else if (snapshot.totalMillis > 0L) {
                "$dateShort • ${AppUsageStatsHelper.formatDurationShort(snapshot.totalMillis)}"
            } else {
                dateShort
            }
        }

        Column(modifier = GlanceModifier.fillMaxSize()) {
            SummaryPageHeader(
                title = "USAGE",
                pillColor = Color(0x5510B981),
                titleColor = Color(0xFF6EE7B7),
                destination = DEST_APP_USAGE,
                isRefreshing = isRefreshing,
                refreshStatus = statusText,
            )

            if (!snapshot.hasPermission && snapshot.items.isEmpty()) {
                Column(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .cornerRadius(14.dp)
                        .background(Color(0x24FFFFFF))
                        .padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Usage Access Needed",
                        style = TextStyle(
                            color = ColorProvider(Color.White),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                        ),
                    )
                    Spacer(modifier = GlanceModifier.height(4.dp))
                    Text(
                        text = "Allow Usage Access to view today's app usage breakdown.",
                        style = TextStyle(
                            color = ColorProvider(Color(0xB8FFFFFF)),
                            fontSize = 11.sp,
                            textAlign = TextAlign.Center,
                        ),
                        maxLines = 2,
                    )
                    Spacer(modifier = GlanceModifier.height(8.dp))
                    Box(
                        modifier = GlanceModifier
                            .cornerRadius(10.dp)
                            .background(Color(0xFF10B981))
                            .clickable(grantAccessAction)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = "Grant Access",
                            style = TextStyle(
                                color = ColorProvider(Color.White),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                    }
                }
            } else {
                Column(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .cornerRadius(14.dp)
                        .background(Color(0x20FFFFFF))
                        .clickable(openUsageAction)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                ) {
                    Row(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .defaultWeight(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Image(
                            provider = ImageProvider(pieBitmap),
                            contentDescription = "Today's app usage pie chart",
                            modifier = GlanceModifier.size(106.dp),
                        )

                        Spacer(modifier = GlanceModifier.width(10.dp))

                        if (snapshot.topSlicesForChart.isEmpty() || snapshot.totalMillis <= 0L) {
                            Column(
                                modifier = GlanceModifier.defaultWeight(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "No usage yet today",
                                    style = TextStyle(
                                        color = ColorProvider(Color.White),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                )
                                Spacer(modifier = GlanceModifier.height(3.dp))
                                Text(
                                    text = "App foreground times appear here as you use apps.",
                                    style = TextStyle(
                                        color = ColorProvider(Color(0xA6FFFFFF)),
                                        fontSize = 10.5.sp,
                                    ),
                                    maxLines = 3,
                                )
                            }
                        } else {
                            Column(
                                modifier = GlanceModifier.defaultWeight(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                snapshot.topSlicesForChart.take(5).forEach { slice ->
                                    val pct = if (snapshot.totalMillis > 0L) {
                                        ((slice.durationMillis.toFloat() / snapshot.totalMillis.toFloat()) * 100f)
                                            .roundToInt()
                                    } else {
                                        0
                                    }
                                    Row(
                                        modifier = GlanceModifier
                                            .fillMaxWidth()
                                            .padding(vertical = 1.5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(
                                            modifier = GlanceModifier
                                                .size(7.dp)
                                                .cornerRadius(4.dp)
                                                .background(Color(slice.colorInt)),
                                        ) {}
                                        Spacer(modifier = GlanceModifier.width(5.dp))
                                        Text(
                                            text = slice.appName,
                                            style = TextStyle(
                                                color = ColorProvider(Color.White),
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.Medium,
                                            ),
                                            modifier = GlanceModifier.defaultWeight(),
                                            maxLines = 1,
                                        )
                                        Spacer(modifier = GlanceModifier.width(5.dp))
                                        Text(
                                            text = AppUsageStatsHelper.formatDurationShort(slice.durationMillis),
                                            style = TextStyle(
                                                color = ColorProvider(Color(0xFF93C5FD)),
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.Bold,
                                            ),
                                            maxLines = 1,
                                        )
                                        Spacer(modifier = GlanceModifier.width(4.dp))
                                        Text(
                                            text = "${pct}%",
                                            style = TextStyle(
                                                color = ColorProvider(Color(0x99FFFFFF)),
                                                fontSize = 9.5.sp,
                                            ),
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (syncedDeviceTotals.size > 1) {
                        Spacer(modifier = GlanceModifier.height(4.dp))
                        val deviceSummary = syncedDeviceTotals.take(3).joinToString(" • ") { (name, ms) ->
                            "${name.take(12)}: ${AppUsageStatsHelper.formatDurationShort(ms)}"
                        }
                        Text(
                            text = deviceSummary,
                            style = TextStyle(
                                color = ColorProvider(Color(0xAAFFFFFF)),
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }

    private fun buildWidgetUsageSnapshot(
        context: Context,
        liveSnapshot: AppUsageSnapshot,
        persistedRows: List<DailyAppUsageEntity>,
        currentDeviceId: String,
    ): AppUsageSnapshot {
        val currentPersisted = persistedRows.filter { row ->
            row.deviceId.isBlank() || row.deviceId == currentDeviceId
        }
        if (liveSnapshot.hasPermission && liveSnapshot.items.isNotEmpty()) {
            return liveSnapshot
        }
        val sourceRows = if (currentPersisted.isNotEmpty()) currentPersisted else persistedRows
        if (sourceRows.isEmpty()) return liveSnapshot

        val grouped = sourceRows.groupBy { it.packageName }.map { (pkg, entries) ->
            val first = entries.first()
            val resolvedName = if (pkg == AppUsageStatsHelper.COMPACT_UNDER_15M_PACKAGE) {
                entries.flatMap { it.appName.split(",") }
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .distinct()
                    .joinToString(", ")
                    .ifBlank { "Apps <15m" }
            } else {
                AppUsageStatsHelper.resolveAppLabel(context, pkg, first.appName)
            }
            AppUsageItem(
                packageName = pkg,
                appName = resolvedName,
                durationMillis = entries.sumOf { it.durationMillis },
                colorInt = first.colorInt,
                sessionCount = entries.sumOf { it.sessionCount },
            )
        }
        val compressed = AppUsageStatsHelper.compressUnder15mItems(grouped)
        val total = compressed.sumOf { it.durationMillis }
        return AppUsageSnapshot(
            hasPermission = liveSnapshot.hasPermission || compressed.isNotEmpty(),
            totalMillis = total,
            items = compressed,
            topSlicesForChart = AppUsageStatsHelper.buildTopSlices(compressed),
        )
    }

    private fun buildSyncedDeviceTotals(
        persistedRows: List<DailyAppUsageEntity>,
        liveSnapshot: AppUsageSnapshot,
        currentDeviceId: String,
        currentDeviceName: String,
    ): List<Pair<String, Long>> {
        val totalsByDevice = linkedMapOf<String, Pair<String, Long>>()
        persistedRows.forEach { row ->
            val devId = row.deviceId.ifBlank { currentDeviceId }
            val devName = row.deviceName.ifBlank {
                if (devId == currentDeviceId) currentDeviceName else "Device ${devId.take(4)}"
            }
            val prev = totalsByDevice[devId]
            totalsByDevice[devId] = devName to ((prev?.second ?: 0L) + row.durationMillis)
        }
        if (liveSnapshot.hasPermission && liveSnapshot.totalMillis > 0L) {
            totalsByDevice[currentDeviceId] = currentDeviceName to liveSnapshot.totalMillis
        }
        return totalsByDevice.entries
            .sortedWith(
                compareByDescending<Map.Entry<String, Pair<String, Long>>> { it.key == currentDeviceId }
                    .thenByDescending { it.value.second },
            )
            .map { it.value }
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
        val openNotesAction = actionStartActivity(buildOpenAppIntent(context, DEST_NOTES))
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
                    .background(Color(0x553A86FF))
                    .clickable(openNotesAction)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    provider = ImageProvider(R.drawable.ic_widget_write),
                    contentDescription = "Open Notes",
                    colorFilter = ColorFilter.tint(ColorProvider(Color(0xFFDCEBFF))),
                    modifier = GlanceModifier.size(12.dp),
                )
                Spacer(modifier = GlanceModifier.width(4.dp))
                Text(
                    text = "Write",
                    style = TextStyle(
                        color = ColorProvider(Color(0xFFDCEBFF)),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                )
            }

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
        visiblePages: List<Int>,
        isRefreshing: Boolean,
    ) {
        val currentIdx = visiblePages.indexOf(currentPage).takeIf { it >= 0 } ?: 0
        val prevPage = visiblePages[(currentIdx - 1 + visiblePages.size) % visiblePages.size]
        val nextPage = visiblePages[(currentIdx + 1) % visiblePages.size]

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
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    provider = ImageProvider(R.drawable.ic_widget_chevron_left),
                    contentDescription = "Previous widget screen",
                    colorFilter = ColorFilter.tint(ColorProvider(Color.White)),
                    modifier = GlanceModifier.size(14.dp),
                )
            }

            Spacer(modifier = GlanceModifier.defaultWeight())

            visiblePages.forEachIndexed { idx, page ->
                if (idx > 0) {
                    Spacer(modifier = GlanceModifier.width(3.dp))
                }
                val label = when (page) {
                    PAGE_TASKS -> "Tasks"
                    PAGE_MSG_SUMMARIES -> "Msgs"
                    PAGE_USAGE -> "Usage"
                    PAGE_EMAIL_SUMMARIES -> "Mail"
                    PAGE_GITHUB_SUMMARIES -> "Git"
                    PAGE_SCHEDULED_AI -> "Sched"
                    else -> "Tab"
                }
                PageTabChip(
                    label = label,
                    selected = currentPage == page,
                    targetPage = page,
                )
            }

            Spacer(modifier = GlanceModifier.defaultWeight())

            if (currentPage == PAGE_TASKS) {
                Box(
                    modifier = GlanceModifier
                        .cornerRadius(10.dp)
                        .background(Color(0x28FFFFFF))
                        .clickable(actionRunCallback<RefreshWidgetSummariesAction>())
                        .padding(horizontal = 6.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        provider = ImageProvider(R.drawable.ic_widget_refresh),
                        contentDescription = if (isRefreshing) "Refreshing summaries" else "Refresh summaries",
                        colorFilter = ColorFilter.tint(ColorProvider(Color(0xDDFFFFFF))),
                        modifier = GlanceModifier.size(13.dp),
                    )
                }
                Spacer(modifier = GlanceModifier.width(3.dp))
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
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    provider = ImageProvider(R.drawable.ic_widget_chevron_right),
                    contentDescription = "Next widget screen",
                    colorFilter = ColorFilter.tint(ColorProvider(Color.White)),
                    modifier = GlanceModifier.size(14.dp),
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
                .padding(horizontal = 5.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = TextStyle(
                    color = ColorProvider(if (selected) Color.White else Color(0xB8FFFFFF)),
                    fontSize = 8.5.sp,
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

    private fun formatWidgetGitHubDate(dayIso: String): String {
        val parsed = runCatching { LocalDate.parse(dayIso) }.getOrNull() ?: return dayIso
        return parsed.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.US))
    }

    private fun renderGitHubActivityBitmap(
        today: LocalDate,
        commits: List<GitHubCommitEntity>,
        repoColors: Map<String, Color>,
        zone: ZoneId,
    ): Bitmap {
        val width = 720
        val height = 210
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = AndroidCanvas(bitmap)

        val dayDates = (6 downTo 0).map { today.minusDays(it.toLong()) }
        val dayIsoSet = dayDates.map { it.toString() }.toSet()

        val commitsByDayAndRepo = commits.filter { commit ->
            val day = commit.dayIso.ifBlank {
                Instant.ofEpochMilli(commit.committedAt).atZone(zone).toLocalDate().toString()
            }
            day in dayIsoSet
        }.groupBy { commit ->
            commit.dayIso.ifBlank {
                Instant.ofEpochMilli(commit.committedAt).atZone(zone).toLocalDate().toString()
            }
        }.mapValues { (_, list) ->
            list.groupBy { it.repoFullName }.mapValues { it.value.size }
        }

        val maxDayCommits = (commitsByDayAndRepo.values.maxOfOrNull { it.values.sum() } ?: 0).coerceAtLeast(1)

        val leftAxisWidth = 42f
        val topPad = 12f
        val bottomPad = 34f
        val chartWidth = width - leftAxisWidth - 8f
        val chartHeight = height - topPad - bottomPad
        val baseY = topPad + chartHeight

        val yAxisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(185, 226, 232, 240)
            textSize = 20f
            textAlign = Paint.Align.RIGHT
        }
        val xAxisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(185, 226, 232, 240)
            textSize = 20f
            textAlign = Paint.Align.CENTER
        }
        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(64, 255, 255, 255)
            strokeWidth = 2f
            style = Paint.Style.STROKE
        }
        val dashedGridPaint = Paint(gridPaint).apply {
            pathEffect = DashPathEffect(floatArrayOf(8f, 8f), 0f)
        }
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }

        val gridValues = listOf(0, (maxDayCommits + 1) / 2, maxDayCommits).distinct()
        gridValues.forEach { value ->
            val ratio = value.toFloat() / maxDayCommits.toFloat()
            val y = baseY - (chartHeight * ratio)
            canvas.drawLine(
                leftAxisWidth,
                y,
                width.toFloat(),
                y,
                if (value == 0) gridPaint else dashedGridPaint,
            )
            canvas.drawText(
                value.toString(),
                leftAxisWidth - 10f,
                y + 7f,
                yAxisPaint,
            )
        }

        val slotWidth = chartWidth / dayDates.size
        val barWidth = (slotWidth * 0.44f).coerceIn(22f, 44f)
        val segGap = 4f
        val corner = 7f
        val labelFmt = DateTimeFormatter.ofPattern("d MMM", Locale.US)

        dayDates.forEachIndexed { index, dayDate ->
            val iso = dayDate.toString()
            val centerX = leftAxisWidth + (index + 0.5f) * slotWidth
            val leftX = centerX - (barWidth / 2f)
            val repoCounts = commitsByDayAndRepo[iso].orEmpty()
            val totalForDay = repoCounts.values.sum()

            if (totalForDay == 0) {
                barPaint.color = android.graphics.Color.argb(55, 255, 255, 255)
                val rect = RectF(leftX, baseY - 7f, leftX + barWidth, baseY)
                canvas.drawRoundRect(rect, corner, corner, barPaint)
            } else {
                val ordered = repoCounts.entries.sortedBy { it.key }
                var currentBottom = baseY
                val totalHeight = (totalForDay.toFloat() / maxDayCommits.toFloat()) * chartHeight
                val totalGaps = ((ordered.size - 1).coerceAtLeast(0)) * segGap
                val availableHeight = (totalHeight - totalGaps).coerceAtLeast(8f)

                ordered.forEachIndexed { segIdx, (repoName, count) ->
                    val segHeight = ((count.toFloat() / totalForDay.toFloat()) * availableHeight).coerceAtLeast(8f)
                    val segTop = currentBottom - segHeight
                    barPaint.color = (repoColors[repoName] ?: widgetRepoColors[0]).toArgb()
                    val rect = RectF(leftX, segTop, leftX + barWidth, currentBottom)
                    canvas.drawRoundRect(rect, corner, corner, barPaint)
                    currentBottom = segTop - if (segIdx < ordered.lastIndex) segGap else 0f
                }
            }

            val label = if (dayDate == today) "Today" else dayDate.format(labelFmt)
            canvas.drawText(label, centerX, height - 6f, xAxisPaint)
        }

        return bitmap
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
                    val allMails = db.trackedEmailMessageDao().getAllOnce()
                    val existingDayIds = db.emailBatchSummaryDao().getAllOnce().map { it.id }.toSet()
                    val zone = ZoneId.systemDefault()
                    allMails.any { mail ->
                        !mail.isSummarized ||
                            ("email_day_${Instant.ofEpochMilli(mail.receivedAt).atZone(zone).toLocalDate()}" !in existingDayIds)
                    }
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

            if (app != null && config.getGitHubToken().isNotBlank()) {
                val ghFetch = runCatching {
                    app.container.gitHubActivityManager.fetchRecentCommits(daysBack = GitHubActivityManager.AUTO_SYNC_DAYS)
                }.getOrNull()
                if (ghFetch?.isSuccess == true && config.getGeminiApiKey().isNotBlank()) {
                    val ghSum = runCatching {
                        app.container.gitHubActivityManager.summarizeUnsummarizedDays(forceRegenerateAll = false)
                    }.getOrNull()
                    if (ghSum?.isSuccess == true && (ghSum.getOrNull()?.daysSummarized ?: 0) > 0) {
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

            runCatching {
                app?.container?.repository?.recordUsageFromDevice(daysBack = 7)
            }

            val timeLabel = LocalTime.now().format(DateTimeFormatter.ofPattern("h:mm a", Locale.US))
            if (createdAny) "New • $timeLabel" else "Synced $timeLabel"
        }

        updateAppWidgetState(context, glanceId) { prefs ->
            prefs[RemainderrWidget.KEY_IS_REFRESHING] = false
            prefs[RemainderrWidget.KEY_REFRESH_STATUS] = statusNote
        }
        RemainderrWidget().updateAll(context)
        DeviceUsageWidget().updateAll(context)
    }
}

class RemainderrWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = RemainderrWidget()
}
