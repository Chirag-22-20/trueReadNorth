package com.sujanix.truereadlink.ui.summary

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The new SummaryCalculator must give exactly what the old SummaryScreen.sendDataBack() gave
 * (LegacySendDataBack.kt is a verbatim copy of it): same READINGS_MAP keys in the same order with
 * the same values, the same result extras in the same order, and the same calculated values.
 *
 * It walks every combination of required readings, meter status, the KVA / PF / kVAh choices and
 * a set of reading values chosen to hit every branch (equal / edited / "Not Found" / blank,
 * decimal and whole PF, missing previous values, eKWh / eKVAH present).
 */
class SummaryCalculatorEquivalenceTest {

    private val readingKeys = listOf("KWH", "KVAH", "KW", "KVA", "PF")

    private fun readingSets(): List<List<String>> {
        val sets = mutableListOf<List<String>>()
        for (mask in 0 until (1 shl readingKeys.size)) {
            sets += readingKeys.filterIndexed { i, _ -> mask and (1 shl i) != 0 }
        }
        // Order as the billing app sends it matters only for size checks, but cover a reordering too.
        sets += listOf(listOf("PF", "KWH"), listOf("KW", "KWH", "PF", "KVAH"))
        return sets
    }

    private val statuses = listOf("OK", "Door Locked", "Meter Defective", "Abnormal")
    private val kvaChoices = listOf(null, "", "KVA", "KVANOT")
    private val pfChoices = listOf(null, "", "PF", "PFNOT")
    private val kvahChoices = listOf(null, "", "KVAH", "KVAHNOT")

    private data class Values(
        val kwh: Pair<String, String>,
        val md: Pair<String, String>,
        val pf: Pair<String, String>,
        val kvah: Pair<String, String>,
        val eKwh: Pair<String, String>,
        val eKvah: Pair<String, String>,
        val prevReading: String,
        val prevKvah: String,
    )

    private val valueSets = listOf(
        // all read, unchanged
        Values("6350" to "6350", "704" to "704", "0.95" to "0.95", "3827" to "3827", "" to "", "" to "", "6000", "3500"),
        // edited readings
        Values("6350" to "6351", "704" to "7.5", "0.9" to "0.85", "3827" to "3830", "" to "", "" to "", "250", "350"),
        // analog defaults (MD = contract load, PF 0.9, kVAh = kWh)
        Values("09759" to "09759", "5.0" to "5.0", "0.9" to "0.9", "09759" to "09759", "" to "", "" to "", "250", "350"),
        // not found / blank values
        Values("Not Found" to "", "Not Found" to "Not Found", "" to "", "" to "", "" to "", "" to "", "", ""),
        // PF missing, MD numeric (KVA = KW / 0.9 path)
        Values("1200" to "1200", "3.4" to "3.4", "" to "", "900" to "900", "" to "", "" to "", "1000", "800"),
        // PF whole number and odd values
        Values("1200" to "1200", "12" to "12", "1" to "1", "900" to "910", "" to "", "" to "", "abc", "800"),
        // PF not a number (calculation skipped), kVAh not a number
        Values("1200" to "1300", "12" to "12", "x" to "x", "abc" to "abc", "" to "", "" to "", "1000", "x"),
        // eKWh / eKVAH present
        Values("500" to "500", "2" to "2.2", "0.8" to "0.8", "700" to "700", "11" to "12", "13" to "13", "400", "600"),
        // PF with many decimals, kVAh calculation with decimals
        Values("10450" to "10450", "7.25" to "7.25", "0.987" to "0.987", "15020.5" to "15020.5", "" to "", "" to "", "10000.4", "14000.6"),
    )

