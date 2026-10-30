package com.sujanix.truereadlink.data.intake

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** synced_at changes on every send; the failed-table id must not, so a resend replaces its item. */
class SyncedAtTest {

    private val record = linkedMapOf<String, Any?>(
        "record_id" to "SBPDCL#2151#1101#2026-10-01",
        "consumer_account_no" to "2151",
        "pf_reading" to "10",
    )

    @Test fun failedIdIgnoresSyncedAt() = assertEquals(
        FailedItemBuilder.failedId(record + ("synced_at" to "2026-10-30T14:00:00+05:30")),
        FailedItemBuilder.failedId(record + ("synced_at" to "2026-10-30T16:30:00+05:30")),
    )

    @Test fun failedIdStillChangesWithTheReading() = assertNotEquals(
        FailedItemBuilder.failedId(record),
        FailedItemBuilder.failedId(record + ("pf_reading" to "11")),
    )

    @Test fun syncedAtIsIndianTime() {
        // 08:55 UTC = 14:25 in India.
        val millis = java.time.ZonedDateTime.parse("2026-10-30T08:55:00Z").toInstant().toEpochMilli()
        assertEquals("2026-10-30T14:25:00+05:30", IntakeRecordBuilder.isoTimestamp(millis))
    }
}
