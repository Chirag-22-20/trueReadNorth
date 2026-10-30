package com.sujanix.truereadlink.ui.activity

import com.sujanix.truereadlink.ui.i18n.Tr
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Billing blocked at 20 or more readings waiting to sync. */
class PendingSyncRuleTest {

    @Test fun below20Allowed() {
        assertFalse(PendingSyncRule.mustSyncFirst(0))
        assertFalse(PendingSyncRule.mustSyncFirst(19))
    }

    @Test fun exactly20Blocked() = assertTrue(PendingSyncRule.mustSyncFirst(20))

    @Test fun over20Blocked() = assertTrue(PendingSyncRule.mustSyncFirst(57))

    @Test fun popupTextIsTranslated() {
        assertTrue(Tr.ids.containsKey(PendingSyncRule.TITLE))
        assertTrue(Tr.ids.containsKey(PendingSyncRule.MESSAGE))
    }
}
