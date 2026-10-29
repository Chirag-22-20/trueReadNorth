package com.sujanix.trueread.engine

import android.graphics.Bitmap
import com.sujanix.trueread.engine.utils.AppLog as Log
import java.math.BigDecimal
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/** Selects one processing path and allows at most one configured fallback. */
internal class MeterProcessingRouter(
    private val configRepository: ProcessingConfigRepository,
    private val localProcessor: () -> OnnxMeterPipeline?,
    /** True while the models are being loaded (worth waiting for), false if missing or failed. */
    private val localLoading: () -> Boolean = { false }
) : AutoCloseable {
    private val localExecutor = Executors.newSingleThreadExecutor { task ->
        Thread(task, "true-read-local-inference").apply { isDaemon = true }
    }
    private val apiProcessor = ApiMeterProcessor()

    private val apiHealth = PathHealth("api")
    private val localHealth = PathHealth("local")

    fun process(bitmap: Bitmap): String = processWithSource(bitmap).first

    /** The result and the path that produced it: [SOURCE_LOCAL] or [SOURCE_API]. */
    fun processWithSource(bitmap: Bitmap): Pair<String, String> {
        configRepository.refreshIfStale("reading") // background; this reading uses the saved mode
        val config = configRepository.current()
        val preferred = config.mode
        // A path that just failed several times in a row is tried second for a few minutes,
        // so every reading does not wait for it to fail again (e.g. API server down).
        val first = when {
            preferred == ProcessingMode.API && apiHealth.isTripped() -> ProcessingMode.LOCAL
            preferred == ProcessingMode.LOCAL && localHealth.isTripped() -> ProcessingMode.API
            else -> preferred
        }
        Log.i(
            TAG,
            "PROCESS_ROUTE source=${config.source} mode=${preferred.value} first=${first.value} " +
                "config[${configRepository.status()}]"
        )
        return when (first) {
            ProcessingMode.API -> apiThenLocal(bitmap)
            ProcessingMode.LOCAL -> localThenApi(bitmap)
        }
    }

    /** Consecutive failures of one path; "tripped" for [TRIP_FOR_MS] after [TRIP_AFTER] in a row. */
    private class PathHealth(private val name: String) {
        @Volatile private var consecutiveFailures = 0
        @Volatile private var trippedUntilMs = 0L

        fun isTripped(): Boolean = System.currentTimeMillis() < trippedUntilMs

        fun record(success: Boolean) {
            if (success) {
                if (consecutiveFailures > 0 || trippedUntilMs > 0) Log.i(TAG, "PATH_HEALTHY $name")
                consecutiveFailures = 0
                trippedUntilMs = 0L
                return
            }
            consecutiveFailures++
            if (consecutiveFailures >= TRIP_AFTER) {
                trippedUntilMs = System.currentTimeMillis() + TRIP_FOR_MS
                Log.w(TAG, "PATH_TRIPPED $name after $consecutiveFailures failures; tried second for ${TRIP_FOR_MS / 60_000} min")
            }
        }
    }

    fun currentConfig(): ProcessingConfig = configRepository.current()

    private fun localThenApi(bitmap: Bitmap): Pair<String, String> {
        val local = tracked(localHealth) { local(bitmap) }
        if (isSuccess(local)) return local to SOURCE_LOCAL
        Log.i(TAG, "PROCESS_FALLBACK from=local to=api reason=${reason(local)}")
        return tracked(apiHealth) { api(bitmap) } to SOURCE_API
    }

    private fun apiThenLocal(bitmap: Bitmap): Pair<String, String> {
        val api = tracked(apiHealth) { api(bitmap) }
        if (isSuccess(api)) return api to SOURCE_API
        Log.i(TAG, "PROCESS_FALLBACK from=api to=local reason=${reason(api)}")
        return tracked(localHealth) { local(bitmap) } to SOURCE_LOCAL
    }

    /**
     * Only a path that did not work counts against it (timeout, server/network error, models not
     * loaded). A photo the path read but found no number in is not the path's fault.
     */
    private inline fun tracked(health: PathHealth, block: () -> String): String =
        block().also { result -> health.record(!isPathFailure(result)) }

    private fun isPathFailure(result: String): Boolean =
        result.startsWith("ERROR|") && reason(result) !in NOT_PATH_FAILURES

    /**
     * Local models, with one 20 s budget that covers waiting for the models to finish loading
     * and the inference itself. Missing or failed models return at once (waiting cannot help).
     */
    private fun local(bitmap: Bitmap): String {
        val startedAt = System.nanoTime()
        val deadline = startedAt + TimeUnit.MILLISECONDS.toNanos(LOCAL_TIMEOUT_MS)
        var pipeline = localProcessor()
        if (pipeline == null && localLoading()) {
            Log.i(TAG, "PROCESS_WAIT local models are loading")
            while (pipeline == null && localLoading() && System.nanoTime() < deadline) {
                Thread.sleep(LOAD_POLL_MS)
                pipeline = localProcessor()
            }
        }
        if (pipeline == null) {
            val reason = if (System.nanoTime() >= deadline) "LOCAL_TIMEOUT" else "LOCAL_NOT_READY"
            Log.w(TAG, "PROCESS_RESULT path=local success=false reason=$reason duration_ms=${elapsedMs(startedAt)}")
            return "ERROR|$reason"
        }
        val remainingMs = TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime()).coerceAtLeast(1L)
        val ready = pipeline
        val future = localExecutor.submit<String> { ready.process(bitmap).toV2Contract() }
        return try {
            future.get(remainingMs, TimeUnit.MILLISECONDS).also {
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
        const val SOURCE_LOCAL = "local"
        const val SOURCE_API = "api"

        /** V3 contract: the five V2 fields + the source, only for a successful reading. */
        fun withSource(result: String, source: String): String =
            if (result.split('|').let { it.size == 5 && runCatching { BigDecimal(it[0]) }.isSuccess }) "$result|$source"
            else result
        private const val LOCAL_TIMEOUT_MS = 20_000L
        private const val LOAD_POLL_MS = 100L
        private const val API_TIMEOUT_MS = 8_000L

        /** Failures in a row before a path is tried second, and for how long. */
        private const val TRIP_AFTER = 3
        private const val TRIP_FOR_MS = 5 * 60_000L

        /** The path worked but the photo had no readable value. */
        private val NOT_PATH_FAILURES = setOf("API_NO_READING", "API_INVALID_RESPONSE")
    }
}
