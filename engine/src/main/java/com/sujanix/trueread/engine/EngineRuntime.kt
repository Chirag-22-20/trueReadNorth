package com.sujanix.trueread.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.sujanix.trueread.engine.utils.AppLog as Log
import com.sujanix.trueread.engine.data.model.InstalledModelStore
import com.sujanix.trueread.engine.data.model.ModelInstaller
import com.sujanix.trueread.engine.data.model.ModelStorage
import com.sujanix.trueread.engine.data.model.StaticModelManifestProvider
import com.sujanix.trueread.engine.security.ModelCrypto
import com.sujanix.trueread.engine.security.ModelKeyManager
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/** Owns model readiness, OCR resources, and serialized inference for the service. */
internal class EngineRuntime(context: Context) : AutoCloseable {
    enum class State { WAITING_FOR_MODELS, INITIALIZING, READY, FAILED, CLOSED }

    private val appContext = context.applicationContext
    private val executor = ScheduledThreadPoolExecutor(1) { task ->
        Thread(task, "true-read-engine-runtime").apply { isDaemon = true }
    }

    @Volatile
    var state: State = State.WAITING_FOR_MODELS
        private set

    @Volatile
    private var initializationError: String? = null

    /**
     * Reading requests run here, not on [executor]: that thread loads the 11 models (about 35 s
     * on a mid-range phone after the Engine starts), and a request queued behind it waited the
     * whole time even in API mode. API mode now calls the API at once; local mode waits for the
     * models within its 20 s local budget, then falls back to the API.
     */
    private val requestExecutor = Executors.newSingleThreadExecutor { task ->
        Thread(task, "true-read-engine-request").apply { isDaemon = true }
    }

    @Volatile
    private var pipeline: OnnxMeterPipeline? = null
    private val processingRouter = MeterProcessingRouter(
        configRepository = ProcessingConfigRepository.getInstance(appContext),
        localProcessor = { pipeline },
        // Loading, or about to load (files present, first check not done yet). Missing files
        // or a failed load are not worth waiting for.
        localLoading = {
            state == State.INITIALIZING ||
                (state == State.WAITING_FOR_MODELS && lastMissingModels.isEmpty())
        }
    )
    @Volatile
    private var lastMissingModels: Set<String> = emptySet()
    private val installedStore = InstalledModelStore(appContext)
    /** Model generation the current [pipeline] was built from; reload when the store moves on. */
    @Volatile private var loadedGeneration = -1L
    private var lastInitializationAttemptAtMs = 0L

    /** Meter dirty model (optional, see [MeterDirtyClassifier]); null until it is installed. */
    @Volatile private var dirtyClassifier: MeterDirtyClassifier? = null
    /** Model generation [dirtyClassifier] was loaded from, or that failed to load (not retried). */
    @Volatile private var dirtyLoadedGeneration = -1L
    @Volatile private var dirtyFailedGeneration = -1L
    /** The dirty check runs here, next to the reading, so it does not make the reading slower. */
    private val dirtyExecutor = Executors.newSingleThreadExecutor { task ->
        Thread(task, "true-read-dirty-check").apply { isDaemon = true }
    }

    fun start() {
        if (state == State.CLOSED) return
        executor.scheduleWithFixedDelay(
            { pollAndInitialize() },
            0,
            MODEL_CHECK_INTERVAL_SECONDS,
            TimeUnit.SECONDS
        )
    }

    fun healthCheck(): String = when (state) {
        State.READY -> "Engine is healthy"
        State.FAILED -> if (canRouteToApi()) {
            "Engine is healthy"
        } else {
            "Engine initialization failed: ${initializationError ?: "unknown error"}"
        }
        State.CLOSED -> "Engine is closed"
        State.WAITING_FOR_MODELS, State.INITIALIZING -> {
            if (canRouteToApi()) {
                "Engine is healthy"
            } else {
                "Engine is initializing"
            }
        }
    }

    // Both supported routes include an Engine-managed fallback to the other route.
    private fun canRouteToApi(): Boolean = true

