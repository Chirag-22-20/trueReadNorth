package com.sujanix.truereadlink.worker

import android.content.Context
import android.net.Uri
import com.sujanix.truereadlink.utils.AppLog as Log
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

/**
 * Deletes readings (and their photos) older than 60 days **that have reached the server**.
 *
 * It used to delete every old record, so a reading that never synced (offline device, server
 * rejection, failed image upload) was silently destroyed after 60 days.
 */
@HiltWorker
class CleanupWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted workerParams: WorkerParameters,
    private val repository: UserRepository
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        val cutoff = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(RETENTION_DAYS)
        val old = repository.getOldPushedData(cutoff)
        old.forEach { meterData ->
            listOf(
                meterData.kwhImage, meterData.mdImage, meterData.pfImage,
                meterData.Kvah_Image, meterData.eKwh_Image, meterData.eKvah_Image
            ).forEach(::deleteLocalImage)
            repository.delete(meterData)
        }
        val outbox = repository.deleteSentOutboxOlderThan(cutoff)
        Log.d(TAG, "Removed ${old.size} synced readings and $outbox sent outbox rows older than $RETENTION_DAYS days")
        return Result.success()
    }

    private fun deleteLocalImage(path: String) {
        if (path.isBlank() || path.startsWith("http")) return
        val file = if (path.startsWith("file:")) Uri.parse(path).path?.let(::File) else File(path)
        if (file?.isFile == true) file.delete()
    }

    companion object {
        private const val TAG = "CleanupWorker"
        private const val RETENTION_DAYS = 60L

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
