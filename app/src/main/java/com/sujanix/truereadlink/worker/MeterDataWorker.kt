package com.sujanix.truereadlink.worker

import android.content.Context
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.hilt.work.HiltWorker
import androidx.work.ListenableWorker.Result.retry
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.sujanix.truereadlink.data.repository.UserRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Calendar
import javax.inject.Inject

/**
 * Worker for handling background tasks related to meter data synchronization.
 * This worker uses Hilt for dependency injection and performs operations on a background thread.
 *
 * @property context The context in which this worker is operating.
 * @property params The parameters used to configure the worker.
 */
@HiltWorker
class MeterDataWorker @AssistedInject constructor(
    @Assisted
    private val context: Context,
    @Assisted
    params: WorkerParameters,
) : Worker(context, params) {

    @Inject
    lateinit var repository: UserRepository

    /**
     * Performs the background work for syncing meter data.
     * This method is executed in a background thread.
     *
     * @return Result of the work operation. Returns [Result.success] on success, or retries on failure.
     */
    @RequiresApi(Build.VERSION_CODES.O)
    override fun doWork(): Result {
        Log.d("Worker......", "Worker Started")

        CoroutineScope(Dispatchers.IO).launch {
            try {
                repository.syncBulkData(true)
            } catch (e: Exception) {
                e.printStackTrace()
                retry()
            }
        }
        return Result.success()
    }

    companion object {
        /**
         * Calculates the initial delay for scheduling the worker, aiming to start the work at 9 PM.
         *
         * @return The delay in milliseconds until 9 PM the next day.
         */
        fun getInitialDelay(): Long {
            val currentDateTime = Calendar.getInstance()
            val ninePMDateTime = Calendar.getInstance().apply {
                add(Calendar.DAY_OF_YEAR, 1)
                set(Calendar.HOUR_OF_DAY, 21)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            return ninePMDateTime.timeInMillis - currentDateTime.timeInMillis
        }
    }
}
