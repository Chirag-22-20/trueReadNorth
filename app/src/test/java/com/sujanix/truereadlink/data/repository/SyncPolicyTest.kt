package com.sujanix.truereadlink.data.repository

import com.sujanix.truereadlink.data.model.MeterData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Locks the production sync rules: batch size, the two-hour rule and background sync. */
class SyncPolicyTest {

    private val now = 1_793_007_595_000L
    private val minute = 60_000L

    private fun reading(acNo: String, savedMsAgo: Long) =
        MeterData(consumerAcNo = acNo, readingDate = (now - savedMsAgo).toString())

    private fun fresh(count: Int) = (1..count).map { reading("c$it", 5 * minute) }

    @Test
    fun nothingPendingNeverSends() {
        assertFalse(SyncPolicy.shouldSendNow(backgroundSync = false, pending = emptyList(), batchSize = 10, now = now))
        assertFalse(SyncPolicy.shouldSendNow(backgroundSync = true, pending = emptyList(), batchSize = 10, now = now))
    }

    @Test
    fun foregroundWaitsUntilTheBatchIsFull() {
        // Seen on 26 Oct: one reading submitted, batch size 10 -> "pushed=0", it waits.
        assertFalse(SyncPolicy.shouldSendNow(false, fresh(1), 10, now))
        assertFalse(SyncPolicy.shouldSendNow(false, fresh(9), 10, now))
        assertTrue(SyncPolicy.shouldSendNow(false, fresh(10), 10, now))
        assertTrue(SyncPolicy.shouldSendNow(false, fresh(11), 10, now))
    }

    @Test
    fun foregroundSendsOnceOneReadingIsTwoHoursOld() {
        val justUnder = fresh(2) + reading("old", SyncPolicy.TWO_HOURS_MS - 1)
        assertFalse(SyncPolicy.shouldSendNow(false, justUnder, 10, now))
        val exactly = fresh(2) + reading("old", SyncPolicy.TWO_HOURS_MS)
        assertTrue(SyncPolicy.shouldSendNow(false, exactly, 10, now))
        assertTrue(SyncPolicy.shouldSendNow(false, listOf(reading("old", 3 * 60 * minute)), 10, now))
    }

    @Test
    fun backgroundAndAppStartSendEverything() {
        assertTrue(SyncPolicy.shouldSendNow(true, fresh(1), 10, now))
    }

    @Test
    fun aReadingDateThatIsNotANumberNeverCountsAsOld() {
        val odd = MeterData(consumerAcNo = "x", readingDate = "26-10-2026 15:09")
        assertFalse(SyncPolicy.isOlderThan(odd, SyncPolicy.TWO_HOURS_MS, now))
        assertFalse(SyncPolicy.shouldSendNow(false, listOf(odd), 10, now))
    }

    @Test
    fun batchSizeIsNeverBelowOne() {
        assertEquals(1, SyncPolicy.effectiveBatchSize(0))
        assertEquals(1, SyncPolicy.effectiveBatchSize(-5))
        assertEquals(10, SyncPolicy.effectiveBatchSize(10))
        assertTrue(SyncPolicy.shouldSendNow(false, fresh(1), SyncPolicy.effectiveBatchSize(0), now))
    }

    @Test
    fun twoHoursIsTwoHours() = assertEquals(7_200_000L, SyncPolicy.TWO_HOURS_MS)
}
