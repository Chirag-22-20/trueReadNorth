package com.sujanix.trueread.engine

import android.content.Context
import com.sujanix.trueread.engine.utils.AppLog as Log
import com.google.firebase.remoteconfig.ConfigUpdate
import com.google.firebase.remoteconfig.ConfigUpdateListener
import com.google.firebase.remoteconfig.ConfigUpdateListenerRegistration
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.FirebaseRemoteConfigException
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The processing mode (api / local) from Firebase Remote Config `meter_processing_mode`.
 *
 * Readings never wait for Firebase: [current] returns the last value that was received
 * (saved on the phone), or "local" before the first successful fetch.
 *
 * The value is kept fresh three ways, so one failure never leaves a phone on an old mode:
 * 1. Real-time: while the Engine is running, Firebase pushes a change within seconds.
 * 2. On use: Engine start and every reading check whether the value is older than 15 min
 *    (non-blocking). A failed fetch is retried after 1, 2, 5, then every 15 min.
 * 3. Background: WorkManager every hour when online ([ProcessingConfigUpdateScheduler]).
 */
internal class ProcessingConfigRepository private constructor(context: Context) {
    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
    private val fetchInFlight = AtomicBoolean(false)
    private val realtimeStarted = AtomicBoolean(false)
    private var realtimeRegistration: ConfigUpdateListenerRegistration? = null

    fun current(): ProcessingConfig = ProcessingConfig(
        mode = preferences.getString(KEY_MODE, DEFAULT_MODE)
            .orEmpty()
            .lowercase()
            .let(ProcessingMode::fromOrNull)
            ?: ProcessingMode.LOCAL,
        source = preferences.getString(KEY_SOURCE, "default").orEmpty()
    )

    /** Status for logs and the app: mode, where it came from, last success, failures. */
    fun status(): String {
        val config = current()
        val lastOk = preferences.getLong(KEY_LAST_SUCCESS_AT, 0L)
        val ageMin = if (lastOk == 0L) -1 else TimeUnit.MILLISECONDS.toMinutes(System.currentTimeMillis() - lastOk)
        return "mode=${config.mode.value} source=${config.source} ageMin=$ageMin " +
            "failures=${preferences.getInt(KEY_FAILURES, 0)}"
    }

    /** Engine start: listen for pushed changes and fetch if stale. */
    fun start() {
        startRealtimeUpdates()
        refreshIfStale("start")
    }

    /** Cheap check, safe to call on every reading. Fetches in the background when due. */
    fun refreshIfStale(trigger: String) {
        if (!isDue(System.currentTimeMillis())) return
        refresh(trigger) { success ->
            if (!success) Log.w(TAG, "CONFIG_REFRESH_FAILED trigger=$trigger keeping ${status()}")
        }
    }

    /** WorkManager: forced fetch (respecting Firebase's 15 min cache). */
    suspend fun refreshForScheduledCheck(): Boolean = suspendCancellableCoroutine { continuation ->
        val started = refresh("background") { success ->
            if (continuation.isActive) continuation.resumeWith(Result.success(success))
        }
        // Another fetch is already running; it will save the result. Count this run as done.
        if (!started && continuation.isActive) continuation.resumeWith(Result.success(true))
    }

    internal fun isDue(nowMs: Long): Boolean {
        val lastSuccess = preferences.getLong(KEY_LAST_SUCCESS_AT, 0L)
        val failures = preferences.getInt(KEY_FAILURES, 0)
        if (failures == 0) return nowMs - lastSuccess >= STALE_AFTER_MS
        val lastAttempt = preferences.getLong(KEY_LAST_ATTEMPT_AT, 0L)
        return nowMs - lastAttempt >= retryDelayMs(failures)
    }

    /** Returns false if a fetch is already running. */
    private fun refresh(trigger: String, onComplete: (Boolean) -> Unit): Boolean {
        if (!fetchInFlight.compareAndSet(false, true)) return false
        preferences.edit().putLong(KEY_LAST_ATTEMPT_AT, System.currentTimeMillis()).apply()
        try {
            val remoteConfig = FirebaseRemoteConfig.getInstance()
            remoteConfig.setDefaultsAsync(mapOf(REMOTE_MODE to DEFAULT_MODE))
            // Interval passed per fetch so the shared settings (model manifest check) are untouched.
            remoteConfig.fetch(FETCH_CACHE_SECONDS)
                .continueWithTask { fetch ->
                    if (!fetch.isSuccessful) throw fetch.exception ?: IllegalStateException("fetch failed")
                    remoteConfig.activate()
                }
                .addOnCompleteListener { task ->
                    fetchInFlight.set(false)
                    if (task.isSuccessful) {
                        save(remoteConfig.getString(REMOTE_MODE), trigger)
                        onComplete(true)
                    } else {
                        recordFailure(trigger, task.exception)
                        onComplete(false)
                    }
                }
        } catch (error: Exception) {
            fetchInFlight.set(false)
            recordFailure(trigger, error)
            onComplete(false)
        }
        return true
    }

