package com.sujanix.truereadlink.data.repository

import android.os.Build
import android.text.Html
import androidx.annotation.RequiresApi
import com.sujanix.truereadlink.data.model.LoginData
import com.sujanix.truereadlink.data.local.dao.NotificationDao
import com.sujanix.truereadlink.data.local.entity.Notification
import com.sujanix.truereadlink.data.remote.UserApi
import javax.inject.Inject

/**
 * Repository for managing service-related operations.
 * Provides methods for interacting with [UserApi] to perform API operations and with [NotificationDao] for handling notifications.
 *
 * @property api The API interface for performing user-related operations.
 * @property notificationDao The DAO interface for accessing notification data from the database.
 */
class ServiceRepository @Inject constructor(
    private val api: UserApi,
    private val notificationDao: NotificationDao
) : BaseRepository() {

    /**
     * Inserts a notification into the database.
     *
     * @param title The title of the notification.
     * @param message The message content of the notification, which is converted from HTML.
     * @param image The URL or path of the image associated with the notification.
     */
    @RequiresApi(Build.VERSION_CODES.N)
    suspend fun insertNotification(
        title: String,
        message: String,
        image: String
    ) = notificationDao.insert(
        Notification(
            title = title,
            message = Html.fromHtml(message, Html.FROM_HTML_MODE_LEGACY).toString().trim(),
            created = System.currentTimeMillis(),
            image = image
        )
    )

    /**
     * Updates the user's token by making an API call.
     *
     * @param loginData The [LoginData] object containing user credentials and other required information for login.
     * @return A [Resource] representing the result of the API call. It contains the API response on success or an error on failure.
     */
    suspend fun updateToken(
        loginData: LoginData
    ) = safeApiCall {
        api.loginUser(loginData)
    }
}