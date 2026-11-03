package com.sujanix.trueread.engine

import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The meter dirty model: the old app's input formula and decision, and the V4 reply. */
class MeterDirtyTest {

    @Test
    fun inputIsTheOldFormulaInRgbOrder() {
        // Two pixels, RGBA: (0, 255, 128, alpha) and (10, 20, 30, alpha). Alpha is skipped.
        val rgba = byteArrayOf(0, 255.toByte(), 128.toByte(), 255.toByte(), 10, 20, 30, 0)
        val out = FloatArray(6)
        MeterDirtyClassifier.toInput(rgba, out)
        val f = 1f / 255 / 2
        val expected = floatArrayOf(0 * f - 1, 255 * f - 1, 128 * f - 1, 10 * f - 1, 20 * f - 1, 30 * f - 1)
        for (i in expected.indices) assertEquals(expected[i], out[i], 0f)
        assertEquals(-1f, out[0], 0f)
        assertEquals(-0.5f, out[1], 1e-6f) // the old formula only reaches -0.5 at 255
    }

    @Test
    fun okClassIsClean_blurredClassIsDirty() {
        assertFalse(MeterDirtyClassifier.decide(floatArrayOf(0.9f, 0.1f)).dirty)
        assertTrue(MeterDirtyClassifier.decide(floatArrayOf(0.2f, 0.8f)).dirty)
    }

    @Test
    fun tieAndNoPositiveScoreStayClean_likeTheOldLoop() {
        assertFalse(MeterDirtyClassifier.decide(floatArrayOf(0.5f, 0.5f)).dirty)
        assertFalse(MeterDirtyClassifier.decide(floatArrayOf(0f, 0f)).dirty)
        assertFalse(MeterDirtyClassifier.decide(floatArrayOf(-1f, -0.5f)).dirty)
        assertFalse(MeterDirtyClassifier.decide(floatArrayOf(Float.NaN, Float.NaN)).dirty)
    }

    @Test
    fun scoresAreReported() {
        val r = MeterDirtyClassifier.decide(floatArrayOf(0.25f, 0.75f))
        assertEquals(0.25f, r.cleanScore, 0f)
        assertEquals(0.75f, r.dirtyScore, 0f)
    }

    @Test
    fun v4ReplyCarriesTheV3ResultUnchangedAndTheVerdict() {
        val v3 = "6350|digital|false|kwh|0.9800|api"
        val json = ReadingV4.json(v3, DirtyCheck.of(MeterDirtyClassifier.Result(true, 0.1f, 0.9f), 42))
        val o = JsonParser.parseString(json).asJsonObject
        assertEquals(v3, o["result"].asString)
        val d = o["dirty"].asJsonObject
        assertEquals("dirty", d["verdict"].asString)
        assertEquals(0.9f, d["dirty_score"].asFloat, 1e-6f)
        assertEquals(0.1f, d["clean_score"].asFloat, 1e-6f)
        assertEquals(42L, d["ms"].asLong)
        assertEquals("", d["reason"].asString)
    }

    @Test
    fun v4ReplyForNoReadingAndUnknownVerdict() {
        val json = ReadingV4.json("ERROR|API_NO_READING", DirtyCheck.unknown("model_not_installed"))
        val o = JsonParser.parseString(json).asJsonObject
        assertEquals("ERROR|API_NO_READING", o["result"].asString)
        val d = o["dirty"].asJsonObject
        assertEquals("unknown", d["verdict"].asString)
        assertEquals("model_not_installed", d["reason"].asString)
        assertFalse(d.has("dirty_score"))
    }

    @Test
    fun resultWithPipesAndQuotesSurvivesJson() {
        val odd = "ERROR|bad \"quote\" | pipe"
        val o = JsonParser.parseString(ReadingV4.json(odd, DirtyCheck.unknown("x"))).asJsonObject
        assertEquals(odd, o["result"].asString)
    }
}
