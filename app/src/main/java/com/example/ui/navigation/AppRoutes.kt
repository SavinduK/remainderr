package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable object TasksRoute
@Serializable object AddTaskRoute
@Serializable data class EditTaskRoute(val taskId: String)

@Serializable object DiaryRoute
@Serializable object AddDiaryEntryRoute
@Serializable data class EditDiaryEntryRoute(val folderPath: String)

@Serializable object TransactionsRoute
@Serializable object AddTransactionRoute

@Serializable object NotesRoute
@Serializable data class AddNoteRoute(
    val noteId: String? = null,
    val initialCategory: String? = null,
)

@Serializable object ExamsRoute
@Serializable data class ExamStreamDetailRoute(val streamId: String)
@Serializable data class ExamResultDetailRoute(val examResultId: String)

@Serializable object ToolsRoute
@Serializable object SettingsRoute
@Serializable object AiConfigRoute
@Serializable object GitHubConfigRoute
@Serializable object WidgetCustomizeRoute
@Serializable object GeminiChatCategoriesRoute
@Serializable object DriveSyncOptionsRoute
@Serializable object NotificationTrackingRoute
@Serializable object EmailTrackingRoute
@Serializable object GitHubActivityRoute
@Serializable object ScheduledAiRequestsRoute
@Serializable object GeminiChatRoute
@Serializable object PasswordsRoute
@Serializable object AppUsageRoute
@Serializable object DocumentsRoute

