package com.sujanix.trueread.engine.data.model


import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [ModelEntity::class],
    version = 1,
    exportSchema = false
)
abstract class ModelDatabase : RoomDatabase() {

    abstract fun modelDao(): ModelDao

    companion object {

        @Volatile
        private var INSTANCE: ModelDatabase? = null

        fun getInstance(context: Context): ModelDatabase {

            return INSTANCE ?: synchronized(this) {

                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ModelDatabase::class.java,
                    "trueread_model_database"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also {
                        INSTANCE = it
                    }
            }
        }
    }
}