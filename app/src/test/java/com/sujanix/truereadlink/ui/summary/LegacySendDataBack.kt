package com.sujanix.truereadlink.ui.summary

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Date

// GENERATED from SummaryScreen.kt sendDataBack() at commit 59a3ff1 (tag before-phase5):
// lines 430-1159 and 1171-1316, copied verbatim. Only JsonBuilder/Intent are swapped for the
// recording fakes below. It is the reference the new SummaryCalculator must match exactly.
// Do not edit by hand.

internal class LegacyResult(
    val readingsMap: LinkedHashMap<String, ReadingEntry>,
    val extras: LinkedHashMap<String, Any>,
    val mdManualReading: String,
    val kvahManualReading: String,
    val kvaManual: String,
    val calculatedKva: String,
    val kvahManual: String,
    val calculatedKvah: String,
)

private object Log {
    fun d(tag: String, msg: String) = Unit
    fun i(tag: String, msg: String) = Unit
}

private object Context { const val MODE_PRIVATE = 0 }

private class LegacyPrefs(private val values: Map<String, String?>) {
    fun getString(key: String, default: String?): String? =
        if (values.containsKey(key)) values[key] else default
}

private class LegacyContext(private val values: Map<String, String?>) {
    fun getSharedPreferences(name: String, mode: Int) = LegacyPrefs(values)
}

/** Same API as JsonBuilder; records entries with org.json put() semantics. */
internal class LegacyJsonBuilder {
    val entries = LinkedHashMap<String, ReadingEntry>()
    private fun add(key: String, value: String, exValue: String, type: String, remark: String, status: Int): LegacyJsonBuilder {
        entries[key] = ReadingEntry(value, exValue, type, remark, status); return this
    }
    fun addEnergyData(keyForEnergy: String, value: String = "", exValue: String = "", type: String = "", remark: String = "", status: Int = 3) =
        add(keyForEnergy, value, exValue, type, remark, status)
    fun addKW(value: String = "", exValue: String = "", type: String = "", remark: String = "", status: Int = 3) =
        add("KW", value, exValue, type, remark, status)
    fun addKVA(value: String = "", exValue: String = "", type: String = "", remark: String = "", status: Int = 3) =
        add("KVA", value, exValue, type, remark, status)
    fun addKVAH(value: String = "", exValue: String = "", type: String = "", remark: String = "", status: Int = 3) =
        add("KVAH", value, exValue, type, remark, status)
    fun addPF(value: String = "", exValue: String = "", type: String = "", remark: String = "", status: Int = 3) =
        add("PF", value, exValue, type, remark, status)
    fun build() = entries
    override fun toString(): String = readingsMapText(entries)
}

internal fun readingsMapText(entries: Map<String, ReadingEntry>): String =
    entries.entries.joinToString(";") { (k, e) -> "$k=${e.value}|${e.exValue}|${e.type}|${e.remark}|${e.status}" }

internal class LegacyIntent {
    var type: String? = null
    val extras = LinkedHashMap<String, Any>()
    fun putExtra(key: String, value: Any) { extras[key] = value }
}

