package com.sujanix.trueread.engine.data.model

import android.util.Log
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.FirebaseRemoteConfigSettings
import com.google.gson.Gson
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Reads the model manifest from Firebase before each model check.
 *
 * A fetch is lightweight. Model bytes are downloaded only when a model is absent or its
 * version, size, or SHA-256 differs from the verified model already installed on the device.
 */
class FirebaseModelManifestProvider(
    private val fallback: ModelManifestProvider = StaticModelManifestProvider()
) : ModelManifestProvider {

    private val remoteConfig = FirebaseRemoteConfig.getInstance()
    private val gson = Gson()

    override suspend fun getManifest(): ModelManifest {
        val fetchedManifest = fetchManifestJson()
        parseManifest(fetchedManifest)?.let { return it }

        // A failed fetch may still leave a valid, previously activated manifest in the cache.
        parseManifest(remoteConfig.getString(REMOTE_MODEL_MANIFEST))?.let { return it }

        Log.w(TAG, "MODEL_MANIFEST source=fallback reason=remote_manifest_unavailable")
        return fallback.getManifest()
    }

    override suspend fun getSignedDownloadUrl(model: ModelManifestItem): String = model.downloadUrl

    private suspend fun fetchManifestJson(): String? = suspendCancellableCoroutine { continuation ->
        try {
            remoteConfig.setConfigSettingsAsync(
                FirebaseRemoteConfigSettings.Builder()
                    // This is separate from the once-daily meter routing fetch. A model check
                    // must see a newly published forced update without waiting until tomorrow.
                    .setMinimumFetchIntervalInSeconds(0)
                    .build()
            ).addOnCompleteListener {
                remoteConfig.setDefaultsAsync(mapOf(REMOTE_MODEL_MANIFEST to ""))
                    .addOnCompleteListener {
                        remoteConfig.fetchAndActivate().addOnCompleteListener fetchComplete@{ task ->
                            if (!task.isSuccessful) {
                                Log.w(TAG, "MODEL_MANIFEST fetch_failed", task.exception)
                                if (continuation.isActive) continuation.resume(null)
                                return@fetchComplete
                            }
                            val manifest = remoteConfig.getString(REMOTE_MODEL_MANIFEST)
                            Log.i(TAG, "MODEL_MANIFEST fetch_success bytes=${manifest.length}")
                            if (continuation.isActive) continuation.resume(manifest)
                        }
                    }
            }
        } catch (error: Exception) {
            Log.w(TAG, "MODEL_MANIFEST fetch_exception", error)
            if (continuation.isActive) continuation.resume(null)
        }
    }

    private fun parseManifest(json: String?): ModelManifest? {
        if (json.isNullOrBlank()) return null
        return try {
            val remoteManifest = gson.fromJson(json, RemoteModelManifest::class.java)
            val staticProvider = StaticModelManifestProvider()
            val defaults = staticProvider.modelItems.associateBy { it.modelId }
            val updates = remoteManifest.models.associateBy { it.modelId }

            if (updates.size != defaults.size || updates.keys != defaults.keys ||
                remoteManifest.models.any { it.version <= 0 || it.downloadUrl.isBlank() }
            ) {
                Log.w(TAG, "MODEL_MANIFEST invalid_model_set")
                return null
            }

            ModelManifest(
                manifestVersion = 1,
                modelSetId = "trueread",
                modelSetVersion = remoteManifest.modelSetVersion.coerceAtLeast(1),
                models = staticProvider.modelItems.map { default ->
                    val update = updates.getValue(default.modelId)
                    default.copy(version = update.version, downloadUrl = update.downloadUrl)
                }
            )
        } catch (error: Exception) {
            Log.w(TAG, "MODEL_MANIFEST invalid_json", error)
            null
        }
    }

    companion object {
        private const val TAG = "FirebaseModelManifest"
        const val REMOTE_MODEL_MANIFEST = "model_manifest"
    }

    private data class RemoteModelManifest(
        val modelSetVersion: Int = 1,
        val models: List<RemoteModelUpdate> = emptyList()
    )

    private data class RemoteModelUpdate(
        val modelId: String = "",
        val version: Int = 0,
        val downloadUrl: String = ""
    )
}
