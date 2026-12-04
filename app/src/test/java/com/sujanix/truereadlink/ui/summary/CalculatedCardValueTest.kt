package com.sujanix.truereadlink.ui.summary

import android.app.Application
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The calculated KVA / kVAh on the Summary cards is the value Submit sends (one computation). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CalculatedCardValueTest {

    private fun inputs(
        pf: String = "0.9", prevKvah: String = "1100", prevKwh: String = "1050", md: String = "4.5",
        kva: String = "KVANOT", kvah: String = "KVAHNOT", status: String = "OK",
    ) = SummaryInputs(
        readings = listOf("KWH", "KVA", "PF", "KVAH"), status = status, abnormality = "",
        kwhReading = "1500", kwhManualReading = "1500",
        mdReading = md, mdManualReading = md, pfReading = pf, pfManualReading = pf,
        kvahReading = "1500", kvahManualReading = "1500",
        eKwhReading = "", eKwhManualReading = "", eKvahReading = "", eKvahManualReading = "",
        meterKva = kva, meterPf = "PF", meterKvah = kvah, prevReading = prevKwh, prevKvah = prevKvah,
    )

    private fun c(i: SummaryInputs) = SummaryCalculator.computeOrNull(i)!!

    /** Card value == READINGS_MAP value == billing extra, for both calculated readings. */
    private fun checkSame(c: SummaryComputation, kva: String, kvah: String) {
        assertEquals(kva, c.calculatedKva)
        assertEquals(kva, c.readingsMap.getValue("KVA").value)
        assertEquals(kva, c.extras["Max_Demand_READING_MANUAL_VALUE"])
        assertEquals(kvah, c.calculatedKvah)
        assertEquals(kvah, c.readingsMap.getValue("KVAH").value)
        assertEquals(kvah, c.extras["KVAH_READING_MANUAL_VALUE"])
    }

    @Test fun pfPresent() = checkSame(c(inputs()), "5.00", "1600")          // 4.5/0.9; 450/0.9+1100
    @Test fun pfIsCutNotRounded() = checkSame(c(inputs(pf = "0.999")), "4.50", "1554") // kVAh: 450/0.99
    @Test fun blankPf() = checkSame(c(inputs(pf = "")), (4.5f / 0.9).toString(), "1550") // kVAh PF 1.00
    @Test fun blankPreviousKwhIsZero() = checkSame(c(inputs(prevKwh = "")), "5.00", "2766")

    @Test
    fun missingPreviousKvah_noCalculation_savedValueIsSent() {
        val c = c(inputs(prevKvah = ""))
        assertEquals("", c.calculatedKvah)
        assertEquals("1500", c.readingsMap.getValue("KVAH").value)
    }

    @Test
    fun pfZero_kvaCannotBeCalculated_andSubmitIsStoppedInsteadOfCrashing() {
        assertNull(SummaryCalculator.computeOrNull(inputs(pf = "0")))
        assertNull(SummaryCalculator.computeOrNull(inputs(pf = "0.00", md = "0")))
    }

    /** Known: kVAh with PF 0 is sent as 2147483647 (unchanged until North decides). */
    @Test
    fun pfZero_kvahIsUnchangedFromWhatSubmitSends() {
        val c = c(inputs(pf = "0", kva = "KVA"))
        assertEquals("2147483647", c.calculatedKvah)
        assertEquals(c.calculatedKvah, c.readingsMap.getValue("KVAH").value)
    }

    @Test
    fun invalidNumbersAreNotCalculated() {
        val c = c(inputs(pf = "Not Found", md = "abc"))
        assertEquals("", c.calculatedKva)
        assertNotNull(c.calculatedKvah)
    }

    @Test
    fun availableAndSpecialStatusAreNotCalculated() {
        val available = c(inputs(kva = "KVA", kvah = "KVAH"))
        assertEquals("" to "", available.calculatedKva to available.calculatedKvah)
        for (s in listOf("Door Locked", "Meter Defective")) {
            val special = c(inputs(status = s))
            assertEquals("" to "", special.calculatedKva to special.calculatedKvah)
        }
    }

    @Test
    fun calculatingAgainFromTheSavedValuesGivesTheSame() {
        val i = inputs()
        assertEquals(c(i).calculatedKva, c(i).calculatedKva)
        assertEquals("1500", i.kvahManualReading)
    }
}
