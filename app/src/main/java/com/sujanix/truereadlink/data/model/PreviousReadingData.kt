package com.sujanix.truereadlink.data.model

import com.google.gson.JsonObject
import com.google.gson.JsonParser

/**
 * Represents the data related to previous meter readings.
 *
 * This data class encapsulates the different measurements collected from a previous meter reading,
 * including maximum demand, power factor, energy consumption, and apparent power.
 *
 * @property Max_Demand The maximum demand recorded during the previous reading, represented as a [String].
 * @property PF The power factor from the previous reading, represented as a [String].
 * @property KWH The energy consumption in kilowatt-hours (KWH) recorded during the previous reading, represented as a [String].
 * @property KVAH The apparent power in kilovolt-amperes (KVAH) recorded during the previous reading, represented as a [String].
 */
data class PreviousReadingData(
    val Max_Demand: String = "", // Maximum demand
    val PF: String = "", // Power factor
    val KWH: String = "", // Energy consumption in kilowatt-hours
    val KVAH: String = "", // Apparent power in kilovolt-amperes
    val eKwh: String = "",
    val eKvah: String = ""
)

/** Parses optional previous-reading JSON without making the summary route depend on it. */
fun parsePreviousReadingData(json: String?): PreviousReadingData {
    if (json.isNullOrBlank()) return PreviousReadingData()

    return runCatching {
        val value = JsonParser.parseString(json)
        if (!value.isJsonObject) return PreviousReadingData()

        val obj = value.asJsonObject
        PreviousReadingData(
            Max_Demand = obj.stringOrEmpty("Max_Demand"),
            PF = obj.stringOrEmpty("PF"),
            KWH = obj.stringOrEmpty("KWH"),
            KVAH = obj.stringOrEmpty("KVAH"),
            eKwh = obj.stringOrEmpty("eKwh"),
            eKvah = obj.stringOrEmpty("eKvah")
        )
    }.getOrDefault(PreviousReadingData())
}

private fun JsonObject.stringOrEmpty(key: String): String =
    get(key)?.takeUnless { it.isJsonNull }?.asString.orEmpty()