    fun processReading(imagePath: String): String = onRuntimeThread {
        Log.d(TAG, "processReading() called: $imagePath")
        val bitmap = loadBitmapFromUri(imagePath)
            ?: return@onRuntimeThread "ERROR|Unable to decode image"

        val modelPipeline = pipeline
            ?: return@onRuntimeThread "ERROR|Engine model is not ready"
        val result = modelPipeline.process(bitmap)
        val meterStatus = if (result.hasMeter) {
            "METER_FOUND"
        } else {
            "METER_NOT_FOUND"
        }
        Log.d(TAG, "METER RESULT: $meterStatus")

        val dirtyStatus = if (result.isClean) {
            "METER_CLEAN"
        } else {
            "METER_DIRTY"
        }
        Log.d(TAG, "DIRTY RESULT: $dirtyStatus")

        Log.d(TAG, "OCR RESULT: ${result.reading}")

        if (result.reading.isBlank() || result.reading == "NA") {
            "$meterStatus|$dirtyStatus|OCR_FAILED|No reading detected"
        } else {
            "$meterStatus|$dirtyStatus|OCR_SUCCESS|${result.reading}"
        }
    }.getOrElse { error ->
        "ERROR|${error.message ?: error.javaClass.simpleName}"
    }

    /** New five-field contract: reading|meter-type|spoof|parameter|ocr-confidence. */
    fun processReadingV2(imagePath: String): String = onRequestThread {
        Log.d(TAG, "processReadingV2() called: $imagePath state=$state")
        val bitmap = loadBitmapFromUri(imagePath)
            ?: return@onRequestThread "ERROR|Unable to decode image"
        processingRouter.process(bitmap)
    }.getOrElse { error ->
        Log.e(TAG, "ONNX reading failed", error)
        "ERROR|${error.message ?: error.javaClass.simpleName}"
    }

    /** Same reading as [processReadingV2], plus a 6th field saying which path read it: local / api. */
    fun processReadingV3(imagePath: String): String = onRequestThread {
        Log.d(TAG, "processReadingV3() called: $imagePath state=$state")
        val bitmap = loadBitmapFromUri(imagePath)
            ?: return@onRequestThread "ERROR|Unable to decode image"
        val (result, source) = processingRouter.processWithSource(bitmap)
        MeterProcessingRouter.withSource(result, source)
    }.getOrElse { error ->
        Log.e(TAG, "ONNX reading failed", error)
        "ERROR|${error.message ?: error.javaClass.simpleName}"
    }

    /**
     * [processReadingV3]'s result plus the meter dirty model's verdict for the same photo, as
     * JSON (see [ReadingV4]). The dirty model runs on every photo, whichever path (local or API)
     * reads it, and also when no reading is found.
     */
    fun processReadingV4(imagePath: String): String = onRequestThread {
        Log.d(TAG, "processReadingV4() called: $imagePath state=$state")
        val bitmap = loadBitmapFromUri(imagePath)
            ?: return@onRequestThread ReadingV4.json(
                "ERROR|Unable to decode image",
                DirtyCheck.unknown("image_not_decoded")
            )
        val dirtyFuture = startDirtyCheck(bitmap)
        val (result, source) = processingRouter.processWithSource(bitmap)
        val reading = MeterProcessingRouter.withSource(result, source)
        val dirty = awaitDirtyCheck(dirtyFuture)
        Log.i(
            DIRTY_TAG,
            "verdict=${dirty.verdict} clean=${dirty.cleanScore} dirty=${dirty.dirtyScore} " +
                "ms=${dirty.durationMs} reason='${dirty.reason}' path=$source " +
                // withSource adds the 6th field only to a successful reading.
                "reading=${if (reading.split('|').size == 6) "found" else "not_found"}"
        )
        ReadingV4.json(reading, dirty)
    }.getOrElse { error ->
        Log.e(TAG, "ONNX reading failed", error)
        ReadingV4.json(
            "ERROR|${error.message ?: error.javaClass.simpleName}",
            DirtyCheck.unknown("engine_error")
        )
    }

