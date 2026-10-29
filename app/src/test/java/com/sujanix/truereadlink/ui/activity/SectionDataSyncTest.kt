package com.sujanix.truereadlink.ui.activity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Remote Config `sectionData` (same format as assets/section.json) is read into the section list. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class SectionDataSyncTest {

    /** As in Firebase (26 Oct): codes as text. */
    private val remote = """[
      {"id": 606, "discom": "SBPDCL", "zone": "SOUTH BIHAR IPDS", "circlename": "PATNA", "divisionname": "BIHTA",
       "divisioncode": "212", "subdivision": "BIHTA", "subdivisioncode": "2121", "sectionname": "BIHTA(1)",
       "sectioncode": "21211", "agency": "BCITS", "agencycode": "001"},
      {"id": 421, "discom": "SBPDCL", "zone": "SOUTH BIHAR RURAL", "circlename": "ARRAH", "divisionname": "ARRAH",
       "divisioncode": "217", "subdivision": "KOILWAR", "subdivisioncode": "2176", "sectionname": "BARHARA",
       "sectioncode": "21761", "agency": "Mega Calibre", "agencycode": "002"}
    ]"""

    @Test
    fun firebaseValueIsRead() {
        val list = SectionDataSync.parse(remote)
        assertEquals(2, list.size)
        val s = list.first { it.sectionCode == "21761" }
        assertEquals("SBPDCL", s.discom)
        assertEquals("SOUTH BIHAR RURAL", s.zone)
        assertEquals("ARRAH", s.circleName)
        assertEquals("ARRAH", s.divisionName)
        assertEquals("217", s.divisionCode)
        assertEquals("KOILWAR", s.subDivOrTown)
        assertEquals("2176", s.subDivCode)
        assertEquals("BARHARA", s.sectionName)
        assertEquals("Mega Calibre", s.agencyName)
        assertEquals("002", s.agencyCode)
        assertEquals(421, s.id)
    }

    @Test
    fun theBuiltInFileFormatWithNumbersIsReadToo() {
        val builtIn = File("src/main/assets/section.json").readText()
        val list = SectionDataSync.parse(builtIn)
        assertTrue(list.isNotEmpty())
        assertTrue(list.all { it.sectionCode.isNotBlank() })
    }

    @Test
    fun missingOrBrokenValueGivesNothingSoTheSavedListIsKept() {
        assertTrue(SectionDataSync.parse("").isEmpty())      // parameter not set in Firebase
        assertTrue(SectionDataSync.parse(null).isEmpty())
        assertTrue(SectionDataSync.parse("[]").isEmpty())
        assertTrue(SectionDataSync.parse("{\"data\":1}").isEmpty())
        assertTrue(SectionDataSync.parse("not json").isEmpty())
    }
}
