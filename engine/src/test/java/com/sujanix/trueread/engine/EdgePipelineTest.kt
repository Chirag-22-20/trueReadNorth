package com.sujanix.trueread.engine

import com.sujanix.trueread.engine.data.model.InstalledModelStore
import com.sujanix.trueread.engine.data.model.StaticModelManifestProvider
import com.sujanix.trueread.engine.edge.Contracts
import com.sujanix.trueread.engine.edge.Ctc
import com.sujanix.trueread.engine.edge.MeterReading
import com.sujanix.trueread.engine.edge.Thresholds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The ML team's edge pipeline behind OnnxMeterPipeline: same Engine reply, same model files. */
class EdgePipelineTest {

    private fun edge(reading: String, type: String = "digital", parameter: String = "kwh", conf: Float = 0.97f, spoof: Boolean = false) =
        MeterReading(reading, conf, type, parameter, spoof, if (spoof) 0.995f else 0.01f)

    @Test
    fun replyToTheAppKeepsTheSameFormat() {
        assertEquals("6350|digital|false|kwh|0.9700",
            OnnxMeterPipeline.toPipelineReading(edge("6350"), isClean = true).toV2Contract())
        assertEquals("09759|analog|true|kwh|0.6100",
            OnnxMeterPipeline.toPipelineReading(edge("09759", "analog", conf = 0.61f, spoof = true), true).toV2Contract())
    }

    @Test
    fun noReadingIsReportedAsBefore() {
        val noDials = OnnxMeterPipeline.toPipelineReading(MeterReading.noDials(false, 0.01f), true)
        assertEquals("NA|unknown|false|kwh|0.0000", noDials.toV2Contract())
        assertFalse(noDials.hasMeter)
        val unreadable = OnnxMeterPipeline.toPipelineReading(MeterReading.unreadable(true, 0.999f), false)
        assertEquals("NA|unknown|true|kwh|0.0000", unreadable.toV2Contract())
        assertTrue(unreadable.hasMeter)
    }

    @Test
    fun readingsKeepTheirOriginalDigitsAndDecimalForEveryParameter() {
        for (parameter in listOf("kwh", "kvah", "md", "pf")) {
            for (text in listOf("1.23", "12.345", "16032.6", "056", "0.95", "00012.30")) {
                assertEquals(text, OnnxMeterPipeline.toPipelineReading(edge(text, parameter = parameter), true).reading)
            }
        }
        for (invalid in listOf(".", "12..3", "NA", "No dials found")) {
            assertEquals("NA", OnnxMeterPipeline.toPipelineReading(edge(invalid), true).reading)
        }
    }

    @Test
    fun confidenceStaysBetweenZeroAndOne() {
        assertEquals(1f, OnnxMeterPipeline.toPipelineReading(edge("6350", conf = 1.3f), true).ocrConfidence, 0f)
    }

    @Test
    fun theirModelFilesAreTheOnesTheEngineDownloads() {
        val downloaded = StaticModelManifestProvider().modelItems.map { it.fileName }.toSet()
        for (model in Contracts.ALL_MODELS) {
            assertTrue("$model.int8.onnx is downloaded", "$model.int8.onnx" in downloaded)
        }
        assertEquals(11, Contracts.ALL_MODELS.size)
    }

    @Test
    fun classOrderAndThresholdsMatchThePreviousPipeline() {
        assertEquals(listOf("kvah", "kwh", "md", "pf"), Contracts.PARAMETER_CLASSES)
        assertEquals(listOf("analog", "digital"), Contracts.METER_CLASSES)
        val t = Thresholds()
        assertEquals(0.01f, t.meterPresence, 0f)
        assertEquals(0.25f, t.detector, 0f)
        assertEquals(0.99f, t.spoofThreshold, 0f)
        assertEquals(0.30f, t.digitalMinConf, 0f)
        assertEquals(4, t.digitalMinLen)
        assertEquals(0.05f, t.confidenceMargin, 0f)
        assertEquals(0.7f, t.deskewMinCharConf, 0f)
        assertEquals(1.5f, t.skewRetryAngleDeg, 0f)
        assertEquals(64, t.maxDials)
        assertFalse(t.spoofGate)
    }

    @Test
    fun onlyIdenticalModelFilesShareOneSession() {
        val bySha = StaticModelManifestProvider().modelItems.associate {
            it.modelId to InstalledModelStore.Installed(1, it.sha256.lowercase(), it.size)
        }
        fun sessions(shared: Map<String, String>) =
            Contracts.ALL_MODELS.groupBy { shared[it] ?: it }.values.map { it.toSet() }.toSet()
        val analog = setOf("analog-ocr-long", "analog-ocr-medium", "analog-ocr-short")
        // Today the three analog-ocr models are one file; every other model has its own.
        val today = sessions(OnnxMeterPipeline.sharedFiles { bySha[it] })
        assertEquals(9, today.size)
        assertTrue(analog in today)
        // After an update gives one of them its own file, it loads its own file again.
        val updated = bySha + ("analog-ocr-short" to InstalledModelStore.Installed(2, "abc123", 14_019_813L))
        val afterUpdate = sessions(OnnxMeterPipeline.sharedFiles { updated[it] })
        assertEquals(10, afterUpdate.size)
        assertTrue(setOf("analog-ocr-long", "analog-ocr-medium") in afterUpdate)
        assertTrue(setOf("analog-ocr-short") in afterUpdate)
        // No install record: nothing is shared.
        assertTrue(OnnxMeterPipeline.sharedFiles { null }.isEmpty())
    }

