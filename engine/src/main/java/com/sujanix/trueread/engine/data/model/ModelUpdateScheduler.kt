package com.sujanix.trueread.engine.data.model

import android.content.Context
import com.sujanix.trueread.engine.utils.AppLog as Log
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

object ModelUpdateScheduler {

    private const val INITIAL_WORK_NAME = "trueread_model_download_initial"
    private const val PERIODIC_WORK_NAME = "trueread_model_update"
    private const val CHANGE_WORK_NAME = "trueread_model_update_on_change"

    /**
     * model_manifest changed in Remote Config (real-time, values already on the phone): check
     * the models now. Runs after a model check already in progress instead of cancelling it.
     */
    fun syncNow(context: Context, reason: String) {
        val request = OneTimeWorkRequestBuilder<ModelDownloadWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork(CHANGE_WORK_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        Log.i("MODEL_SCHEDULER", "Model check queued: model_manifest changed ($reason)")
    }

    fun schedule(context: Context) {

        Log.d(
            "MODEL_SCHEDULER",
            "schedule() called"
        )

        val constraints =
            Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

        // --------------------------------------------------
        // 1. INITIAL MODEL CHECK / DOWNLOAD
        // --------------------------------------------------

        val initialRequest =
            OneTimeWorkRequestBuilder<ModelDownloadWorker>()
                .setConstraints(constraints)
                .build()

        WorkManager
            .getInstance(context)
            .enqueueUniqueWork(
                INITIAL_WORK_NAME,
                ExistingWorkPolicy.KEEP,
                initialRequest
            )

        Log.d(
            "MODEL_SCHEDULER",
            "Initial model worker enqueued"
        )

        // --------------------------------------------------
        // 2. PERIODIC MODEL UPDATE
        // --------------------------------------------------

        val periodicRequest =
            PeriodicWorkRequestBuilder<ModelDownloadWorker>(
                12,
                TimeUnit.HOURS
            )
                .setConstraints(constraints)
                .build()

        WorkManager
            .getInstance(context)
            .enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                periodicRequest
            )

        Log.d(
            "MODEL_SCHEDULER",
            "Periodic model worker scheduled"
        )
    }
}