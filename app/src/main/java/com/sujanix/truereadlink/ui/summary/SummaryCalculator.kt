package com.sujanix.truereadlink.ui.summary

import com.sujanix.truereadlink.utils.AppLog as Log
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Everything the summary needs to submit a consumer, taken from the saved readings and the
 * per-consumer choices. Values are the raw strings the reading screens saved.
 */
data class SummaryInputs(
    val readings: List<String>,
    /** statusMeter.meterStatus, or "OK" when there is no status row. */
    val status: String,
    val abnormality: String,
    val kwhReading: String,
    val kwhManualReading: String,
    val mdReading: String,
    val mdManualReading: String,
    val pfReading: String,
    val pfManualReading: String,
    val kvahReading: String,
    val kvahManualReading: String,
    val eKwhReading: String,
    val eKwhManualReading: String,
    val eKvahReading: String,
    val eKvahManualReading: String,
    /** "meter_kva", "meter_pf", "meter_kvah" choices (KVANOT / PFNOT / KVAHNOT = calculated). */
    val meterKva: String?,
    val meterPf: String?,
    val meterKvah: String?,
    val prevReading: String,
    val prevKvah: String,
) {
    val isSpecialStatus: Boolean get() = status == "Door Locked" || status == "Meter Defective"
}

/** One entry of READINGS_MAP (fields in the order they are written). */
data class ReadingEntry(
    val value: String,
    val exValue: String,
    val type: String,
    val remark: String,
    val status: Int,
)

data class SummaryComputation(
    /** MD manual value after the KVA calculation (sent to the billing app). */
    val mdManualReading: String,
    /** kVAh manual value after the kVAh calculation (sent to the billing app). */
    val kvahManualReading: String,
    val kvaManual: String,
    val calculatedKva: String,
    val kvahManual: String,
    val calculatedKvah: String,
    /** READINGS_MAP entries in insertion order (a key written twice keeps its first position). */
    val readingsMap: LinkedHashMap<String, ReadingEntry>,
    /** Billing-app result extras in the order they are put, without READINGS_MAP. */
    val extras: LinkedHashMap<String, Any>,
)

/**
 * The calculations, AUTO / MANUAL / CALCULATED types, READINGS_MAP and result extras of the
 * summary submit. Moved out of SummaryScreen.sendDataBack() unchanged: these rules are in
 * production, and SummaryCalculatorEquivalenceTest checks this class against a verbatim copy of
 * the old code for every combination of readings, statuses and choices.
 */
object SummaryCalculator {

