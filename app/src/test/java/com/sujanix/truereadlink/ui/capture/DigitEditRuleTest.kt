package com.sujanix.truereadlink.ui.capture

import com.sujanix.truereadlink.service.DigitConfidence
import com.sujanix.truereadlink.service.EngineReply
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

/**
 * Per-digit edit on kWh, kVAh, MD and PF. The confidence-based 85 % lock was removed for this
 * North build: the whole reading can be retyped. The % per character is only logged.
 */
class DigitEditRuleTest {

    private fun digits(text: String, vararg p: Float?) = text.mapIndexed { i, c -> DigitConfidence(c, p[i]) }
    private fun editable(vararg p: Int?) = DigitEditRule.editable(p.toList(), unknownEditable = false)

    @Test
    fun percentShownPerCharacterIncludingTheDecimal() {
        val p = DigitEditRule.percents("6350.5", digits("6350.5", .99f, .985f, .71f, .999f, .93f, .849f))
        assertEquals(listOf(99, 98, 71, 99, 93, 84), p)
    }

    @Test
    fun scoresForAnotherReadingAreNotUsed() {
        assertEquals(listOf(null, null, null, null), DigitEditRule.percents("6350", digits("635", .9f, .9f, .9f)))
        assertEquals(listOf(null, null, null, null), DigitEditRule.percents("6350", digits("6351", .9f, .9f, .9f, .9f)))
        assertEquals(listOf(null, null, null, null), DigitEditRule.percents("6350", null))
        assertEquals(listOf(null, null), DigitEditRule.percentsFor("12", listOf(99, 99, 99)))
    }

    @Test
    fun everyBoxIsEditableRegardlessOfPercent() {
        // 85 % lock removed: every box is editable, whatever the confidence is.
        assertEquals(listOf(true, true, true), editable(84, 85, 100))
        assertEquals(listOf(true, true, true), editable(99, 90, 85))
        assertTrue(DigitEditRule.anyEditable(editable(99, 99, 99)))
    }

    @Test
    fun unknownIsEditableOnlyForAnApiReadingWithoutAnyPercent() {
        val none = listOf<Int?>(null, null, null)
        // API, no % at all: 0 %, every box editable (unknownEditable = true).
        assertTrue(DigitEditRule.unknownIsEditable(isApiReading = true, percents = none))
        // Local reading without %: still editable now, because the lock was removed.
        assertFalse(DigitEditRule.unknownIsEditable(isApiReading = false, percents = none))
        // API with some %: not "unknown everywhere".
        assertFalse(DigitEditRule.unknownIsEditable(isApiReading = true, percents = listOf(99, null, 70)))
        // editable() ignores unknownEditable now: all true either way.
        assertEquals(listOf(true, true, true), DigitEditRule.editable(none, unknownEditable = true))
        assertEquals(listOf(true, true, true), DigitEditRule.editable(none, unknownEditable = false))
    }

    @Test
    fun mdDecimalPointAddedByTheEngineIsEditableToo() {
        // MD read "056", sent as "0.56": every box is editable; the typed-in point rule still applies.
        val p = DigitEditRule.percents("0.56", digits("0.56", .90f, null, .80f, .70f))
        assertEquals(listOf(90, null, 80, 70), p)
        val e = DigitEditRule.editable(p, DigitEditRule.unknownIsEditable(false, p))
        assertEquals(listOf(true, true, true, true), e)
        // Trace still shows % per box; every box has "*" since all are editable.
        assertEquals("0:90* .:?* 5:80* 6:70*", DigitEditRule.trace("0.56", p, e))
    }

    @Test
    fun theWholeReadingCanBeRetyped_longerOrShorter() {
        assertEquals("5238", DigitEditRule.typed("5238", 10)) // OCR read "52"
        assertEquals("", DigitEditRule.typed("", 10))
        assertEquals("1234567890.25", DigitEditRule.typed("1234567890.25", 10))
        assertNull(DigitEditRule.typed("12345678901", 10)) // the intake API rejects it
        assertNull(DigitEditRule.typed("0.1234", 7))
        assertNull(DigitEditRule.typed("63.0.5", 10))
        assertNull(DigitEditRule.typed("63 5", 10))
        assertNull(DigitEditRule.typed("63x5", 10))
        assertEquals(listOf(10, 10, 7, 7), listOf(ReadingParameters.KWH, ReadingParameters.KVAH, ReadingParameters.MD, ReadingParameters.PF).map { it.maxWholeDigits })
    }