    private fun startDirtyCheck(bitmap: Bitmap): Future<DirtyCheck>? {
        val classifier = dirtyClassifier ?: return null
        return try {
            dirtyExecutor.submit<DirtyCheck> {
                val startedAt = System.nanoTime()
                try {
                    DirtyCheck.of(classifier.classify(bitmap), elapsedMs(startedAt))
                } catch (error: Throwable) {
                    Log.e(DIRTY_TAG, "Dirty check failed", error)
                    DirtyCheck.unknown("failed: ${error.javaClass.simpleName}", elapsedMs(startedAt))
                }
            }
        } catch (error: Exception) {
            Log.w(DIRTY_TAG, "Dirty check could not start", error)
            null
        }
    }

    private fun awaitDirtyCheck(future: Future<DirtyCheck>?): DirtyCheck {
        if (future == null) {
            return DirtyCheck.unknown(
                when {
                    MeterDirtyClassifier.installedFile(appContext) == null -> "model_not_installed"
                    dirtyFailedGeneration == installedStore.generation -> "model_failed_to_load"
                    else -> "model_loading"
                }
            )
        }
        return try {
            future.get(DIRTY_WAIT_MS, TimeUnit.MILLISECONDS)
        } catch (_: TimeoutException) {
            Log.w(DIRTY_TAG, "Dirty check took longer than ${DIRTY_WAIT_MS}ms after the reading; ignored")
            DirtyCheck.unknown("timeout")
        } catch (error: Exception) {
            DirtyCheck.unknown("failed: ${error.javaClass.simpleName}")
        }
    }

    /**
     * Loads the dirty model once it is installed, and again after a model update. Never throws:
     * this runs inside the model poll, which must keep running for the reading models.
     */
    private fun refreshDirtyModel() {
        val generation = installedStore.generation
        if (generation == dirtyLoadedGeneration || generation == dirtyFailedGeneration) return
        if (MeterDirtyClassifier.installedFile(appContext) == null) return // not downloaded yet
        try {
            val next = MeterDirtyClassifier.load(appContext, ModelCrypto(ModelKeyManager())) ?: return
            val old = dirtyClassifier
            dirtyClassifier = next
            dirtyLoadedGeneration = generation
            if (old != null) retireDirtyClassifier(old)
            Log.i(DIRTY_TAG, "Dirty model loaded (model generation $generation)")
        } catch (error: Throwable) {
            dirtyFailedGeneration = generation
            Log.e(DIRTY_TAG, "Dirty model could not be loaded; dirty check reports unknown", error)
        }
    }

    /** Closes a replaced dirty model after any check already queued on it. */
    private fun retireDirtyClassifier(old: MeterDirtyClassifier) {
        try {
            dirtyExecutor.execute { runCatching { old.close() } }
        } catch (_: Exception) {
            runCatching { old.close() }
        }
    }

    private fun elapsedMs(startedAt: Long): Long = (System.nanoTime() - startedAt) / 1_000_000

    fun classifyImage(imagePath: String): Boolean = onRuntimeThread {
        pipeline?.classifyImage(loadBitmapFromUri(imagePath) ?: return@onRuntimeThread false)
            ?: false
    }.getOrDefault(false)

    fun checkMeterDirty(imagePath: String): Boolean = onRuntimeThread {
        pipeline?.isClean(loadBitmapFromUri(imagePath) ?: return@onRuntimeThread false)
            ?: false
    }.getOrDefault(false)

