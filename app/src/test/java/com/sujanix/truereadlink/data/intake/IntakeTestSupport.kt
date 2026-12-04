package com.sujanix.truereadlink.data.intake

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.File

/** Shared helpers: the shipped contract, the v1 contract the Python fixtures were made with, the backend samples. */
object IntakeTestSupport {

    /** The exact file the app ships (Gradle runs unit tests from the module directory). */
    val contractFile = File("src/main/assets/${ContractRules.ASSET_NAME}")

    /** Contract v2 (8 Nov 2026): what the app sends to the intake API. */
    val rules: ContractRules by lazy { ContractRules.parse(contractFile.readText(Charsets.UTF_8)) }

    /**
     * Contract v1 (DynamoDB items), the one validate_app_payload.py and fixtures.json were made
     * with. ContractParityTest keeps proving the validator does exactly what the script does.
     */
    val rulesV1: ContractRules by lazy { ContractRules.parse(resource("intake/app_payload_contract_v1.json")) }

    fun resource(path: String): String =
        requireNotNull(javaClass.classLoader!!.getResource(path)) { "missing test resource $path" }.readText(Charsets.UTF_8)

    val fixtures by lazy { JsonParser.parseString(resource("intake/fixtures.json")).asJsonObject }

    /** Backend samples, 8 Nov 2026 (06_ONE_item_all_fields_filled_main.json, 05_example_failed_item_1.json). */
    val backendIntakeSample: JsonObject by lazy { JsonParser.parseString(resource("intake/backend_intake_sample.json")).asJsonObject }
    val backendFailedSample: JsonObject by lazy { JsonParser.parseString(resource("intake/backend_failed_sample.json")).asJsonObject }

    /** The script's unwrap(): DynamoDB wire format -> plain values (N keeps its text). */
    fun unwrap(item: JsonElement): Map<String, Any?> =
        LinkedHashMap<String, Any?>().apply { item.asJsonObject.entrySet().forEach { (k, v) -> put(k, one(v)) } }

    private fun one(v: JsonElement): Any? {
        if (!v.isJsonObject || v.asJsonObject.size() != 1) return IntakeJson.fromJson(v)
        val (t, x) = v.asJsonObject.entrySet().single()
        return when (t) {
            "S", "N" -> x.asString
            "BOOL" -> x.asBoolean
            "NULL" -> null
            "M" -> unwrap(x)
            "L" -> x.asJsonArray.map { one(it) }
            else -> IntakeJson.fromJson(v)
        }
    }
}
