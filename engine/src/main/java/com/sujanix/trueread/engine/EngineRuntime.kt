package com.sujanix.trueread.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import java.io.File
import java.util.concurrent.ExecutionException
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

    private var pipeline: OnnxMeterPipeline? = null
    private val processingRouter = MeterProcessingRouter(
        configRepository = ProcessingConfigRepository.getInstance(appContext),
        localProcessor = { pipeline }
    )
    private var lastMissingModels: Set<String> = emptySet()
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
    fun processReadingV2(imagePath: String): String = onRuntimeThread(requireReady = false) {
        Log.d(TAG, "processReadingV2() called: $imagePath")
        val bitmap = loadBitmapFromUri(imagePath)
            ?: return@onRuntimeThread "ERROR|Unable to decode image"
        processingRouter.process(bitmap)
    }.getOrElse { error ->
        Log.e(TAG, "ONNX reading failed", error)
        "ERROR|${error.message ?: error.javaClass.simpleName}"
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
        if (state == State.CLOSED || pipeline != null) return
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
            val initializedExecutor = OnnxMeterPipeline(appContext)
            if (state == State.CLOSED) {
                initializedExecutor.close()
                return
            }
            pipeline = initializedExecutor
            lastMissingModels = emptySet()
            state = State.READY
            Log.i(TAG, "ONNX pipeline is ready")
        } catch (error: Exception) {
            if (state == State.CLOSED) return
            initializationError = error.message ?: error.javaClass.simpleName
            state = State.FAILED
            Log.e(TAG, "ONNX pipeline initialization failed", error)
        }
    }

    private fun loadBitmapFromUri(imagePath: String): Bitmap? = try {
        appContext.contentResolver.openInputStream(Uri.parse(imagePath))?.use { input ->
            BitmapFactory.decodeStream(input)
        }
    } catch (error: Exception) {
        Log.e(TAG, "Failed to load image", error)
        null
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
    }

    companion object {
        private const val TAG = "TrueReadEngineRuntime"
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