@Suppress("UNUSED_VARIABLE", "UNUSED_VALUE", "VARIABLE_WITH_REDUNDANT_INITIALIZER", "KotlinConstantConditions", "SENSELESS_COMPARISON", "UNNECESSARY_NOT_NULL_ASSERTION", "USELESS_ELVIS", "UNNECESSARY_SAFE_CALL", "ASSIGNED_BUT_NEVER_ACCESSED_VARIABLE", "NAME_SHADOWING", "RedundantExplicitType", "LiftReturnOrAssignment", "CascadeIf")
internal fun legacySendDataBack(
    readings: List<String>,
    status: String,
    abnormality: String,
    kwhReading: String,
    kwhManualReading: String,
    mdReadingIn: String,
    mdManualReadingIn: String,
    pfReading: String,
    pfManualReading: String,
    kvahReading: String,
    kvahManualReadingIn: String,
    eKwhReading: String,
    eKwhManualReading: String,
    eKvahReading: String,
    eKvahManualReading: String,
    prefsValues: Map<String, String?>,
    prevReading: String,
    prevKvah: String,
    latitude: String,
    longitude: String,
    consumerNo: String,
    remarks: String,
): LegacyResult {
    val context = LegacyContext(prefsValues)
    var mdReading = mdReadingIn
    var mdManualReading = mdManualReadingIn
    var kvahManualReading = kvahManualReadingIn
    var kvaManual: String = ""
    var calculatedKva: String = ""
    var kvahManual: String = ""
    var calculatedKvahh: String = ""
    val containsPF = readings.contains("PF")
    val isSpecialStatus = status == "Door Locked" || status == "Meter Defective"

    // ---------------- verbatim from SummaryScreen.kt ----------------
        val readingDate = Date().time.toString()

        // ---------------------------------------------------------
        // OCR FLAGS — SAME LOGIC AS OLD FUNCTION
        // ---------------------------------------------------------

        val kwhOcrFlag =
            if (kwhReading == kwhManualReading) "O" else "U"

        val mdOcrFlag =
            if (mdReading == mdManualReading) "O" else "U"

        val pfOcrFlag =
            if (pfReading == pfManualReading) "O" else "U"

        val eKwhOcrFlag =
            if (eKwhReading == eKwhManualReading) "O" else "U"

        // ---------------------------------------------------------
        // JSON BUILDER
        // ---------------------------------------------------------

        val jsonBuilder = LegacyJsonBuilder()

        // ---------------------------------------------------------
        // SHARED PREFS
        // SAME PREF KEYS AS OLD FUNCTION
        // ---------------------------------------------------------

        val prefs = context.getSharedPreferences(
            "app_prefs",
            Context.MODE_PRIVATE
        )

        val meterMd =
            prefs.getString("meter_kva", "")

        val meterPf =
            prefs.getString("meter_pf", "")

        val meterKvah =
            prefs.getString("meter_kvah", "")

        // ---------------------------------------------------------
        // KVAH
        // ---------------------------------------------------------

        val typeKvah =
            if (meterKvah == "KVAHNOT") {
                "CALCULATED"
            } else {
                if (kvahManualReading == kvahReading) {
                    "AUTO"
                } else {
                    "MANUAL"
                }
            }

        if (!isSpecialStatus && meterKvah == "KVAHNOT") {
//            Log.d("FATAL", "SUMMERYFRAGMENT: ${kvahList.last().meterStatus}")
//            mrRemarks = mrRemarks + ",KVAH " + kvahList.last().remark
            val current = kvahManualReading.toFloatOrNull()
            val previous = prevReading.toFloatOrNull() ?: 0f
            val previousKvah = prevKvah.toFloatOrNull()
//            kvahOcrStatus = kvahList.last().kwhStatus

// Clean PF value
            val pfString = try {
                when {
                    pfManualReading.isNullOrBlank() -> "1.00"

                    pfManualReading.toString().contains(".") -> {
                        BigDecimal(pfManualReading.toString().trim())
                            .setScale(2, RoundingMode.DOWN)
                            .toPlainString()
                    }

                    else -> {
                        pfManualReading.toString().trim().toLong().toString()
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
                "1.00"
            }

            val pf = pfString.toFloatOrNull() ?: 1f

            if (current != null && previousKvah != null) {
                kvahManual = current.toString()
                val calculatedKvah = current - previous
                val kvahRecalculate = calculatedKvah / pf
                kvahManualReading = (kvahRecalculate + previousKvah).toInt().toString()
                calculatedKvahh = kvahManualReading
            }

//            Log.d("KVAHMANUALREading", kvahhManualReading.toString())

        }

        val kvahReadingForJson =
            if (kvahManualReading == kvahReading) {
                kvahReading
            } else {
                kvahManualReading
            }

        val statusKvah =
            if (kvahManualReading == kvahReading) 0 else 1

        val exValueKvah =
            if (kvahReading == "Not Found") "" else kvahReading
        // ---------------------------------------------------------
        // PF
        // ---------------------------------------------------------

        val typePF =
            if (meterPf == "PFNOT") {
                "CALCULATED"
            } else {
                if (pfManualReading == pfReading) {
                    "AUTO"
                } else {
                    "MANUAL"
                }
            }

        val pfValue =
            if (pfManualReading == pfReading) {
                pfReading
            } else {
                pfManualReading
            }

        // ---------------------------------------------------------
        // KWH
        // ---------------------------------------------------------

        val typeKwh =
            if (kwhManualReading == kwhReading) {
                "AUTO"
            } else {
                "MANUAL"
            }

        val kwhReadingForJson =
            if (kwhManualReading == kwhReading) {
                kwhReading
            } else {
                kwhManualReading
            }

        val statusKwh =
            if (kwhManualReading == kwhReading) 0 else 1

        val exValueKwh =
            if (kwhReading == "Not Found") "" else kwhReading

        // ---------------------------------------------------------
        // MD
        // ---------------------------------------------------------

        val typeMd =
            if (meterMd != "KVANOT") {
                if (mdManualReading == mdReading) {
                    "AUTO"
                } else {
                    "MANUAL"
                }
            } else {
                "CALCULATED"
            }

        if (
            !isSpecialStatus &&
            meterMd != null &&
            typeMd == "CALCULATED" &&
            mdManualReading.toFloatOrNull() != null &&
            (pfManualReading.isBlank() || pfManualReading.toFloatOrNull() != null)
        ) {
            if(pfManualReading != ""){
                mdManualReading =
                    (mdManualReading.toFloat() / pfManualReading.toString()
                        .toFloat()).toString()
                kvaManual = mdManualReading.toFloat().toString()
                mdManualReading = BigDecimal(mdManualReading)
                    .setScale(2, RoundingMode.DOWN)
                    .toPlainString()
                calculatedKva  = mdManualReading
                Log.i("MDMANUAL", "CAL")
            }
            else{
                Log.i("MDMANUAL", "NOT CAL")
                kvaManual = mdManualReading.toFloat().toString()
                mdManualReading = (mdManualReading.toFloat() / 0.9).toString()
                calculatedKva  = mdManualReading
            }
        }
        val kwValue =
            if (mdManualReading == mdReading) {
                mdReading
            } else {
                mdManualReading
            }

        val exValueKw =
            if (mdReading == "Not Found") "" else mdReading

        val statusKw =
            if (mdManualReading == mdReading) 0 else 1



        val exValuePf =
            if (pfManualReading == "Not Found") "" else pfReading

        val statusPf =
            if (pfManualReading == pfReading) 0 else 1

        // ---------------------------------------------------------
        // BUILD SAME READINGS_MAP
        // ---------------------------------------------------------

        if (kvahReading != "" && kvahManualReading != "" && kwhReading != "") {
            // ============================================================
            // KW COMBINATION
            // KWH + KW + KVAH
            // ============================================================
            if(containsPF)
            {
                if (readings.contains("KW")) {

                    jsonBuilder
                        .addEnergyData(
                            keyForEnergy = "KWH",
                            value = kwhReadingForJson!!,
                            exValue = exValueKwh!!,
                            type = typeKwh,
                            remark = abnormality ?: "",
                            status = statusKwh
                        )
                        .addKW(
                            value = kwValue!!,
                            type = typeMd,
                            exValue = exValueKw!!,
                            remark = abnormality ?: "",
                            status = statusKw
                        )
                        .addKVAH(
                            value = kvahReadingForJson!!,
                            exValue = exValueKvah!!,
                            type = typeKvah,
                            remark = abnormality ?: "",
                            status = statusKvah
                        )
                        .addPF(
                            value = pfValue!!,
                            type = typePF,
                            exValue = exValuePf!!,
                            remark = abnormality ?: "",
                            status = statusPf
                        )

                    Log.d("JSONDARA", jsonBuilder.toString())
                }


                // ============================================================
                // KVA COMBINATION
                // KWH + KVA + KVAH
                // ============================================================

                if (readings.contains("KVA")) {

                    jsonBuilder
                        .addEnergyData(
                            keyForEnergy = "KWH",
                            value = kwhReadingForJson!!,
                            exValue = exValueKwh!!,
                            type = typeKwh,
                            remark = abnormality ?: "",
                            status = statusKwh
                        )
                        .addKVA(
                            value = kwValue!!,
                            type = typeMd,
                            exValue = exValueKw!!,
                            remark = abnormality ?: "",
                            status = statusKw
                        )
                        .addKVAH(
                            value = kvahReadingForJson!!,
                            exValue = exValueKvah!!,
                            type = typeKvah,
                            remark = abnormality ?: "",
                            status = statusKvah
                        )
                        .addPF(
                            value = pfValue!!,
                            type = typePF,
                            exValue = exValuePf!!,
                            remark = abnormality ?: "",
                            status = statusPf
                        )

                    Log.d("JSONDARA", jsonBuilder.toString())
                }
            }
            else{
                if (readings.contains("KW")) {

                    jsonBuilder
                        .addEnergyData(
                            keyForEnergy = "KWH",
                            value = kwhReadingForJson!!,
                            exValue = exValueKwh!!,
                            type = typeKwh,
                            remark = abnormality ?: "",
                            status = statusKwh
                        )
                        .addKW(
                            value = kwValue!!,
                            type = typeMd,
                            exValue = exValueKw!!,
                            remark = abnormality ?: "",
                            status = statusKw
                        )
                        .addPF(
                            value = pfValue!!,
                            type = typePF,
                            exValue = exValuePf!!,
                            remark = abnormality ?: "",
                            status = statusPf
                        )
                        .addKVAH(
                            value = kvahReadingForJson!!,
                            exValue = exValueKvah!!,
                            type = typeKvah,
                            remark = abnormality ?: "",
                            status = statusKvah
                        )
                }
                if (readings.contains("KVA")) {

                    jsonBuilder
                        .addEnergyData(
                            keyForEnergy = "KWH",
                            value = kwhReadingForJson!!,
                            exValue = exValueKwh!!,
                            type = typeKwh,
                            remark = abnormality ?: "",
                            status = statusKwh
                        )
                        .addKVA(
                            value = kwValue!!,
                            type = typeMd,
                            exValue = exValueKw!!,
                            remark = abnormality ?: "",
                            status = statusKw
                        )
                        .addPF(
                            value = pfValue!!,
                            type = typePF,
                            exValue = exValuePf!!,
                            remark = abnormality ?: "",
                            status = statusPf
                        )
                        .addKVAH(
                            value = kvahReadingForJson!!,
                            exValue = exValueKvah!!,
                            type = typeKvah,
                            remark = abnormality ?: "",
                            status = statusKvah
                        )
                }
            }
        }

        if (readings.contains("KWH") && !readings.contains("KVAH")) {

            if (containsPF) {

                if (readings.contains("KW")) {

                    jsonBuilder
                        .addEnergyData(
                            keyForEnergy = "KWH",
                            value = kwhReadingForJson!!,
                            exValue = exValueKwh!!,
                            type = typeKwh,
                            remark = abnormality ?: "",
                            status = statusKwh
                        )
                        .addKW(
                            value = kwValue!!,
                            type = typeMd,
                            exValue = exValueKw!!,
                            remark = abnormality ?: "",
                            status = statusKw
                        )
                        .addPF(
                            value = pfValue!!,
                            type = typePF,
                            exValue = exValuePf!!,
                            remark = abnormality ?: "",
                            status = statusPf
                        )
                }

                if (readings.contains("KVA")) {

                    jsonBuilder
                        .addEnergyData(
                            keyForEnergy = "KWH",
                            value = kwhReadingForJson!!,
                            exValue = exValueKwh!!,
                            type = typeKwh,
                            remark = abnormality ?: "",
                            status = statusKwh
                        )
                        .addKVA(
                            value = kwValue!!,
                            type = typeMd,
                            exValue = exValueKw!!,
                            remark = abnormality ?: "",
                            status = statusKw
                        )
                        .addPF(
                            value = pfValue!!,
                            type = typePF,
                            exValue = exValuePf!!,
                            remark = abnormality ?: "",
                            status = statusPf
                        )
                }

                if (!readings.contains("KVA") && !readings.contains("KW")) {

                    jsonBuilder.addEnergyData(
                        keyForEnergy = "KWH",
                        value = kwhReadingForJson!!,
                        exValue = exValueKwh!!,
                        type = typeKwh,
                        remark = abnormality ?: "",
                        status = statusKwh
                    )
                }
            }
            else{
                if (readings.contains("KW")) {

                    jsonBuilder
                        .addEnergyData(
                            keyForEnergy = "KWH",
                            value = kwhReadingForJson!!,
                            exValue = exValueKwh!!,
                            type = typeKwh,
                            remark = abnormality ?: "",
                            status = statusKwh
                        )
                        .addKW(
                            value = kwValue!!,
                            type = typeMd,
                            exValue = exValueKw!!,
                            remark = abnormality ?: "",
                            status = statusKw
                        )
                        .addPF(
                            value = pfValue!!,
                            type = typePF,
                            exValue = exValuePf!!,
                            remark = abnormality ?: "",
                            status = statusPf
                        )
                        .addKVAH(
                            value = kvahReadingForJson!!,
                            exValue = exValueKvah!!,
                            type = typeKvah,
                            remark = abnormality ?: "",
                            status = statusKvah
                        )
                }


                // ============================================================
                // KVA COMBINATION
                // KWH + KVA + PF
                // ============================================================

                if (readings.contains("KVA")) {

                    jsonBuilder
                        .addEnergyData(
                            keyForEnergy = "KWH",
                            value = kwhReadingForJson!!,
                            exValue = exValueKwh!!,
                            type = typeKwh,
                            remark = abnormality ?: "",
                            status = statusKwh
                        )
                        .addKVA(
                            value = kwValue!!,
                            type = typeMd,
                            exValue = exValueKw!!,
                            remark = abnormality ?: "",
                            status = statusKw
                        )
                        .addPF(
                            value = pfValue!!,
                            type = typePF,
                            exValue = exValuePf!!,
                            remark = abnormality ?: "",
                            status = statusPf
                        )
                        .addKVAH(
                            value = kvahReadingForJson!!,
                            exValue = exValueKvah!!,
                            type = typeKvah,
                            remark = abnormality ?: "",
                            status = statusKvah
                        )

                }
            }
        }

        if (status == "Door Locked") {

            jsonBuilder
                .addEnergyData(
                    keyForEnergy = "KWH",
                    value = "",
                    exValue = "",
                    type = "",
                    remark = abnormality,
                    status = 0
                )
                .addKW(
                    value = "",
                    type = "",
                    exValue = "",
                    remark = abnormality,
                    status = 0
                )
                .addPF(
                    value = "",
                    type = "",
                    exValue = "",
                    remark = abnormality,
                    status = 0
                )
                .addKVAH(
                    value = "",
                    exValue = "",
                    type = "",
                    remark = abnormality,
                    status = 0
                )
                .addKVA(
                    value = "",
                    type = "",
                    exValue = "",
                    remark = abnormality,
                    status = 0
                )
        }

        if (status == "Meter Defective") {

            jsonBuilder
                .addEnergyData(
                    keyForEnergy = "KWH",
                    value = "",
                    exValue = "",
                    type = "",
                    remark = abnormality,
                    status = 0
                )
                .addKW(
                    value = "",
                    type = "",
                    exValue = "",
                    remark = abnormality,
                    status = 0
                )
                .addPF(
                    value = "",
                    type = "",
                    exValue = "",
                    remark = abnormality,
                    status = 0
                )
                .addKVAH(
                    value = "",
                    exValue = "",
                    type = "",
                    remark = abnormality,
                    status = 0
                )
                .addKVA(
                    value = "",
                    type = "",
                    exValue = "",
                    remark = abnormality,
                    status = 0
                )
        }

        else if (readings.contains("KVAH") && !readings.contains("KWH")) {
            if (containsPF) {
                if (readings.contains("KW")) {
                    jsonBuilder
                        .addEnergyData(
                            keyForEnergy = "KVAH",
                            value = kvahReadingForJson!!,
                            exValue = exValueKvah!!,
                            type = typeKvah,
                            remark = abnormality ?: "",
                            status = statusKvah
                        )
                        .addKW(
                            value = kwValue!!,
                            type = typeMd,
                            exValue = exValueKw!!,
                            remark = abnormality ?: "",
                            status = statusKw
                        )
                }

                if (readings.contains("KVA")) {
                    jsonBuilder
                        .addEnergyData(
                            keyForEnergy = "KVAH",
                            value = kvahReadingForJson!!,
                            exValue = exValueKvah!!,
                            type = typeKvah,
                            remark = abnormality ?: "",
                            status = statusKvah
                        )
                        .addKVA(
                            value = kwValue!!,
                            type = typeMd,
                            exValue = exValueKw!!,
                            remark = abnormality ?: "",
                            status = statusKw
                        )
                }
            }
            else{

                if (readings.contains("KW")) {
                    jsonBuilder
                        .addEnergyData(
                            keyForEnergy = "KVAH",
                            value = kwhReadingForJson!!,
                            exValue = exValueKwh!!,
                            type = typeKwh,
                            remark = abnormality ?: "",
                            status = statusKwh
                        )
                        .addKW(
                            value = kwValue!!,
                            type = typeMd,
                            exValue = exValueKw!!,
                            remark = abnormality ?: "",
                            status = statusKw
                        )
                        .addPF(
                            value = pfValue!!,
                            type = typePF,
                            exValue = exValuePf!!,
                            remark = abnormality ?: "",
                            status = statusPf
                        )
                }

                if (readings.contains("KVA")) {
                    jsonBuilder
                        .addEnergyData(
                            keyForEnergy = "KVAH",
                            value = kwhReadingForJson!!,
                            exValue = exValueKwh!!,
                            type = typeKwh,
                            remark = abnormality ?: "",
                            status = statusKwh
                        )
                        .addKVA(
                            value = kwValue!!,
                            type = typeMd,
                            exValue = exValueKw!!,
                            remark = abnormality ?: "",
                            status = statusKw
                        )
                        .addPF(
                            value = pfValue!!,
                            type = typePF,
                            exValue = exValuePf!!,
                            remark = abnormality ?: "",
                            status = statusPf
                        )
                }
            }
        }

        if (
            readings.size == 2 &&
            readings.contains("KWH") &&
            readings.contains("PF") &&
            eKwhReading.isNullOrEmpty() &&
            eKvahReading.isNullOrEmpty()
        )
        {
            jsonBuilder
                .addEnergyData(
                    keyForEnergy = "KWH",
                    value = kwhReadingForJson!!,
                    exValue = exValueKwh!!,
                    type = typeKwh,
                    remark = abnormality ?: "",
                    status = statusKwh
                )
                .addPF(
                    value = pfValue!!,
                    type = typePF,
                    exValue = exValuePf!!,
                    remark = abnormality ?: "",
                    status = statusPf
                )
        }
        jsonBuilder.build()

        val resultIntent = LegacyIntent().apply {

            type = "bsmrscan/meter"

            putExtra("ABNORMALITY", abnormality)
            putExtra("LAT", latitude)
            putExtra("LON", longitude)
            putExtra("CONSUMER_NO", consumerNo)
            putExtra("METER_READING_STATUS", status)
            putExtra("REMARK", remarks)

            // KWH
            putExtra(
                "KWH_READING_VALUE",
                kwhReading
            )

            putExtra(
                "KWH_READING_MANUAL_VALUE",
                kwhManualReading
            )

            putExtra(
                "KWH_OCR_FLAG",
                kwhOcrFlag
            )

            // MD
            putExtra(
                "Max_Demand_READING_VALUE",
                mdReading
            )

            putExtra(
                "Max_Demand_READING_MANUAL_VALUE",
                mdManualReading
            )

            putExtra(
                "Max_Demand_OCR_FLAG",
                mdOcrFlag
            )

            // PF
            putExtra(
                "Power_Factor_READING_VALUE",
                pfReading
            )

            putExtra(
                "Power_Factor_READING_MANUAL_VALUE",
                pfManualReading
            )

            putExtra(
                "Power_Factor_OCR_FLAG",
                pfOcrFlag
            )

            // KVAH
            putExtra(
                "KVAH_READING_VALUE",
                kvahReading
            )

            putExtra(
                "KVAH_READING_MANUAL_VALUE",
                kvahManualReading
            )

            putExtra(
                "KVAH_OCR_FLAG",
                kwhOcrFlag
            )

            // EKWH
            if (eKwhReading.isNotEmpty()) {
                putExtra(
                    "EKWH_READING_VALUE",
                    eKwhReading
                )

                putExtra(
                    "EKWH_READING_MANUAL_VALUE",
                    eKwhManualReading
                )

                putExtra(
                    "EKWH_OCR_FLAG",
                    eKwhOcrFlag
                )
            }

            // EKVAH
            if (eKvahReading.isNotEmpty()) {
                putExtra(
                    "EKVAH_READING_VALUE",
                    eKvahReading
                )

                putExtra(
                    "EKVAH_READING_MANUAL_VALUE",
                    eKvahManualReading
                )
            }

            // -----------------------------------------------------
            // REQ_READING_VALUES
            // -----------------------------------------------------

            putExtra(
                "REQ_READING_VALUES",
                arrayOf(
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
            )

            putExtra(
                "READINGS_MAP",
                jsonBuilder.toString()
            )



            // -----------------------------------------------------
            // FINAL JSON
            // -----------------------------------------------------

        }

    // ---------------- end of verbatim code ----------------
    return LegacyResult(
        readingsMap = jsonBuilder.entries,
        extras = resultIntent.extras,
        mdManualReading = mdManualReading,
        kvahManualReading = kvahManualReading,
        kvaManual = kvaManual,
        calculatedKva = calculatedKva,
        kvahManual = kvahManual,
        calculatedKvah = calculatedKvahh,
    )
}
