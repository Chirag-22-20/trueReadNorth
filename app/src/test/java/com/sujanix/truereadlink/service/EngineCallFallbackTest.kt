package com.sujanix.truereadlink.service

import com.sujanix.trueread.engine.ITrueReadEngine
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The app asks for the newest reading call and falls back when the Engine does not have it
 * (an unknown AIDL method answers null). ITrueReadEngine.Default answers null for every call,
 * like an Engine that does not know it.
 */
class EngineCallFallbackTest {

    private val calls = mutableListOf<String>()

    private fun engine(v4: String? = null, v3: String? = null, v2: String? = null) =
        object : ITrueReadEngine.Default() {
            override fun processReadingV4(imagePath: String?): String? = v4.also { calls += "V4" }
            override fun processReadingV3(imagePath: String?): String? = v3.also { calls += "V3" }
            override fun processReadingV2(imagePath: String?): String? = v2.also { calls += "V2" }
        }

    @Test
    fun newEngine_usesV4Only() {
        val reply = """{"result":"6350|digital|false|kwh|0.9800|api","meter_dirty":false}"""
        assertEquals(reply, EngineConnectionManager.readWithNewestCall(engine(v4 = reply), "p"))
        assertEquals(listOf("V4"), calls)
    }

    @Test
    fun engineWithoutV4_fallsBackToV3() {
        val reply = "6350|digital|false|kwh|0.9800|local"
        assertEquals(reply, EngineConnectionManager.readWithNewestCall(engine(v3 = reply), "p"))
        assertEquals(listOf("V4", "V3"), calls)
    }

    @Test
    fun oldEngine_fallsBackToV2() {
        val reply = "6350|digital|false|kwh|0.9800"
        assertEquals(reply, EngineConnectionManager.readWithNewestCall(engine(v2 = reply), "p"))
        assertEquals(listOf("V4", "V3", "V2"), calls)
    }

    @Test
    fun anErrorAnswerIsUsedAsIs_notRetriedWithOlderCalls() {
        val reply = """{"result":"ERROR|API_NO_READING","meter_dirty":true}"""
        assertEquals(reply, EngineConnectionManager.readWithNewestCall(engine(v4 = reply, v3 = "x", v2 = "y"), "p"))
        assertEquals(listOf("V4"), calls)
    }

    @Test
    fun nothingAnswers_givesAnErrorReading() {
        assertEquals("ERROR|Engine returned no result", EngineConnectionManager.readWithNewestCall(engine(), "p"))
    }
}
