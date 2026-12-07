package com.example

import android.app.Application
import com.example.data.local.AppDatabase
import com.example.data.local.DiaryFileStore
import com.example.data.local.SecureConfigStore
import com.example.data.remote.GeminiChatManager
import com.example.data.remote.GitHubActivityManager
import com.example.data.remote.GmailTrackingManager
import com.example.data.remote.GoogleDriveSyncManager
import com.example.data.repository.RemainderrRepository

class AppContainer(application: Application) {
    val database: AppDatabase by lazy { AppDatabase.getInstance(application) }
    val repository: RemainderrRepository by lazy { RemainderrRepository(application, database) }
    val secureConfigStore: SecureConfigStore by lazy { SecureConfigStore(application) }
    val diaryFileStore: DiaryFileStore by lazy { DiaryFileStore(application) }
    val googleDriveSyncManager: GoogleDriveSyncManager by lazy {
        GoogleDriveSyncManager(application, repository, secureConfigStore)
    }
    val gmailTrackingManager: GmailTrackingManager by lazy {
        GmailTrackingManager(application, repository, secureConfigStore)
    }
    val gitHubActivityManager: GitHubActivityManager by lazy {
        GitHubActivityManager(repository, secureConfigStore)
    }
    val geminiChatManager: GeminiChatManager by lazy {
        GeminiChatManager(repository, secureConfigStore)
    }
}

class RemainderrApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
