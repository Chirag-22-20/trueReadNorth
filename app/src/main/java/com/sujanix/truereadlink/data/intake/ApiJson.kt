package com.sujanix.truereadlink.data.intake

import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonNull
import com.google.gson.JsonObject
import com.google.gson.JsonPrimitive
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * The request body of the intake / failed API (contract v2, 8 Nov 2026), from a plain record.
 *
 * Fields the contract types as numbers (ddb_type N) go as JSON numbers, rounded half-up to their
 * column's decimals (kWh / kVAh / export 2, MD / PF 3, GPS 6), e.g. "00.25" -> 0.25, "13007" ->
 * 13007. is_spoofed is a boolean, office / agency / reader are objects, and an empty value is null.
 * The record itself is validated before this (PayloadValidator), on the same plain values.
 */
class ApiJson(private val rules: ContractRules) {

    /** {"records":[...]} with one entry per record. */
    fun body(records: List<Map<String, Any?>>): String =
        GSON.toJson(JsonObject().apply { add("records", JsonArray().apply { records.forEach { add(record(it)) } }) })

    /** One intake record as the API takes it. */
    fun record(record: Map<String, Any?>): JsonObject = obj(record, rules.fields)

    /** One failed item: its own fields as text, its payload typed like an intake record. */
    fun failed(item: Map<String, Any?>): JsonObject = JsonObject().apply {
        for ((k, v) in item) {
            @Suppress("UNCHECKED_CAST")
            add(k, if (k == "payload" && v is Map<*, *>) record(v as Map<String, Any?>) else IntakeJson.toJsonTree(v))
        }
    }

    fun failedBody(items: List<Map<String, Any?>>): String =
        GSON.toJson(JsonObject().apply { add("records", JsonArray().apply { items.forEach { add(failed(it)) } }) })

    private fun obj(record: Map<String, Any?>, specs: Map<String, ContractRules.FieldSpec>): JsonObject =
        JsonObject().apply { for ((k, v) in record) add(k, value(k, v, specs[k]?.ddbType)) }

    private fun value(name: String, v: Any?, type: String?): JsonElement = when {
        v == null -> JsonNull.INSTANCE
        type == "N" -> number(name, v)
        type == "BOOL" && v is Boolean -> JsonPrimitive(v)
        else -> IntakeJson.toJsonTree(v)
    }

    /** A number rounded to its column; text that is not a number stays text (the validator reports it). */
    private fun number(name: String, v: Any): JsonElement {
        val dec = when (v) {
            is BigDecimal -> v
            is Number -> BigDecimal(v.toString())
            else -> PayloadValidator.parseDecimal(v.toString())
        } ?: return JsonPrimitive(v.toString())
        return JsonPrimitive(plain(rules.numericLimits[name]?.second?.let { dec.setScale(it, RoundingMode.HALF_UP) } ?: dec))
    }

    companion object {
        private val GSON = GsonBuilder().serializeNulls().disableHtmlEscaping().create()

        /** 13007.00 -> 13007, 1.470 -> 1.47, never "1E+3". */
        fun plain(d: BigDecimal): BigDecimal {
            val s = d.stripTrailingZeros()
            return if (s.scale() < 0) s.setScale(0) else s
        }
    }
}

/** JSON helpers shared by the outbox and the API body (were in DynamoItemMapper). */
object IntakeJson {
    private val GSON = GsonBuilder().serializeNulls().disableHtmlEscaping().create()

    fun toJsonTree(v: Any?): JsonElement = when (v) {
        null -> JsonNull.INSTANCE
        is String -> JsonPrimitive(v)
        is Boolean -> JsonPrimitive(v)
        is Number -> JsonPrimitive(v)
        is Map<*, *> -> JsonObject().apply { v.forEach { (k, x) -> add(k.toString(), toJsonTree(x)) } }
        is Collection<*> -> JsonArray().apply { v.forEach { add(toJsonTree(it)) } }
        else -> JsonPrimitive(v.toString())
    }

    /** Plain JSON with nulls kept; used for the outbox copy and logs. */
    fun plainJson(v: Any?): String = GSON.toJson(toJsonTree(v))

    /** JSON tree -> plain Kotlin values (numbers as BigDecimal so their text is kept). */
    fun fromJson(e: JsonElement?): Any? = when {
        e == null || e.isJsonNull -> null
        e.isJsonObject -> LinkedHashMap<String, Any?>().apply { e.asJsonObject.entrySet().forEach { (k, x) -> put(k, fromJson(x)) } }
        e.isJsonArray -> e.asJsonArray.map { fromJson(it) }
        e.asJsonPrimitive.isBoolean -> e.asBoolean
        e.asJsonPrimitive.isNumber -> e.asBigDecimal
        else -> e.asString
    }
}
