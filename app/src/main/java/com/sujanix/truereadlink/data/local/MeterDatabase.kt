package com.sujanix.truereadlink.data.local

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.sujanix.truereadlink.data.local.dao.MeterDao
import com.sujanix.truereadlink.data.local.dao.NotificationDao
import com.sujanix.truereadlink.data.local.entity.Meter
import com.sujanix.truereadlink.data.local.entity.Notification
import com.sujanix.truereadlink.data.local.entity.SectionData
import com.sujanix.truereadlink.data.model.MeterData

@Database(
    entities = [
        MeterData::class,
        Meter::class,
        Notification::class,
        SectionData::class
    ],
    version = 12,
    exportSchema = true,
    autoMigrations = [
        AutoMigration(from = 7, to = 8),
        AutoMigration(from = 8, to = 9),
        AutoMigration(from = 11, to = 12)
    ]
)
abstract class MeterDatabase : RoomDatabase() {

    abstract fun meterDao(): MeterDao

    abstract fun notificationDao(): NotificationDao

    companion object {

        internal val MIGRATION_9_10 = object : Migration(9, 10) {

            override fun migrate(database: SupportSQLiteDatabase) {

                database.execSQL(
                    """
                    DELETE FROM temp_meter_table
                    WHERE id NOT IN (
                        SELECT MAX(id)
                        FROM temp_meter_table
                        GROUP BY consumerNo, isKwhOrMD
                    )
                    """.trimIndent()
                )

                database.execSQL(
                    """
                    CREATE UNIQUE INDEX IF NOT EXISTS
                    index_temp_meter_table_consumerNo_isKwhOrMD
                    ON temp_meter_table(consumerNo, isKwhOrMD)
                    """.trimIndent()
                )
            }
        }

        internal val MIGRATION_10_11 = object : Migration(10, 11) {

            override fun migrate(database: SupportSQLiteDatabase) {

                database.execSQL(
                    """
                    ALTER TABLE meter_table
                    ADD COLUMN manualKvah TEXT NOT NULL DEFAULT ''
                    """.trimIndent()
                )

                database.execSQL(
                    """
                    ALTER TABLE meter_table
                    ADD COLUMN calculatedKva TEXT NOT NULL DEFAULT ''
                    """.trimIndent()
                )

                database.execSQL(
                    """
                    ALTER TABLE meter_table
                    ADD COLUMN calculatedKvah TEXT NOT NULL DEFAULT ''
                    """.trimIndent()
                )
            }
        }

        @Volatile
        private var INSTANCE: MeterDatabase? = null

        fun getDatabase(context: Context): MeterDatabase {

            return INSTANCE ?: synchronized(this) {

                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MeterDatabase::class.java,
                    "meter_database"
                )
                    // Try normal migrations first
                    .addMigrations(
                        MIGRATION_9_10,
                        MIGRATION_10_11
                    )
                    // If migration is impossible, recreate database
                    .fallbackToDestructiveMigration()
                    .build()
                    .also {
                        INSTANCE = it
                    }
            }
        }
    }
}