package com.savindu.slate.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/**
 * WorkManager background sync worker with `NetworkType.CONNECTED` constraint and exponential backoff.
 * Automatically flushes newly created or edited slates as soon as internet connectivity is available.
 */
class DriveSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val engine = DriveSyncEngine.getInstance(applicationContext)
        val meta = engine.metaStore.readState()
        if (meta.signedInEmail.isNullOrBlank()) {
            return Result.success()
        }

        val ok = engine.syncAll(emitToastOnError = false, bypassConnectivityPrecheck = true)
        return if (ok) {
            Result.success()
        } else if (runAttemptCount < 5) {
            Result.retry()
        } else {
            Result.failure()
        }
    }

    companion object {
        private const val UNIQUE_ONE_TIME_SYNC = "slate_drive_one_time_sync"
        private const val UNIQUE_PERIODIC_SYNC = "slate_drive_periodic_sync"

        private fun connectedConstraints(): Constraints =
            Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

        fun enqueueOneTimeConnected(context: Context) {
            try {
                val request = OneTimeWorkRequestBuilder<DriveSyncWorker>()
                    .setConstraints(connectedConstraints())
                    .setBackoffCriteria(
                        BackoffPolicy.EXPONENTIAL,
                        15L,
                        TimeUnit.SECONDS
                    )
                    .build()

                // KEEP prevents cancelling an already-running upload worker when multiple slates are saved
                WorkManager.getInstance(context.applicationContext)
                    .enqueueUniqueWork(
                        UNIQUE_ONE_TIME_SYNC,
                        ExistingWorkPolicy.KEEP,
                        request
                    )
            } catch (_: Throwable) {
            }
        }

        fun schedulePeriodicSync(context: Context) {
            try {
                val periodic = PeriodicWorkRequestBuilder<DriveSyncWorker>(15L, TimeUnit.MINUTES)
                    .setConstraints(connectedConstraints())
                    .setBackoffCriteria(
                        BackoffPolicy.EXPONENTIAL,
                        30L,
                        TimeUnit.SECONDS
                    )
                    .build()

                WorkManager.getInstance(context.applicationContext)
                    .enqueueUniquePeriodicWork(
                        UNIQUE_PERIODIC_SYNC,
                        ExistingPeriodicWorkPolicy.KEEP,
                        periodic
                    )
            } catch (_: Throwable) {
            }
        }

        fun cancelAllSyncWork(context: Context) {
            try {
                val wm = WorkManager.getInstance(context.applicationContext)
                wm.cancelUniqueWork(UNIQUE_ONE_TIME_SYNC)
                wm.cancelUniqueWork(UNIQUE_PERIODIC_SYNC)
            } catch (_: Throwable) {
            }
        }
    }
}
