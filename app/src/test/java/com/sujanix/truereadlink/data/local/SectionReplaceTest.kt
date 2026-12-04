package com.sujanix.truereadlink.data.local

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.sujanix.truereadlink.data.local.entity.SectionData
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The Firebase section list replaces the saved one in a single transaction. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SectionReplaceTest {

    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), MeterDatabase::class.java)
        .allowMainThreadQueries().build()
    private val dao = db.meterDao()

    @After fun close() = db.close()

    private fun section(id: Int, code: String) = SectionData(
        id = id, discom = "NBPDCL", zone = "Z", circleName = "C", divisionName = "D", divisionCode = "217",
        subDivOrTown = "S", subDivCode = "2176", sectionName = "N", sectionCode = code, agencyName = "A", agencyCode = "002",
    )

    @Test
    fun newListReplacesTheOldOneCompletely() = runBlocking {
        dao.insertSectionData(listOf(section(1, "11611"), section(2, "21761")))
        dao.replaceSectionData(listOf(section(421, "21761"), section(606, "21211"), section(607, "21762")))
        val saved = dao.getSectionData().map { it.sectionCode }.sorted()
        assertEquals(listOf("21211", "21761", "21762"), saved)
    }
}
