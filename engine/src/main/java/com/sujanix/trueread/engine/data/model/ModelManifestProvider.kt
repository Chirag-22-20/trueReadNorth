package com.sujanix.trueread.engine.data.model


interface ModelManifestProvider {

    suspend fun getManifest(): ModelManifest

    suspend fun getSignedDownloadUrl(
        model: ModelManifestItem
    ): String
}