package com.sujanix.trueread.engine

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.concurrent.TimeUnit

class ProcessingConfigRetryTest {
    private fun min(n: Long) = TimeUnit.MINUTES.toMillis(n)

    @Test
    fun retryDelaysGrowThenStayAtOneHour() {
        assertEquals(min(1), ProcessingConfigRepository.retryDelayMs(1))
        assertEquals(min(5), ProcessingConfigRepository.retryDelayMs(2))
        assertEquals(min(15), ProcessingConfigRepository.retryDelayMs(3))
        assertEquals(min(60), ProcessingConfigRepository.retryDelayMs(4))
        assertEquals(min(60), ProcessingConfigRepository.retryDelayMs(50))
    }

    /** Firebase (2 Dec 2026): once every 24 hours, on use or in the background; changes by real-time. */
    @Test
    fun fetchesOnceEvery24Hours() {
        assertEquals(TimeUnit.HOURS.toMillis(24), ProcessingConfigRepository.STALE_AFTER_MS)
        assertEquals(24 * 60 * 60L, ProcessingConfigRepository.FETCH_CACHE_SECONDS)
        assertEquals(24L, ProcessingConfigUpdateScheduler.INTERVAL_HOURS)
    }

    /** The app sends its discom (setDiscom): sb -> sbfg, nb -> nbfg, anything else ignored. */
    @Test
    fun appDiscomPicksTheEntry() {
        assertEquals("sbfg", ProcessingConfigRepository.entryFor("sb"))
        assertEquals("nbfg", ProcessingConfigRepository.entryFor("nb"))
        assertEquals("sbfg", ProcessingConfigRepository.entryFor(" SB "))
        listOf(null, "", "sbfg", "south", "xb").forEach {
            assertEquals("for $it", null, ProcessingConfigRepository.entryFor(it))
        }
        // An app older than setDiscom is the South app.
        assertEquals("sbfg", ProcessingConfigRepository.DEFAULT_ENTRY)
    }

    /** new_meter_processing_mode (2 Dec 2026): one JSON for both discoms; read by entry. */
    @Test
    fun newKeyReadsTheChosenEntry() {
        assertEquals("new_meter_processing_mode", ProcessingConfigRepository.REMOTE_MODE)
        val both = """{"nbfg":{"mode":"local"},"sbfg":{"mode":"api"}}"""
        assertEquals(ProcessingMode.API, ProcessingConfigRepository.modeFromJson(both))
        assertEquals(ProcessingMode.LOCAL, ProcessingConfigRepository.modeFromJson(both, "nbfg"))
        assertEquals(ProcessingMode.LOCAL, ProcessingConfigRepository.modeFromJson("""{"sbfg":{"mode":" Local "}}"""))
    }

    /** Anything unusable gives null, so the phone keeps its last good mode. */
    @Test
    fun unusableNewKeyKeepsTheSavedMode() {
        listOf(
            null, "", "api", "local", "not json {",
            """{"nbfg":{"mode":"api"}}""",            // no sbfg entry
            """{"sbfg":{}}""",                        // no mode
            """{"sbfg":{"mode":"cloud"}}""",          // unknown mode
            """{"sbfg":{"mode":1}}""",                // not a string
            """{"sbfg":"api"}""",                     // not an object
        ).forEach { raw ->
            assertEquals("for $raw", null, ProcessingConfigRepository.modeFromJson(raw))
        }
    }

    @Test
    fun unknownModeIsRejected() {
        assertEquals(null, ProcessingMode.fromOrNull("API "))
        assertEquals(ProcessingMode.API, ProcessingMode.fromOrNull("api"))
        assertEquals(ProcessingMode.LOCAL, ProcessingMode.fromOrNull("local"))
    }
}
