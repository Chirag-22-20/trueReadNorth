package com.sujanix.truereadlink.service

import android.app.Application
import com.sujanix.trueread.engine.ITrueReadEngine
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The app tells the Engine its discom ("nb"), then asks for the newest reading call and falls
 * back when the Engine does not have it (an unknown AIDL method answers null).
 * ITrueReadEngine.Default answers null / does nothing for every call, like an Engine that does
 * not know it. Robolectric: a failing setDiscom is logged with android.util.Log.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class EngineCallFallbackTest {

    private val calls = mutableListOf<String>()

    private fun engine(
        v5: String? = null,
        v4: String? = null,
        v3: String? = null,
        v2: String? = null,
        setDiscomFails: Boolean = false,
    ) = object : ITrueReadEngine.Default() {
        override fun processReadingV5(imagePath: String?, discom: String?): String? =
            v5.also { calls += "V5($discom)" }
        override fun setDiscom(discom: String?) {
            calls += "setDiscom($discom)"
            if (setDiscomFails) throw IllegalStateException("old engine")
        }
        override fun processReadingV4(imagePath: String?): String? = v4.also { calls += "V4" }
        override fun processReadingV3(imagePath: String?): String? = v3.also { calls += "V3" }
        override fun processReadingV2(imagePath: String?): String? = v2.also { calls += "V2" }
    }

    @Test
    fun newEngine_usesV5WithNb_only() {
        val reply = """{"result":"6350|digital|false|kwh|0.9800|api","meter_dirty":false}"""
        assertEquals(reply, EngineConnectionManager.readForThisApp(engine(v5 = reply, v4 = "x"), "p"))
        assertEquals(listOf("V5(nb)"), calls)
    }

    /** The Engine build with setDiscom (call 9) but no V5 (call 10): what is on the test phone. */
    @Test
    fun engineWithoutV5_sendsNbWithSetDiscom_thenUsesV4() {
        val reply = """{"result":"6350|digital|false|kwh|0.9800|api","meter_dirty":false}"""
        assertEquals(reply, EngineConnectionManager.readForThisApp(engine(v4 = reply), "p"))
        assertEquals(listOf("V5(nb)", "setDiscom(nb)", "V4"), calls)
    }

    @Test
    fun setDiscomFailing_stillReads() {
        val reply = """{"result":"6350|digital|false|kwh|0.9800|api","meter_dirty":false}"""
        assertEquals(reply, EngineConnectionManager.readForThisApp(engine(v4 = reply, setDiscomFails = true), "p"))
        assertEquals(listOf("V5(nb)", "setDiscom(nb)", "V4"), calls)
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
        assertEquals("ERROR|Engine returned no result", EngineConnectionManager.readForThisApp(engine(), "p"))
    }
}
