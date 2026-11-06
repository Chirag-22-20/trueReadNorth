package com.sujanix.truereadlink.ui.status

import android.net.Uri
import com.sujanix.truereadlink.data.local.entity.Meter
import com.sujanix.truereadlink.data.model.StatusAbnormality
import com.sujanix.truereadlink.data.model.StatusUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Locks the Status screen's rules: required readings, NEXT, SAVE FOR LATER and the reason list. */
@RunWith(RobolectricTestRunner::class) // only for android.net.Uri in the UI state
@Config(sdk = [34], application = android.app.Application::class)
class StatusRulesTest {

    private fun m(type: String, status: String = "") = Meter(isKwhOrMD = type, meterStatus = status, consumerNo = "c1")

    @Test
    fun maximumDemandUnitFollowsTheRequiredReadings() {
        assertEquals("kW", StatusRules.mdUnit(listOf("KWH", "KW", "PF")))
        assertEquals("kVA", StatusRules.mdUnit(listOf("KWH", "KVA", "PF", "KVAH")))
        assertEquals("kW", StatusRules.mdUnit(listOf("KW", "KVA"))) // both: KW checked first
        assertEquals("MD", StatusRules.mdUnit(listOf("KWH")))       // MD shown for the tariff only
        assertEquals("MD", StatusRules.mdUnit(emptyList()))
        assertEquals("kVA", StatusRules.required("DS-I (D)", listOf("KWH", "KVA")).mdUnit)
        assertEquals("MD", StatusRules.required("DS-I (D)", listOf("KWH")).mdUnit)
    }

    @Test
    fun tariffCategoriesThatAlwaysNeedPfOrMd() {
        listOf("NDS-II (D) (Upto 70 KW)", "IAS-I", "NDS-I (D)", "SS-I (D)").forEach { assertTrue(it, StatusRules.isReadingPf(it)) }
        listOf("DS-I (D)", "LTIS-I (D)", "LTIS-II (D)", "DS-II (D)", "DS-III (D)", "IAS-II (D)", "PWW (D)")
            .forEach { assertTrue(it, StatusRules.isReadingMd(it)) }
        assertFalse(StatusRules.isReadingPf("KJ"))
        assertFalse(StatusRules.isReadingMd("KJ"))
        assertFalse(StatusRules.isReadingMd("ds-i (d)")) // exact match, as before
    }

    @Test
    fun requiredReadingsComeFromTheRequestAndTheCategory() {
        assertEquals(StatusRules.Required(false, false, false, false, false), StatusRules.required("KJ", listOf("KWH")))
        assertTrue(StatusRules.required("KJ", listOf("KW")).showMd)
        assertTrue(StatusRules.required("KJ", listOf("KVA")).showMd)
        assertTrue(StatusRules.required("DS-II (D)", emptyList()).showMd)
        assertTrue(StatusRules.required("KJ", listOf("PF")).showPf)
        assertTrue(StatusRules.required("IAS-I", emptyList()).showPf)
        assertEquals(StatusRules.Required(false, false, true, true, true), StatusRules.required("KJ", listOf("EKWH", "EKVAH", "KVAH")))
    }

    @Test
    fun nextNeedsKwhAndEveryRequiredReading() {
        val req = StatusRules.required("KJ", listOf("KVA", "KVAH"))
        assertFalse(StatusRules.progress(emptyList(), req, false).all)
        assertFalse(StatusRules.progress(listOf(m("KWH")), req, false).all)
        assertFalse(StatusRules.progress(listOf(m("KWH"), m("MD")), req, false).all)
        val done = StatusRules.progress(listOf(m("KWH"), m("MD"), m("KVAH")), req, false)
        assertTrue(done.all)
        assertTrue(done.pf && done.ekwh && done.ekvah) // not required -> done
        // kWh alone is enough when nothing else is asked for.
        assertTrue(StatusRules.progress(listOf(m("KWH")), StatusRules.required("KJ", emptyList()), false).all)
    }

    @Test
    fun dataPresentIgnoresPfForCategoriesThatAlwaysReadPf() {
        val req = StatusRules.required("KJ", emptyList())
        assertTrue(StatusRules.progress(listOf(m("PF")), req, isReadingPf = false).dataPresent)
        assertFalse(StatusRules.progress(listOf(m("PF")), req, isReadingPf = true).dataPresent)
        assertTrue(StatusRules.progress(listOf(m("MD")), req, isReadingPf = true).dataPresent)
        assertFalse(StatusRules.progress(listOf(m("KVAH")), req, isReadingPf = false).dataPresent)
    }

    @Test
    fun savedSpecialStatusIsTheLastDoorLockedOrDefectiveRow() {
        assertNull(StatusRules.savedSpecialStatus(listOf(m("KWH"), m("E", "Ok"))))
        val rows = listOf(m("E", "Door Locked"), m("KWH"), m("E", "Meter Defective"))
        assertEquals("Meter Defective", StatusRules.savedSpecialStatus(rows)?.meterStatus)
    }

    @Test
    fun nextIsEnabledOnlyWithLocation() {
        val uri = Uri.parse("file:///x.jpg")
        assertFalse(StatusRules.nextEnabled(StatusUiState(isClick = true, isLocationFetched = false)))
        assertTrue(StatusRules.nextEnabled(StatusUiState(isClick = true, isLocationFetched = true)))
        assertFalse(StatusRules.nextEnabled(StatusUiState(isClick = false, isLocationFetched = true)))
        val special = StatusUiState(isSpecialStatus = true, isLocationFetched = true)
        assertFalse(StatusRules.nextEnabled(special))
        assertFalse(StatusRules.nextEnabled(special.copy(imageUri = uri)))
        assertTrue(StatusRules.nextEnabled(special.copy(imageUri = uri, abnormalities = "Refused Reading")))
    }

    @Test
    fun saveForLaterDoesNotDependOnLocation() {
        val all = StatusUiState(hasKwh = true, hasMd = true, hasPf = true, hasKvah = true, hasEkwh = true, hasEkvah = true)
        assertTrue(StatusRules.saveForLaterEnabled(all.copy(isLocationFetched = false)))
        assertFalse(StatusRules.saveForLaterEnabled(all.copy(hasPf = false)))
        val special = StatusUiState(isSpecialStatus = true, isLocationFetched = false)
        assertTrue(StatusRules.saveForLaterEnabled(special.copy(imageUri = Uri.parse("file:///x.jpg"), abnormalities = "Dirty")))
    }

    @Test
    fun reasonSheetShowsEveryReasonUnchanged() {
        val all = listOf("Inside the Premises", "On Height", "Dirty", "Faulty")
            .mapIndexed { i, t -> StatusAbnormality("c", t, t, i) }
        assertEquals(all, StatusRules.specialReasons(all))
        // No extra "Door locked" reason / "Door Locked" abnormality any more.
        assertTrue(StatusRules.specialReasons(all).none { it.postContent == "Door Locked" })
    }
}
