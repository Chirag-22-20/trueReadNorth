package com.sujanix.truereadlink.data.intake

import com.google.gson.JsonElement
import com.google.gson.JsonParser
import java.io.File

/** Shared helpers: the shipped contract and the Python-generated fixtures. */
object IntakeTestSupport {

    /** The exact file the app ships (Gradle runs unit tests from the module directory). */
    val contractFile = File("src/main/assets/${ContractRules.ASSET_NAME}")

    val rules: ContractRules by lazy { ContractRules.parse(contractFile.readText(Charsets.UTF_8)) }

    fun resource(path: String): String =
        requireNotNull(javaClass.classLoader!!.getResource(path)) { "missing test resource $path" }.readText(Charsets.UTF_8)

    val fixtures by lazy { JsonParser.parseString(resource("intake/fixtures.json")).asJsonObject }

    /** The script's unwrap(): DynamoDB wire format -> plain values (N keeps its text). */
    fun unwrap(item: JsonElement): Map<String, Any?> =
        LinkedHashMap<String, Any?>().apply { item.asJsonObject.entrySet().forEach { (k, v) -> put(k, one(v)) } }

    private fun one(v: JsonElement): Any? {
        if (!v.isJsonObject || v.asJsonObject.size() != 1) return DynamoItemMapper.fromJson(v)
        val (t, x) = v.asJsonObject.entrySet().single()
        return when (t) {
            "S", "N" -> x.asString
            "BOOL" -> x.asBoolean
            "NULL" -> null
            "M" -> unwrap(x)
            "L" -> x.asJsonArray.map { one(it) }
            else -> DynamoItemMapper.fromJson(v)
        }
    }

    /** Wire JSON produced by the app -> plain values, the way the script reads it. */
    fun unwrapJson(json: String): Map<String, Any?> = unwrap(JsonParser.parseString(json))
}
