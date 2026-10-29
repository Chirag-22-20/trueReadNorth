package com.sujanix.truereadlink.data.local

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.sujanix.truereadlink.data.model.MeterData
import com.sujanix.truereadlink.session.LocalPreviousStatusLookup
import com.sujanix.truereadlink.session.PreviousStatusRules
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Previous kWh status from meter_table instead of the cons_prev_status_check API. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class PreviousStatusTest {

    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), MeterDatabase::class.java)
        .allowMainThreadQueries().build()
    private val dao = db.meterDao()
    private val lookup = LocalPreviousStatusLookup(dao)

    @After fun close() = db.close()

    private suspend fun save(consumer: String, readAt: Long, kwhStatus: String, status: String = "Ok") =
        dao.insertMeterData(
            MeterData(
                consumerAcNo = consumer, readingDate = readAt.toString(),
                presentMeterStatus = status, ocrKwhStatus = kwhStatus
            )
        )

    private fun resolved(consumer: String) = runBlocking { PreviousStatusRules.resolve(lookup.latestKwhStatus(consumer)) }

    @Test
    fun consumerNotOnThisPhoneIsFailed() {
        assertNull(runBlocking { lookup.latestKwhStatus("100200300") })
        assertEquals("Failed", resolved("100200300"))
    }

    @Test
    fun latestReadingDecides() = runBlocking {
        save("12523", readAt = 1_760_000_000_000, kwhStatus = "Failed")   // September
        save("12523", readAt = 1_762_600_000_000, kwhStatus = "Passed")   // October
        assertEquals("Passed", resolved("12523"))
    }

    @Test
    fun anOlderPassDoesNotWinOverANewerFail() = runBlocking {
        save("12523", readAt = 1_762_600_000_000, kwhStatus = "Failed")
        save("12523", readAt = 1_760_000_000_000, kwhStatus = "Passed")   // saved later, but older reading
        assertEquals("Failed", resolved("12523"))
    }

    @Test
    fun doorLockedVisitWithoutKwhStatusIsSkipped() = runBlocking {
        save("12523", readAt = 1_760_000_000_000, kwhStatus = "Passed")
        save("12523", readAt = 1_762_600_000_000, kwhStatus = "", status = "Door Locked")
        assertEquals("Passed", resolved("12523"))
    }

    @Test
    fun onlyThatConsumersReadingsCount() = runBlocking {
        save("11111", readAt = 1_762_600_000_000, kwhStatus = "Passed")
        assertEquals("Failed", resolved("22222"))
    }

    @Test
    fun anythingOtherThanPassedIsFailed() {
        assertEquals("Passed", PreviousStatusRules.resolve("Passed"))
        assertEquals("Passed", PreviousStatusRules.resolve(" Passed "))
        assertEquals("Failed", PreviousStatusRules.resolve("Failed"))
        assertEquals("Failed", PreviousStatusRules.resolve(""))
        assertEquals("Failed", PreviousStatusRules.resolve(null))
    }
}
