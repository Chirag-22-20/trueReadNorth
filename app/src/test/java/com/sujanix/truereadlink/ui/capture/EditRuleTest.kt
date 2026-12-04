package com.sujanix.truereadlink.ui.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Edit button (asked 2 Dec 2026): previous status decides for kWh / kVAh only. */
class EditRuleTest {

    private val kwh = ReadingParameters.KWH.editRule
    private val kvah = ReadingParameters.KVAH.editRule

    @Test
    fun previousPassed_kwhAndKvahStayLocked() {
        for (rule in listOf(kwh, kvah)) for (attempts in 0..5) {
            assertFalse("$rule attempts=$attempts", rule.allows(attempts, "Passed"))
        }
    }

    @Test
    fun previousFailed_unlocksFromTheSecondCapture() {
        for (rule in listOf(kwh, kvah)) {
            assertFalse(rule.allows(0, "Failed"))
            assertFalse(rule.allows(1, "Failed"))
            assertTrue(rule.allows(2, "Failed"))
            assertTrue(rule.allows(3, "Failed"))
        }
    }

    /** Status not known yet, no / late / null API answer: Passed, so locked. */
    @Test
    fun unknownStatusCountsAsPassed() {
        for (status in listOf("", "  ", "null", "unknown")) {
            assertFalse("'$status'", kwh.allows(3, status))
            assertFalse("'$status'", kvah.allows(3, status))
        }
    }

    @Test
    fun mdAndPfDoNotLookAtThePreviousStatus() {
        for (p in listOf(ReadingParameters.MD, ReadingParameters.PF)) {
            assertEquals(EditRule.AFTER_ONE_CAPTURE, p.editRule)
            assertFalse(p.editRule.allows(0, "Failed"))
            assertTrue(p.editRule.allows(1, "Passed"))
            assertTrue(p.editRule.allows(1, "Failed"))
            assertTrue(p.editRule.allows(1, ""))
        }
    }
}
