package com.sujanix.trueread.engine.data.model

data class EngineModel(
    val id: String,
    val fileName: String
)

object EngineModelCatalog {
    val allModels: List<EngineModel> by lazy {
        StaticModelManifestProvider().modelItems.map { model ->
            EngineModel(id = model.modelId, fileName = model.fileName)
        }
    }

    fun findById(id: String): EngineModel? {
        return allModels.firstOrNull { it.id == id }
    }
}
