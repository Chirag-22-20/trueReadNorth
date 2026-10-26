package com.sujanix.truereadlink.data.intake

import android.content.Context
import com.google.gson.JsonObject
import com.google.gson.JsonParser

/**
 * The rules of app_payload_contract.json (the backend's T3 contract), read from the file itself so
 * the app and validate_app_payload.py can never drift apart. The file ships unchanged in assets,
 * except latitude/longitude numeric(9,6) (decided 23 Oct; the backend updates its copy to match).
 */
class ContractRules private constructor(
    /** Intake fields in contract order. */
    val fields: Map<String, FieldSpec>,
    val failedFields: Map<String, FieldSpec>,
    val nullSentinels: Set<String>,
    val booleansTrue: Set<String>,
    val dateFields: List<String>,
    val timestampFields: List<String>,
    val imageKeyFields: List<String>,
    /** field -> (precision, scale) */
    val numericLimits: Map<String, Pair<Int, Int>>,
    val varcharLimits: Map<String, Int>,
    val codeLimits: Map<String, Int>,
) {
    data class FieldSpec(val ddbType: String, val required: String) {
        val isRequired: Boolean get() = required == "REQUIRED"
    }

    /** Text limits in the order the script checks them ({**varchar_limits, **code_limits}). */
    val textLimits: Map<String, Int> = LinkedHashMap<String, Int>().apply {
        putAll(varcharLimits); putAll(codeLimits)
    }

    companion object {
        const val ASSET_NAME = "app_payload_contract.json"

        @Volatile private var cached: ContractRules? = null

        fun fromAssets(context: Context): ContractRules =
            cached ?: synchronized(this) {
                cached ?: parse(context.assets.open(ASSET_NAME).bufferedReader(Charsets.UTF_8).use { it.readText() })
                    .also { cached = it }
            }

        fun parse(json: String): ContractRules {
            val root = JsonParser.parseString(json).asJsonObject
            val rules = root.getAsJsonObject("validation_rules")
            return ContractRules(
                fields = specs(root.getAsJsonObject("fields")),
                failedFields = specs(root.getAsJsonObject("failed_table").getAsJsonObject("fields")),
                nullSentinels = rules.getAsJsonArray("null_sentinels").map { it.asString }.toSet(),
                booleansTrue = rules.getAsJsonArray("booleans_true").map { it.asString }.toSet(),
                dateFields = rules.getAsJsonArray("date_fields").map { it.asString },
                timestampFields = rules.getAsJsonArray("timestamp_fields").map { it.asString },
                imageKeyFields = rules.getAsJsonArray("image_key_fields").map { it.asString },
                numericLimits = LinkedHashMap<String, Pair<Int, Int>>().apply {
                    rules.getAsJsonObject("numeric_limits").entrySet().forEach { (k, v) ->
                        val a = v.asJsonArray
                        put(k, a[0].asInt to a[1].asInt)
                    }
                },
                varcharLimits = ints(rules.getAsJsonObject("varchar_limits")),
                codeLimits = ints(rules.getAsJsonObject("code_limits")),
            )
        }

        private fun specs(obj: JsonObject): Map<String, FieldSpec> =
            LinkedHashMap<String, FieldSpec>().apply {
                obj.entrySet().forEach { (name, v) ->
                    val o = v.asJsonObject
                    put(name, FieldSpec(o.get("ddb_type").asString, o.get("required").asString))
                }
            }

        private fun ints(obj: JsonObject): Map<String, Int> =
            LinkedHashMap<String, Int>().apply { obj.entrySet().forEach { (k, v) -> put(k, v.asInt) } }
    }
}
