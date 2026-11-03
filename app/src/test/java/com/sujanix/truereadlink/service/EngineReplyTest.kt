package com.sujanix.truereadlink.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Engine 5 (V4) JSON reply and older plain replies, and the old "Meter Dirty" rule. */
class EngineReplyTest {

    private fun v4(result: String, verdict: String, extra: String = "") =
        """{"result":"$result","dirty":{"verdict":"$verdict"$extra,"ms":85,"reason":""}}"""

    @Test
    fun v4ReplyGivesTheSameReadingAsV3AndTheVerdict() {
        val reply = EngineReply.from(v4("6350|digital|false|kwh|0.9800|api", "dirty", ""","dirty_score":0.91,"clean_score":0.09"""))
        assertEquals("6350|digital|false|kwh|0.9800|api", reply.result)
        assertTrue(reply.isDirty)
        assertEquals(0.91f, reply.dirty!!.dirtyScore!!, 1e-6f)
        assertEquals(0.09f, reply.dirty!!.cleanScore!!, 1e-6f)
        assertEquals(85L, reply.dirty!!.durationMs)
        // The reading itself is parsed exactly as before.
        val reading = EngineReadingResponse.parse(reply.result)!!
        assertEquals("6350", reading.reading)
        assertEquals("api", reading.source)
    }

    @Test
    fun plainRepliesFromOlderEnginesAndErrorsHaveNoVerdict() {
        for (raw in listOf("6350|digital|false|kwh|0.9800|local", "6350|digital|false|kwh|0.9800",
            "ERROR|Inference timed out", "Engine not connected", "")) {
            val reply = EngineReply.from(raw)
            assertEquals(raw, reply.result)
            assertNull(reply.dirty)
            assertFalse(reply.isDirty)
        }
        assertNull(EngineReply.from(null).dirty)
    }

    @Test
    fun brokenJsonIsKeptAsTheResultWithNoVerdict() {
        val broken = """{"result":"6350|digital"""
        val reply = EngineReply.from(broken)
        assertEquals(broken, reply.result)
        assertNull(reply.dirty)
        assertNull(EngineReply.from("""{"dirty":{"verdict":"dirty"}}""").dirty) // no result field
    }

    @Test
    fun cleanAndUnknownAreNotDirty() {
        assertFalse(EngineReply.from(v4("ERROR|API_NO_READING", "clean")).isDirty)
        assertFalse(EngineReply.from(v4("ERROR|API_NO_READING", "unknown")).isDirty)
        assertEquals("unknown", EngineReply.from("""{"result":"x","dirty":{}}""").dirty!!.verdict)
    }

    @Test
    fun oldRule_meterDirtyOnlyWhenTheModelSaysDirty() {
        assertEquals("Meter Dirty", MeterDirtyRule.exceptionWhenNotFound(EngineReply.from(v4("ERROR|API_NO_READING", "dirty"))))
        assertEquals("", MeterDirtyRule.exceptionWhenNotFound(EngineReply.from(v4("ERROR|API_NO_READING", "clean"))))
        assertEquals("", MeterDirtyRule.exceptionWhenNotFound(EngineReply.from(v4("ERROR|API_NO_READING", "unknown"))))
        assertEquals("", MeterDirtyRule.exceptionWhenNotFound(EngineReply.from("ERROR|API_NO_READING")))
    }
}
