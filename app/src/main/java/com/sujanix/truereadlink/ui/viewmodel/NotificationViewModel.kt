package com.sujanix.truereadlink.ui.viewmodel

import androidx.lifecycle.LiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.asLiveData
import androidx.lifecycle.viewModelScope
import com.sujanix.truereadlink.data.local.dao.NotificationDao
import com.sujanix.truereadlink.data.local.entity.Notification
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
/**
 * ViewModel for managing notifications in the app.
 * Handles notification CRUD operations and provides a way to react to notification events.
 *
 * @property notificationDao The Data Access Object (DAO) used for notification operations.
 */
@HiltViewModel
class NotificationViewModel @Inject constructor(
    private val notificationDao: NotificationDao
) : ViewModel() {

    /**
     * A channel for emitting notification events, such as undo delete messages.
     */
    private val notificationsEventChannel = Channel<NotificationsEvent>()

    /**
     * A flow that emits [NotificationsEvent] objects.
     * Observers can collect this flow to react to notification events.
     */
    val notificationEvent = notificationsEventChannel.receiveAsFlow()

    /**
     * A LiveData object that observes all notifications from the DAO.
     * Exposes a list of notifications to the UI.
     */
    val notifications: LiveData<List<Notification>> =
        notificationDao.getAllNotifications().asLiveData()

    /**
     * Inserts a new [Notification] into the database.
     *
     * @param notification The notification to be inserted.
     */
    fun insert(notification: Notification) = viewModelScope.launch {
        notificationDao.insert(notification)
    }

    /**
     * Handles the event when a notification is swiped.
     * Deletes the notification from the database and sends an event to show an undo delete message.
     *
     * @param notification The notification that was swiped.
     */
    fun onTaskSwiped(notification: Notification) = viewModelScope.launch {
        notificationDao.delete(notification)
        notificationsEventChannel.send(NotificationsEvent.ShowUndoDeleteTaskMessage(notification))
    }

    /**
     * Handles the undo delete action for a notification.
     * Re-inserts the notification into the database.
     *
     * @param notification The notification to be reinserted.
     */
    fun onUndoDeleteClick(notification: Notification) = viewModelScope.launch {
        notificationDao.insert(notification)
    }

    /**
     * Sealed class representing events related to notifications.
     */
    sealed class NotificationsEvent {
        /**
         * Event that indicates a notification was deleted and can be undone.
         *
         * @property notification The notification that was deleted.
         */
        data class ShowUndoDeleteTaskMessage(val notification: Notification) : NotificationsEvent()
    }
}