    private fun pollAndInitialize() {
        if (state == State.CLOSED) return
        refreshDirtyModel()
        if (pipeline != null) {
            val generation = installedStore.generation
            if (generation != loadedGeneration) reloadPipeline(generation)
            return
        }
        if (state == State.FAILED &&
            System.currentTimeMillis() - lastInitializationAttemptAtMs < INITIALIZATION_RETRY_INTERVAL_MS
        ) return

        val missingModels = REQUIRED_MODELS.filterTo(mutableSetOf()) { modelName ->
            val modelFile = File(File(appContext.filesDir, ACTIVE_MODEL_DIRECTORY), modelName)
            !modelFile.isFile || modelFile.length() <= 0L
        }

        if (missingModels.isNotEmpty()) {
            state = State.WAITING_FOR_MODELS
            if (missingModels != lastMissingModels) {
                Log.i(TAG, "Waiting for model files: ${missingModels.joinToString()}")
                lastMissingModels = missingModels
            }
            return
        }

        state = State.INITIALIZING
        lastInitializationAttemptAtMs = System.currentTimeMillis()
        initializationError = null
        try {
            Log.i(TAG, "All ONNX model files are present; initializing ONNX pipeline")
            val generation = installedStore.generation
            val initializedExecutor = OnnxMeterPipeline(appContext)
            if (state == State.CLOSED) {
                initializedExecutor.close()
                return
            }
            pipeline = initializedExecutor
            loadedGeneration = generation
            installedStore.confirmPending()
            lastMissingModels = emptySet()
            state = State.READY
            Log.i(TAG, "ONNX pipeline is ready")
        } catch (error: Exception) {
            if (state == State.CLOSED) return
            // Newly activated models that cannot load: restore the previous files and retry now.
            if (rollbackPendingModels("initial load", error)) {
                lastInitializationAttemptAtMs = 0L
                state = State.WAITING_FOR_MODELS
                return
            }
            initializationError = error.message ?: error.javaClass.simpleName
            state = State.FAILED
            Log.e(TAG, "ONNX pipeline initialization failed", error)
        }
    }

    /**
     * Swap in a pipeline built from newly activated models. Runs on the runtime thread, so no
     * request is using the old pipeline here; a timed-out local inference that may still be
     * running is allowed to finish before the old sessions are closed.
     */
    private fun reloadPipeline(generation: Long) {
        Log.i(TAG, "MODEL_RELOAD generation $loadedGeneration -> $generation")
        try {
            val next = OnnxMeterPipeline(appContext)
            val old = pipeline
            pipeline = next
            loadedGeneration = generation
            installedStore.confirmPending()
            processingRouter.retire(old)
            Log.i(TAG, "MODEL_RELOAD_OK generation $generation is now serving")
        } catch (error: Exception) {
            // Keep serving the old in-memory sessions; put the old files back for the next start.
            rollbackPendingModels("reload", error)
            loadedGeneration = installedStore.generation
        }
    }

    /** Restores the backups of the models activated in the newest generation and blocks them. */
    private fun rollbackPendingModels(reason: String, error: Exception): Boolean {
        val pending = installedStore.pendingActivations()
        if (pending.isEmpty()) return false
        Log.e(TAG, "MODEL_ROLLBACK during $reason: ${pending.map { it.modelId }}", error)
        val installer = ModelInstaller(ModelStorage(appContext))
        val defaults = StaticModelManifestProvider().modelItems.associateBy { it.modelId }
        for (activation in pending) {
            // The dirty model is not part of the ONNX set, so it is never the reason this failed.
            if (activation.modelId == MeterDirtyClassifier.MODEL_ID) continue
            val base = defaults[activation.modelId] ?: continue
            val bad = installedStore.installed(activation.modelId)
            if (bad != null) {
                // Never download this exact published file again; a new version/hash unblocks it.
                installedStore.recordFailure(
                    base.copy(version = bad.version, sha256 = bad.sha256, size = bad.size),
                    permanent = true
                )
            }
            val previous = activation.previous
            if (previous != null && installer.rollback(base)) {
                installedStore.setInstalled(activation.modelId, previous)
                Log.w(TAG, "MODEL_ROLLBACK ${activation.modelId} restored v${previous.version}")
            } else {
                Log.e(TAG, "MODEL_ROLLBACK ${activation.modelId}: no previous file to restore")
            }
        }
        installedStore.confirmPending()
        return true
    }

