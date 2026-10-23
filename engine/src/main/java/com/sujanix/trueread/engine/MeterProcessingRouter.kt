package com.sujanix.trueread.engine

import android.graphics.Bitmap
import android.util.Log
import java.math.BigDecimal
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/** Selects one processing path and allows at most one configured fallback. */
internal class MeterProcessingRouter(
    private val configRepository: ProcessingConfigRepository,
    private val localProcessor: () -> OnnxMeterPipeline?
) : AutoCloseable {
    private val localExecutor = Executors.newSingleThreadExecutor { task ->
        Thread(task, "true-read-local-inference").apply { isDaemon = true }
    }
    private val apiProcessor = ApiMeterProcessor()

    fun process(bitmap: Bitmap): String {
        val config = configRepository.current()
        Log.i(TAG, "PROCESS_ROUTE source=${config.source} mode=${config.mode.value}")
        return when (config.mode) {
            ProcessingMode.API -> apiThenLocal(bitmap)
            ProcessingMode.LOCAL -> localThenApi(bitmap)
        }
    }

    fun currentConfig(): ProcessingConfig = configRepository.current()

    private fun localThenApi(bitmap: Bitmap): String {
        val local = local(bitmap)
        if (isSuccess(local)) return local
        Log.i(TAG, "PROCESS_FALLBACK from=local to=api reason=${reason(local)}")
        return api(bitmap)
    }

    private fun apiThenLocal(bitmap: Bitmap): String {
        val api = api(bitmap)
        if (isSuccess(api)) return api
        Log.i(TAG, "PROCESS_FALLBACK from=api to=local reason=${reason(api)}")
        return local(bitmap)
    }

    private fun local(bitmap: Bitmap): String {
        val pipeline = localProcessor() ?: return "ERROR|LOCAL_NOT_READY"
        val startedAt = System.nanoTime()
        val future = localExecutor.submit<String> { pipeline.process(bitmap).toV2Contract() }
        return try {
            future.get(LOCAL_TIMEOUT_MS, TimeUnit.MILLISECONDS).also {
                Log.i(TAG, "PROCESS_RESULT path=local success=${isSuccess(it)} duration_ms=${elapsedMs(startedAt)}")
            }
        } catch (_: TimeoutException) {
            // ONNX Runtime cannot safely be interrupted mid-session. Its late result is ignored.
            Log.w(TAG, "PROCESS_RESULT path=local success=false reason=timeout duration_ms=${elapsedMs(startedAt)}")
            "ERROR|LOCAL_TIMEOUT"
        } catch (error: Exception) {
            Log.w(TAG, "PROCESS_RESULT path=local success=false reason=${error.javaClass.simpleName}")
            "ERROR|LOCAL_${error.javaClass.simpleName}"
        }
    }

    private fun api(bitmap: Bitmap): String {
        val startedAt = System.nanoTime()
        return apiProcessor.process(bitmap, API_TIMEOUT_MS).also {
            Log.i(TAG, "PROCESS_RESULT path=api success=${isSuccess(it)} duration_ms=${elapsedMs(startedAt)}")
        }
    }

    private fun isSuccess(result: String): Boolean {
        val values = result.split('|')
        return values.size == 5 && runCatching { BigDecimal(values[0]) }.isSuccess
    }

    private fun reason(result: String): String = result.substringAfter("ERROR|", "invalid_result")
    private fun elapsedMs(startedAt: Long): Long = (System.nanoTime() - startedAt) / 1_000_000

    /** Closes a replaced pipeline after any local inference already queued on it finishes. */
    fun retire(old: OnnxMeterPipeline?) {
        if (old == null) return
        try {
            localExecutor.execute { runCatching { old.close() }.onFailure { Log.w(TAG, "Old pipeline close failed", it) } }
        } catch (e: Exception) {
            runCatching { old.close() }
        }
    }

    override fun close() {
        localExecutor.shutdownNow()
    }

    companion object {
        private const val TAG = "MeterProcessingRouter"
        private const val LOCAL_TIMEOUT_MS = 20_000L
        private const val API_TIMEOUT_MS = 8_000L
    }
}
