package com.sujanix.truereadlink.utils.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.media.RingtoneManager
import android.os.Build
import android.text.Html
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.navigation.NavDeepLinkBuilder
import com.sujanix.truereadlink.R
import com.sujanix.truereadlink.ui.activity.StartActivity
import java.net.URL
import kotlin.random.Random

class NotificationWithImageUtil(private val context: Context) {

    @RequiresApi(Build.VERSION_CODES.N)
    fun showNotification(title: String, message: String, image: String) {
        val intent = Intent(context, StartActivity::class.java)
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
//        val pendingIntent = PendingIntent.getActivity(
//            context,0, intent,
//            PendingIntent.FLAG_MUTABLE
//        )

        val pendingIntent = NavDeepLinkBuilder(context)
            .setGraph(R.navigation.nav_graph_auth)
            .setDestination(R.id.notificationFragment)
            .setComponentName(StartActivity::class.java)
            .createPendingIntent()

        val channelId = context.getString(R.string.default_notification_channel_id)
        val defaultSoundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val notificationBuilder = NotificationCompat.Builder(context, channelId)
            .setColor(ContextCompat.getColor(context, android.R.color.holo_red_dark))
            .setSmallIcon(R.drawable.logo)
            .setContentTitle(title)
            .setContentText(Html.fromHtml(message,Html.FROM_HTML_MODE_LEGACY))
            .setStyle(NotificationCompat.BigPictureStyle().bigPicture(
                BitmapFactory.decodeStream(URL(image).openStream()))
            )
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setSound(defaultSoundUri)
            .setContentIntent(pendingIntent)

        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        // Since android Oreo notification channel is needed.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Default Channel",
                NotificationManager.IMPORTANCE_HIGH
            )
            notificationManager.createNotificationChannel(channel)
        }

        notificationManager.notify(Random.nextInt(), notificationBuilder.build())
    }
}