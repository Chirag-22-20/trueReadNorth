package com.sujanix.truereadlink.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Engine 5 (V4) JSON reply and older plain replies, and the old "Meter Dirty" rule. */
class EngineReplyTest {

    private fun v4(result: String, dirty: Boolean) = """{"result":"$result","meter_dirty":$dirty}"""

    @Test
    fun v4ReplyGivesTheSameReadingAsV3AndTrueFalse() {
        val reply = EngineReply.from(v4("6350|digital|false|kwh|0.9800|api", true))
        assertEquals("6350|digital|false|kwh|0.9800|api", reply.result)
        assertEquals(true, reply.meterDirty)
        // The reading itself is parsed exactly as before.
        val reading = EngineReadingResponse.parse(reply.result)!!
        assertEquals("6350", reading.reading)
        assertEquals("api", reading.source)
        assertEquals(false, EngineReply.from(v4("NA|unknown|false|kwh|0.0000", false)).meterDirty)
    }

    @Test
    fun plainRepliesFromOlderEnginesAndErrorsHaveNoAnswer() {
        for (raw in listOf("6350|digital|false|kwh|0.9800|local", "6350|digital|false|kwh|0.9800",
            "ERROR|Inference timed out", "Engine not connected", "")) {
            val reply = EngineReply.from(raw)
            assertEquals(raw, reply.result)
            assertNull(reply.meterDirty)
            assertFalse(reply.isDirty)
        }
        assertNull(EngineReply.from(null).meterDirty)
    }

    @Test
    fun brokenJsonIsKeptAsTheResult() {
        val broken = """{"result":"6350|digital"""
        val reply = EngineReply.from(broken)
        assertEquals(broken, reply.result)
        assertNull(reply.meterDirty)
        assertNull(EngineReply.from("""{"meter_dirty":true}""").meterDirty) // no result field
        assertNull(EngineReply.from("""{"result":"x","meter_dirty":"yes"}""").meterDirty) // not a boolean
    }

    @Test
    fun oldRule_meterDirtyOnlyWhenTrue() {
        assertEquals("Meter Dirty", MeterDirtyRule.exceptionWhenNotFound(EngineReply.from(v4("ERROR|API_NO_READING", true))))
        assertEquals("", MeterDirtyRule.exceptionWhenNotFound(EngineReply.from(v4("ERROR|API_NO_READING", false))))
        assertEquals("", MeterDirtyRule.exceptionWhenNotFound(EngineReply.from("ERROR|API_NO_READING")))
        assertTrue(EngineReply.from(v4("x", true)).isDirty)
    }

    @Test
    fun editedReading_meterDirtyIsNeverReplacedByIncorrectReading() {
        assertEquals("Meter Dirty", MeterDirtyRule.exceptionWhenEdited("Meter Dirty"))
        assertEquals("Incorrect Reading", MeterDirtyRule.exceptionWhenEdited(""))
        assertEquals("Incorrect Reading", MeterDirtyRule.exceptionWhenEdited("Incorrect Reading"))
        assertEquals("Incorrect Reading", MeterDirtyRule.exceptionWhenEdited("Image Spoofed")) // as before
        assertEquals("Incorrect Reading", MeterDirtyRule.exceptionWhenEdited("No Exception Found"))
    }

    @Test
    fun noExceptionFound_onlyForCapturedReadingsNotEdited() {
        assertEquals("No Exception Found", MeterDirtyRule.savedException(""))
        assertEquals("Image Spoofed", MeterDirtyRule.savedException("Image Spoofed"))
        assertEquals("Incorrect Reading", MeterDirtyRule.savedException("Incorrect Reading"))
        // Record for a Passed reading: only rows saved as "No Exception Found" get it.
        assertEquals("No Exception Found", MeterDirtyRule.exceptionWhenPassed("No Exception Found"))
        assertEquals("", MeterDirtyRule.exceptionWhenPassed("")) // analog defaults / not-available rows
        assertEquals("", MeterDirtyRule.exceptionWhenPassed("Image Spoofed")) // as before
        // A restored row is edited on screen with an empty exception, as before.
        assertEquals("", MeterDirtyRule.screenException("No Exception Found"))
        // What the backend gets (2 Dec 2026): "No Exception Found" is sent as "".
        assertEquals("", MeterDirtyRule.forBackend("No Exception Found"))
        assertEquals("", MeterDirtyRule.forBackend(" no exception found "))
        assertEquals("", MeterDirtyRule.forBackend(null))
        assertEquals("Meter Dirty", MeterDirtyRule.forBackend("Meter Dirty"))
        assertEquals("Incorrect Reading", MeterDirtyRule.forBackend("Incorrect Reading"))
        assertEquals("Incorrect Reading", MeterDirtyRule.screenException("Incorrect Reading"))
    }
}