    @Test
    fun newCalculatorMatchesOldCodeForEveryCombination() {
        var cases = 0
        for (readings in readingSets()) for (status in statuses) for (kva in kvaChoices)
            for (pf in pfChoices) for (kvah in kvahChoices) for (v in valueSets) {
                val prefs = mutableMapOf<String, String?>()
                if (kva != null) prefs["meter_kva"] = kva
                if (pf != null) prefs["meter_pf"] = pf
                if (kvah != null) prefs["meter_kvah"] = kvah
                val abnormality = if (status == "OK") "" else "Meter Broken/Seal"

                val legacy = legacySendDataBack(
                    readings = readings, status = status, abnormality = abnormality,
                    kwhReading = v.kwh.first, kwhManualReading = v.kwh.second,
                    mdReadingIn = v.md.first, mdManualReadingIn = v.md.second,
                    pfReading = v.pf.first, pfManualReading = v.pf.second,
                    kvahReading = v.kvah.first, kvahManualReadingIn = v.kvah.second,
                    eKwhReading = v.eKwh.first, eKwhManualReading = v.eKwh.second,
                    eKvahReading = v.eKvah.first, eKvahManualReading = v.eKvah.second,
                    prefsValues = prefs, prevReading = v.prevReading, prevKvah = v.prevKvah,
                    latitude = "12.95", longitude = "77.64", consumerNo = "12523", remarks = "rmk",
                )

                // The old code read the choices with getString(key, ""): absent -> "".
                val inputs = SummaryInputs(
                    readings = readings, status = status, abnormality = abnormality,
                    kwhReading = v.kwh.first, kwhManualReading = v.kwh.second,
                    mdReading = v.md.first, mdManualReading = v.md.second,
                    pfReading = v.pf.first, pfManualReading = v.pf.second,
                    kvahReading = v.kvah.first, kvahManualReading = v.kvah.second,
                    eKwhReading = v.eKwh.first, eKwhManualReading = v.eKwh.second,
                    eKvahReading = v.eKvah.first, eKvahManualReading = v.eKvah.second,
                    meterKva = if (kva != null) kva else "",
                    meterPf = if (pf != null) pf else "",
                    meterKvah = if (kvah != null) kvah else "",
                    prevReading = v.prevReading, prevKvah = v.prevKvah,
                )
                val actual = SummaryCalculator.compute(inputs) { _, _ -> }
                val actualExtras = SummaryCalculator.resultExtras(
                    actual, latitude = "12.95", longitude = "77.64", consumerNo = "12523",
                    status = status, remarks = "rmk", readingsMapJson = readingsMapText(actual.readingsMap),
                )

                val case = "readings=$readings status=$status kva=$kva pf=$pf kvah=$kvah values=$v"
                val expectedMap = expectedReadingsMap(legacy.readingsMap, readings, v.kwh, abnormality)
                assertEquals("READINGS_MAP keys/order: $case", expectedMap.keys.toList(), actual.readingsMap.keys.toList())
                assertEquals("READINGS_MAP values: $case", expectedMap, actual.readingsMap)
                assertEquals("extras keys/order: $case", legacy.extras.keys.toList(), actualExtras.keys.toList())
                for ((key, legacyValue) in legacy.extras) {
                    val expected = if (key == "READINGS_MAP") readingsMapText(expectedMap) else legacyValue
                    val got = actualExtras[key]
                    if (expected is Array<*>) {
                        assertTrue("extra $key: $case", got is Array<*> && expected.contentEquals(got))
                    } else {
                        assertEquals("extra $key: $case", expected, got)
                    }
                }
                assertEquals("mdManualReading: $case", legacy.mdManualReading, actual.mdManualReading)
                assertEquals("kvahManualReading: $case", legacy.kvahManualReading, actual.kvahManualReading)
                assertEquals("kvaManual: $case", legacy.kvaManual, actual.kvaManual)
                assertEquals("calculatedKva: $case", legacy.calculatedKva, actual.calculatedKva)
                assertEquals("kvahManual: $case", legacy.kvahManual, actual.kvahManual)
                assertEquals("calculatedKvah: $case", legacy.calculatedKvah, actual.calculatedKvah)
                cases++
            }
        println("SummaryCalculator equivalence: $cases cases match the old code")
        assertTrue(cases > 50_000)
    }

