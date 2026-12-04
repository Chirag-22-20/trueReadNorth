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

    fun process(bitmap: Bitmap, originalJpeg: () -> ByteArray): String = processWithSource(bitmap, originalJpeg).first

    /**
     * The result, the path that produced it, the per-character confidence when known, and the v5
     * re-shoot flag (local: the pipeline's confidence gate; API: the server's "Dirty"; null: unknown).
     */
    data class Routed(
        val result: String,
        val source: String,
        val digits: List<DigitScore> = emptyList(),
        val dirty: Boolean? = null,
    )

    /** The result and the path that produced it: [SOURCE_LOCAL] or [SOURCE_API]. */
    fun processWithSource(bitmap: Bitmap, originalJpeg: () -> ByteArray): Pair<String, String> =
        processRouted(bitmap, originalJpeg).let { it.result to it.source }

    /** Same routing as [processWithSource], plus the per-character confidence of the reading. */
    fun processRouted(bitmap: Bitmap, originalJpeg: () -> ByteArray): Routed {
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
            ProcessingMode.API -> apiThenLocal(bitmap, originalJpeg)
            ProcessingMode.LOCAL -> localThenApi(bitmap, originalJpeg)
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

    /**
     * Local first. A numeric local reading that the v5 confidence gate flags dirty (mean < 0.90 and
     * weakest character < 0.70, or an implausible read) is not accepted outright: the API gets a
     * try, and the dirty local reading is used only when the API cannot do better. Before this, any
     * numeric local result ended the routing, so a wrong-but-numeric local read blocked the API.
     */
    private fun localThenApi(bitmap: Bitmap, originalJpeg: () -> ByteArray): Routed {
        var localReading: PipelineReading? = null
        val local = tracked(localHealth) { local(bitmap) { localReading = it } }
        val localOk = isSuccess(local)
        val localDirty = localReading?.dirty
        if (localOk && localDirty != true) return Routed(local, SOURCE_LOCAL, localReading?.digits.orEmpty(), localDirty)
        Log.i(TAG, "PROCESS_FALLBACK from=local to=api reason=${if (localOk) "local_dirty" else reason(local)}")
        var apiReading: ApiMeterProcessor.ApiReading? = null
        val api = tracked(apiHealth) { api(originalJpeg) { apiReading = it } }
        if (isSuccess(api)) return Routed(api, SOURCE_API, apiReading?.digits.orEmpty(), apiReading?.dirty)
        if (localOk) {
            Log.i(TAG, "PROCESS_FALLBACK api could not improve on the dirty local reading; using local")
            return Routed(local, SOURCE_LOCAL, localReading?.digits.orEmpty(), localDirty)
        }
        return Routed(api, SOURCE_API)
    }

    private fun apiThenLocal(bitmap: Bitmap, originalJpeg: () -> ByteArray): Routed {
        var apiReading: ApiMeterProcessor.ApiReading? = null
        val api = tracked(apiHealth) { api(originalJpeg) { apiReading = it } }
        if (isSuccess(api)) return Routed(api, SOURCE_API, apiReading?.digits.orEmpty(), apiReading?.dirty)
        Log.i(TAG, "PROCESS_FALLBACK from=api to=local reason=${reason(api)}")
        var localReading: PipelineReading? = null
        val local = tracked(localHealth) { local(bitmap) { localReading = it } }
        return Routed(
            local, SOURCE_LOCAL,
            if (isSuccess(local)) localReading?.digits.orEmpty() else emptyList(),
            localReading?.dirty
        )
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
    private fun local(bitmap: Bitmap, onReading: (PipelineReading) -> Unit = {}): String {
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
        val future = localExecutor.submit<PipelineReading> { ready.process(bitmap) }
        return try {
            val reading = future.get(remainingMs, TimeUnit.MILLISECONDS)
            onReading(reading)
            reading.toV2Contract().also {
                Log.i(TAG, "PROCESS_RESULT path=local success=${isSuccess(it)} duration_ms=${elapsedMs(startedAt)}")
            }
        } catch (_: TimeoutException) {
            // Stop the run at its next kernel instead of letting it burn CPU to the end; its
            // late failure on the executor is ignored.
            runCatching { ready.cancel() }
            Log.w(TAG, "PROCESS_RESULT path=local success=false reason=timeout duration_ms=${elapsedMs(startedAt)}")
            "ERROR|LOCAL_TIMEOUT"
        } catch (error: Exception) {
            Log.w(TAG, "PROCESS_RESULT path=local success=false reason=${error.javaClass.simpleName}")
            "ERROR|LOCAL_${error.javaClass.simpleName}"
        }
    }

    private fun api(originalJpeg: () -> ByteArray, onReading: (ApiMeterProcessor.ApiReading) -> Unit = {}): String {
        val startedAt = System.nanoTime()
        val reading = try {
            apiProcessor.processDetailed(originalJpeg(), API_TIMEOUT_MS)
        } catch (error: Exception) {
            Log.w(TAG, "Original JPEG could not be read", error)
            ApiMeterProcessor.ApiReading("ERROR|API_IMAGE_READ")
        }
        onReading(reading)
        return reading.result.also {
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
