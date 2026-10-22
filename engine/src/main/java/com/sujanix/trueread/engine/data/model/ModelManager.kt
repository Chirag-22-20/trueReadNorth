
package com.sujanix.trueread.engine.data.model

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class ModelManager(
    context: Context,
    private val manifestProvider: ModelManifestProvider
) {

    companion object {
        private const val TAG = "MODEL_MANAGER"
        private const val MODEL_SET_ID = "trueread"
        private const val CHUNK_SIZE = 2L * 1024L * 1024L
        private const val MODEL_SET_VERSION = 2
        private const val MAX_PARALLEL_MODEL_DOWNLOADS = 3

        // Initial and periodic WorkManager jobs can overlap; never let two syncs
        // write to the same temporary model files at the same time.
        private val syncMutex = Mutex()

        private val REQUIRED_MODELS = setOf(
            "svtrv2-long.int8.onnx",
            "svtrv2-medium.int8.onnx",
            "svtrv2-short.int8.onnx",
            "analog-ocr-long.int8.onnx",
            "analog-ocr-medium.int8.onnx",
            "analog-ocr-short.int8.onnx",
            "dial-obb.int8.onnx",
            "meter_classifier.int8.onnx",
            "meter_presence.int8.onnx",
            "parameter_clf.int8.onnx",
            "spoof_clf.int8.onnx"
        )
    }

    private val appContext = context.applicationContext
    private val database = ModelDatabase.getInstance(appContext)
    private val dao = database.modelDao()
    private val storage = ModelStorage(appContext)
    private val installer = ModelInstaller(storage)
    private val verifier = ModelVerifier

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val downloader = ModelDownloader(client, storage)

    suspend fun syncModels(): Boolean = syncMutex.withLock {
        withContext(Dispatchers.IO) {
        try {
            Log.d(TAG, "Starting ${REQUIRED_MODELS.size}-model ONNX synchronization")

            val manifest = manifestProvider.getManifest()

            if (manifest.models.size != REQUIRED_MODELS.size) {
                Log.e(TAG, "Expected exactly ${REQUIRED_MODELS.size} ONNX models")
                return@withContext false
            }

            val names = manifest.models.map { it.fileName }
            val ids = manifest.models.map { it.modelId }

            if (names.toSet() != REQUIRED_MODELS ||
                names.size != names.toSet().size ||
                ids.size != ids.toSet().size
            ) {
                Log.e(TAG, "Manifest has missing, unexpected or duplicate models")
                return@withContext false
            }

            for (model in manifest.models) {
                if (model.size <= 0L ||
                    model.sha256.isBlank() ||
                    model.chunkSize != CHUNK_SIZE ||
                    model.downloadUrl.isBlank()
                ) {
                    Log.e(TAG, "Invalid metadata for ${model.fileName}")
                    return@withContext false
                }
            }

            val readyModelIds = mutableSetOf<String>()
            val installedByHash = mutableMapOf<String, ModelManifestItem>()
            for (model in manifest.models) {
                if (isModelAlreadyReady(model)) {
                    Log.d(TAG, "Already installed: ${model.fileName}")
                    readyModelIds += model.modelId
                    installedByHash.putIfAbsent(model.sha256.lowercase(), model)
                }
            }

            val pendingByHash = manifest.models
                .filterNot { it.modelId in readyModelIds }
                .groupBy { it.sha256.lowercase() }

            // Reuse installed bytes when the manifest contains identical models.
            for ((hash, models) in pendingByHash) {
                val installedSource = installedByHash[hash] ?: continue
                for (model in models) {
                    if (!activateFromExisting(installedSource, model)) {
                        Log.e(TAG, "Could not reuse installed model for ${model.fileName}")
                        return@withContext false
                    }
                    readyModelIds += model.modelId
                }
            }

            val groupsToDownload = pendingByHash
                .filterKeys { it !in installedByHash }
                .values
                .toList()

            // Download a bounded batch concurrently, verify every file, then
            // activate that batch sequentially. This preserves the existing
            // encryption/activation path and limits temporary plaintext files.
            for (batch in groupsToDownload.chunked(MAX_PARALLEL_MODEL_DOWNLOADS)) {
                Log.i(
                    TAG,
                    "Downloading ${batch.size} models concurrently " +
                            "(limit=$MAX_PARALLEL_MODEL_DOWNLOADS)"
                )
                val results = try {
                    coroutineScope {
                        batch.map { models ->
                            val model = models.first()
                            async {
                                model to downloadAndVerify(model)
                            }
                        }.awaitAll()
                    }
                } catch (error: Exception) {
                    batch.forEach { models ->
                        storage.getPartFile(models.first()).delete()
                    }
                    throw error
                }

                if (results.any { !it.second }) {
                    // Do not retain plaintext downloads from a partially failed
                    // batch; a retry will request those models again.
                    results.forEach { (model, success) ->
                        storage.getPartFile(model).delete()
                        if (success) {
                            val totalChunks = ((model.size + CHUNK_SIZE - 1L) / CHUNK_SIZE).toInt()
                            saveFailure(
                                model,
                                totalChunks,
                                emptySet(),
                                "Parallel download batch failed"
                            )
                        }
                    }
                    return@withContext false
                }

                for (models in batch) {
                    val source = models.first()
                    if (!activateDownloaded(source)) {
                        Log.e(TAG, "Installation failed: ${source.fileName}")
                        batch.forEach { pendingModels ->
                            storage.getPartFile(pendingModels.first()).delete()
                        }
                        return@withContext false
                    }
                    installedByHash[source.sha256.lowercase()] = source
                    readyModelIds += source.modelId

                    for (model in models.drop(1)) {
                        if (!activateFromExisting(source, model)) {
                            Log.e(TAG, "Could not reuse downloaded model for ${model.fileName}")
                            batch.forEach { pendingModels ->
                                storage.getPartFile(pendingModels.first()).delete()
                            }
                            return@withContext false
                        }
                        readyModelIds += model.modelId
                    }
                }
            }

            val allReady = manifest.models.all { isModelAlreadyReady(it) }
            Log.d(TAG, "Synchronization completed: $allReady")
            allReady
        } catch (e: Exception) {
            Log.e(TAG, "Model synchronization failed", e)
            false
        }
        }
    }

    private suspend fun isModelAlreadyReady(
        model: ModelManifestItem
    ): Boolean {
        val encryptedFile = storage.getEncryptedActiveModelFile(model)

        if (!encryptedFile.isFile || encryptedFile.length() <= 0L) {
            return false
        }

        val entity = dao.getModel(model.modelId) ?: return false

        return entity.state == ModelState.READY.name &&
                entity.version == model.version &&
                entity.expectedSize == model.size &&
                entity.sha256.equals(model.sha256, ignoreCase = true) &&
                entity.fileName == model.fileName
    }

    private suspend fun downloadAndVerify(
        model: ModelManifestItem
    ): Boolean {
        val totalChunksLong = (model.size + CHUNK_SIZE - 1L) / CHUNK_SIZE
        if (totalChunksLong <= 0L || totalChunksLong > Int.MAX_VALUE) {
            Log.e(TAG, "Invalid chunk count for ${model.fileName}")
            saveFailure(model, 0, emptySet(), "Invalid chunk count")
            return false
        }
        val totalChunks = totalChunksLong.toInt()

        val url = manifestProvider.getSignedDownloadUrl(model)

        if (url.isBlank()) {
            Log.e(TAG, "Download URL is empty for ${model.fileName}")
            saveFailure(model, totalChunks, emptySet(), "Download URL is empty")
            return false
        }
        val partFile = storage.getPartFile(model)

        // Safe initial implementation: restart incomplete downloads.
        // Do not trust persisted chunk indexes without verifying their bytes.
        if (partFile.exists() && !partFile.delete()) {
            Log.e(TAG, "Cannot delete incomplete file: ${model.fileName}")
            saveFailure(model, totalChunks, emptySet(), "Cannot delete incomplete file")
            return false
        }

        val completedChunks = mutableSetOf<Int>()

        saveState(
            model = model,
            totalChunks = totalChunks,
            completedChunks = completedChunks,
            state = ModelState.DOWNLOADING.name,
            errorMessage = null
        )

        val downloaded = downloader.downloadModel(
            model = model,
            downloadUrl = url,
            completedChunks = completedChunks
        ) { _, chunks, _, callbackTotalChunks ->
            saveState(
                model = model,
                totalChunks = callbackTotalChunks,
                completedChunks = chunks,
                state = ModelState.DOWNLOADING.name,
                errorMessage = null
            )
        }

        if (!downloaded) {
            saveFailure(model, totalChunks, completedChunks, "Download failed")
            return false
        }

        if (!verifier.verify(partFile, model.size, model.sha256)) {
            Log.e(TAG, "Size or SHA-256 verification failed: ${model.fileName}")
            partFile.delete()

            saveFailure(model, totalChunks, emptySet(), "Size or SHA-256 verification failed")
            return false
        }

        Log.i(TAG, "Downloaded and verified: ${model.fileName}")
        return true
    }

    private suspend fun activateDownloaded(model: ModelManifestItem): Boolean {
        val totalChunks = ((model.size + CHUNK_SIZE - 1L) / CHUNK_SIZE).toInt()
        if (!installer.activate(model)) {
            Log.e(TAG, "Encryption/activation failed: ${model.fileName}")
            storage.getPartFile(model).delete()
            saveFailure(model, totalChunks, emptySet(), "Encryption or activation failed")
            return false
        }

        // Do not leave the plaintext download behind.
        val partFile = storage.getPartFile(model)
        if (partFile.exists() && !partFile.delete()) {
            Log.e(TAG, "WARNING: Could not delete plaintext ${model.fileName}")
            saveFailure(model, totalChunks, emptySet(), "Could not delete plaintext download")
            return false
        }

        saveState(
            model,
            totalChunks,
            (0 until totalChunks).toSet(),
            ModelState.READY.name,
            null
        )

        Log.d(TAG, "Encrypted model activated: ${model.fileName}")
        return true
    }

    private suspend fun activateFromExisting(
        source: ModelManifestItem,
        target: ModelManifestItem
    ): Boolean {
        if (!installer.activateFromExisting(source, target)) return false
        val totalChunks = ((target.size + CHUNK_SIZE - 1L) / CHUNK_SIZE).toInt()
        saveState(
            target,
            totalChunks,
            (0 until totalChunks).toSet(),
            ModelState.READY.name,
            null
        )
        Log.i(TAG, "Reused verified identical model bytes: ${target.fileName}")
        return true
    }

    private suspend fun saveFailure(
        model: ModelManifestItem,
        totalChunks: Int,
        completedChunks: Set<Int>,
        message: String
    ) {
        saveState(
            model,
            totalChunks,
            completedChunks,
            ModelState.FAILED.name,
            message
        )
    }

    private suspend fun saveState(
        model: ModelManifestItem,
        totalChunks: Int,
        completedChunks: Set<Int>,
        state: String,
        errorMessage: String?
    ) {
        dao.insert(
            ModelEntity(
                modelId = model.modelId,
                modelSetId = MODEL_SET_ID,
                modelSetVersion = MODEL_SET_VERSION,
                version = model.version,
                fileName = model.fileName,
                expectedSize = model.size,
                sha256 = model.sha256,
                chunkSize = CHUNK_SIZE,
                totalChunks = totalChunks,
                completedChunks = completedChunks
                    .sorted()
                    .joinToString(","),
                state = state,
                objectKey = model.objectKey,
                errorMessage = errorMessage
            )
        )
    }

    fun getStorage(): ModelStorage = storage
}