    /**
     * The one intended difference from the old code (fixed 6 Nov 2026): kWh required without kVAh,
     * PF, KW or KVA used to give an empty READINGS_MAP; it now has the kWh entry, built exactly
     * like the "KWH + PF only" kWh entry. Door Locked / Meter Defective were already full.
     */
    private fun expectedReadingsMap(
        legacy: Map<String, ReadingEntry>,
        readings: List<String>,
        kwh: Pair<String, String>,
        abnormality: String,
    ): Map<String, ReadingEntry> {
        val kwhOnly = "KWH" in readings && "KVAH" !in readings &&
            "PF" !in readings && "KW" !in readings && "KVA" !in readings
        if (!kwhOnly || legacy.isNotEmpty()) return legacy
        val (reading, manual) = kwh
        return linkedMapOf(
            "KWH" to ReadingEntry(
                value = if (manual == reading) reading else manual,
                exValue = if (reading == "Not Found") "" else reading,
                type = if (manual == reading) "AUTO" else "MANUAL",
                remark = abnormality,
                status = if (manual == reading) 0 else 1,
            )
        )
    }

    @Test
    fun kwhOnlyConsumer_readingsMapHasTheKwhEntry() {
        fun run(read: String, manual: String, status: String = "OK") = SummaryCalculator.compute(
            SummaryInputs(
                readings = listOf("KWH"), status = status, abnormality = "",
                kwhReading = read, kwhManualReading = manual, mdReading = "", mdManualReading = "",
                pfReading = "", pfManualReading = "", kvahReading = "", kvahManualReading = "",
                eKwhReading = "", eKwhManualReading = "", eKvahReading = "", eKvahManualReading = "",
                meterKva = "", meterPf = "", meterKvah = "", prevReading = "250", prevKvah = "",
            )
        ) { _, _ -> }.readingsMap

        // Consumer 124348 on 6 Nov 2026: was {}.
        assertEquals(linkedMapOf("KWH" to ReadingEntry("6350", "6350", "AUTO", "", 0)), run("6350", "6350"))
        // Edited by the reader.
        assertEquals(linkedMapOf("KWH" to ReadingEntry("6351", "6350", "MANUAL", "", 1)), run("6350", "6351"))
        // Door Locked / Meter Defective unchanged: every parameter empty, KWH first.
        for (st in listOf("Door Locked", "Meter Defective")) {
            val dl = run("", "", st)
            assertEquals(listOf("KWH", "KW", "PF", "KVAH", "KVA"), dl.keys.toList())
            assertEquals(ReadingEntry("", "", "", "", 0), dl["KWH"])
        }
    }

    @Test
    fun knownProductionExamples() {
        // KW captured 704 on a digital meter, nothing "not available": AUTO, sent as read.
        val auto = SummaryCalculator.compute(
            SummaryInputs(
                readings = listOf("KWH", "KW"), status = "OK", abnormality = "",
                kwhReading = "6350", kwhManualReading = "6350", mdReading = "704", mdManualReading = "704",
                pfReading = "", pfManualReading = "", kvahReading = "", kvahManualReading = "",
                eKwhReading = "", eKwhManualReading = "", eKvahReading = "", eKvahManualReading = "",
                meterKva = "", meterPf = "", meterKvah = "", prevReading = "250", prevKvah = "350",
            )
        ) { _, _ -> }
        assertEquals("AUTO", auto.readingsMap["KW"]?.type)
        assertEquals("704", auto.readingsMap["KW"]?.value)

        // KVA not available, PF 0.9: KVA = 5.0 / 0.9 cut to 2 decimals, CALCULATED.
        val calculated = SummaryCalculator.compute(
            SummaryInputs(
                readings = listOf("KWH", "KW", "PF"), status = "OK", abnormality = "",
                kwhReading = "6350", kwhManualReading = "6350", mdReading = "5.0", mdManualReading = "5.0",
                pfReading = "0.9", pfManualReading = "0.9", kvahReading = "", kvahManualReading = "",
                eKwhReading = "", eKwhManualReading = "", eKvahReading = "", eKvahManualReading = "",
                meterKva = "KVANOT", meterPf = "", meterKvah = "", prevReading = "250", prevKvah = "350",
            )
        ) { _, _ -> }
        assertEquals("CALCULATED", calculated.readingsMap["KW"]?.type)
        assertEquals("5.55", calculated.readingsMap["KW"]?.value)
        assertEquals("5.55", calculated.calculatedKva)
    }
}
