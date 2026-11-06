package com.sujanix.trueread.engine

import android.content.Context
import android.os.SystemClock
import com.sujanix.trueread.engine.utils.AppLog as Log
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * Keeps one [EngineRuntime] (and its loaded models) for the whole Engine process.
 *
 * TrueReadLink is opened once per consumer and disconnects when it closes; Android then destroys
 * the Engine service. The runtime used to close with it, so every consumer loaded all models
 * again (about a minute). Now the runtime stays loaded after the last client leaves and is
 * freed only when no client has been connected for [IDLE_RELEASE_MS] (1 hour). Android can still
 * end the whole process earlier when the phone needs memory; the next client then loads again.
 */
internal object EngineRuntimeHolder {
    private const val TAG = "TrueReadEngineRuntime"

    /** Free the models after this long with no client (no consumer open). */
    const val IDLE_RELEASE_MS = 60L * 60L * 1000L
    private const val IDLE_CHECK_SECONDS = 60L

    private val lock = Any()
    private var runtime: EngineRuntime? = null
    /** elapsedRealtime when the last client left (counts phone sleep too); null while in use. */
    private var idleSinceMs: Long? = null

    private val timer = ScheduledThreadPoolExecutor(1) { task ->
        Thread(task, "true-read-engine-idle").apply { isDaemon = true }
    }.apply {
        scheduleWithFixedDelay({ freeIfIdle() }, IDLE_CHECK_SECONDS, IDLE_CHECK_SECONDS, TimeUnit.SECONDS)
    }

    /** The loaded runtime, or a new one (which starts loading the models). */
    fun acquire(context: Context): EngineRuntime = synchronized(lock) {
        idleSinceMs = null
        val current = runtime
        if (current != null && current.state != EngineRuntime.State.CLOSED) {
            Log.i(TAG, "ENGINE_KEEP_ALIVE reusing loaded runtime (state=${current.state}); no reload")
            return current
        }
        EngineRuntime(context.applicationContext).also {
            runtime = it
            it.start()
        }
    }

    /** The last client left: keep the models, start the idle clock. */
    fun release(released: EngineRuntime) {
        synchronized(lock) {
            if (released !== runtime) {
                released.close() // not the kept one (should not happen); do not leak it
                return
            }
            idleSinceMs = SystemClock.elapsedRealtime()
        }
        Log.i(TAG, "ENGINE_KEEP_ALIVE no client; models stay loaded for up to ${IDLE_RELEASE_MS / 60_000} min")
    }

    private fun freeIfIdle() {
        val toClose = synchronized(lock) {
            val since = idleSinceMs ?: return
            if (SystemClock.elapsedRealtime() - since < IDLE_RELEASE_MS) return
            idleSinceMs = null
            runtime.also { runtime = null }
        } ?: return
        Log.i(TAG, "ENGINE_KEEP_ALIVE no client for ${IDLE_RELEASE_MS / 60_000} min; freeing the models")
        runCatching { toClose.close() }.onFailure { Log.e(TAG, "Failed to free the Engine runtime", it) }
    }
}
