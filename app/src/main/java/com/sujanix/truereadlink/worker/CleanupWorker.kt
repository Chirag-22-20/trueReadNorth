package com.sujanix.truereadlink.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.sujanix.truereadlink.data.repository.UserRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.io.File
import java.util.concurrent.TimeUnit

@HiltWorker
class CleanupWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted workerParams: WorkerParameters,
    private val repository: UserRepository
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        // Get the timestamp for 60 days ago
        val cutoffTimestamp = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(60)
        // Get all the data older than 60 days
        val oldDataList = repository.getOldData(cutoffTimestamp)

        oldDataList.forEach { meterData ->
            // Delete the image files
            val readingImg = File(meterData.kwhImage)
            if (readingImg.exists()) {
                readingImg.delete()
            }

            if(meterData.mdImage != "") {
                val mdImg = File(meterData.mdImage)
                if (mdImg.exists()) {
                    mdImg.delete()
                }
            }

            if(meterData.pfImage != "") {
                val pfImg = File(meterData.pfImage)
                if (pfImg.exists()) {
                    pfImg.delete()
                }
            }

            repository.delete(meterData)
        }

        return Result.success()
    }

    companion object {

        fun scheduleCleanupWorker(context: Context) {
            val cleanupWorkRequest = PeriodicWorkRequestBuilder<CleanupWorker>(1, TimeUnit.DAYS)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "CleanupWork",
                ExistingPeriodicWorkPolicy.KEEP,
                cleanupWorkRequest
            )
        }
    }
}