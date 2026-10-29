package com.sujanix.truereadlink.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineReadingResponseTest {
    @Test
    fun parsesCurrentFiveFieldContractAndAllowsZeroReading() {
        val result = EngineReadingResponse.parse("0.0|analog|false|kvah|0.91")

        assertNotNull(result)
        assertEquals("0.0", result?.reading)
        assertEquals("analog", result?.meterType)
        assertFalse(result?.spoof ?: true)
        assertTrue(result?.isUsable() == true)
    }

    @Test
    fun rejectsErrorPlaceholdersAndMalformedFieldsForFallback() {
        assertNull(EngineReadingResponse.parse("NA|unknown|false|kwh|0.0000"))
        assertNull(EngineReadingResponse.parse("ERROR|Engine is initializing"))
        assertNull(EngineReadingResponse.parse("123|digital|false|kwh|not-a-number"))
        assertNull(EngineReadingResponse.parse("abc|digital|false|kwh|0.9"))
    }

    @Test
    fun fiveFieldsFromAnOlderEngineHaveNoSource() {
        val r = EngineReadingResponse.parse("6350|digital|false|kwh|0.98")!!
        assertEquals("", r.source)
        assertFalse(r.isApiReading)
    }

    @Test
    fun sixthFieldFromEngine4SaysLocalOrApi() {
        val local = EngineReadingResponse.parse("6350|digital|false|kwh|0.9800|local")!!
        assertEquals("local", local.source)
        assertFalse(local.isApiReading)
        val api = EngineReadingResponse.parse("6350|digital|false|kwh|0.0000|api")!!
        assertEquals("api", api.source)
        assertTrue(api.isApiReading)
        assertEquals("6350", api.reading)
        assertEquals("kwh", api.parameter)
    }

    @Test
    fun unknownSourceIsIgnoredAndTooManyFieldsRejected() {
        assertEquals("", EngineReadingResponse.parse("6350|digital|false|kwh|0.98|cloud")!!.source)
        assertNull(EngineReadingResponse.parse("6350|digital|false|kwh|0.98|api|x"))
    }

    @Test
    fun acceptsValidReadingRegardlessOfParameterClassification() {
        val result = EngineReadingResponse.parse("12|digital|true|kwh|0.9")

        assertNotNull(result)
        assertTrue(result!!.isUsable())
    }
}
