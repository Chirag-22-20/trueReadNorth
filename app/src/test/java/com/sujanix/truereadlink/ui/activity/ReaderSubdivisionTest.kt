package com.sujanix.truereadlink.ui.activity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Reader -> subdivision from Remote Config mr_id (used for the forced-update check). */
@RunWith(RobolectricTestRunner::class) // real org.json
@Config(sdk = [34], application = android.app.Application::class)
class ReaderSubdivisionTest {

    private val json = """{"data":[
        {"mr_id":456,"ofc_subdivision":"KOILWAR"},
        {"mr_id":"MRCTEST","ofc_subdivision":"TEST"},
        {"mr_id":123,"ofc_subdivision":"DAUD"},
        {"mr_id":123,"ofc_subdivision":"SECOND"},
        {"mr_id":"789","ofc_subdivision":"ARWAL"}
    ]}"""

    @Test fun findsReader() = assertEquals("DAUD", ReaderSubdivision.find(json, "123"))

    @Test fun firstMatchWins() = assertEquals("DAUD", ReaderSubdivision.find(json, "123"))

    @Test fun nonNumericEntryDoesNotStopLaterReaders() = assertEquals("ARWAL", ReaderSubdivision.find(json, "789"))

    @Test fun unknownReader() = assertNull(ReaderSubdivision.find(json, "999"))

    @Test fun blankReader() {
        assertNull(ReaderSubdivision.find(json, ""))
        assertNull(ReaderSubdivision.find(json, null))
    }

    @Test(expected = Exception::class) fun unreadableJsonThrows() { ReaderSubdivision.find("", "123") }
}
