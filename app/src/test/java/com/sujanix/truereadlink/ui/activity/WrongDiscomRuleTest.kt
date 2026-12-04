package com.sujanix.truereadlink.ui.activity

import com.sujanix.truereadlink.ui.i18n.Tr
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A non-NBPDCL consumer opened in this North app gets the wrong-app popup; NBPDCL is accepted. */
class WrongDiscomRuleTest {

    @Test fun nonNorthIsBlocked() {
        assertTrue(WrongDiscomRule.isWrongDiscom("SBPDCL"))
        assertTrue(WrongDiscomRule.isWrongDiscom(" sbpdcl "))
        assertTrue(WrongDiscomRule.isWrongDiscom("OTHER"))
    }

    @Test fun northIsAllowed() {
        assertFalse(WrongDiscomRule.isWrongDiscom("NBPDCL"))
        assertFalse(WrongDiscomRule.isWrongDiscom(" nbpdcl "))
    }

    @Test fun missingValueIsAllowed() {
        assertFalse(WrongDiscomRule.isWrongDiscom(null))
        assertFalse(WrongDiscomRule.isWrongDiscom(""))
        assertFalse(WrongDiscomRule.isWrongDiscom("   "))
    }

    @Test fun expectedConstantIsNorth() {
        assertTrue(WrongDiscomRule.EXPECTED == "NBPDCL")
    }

    @Test fun popupTitleIsTranslated() {
        // The dialog renders through tr(); the title must be known to the Tr map so Hindi works.
        assertTrue(Tr.ids.containsKey(WrongDiscomRule.TITLE))
    }
}
