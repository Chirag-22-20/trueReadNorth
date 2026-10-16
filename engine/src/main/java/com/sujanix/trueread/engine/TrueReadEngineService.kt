package com.sujanix.trueread.engine

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.util.Log

/** Android IPC boundary. Inference and model lifecycle live in [EngineRuntime]. */
class TrueReadEngineService : Service() {
    private lateinit var runtime: EngineRuntime

    private val binder = object : ITrueReadEngine.Stub() {
        override fun healthCheck(): String = runtime.healthCheck()

        override fun processReading(imagePath: String): String =
            runtime.processReading(imagePath)

        override fun processReadingV2(imagePath: String): String =
            runtime.processReadingV2(imagePath)

        override fun classifyImage(imagePath: String): Boolean =
            runtime.classifyImage(imagePath)

        override fun checkMeterDirty(imagePath: String): Boolean =
            runtime.checkMeterDirty(imagePath)
    }

    override fun onCreate() {
        super.onCreate()
        Log.i(TAG, "Engine service created")
        runtime = EngineRuntime(applicationContext)
        runtime.start()
    }

    override fun onBind(intent: Intent?): IBinder {
        Log.i(TAG, "Client bound; ${runtime.healthCheck()}")
        return binder
    }

    override fun onUnbind(intent: Intent?): Boolean {
        Log.i(TAG, "Client unbound")
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        Log.i(TAG, "Engine service destroyed")
        if (::runtime.isInitialized) runtime.close()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "TrueReadEngineService"
    }
}
