package com.sujanix.truereadlink.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.sujanix.truereadlink.data.local.entity.OutboxReading

@Dao
interface OutboxDao {

    /** Same record_id replaces the row: a resend never adds a second one. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(row: OutboxReading)

    @Query("SELECT * FROM outbox_readings WHERE record_id = :recordId LIMIT 1")
    suspend fun get(recordId: String): OutboxReading?

    @Query("SELECT COUNT(*) FROM outbox_readings WHERE sync_state = :state")
    suspend fun countInState(state: String): Int

    /** Same 60-day rule as meter_table: only rows that reached TrueReadIntakeSouth. */
    @Query("DELETE FROM outbox_readings WHERE sync_state = 'SENT' AND updated_at < :cutoff")
    suspend fun deleteSentOlderThan(cutoff: Long): Int
}
