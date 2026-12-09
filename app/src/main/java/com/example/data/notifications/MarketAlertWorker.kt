package com.example.data.notifications

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.preferences.AlertSettings
import java.util.concurrent.TimeUnit

class MarketAlertWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            MarketAlertEngine.evaluateLiveNetworkAlerts(
                context = applicationContext,
                forceIncludeAlreadyNotifiedToday = false
            )
            Result.success()
        } catch (e: Exception) {
            Log.w(TAG, "Background alert scan failed: ${e.message}")
            Result.retry()
        }
    }

    companion object {
        private const val TAG = "MarketAlertWorker"
        const val UNIQUE_WORK_NAME = "profitearn_periodic_market_alerts"
    }
}

object AlertScheduler {
    fun syncSchedule(context: Context, settings: AlertSettings) {
        val workManager = WorkManager.getInstance(context.applicationContext)
        if (!settings.anyAlertsEnabled) {
            workManager.cancelUniqueWork(MarketAlertWorker.UNIQUE_WORK_NAME)
            return
        }

        val intervalHours = settings.syncIntervalHours.coerceIn(1L, 12L)
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = PeriodicWorkRequestBuilder<MarketAlertWorker>(
            repeatInterval = intervalHours,
            repeatIntervalTimeUnit = TimeUnit.HOURS
        )
            .setConstraints(constraints)
            .build()

        workManager.enqueueUniquePeriodicWork(
            MarketAlertWorker.UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }
}
