package com.sujanix.truereadlink.data.local

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Version 13 may only ADD the outbox_readings table. Every table of version 12 (meter_table with
 * the readings still waiting on phones, temp_meter_table, notifications, section data) must be
 * exactly the same, so the automatic 12 -> 13 upgrade cannot touch existing data.
 */
class SchemaUpgradeTest {

    private val dir = File("schemas/com.sujanix.truereadlink.data.local.MeterDatabase")

    private fun tables(version: Int): Map<String, JsonObject> {
        val db = JsonParser.parseString(File(dir, "$version.json").readText()).asJsonObject.getAsJsonObject("database")
        return db.getAsJsonArray("entities").associate { it.asJsonObject.get("tableName").asString to it.asJsonObject }
    }

    @Test
    fun version13OnlyAddsTheOutboxTable() {
        val v12 = tables(12)
        val v13 = tables(13)
        assertEquals(setOf("outbox_readings"), v13.keys - v12.keys)
        assertTrue("no table removed", (v12.keys - v13.keys).isEmpty())
        for ((name, table) in v12) {
            assertEquals("table $name must not change", table.get("createSql"), v13.getValue(name).get("createSql"))
            assertEquals("columns of $name must not change", table.get("fields"), v13.getValue(name).get("fields"))
            assertEquals("indices of $name must not change", table.get("indices"), v13.getValue(name).get("indices"))
        }
        val outbox = v13.getValue("outbox_readings")
        val columns = outbox.getAsJsonArray("fields").map { it.asJsonObject.get("columnName").asString }.toSet()
        // A column for every field of the contract (nested maps as *_json).
        val contract = JsonParser.parseString(File("src/main/assets/app_payload_contract.json").readText()).asJsonObject.getAsJsonObject("fields")
        for ((field, spec) in contract.entrySet()) {
            val col = if (spec.asJsonObject.get("ddb_type").asString == "M") "${field}_json" else field
            assertTrue("outbox_readings has $col", col in columns)
        }
    }
}
