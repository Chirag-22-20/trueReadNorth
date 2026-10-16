package com.sujanix.trueread.engine.data.model


class TestModelManifestProvider : ModelManifestProvider {

    override suspend fun getManifest(): ModelManifest {

        return ModelManifest(
            manifestVersion = 1,
            modelSetId = "trueread-test",
            modelSetVersion = 1,
            models = emptyList()
        )
    }

    override suspend fun getSignedDownloadUrl(
        model: ModelManifestItem
    ): String {

        throw IllegalStateException(
            "Test provider does not provide download URLs"
        )
    }
}