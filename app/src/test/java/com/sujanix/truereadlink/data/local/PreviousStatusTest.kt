package com.sujanix.truereadlink.data.local

import android.app.Application
import com.sujanix.truereadlink.data.intake.ConsumerOcrStatusReader
import com.sujanix.truereadlink.session.ApiPreviousStatusLookup
import com.sujanix.truereadlink.session.PreviousStatusRules
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Previous kWh status (2 Dec 2026): only the consumer-ocr-status API, no lookup in this phone's
 * meter_table. Only "Failed" is Failed; anything else is Passed.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class PreviousStatusTest {

    /** consumer-ocr-status stand-in: consumer -> what the API answers (absent = no status). */
    private val api = mutableMapOf<String, String>()
    private val calls = mutableListOf<String>()
    private val remote = object : ConsumerOcrStatusReader() {
        override suspend fun kwhStatus(consumerNo: String, discom: String): String? {
            calls += consumerNo
            return api[consumerNo]
        }
    }
    private val lookup = ApiPreviousStatusLookup(remote)

    private fun resolved(consumer: String) = runBlocking { PreviousStatusRules.resolve(lookup.latestKwhStatus(consumer)) }

    @Test
    fun apiAnswerIsUsed() {
        api["0401573075"] = "Passed"
        assertEquals("Passed", resolved("0401573075"))
        api["10120000010"] = "Failed"
        assertEquals("Failed", resolved("10120000010"))
    }

    @Test
    fun alwaysAsksTheApi() {
        resolved("12523")
        resolved("12523")
        assertEquals(listOf("12523", "12523"), calls)
    }

    @Test
    fun noStatusFromTheApiIsPassed() {
        assertEquals("Passed", resolved("999"))
    }

    @Test
    fun onlyFailedIsFailed() {
        assertEquals("Passed", PreviousStatusRules.resolve("Passed"))
        assertEquals("Passed", PreviousStatusRules.resolve(" Passed "))
        assertEquals("Failed", PreviousStatusRules.resolve("Failed"))
        assertEquals("Failed", PreviousStatusRules.resolve(" failed "))
        assertEquals("Passed", PreviousStatusRules.resolve(""))   // default
        assertEquals("Passed", PreviousStatusRules.resolve(null)) // no / late / null answer
        assertEquals("Passed", PreviousStatusRules.resolve("something else"))
    }
}
