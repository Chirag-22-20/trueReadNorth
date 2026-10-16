
package com.sujanix.trueread.engine.data.model

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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

    suspend fun syncModels(): Boolean = withContext(Dispatchers.IO) {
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

            val installedByHash = mutableMapOf<String, ModelManifestItem>()
            for (model in manifest.models) {
                if (model.size <= 0L ||
                    model.sha256.isBlank() ||
                    model.chunkSize != CHUNK_SIZE ||
                    model.downloadUrl.isBlank()
                ) {
                    Log.e(TAG, "Invalid metadata for ${model.fileName}")
                    return@withContext false
                }

                if (isModelAlreadyReady(model)) {
                    Log.d(TAG, "Already installed: ${model.fileName}")
                    installedByHash[model.sha256.lowercase()] = model
                    continue
                }

                val identicalModel = installedByHash[model.sha256.lowercase()]
                if (identicalModel != null && installer.activateFromExisting(identicalModel, model)) {
                    val totalChunks = ((model.size + CHUNK_SIZE - 1L) / CHUNK_SIZE).toInt()
                    saveState(
                        model,
                        totalChunks,
                        (0 until totalChunks).toSet(),
                        ModelState.READY.name,
                        null
                    )
                    installedByHash[model.sha256.lowercase()] = model
                    Log.i(TAG, "Reused verified identical model bytes: ${model.fileName}")
                    continue
                }

                if (!downloadAndActivate(model)) {
                    Log.e(TAG, "Installation failed: ${model.fileName}")
                    return@withContext false
                }
                installedByHash[model.sha256.lowercase()] = model
            }

            val allReady = manifest.models.all { isModelAlreadyReady(it) }
            Log.d(TAG, "Synchronization completed: $allReady")
            allReady
        } catch (e: Exception) {
            Log.e(TAG, "Model synchronization failed", e)
            false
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

    private suspend fun downloadAndActivate(
        model: ModelManifestItem
    ): Boolean {
        val url = manifestProvider.getSignedDownloadUrl(model)

        if (url.isBlank()) {
            Log.e(TAG, "Download URL is empty for ${model.fileName}")
            return false
        }

        val totalChunksLong =
            (model.size + CHUNK_SIZE - 1L) / CHUNK_SIZE

        if (totalChunksLong <= 0L || totalChunksLong > Int.MAX_VALUE) {
            Log.e(TAG, "Invalid chunk count for ${model.fileName}")
            return false
        }

        val totalChunks = totalChunksLong.toInt()
        val partFile = storage.getPartFile(model)

        // Safe initial implementation: restart incomplete downloads.
        // Do not trust persisted chunk indexes without verifying their bytes.
        if (partFile.exists() && !partFile.delete()) {
            Log.e(TAG, "Cannot delete incomplete file: ${model.fileName}")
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
            saveState(
                model,
                totalChunks,
                completedChunks,
                ModelState.FAILED.name,
                "Download failed"
            )
            return false
        }

        if (!verifier.verify(partFile, model.size, model.sha256)) {
            Log.e(TAG, "Size or SHA-256 verification failed: ${model.fileName}")
            partFile.delete()

            saveState(
                model,
                totalChunks,
                emptySet(),
                ModelState.FAILED.name,
                "Size or SHA-256 verification failed"
            )
            return false
        }

        // Installer must encrypt the verified .part file, validate the
        // encrypted result, and activate only the encrypted model.
        if (!installer.activate(model)) {
            Log.e(TAG, "Encryption/activation failed: ${model.fileName}")
            partFile.delete()

            saveState(
                model,
                totalChunks,
                emptySet(),
                ModelState.FAILED.name,
                "Encryption or activation failed"
            )
            return false
        }

        // Do not leave the plaintext download behind.
        if (partFile.exists() && !partFile.delete()) {
            Log.e(TAG, "WARNING: Could not delete plaintext ${model.fileName}")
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
