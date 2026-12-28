package com.example

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.notifications.DailySummaryScheduler
import com.example.notifications.MorningDigestScheduler
import com.example.notifications.ScheduledAiCoordinator
import com.example.notifications.ScheduledAiScheduler
import com.example.ui.components.MainTab
import com.example.ui.components.RemainderrBottomBar
import com.example.ui.diary.AddDiaryEntryScreen
import com.example.ui.diary.DiaryScreen
import com.example.ui.diary.DiaryViewModel
import com.example.ui.diary.EditDiaryEntryScreen
import com.example.ui.exams.ExamResultDetailScreen
import com.example.ui.exams.ExamStreamDetailScreen
import com.example.ui.exams.ExamsScreen
import com.example.ui.exams.ExamsTab
import com.example.ui.exams.ExamsViewModel
import com.example.ui.navigation.AddDiaryEntryRoute
import com.example.ui.navigation.AddNoteRoute
import com.example.ui.navigation.AddTaskRoute
import com.example.ui.navigation.AddTransactionRoute
import com.example.ui.navigation.AiConfigRoute
import com.example.ui.navigation.AppUsageRoute
import com.example.ui.navigation.DiaryRoute
import com.example.ui.navigation.DocumentsRoute
import com.example.ui.navigation.DriveSyncOptionsRoute
import com.example.ui.navigation.EditDiaryEntryRoute
import com.example.ui.navigation.EditTaskRoute
import com.example.ui.navigation.EmailTrackingRoute
import com.example.ui.navigation.ExamResultDetailRoute
import com.example.ui.navigation.ExamStreamDetailRoute
import com.example.ui.navigation.ExamsRoute
import com.example.ui.navigation.GeminiChatCategoriesRoute
import com.example.ui.navigation.GeminiChatRoute
import com.example.ui.navigation.GitHubActivityRoute
import com.example.ui.navigation.GitHubConfigRoute
import com.example.ui.navigation.NotesRoute
import com.example.ui.navigation.NotificationTrackingRoute
import com.example.ui.navigation.PasswordsRoute
import com.example.ui.navigation.ScheduledAiRequestsRoute
import com.example.ui.navigation.SettingsRoute
import com.example.ui.navigation.TasksRoute
import com.example.ui.navigation.ToolsRoute
import com.example.ui.navigation.TransactionsRoute
import com.example.ui.navigation.WidgetCustomizeRoute
import com.example.ui.notes.AddNoteScreen
import com.example.ui.notes.NotesScreen
import com.example.ui.notes.NotesViewModel
import com.example.ui.passwords.PasswordsScreen
import com.example.ui.passwords.PasswordsViewModel
import com.example.ui.settings.AiConfigScreen
import com.example.ui.settings.DriveSyncOptionsScreen
import com.example.ui.settings.EmailTrackingScreen
import com.example.ui.settings.EmailTrackingViewModel
import com.example.ui.settings.GeminiChatCategoriesScreen
import com.example.ui.settings.GitHubActivityScreen
import com.example.ui.settings.GitHubActivityViewModel
import com.example.ui.settings.GitHubConfigScreen
import com.example.ui.settings.NotificationTrackingScreen
import com.example.ui.settings.NotificationTrackingViewModel
import com.example.ui.settings.ScheduledAiRequestsScreen
import com.example.ui.settings.ScheduledAiRequestsViewModel
import com.example.ui.settings.SettingsScreen
import com.example.ui.settings.SettingsViewModel
import com.example.ui.settings.WidgetCustomizeScreen
import com.example.ui.tasks.AddTaskScreen
import com.example.ui.tasks.EditTaskScreen
import com.example.ui.tasks.TasksScreen
import com.example.ui.tasks.TasksViewModel
import com.example.ui.theme.RemainderrTheme
import com.example.ui.tools.AppUsageScreen
import com.example.ui.tools.AppUsageViewModel
import com.example.ui.tools.DocumentsScreen
import com.example.ui.tools.DocumentsViewModel
import com.example.ui.tools.GeminiChatScreen
import com.example.ui.tools.GeminiChatViewModel
import com.example.ui.tools.ToolsScreen
import com.example.ui.transactions.AddTransactionScreen
import com.example.ui.transactions.TransactionsScreen
import com.example.ui.transactions.TransactionsViewModel
import com.example.widget.RemainderrWidget