    @Test
    fun fieldShowsTheDetectedParameter() {
        assertEquals("kWh", DigitEditRule.parameterLabel("kwh"))
        assertEquals("kVAh", DigitEditRule.parameterLabel("KVAH"))
        assertEquals("MD", DigitEditRule.parameterLabel("md"))
        assertEquals("PF", DigitEditRule.parameterLabel("pf"))
    }

    @Test
    fun savedValueKeepsTheDecimal() {
        assertEquals("6350.5", DigitEditRule.savedValue("6350.5"))
        assertEquals("63505", DigitEditRule.savedValue("6350 5"))
        assertEquals("630.5", DigitEditRule.savedValue("63 0.5"))
        assertEquals("0.25", DigitEditRule.savedValue(" .25"))
        assertEquals("25", DigitEditRule.savedValue("25. "))
    }

    @Test
    fun readerCanAddADecimalPoint() {
        // OCR "00025", meter shows 0.25.
        assertEquals("0.25", DigitEditRule.savedValue(DigitEditRule.typed("0.25", 10)!!))
    }

    @Test
    fun pfEditMayNotGoAboveOne() {
        val one = BigDecimal.ONE
        assertFalse(DigitEditRule.exceedsMax("0.98", one))
        assertFalse(DigitEditRule.exceedsMax("1.00", one))
        assertFalse(DigitEditRule.exceedsMax(" .95", one)) // saved as 0.95
        assertTrue(DigitEditRule.exceedsMax("1.05", one))
        assertTrue(DigitEditRule.exceedsMax("0 95", one))   // dot removed: 095 = 95
        assertFalse(DigitEditRule.exceedsMax("9.5", null))  // MD: no limit
        assertEquals(one, ReadingParameters.PF.maxEditedValue)
        assertNull(ReadingParameters.MD.maxEditedValue)
        assertNull(ReadingParameters.KWH.maxEditedValue)
    }

    @Test
    fun boxesWithPercentOnAllFourScreensAndEditRulesUnchanged() {
        assertTrue(ReadingParameters.KWH.perDigitEdit)
        assertTrue(ReadingParameters.KVAH.perDigitEdit)
        assertTrue(ReadingParameters.MD.perDigitEdit)
        assertTrue(ReadingParameters.PF.perDigitEdit)
        assertEquals(EditRule.PREVIOUS_FAILED_AFTER_TWO_CAPTURES, ReadingParameters.KWH.editRule)
        assertEquals(EditRule.PREVIOUS_FAILED_AFTER_TWO_CAPTURES, ReadingParameters.KVAH.editRule)
        assertEquals(EditRule.AFTER_ONE_CAPTURE, ReadingParameters.MD.editRule)
        assertEquals(EditRule.AFTER_ONE_CAPTURE, ReadingParameters.PF.editRule)
    }

    @Test
    fun engineReplyDigitsAreReadAndOldRepliesStillWork() {
        val reply = EngineReply.from(
            """{"result":"6350.5|digital|false|kwh|0.9100|local","meter_dirty":false,""" +
                """"digits":[{"char":"6","confidence":0.99},{"char":"3","confidence":0.98},{"char":"5","confidence":0.71},""" +
                """{"char":"0","confidence":0.99},{"char":".","confidence":0.93},{"char":"5","confidence":0.88}]}"""
        )
        assertEquals("6350.5|digital|false|kwh|0.9100|local", reply.result)
        assertEquals(listOf(99, 98, 71, 99, 93, 88), DigitEditRule.percents("6350.5", reply.digits))
        // MD with the added point: null confidence is read as "no %".
        val md = EngineReply.from(
            """{"result":"0.56|digital|false|md|0.8000|local","meter_dirty":false,"digits":[""" +
                """{"char":"0","confidence":0.9},{"char":".","confidence":null},{"char":"5","confidence":0.8},{"char":"6","confidence":0.7}]}"""
        )
        assertEquals(listOf(90, null, 80, 70), DigitEditRule.percents("0.56", md.digits))
        val old = EngineReply.from("""{"result":"6350|digital|false|kwh|0.9900|local","meter_dirty":true}""")
        assertEquals(true, old.meterDirty)
        assertNull(old.digits)
        assertNull(EngineReply.from("6350|digital|false|kwh|0.9900|local").digits)
        val broken = EngineReply.from("""{"result":"6350|digital|false|kwh|0.9900|local","meter_dirty":false,"digits":[{"char":"63"}]}""")
        assertEquals("6350|digital|false|kwh|0.9900|local", broken.result)
        assertNull(broken.digits)
    }
}
