package com.sujanix.truereadlink.data.local

import android.app.Application
import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * A phone that already has the production database (v10 from the first production build, v12
 * from main / the current Play build, v13 from this branch) is upgraded by the real
 * [MeterDatabase.getDatabase] — the same builder the app and Hilt use. Room checks every table
 * after the upgrade, so a missing or wrong migration fails here. Saved readings, unsent visits,
 * sections and notifications must all still be there afterwards.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ProductionUpgradeTest {

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val dbFile get() = context.getDatabasePath("meter_database")

    @Before @After
    fun reset() {
        resetSingleton()
        context.deleteDatabase("meter_database")
    }

    private fun resetSingleton() {
        val field = MeterDatabase::class.java.getDeclaredField("INSTANCE")
        field.isAccessible = true
        (field.get(null) as MeterDatabase?)?.close()
        field.set(null, null)
    }

    private fun schema(version: Int): JsonObject {
        val file = listOf("schemas", "app/schemas")
            .map { File(it, "com.sujanix.truereadlink.data.local.MeterDatabase/$version.json") }
            .first { it.exists() }
        return JsonParser.parseString(file.readText()).asJsonObject.getAsJsonObject("database")
    }

    /** Creates the database exactly as a phone on [version] has it, with one row in each table. */
    private fun createOldDatabase(version: Int, withoutMeterColumns: Set<String> = emptySet()) {
        dbFile.parentFile?.mkdirs()
        val db = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        val s = schema(version)
        for (e in s.getAsJsonArray("entities").map { it.asJsonObject }) {
            val table = e["tableName"].asString
            var create = e["createSql"].asString.replace("\${TABLE_NAME}", table)
            if (table == "meter_table") withoutMeterColumns.forEach { c ->
                create = create.replace(Regex(", `$c` TEXT NOT NULL( DEFAULT '')?"), "")
            }
            db.execSQL(create)
            e.getAsJsonArray("indices")?.forEach {
                db.execSQL(it.asJsonObject["createSql"].asString.replace("\${TABLE_NAME}", table))
            }
            val row = ContentValues()
            for (f in e.getAsJsonArray("fields").map { it.asJsonObject }) {
                val col = f["columnName"].asString
                if (col == "id" || col == "uid") continue
                if (table == "meter_table" && col in withoutMeterColumns) continue
                when (f["affinity"].asString) {
                    "INTEGER" -> row.put(col, 0)
                    "REAL" -> row.put(col, 0.0)
                    else -> row.put(col, "v$version")
                }
            }
            when (table) {
                "meter_table" -> {
                    row.put("consumer_ac_no", "12523")
                    row.put("ocr_kwh_status", "Passed")
                    row.put("reading_date", "1762600000000")
                    row.put("isPushed", 0)
                }
                "temp_meter_table" -> { row.put("consumerNo", "12523"); row.put("isKwhOrMD", "KWH") }
            }
            db.insertOrThrow(table, null, row)
        }
        s.getAsJsonArray("setupQueries").forEach { db.execSQL(it.asString) }
        db.version = version
        db.close()
    }

    private fun count(db: MeterDatabase, table: String): Int =
        db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM $table").use { it.moveToFirst(); it.getInt(0) }

    private fun upgradeFrom(version: Int, withoutMeterColumns: Set<String> = emptySet()) = runBlocking {
        createOldDatabase(version, withoutMeterColumns)
        val db = MeterDatabase.getDatabase(context) // production builder

        assertEquals(14, db.openHelper.readableDatabase.version)
        assertEquals("unsent / saved readings kept", 1, count(db, "meter_table"))
        assertEquals("visit in progress kept", 1, count(db, "temp_meter_table"))
        assertEquals("sections kept", 1, count(db, "section_data"))
        assertEquals("notifications kept", 1, count(db, "notification_table"))

        val dao = db.meterDao()
        val saved = dao.getMeterData().single()
        assertEquals("12523", saved.consumerAcNo)
        assertEquals("v$version", saved.consumerName)
        assertEquals(false, saved.isPushed)
        assertEquals("", saved.kwhParameterType)
        assertEquals("", saved.mdParameterType)
        assertEquals("", saved.pfParameterType)
        assertEquals("Passed", dao.latestKwhStatus("12523"))
    }

    @Test fun upgradeFromFirstProductionBuildV10() = upgradeFrom(10)

    /** A v10 database made before the kVAh / KVA columns existed. */
    @Test fun upgradeFromV10WithoutKvahColumns() =
        upgradeFrom(10, setOf("manualKvah", "calculatedKva", "calculatedKvah"))

    @Test fun upgradeFromV9() = upgradeFrom(9)

    @Test fun upgradeFromV11() = upgradeFrom(11)

    @Test fun upgradeFromMainV12() = upgradeFrom(12)

    @Test fun upgradeFromV13() = upgradeFrom(13)
}