class MainActivity : ComponentActivity() {

    private val pendingWidgetDestination = MutableStateFlow<String?>(null)

    private fun extractWidgetDestination(intent: Intent?): String? {
        if (intent == null) return null
        val fromExtra = intent.getStringExtra(RemainderrWidget.EXTRA_WIDGET_DESTINATION)
        if (!fromExtra.isNullOrBlank()) return fromExtra
        val data = intent.data
        if (data?.scheme == "remainderr" && data.host == "open") {
            return data.lastPathSegment?.takeIf { it.isNotBlank() }
        }
        return null
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractWidgetDestination(intent)?.let { pendingWidgetDestination.value = it }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingWidgetDestination.value = extractWidgetDestination(intent)

        val container = (application as RemainderrApplication).container

        setContent {
            RemainderrTheme {
                val navController = rememberNavController()
                val backStackEntry by navController.currentBackStackEntryAsState()
                val destination = backStackEntry?.destination

                val tasksViewModel: TasksViewModel = viewModel(
                    factory = TasksViewModel.Factory(container.repository),
                )
                val diaryViewModel: DiaryViewModel = viewModel(
                    factory = DiaryViewModel.Factory(
                        container.diaryFileStore,
                        container.repository,
                        container.secureConfigStore,
                        container.googleDriveSyncManager,
                    ),
                )
                val transactionsViewModel: TransactionsViewModel = viewModel(
                    factory = TransactionsViewModel.Factory(container.repository),
                )
                val notesViewModel: NotesViewModel = viewModel(
                    factory = NotesViewModel.Factory(container.repository),
                )
                val settingsViewModel: SettingsViewModel = viewModel(
                    factory = SettingsViewModel.Factory(
                        container.googleDriveSyncManager,
                        container.secureConfigStore,
                        container.repository,
                        container.gitHubActivityManager,
                        container.diaryFileStore,
                    ),
                )
                val passwordsViewModel: PasswordsViewModel = viewModel(
                    factory = PasswordsViewModel.Factory(container.repository),
                )
                val examsViewModel: ExamsViewModel = viewModel(
                    factory = ExamsViewModel.Factory(
                        applicationContext,
                        container.repository,
                        container.secureConfigStore,
                    ),
                )
                val notificationTrackingViewModel: NotificationTrackingViewModel = viewModel(
                    factory = NotificationTrackingViewModel.Factory(
                        container.repository,
                        container.secureConfigStore,
                    ),
                )
                val emailTrackingViewModel: EmailTrackingViewModel = viewModel(
                    factory = EmailTrackingViewModel.Factory(
                        container.repository,
                        container.secureConfigStore,
                        container.gmailTrackingManager,
                    ),
                )
                val gitHubActivityViewModel: GitHubActivityViewModel = viewModel(
                    factory = GitHubActivityViewModel.Factory(
                        container.repository,
                        container.secureConfigStore,
                        container.gitHubActivityManager,
                    ),
                )
                val scheduledAiRequestsViewModel: ScheduledAiRequestsViewModel = viewModel(
                    factory = ScheduledAiRequestsViewModel.Factory(
                        applicationContext,
                        container.repository,
                        container.secureConfigStore,
                    ),
                )
                val geminiChatViewModel: GeminiChatViewModel = viewModel(
                    factory = GeminiChatViewModel.Factory(
                        container.repository,
                        container.secureConfigStore,
                        container.geminiChatManager,
                    ),
                )
                val appUsageViewModel: AppUsageViewModel = viewModel(
                    factory = AppUsageViewModel.Factory(
                        applicationContext,
                        container.repository,
                    ),
                )
                val documentsViewModel: DocumentsViewModel = viewModel(
                    factory = DocumentsViewModel.Factory(container.repository),
                )

                val widgetDestination by pendingWidgetDestination.collectAsStateWithLifecycle()

                val notificationPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission(),
                ) { granted ->
                    if (granted) {
                        MorningDigestScheduler.scheduleNext7Am(this@MainActivity)
                    }
                }

                LaunchedEffect(Unit) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        val alreadyGranted = ContextCompat.checkSelfPermission(
                            this@MainActivity,
                            Manifest.permission.POST_NOTIFICATIONS,
                        ) == PackageManager.PERMISSION_GRANTED
                        if (!alreadyGranted && !container.secureConfigStore.hasRequestedPostNotifications()) {
                            container.secureConfigStore.setRequestedPostNotifications(true)
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                }

                LaunchedEffect(lifecycle, emailTrackingViewModel) {
                    lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                        while (true) {
                            emailTrackingViewModel.autoFetchEmailsSilently(this@MainActivity)
                            val thirtyMinutesMs = 30L * 60L * 1000L
                            val lastRunAt = maxOf(
                                container.secureConfigStore.getLastEmailSyncAt(),
                                container.secureConfigStore.getLastAutoEmailAttemptAt(),
                            )
                            val elapsed = (System.currentTimeMillis() - lastRunAt).coerceAtLeast(0L)
                            val waitMs = (thirtyMinutesMs - elapsed).coerceIn(60_000L, thirtyMinutesMs)
                            delay(waitMs)
                        }
                    }
                }

                LaunchedEffect(lifecycle, gitHubActivityViewModel) {
                    lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                        while (true) {
                            gitHubActivityViewModel.autoFetchCommitsSilently()
                            val fifteenMinutesMs = 15L * 60L * 1000L
                            val lastRunAt = maxOf(
                                container.secureConfigStore.getLastGitHubSyncAt(),
                                container.secureConfigStore.getLastAutoGitHubAttemptAt(),
                            )
                            val elapsed = (System.currentTimeMillis() - lastRunAt).coerceAtLeast(0L)
                            val waitMs = (fifteenMinutesMs - elapsed).coerceIn(60_000L, fifteenMinutesMs)
                            delay(waitMs)
                        }
                    }
                }

