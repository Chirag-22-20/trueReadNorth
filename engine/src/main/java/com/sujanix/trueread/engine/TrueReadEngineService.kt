package com.sujanix.trueread.engine

import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Binder
import android.os.IBinder
import android.os.Process
import com.sujanix.trueread.engine.utils.AppLog as Log
import java.util.concurrent.ConcurrentHashMap

/**
 * Android IPC boundary. Inference and model lifecycle live in [EngineRuntime].
 *
 * The service is exported so TrueReadLink can bind to it, but it used to answer *any* app on
 * the device — including opening arbitrary content URIs the Engine can read. Every call is now
 * checked: the caller must be TrueReadLink, signed with the same certificate as this Engine.
 */
class TrueReadEngineService : Service() {
    private lateinit var runtime: EngineRuntime

    /** uid -> verdict; a uid's package and signature cannot change while it is running. */
    private val callerVerdicts = ConcurrentHashMap<Int, Boolean>()

    private val binder = object : ITrueReadEngine.Stub() {
        override fun healthCheck(): String {
            enforceTrustedCaller()
            return runtime.healthCheck()
        }

        override fun processReading(imagePath: String): String {
            enforceTrustedCaller()
            return runtime.processReading(imagePath)
        }

        override fun processReadingV2(imagePath: String): String {
            enforceTrustedCaller()
            return runtime.processReadingV2(imagePath)
        }

        override fun classifyImage(imagePath: String): Boolean {
            enforceTrustedCaller()
            return runtime.classifyImage(imagePath)
        }

        override fun checkMeterDirty(imagePath: String): Boolean {
            enforceTrustedCaller()
            return runtime.checkMeterDirty(imagePath)
        }

        override fun getModelStatus(): String {
            enforceTrustedCaller()
            return runtime.modelStatus()
        }

        override fun processReadingV3(imagePath: String): String {
            enforceTrustedCaller()
            return runtime.processReadingV3(imagePath)
        }

        override fun processReadingV4(imagePath: String): String {
            enforceTrustedCaller()
            return runtime.processReadingV4(imagePath)
        }

        /** "sb" / "nb" from the app: which entry of new_meter_processing_mode to follow. */
        override fun setDiscom(discom: String?) {
            enforceTrustedCaller()
            ProcessingConfigRepository.getInstance(applicationContext).setDiscom(discom)
        }

        /** setDiscom + processReadingV4 in one call: "nb" app -> nbfg, "sb" app -> sbfg. */
        override fun processReadingV5(imagePath: String, discom: String?): String {
            enforceTrustedCaller()
            return runtime.processReadingV5(imagePath, discom)
        }
    }

    private fun enforceTrustedCaller() {
        val uid = Binder.getCallingUid()
        if (uid == Process.myUid()) return
        val trusted = callerVerdicts.getOrPut(uid) { isTrustedClient(uid) }
        if (!trusted) {
            Log.w(TAG, "Rejected Engine call from uid $uid")
            throw SecurityException("Caller is not authorised to use TrueRead Engine")
        }
    }

    private fun isTrustedClient(uid: Int): Boolean {
        val pm = packageManager
        val packages = pm.getPackagesForUid(uid).orEmpty()
        if (TRUSTED_CLIENT !in packages) return false
        // Same signing certificate as the Engine: the same developer key signs both APKs.
        return pm.checkSignatures(uid, Process.myUid()) == PackageManager.SIGNATURE_MATCH
    }

    override fun onCreate() {
        super.onCreate()
        Log.i(TAG, "Engine service created")
        // Loaded models from the previous consumer are reused (see EngineRuntimeHolder).
        runtime = EngineRuntimeHolder.acquire(applicationContext)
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
        // Not closed here: the models stay loaded for the next consumer, up to 1 hour.
        if (::runtime.isInitialized) EngineRuntimeHolder.release(runtime)
        super.onDestroy()
    }

    companion object {
        private const val TAG = "TrueReadEngineService"
        private const val TRUSTED_CLIENT = "com.sujanix.truereadlink"
    }
}
