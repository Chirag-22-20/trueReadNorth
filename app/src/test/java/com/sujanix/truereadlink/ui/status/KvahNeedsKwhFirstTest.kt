package com.sujanix.truereadlink.ui.status

import com.sujanix.truereadlink.ui.i18n.Tr
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** kVAh can be opened only after kWh is captured; the toast text has an English and Hindi string. */
class KvahNeedsKwhFirstTest {

    @Test fun kvahBlockedUntilKwhCaptured() = assertFalse(StatusRules.canOpenKvah(hasKwh = false))

    @Test fun kvahOpensOnceKwhCaptured() = assertTrue(StatusRules.canOpenKvah(hasKwh = true))

    @Test fun toastTextIsTranslated() = assertTrue(Tr.ids.containsKey(StatusRules.KWH_FIRST_MESSAGE))
}
