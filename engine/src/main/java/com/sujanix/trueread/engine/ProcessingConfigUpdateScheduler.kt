package com.sujanix.trueread.engine

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.time.Duration
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

internal object ProcessingConfigUpdateScheduler {
    private const val WORK_NAME = "trueread_processing_config_daily"

    fun schedule(context: Context) {
        val now = ZonedDateTime.now()
        var nextRun = now.withHour(10).withMinute(0).withSecond(0).withNano(0)
        if (!nextRun.isAfter(now)) nextRun = nextRun.plusDays(1)
        val delay = Duration.between(now, nextRun).toMillis()
        val request = PeriodicWorkRequestBuilder<ProcessingConfigUpdateWorker>(1, TimeUnit.DAYS)
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }
}
