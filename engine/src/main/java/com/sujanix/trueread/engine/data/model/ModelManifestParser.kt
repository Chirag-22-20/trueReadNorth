package com.sujanix.trueread.engine.data.model

import com.google.gson.Gson
import com.google.gson.JsonParseException

/**
 * Parses the Firebase `model_manifest` JSON (pure, unit-tested).
 *
 * Firebase is the source of truth for each model's version, downloadUrl, size and sha256.
 * The app keeps a fixed list of the 12 model ids and file names (the 11 reading models + the
 * meter dirty model); Firebase cannot add models or
 * rename files. Each model entry is validated on its own: an invalid entry falls back to the
 * built-in default for that model only, so one typo never blocks the other ten.
 */
object ModelManifestParser {

    data class Result(val manifest: ModelManifest, val warnings: List<String>)

    private val gson = Gson()
    private val SHA256 = Regex("^[0-9a-fA-F]{64}$")

    /** Returns null when the JSON is missing or unreadable as a whole. */
    fun parse(json: String?, defaults: ModelManifest): Result? {
        if (json.isNullOrBlank()) return null
        val remote = try {
            gson.fromJson(json, RemoteManifest::class.java) ?: return null
        } catch (e: JsonParseException) {
            return null
        } catch (e: IllegalStateException) {
            return null
        }

        val warnings = mutableListOf<String>()
        val remoteById = remote.models.orEmpty().groupBy { it.modelId.orEmpty() }
        remoteById.keys.filter { id -> defaults.models.none { it.modelId == id } }
            .forEach { warnings += "unknown modelId '$it' ignored" }

        val models = defaults.models.map { default ->
            val entries = remoteById[default.modelId].orEmpty()
            if (entries.size > 1) warnings += "${default.modelId}: duplicate entries, using the first"
            val entry = entries.firstOrNull()
            if (entry == null) {
                warnings += "${default.modelId}: missing from manifest, using built-in default"
                return@map default
            }
            val problem = validate(entry)
            if (problem != null) {
                warnings += "${default.modelId}: $problem, using built-in default"
                return@map default
            }
            default.copy(
                version = entry.version!!,
                downloadUrl = entry.downloadUrl!!.trim(),
                size = entry.size!!,
                sha256 = entry.sha256!!.trim().lowercase()
            )
        }

        return Result(
            ModelManifest(
                manifestVersion = 2,
                modelSetId = defaults.modelSetId,
                modelSetVersion = remote.modelSetVersion ?: defaults.modelSetVersion,
                models = models
            ),
            warnings
        )
    }

    private fun validate(e: RemoteModel): String? = when {
        e.version == null || e.version <= 0 -> "version must be a positive integer"
        e.downloadUrl.isNullOrBlank() || !e.downloadUrl.trim().startsWith("https://") -> "downloadUrl must be https"
        e.size == null || e.size <= 0L -> "size must be the file size in bytes"
        e.sha256.isNullOrBlank() || !SHA256.matches(e.sha256.trim()) -> "sha256 must be 64 hex characters"
        else -> null
    }

    private data class RemoteManifest(
        val modelSetVersion: Int? = null,
        val models: List<RemoteModel>? = null
    )

    private data class RemoteModel(
        val modelId: String? = null,
        val version: Int? = null,
        val downloadUrl: String? = null,
        val size: Long? = null,
        val sha256: String? = null
    )
}
