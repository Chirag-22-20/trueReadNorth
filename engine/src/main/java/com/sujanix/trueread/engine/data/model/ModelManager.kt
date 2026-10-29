package com.sujanix.trueread.engine.data.model

import android.content.Context
import com.sujanix.trueread.engine.utils.AppLog as Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Keeps the 11 ONNX models in line with the Firebase manifest.
 *
 * Each model is handled independently (see [ModelUpdatePolicy]):
 *  - downloaded only when its published version is higher than the installed one (or the
 *    local file is missing), and the installed version is recorded only after the file is
 *    verified (size + SHA-256), encrypted and activated;
 *  - a failing model never blocks the others, and keeps its previous working file;
 *  - a published file that keeps failing verification is blocked until a new version/hash;
 *  - interrupted downloads resume from the last completed 2 MB chunk.
 * Activated models are reported to the Engine runtime via [InstalledModelStore.commitActivation],
 * which reloads its ONNX sessions and rolls back if the new set fails to load.
 */
class ModelManager(
    context: Context,
    private val manifestProvider: ModelManifestProvider
) {

    data class SyncReport(
        val kept: List<String>,
        val updated: List<String>,
        /** Transient failures (network, server). Worth retrying soon. */
        val failed: List<String>,
        /** Published file rejected repeatedly; waits for a new version/hash in Firebase. */
        val blocked: List<String>,
        /** Already updated but not yet loaded by the runtime; updated again after it confirms. */
        val deferred: List<String>
    ) {
        val needsRetry: Boolean get() = failed.isNotEmpty()
        override fun toString() =
            "kept=${kept.size} updated=$updated failed=$failed blocked=$blocked deferred=$deferred"
    }

    companion object {
        private const val TAG = "MODEL_MANAGER"
        private const val MODEL_SET_ID = "trueread"
        private const val CHUNK_SIZE = 2L * 1024L * 1024L
        private const val MAX_PARALLEL_MODEL_DOWNLOADS = 3

        // Initial and periodic WorkManager jobs can overlap; never let two syncs
        // write to the same temporary model files at the same time.
        private val syncMutex = Mutex()
    }

    private enum class DownloadOutcome { OK, NETWORK_ERROR, VERIFICATION_FAILED }

    private val appContext = context.applicationContext
    private val dao = ModelDatabase.getInstance(appContext).modelDao()
    private val storage = ModelStorage(appContext)
    private val installer = ModelInstaller(storage)
    private val store = InstalledModelStore(appContext)

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val downloader = ModelDownloader(client, storage)

    suspend fun syncModels(): SyncReport = syncMutex.withLock {
        withContext(Dispatchers.IO) {
            val manifest = manifestProvider.getManifest()
            migrateLegacyRecords(manifest)

            val pendingIds = store.pendingActivations().map { it.modelId }.toSet()
            val kept = mutableListOf<String>()
            val blocked = mutableListOf<String>()
            val deferred = mutableListOf<String>()
            val toDownload = mutableListOf<ModelManifestItem>()

            for (model in manifest.models) {
                val fileValid = storage.getEncryptedActiveModelFile(model).let { it.isFile && it.length() > 0L }
                val installed = store.installed(model.modelId)
                when (ModelUpdatePolicy.decide(model, installed, fileValid, store.failures(model), System.currentTimeMillis())) {
                    ModelUpdatePolicy.Decision.KEEP -> kept += model.modelId
                    ModelUpdatePolicy.Decision.WAIT -> {
                        Log.w(TAG, "WAITING ${model.modelId} v${model.version}: published file did not match " +
                            "its size/sha256 repeatedly; retrying in 24 h or as soon as a new version is published")
                        blocked += model.modelId
                    }
                    ModelUpdatePolicy.Decision.DOWNLOAD -> {
                        // Don't overwrite the backup of a model the runtime hasn't loaded yet.
                        if (model.modelId in pendingIds && fileValid) deferred += model.modelId
                        else toDownload += model
                    }
                }
            }
            Log.i(TAG, "Plan: download=${toDownload.map { "${it.modelId}@v${it.version}" }} " +
                "keep=${kept.size} blocked=$blocked deferred=$deferred")

            val updated = mutableListOf<String>()
            val failed = mutableListOf<String>()
            val activations = mutableListOf<InstalledModelStore.PendingActivation>()

            // Identical files (e.g. the three analog OCR models) are downloaded once.
            val groups = toDownload.groupBy { it.sha256.lowercase() }.values.toList()
            for (batch in groups.chunked(MAX_PARALLEL_MODEL_DOWNLOADS)) {
                val outcomes = coroutineScope {
                    batch.map { group -> async { group to downloadAndVerify(group.first()) } }.awaitAll()
                }
                for ((group, outcome) in outcomes) {
                    val source = group.first()
                    when (outcome) {
                        DownloadOutcome.NETWORK_ERROR -> failed += group.map { it.modelId }
                        DownloadOutcome.VERIFICATION_FAILED -> {
                            group.forEach { store.recordFailure(it) }
                            failed += group.map { it.modelId }
                        }
                        DownloadOutcome.OK -> {
                            val previous = store.installed(source.modelId)
                            if (!activateDownloaded(source)) {
                                group.forEach { store.recordFailure(it) }
                                failed += group.map { it.modelId }
                                continue
                            }
                            activations += InstalledModelStore.PendingActivation(source.modelId, source.fileName, previous)
                            updated += source.modelId
                            for (copy in group.drop(1)) {
                                val prev = store.installed(copy.modelId)
                                if (activateFromExisting(source, copy)) {
                                    activations += InstalledModelStore.PendingActivation(copy.modelId, copy.fileName, prev)
                                    updated += copy.modelId
                                } else {
                                    failed += copy.modelId
                                }
                            }
                        }
                    }
                }
            }

            store.commitActivation(activations)
            SyncReport(kept, updated, failed, blocked, deferred).also { Log.i(TAG, "Sync result: $it") }
        }
    }

    /**
     * Devices that installed models before this version only have the Room record. Adopt a
     * READY record whose file still exists so nothing is downloaded again after the upgrade.
     */
    private suspend fun migrateLegacyRecords(manifest: ModelManifest) {
        for (model in manifest.models) {
            if (store.installed(model.modelId) != null) continue
            val entity = dao.getModel(model.modelId) ?: continue
            val file = storage.getEncryptedActiveModelFile(model)
            if (entity.state == ModelState.READY.name && entity.fileName == model.fileName &&
                file.isFile && file.length() > 0L
            ) {
                store.setInstalled(
                    model.modelId,
                    InstalledModelStore.Installed(entity.version, entity.sha256, entity.expectedSize)
                )
                Log.i(TAG, "Adopted existing install ${model.modelId}@v${entity.version}")
            }
        }
    }

    private suspend fun downloadAndVerify(model: ModelManifestItem): DownloadOutcome {
        val totalChunksLong = (model.size + CHUNK_SIZE - 1L) / CHUNK_SIZE
        if (totalChunksLong <= 0L || totalChunksLong > Int.MAX_VALUE) {
            saveState(model, 0, emptySet(), ModelState.FAILED, "Invalid size")
            return DownloadOutcome.VERIFICATION_FAILED
        }
        val totalChunks = totalChunksLong.toInt()
        val url = withVersionParam(manifestProvider.getSignedDownloadUrl(model), model.version)
        if (url.isBlank()) {
            saveState(model, totalChunks, emptySet(), ModelState.FAILED, "Download URL is empty")
            return DownloadOutcome.VERIFICATION_FAILED
        }

        val partFile = storage.getPartFile(model)
        val previous = dao.getModel(model.modelId)
        val resume = previous != null &&
            (previous.state == ModelState.DOWNLOADING.name || previous.state == ModelState.FAILED.name) &&
            previous.version == model.version &&
            previous.sha256.equals(model.sha256, ignoreCase = true) &&
            previous.expectedSize == model.size &&
            partFile.isFile && partFile.length() == model.size
        val completedChunks: MutableSet<Int> =
            if (resume) previous!!.completedChunks.split(',').mapNotNull { it.toIntOrNull() }
                .filter { it in 0 until totalChunks }.toMutableSet()
            else mutableSetOf()
        if (resume) Log.i(TAG, "Resuming ${model.fileName}: ${completedChunks.size}/$totalChunks chunks done")

        saveState(model, totalChunks, completedChunks, ModelState.DOWNLOADING, null)
        val downloaded = downloader.downloadModel(
            model = model,
            downloadUrl = url,
            completedChunks = completedChunks,
            resume = resume
        ) { _, chunks, _, callbackTotalChunks ->
            saveState(model, callbackTotalChunks, chunks, ModelState.DOWNLOADING, null)
        }
        if (!downloaded) {
            // Keep the partial file and chunk list so the next attempt resumes.
            saveState(model, totalChunks, completedChunks, ModelState.FAILED, "Download interrupted")
            return DownloadOutcome.NETWORK_ERROR
        }

        if (!ModelVerifier.verify(partFile, model.size, model.sha256)) {
            partFile.delete()
            saveState(model, totalChunks, emptySet(), ModelState.FAILED, "Size or SHA-256 verification failed")
            Log.e(TAG, "Verification failed: ${model.fileName} v${model.version} (resumed=$resume)")
            // A resumed file may have a stale chunk: retry once from scratch before blaming the file.
            return if (resume) DownloadOutcome.NETWORK_ERROR else DownloadOutcome.VERIFICATION_FAILED
        }
        Log.i(TAG, "Downloaded and verified: ${model.fileName} v${model.version}")
        return DownloadOutcome.OK
    }

    private suspend fun activateDownloaded(model: ModelManifestItem): Boolean {
        val totalChunks = ((model.size + CHUNK_SIZE - 1L) / CHUNK_SIZE).toInt()
        if (!installer.activate(model)) {
            storage.getPartFile(model).delete()
            saveState(model, totalChunks, emptySet(), ModelState.FAILED, "Encryption or activation failed")
            return false
        }
        storage.getPartFile(model).delete() // never leave plaintext behind
        markInstalled(model, totalChunks)
        Log.i(TAG, "Activated ${model.fileName} v${model.version}")
        return true
    }

    private suspend fun activateFromExisting(source: ModelManifestItem, target: ModelManifestItem): Boolean {
        if (!installer.activateFromExisting(source, target)) return false
        markInstalled(target, ((target.size + CHUNK_SIZE - 1L) / CHUNK_SIZE).toInt())
        Log.i(TAG, "Activated ${target.fileName} v${target.version} (identical to ${source.fileName})")
        return true
    }

    private suspend fun markInstalled(model: ModelManifestItem, totalChunks: Int) {
        store.setInstalled(model.modelId, InstalledModelStore.Installed(model.version, model.sha256, model.size))
        store.clearFailures(model)
        saveState(model, totalChunks, (0 until totalChunks).toSet(), ModelState.READY, null)
    }

    private suspend fun saveState(
        model: ModelManifestItem,
        totalChunks: Int,
        completedChunks: Set<Int>,
        state: ModelState,
        errorMessage: String?
    ) {
        dao.insert(
            ModelEntity(
                modelId = model.modelId,
                modelSetId = MODEL_SET_ID,
                modelSetVersion = 0,
                version = model.version,
                fileName = model.fileName,
                expectedSize = model.size,
                sha256 = model.sha256,
                chunkSize = CHUNK_SIZE,
                totalChunks = totalChunks,
                completedChunks = completedChunks.sorted().joinToString(","),
                state = state.name,
                objectKey = model.objectKey,
                errorMessage = errorMessage
            )
        )
    }

    /**
     * Download links are fixed (the file behind them is overwritten on release). Adding the
     * version makes each release a distinct URL for any HTTP cache in between; the server
     * ignores the parameter.
     */
    private fun withVersionParam(url: String, version: Int): String {
        if (url.isBlank()) return url
        val separator = if ('?' in url) '&' else '?'
        return "$url${separator}v=$version"
    }

    fun getStorage(): ModelStorage = storage
}
