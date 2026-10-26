package com.sujanix.truereadlink.data.repository

import com.sujanix.truereadlink.data.model.MeterData

/**
 * WHEN pending readings are sent. Moved out of [UserRepository.syncBulkData] unchanged so the
 * rules can be locked by unit tests (SyncPolicyTest):
 *
 *  - background sync (the worker): always sends;
 *  - foreground (Submit, billing merge, Profile): sends only when at least `batchSize` readings
 *    are pending, or one of them is two hours old or older.
 */
internal object SyncPolicy {

    const val TWO_HOURS_MS = 2 * 60 * 60 * 1000L

    /** Batch size from Remote Config (`data_batch_size`); never below 1. */
    fun effectiveBatchSize(configured: Int): Int = configured.coerceAtLeast(1)

    fun shouldSendNow(
        backgroundSync: Boolean,
        pending: List<MeterData>,
        batchSize: Int,
        now: Long = System.currentTimeMillis(),
    ): Boolean {
        if (pending.isEmpty()) return false
        if (backgroundSync) return true
        return pending.size >= batchSize || pending.any { isOlderThan(it, TWO_HOURS_MS, now) }
    }

    /** readingDate holds the Submit time in millis; a value that is not a number never counts as old. */
    fun isOlderThan(data: MeterData, ageMs: Long, now: Long = System.currentTimeMillis()): Boolean {
        val readingDate = data.readingDate.toString().toLongOrNull() ?: return false
        return now - readingDate >= ageMs
    }
}
