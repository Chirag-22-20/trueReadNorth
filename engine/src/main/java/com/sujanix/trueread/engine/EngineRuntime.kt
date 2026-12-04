package com.sujanix.trueread.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import android.net.Uri
import com.sujanix.trueread.engine.utils.AppLog as Log
import com.sujanix.trueread.engine.data.model.InstalledModelStore
import com.sujanix.trueread.engine.data.model.ModelInstaller
import com.sujanix.trueread.engine.data.model.ModelStorage
import com.sujanix.trueread.engine.data.model.StaticModelManifestProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit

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
        val bitmap = readOriginalJpegOrNull(imagePath)?.let { loadBitmap(it) }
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
        val jpeg = readOriginalJpegOrNull(imagePath)
        val bitmap = jpeg?.let { loadBitmap(it) }
            ?: return@onRequestThread "ERROR|Unable to decode image"
        processingRouter.process(bitmap) { jpeg }
    }.getOrElse { error ->
        Log.e(TAG, "ONNX reading failed", error)
        "ERROR|${error.message ?: error.javaClass.simpleName}"
    }

    /** Same reading as [processReadingV2], plus a 6th field saying which path read it: local / api. */
    fun processReadingV3(imagePath: String): String = onRequestThread {
        Log.d(TAG, "processReadingV3() called: $imagePath state=$state")
        val jpeg = readOriginalJpegOrNull(imagePath)
        val bitmap = jpeg?.let { loadBitmap(it) }
            ?: return@onRequestThread "ERROR|Unable to decode image"
        val (result, source) = processingRouter.processWithSource(bitmap) { jpeg }
        MeterProcessingRouter.withSource(result, source)
    }.getOrElse { error ->
        Log.e(TAG, "ONNX reading failed", error)
        "ERROR|${error.message ?: error.javaClass.simpleName}"
    }

    /**
     * [processReadingV3]'s result plus the v5 "re-shoot" verdict for the same photo, as JSON
     * (see [ReadingV4]): the pipeline's own confidence gate on the local path, the server's
     * "Dirty" on the API path. No reading is always dirty.
     */
    fun processReadingV4(imagePath: String): String = onRequestThread {
        Log.d(TAG, "processReadingV4() called: $imagePath state=$state")
        val jpeg = readOriginalJpegOrNull(imagePath)
        val bitmap = jpeg?.let { loadBitmap(it) }
            ?: return@onRequestThread ReadingV4.json(
                "ERROR|Unable to decode image",
                DirtyCheck.unknown("image_not_decoded")
            )
        val routed = processingRouter.processRouted(bitmap) { jpeg }
        val (result, source) = routed.result to routed.source
        val reading = MeterProcessingRouter.withSource(result, source)
        // withSource adds the 6th field only to a successful reading.
        val found = reading.split('|').size == 6
        val dirty = if (found) DirtyCheck.gate(routed.dirty, source) else DirtyCheck(DirtyCheck.DIRTY, reason = "no_reading")
        Log.i(DIRTY_TAG, "verdict=${dirty.verdict} reason='${dirty.reason}' path=$source reading=${if (found) "found" else "not_found"}")
        // Per-digit confidence only goes with a reading (6 fields); never with an error / no reading.
        val digits = if (reading.split('|').size == 6) routed.digits else emptyList()
        Log.i(TAG, "DIGITS path=$source " + if (digits.isEmpty()) "none" else
            digits.joinToString(" ") { "${it.char}:${it.confidence?.let { p -> (p * 100).toInt() } ?: "-"}" })
        ReadingV4.json(reading, dirty, digits)
    }.getOrElse { error ->
        Log.e(TAG, "ONNX reading failed", error)
        ReadingV4.json(
            "ERROR|${error.message ?: error.javaClass.simpleName}",
            DirtyCheck.unknown("engine_error")
        )
    }

    /**
     * The app's discom ("nb" -> nbfg, "sb" -> sbfg) is applied first, then [processReadingV4]:
     * both on this call, so the reading cannot run before the entry is switched (setDiscom on
     * its own is one-way and may arrive after the reading call).
     */
    fun processReadingV5(imagePath: String, discom: String?): String {
        Log.d(TAG, "processReadingV5() called: discom=$discom")
        runCatching { ProcessingConfigRepository.getInstance(appContext).setDiscom(discom) }
            .onFailure { Log.w(TAG, "processReadingV5: setDiscom($discom) failed; using saved entry", it) }
        return processReadingV4(imagePath)
    }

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
            // Optional models (TFLite dirty, FP32 classifier) are not part of the required ONNX
            // set, so a reload never fails on them — do not block them on a rollback.
            if (activation.modelId in OPTIONAL_MODEL_IDS) continue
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

    /**
     * The camera JPEG, read once per request: it is decoded for local inference and, unchanged,
     * is the API upload. The URI used to be opened three times (decode, EXIF, upload).
     */
    private fun readOriginalJpegOrNull(imagePath: String): ByteArray? = try {
        appContext.contentResolver.openInputStream(Uri.parse(imagePath))?.use { it.readBytes() }
            ?: throw IllegalStateException("Unable to open camera JPEG")
    } catch (error: Exception) {
        Log.e(TAG, "Failed to read image", error)
        null
    }

    private fun loadBitmapFromUri(imagePath: String): Bitmap? = readOriginalJpegOrNull(imagePath)?.let { loadBitmap(it) }

    /**
     * Decodes the JPEG for local inference with power-of-two subsampling in the decoder so the
     * longest side stays >= [DECODE_MIN_DIM], then applies the EXIF orientation. A full decode
     * of a 48 MP photo made a 192 MB bitmap plus a second one to rotate; the pipeline shrinks to
     * 4096 px anyway. At the camera's 12 MP cap this decodes at full size, as before.
     */
    private fun loadBitmap(jpeg: ByteArray): Bitmap? = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= DECODE_MIN_DIM) sample *= 2
        val decoded = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, BitmapFactory.Options().apply { inSampleSize = sample })
        if (sample > 1) Log.i(TAG, "DECODE ${bounds.outWidth}x${bounds.outHeight} sample=$sample -> ${decoded?.width}x${decoded?.height}")
        decoded?.let { bitmap ->
            val exif = ExifInterface(ByteArrayInputStream(jpeg))
            val matrix = Matrix().apply {
                if (exif.isFlipped) postScale(-1f, 1f)
                postRotate(exif.rotationDegrees.toFloat())
            }
            if (matrix.isIdentity) bitmap else {
                Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
                    .also { if (it !== bitmap) bitmap.recycle() }
            }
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
        }
        executor.shutdown()
        requestExecutor.shutdown()
    }

    companion object {
        private const val TAG = "TrueReadEngineRuntime"
        private const val DIRTY_TAG = "METER_DIRTY"
        private const val ACTIVE_MODEL_DIRECTORY = "trueread_models/active"
        /** Decoder subsampling keeps the longest side at least this (the pipeline bound is 4096). */
        private const val DECODE_MIN_DIM = 3072
        /** Models the reading never requires: the optional FP32 classifier. */
        private val OPTIONAL_MODEL_IDS = setOf("meter_classifier_fp32")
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
