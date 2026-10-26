package com.sujanix.truereadlink.data.intake

import com.amazonaws.services.dynamodbv2.model.AttributeValue
import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonNull
import com.google.gson.JsonObject
import com.google.gson.JsonPrimitive
import java.math.BigDecimal

/**
 * Turns a plain record into a DynamoDB item.
 *
 * Top-level fields use the contract's ddb_type (numbers are S, as the contract says, so "09759"
 * keeps its zero; attempts is N; is_spoofed is BOOL; nested maps are M). NULL is sent for a field
 * without a value. Inside nested maps the type follows the value.
 *
 * The same item is also produced as DynamoDB wire JSON ({"kwh_reading": {"S": "1250"}}), which is
 * what validate_app_payload.py reads; the parity test runs that JSON through the script.
 */
class DynamoItemMapper(private val specs: Map<String, ContractRules.FieldSpec>) {

    /** Wire format as plain values: every attribute is a one-entry map {type: value}. */
    fun toWire(record: Map<String, Any?>): LinkedHashMap<String, Any> {
        val out = LinkedHashMap<String, Any>()
        for ((k, v) in record) out[k] = attr(v, specs[k]?.ddbType)
        return out
    }

    fun toAttributeValues(record: Map<String, Any?>): Map<String, AttributeValue> =
        toWire(record).mapValues { (_, w) -> toAttributeValue(w) }

    fun wireJson(record: Map<String, Any?>): String = GSON.toJson(toJsonTree(toWire(record)))

    /** Item size as DynamoDB counts it, approximately (names + values, UTF-8). */
    fun approximateSize(record: Map<String, Any?>): Int = sizeOf(toWire(record))

    private fun attr(v: Any?, ddbType: String?): Map<String, Any> = when {
        v == null -> mapOf("NULL" to true)
        ddbType == "S" -> mapOf("S" to plainText(v))
        ddbType == "N" -> mapOf("N" to plainText(v))
        ddbType == "BOOL" && v is Boolean -> mapOf("BOOL" to v)
        ddbType == "M" && v is Map<*, *> -> mapOf("M" to nestedMap(v))
        else -> byValue(v)
    }

    private fun byValue(v: Any?): Map<String, Any> = when (v) {
        null -> mapOf("NULL" to true)
        is String -> mapOf("S" to v)
        is Boolean -> mapOf("BOOL" to v)
        is Number -> mapOf("N" to plainText(v))
        is Map<*, *> -> mapOf("M" to nestedMap(v))
        is Collection<*> -> mapOf("L" to v.map { byValue(it) })
        else -> mapOf("S" to v.toString())
    }

    private fun nestedMap(m: Map<*, *>): Map<String, Any> =
        LinkedHashMap<String, Any>().apply { m.forEach { (k, x) -> put(k.toString(), byValue(x)) } }

    private fun plainText(v: Any): String = when (v) {
        is BigDecimal -> v.toPlainString()
        is Double -> if (v % 1.0 == 0.0 && kotlin.math.abs(v) < 1e15) v.toLong().toString() else v.toString()
        is Float -> plainText(v.toDouble())
        else -> v.toString()
    }

    @Suppress("UNCHECKED_CAST")
    private fun toAttributeValue(w: Any): AttributeValue {
        val (type, value) = (w as Map<String, Any>).entries.single()
        return when (type) {
            "S" -> AttributeValue().withS(value as String)
            "N" -> AttributeValue().withN(value as String)
            "BOOL" -> AttributeValue().withBOOL(value as Boolean)
            "NULL" -> AttributeValue().withNULL(true)
            "M" -> AttributeValue().withM((value as Map<String, Any>).mapValues { toAttributeValue(it.value) })
            "L" -> AttributeValue().withL((value as List<Any>).map { toAttributeValue(it) })
            else -> error("Unsupported attribute type $type")
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun sizeOf(w: Any?): Int = when (w) {
        is Map<*, *> -> w.entries.sumOf { (k, x) -> k.toString().toByteArray(Charsets.UTF_8).size + sizeOf(x) } + 3
        is List<*> -> w.sumOf { sizeOf(it) } + 3
        is String -> w.toByteArray(Charsets.UTF_8).size
        is Boolean -> 1
        else -> w.toString().length
    }

    companion object {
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

        /** Plain JSON (not wire format) with nulls kept; used for payload_json and local storage. */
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
}