    private fun startRealtimeUpdates() {
        if (!realtimeStarted.compareAndSet(false, true)) return
        try {
            val remoteConfig = FirebaseRemoteConfig.getInstance()
            realtimeRegistration = remoteConfig.addOnConfigUpdateListener(object : ConfigUpdateListener {
                override fun onUpdate(configUpdate: ConfigUpdate) {
                    if (REMOTE_MODE !in configUpdate.updatedKeys) return
                    remoteConfig.activate().addOnCompleteListener { task ->
                        if (task.isSuccessful) save(remoteConfig.getString(REMOTE_MODE), "realtime")
                        else recordFailure("realtime", task.exception)
                    }
                }

                override fun onError(error: FirebaseRemoteConfigException) {
                    // Firebase reconnects by itself; the 15 min and hourly checks cover the gap.
                    Log.w(TAG, "CONFIG_REALTIME_ERROR code=${error.code}", error)
                }
            })
            Log.i(TAG, "CONFIG_REALTIME listening for $REMOTE_MODE")
        } catch (error: Exception) {
            realtimeStarted.set(false)
            Log.w(TAG, "CONFIG_REALTIME unavailable", error)
        }
    }

    private fun save(rawMode: String, trigger: String) {
        val previous = current().mode
        val parsed = ProcessingMode.fromOrNull(rawMode.trim().lowercase())
        if (parsed == null) {
            // A typo in Firebase must not switch phones to an unknown mode: keep the last good one.
            Log.e(TAG, "CONFIG_INVALID value='$rawMode' trigger=$trigger keeping ${previous.value}")
        }
        val mode = parsed ?: previous
        preferences.edit()
            .putString(KEY_MODE, mode.value)
            .putString(KEY_SOURCE, if (parsed != null) "remote" else current().source)
            .putLong(KEY_LAST_SUCCESS_AT, System.currentTimeMillis())
            .putInt(KEY_FAILURES, 0)
            .apply()
        if (mode != previous) Log.i(TAG, "CONFIG_MODE_CHANGED ${previous.value} -> ${mode.value} trigger=$trigger")
        else Log.i(TAG, "CONFIG_REFRESHED mode=${mode.value} trigger=$trigger")
    }

    private fun recordFailure(trigger: String, error: Exception?) {
        val failures = preferences.getInt(KEY_FAILURES, 0) + 1
        preferences.edit().putInt(KEY_FAILURES, failures).apply()
        Log.w(
            TAG,
            "CONFIG_FETCH_FAILED trigger=$trigger failures=$failures " +
                "retryInMin=${TimeUnit.MILLISECONDS.toMinutes(retryDelayMs(failures))} keeping ${current().mode.value}",
            error
        )
    }

    companion object {
        private const val TAG = "ProcessingConfig"
        private const val PREFERENCES = "meter_processing_config"
        private const val KEY_MODE = "mode"
        private const val KEY_SOURCE = "source"
        private const val KEY_LAST_SUCCESS_AT = "last_success_at"
        private const val KEY_LAST_ATTEMPT_AT = "last_attempt_at"
        private const val KEY_FAILURES = "consecutive_failures"
        private const val REMOTE_MODE = "meter_processing_mode"
        private const val DEFAULT_MODE = "local"

        /** Firebase serves its cached copy for this long; real-time updates bypass it. */
        private const val FETCH_CACHE_SECONDS = 15 * 60L
        internal val STALE_AFTER_MS = TimeUnit.MINUTES.toMillis(15)
        private val RETRY_DELAYS_MS = listOf(1L, 2L, 5L, 15L).map { TimeUnit.MINUTES.toMillis(it) }

        internal fun retryDelayMs(failures: Int): Long =
            RETRY_DELAYS_MS[(failures - 1).coerceIn(0, RETRY_DELAYS_MS.lastIndex)]

        @Volatile private var instance: ProcessingConfigRepository? = null

        fun getInstance(context: Context): ProcessingConfigRepository =
            instance ?: synchronized(this) {
                instance ?: ProcessingConfigRepository(context).also { instance = it }
            }
    }
}

internal data class ProcessingConfig(
    val mode: ProcessingMode,
    val source: String
)

internal enum class ProcessingMode(val value: String) {
    API("api"), LOCAL("local");

    companion object {
        fun from(value: String): ProcessingMode = values().first { it.value == value }
        fun fromOrNull(value: String): ProcessingMode? = values().firstOrNull { it.value == value }
    }
}
