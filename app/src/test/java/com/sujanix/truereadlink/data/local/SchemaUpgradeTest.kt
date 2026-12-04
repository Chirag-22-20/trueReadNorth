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
        // A column for every field of the contract it was made for (v1; nested maps as *_json).
        val contract = JsonParser.parseString(File("src/test/resources/intake/app_payload_contract_v1.json").readText()).asJsonObject.getAsJsonObject("fields")
        for ((field, spec) in contract.entrySet()) {
            val col = if (spec.asJsonObject.get("ddb_type").asString == "M") "${field}_json" else field
            assertTrue("outbox_readings has $col", col in columns)
        }
    }

    /** Version 15 (8 Nov 2026) only adds meter_table.md_reader_reading (default ''); nothing else changes. */
    @Test
    fun version15OnlyAddsTheReaderMdColumn() {
        val v14 = tables(14)
        val v15 = tables(15)
        assertEquals(v14.keys, v15.keys)
        for ((name, table) in v14) {
            if (name == "meter_table") continue
            assertEquals("columns of $name must not change", table.get("fields"), v15.getValue(name).get("fields"))
            assertEquals("indices of $name must not change", table.get("indices"), v15.getValue(name).get("indices"))
        }
        fun cols(v: Map<String, JsonObject>) = v.getValue("meter_table").getAsJsonArray("fields").map { it.asJsonObject }
        val added = cols(v15).filter { c -> cols(v14).none { it.get("columnName") == c.get("columnName") } }
        assertEquals(listOf("md_reader_reading"), added.map { it.get("columnName").asString })
        assertEquals("''", added.single().get("defaultValue").asString)
        assertEquals(cols(v14), cols(v15).filter { it !in added })
    }

    /**
     * Version 16 (4 Dec 2026) only adds reader_name: meter_table (default '') and outbox_readings
     * (NULL). No other table or column changes, so readings saved earlier are kept.
     */
    @Test
    fun version16OnlyAddsReaderName() {
        val v15 = tables(15)
        val v16 = tables(16)
        assertEquals(v15.keys, v16.keys)
        for ((name, table) in v15) {
            assertEquals("indices of $name must not change", table.get("indices"), v16.getValue(name).get("indices"))
            fun cols(v: Map<String, JsonObject>) = v.getValue(name).getAsJsonArray("fields").map { it.asJsonObject }
            val added = cols(v16).filter { c -> cols(v15).none { it.get("columnName") == c.get("columnName") } }
            assertEquals(cols(v15), cols(v16).filter { it !in added })
            when (name) {
                "meter_table" -> {
                    assertEquals(listOf("reader_name"), added.map { it.get("columnName").asString })
                    assertEquals("''", added.single().get("defaultValue").asString)
                }
                "outbox_readings" -> assertEquals(listOf("reader_name"), added.map { it.get("columnName").asString })
                else -> assertEquals("columns of $name must not change", emptyList<JsonObject>(), added)
            }
        }
    }
}
