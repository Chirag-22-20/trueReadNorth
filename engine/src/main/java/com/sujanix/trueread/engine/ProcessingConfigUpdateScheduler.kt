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
 * The once-a-day Remote Config fetch when the Engine is not used that day: every
 * [INTERVAL_HOURS] hours when online, with WorkManager's backoff on failure. It fetches only when
 * the last fetch is 24 hours old (see ProcessingConfigRepository). Changes in between come by
 * real-time. (Hourly until 20 Nov 2026, 6 hours until 2 Dec 2026.)
 */
internal object ProcessingConfigUpdateScheduler {
    // A new name: KEEP would leave phones on the old 6 hour job under the old name.
    private const val WORK_NAME = "trueread_processing_config_24h"
    private val OLD_WORK_NAMES = listOf(
        "trueread_processing_config_6h", "trueread_processing_config_daily", "trueread_processing_config_hourly"
    )
    internal const val INTERVAL_HOURS = 24L

    fun schedule(context: Context) {
        val workManager = WorkManager.getInstance(context)
        OLD_WORK_NAMES.forEach { workManager.cancelUniqueWork(it) } // replaced by this check
        val request = PeriodicWorkRequestBuilder<ProcessingConfigUpdateWorker>(INTERVAL_HOURS, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
            .build()
        workManager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }
}
