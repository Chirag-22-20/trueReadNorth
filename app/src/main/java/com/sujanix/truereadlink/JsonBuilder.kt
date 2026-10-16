import org.json.JSONObject

class JsonBuilder {
    private val jsonObject = JSONObject()

    fun addEnergyData(
        keyForEnergy: String,
        value: String = "",
        exValue: String = "",
        type: String = "",
        remark: String = "",
        status: Int = 3
    ): JsonBuilder {
        val energyData = JSONObject().apply {
            put("VALUE", value)
            put("EXVALUE", exValue)
            put("TYPE", type)
            put("REMARK", remark)
            put("STATUS", status)
        }
        jsonObject.put(keyForEnergy, energyData)
        return this
    }

    fun addKW(
        value: String = "",
        exValue: String = "",
        type: String = "",
        remark: String = "",
        status: Int = 3
    ): JsonBuilder {
        val kwData = JSONObject().apply {
            put("VALUE", value)
            put("EXVALUE", exValue)
            put("TYPE", type)
            put("REMARK", remark)
            put("STATUS", status)
        }
        jsonObject.put("KW", kwData)
        return this
    }

    fun addKVA(
        value: String = "",
        exValue: String = "",
        type: String = "",
        remark: String = "",
        status: Int = 3
    ): JsonBuilder {
        val kwData = JSONObject().apply {
            put("VALUE", value)
            put("EXVALUE", exValue)
            put("TYPE", type)
            put("REMARK", remark)
            put("STATUS", status)
        }
        jsonObject.put("KVA", kwData)
        return this
    }

    fun addKVAH(
        value: String = "",
        exValue: String = "",
        type: String = "",
        remark: String = "",
        status: Int = 3
    ): JsonBuilder {
        val kwData = JSONObject().apply {
            put("VALUE", value)
            put("EXVALUE", exValue)
            put("TYPE", type)
            put("REMARK", remark)
            put("STATUS", status)
        }
        jsonObject.put("KVAH", kwData)
        return this
    }

    fun addPF(
        value: String = "",
        exValue: String = "",
        type: String = "",
        remark: String = "",
        status: Int = 3
    ): JsonBuilder {
        val pfData = JSONObject().apply {
            put("VALUE", value)
            put("EXVALUE", exValue)
            put("TYPE", type)
            put("REMARK", remark)
            put("STATUS", status)
        }
        jsonObject.put("PF", pfData)
        return this
    }

    fun build(): JSONObject {
        val currentTimestamp = (System.currentTimeMillis() / 1000).toString()
        jsonObject.keys().forEach { key ->
            val item = jsonObject.getJSONObject(key)
            item.put("TIMESTAMP", currentTimestamp)
        }
        return jsonObject
    }

    override fun toString(): String {
        return jsonObject.toString(4) // Pretty print the JSON with 4-space indentation
    }
}

//fun main() {
//    val jsonBuilder = JsonBuilder()
//        .addEnergyData("KWH", value = "5678", exValue = "1234", type = "MANUAL", status = 1)
//        .addKW(value = "4321", remark = "CUSTOM")
//        .addPF(status = 0, exValue = "9876")
//
//    val resultJson = jsonBuilder.build()
//
//    println("Built JSON Object:\n${resultJson.toString(4)}") // Print final JSON
//    println("Builder Object:\n$jsonBuilder") // Uses overridden toString
//}