    /** JSON status for the app: engine state and the installed version of every model. */
    fun modelStatus(): String {
        val storage = ModelStorage(appContext)
        val models = JSONArray()
        for (model in StaticModelManifestProvider().modelItems) {
            val installed = installedStore.installed(model.modelId)
            val file = storage.getEncryptedActiveModelFile(model)
            models.put(
                JSONObject()
                    .put("id", model.modelId)
                    .put("version", installed?.version ?: 0)
                    .put("sha256", installed?.sha256?.take(12) ?: "")
                    .put("present", file.isFile && file.length() > 0L)
            )
        }
        return JSONObject()
            .put("engineState", state.name)
            .put("generation", installedStore.generation)
            .put("loadedGeneration", loadedGeneration)
            .put("models", models)
            .toString()
    }

    private fun loadBitmapFromUri(imagePath: String): Bitmap? = try {
        appContext.contentResolver.openInputStream(Uri.parse(imagePath))?.use { input ->
            BitmapFactory.decodeStream(input)
        }
    } catch (error: Exception) {
        Log.e(TAG, "Failed to load image", error)
        null
    }

    /** Reading requests: never wait for model loading. */
    private fun <T> onRequestThread(block: () -> T): Result<T> {
        if (state == State.CLOSED) {
            return Result.failure(IllegalStateException("Engine runtime is closed"))
        }
        return try {
            Result.success(requestExecutor.submit<T> { block() }.get())
        } catch (error: ExecutionException) {
            val cause = error.cause ?: error
            Log.e(TAG, "Engine request failed", cause)
            Result.failure(cause)
        } catch (error: InterruptedException) {
            Thread.currentThread().interrupt()
            Log.w(TAG, "Engine request interrupted", error)
            Result.failure(error)
        } catch (error: Exception) {
            Log.e(TAG, "Unable to queue Engine request", error)
            Result.failure(error)
        }
    }

    private fun <T> onRuntimeThread(
        requireReady: Boolean = true,
        block: () -> T
    ): Result<T> {
        if (state == State.CLOSED) {
            return Result.failure(IllegalStateException("Engine runtime is closed"))
        }
        return try {
            Result.success(executor.submit<T> {
                if (requireReady && state != State.READY) {
                    throw IllegalStateException(healthCheck())
                }
                block()
            }.get())
        } catch (error: ExecutionException) {
            val cause = error.cause ?: error
            Log.e(TAG, "Engine request failed", cause)
            Result.failure(cause)
        } catch (error: InterruptedException) {
            Thread.currentThread().interrupt()
            Log.w(TAG, "Engine request interrupted", error)
            Result.failure(error)
        } catch (error: Exception) {
            Log.e(TAG, "Unable to queue Engine request", error)
            Result.failure(error)
        }
    }

    override fun close() {
        if (state == State.CLOSED) return
        state = State.CLOSED
        executor.execute {
            try {
                pipeline?.close()
                processingRouter.close()
            } catch (error: Exception) {
                Log.e(TAG, "Failed to close ONNX pipeline", error)
            } finally {
                pipeline = null
            }
            dirtyClassifier?.let { retireDirtyClassifier(it) }
            dirtyClassifier = null
            dirtyExecutor.shutdown()
        }
        executor.shutdown()
        requestExecutor.shutdown()
    }

    companion object {
        private const val TAG = "TrueReadEngineRuntime"
        private const val DIRTY_TAG = "METER_DIRTY"
        /** Longest wait for the dirty check after the reading itself is done. */
        private const val DIRTY_WAIT_MS = 2_000L
        private const val ACTIVE_MODEL_DIRECTORY = "trueread_models/active"
        private const val MODEL_CHECK_INTERVAL_SECONDS = 2L
        private const val INITIALIZATION_RETRY_INTERVAL_MS = 60_000L
        private val REQUIRED_MODELS = listOf(
            "svtrv2-long.int8.onnx.enc",
            "svtrv2-medium.int8.onnx.enc",
            "svtrv2-short.int8.onnx.enc",
            "analog-ocr-long.int8.onnx.enc",
            "analog-ocr-medium.int8.onnx.enc",
            "analog-ocr-short.int8.onnx.enc",
            "dial-obb.int8.onnx.enc",
            "meter_classifier.int8.onnx.enc",
            "meter_presence.int8.onnx.enc",
            "parameter_clf.int8.onnx.enc",
            "spoof_clf.int8.onnx.enc"
        )
    }
}
