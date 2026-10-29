package com.sujanix.truereadlink.broadcast

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.sujanix.truereadlink.utils.AppLog as Log
import androidx.annotation.RequiresApi
import androidx.work.Data
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkManager
import com.sujanix.truereadlink.worker.ScheduledWorker
import com.sujanix.truereadlink.worker.ScheduledWorker.Companion.NOTIFICATION_IMAGE
import com.sujanix.truereadlink.worker.ScheduledWorker.Companion.NOTIFICATION_MESSAGE
import com.sujanix.truereadlink.worker.ScheduledWorker.Companion.NOTIFICATION_TITLE
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class NotificationBroadcastReceiver : BroadcastReceiver() {

    @RequiresApi(Build.VERSION_CODES.N)
    override fun onReceive(context: Context?, intent: Intent?) {
        intent?.let {
            val title = it.getStringExtra(NOTIFICATION_TITLE)
            val message = it.getStringExtra(NOTIFICATION_MESSAGE)
            val image = it.getStringExtra(NOTIFICATION_IMAGE)


            // Create Notification Data
            val notificationData = Data.Builder()
                .putString(NOTIFICATION_TITLE, title)
                .putString(NOTIFICATION_MESSAGE, message)
                .putString(NOTIFICATION_IMAGE, image)
                .build()

            // Init Worker
            val work = OneTimeWorkRequest.Builder(ScheduledWorker::class.java)
                .setInputData(notificationData)
                .build()

            // Start Worker
            WorkManager.getInstance().beginWith(work).enqueue()


            Log.d(javaClass.name, "WorkManager is Enqueued.")
        }
    }
}