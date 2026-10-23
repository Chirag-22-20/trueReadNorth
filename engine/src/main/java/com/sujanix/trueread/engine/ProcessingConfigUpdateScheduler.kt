package com.sujanix.trueread.engine

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

/**
 * Background safety net for the processing mode: every hour when online, with WorkManager's
 * backoff on failure. Real-time updates and the 15 min on-use check do most of the work.
 */
internal object ProcessingConfigUpdateScheduler {
    private const val WORK_NAME = "trueread_processing_config_hourly"
    private const val OLD_DAILY_WORK_NAME = "trueread_processing_config_daily"

    fun schedule(context: Context) {
        val workManager = WorkManager.getInstance(context)
        workManager.cancelUniqueWork(OLD_DAILY_WORK_NAME) // replaced by the hourly check
        val request = PeriodicWorkRequestBuilder<ProcessingConfigUpdateWorker>(1, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
            .build()
        workManager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }
}
