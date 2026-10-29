package com.sujanix.trueread.engine.data.model

import android.content.Context
import com.sujanix.trueread.engine.utils.AppLog as Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

/**
 * Runs one model sync. Retries (WorkManager backoff) only for transient failures such as a
 * dropped connection; blocked or deferred models do not cause endless retries — the next
 * periodic check (or a new Firebase publish) handles them.
 */
class ModelDownloadWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        Log.i(TAG, "MODEL_SYNC_STARTED attempt=$runAttemptCount")
        return try {
            val report = ModelManager(applicationContext, FirebaseModelManifestProvider()).syncModels()
            when {
                !report.needsRetry -> {
                    Log.i(TAG, "MODEL_SYNC_DONE $report")
                    Result.success()
                }
                runAttemptCount < MAX_RETRIES -> {
                    Log.w(TAG, "MODEL_SYNC_RETRY $report")
                    Result.retry()
                }
                else -> {
                    Log.e(TAG, "MODEL_SYNC_GAVE_UP after $runAttemptCount attempts; next periodic check retries. $report")
                    Result.success()
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "MODEL_SYNC_CRASHED attempt=$runAttemptCount; existing models stay active", e)
            if (runAttemptCount < MAX_RETRIES) Result.retry() else Result.success()
        }
    }

    companion object {
        private const val TAG = "MODEL_WORKER"
        private const val MAX_RETRIES = 6
    }
}
