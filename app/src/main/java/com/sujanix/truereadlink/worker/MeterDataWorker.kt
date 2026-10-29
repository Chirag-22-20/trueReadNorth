package com.sujanix.truereadlink.worker

import android.content.Context
import com.sujanix.truereadlink.utils.AppLog as Log
import androidx.hilt.work.HiltWorker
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
import androidx.work.workDataOf
import com.sujanix.truereadlink.data.remote.Resource
import com.sujanix.truereadlink.data.repository.UserRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * Pushes pending readings to the server.
 *
 * The previous version launched the sync in a fire-and-forget coroutine and returned
 * `success()` immediately, so WorkManager could kill the process mid-upload and failures were
 * never retried. This one suspends until the sync finishes and asks WorkManager to retry
 * (with exponential backoff) when the network or server fails.
 */
@HiltWorker
class MeterDataWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val repository: UserRepository,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        Log.d(TAG, "Sync started (attempt ${runAttemptCount + 1}, source=${inputData.getString(KEY_SOURCE)})")
        return try {
            when (val result = repository.syncBulkData(backGroundSync = true)) {
                is Resource.Success -> {
                    val pending = repository.pendingCount()
                    Log.d(TAG, "Sync done: ${result.value.message}, still pending=$pending")
                    // Records rejected by the server or with failed images are retried later.
                    if (pending > 0 && runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.success()
                }
                is Resource.Failure -> if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.failure()
                Resource.Loading -> Result.success()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Sync crashed", e)
            if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.failure()
        }
    }

    companion object {
        private const val TAG = "MeterDataWorker"
        private const val PERIODIC_NAME = "MeterDataWorker"
        private const val ONE_TIME_NAME = "MeterDataSyncNow"
        private const val KEY_SOURCE = "source"
        private const val MAX_ATTEMPTS = 8

        private val networkConstraint = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        /** Daily sync at ~9 PM, as before. Safe to call on every app start. */
        fun schedulePeriodic(context: Context) {
            val request = PeriodicWorkRequestBuilder<MeterDataWorker>(24, TimeUnit.HOURS)
                .setInitialDelay(getInitialDelay(), TimeUnit.MILLISECONDS)
                .setConstraints(networkConstraint)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
                .setInputData(workDataOf(KEY_SOURCE to "daily"))
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(PERIODIC_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        /**
         * Sync as soon as the device is online. Called on app start and whenever a foreground
         * sync could not finish, so readings taken offline go up without waiting for 9 PM.
         */
        fun requestSyncNow(context: Context, source: String) {
            val request = OneTimeWorkRequestBuilder<MeterDataWorker>()
                .setConstraints(networkConstraint)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
                .setInputData(workDataOf(KEY_SOURCE to source))
                .build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork(ONE_TIME_NAME, ExistingWorkPolicy.KEEP, request)
        }

        /** Delay until 9 PM tomorrow (the original schedule). */
        fun getInitialDelay(): Long {
            val now = Calendar.getInstance()
            val ninePm = Calendar.getInstance().apply {
                add(Calendar.DAY_OF_YEAR, 1)
                set(Calendar.HOUR_OF_DAY, 21)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            return ninePm.timeInMillis - now.timeInMillis
        }
    }
}
