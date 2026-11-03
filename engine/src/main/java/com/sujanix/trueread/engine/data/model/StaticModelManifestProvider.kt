package com.sujanix.trueread.engine.data.model

class StaticModelManifestProvider : ModelManifestProvider {

    companion object {
        private const val CHUNK_SIZE = 2L * 1024L * 1024L
        private const val MODEL_SET_ID = "trueread"
        private const val MODEL_SET_VERSION = 1
        private const val MODEL_VERSION = 1
    }

    internal val modelItems = listOf(
        model("svtrv2-long", "svtrv2-long.int8.onnx", 14_019_608L,
            "2DDFC0C73B235B9CAD864EBA373B01A324D893C1D2F5B7FC3E0934586834480C"),
        model("svtrv2-medium", "svtrv2-medium.int8.onnx", 14_019_608L,
            "0E8016D0E635F79486762C5EC5E331E8C3105A55350904D11F80F78C4D4E829B"),
        model("svtrv2-short", "svtrv2-short.int8.onnx", 14_019_602L,
            "13F9E98D215623842C77151B7B77C3A36618FBCD160CEC73816F411FCC648E53"),
        model("analog-ocr-long", "analog-ocr-long.int8.onnx", 14_019_813L,
            "8C27AC3AB25A4B6731031D6008C73192FE10F39D97A8079A6CCE360A48EF75B4"),
        model("analog-ocr-medium", "analog-ocr-medium.int8.onnx", 14_019_813L,
            "8C27AC3AB25A4B6731031D6008C73192FE10F39D97A8079A6CCE360A48EF75B4"),
        model("analog-ocr-short", "analog-ocr-short.int8.onnx", 14_019_813L,
            "8C27AC3AB25A4B6731031D6008C73192FE10F39D97A8079A6CCE360A48EF75B4"),
        model("dial-obb", "dial-obb.int8.onnx", 3_263_316L,
            "EDB368A17D6AA614F3F7C97311AEAC6ADB47AF3B3701EE5EE4E2794E5C07777B"),
        model("meter_classifier", "meter_classifier.int8.onnx", 4_783_145L,
            "B14FFA26FD6728319AAE85A1E1C73EFF794B51BC13172E2A0858175300B3A453", "meter-classifier"),
        model("meter_presence", "meter_presence.int8.onnx", 10_265_418L,
            "EFEF7AE49F635F1E20F02A6B8C074DB0B00D81A040EC425086410ADC7BBC0023", "meter-presence"),
        model("parameter_clf", "parameter_clf.int8.onnx", 6_227_895L,
            "6406E1108D680BCEB3B7F1199D96A164116D6049B7DB529703E05C4A48EE4C49", "parameter-clf"),
        model("spoof_clf", "spoof_clf.int8.onnx", 6_227_072L,
            "0EA41CA5818127462D2201FD659679E1DF3E844D5EF6CEE915A202813A85B0A9", "spoof-clf"),
        // The old app's meter dirty model (TFLite). Optional: the reading does not wait for it.
        model("meter_dirty", "meter_dirty.tflite", 2_090_332L,
            "E6C9A1654D4FBE3F406A21E6C20A2B7E77C039990F0BE9A9D3BE12627A54CB18")
    )

    private fun model(
        id: String,
        fileName: String,
        size: Long,
        sha256: String,
        endpoint: String = id
    ) =
        ModelManifestItem(
            modelId = id,
            fileName = fileName,
            version = MODEL_VERSION,
            size = size,
            sha256 = sha256,
            chunkSize = CHUNK_SIZE,
            objectKey = id,
            downloadUrl = "https://true-read.com/trueread/models/$endpoint/download"
        )

    override suspend fun getManifest(): ModelManifest {
        return ModelManifest(
            manifestVersion = 1,
            modelSetId = MODEL_SET_ID,
            modelSetVersion = MODEL_SET_VERSION,
            models = modelItems
        )
    }

    override suspend fun getSignedDownloadUrl(
        model: ModelManifestItem
    ): String {
        return modelItems
            .firstOrNull { it.modelId == model.modelId }
            ?.downloadUrl
            ?: throw IllegalArgumentException(
                "Unknown model: ${model.modelId}"
            )
    }
}
