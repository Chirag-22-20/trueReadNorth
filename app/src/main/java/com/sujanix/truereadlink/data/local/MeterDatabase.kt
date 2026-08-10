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

//        val MIGRATION_4_5 = object : Migration(4, 5) {
//            override fun migrate(db: SupportSQLiteDatabase) {
//                // keep empty if nothing changed
//            }
//        }

      val MIGRATION_9_10 = object : Migration(9, 10) {

    override fun migrate(database: SupportSQLiteDatabase) {
        Log.e("ROOM", "RUNNING MIGRATION 9->10")

//        database.execSQL(
//            "ALTER TABLE temp_meter_table ADD COLUMN isOflineMode INTEGER NOT NULL DEFAULT 0"
//        )
//
//        database.execSQL(
//            "ALTER TABLE temp_meter_table ADD COLUMN consumerNo TEXT NOT NULL DEFAULT ''"
//        )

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

        @Volatile
        private var INSTANCE: MeterDatabase? = null

        /**
         * Returns the singleton instance of the [MeterDatabase].
         *
         * If an instance does not exist, it creates a new one using Room's database builder.
         * This method is thread-safe and ensures that only one instance of the database is created.
         *
         * @param context The context to use for creating the database.
         * @return The singleton instance of the [MeterDatabase].
         */
        fun getDatabase(context: Context): MeterDatabase {
            // if the INSTANCE is not null, then return it,
            // if it is, then create the database
            return INSTANCE ?: synchronized(this) {
                Log.e("ROOM", "Registering MIGRATION_9_10")
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    MeterDatabase::class.java,
                    "meter_database"
                )
                    .build()
                INSTANCE = instance
                 //return instance
                instance
            }
        }
    }
}