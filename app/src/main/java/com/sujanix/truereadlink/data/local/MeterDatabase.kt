package com.sujanix.truereadlink.data.local

import android.content.Context
import android.util.Log
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.sujanix.truereadlink.data.local.dao.MeterDao
import com.sujanix.truereadlink.data.local.dao.NotificationDao
import com.sujanix.truereadlink.data.local.entity.Meter
import com.sujanix.truereadlink.data.local.entity.Notification
import com.sujanix.truereadlink.data.local.entity.SectionData
import com.sujanix.truereadlink.data.model.MeterData

/**
 * The Room Database class for the meter application.
 *
 * This abstract class represents the main entry point to the Room database for the application.
 * It includes the definitions for the database entities and provides access to the DAOs for
 * interacting with the database.
 *
 * The database includes the following entities:
 * - [MeterData]: Represents meter data records.
 * - [Meter]: Represents temporary meter data.
 * - [Notification]: Represents notifications.
 * - [SectionData]: Represents section-related data.
 *
 * The database version is set to 4. It also includes an auto migration from version 3 to version 4.
 *
 * @property meterDao The Data Access Object (DAO) for interacting with meter data.
 * @property notificationDao The DAO for interacting with notifications.
 */

// updated version from 4 to 5
@Database(
    entities = arrayOf(MeterData::class, Meter::class, Notification::class, SectionData::class),
    version = 10,
    exportSchema = true,
    autoMigrations = [

        AutoMigration(from = 7, to = 8),
        AutoMigration(from = 8, to = 9),
        AutoMigration(from = 9, to = 10)
//        AutoMigration(from = 6, to = 7)
    ]
)
abstract class MeterDatabase: RoomDatabase() {

    abstract fun meterDao(): MeterDao
    abstract fun notificationDao(): NotificationDao

    companion object {

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(database: SupportSQLiteDatabase) {

                database.execSQL("""
                DELETE FROM temp_meter_table
                WHERE id NOT IN (
                    SELECT MAX(id)
                    FROM temp_meter_table
                    GROUP BY consumerNo, isKwhOrMD
                )
            """.trimIndent())

                database.execSQL("""
                CREATE UNIQUE INDEX IF NOT EXISTS
                index_temp_meter_table_consumerNo_isKwhOrMD
                ON temp_meter_table(consumerNo, isKwhOrMD)
            """.trimIndent())
            }
        }

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(database: SupportSQLiteDatabase) {

                database.execSQL("""
                ALTER TABLE meter_table
                ADD COLUMN manualKvah TEXT NOT NULL DEFAULT ''
            """)

                database.execSQL("""
                ALTER TABLE meter_table
                ADD COLUMN calculatedKva TEXT NOT NULL DEFAULT ''
            """)

                database.execSQL("""
                ALTER TABLE meter_table
                ADD COLUMN calculatedKvah TEXT NOT NULL DEFAULT ''
            """)
            }
        }

        @Volatile
        private var INSTANCE: MeterDatabase? = null

        fun getDatabase(context: Context): MeterDatabase {

            return INSTANCE ?: synchronized(this) {

                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    MeterDatabase::class.java,
                    "meter_database"
                )
                    .addMigrations(
                        MIGRATION_9_10,
                        MIGRATION_10_11
                    )
                    .build()

                INSTANCE = instance
                instance
            }
        }
    }
}