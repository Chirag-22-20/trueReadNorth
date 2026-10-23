package com.sujanix.trueread.engine

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

/** Hourly best-effort Remote Config refresh. Android may defer this for battery reasons. */
internal class ProcessingConfigUpdateWorker(
    context: Context,
    parameters: WorkerParameters
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result =
        if (ProcessingConfigRepository.getInstance(applicationContext).refreshForScheduledCheck()) {
            Result.success()
        } else {
            Result.retry()
        }
}
