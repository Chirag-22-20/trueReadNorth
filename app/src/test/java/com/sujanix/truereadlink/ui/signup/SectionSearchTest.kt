package com.sujanix.truereadlink.ui.signup

import com.sujanix.truereadlink.data.local.entity.SectionData
import org.junit.Assert.assertEquals
import org.junit.Test

class SectionSearchTest {

    private fun section(name: String, code: String) = SectionData(
        discom = "SBPDCL", zone = "Z", circleName = "C", divisionName = "D", divisionCode = "1",
        subDivOrTown = "S", subDivCode = "2", sectionName = name, sectionCode = code,
        agencyName = "A", agencyCode = "$name $code"
    )

    private val all = listOf(section("BANKIPUR", "1201"), section("KANKARBAGH", "1305"), section("DANAPUR", "2210"))

    @Test fun `label is name then code, same as the old drop-down`() =
        assertEquals("BANKIPUR 1201", SectionSearch.label(all[0]))

    @Test fun `blank query shows every section`() =
        assertEquals(all, SectionSearch.filter(all, "  "))

    @Test fun `query matches name in any case`() =
        assertEquals(listOf(all[1]), SectionSearch.filter(all, "kankar"))

    @Test fun `query matches section code`() =
        assertEquals(listOf(all[2]), SectionSearch.filter(all, "2210"))

    @Test fun `query in the middle of a name matches`() =
        assertEquals(listOf(all[0], all[1]), SectionSearch.filter(all, "ANK"))

    @Test fun `no match gives empty list`() =
        assertEquals(emptyList<SectionData>(), SectionSearch.filter(all, "PATNA"))
}