                LaunchedEffect(widgetDestination) {
                    val dest = widgetDestination ?: return@LaunchedEffect
                    pendingWidgetDestination.value = null
                    when (dest) {
                        RemainderrWidget.DEST_TASKS -> {
                            navController.navigate(TasksRoute) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                        RemainderrWidget.DEST_NOTES -> {
                            navController.navigate(NotesRoute) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                        RemainderrWidget.DEST_EXAMS -> {
                            examsViewModel.setTab(ExamsTab.REGISTRATION)
                            navController.navigate(ExamsRoute) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                        RemainderrWidget.DEST_MSG_SUMMARIES -> {
                            examsViewModel.setTab(ExamsTab.UPDATES)
                            navController.navigate(ExamsRoute) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                        RemainderrWidget.DEST_EMAIL_TRACKING -> {
                            navController.navigate(EmailTrackingRoute) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                            }
                        }
                        RemainderrWidget.DEST_GITHUB_ACTIVITY -> {
                            navController.navigate(GitHubActivityRoute) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                            }
                        }
                        RemainderrWidget.DEST_SCHEDULED_AI -> {
                            navController.navigate(ScheduledAiRequestsRoute) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                            }
                        }
                        RemainderrWidget.DEST_GEMINI_CHAT -> {
                            navController.navigate(GeminiChatRoute) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                            }
                        }
                        RemainderrWidget.DEST_APP_USAGE -> {
                            navController.navigate(AppUsageRoute) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                            }
                        }
                        RemainderrWidget.DEST_WIDGET_CUSTOMIZE -> {
                            navController.navigate(WidgetCustomizeRoute) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                            }
                        }
                    }
                }

                DisposableEffect(this@MainActivity, settingsViewModel) {
                    val connectivityManager = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
                    val mainHandler = Handler(Looper.getMainLooper())
                    var callbackRegistered = false

                    fun isWifiConnected(): Boolean {
                        val network = connectivityManager.activeNetwork ?: return false
                        val caps = connectivityManager.getNetworkCapabilities(network) ?: return false
                        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
                            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    }

                    val networkCallback = object : ConnectivityManager.NetworkCallback() {
                        override fun onAvailable(network: Network) {
                            mainHandler.post {
                                if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                                    settingsViewModel.autoSyncOnWifi(this@MainActivity)
                                }
                            }
                        }
                    }

                    fun registerWifiMonitor() {
                        if (!callbackRegistered) {
                            val request = NetworkRequest.Builder()
                                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                                .build()
                            runCatching {
                                connectivityManager.registerNetworkCallback(request, networkCallback)
                                callbackRegistered = true
                            }
                        }
                        if (isWifiConnected()) {
                            settingsViewModel.autoSyncOnWifi(this@MainActivity)
                        }
                    }

                    fun unregisterWifiMonitor() {
                        if (callbackRegistered) {
                            runCatching { connectivityManager.unregisterNetworkCallback(networkCallback) }
                            callbackRegistered = false
                        }
                    }

                    val observer = LifecycleEventObserver { _, event ->
                        when (event) {
                            Lifecycle.Event.ON_START -> {
                                registerWifiMonitor()
                                DailySummaryScheduler.scheduleNext6Am(this@MainActivity)
                                MorningDigestScheduler.scheduleNext7Am(this@MainActivity)
                                ScheduledAiScheduler.scheduleDailyCheck(this@MainActivity)
                                lifecycleScope.launch {
                                    container.repository.refreshWidget()
                                    container.repository.refreshAppUsageWidget()
                                }
                                lifecycleScope.launch(Dispatchers.IO) {
                                    runCatching { container.repository.ensureAutoUpdatingTasksForDate() }
                                    runCatching { container.repository.recordUsageFromDevice() }
                                    runCatching { ScheduledAiCoordinator.runDueRequestsIfNeeded(applicationContext) }
                                }
                                examsViewModel.ensureDailyGeminiSummary()
                            }
                            Lifecycle.Event.ON_STOP -> unregisterWifiMonitor()
                            else -> Unit
                        }
                    }

                    lifecycle.addObserver(observer)
                    if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                        registerWifiMonitor()
                    }

                    onDispose {
                        lifecycle.removeObserver(observer)
                        unregisterWifiMonitor()
                    }
                }

                val showBottomBar = destination == null ||
                    destination.hasRoute<TasksRoute>() ||
                    destination.hasRoute<NotesRoute>() ||
                    destination.hasRoute<ExamsRoute>() ||
                    destination.hasRoute<ToolsRoute>() ||
                    destination.hasRoute<SettingsRoute>() ||
                    destination.hasRoute<DriveSyncOptionsRoute>() ||
                    destination.hasRoute<AiConfigRoute>() ||
                    destination.hasRoute<GitHubConfigRoute>() ||
                    destination.hasRoute<WidgetCustomizeRoute>() ||
                    destination.hasRoute<GeminiChatCategoriesRoute>() ||
                    destination.hasRoute<PasswordsRoute>() ||
                    destination.hasRoute<TransactionsRoute>() ||
                    destination.hasRoute<DiaryRoute>() ||
                    destination.hasRoute<GeminiChatRoute>() ||
                    destination.hasRoute<NotificationTrackingRoute>() ||
                    destination.hasRoute<EmailTrackingRoute>() ||
                    destination.hasRoute<GitHubActivityRoute>() ||
                    destination.hasRoute<ScheduledAiRequestsRoute>() ||
                    destination.hasRoute<AppUsageRoute>() ||
                    destination.hasRoute<DocumentsRoute>()

                val activeTab = when {
                    destination == null || destination.hasRoute<TasksRoute>() -> MainTab.TASKS
                    destination.hasRoute<NotesRoute>() -> MainTab.NOTES
                    destination.hasRoute<ExamsRoute>() -> MainTab.EXAMS
                    destination.hasRoute<ToolsRoute>() ||
                        destination.hasRoute<PasswordsRoute>() ||
                        destination.hasRoute<TransactionsRoute>() ||
                        destination.hasRoute<DocumentsRoute>() ||
                        destination.hasRoute<AppUsageRoute>() ||
                        destination.hasRoute<DiaryRoute>() ||
                        destination.hasRoute<GeminiChatRoute>() ||
                        destination.hasRoute<NotificationTrackingRoute>() ||
                        destination.hasRoute<EmailTrackingRoute>() ||
                        destination.hasRoute<GitHubActivityRoute>() ||
                        destination.hasRoute<ScheduledAiRequestsRoute>() -> MainTab.TOOLS
                    destination.hasRoute<SettingsRoute>() ||
                        destination.hasRoute<DriveSyncOptionsRoute>() ||
                        destination.hasRoute<AiConfigRoute>() ||
                        destination.hasRoute<GitHubConfigRoute>() ||
                        destination.hasRoute<WidgetCustomizeRoute>() ||
                        destination.hasRoute<GeminiChatCategoriesRoute>() -> MainTab.SETTINGS
                    else -> null
                }

                val navigateToMainTab: (MainTab) -> Unit = { tab ->
                    when (tab) {
                        MainTab.SETTINGS -> {
                            if (destination?.hasRoute<SettingsRoute>() != true) {
                                if (!navController.popBackStack<SettingsRoute>(inclusive = false)) {
                                    navController.navigate(SettingsRoute) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = false
                                    }
                                }
                            }
                        }
                        MainTab.TOOLS -> {
                            if (destination?.hasRoute<ToolsRoute>() != true) {
                                if (!navController.popBackStack<ToolsRoute>(inclusive = false)) {
                                    navController.navigate(ToolsRoute) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = false
                                    }
                                }
                            }
                        }
                        else -> {
                            val targetRoute: Any = when (tab) {
                                MainTab.TASKS -> TasksRoute
                                MainTab.NOTES -> NotesRoute
                                MainTab.EXAMS -> ExamsRoute
                                MainTab.TOOLS -> ToolsRoute
                                MainTab.SETTINGS -> SettingsRoute
                            }
                            navController.navigate(targetRoute) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    }
                }

                Scaffold(
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    bottomBar = {
                        if (showBottomBar) {
                            RemainderrBottomBar(
                                currentTab = activeTab,
                                onNavigateTab = navigateToMainTab,
                            )
                        }
                    },
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = if (showBottomBar) innerPadding.calculateBottomPadding() else 0.dp),
                    ) {
                        NavHost(
                            navController = navController,
                            startDestination = TasksRoute,
                        ) {
                            composable<TasksRoute> {
                                TasksScreen(
                                    viewModel = tasksViewModel,
                                    onAddTaskClick = { navController.navigate(AddTaskRoute) },
                                    onEditTaskClick = { taskId ->
                                        navController.navigate(EditTaskRoute(taskId))
                                    },
                                )
                            }
                            composable<AddTaskRoute> {
                                AddTaskScreen(
                                    onBack = { navController.popBackStack() },
                                    onSave = { title, desc, date, startTime, endTime, isPinned, isHeaderPinned, isAutoUpdating ->
                                        tasksViewModel.saveTask(
                                            title = title,
                                            description = desc,
                                            date = date,
                                            startTime = startTime,
                                            endTime = endTime,
                                            isPinned = isPinned,
                                            isHeaderPinned = isHeaderPinned,
                                            isAutoUpdating = isAutoUpdating,
                                        )
                                    },
                                )
                            }
                            composable<EditTaskRoute> { entry ->
                                val route = entry.toRoute<EditTaskRoute>()
                                EditTaskScreen(
                                    taskId = route.taskId,
                                    viewModel = tasksViewModel,
                                    onBack = { navController.popBackStack() },
                                )
                            }

                            composable<DiaryRoute> {
                                DiaryScreen(
                                    viewModel = diaryViewModel,
                                    onAddEntryClick = { navController.navigate(AddDiaryEntryRoute) },
                                    onOpenEntry = { folderPath ->
                                        navController.navigate(EditDiaryEntryRoute(folderPath))
                                    },
                                )
                            }
                            composable<AddDiaryEntryRoute> {
                                AddDiaryEntryScreen(
                                    viewModel = diaryViewModel,
                                    onBack = { navController.popBackStack() },
                                    onSaved = { navController.popBackStack() },
                                )
                            }
                            composable<EditDiaryEntryRoute> { entry ->
                                val route = entry.toRoute<EditDiaryEntryRoute>()
                                EditDiaryEntryScreen(
                                    folderPath = route.folderPath,
                                    viewModel = diaryViewModel,
                                    onBack = { navController.popBackStack() },
                                )
                            }

                            composable<TransactionsRoute> {
                                TransactionsScreen(
                                    viewModel = transactionsViewModel,
                                    onAddTransactionClick = { navController.navigate(AddTransactionRoute) },
                                )
                            }
                            composable<AddTransactionRoute> {
                                AddTransactionScreen(
                                    onBack = { navController.popBackStack() },
                                    onSave = { isExpense, amount, category, description ->
                                        transactionsViewModel.addTransaction(isExpense, amount, category, description)
                                    },
                                )
                            }

                            composable<NotesRoute> {
                                NotesScreen(
                                    viewModel = notesViewModel,
                                    onAddNoteClick = { initialCategory ->
                                        navController.navigate(
                                            AddNoteRoute(
                                                noteId = null,
                                                initialCategory = initialCategory,
                                            ),
                                        )
                                    },
                                    onEditNoteClick = { noteId ->
                                        navController.navigate(AddNoteRoute(noteId = noteId))
                                    },
                                )
                            }
                            composable<AddNoteRoute> { entry ->
                                val route = entry.toRoute<AddNoteRoute>()
                                AddNoteScreen(
                                    noteId = route.noteId,
                                    viewModel = notesViewModel,
                                    onBack = { navController.popBackStack() },
                                    initialCategory = route.initialCategory,
                                )
                            }

                            composable<ExamsRoute> {
                                ExamsScreen(
                                    viewModel = examsViewModel,
                                    onOpenStream = { streamId ->
                                        navController.navigate(ExamStreamDetailRoute(streamId))
                                    },
                                    onOpenNotificationTracking = {
                                        navController.navigate(NotificationTrackingRoute)
                                    },
                                    onOpenGeminiSettings = {
                                        navController.navigate(AiConfigRoute)
                                    },
                                )
                            }
                            composable<ExamStreamDetailRoute> { entry ->
                                val route = entry.toRoute<ExamStreamDetailRoute>()
                                ExamStreamDetailScreen(
                                    streamId = route.streamId,
                                    viewModel = examsViewModel,
                                    onBack = { navController.popBackStack() },
                                    onOpenExamResult = { examResultId ->
                                        navController.navigate(ExamResultDetailRoute(examResultId))
                                    },
                                )
                            }
                            composable<ExamResultDetailRoute> { entry ->
                                val route = entry.toRoute<ExamResultDetailRoute>()
                                ExamResultDetailScreen(
                                    examResultId = route.examResultId,
                                    viewModel = examsViewModel,
                                    onBack = { navController.popBackStack() },
                                )
                            }

                            composable<ToolsRoute> {
                                ToolsScreen(
                                    onOpenDiary = { navController.navigate(DiaryRoute) },
                                    onOpenPasswords = { navController.navigate(PasswordsRoute) },
                                    onOpenTransactions = { navController.navigate(TransactionsRoute) },
                                    onOpenDocuments = { navController.navigate(DocumentsRoute) },
                                    onOpenAppUsage = { navController.navigate(AppUsageRoute) },
                                    onOpenGeminiChat = { navController.navigate(GeminiChatRoute) },
                                    onOpenNotificationTracking = { navController.navigate(NotificationTrackingRoute) },
                                    onOpenEmailTracking = { navController.navigate(EmailTrackingRoute) },
                                    onOpenGitHubActivity = { navController.navigate(GitHubActivityRoute) },
                                    onOpenScheduledAi = { navController.navigate(ScheduledAiRequestsRoute) },
                                )
                            }

                            composable<DocumentsRoute> {
                                DocumentsScreen(
                                    viewModel = documentsViewModel,
                                )
                            }

                            composable<AppUsageRoute> {
                                AppUsageScreen(
                                    viewModel = appUsageViewModel,
                                )
                            }

                            composable<SettingsRoute> {
                                SettingsScreen(
                                    viewModel = settingsViewModel,
                                    onOpenDriveSyncOptions = { navController.navigate(DriveSyncOptionsRoute) },
                                    onOpenAiConfig = { navController.navigate(AiConfigRoute) },
                                    onOpenGitHubConfig = { navController.navigate(GitHubConfigRoute) },
                                    onOpenWidgetCustomize = { navController.navigate(WidgetCustomizeRoute) },
                                    onOpenChatCategories = { navController.navigate(GeminiChatCategoriesRoute) },
                                )
                            }

                            composable<DriveSyncOptionsRoute> {
                                DriveSyncOptionsScreen(
                                    viewModel = settingsViewModel,
                                )
                            }

                            composable<AiConfigRoute> {
                                AiConfigScreen(
                                    viewModel = settingsViewModel,
                                )
                            }

                            composable<GitHubConfigRoute> {
                                GitHubConfigScreen(
                                    viewModel = settingsViewModel,
                                )
                            }

                            composable<WidgetCustomizeRoute> {
                                WidgetCustomizeScreen(
                                    viewModel = settingsViewModel,
                                )
                            }

                            composable<GeminiChatCategoriesRoute> {
                                GeminiChatCategoriesScreen(
                                    viewModel = settingsViewModel,
                                )
                            }

                            composable<GeminiChatRoute> {
                                GeminiChatScreen(
                                    viewModel = geminiChatViewModel,
                                    onOpenAiSettings = { navController.navigate(AiConfigRoute) },
                                    onOpenCategorySettings = {
                                        navController.navigate(GeminiChatCategoriesRoute) {
                                            launchSingleTop = true
                                        }
                                    },
                                )
                            }

                            composable<NotificationTrackingRoute> {
                                NotificationTrackingScreen(
                                    viewModel = notificationTrackingViewModel,
                                )
                            }

                            composable<EmailTrackingRoute> {
                                EmailTrackingScreen(
                                    viewModel = emailTrackingViewModel,
                                )
                            }

                            composable<GitHubActivityRoute> {
                                GitHubActivityScreen(
                                    viewModel = gitHubActivityViewModel,
                                    onOpenSettings = {
                                        navController.navigate(GitHubConfigRoute) {
                                            popUpTo(navController.graph.findStartDestination().id) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                        }
                                    },
                                )
                            }

                            composable<ScheduledAiRequestsRoute> {
                                ScheduledAiRequestsScreen(
                                    viewModel = scheduledAiRequestsViewModel,
                                )
                            }

                            composable<PasswordsRoute> {
                                PasswordsScreen(
                                    viewModel = passwordsViewModel,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
