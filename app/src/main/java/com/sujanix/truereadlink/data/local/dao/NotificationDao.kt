package com.sujanix.truereadlink.data.local.dao

import androidx.room.*
import com.sujanix.truereadlink.data.local.entity.Notification
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object (DAO) for interacting with the `notification_table` in the database.
 *
 * Provides methods for performing CRUD operations on `Notification` entries, including inserting, deleting,
 * and querying notifications. This DAO uses Room persistence library to abstract raw SQL queries and
 * provide a type-safe interface for accessing and manipulating notification data.
 */
@Dao
interface NotificationDao {

    /**
     * Retrieves all notifications from the `notification_table` ordered by creation date in descending order.
     *
     * @return A `Flow` object containing a list of `Notification` entries. The `Flow` allows observing changes
     *         to the list of notifications in real-time.
     */
    @Query("SELECT * FROM notification_table ORDER BY created DESC")
    fun getAllNotifications(): Flow<List<Notification>>

    /**
     * Inserts a new `Notification` entry or replaces an existing entry if a conflict occurs.
     *
     * @param notification The notification to insert or update.
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(notification: Notification)

    /**
     * Deletes a specific `Notification` entry.
     *
     * @param notification The notification to delete.
     */
    @Delete
    suspend fun delete(notification: Notification)
}