    @Test
    fun perDigitConfidenceLinesUpWithTheReadingAndDoesNotChangeTheReply() {
        fun row(best: Int, logP: Float = 0f) = FloatArray(12) { if (it == best) logP else -10f }
        // "6350" with a weak 5: classes are digit+1, so '6'=7, '3'=4, '5'=6, '0'=1
        val weak5 = kotlin.math.ln(0.71f)
        val decoded = Ctc.decode(arrayOf(row(7), row(0), row(4), row(6, weak5), row(6, weak5), row(1)))
        assertEquals("6350", decoded.text)
        assertEquals(4, decoded.charConfs.size)
        assertEquals(0.71f, decoded.charConfs[2], 1e-4f)
        assertEquals(decoded.charConfs.minOrNull()!!, decoded.minConf, 1e-6f)
        assertEquals(decoded.charConfs.average().toFloat(), decoded.meanConf, 1e-5f)

        val reading = MeterReading(decoded.text, decoded.meanConf, "digital", "kwh", false, 0.01f,
            MeterReading.charScores(decoded.text, decoded.charConfs))
        assertEquals("5", reading.weakest!!.char)
        assertEquals(2, reading.weakest!!.index)
        assertEquals(listOf("5"), reading.suspect().map { it.char })
        assertEquals("6:1.00 3:1.00 5:0.71 0:1.00 weakest=5@2", OnnxMeterPipeline.digitsLog(reading))
        // The reply to the app is the same with or without per-digit scores.
        assertEquals(
            OnnxMeterPipeline.toPipelineReading(reading.copy(characters = emptyList()), true).toV2Contract(),
            OnnxMeterPipeline.toPipelineReading(reading, true).toV2Contract()
        )
        // No reading: no per-digit scores.
        assertEquals("-", OnnxMeterPipeline.digitsLog(MeterReading.noDials(false, 0.01f)))
        assertTrue(MeterReading.charScores("635", listOf(0.9f)).isEmpty()) // never misaligned
    }

    @Test
    fun digitScoresFollowTheUnmodifiedReading() {
        val text = "12.345"
        val scores = listOf(.99f, .98f, .95f, .71f, .99f, .93f)
        val raw = text.mapIndexed { i, c -> c.toString() to scores[i] }
        val pipeline = OnnxMeterPipeline.toPipelineReading(
            MeterReading(text, .9f, "digital", "kwh", false, .01f,
                MeterReading.charScores(text, scores)), true)
        assertEquals(text, pipeline.reading)
        assertEquals(text, pipeline.digits.map { it.char }.joinToString(""))
        assertEquals(scores, pipeline.digits.map { it.confidence })
        assertTrue(OnnxMeterPipeline.alignDigits(raw, "12345").isEmpty())
        assertTrue(OnnxMeterPipeline.alignDigits(raw, "12.346").isEmpty())
    }

    @Test
    fun replyCarriesDigitsOnlyWhenKnown() {
        val dirty = DirtyCheck.unknown("test")
        assertEquals("""{"result":"6350|digital|false|kwh|0.9900|local","meter_dirty":false}""",
            ReadingV4.json("6350|digital|false|kwh|0.9900|local", dirty))
        assertEquals(
            """{"result":"6350|digital|false|kwh|0.9900|local","meter_dirty":false,"digits":[""" +
                """{"char":"6","confidence":0.99},{"char":"3","confidence":0.7123}]}""",
            ReadingV4.json("6350|digital|false|kwh|0.9900|local", dirty,
                listOf(DigitScore('6', 0.99f), DigitScore('3', 0.712345f)))
        )
        assertEquals(
            """{"result":"0.56|digital|false|md|0.8000|local","meter_dirty":false,"digits":[""" +
                """{"char":"0","confidence":0.9},{"char":".","confidence":null},{"char":"5","confidence":0.8}]}""",
            ReadingV4.json("0.56|digital|false|md|0.8000|local", dirty,
                listOf(DigitScore('0', 0.9f), DigitScore('.', null), DigitScore('5', 0.8f)))
        )
    }

    @Test
    fun ctcDecodeSkipsBlanksAndRepeats() {
        // classes: 0 = blank, 1..10 = '0'..'9', 11 = '.'; log-probabilities
        fun row(best: Int) = FloatArray(12) { if (it == best) 0f else -10f }
        val decoded = Ctc.decode(arrayOf(row(7), row(7), row(0), row(7), row(4), row(11), row(6)))
        assertEquals("663.5", decoded.text)
        assertEquals(1f, decoded.meanConf, 1e-6f)
        assertEquals("", Ctc.decode(arrayOf(row(0), row(0))).text)
    }
}
