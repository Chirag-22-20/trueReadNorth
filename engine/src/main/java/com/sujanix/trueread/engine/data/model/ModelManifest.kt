
package com.sujanix.trueread.engine.data.model

data class ModelManifest(
    val manifestVersion: Int,
    val modelSetId: String,
    val modelSetVersion: Int,
    val models: List<ModelManifestItem>
)

data class ModelManifestItem(
    val modelId: String,
    val fileName: String,
    val version: Int,
    val size: Long,
    val sha256: String,
    val chunkSize: Long,
    val objectKey: String,
    val downloadUrl: String,
    val minimumEngineVersion: Int = 1
)
