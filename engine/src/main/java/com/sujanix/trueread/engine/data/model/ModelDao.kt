package com.sujanix.trueread.engine.data.model

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface ModelDao {

    @Query("SELECT * FROM model_downloads WHERE modelId = :modelId")
    suspend fun getModel(modelId: String): ModelEntity?

    @Query("SELECT * FROM model_downloads")
    suspend fun getAllModels(): List<ModelEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(model: ModelEntity)

    @Query("DELETE FROM model_downloads WHERE modelId = :modelId")
    suspend fun delete(modelId: String)

    @Query("DELETE FROM model_downloads")
    suspend fun deleteAll()
}