    fun compute(
        input: SummaryInputs,
        log: (tag: String, message: String) -> Unit = { tag, message -> Log.i(tag, message) },
    ): SummaryComputation = with(input) {
        // OCR flags use the values as saved (before any calculation).
        val kwhOcrFlag = if (kwhReading == kwhManualReading) "O" else "U"
        val mdOcrFlag = if (mdReading == mdManualReading) "O" else "U"
        val pfOcrFlag = if (pfReading == pfManualReading) "O" else "U"
        val eKwhOcrFlag = if (eKwhReading == eKwhManualReading) "O" else "U"

        var mdManual = mdManualReading
        var kvahManualValue = kvahManualReading
        var kvaManual = ""
        var calculatedKva = ""
        var kvahManual = ""
        var calculatedKvah = ""

        // ---- kVAh ----
        val typeKvah = when {
            meterKvah == "KVAHNOT" -> "CALCULATED"
            kvahManualValue == kvahReading -> "AUTO"
            else -> "MANUAL"
        }
        if (!isSpecialStatus && meterKvah == "KVAHNOT") {
            val current = kvahManualValue.toFloatOrNull()
            val previous = prevReading.toFloatOrNull() ?: 0f
            val previousKvah = prevKvah.toFloatOrNull()
            val pfString = try {
                when {
                    pfManualReading.isBlank() -> "1.00"
                    pfManualReading.contains(".") ->
                        BigDecimal(pfManualReading.trim()).setScale(2, RoundingMode.DOWN).toPlainString()
                    else -> pfManualReading.trim().toLong().toString()
                }
            } catch (e: Exception) {
                e.printStackTrace()
                "1.00"
            }
            val pf = pfString.toFloatOrNull() ?: 1f
            if (current != null && previousKvah != null) {
                kvahManual = current.toString()
                val calculated = current - previous
                val recalculated = calculated / pf
                kvahManualValue = (recalculated + previousKvah).toInt().toString()
                calculatedKvah = kvahManualValue
            }
        }
        val kvah = ReadingParts(
            value = if (kvahManualValue == kvahReading) kvahReading else kvahManualValue,
            exValue = if (kvahReading == "Not Found") "" else kvahReading,
            type = typeKvah,
            status = if (kvahManualValue == kvahReading) 0 else 1,
        )

        // ---- PF ----
        val typePf = when {
            meterPf == "PFNOT" -> "CALCULATED"
            pfManualReading == pfReading -> "AUTO"
            else -> "MANUAL"
        }

        // ---- kWh ----
        val kwh = ReadingParts(
            value = if (kwhManualReading == kwhReading) kwhReading else kwhManualReading,
            exValue = if (kwhReading == "Not Found") "" else kwhReading,
            type = if (kwhManualReading == kwhReading) "AUTO" else "MANUAL",
            status = if (kwhManualReading == kwhReading) 0 else 1,
        )

        // ---- MD (KW / KVA) ----
        val typeMd = if (meterKva != "KVANOT") {
            if (mdManual == mdReading) "AUTO" else "MANUAL"
        } else {
            "CALCULATED"
        }
        if (
            !isSpecialStatus &&
            meterKva != null &&
            typeMd == "CALCULATED" &&
            mdManual.toFloatOrNull() != null &&
            (pfManualReading.isBlank() || pfManualReading.toFloatOrNull() != null)
        ) {
            if (pfManualReading != "") {
                mdManual = (mdManual.toFloat() / pfManualReading.toFloat()).toString()
                kvaManual = mdManual.toFloat().toString()
                mdManual = BigDecimal(mdManual).setScale(2, RoundingMode.DOWN).toPlainString()
                calculatedKva = mdManual
                log("MDMANUAL", "CAL")
            } else {
                log("MDMANUAL", "NOT CAL")
                kvaManual = mdManual.toFloat().toString()
                mdManual = (mdManual.toFloat() / 0.9).toString()
                calculatedKva = mdManual
            }
        }
        val md = ReadingParts(
            value = if (mdManual == mdReading) mdReading else mdManual,
            exValue = if (mdReading == "Not Found") "" else mdReading,
            type = typeMd,
            status = if (mdManual == mdReading) 0 else 1,
        )
        val pf = ReadingParts(
            value = if (pfManualReading == pfReading) pfReading else pfManualReading,
            exValue = if (pfManualReading == "Not Found") "" else pfReading,
            type = typePf,
            status = if (pfManualReading == pfReading) 0 else 1,
        )

        val map = ReadingsMapWriter(abnormality)
        val hasPf = readings.contains("PF")
        val hasKw = readings.contains("KW")
        val hasKva = readings.contains("KVA")

        // KWH + KW/KVA + KVAH (all three readings present)
        if (kvahReading != "" && kvahManualValue != "" && kwhReading != "") {
            if (hasPf) {
                if (hasKw) map.put(KWH to kwh, KW to md, KVAH to kvah, PF to pf)
                if (hasKva) map.put(KWH to kwh, KVA to md, KVAH to kvah, PF to pf)
            } else {
                if (hasKw) map.put(KWH to kwh, KW to md, PF to pf, KVAH to kvah)
                if (hasKva) map.put(KWH to kwh, KVA to md, PF to pf, KVAH to kvah)
            }
        }

        // KWH without KVAH
        if (readings.contains("KWH") && !readings.contains("KVAH")) {
            if (hasPf) {
                if (hasKw) map.put(KWH to kwh, KW to md, PF to pf)
                if (hasKva) map.put(KWH to kwh, KVA to md, PF to pf)
                if (!hasKva && !hasKw) map.put(KWH to kwh)
            } else {
                if (hasKw) map.put(KWH to kwh, KW to md, PF to pf, KVAH to kvah)
                if (hasKva) map.put(KWH to kwh, KVA to md, PF to pf, KVAH to kvah)
                // kWh only (no PF, KW or KVA): the old code sent an empty READINGS_MAP here
                // (fixed 6 Nov 2026); now the kWh entry, as in the "KWH + PF only" case.
                if (!hasKva && !hasKw) map.put(KWH to kwh)
            }
        }

        // Door Locked / Meter Defective: every parameter empty with status 0.
        if (status == "Door Locked") map.putEmpty()
        if (status == "Meter Defective") {
            map.putEmpty()
        } else if (readings.contains("KVAH") && !readings.contains("KWH")) {
            // KVAH without KWH (KVAH is written under the energy key)
            if (hasPf) {
                if (hasKw) map.put(KVAH to kvah, KW to md)
                if (hasKva) map.put(KVAH to kvah, KVA to md)
            } else {
                // Existing rule: the energy entry carries the kWh values here.
                if (hasKw) map.put(KVAH to kwh, KW to md, PF to pf)
                if (hasKva) map.put(KVAH to kwh, KVA to md, PF to pf)
            }
        }

        // KWH + PF only
        if (
            readings.size == 2 && readings.contains("KWH") && hasPf &&
            eKwhReading.isEmpty() && eKvahReading.isEmpty()
        ) {
            map.put(KWH to kwh, PF to pf)
        }

        val extras = LinkedHashMap<String, Any>().apply {
            put("ABNORMALITY", abnormality)
            // LAT, LON, CONSUMER_NO, METER_READING_STATUS and REMARK are added by the caller
            // in their original position (see [resultExtras]).
            put("KWH_READING_VALUE", kwhReading)
            put("KWH_READING_MANUAL_VALUE", kwhManualReading)
            put("KWH_OCR_FLAG", kwhOcrFlag)
            put("Max_Demand_READING_VALUE", mdReading)
            put("Max_Demand_READING_MANUAL_VALUE", mdManual)
            put("Max_Demand_OCR_FLAG", mdOcrFlag)
            put("Power_Factor_READING_VALUE", pfReading)
            put("Power_Factor_READING_MANUAL_VALUE", pfManualReading)
            put("Power_Factor_OCR_FLAG", pfOcrFlag)
            put("KVAH_READING_VALUE", kvahReading)
            put("KVAH_READING_MANUAL_VALUE", kvahManualValue)
            put("KVAH_OCR_FLAG", kwhOcrFlag) // existing behaviour: the kWh flag
            if (eKwhReading.isNotEmpty()) {
                put("EKWH_READING_VALUE", eKwhReading)
                put("EKWH_READING_MANUAL_VALUE", eKwhManualReading)
                put("EKWH_OCR_FLAG", eKwhOcrFlag)
            }
            if (eKvahReading.isNotEmpty()) {
                put("EKVAH_READING_VALUE", eKvahReading)
                put("EKVAH_READING_MANUAL_VALUE", eKvahManualReading)
            }
            put("REQ_READING_VALUES", REQ_READING_KEYS)
        }

        SummaryComputation(
            mdManualReading = mdManual,
            kvahManualReading = kvahManualValue,
            kvaManual = kvaManual,
            calculatedKva = calculatedKva,
            kvahManual = kvahManual,
            calculatedKvah = calculatedKvah,
            readingsMap = map.entries,
            extras = extras,
        )
    }

