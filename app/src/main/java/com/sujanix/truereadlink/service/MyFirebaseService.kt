package com.sujanix.truereadlink.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.sujanix.truereadlink.utils.AppLog as Log
import androidx.annotation.RequiresApi
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.sujanix.truereadlink.broadcast.NotificationBroadcastReceiver
import com.sujanix.truereadlink.worker.ScheduledWorker.Companion.NOTIFICATION_IMAGE
import com.sujanix.truereadlink.worker.ScheduledWorker.Companion.NOTIFICATION_MESSAGE
import com.sujanix.truereadlink.worker.ScheduledWorker.Companion.NOTIFICATION_TITLE
import com.sujanix.truereadlink.data.model.LoginData
import com.sujanix.truereadlink.data.repository.ServiceRepository
import com.sujanix.truereadlink.data.remote.response.RegisterData
import com.sujanix.truereadlink.utils.notification.NotificationUtil
import com.sujanix.truereadlink.utils.notification.NotificationWithImageUtil
import com.sujanix.truereadlink.utils.UserPreferences
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*
import javax.inject.Inject
import kotlin.random.Random.Default.nextInt

@AndroidEntryPoint
@RequiresApi(Build.VERSION_CODES.N)
/**
 * Custom Firebase Messaging Service to handle incoming Firebase Cloud Messaging (FCM) messages.
 *
 * This service handles notifications received via FCM, schedules alarms for notifications, and updates
 * user tokens with the server.
 */
class MyFirebaseService : FirebaseMessagingService() {

    /**
     * Repository for handling service-related operations, such as inserting notifications into the database.
     */
    @Inject
    lateinit var serviceRepository: ServiceRepository

    /**
     * User preferences for managing user-related data.
     */
    @Inject
    lateinit var userPreferences: UserPreferences

    /**
     * Job for managing coroutine scopes, ensuring that coroutines are properly managed and cancelled.
     */
    private val job = SupervisorJob()

    /**
     * Holds user registration data. This is initialized asynchronously when the service is created.
     */
    private var registerData: RegisterData? = null

    /**
     * Called when the service is created. Initializes the service and collects user registration data.
     */
    override fun onCreate() {
        super.onCreate()
        CoroutineScope(job).launch {
            userPreferences.accessUserData.collect {
                registerData = it
            }
        }
    }

    /**
     * Called when a new FCM message is received. Handles the message and determines whether to show or schedule a notification.
     *
     * @param remoteMessage The FCM message received.
     */
    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        // Check if message contains a data payload.
        remoteMessage.data.isNotEmpty().let {
            Log.d(TAG, "Message data payload: ${remoteMessage.data}")

            // Get message details
            val title = remoteMessage.data["title"]
            val message = remoteMessage.data["message"]
            val image = remoteMessage.data["image"]

            // Check whether the notification is scheduled or not
            val isScheduled = remoteMessage.data["isScheduled"]?.toBoolean()
            isScheduled?.let {
                if (it) {
                    // This is a scheduled notification; schedule it
                    val scheduledTime = remoteMessage.data["scheduledTime"]
                    scheduleAlarm(scheduledTime, title, message, image)
                } else {
                    // This is an immediate notification; show it now
                    showNotification(title!!, message!!, image!!)
                    saveNotification(title, message, image)
                }
            }
        }
    }

    /**
     * Schedules an alarm to show a notification at the specified time.
     *
     * @param scheduledTimeString The time to schedule the notification in "yyyy-MM-dd HH:mm:ss" format.
     * @param title The title of the notification.
     * @param message The message of the notification.
     * @param image The image URL or path for the notification.
     */
    private fun scheduleAlarm(
        scheduledTimeString: String?,
        title: String?,
        message: String?,
        image: String?
    ) {
        val alarmMgr = applicationContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val alarmIntent =
            Intent(applicationContext, NotificationBroadcastReceiver::class.java).let { intent ->
                intent.putExtra(NOTIFICATION_TITLE, title)
                intent.putExtra(NOTIFICATION_MESSAGE, message)
                intent.putExtra(NOTIFICATION_IMAGE, image)
                PendingIntent.getBroadcast(applicationContext, nextInt(1000), intent, PendingIntent.FLAG_IMMUTABLE)
            }

        // Parse schedule time
        val scheduledTime = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
            .parse(scheduledTimeString!!)

        scheduledTime?.let {
            // With set(), it'll set a non-repeating one-time alarm.
            alarmMgr.set(
                AlarmManager.RTC_WAKEUP,
                it.time,
                alarmIntent
            )
        }
    }

    /**
     * Shows a notification immediately.
     *
     * @param title The title of the notification.
     * @param message The message of the notification.
     * @param image The image URL or path for the notification.
     */
    private fun showNotification(title: String, message: String, image: String) {
        if (image != "") {
            NotificationWithImageUtil(applicationContext).showNotification(title, message, image)
        } else {
            NotificationUtil(applicationContext).showNotification(title, message)
        }
    }

    /**
     * Saves the notification details to the local database.
     *
     * @param title The title of the notification.
     * @param messageBody The message of the notification.
     * @param image The image URL or path for the notification.
     */
    private fun saveNotification(title: String, messageBody: String, image: String) {
        CoroutineScope(job).launch {
            serviceRepository.insertNotification(title, messageBody, image)
        }
    }

    /**
     * Called when a new FCM token is generated. Updates the server with the new token.
     *
     * @param token The new FCM token.
     */
    override fun onNewToken(token: String) {
        Log.d(TAG, "Refreshed token: $token")

        registerData?.let {
            CoroutineScope(job).launch {
                serviceRepository.updateToken(
                    LoginData(registerData!!.mrId, registerData!!.androidToken)
                )
            }
        }
    }

    companion object {
        private const val TAG = "MyFirebaseMsgService"
    }
}