package com.sujanix.truereadlink.ui.i18n

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** English stays exactly as the code wrote it; every text has Hindi with the same placeholders. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class TrTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val placeholder = Regex("""%\d\$[sd]""")

    @Test
    fun englishTextIsExactlyAsInTheCode() {
        Tr.ids.forEach { (english, id) -> assertEquals(english, context.resources.getString(id)) }
    }

    @Test
    fun everyTextHasHindiWithTheSamePlaceholders() {
        RuntimeEnvironment.setQualifiers("hi")
        Tr.ids.forEach { (english, id) ->
            val hindi = context.resources.getString(id)
            assertTrue("no Hindi for: $english", hindi.isNotBlank())
            assertEquals("placeholders differ for: $english",
                placeholder.findAll(english).map { it.value }.toSet(),
                placeholder.findAll(hindi).map { it.value }.toSet())
        }
    }

    @Test
    fun hindiIsShownWhenChosen() {
        RuntimeEnvironment.setQualifiers("hi")
        assertEquals("लॉगिन", context.tr("Login"))
        assertEquals("5 रीडिंग सिंक होना बाकी", context.tr("%1\$d readings waiting to sync", 5))
        assertEquals("दरवाज़ा बंद", context.tr("Door Locked")) // a saved value is only translated where shown
    }

    @Test
    fun englishByDefaultAndUnknownTextUnchanged() {
        assertEquals("Login", context.tr("Login"))
        assertEquals("5 readings waiting to sync", context.tr("%1\$d readings waiting to sync", 5))
        assertEquals("Ravi Kumar", context.tr("Ravi Kumar"))
        assertEquals("Engine is healthy", context.tr("Engine is healthy"))
    }
}
