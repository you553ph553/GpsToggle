package com.example

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

class UpdateCheckWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val result = UpdateChecker.checkLatestRelease(
            currentVersionName = BuildConfig.VERSION_NAME,
        )
        when (result) {
            is UpdateCheckResult.UpdateAvailable -> {
                UpdateNotificationManager.maybeNotifyNewVersion(
                    context = applicationContext,
                    available = result,
                    currentVersionName = BuildConfig.VERSION_NAME,
                )
            }
            is UpdateCheckResult.UpToDate -> {
                UpdateNotificationManager.cancelUpdateNotification(applicationContext)
            }
            else -> Unit
        }
        return Result.success()
    }

    companion object {
        const val UNIQUE_WORK_NAME = "gps_toggle_periodic_update_check"
        private const val REPEAT_INTERVAL_HOURS = 6L

        fun schedulePeriodicCheck(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<UpdateCheckWorker>(
                REPEAT_INTERVAL_HOURS,
                TimeUnit.HOURS,
            )
                .setConstraints(constraints)
                .build()

            try {
                WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                    UNIQUE_WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    request,
                )
            } catch (_: IllegalStateException) {
                // Ignore if WorkManager is not initialized in unit tests.
            }
        }
    }
}
