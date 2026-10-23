package com.sujanix.trueread.engine.data.model

import android.content.Context
import android.content.SharedPreferences

/**
 * Durable record of what is actually installed on this device, separate from download progress.
 *
 * - installed version / sha256 / size per model, written only after a model is verified,
 *   encrypted and activated. This is the version the update check compares against, so a
 *   model is downloaded once per published version and never "again and again".
 * - failure counts per (model, version, sha256): a published file that keeps failing
 *   verification is blocked until a different version or hash is published.
 * - a generation counter bumped after every activation; the Engine runtime reloads its ONNX
 *   sessions when it changes.
 * - the list of models activated in the newest generation, with what they replaced, so the
 *   runtime can roll back if the new set fails to load.
 */
class InstalledModelStore(context: Context) {

    data class Installed(val version: Int, val sha256: String, val size: Long)

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun installed(modelId: String): Installed? {
        val raw = prefs.getString(KEY_INSTALLED + modelId, null) ?: return null
        val parts = raw.split('|')
        if (parts.size != 3) return null
        val version = parts[0].toIntOrNull() ?: return null
        val size = parts[2].toLongOrNull() ?: return null
        return Installed(version, parts[1].lowercase(), size)
    }

    fun setInstalled(modelId: String, installed: Installed?) {
        prefs.edit().apply {
            if (installed == null) remove(KEY_INSTALLED + modelId)
            else putString(KEY_INSTALLED + modelId, "${installed.version}|${installed.sha256.lowercase()}|${installed.size}")
        }.commit()
    }

    fun failures(model: ModelManifestItem): ModelUpdatePolicy.Failures {
        val raw = prefs.getString(failureKey(model), null) ?: return ModelUpdatePolicy.Failures()
        val parts = raw.split('|')
        return ModelUpdatePolicy.Failures(
            count = parts.getOrNull(0)?.toIntOrNull() ?: 0,
            lastAtMs = parts.getOrNull(1)?.toLongOrNull() ?: 0L
        )
    }

    /**
     * Counts a mismatch for this exact (version, sha256). [permanent] is for a file that
     * downloaded correctly but could not be loaded; it waits for a new version/hash.
     */
    fun recordFailure(model: ModelManifestItem, permanent: Boolean = false) {
        val previous = failures(model)
        val count = previous.count + 1
        val at = if (permanent) ModelUpdatePolicy.PERMANENT else System.currentTimeMillis()
        prefs.edit().putString(failureKey(model), "$count|$at").commit()
    }

    fun clearFailures(model: ModelManifestItem) {
        prefs.edit().remove(failureKey(model)).commit()
    }

    val generation: Long get() = prefs.getLong(KEY_GENERATION, 0L)

    /** Records a newly activated set of models and bumps the generation the runtime watches. */
    fun commitActivation(activated: List<PendingActivation>) {
        if (activated.isEmpty()) return
        val encoded = activated.joinToString(";") {
            listOf(it.modelId, it.fileName, it.previous?.version ?: "", it.previous?.sha256 ?: "", it.previous?.size ?: "")
                .joinToString("|")
        }
        prefs.edit()
            .putString(KEY_PENDING, mergePending(encoded))
            .putLong(KEY_GENERATION, generation + 1)
            .commit()
    }

    fun pendingActivations(): List<PendingActivation> =
        prefs.getString(KEY_PENDING, null).orEmpty().split(';').filter { it.isNotBlank() }.mapNotNull { entry ->
            val p = entry.split('|')
            if (p.size != 5) return@mapNotNull null
            val previous = p[2].toIntOrNull()?.let { v -> p[4].toLongOrNull()?.let { s -> Installed(v, p[3], s) } }
            PendingActivation(p[0], p[1], previous)
        }

    /** The runtime loaded the new generation successfully: keep it. */
    fun confirmPending() {
        prefs.edit().remove(KEY_PENDING).commit()
    }

    data class PendingActivation(val modelId: String, val fileName: String, val previous: Installed?)

    private fun mergePending(newEntries: String): String {
        // Keep the *oldest* "previous" for a model if it is updated twice before the runtime reloads.
        val existing = pendingActivations().associateBy { it.modelId }
        val incoming = newEntries.split(';').filter { it.isNotBlank() }
        val merged = incoming.map { entry ->
            val id = entry.substringBefore('|')
            val old = existing[id]
            if (old == null) entry
            else listOf(id, old.fileName, old.previous?.version ?: "", old.previous?.sha256 ?: "", old.previous?.size ?: "")
                .joinToString("|")
        }
        val untouched = existing.values.filter { p -> incoming.none { it.substringBefore('|') == p.modelId } }.map {
            listOf(it.modelId, it.fileName, it.previous?.version ?: "", it.previous?.sha256 ?: "", it.previous?.size ?: "")
                .joinToString("|")
        }
        return (merged + untouched).joinToString(";")
    }

    private fun failureKey(model: ModelManifestItem) =
        "$KEY_FAILURES${model.modelId}|${model.version}|${model.sha256.lowercase()}"

    companion object {
        private const val PREFS = "trueread_installed_models"
        private const val KEY_INSTALLED = "installed:"
        private const val KEY_FAILURES = "failures_v2:"
        private const val KEY_GENERATION = "generation"
        private const val KEY_PENDING = "pending_activation"
    }
}
