package com.sujanix.trueread.engine.data.model

/** Compatibility view over the single source of truth used by model sync. */
data class ModelDownloadConfig(
    val modelId: String,
    val fileName: String,
    val downloadUrl: String,
    val size: Long,
    val sha256: String,
    val chunkSize: Long
)

object ModelDownloadConfigs {
    val all: List<ModelDownloadConfig> by lazy {
        StaticModelManifestProvider().modelItems.map { model ->
            ModelDownloadConfig(
                modelId = model.modelId,
                fileName = model.fileName,
                downloadUrl = model.downloadUrl,
                size = model.size,
                sha256 = model.sha256,
                chunkSize = model.chunkSize
            )
        }
    }
}
