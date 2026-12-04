package com.sujanix.trueread.engine

import android.content.Context
import com.sujanix.trueread.engine.utils.AppLog as Log
import com.google.firebase.remoteconfig.ConfigUpdate
import com.google.firebase.remoteconfig.ConfigUpdateListener
import com.google.firebase.remoteconfig.ConfigUpdateListenerRegistration
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.FirebaseRemoteConfigException
import com.google.gson.JsonParser
import com.sujanix.trueread.engine.data.model.FirebaseModelManifestProvider
import com.sujanix.trueread.engine.data.model.ModelUpdateScheduler
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The processing mode (api / local) from Firebase Remote Config `new_meter_processing_mode`
 * (2 Dec 2026; replaces the plain-string `meter_processing_mode`, which is no longer read).
 * One JSON value for both discoms:
 *
 *     {"nbfg": {"mode": "api"}, "sbfg": {"mode": "api"}}
 *
 * Which entry is read is told by the app (2 Dec 2026, AIDL setDiscom): "sb" -> sbfg,
 * "nb" -> nbfg (see [entryFor]). It is saved on the phone, so the background and real-time
 * updates use it too. Until an app has said, sbfg is used ([DEFAULT_ENTRY]).
 *
 * A missing key, broken JSON, no entry for the discom or an unknown mode never changes the
 * phone's mode: the last good value is kept (see [modeFromJson]).
 *
 * Readings never wait for Firebase: [current] returns the last value that was received
 * (saved on the phone), or "local" before the first successful fetch.
 *
 * Firebase is hit once every 24 hours, and on change (decided 2 Dec 2026; was 1 h / 6 h):
 * 1. On change: real-time. Firebase pushes a console change within seconds while the Engine
 *    runs, and on Engine start when the phone's copy is older than the published one. Any
 *    changed key is applied: the mode at once, a new model list starts a model check
 *    ([ModelUpdateScheduler.syncNow]).
 * 2. Every 24 hours: Engine start and every reading check whether the last fetch is 24 hours
 *    old (non-blocking), and WorkManager checks every 24 hours when online
 *    ([ProcessingConfigUpdateScheduler]). Every Engine fetch passes the same 24 h cache
 *    ([FETCH_CACHE_SECONDS]), so these never reach Firebase more than once in 24 hours.
 *    Only a failed fetch is tried again sooner: after 1, 5, 15, then every 60 min.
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
        return "mode=${config.mode.value} source=${config.source} entry=${entry()} ageMin=$ageMin " +
            "failures=${preferences.getInt(KEY_FAILURES, 0)}"
    }

    /** The new_meter_processing_mode entry this Engine follows: sbfg / nbfg. */
    fun entry(): String = preferences.getString(KEY_ENTRY, DEFAULT_ENTRY) ?: DEFAULT_ENTRY

    /**
     * The app says which discom it is ("sb" / "nb"). When that changes the entry, the mode is
     * worked out again at once from the Remote Config values already on the phone (no fetch).
     * Anything other than sb / nb is ignored.
     */
    fun setDiscom(discom: String?) {
        val newEntry = entryFor(discom)
        if (newEntry == null) {
            Log.w(TAG, "CONFIG_DISCOM_IGNORED value='$discom' keeping entry=${entry()}")
            return
        }
        val previousEntry = entry()
        if (newEntry == previousEntry) return
        preferences.edit().putString(KEY_ENTRY, newEntry).apply()
        Log.i(TAG, "CONFIG_DISCOM_CHANGED $previousEntry -> $newEntry (app sent '$discom')")
        val stored = try {
            FirebaseRemoteConfig.getInstance().getString(REMOTE_MODE)
        } catch (error: Exception) {
            Log.w(TAG, "CONFIG_DISCOM no Remote Config values yet; next fetch applies $newEntry", error)
            return
        }
        applyMode(stored, "discom_changed")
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

    /** WorkManager (every 24 h): fetches only when the last fetch is 24 hours old. */
    suspend fun refreshForScheduledCheck(): Boolean {
        if (!isDue(System.currentTimeMillis())) {
            Log.i(TAG, "CONFIG_SCHEDULED_SKIP last fetch is less than 24 h old ${status()}")
            return true
        }
        return scheduledFetch()
    }

    private suspend fun scheduledFetch(): Boolean = suspendCancellableCoroutine { continuation ->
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
            // No in-app default for the JSON key: while it is not published, the saved mode stays.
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
                    // Any change in Remote Config: Firebase has already fetched it; apply it now.
                    val keys = configUpdate.updatedKeys
                    Log.i(TAG, "CONFIG_REALTIME changed keys=$keys")
                    remoteConfig.activate().addOnCompleteListener { task ->
                        if (!task.isSuccessful) {
                            recordFailure("realtime", task.exception)
                            return@addOnCompleteListener
                        }
                        // This push was a fetch: the 24 h clock starts again.
                        if (REMOTE_MODE in keys) save(remoteConfig.getString(REMOTE_MODE), "realtime")
                        else markFetched()
                        if (FirebaseModelManifestProvider.REMOTE_MODEL_MANIFEST in keys) {
                            ModelUpdateScheduler.syncNow(appContext, "realtime")
                        }
                    }
                }

                override fun onError(error: FirebaseRemoteConfigException) {
                    // Firebase reconnects by itself; the 24 h check covers the gap.
                    Log.w(TAG, "CONFIG_REALTIME_ERROR code=${error.code}", error)
                }
            })
            Log.i(TAG, "CONFIG_REALTIME listening for any change")
        } catch (error: Exception) {
            realtimeStarted.set(false)
            Log.w(TAG, "CONFIG_REALTIME unavailable", error)
        }
    }

    /** A successful fetch / push: apply the mode and record the success. */
    private fun save(rawConfig: String, trigger: String) {
        applyMode(rawConfig, trigger)
        markFetched()
    }

    /**
     * Values were received: the next fetch is due 24 hours after Firebase last really fetched
     * from the network. A fetch answered from the 24 h cache keeps that time, so the cache never
     * pushes the next real fetch past 24 hours.
     */
    private fun markFetched() {
        val now = System.currentTimeMillis()
        val networkFetchAt = runCatching { FirebaseRemoteConfig.getInstance().info.fetchTimeMillis }
            .getOrDefault(-1L)
            .takeIf { it in 1..now } ?: now
        preferences.edit()
            .putLong(KEY_LAST_SUCCESS_AT, networkFetchAt)
            .putInt(KEY_FAILURES, 0)
            .apply()
    }

    /** Mode of this Engine's entry in [rawConfig]; an unusable value keeps the saved mode. */
    @Synchronized
    private fun applyMode(rawConfig: String, trigger: String) {
        val previous = current().mode
        val entry = entry()
        val parsed = modeFromJson(rawConfig, entry)
        if (parsed == null) {
            // Not published yet, or a typo in Firebase: never switch phones to an unknown mode,
            // keep the last good one.
            Log.e(TAG, "CONFIG_INVALID key=$REMOTE_MODE entry=$entry value='$rawConfig' trigger=$trigger keeping ${previous.value}")
            return
        }
        preferences.edit()
            .putString(KEY_MODE, parsed.value)
            .putString(KEY_SOURCE, "remote")
            .apply()
        if (parsed != previous) Log.i(TAG, "CONFIG_MODE_CHANGED ${previous.value} -> ${parsed.value} entry=$entry trigger=$trigger")
        else Log.i(TAG, "CONFIG_REFRESHED mode=${parsed.value} entry=$entry trigger=$trigger")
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
        /** JSON per discom: {"nbfg":{"mode":"api"},"sbfg":{"mode":"api"}}. */
        internal const val REMOTE_MODE = "new_meter_processing_mode"
        /** Saved entry of [REMOTE_MODE] to follow (sbfg / nbfg), set from the app's discom. */
        private const val KEY_ENTRY = "discom_entry"
        /** Before any app has sent its discom (an app older than setDiscom is the South app). */
        internal const val DEFAULT_ENTRY = "sbfg"
        /** Used only before any valid value has been received (first install). */
        private const val DEFAULT_MODE = "local"

        /** App discom -> entry of [REMOTE_MODE]: "sb" -> sbfg, "nb" -> nbfg, anything else null. */
        internal fun entryFor(discom: String?): String? = when (discom?.trim()?.lowercase()) {
            "sb" -> "sbfg"
            "nb" -> "nbfg"
            else -> null
        }

        /**
         * [entry]'s "mode" from the [REMOTE_MODE] JSON, or null when it cannot be used (blank,
         * not JSON, no such entry, no "mode", or a mode other than api / local).
         */
        internal fun modeFromJson(raw: String?, entry: String = DEFAULT_ENTRY): ProcessingMode? = try {
            JsonParser.parseString(raw.orEmpty()).takeIf { it.isJsonObject }?.asJsonObject
                ?.get(entry)?.takeIf { it.isJsonObject }?.asJsonObject
                ?.get("mode")?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString
                ?.trim()?.lowercase()
                ?.let(ProcessingMode::fromOrNull)
        } catch (_: Exception) {
            null
        }

        /**
         * Firebase serves its cached copy for this long (24 h); real-time updates bypass it.
         * Passed by every Engine fetch (mode and model list, same Remote Config instance), so
         * together they reach Firebase at most once in 24 hours.
         */
        internal const val FETCH_CACHE_SECONDS = 24 * 60 * 60L
        /** Engine start / readings fetch once the last fetch is this old. */
        internal val STALE_AFTER_MS = TimeUnit.HOURS.toMillis(24)
        private val RETRY_DELAYS_MS = listOf(1L, 5L, 15L, 60L).map { TimeUnit.MINUTES.toMillis(it) }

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
