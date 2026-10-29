package com.sujanix.truereadlink.worker

import android.content.Context
import android.os.Build
import com.sujanix.truereadlink.utils.AppLog as Log
import androidx.annotation.RequiresApi
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.sujanix.truereadlink.utils.notification.NotificationUtil
import com.sujanix.truereadlink.utils.notification.NotificationWithImageUtil
import com.sujanix.truereadlink.data.local.MeterDatabase
import com.sujanix.truereadlink.data.remote.RemoteDataSource
import com.sujanix.truereadlink.data.remote.UserApi
import com.sujanix.truereadlink.data.repository.ServiceRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * A Worker subclass responsible for executing scheduled tasks.
 * This worker processes notifications and performs additional background tasks.
 *
 * @param appContext The context in which this worker is operating.
 * @param workerParams The parameters used to configure the worker.
 */
@RequiresApi(Build.VERSION_CODES.N)
class ScheduledWorker(appContext: Context, workerParams: WorkerParameters) :
    Worker(appContext, workerParams) {

    private val database by lazy { MeterDatabase.getDatabase(appContext) }
    private val remoteDataSource by lazy { RemoteDataSource() }
    private val serviceRepository by lazy {
        ServiceRepository(
            remoteDataSource.buildApi(UserApi::class.java),
            database.notificationDao()
        )
    }

    private val job = SupervisorJob()

    /**
     * Performs the background work when this worker is invoked.
     * The work includes processing notifications and other background tasks.
     *
     * @return Result of the work operation. Returns [Result.success] on successful completion.
     */
    override fun doWork(): Result {
        Log.d(TAG, "Work START")

        // A push without a title/message used to crash this worker with a NullPointerException.
        val title = inputData.getString(NOTIFICATION_TITLE).orEmpty()
        val message = inputData.getString(NOTIFICATION_MESSAGE).orEmpty()
        val image = inputData.getString(NOTIFICATION_IMAGE).orEmpty()
        if (title.isBlank() && message.isBlank()) {
            Log.w(TAG, "Ignoring empty notification")
            return Result.success()
        }

        // Inserting the notification data into the database
        CoroutineScope(job).launch {
            runCatching { serviceRepository.insertNotification(title, message, image) }
                .onFailure { Log.e(TAG, "Failed to store notification", it) }
        }

        // Display the notification
        if (image.isNotBlank()) {
            NotificationWithImageUtil(applicationContext).showNotification(title, message, image)
        } else {
            NotificationUtil(applicationContext).showNotification(title, message)
        }

        Log.d(TAG, "Work DONE")
        return Result.success()
    }

    companion object {
        private const val TAG = "ScheduledWorker"

        /** Key for the notification title in the input data */
        const val NOTIFICATION_TITLE = "notification_title"

        /** Key for the notification message in the input data */
        const val NOTIFICATION_MESSAGE = "notification_message"

        /** Key for the notification image in the input data */
        const val NOTIFICATION_IMAGE = "notification_image"
    }
}