    /**
     * [compute], or null when the values cannot be calculated: KVA not available with PF 0 gives
     * Infinity / NaN, which compute() cannot turn into a number (Submit used to crash there).
     */
    fun computeOrNull(input: SummaryInputs): SummaryComputation? =
        try {
            compute(input)
        } catch (e: NumberFormatException) {
            Log.w("SUMMARY", "Cannot calculate: md='${input.mdManualReading}' pf='${input.pfManualReading}'")
            null
        }

    /**
     * The result extras in the exact order the old code put them: ABNORMALITY, LAT, LON,
     * CONSUMER_NO, METER_READING_STATUS, REMARK, then the readings, then READINGS_MAP.
     */
    fun resultExtras(
        computation: SummaryComputation,
        latitude: String,
        longitude: String,
        consumerNo: String,
        status: String,
        remarks: String,
        readingsMapJson: String,
    ): LinkedHashMap<String, Any> {
        val out = LinkedHashMap<String, Any>()
        computation.extras.forEach { (key, value) ->
            out[key] = value
            if (key == "ABNORMALITY") {
                out["LAT"] = latitude
                out["LON"] = longitude
                out["CONSUMER_NO"] = consumerNo
                out["METER_READING_STATUS"] = status
                out["REMARK"] = remarks
            }
        }
        out["READINGS_MAP"] = readingsMapJson
        return out
    }

    private const val KWH = "KWH"
    private const val KW = "KW"
    private const val KVA = "KVA"
    private const val KVAH = "KVAH"
    private const val PF = "PF"

    val REQ_READING_KEYS: Array<String> = arrayOf(
        "KWH_READING_VALUE",
        "KWH_READING_MANUAL_VALUE",
        "Max_Demand_READING_VALUE",
        "Max_Demand_READING_MANUAL_VALUE",
        "Power_Factor_READING_VALUE",
        "Power_Factor_READING_MANUAL_VALUE",
        "KVA_READING_VALUE",
        "KVA_READING_MANUAL_VALUE",
        "KVA_OCR_FLAG",
        "KWH_OCR_FLAG",
        "Max_Demand_OCR_FLAG",
        "Power_Factor_OCR_FLAG",
        "READINGS_MAP"
    )

    private class ReadingParts(val value: String, val exValue: String, val type: String, val status: Int)

    /** Ordered READINGS_MAP with org.json put() semantics (replace in place). */
    private class ReadingsMapWriter(private val abnormality: String) {
        val entries = LinkedHashMap<String, ReadingEntry>()

        fun put(vararg items: Pair<String, ReadingParts>) {
            for ((key, parts) in items) {
                entries[key] = ReadingEntry(parts.value, parts.exValue, parts.type, abnormality, parts.status)
            }
        }

        /** Door Locked / Meter Defective: KWH, KW, PF, KVAH, KVA with empty values. */
        fun putEmpty() {
            for (key in listOf(KWH, KW, PF, KVAH, KVA)) {
                entries[key] = ReadingEntry("", "", "", abnormality, 0)
            }
        }
    }
}
