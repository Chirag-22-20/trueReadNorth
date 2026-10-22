package com.sujanix.trueread.engine.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "model_downloads")
data class ModelEntity(

    @PrimaryKey
    val modelId: String,

    val modelSetId: String,

    val modelSetVersion: Int,

    val version: Int,

    val fileName: String,

    val expectedSize: Long,

    val sha256: String,

    val chunkSize: Long,

    val totalChunks: Int,

    val completedChunks: String,

    val state: String,

    val objectKey: String,

    val errorMessage: String? = null
)
