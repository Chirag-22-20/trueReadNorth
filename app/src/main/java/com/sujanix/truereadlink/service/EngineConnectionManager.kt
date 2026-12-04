package com.sujanix.truereadlink.service

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import com.sujanix.truereadlink.utils.AppLog as Log
import java.util.concurrent.atomic.AtomicBoolean
import com.sujanix.trueread.engine.ITrueReadEngine

/** Owns the client side of the separately installed Engine service. */
class EngineConnectionManager(
    context: Context,
    private val onStateChanged: (State) -> Unit = {}
) {
    enum class State { DISCONNECTED, CONNECTING, CONNECTED, READY }

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var engine: ITrueReadEngine? = null
    private var bindRequested = false
    private var bound = false
    private var closed = false

    @Volatile
    var state: State = State.DISCONNECTED
        private set

    private val healthCheck = Runnable { checkHealth() }
    private val reconnect = Runnable {
        if (!closed && bindRequested && engine == null && !bound) bind()
    }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            if (closed) return
            engine = ITrueReadEngine.Stub.asInterface(binder)
            if (engine == null) {
                Log.e(TAG, "Engine returned an unusable binder")
                unbind()
                scheduleReconnect()
                return
            }
            mainHandler.removeCallbacks(reconnect)
            publish(State.CONNECTED)
            checkHealth()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            if (closed) return
            engine = null
            publish(State.DISCONNECTED)
            unbind()
            scheduleReconnect()
        }

        override fun onBindingDied(name: ComponentName?) {
            if (closed) return
            engine = null
            unbind()
            publish(State.DISCONNECTED)
            scheduleReconnect()
        }

        override fun onNullBinding(name: ComponentName?) {
            if (closed) return
            engine = null
            unbind()
            publish(State.DISCONNECTED)
            Log.e(TAG, "Engine returned a null service binding")
            scheduleReconnect()
        }
    }

    fun connect() {
        if (closed) return
        bindRequested = true
        if (engine != null || bound) return
        bind()
    }

    private fun bind() {
        if (closed || !bindRequested || bound) return
        publish(State.CONNECTING)
        val intent = Intent().apply {
            component = ComponentName(ENGINE_PACKAGE, ENGINE_SERVICE)
        }
        try {
            bound = appContext.bindService(intent, connection, Context.BIND_AUTO_CREATE)
            Log.d(TAG, "bindService result=$bound")
            if (!bound) {
                publish(State.DISCONNECTED)
                scheduleReconnect()
            }
        } catch (error: Exception) {
            bound = false
            publish(State.DISCONNECTED)
            Log.e(TAG, "Unable to bind Engine service", error)
            scheduleReconnect()
        }
    }

    private fun checkHealth() {
        val currentEngine = engine ?: return
        Thread {
            val healthy = try {
                currentEngine.healthCheck() == HEALTHY_RESPONSE
            } catch (error: Exception) {
                Log.e(TAG, "Engine health check failed", error)
                false
            }
            mainHandler.post {
                if (closed || engine !== currentEngine) return@post
                if (healthy) {
                    publish(State.READY)
                    mainHandler.removeCallbacks(healthCheck)
                } else {
                    publish(State.CONNECTED)
                    mainHandler.removeCallbacks(healthCheck)
                    mainHandler.postDelayed(healthCheck, RETRY_DELAY_MS)
                }
            }
        }.start()
    }

    fun processReading(imagePath: String, callback: (String) -> Unit) {
        val currentEngine = engine
        if (currentEngine == null) {
            Log.w(TAG, "LOCAL_INFERENCE_FAILED reason=engine_disconnected")
            callback("Engine not connected")
            return
        }
        val completed = AtomicBoolean(false)
        val timeout = Runnable {
            if (completed.compareAndSet(false, true)) {
                Log.w(TAG, "LOCAL_INFERENCE_FAILED reason=timeout after ${INFERENCE_TIMEOUT_MS}ms")
                callback("ERROR|Inference timed out")
            }
        }
        mainHandler.postDelayed(timeout, INFERENCE_TIMEOUT_MS)
        Thread {
            val result = try {
                readForThisApp(currentEngine, imagePath).also {
                    Log.d(TAG, "LOCAL_INFERENCE_RESULT: $it")
                }
            } catch (error: Exception) {
                Log.e(TAG, "LOCAL_INFERENCE_FAILED image=${imagePath.substringAfterLast('/')}", error)
                "Engine call failed: ${error.message}"
            }
            mainHandler.post {
                mainHandler.removeCallbacks(timeout)
                if (completed.compareAndSet(false, true)) callback(result)
                else Log.w(TAG, "Ignoring late local inference response")
            }
        }.start()
    }

    /**
     * Installed model versions as reported by the Engine (JSON), or null when the Engine is not
     * connected or is an older build without this call. Callback runs on the main thread.
     */
    fun getModelStatus(callback: (String?) -> Unit) {
        val currentEngine = engine ?: return callback(null)
        Thread {
            val status = try {
                currentEngine.modelStatus
            } catch (error: Exception) {
                Log.w(TAG, "Engine model status unavailable", error)
                null
            }
            mainHandler.post { callback(status) }
        }.start()
    }

    private fun scheduleReconnect() {
        if (closed || !bindRequested) return
        mainHandler.removeCallbacks(reconnect)
        mainHandler.postDelayed(reconnect, RETRY_DELAY_MS)
    }

    private fun unbind() {
        if (!bound) return
        try {
            appContext.unbindService(connection)
        } catch (error: IllegalArgumentException) {
            Log.w(TAG, "Engine service was already unbound", error)
        } finally {
            bound = false
        }
    }

    private fun publish(next: State) {
        state = next
        mainHandler.post { if (!closed) onStateChanged(next) }
    }

    fun close() {
        closed = true
        bindRequested = false
        mainHandler.removeCallbacksAndMessages(null)
        engine = null
        unbind()
        state = State.DISCONNECTED
    }

    companion object {
        private const val TAG = "TrueReadEngineClient"
        private const val ENGINE_PACKAGE = "com.sujanix.trueread.engine"
        private const val ENGINE_SERVICE = "com.sujanix.trueread.engine.TrueReadEngineService"
        private const val HEALTHY_RESPONSE = "Engine is healthy"
        private const val RETRY_DELAY_MS = 1_000L
        // Must exceed the Engine's own worst case: 20 s local ONNX timeout + 8 s API fallback
        // (+ at most 2 s more for the meter dirty check, V4): 30 s.
        // At 20 s the app gave up before the Engine's API fallback could ever answer.
        private const val INFERENCE_TIMEOUT_MS = 32_000L

        /**
         * Which new_meter_processing_mode entry the Engine uses for this app: "nb" -> nbfg.
         * This is the North (NBPDCL) app, so it is always "nb".
         */
        const val ENGINE_DISCOM = "nb"

        /**
         * One reading with this app's discom:
         *  1. processReadingV5(imagePath, "nb") (AIDL call 10): discom and reading in one call;
         *  2. an Engine without V5 answers null (unknown AIDL method), e.g. the Engine build with
         *     only setDiscom (call 9): setDiscom("nb"), then the newest older reading call.
         * The discom goes with every reading: the Engine keeps it, ignores a repeat, and may have
         * been restarted (or reinstalled) since the last one. A failing setDiscom never blocks
         * the reading, which then uses the Engine's saved entry.
         */
        internal fun readForThisApp(engine: ITrueReadEngine, imagePath: String): String {
            engine.processReadingV5(imagePath, ENGINE_DISCOM)?.let { return it }
            try {
                engine.setDiscom(ENGINE_DISCOM)
            } catch (error: Exception) {
                Log.w(TAG, "Engine setDiscom($ENGINE_DISCOM) failed; reading with its saved entry", error)
            }
            return readWithNewestCall(engine, imagePath)
        }

        /**
         * Newest reading call the installed Engine has: V4 (reading + meter dirty), else V3
         * (reading + local/api), else V2. An Engine without a call answers it with null (unknown
         * AIDL method), so the next older call is tried. Chosen by asking, not by the Engine's
         * versionCode, because the Engine was renumbered to 1 on 3 Nov 2026.
         */
        internal fun readWithNewestCall(engine: ITrueReadEngine, imagePath: String): String =
            engine.processReadingV4(imagePath)
                ?: engine.processReadingV3(imagePath)
                ?: engine.processReadingV2(imagePath)
                ?: "ERROR|Engine returned no result"
    }
}
