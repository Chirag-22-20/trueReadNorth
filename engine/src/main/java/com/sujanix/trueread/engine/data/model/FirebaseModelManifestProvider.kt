package com.sujanix.trueread.engine.data.model

import com.sujanix.trueread.engine.utils.AppLog as Log
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Reads the model manifest from Firebase Remote Config key [REMOTE_MODEL_MANIFEST].
 *
 * Firebase now supplies version, downloadUrl, size and sha256 for every model. Previously only
 * version and URL were read while size/sha256 stayed hardcoded, so any new model failed
 * verification and was re-downloaded on every retry, forever.
 *
 * The fetch passes its own minimum interval instead of changing the shared Remote Config
 * settings. It shares the Remote Config instance (and so the cache) with the routing check.
 */
class FirebaseModelManifestProvider(
    private val fallback: StaticModelManifestProvider = StaticModelManifestProvider()
) : ModelManifestProvider {

    private val remoteConfig = FirebaseRemoteConfig.getInstance()

    override suspend fun getManifest(): ModelManifest {
        val defaults = fallback.getManifest()
        fetchAndActivate()
        val json = remoteConfig.getString(REMOTE_MODEL_MANIFEST)
        val result = ModelManifestParser.parse(json, defaults)
        if (result == null) {
            Log.w(TAG, "MODEL_MANIFEST source=built_in reason=remote_manifest_missing_or_invalid")
            return defaults
        }
        result.warnings.forEach { Log.w(TAG, "MODEL_MANIFEST warning: $it") }
        Log.i(
            TAG,
            "MODEL_MANIFEST source=firebase set=${result.manifest.modelSetVersion} " +
                result.manifest.models.joinToString { "${it.modelId}@v${it.version}" }
        )
        return result.manifest
    }

    override suspend fun getSignedDownloadUrl(model: ModelManifestItem): String = model.downloadUrl

    /** Fetches at most every [FETCH_INTERVAL_SECONDS]; on failure the last activated values are used. */
    private suspend fun fetchAndActivate(): Unit = suspendCancellableCoroutine { cont ->
        try {
            remoteConfig.fetch(FETCH_INTERVAL_SECONDS)
                .continueWithTask { remoteConfig.activate() }
                .addOnCompleteListener { task ->
                    if (!task.isSuccessful) Log.w(TAG, "MODEL_MANIFEST fetch_failed; using cached values", task.exception)
                    if (cont.isActive) cont.resume(Unit)
                }
        } catch (e: Exception) {
            Log.w(TAG, "MODEL_MANIFEST fetch_exception; using cached values", e)
            if (cont.isActive) cont.resume(Unit)
        }
    }

    companion object {
        private const val TAG = "FirebaseModelManifest"
        const val REMOTE_MODEL_MANIFEST = "model_manifest"

        /**
         * Same 24 h cache as the routing check (2 Dec 2026; 1 h before): a model check within 24
         * hours of the last fetch uses the copy on the phone, so the Engine reaches Firebase at
         * most once a day. A newly published model list arrives at once by real-time
         * (ProcessingConfigRepository starts a model check when model_manifest changes).
         */
        private const val FETCH_INTERVAL_SECONDS = 24L * 60L * 60L
    }
}
