package com.sujanix.truereadlink.ui.activity

import android.os.Handler
import android.os.Looper
import com.google.android.gms.tasks.Task
import com.google.firebase.remoteconfig.ConfigUpdate
import com.google.firebase.remoteconfig.ConfigUpdateListener
import com.google.firebase.remoteconfig.ConfigUpdateListenerRegistration
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.FirebaseRemoteConfigException
import com.google.firebase.remoteconfig.FirebaseRemoteConfigSettings
import com.sujanix.truereadlink.utils.AppLog as Log

/**
 * The app's only way to fetch Remote Config. The update check runs when the app opens, on Status
 * and on Summary, and the section list at open; each used to be a network fetch. Now (30 Nov 2026):
 *  - a full fetch happens at most once a day ([INTERVAL_SECONDS]); in between, the values saved
 *    on the phone are used, and callers that ask while a fetch is running share it
 *  - a change published in Firebase reaches an open app at once through [listenForChanges]
 *    (Firebase's real-time updates: Firebase tells the app a new version is out and the SDK
 *    fetches it then, whatever the daily interval). A phone that was closed when the change was
 *    published gets it the next time a screen with a listener opens.
 */
internal object RemoteConfigFetcher {

    /** Full fetch at most once a day. */
    const val INTERVAL_SECONDS = 24L * 60L * 60L

    /** Longest wait for Firebase before "Unable to get the latest version" (decided 30 Oct 2026). */
    const val TIMEOUT_SECONDS = 20L

    private const val TAG = "REMOTE_CONFIG"

    private var settingsApplied = false
    private var running: Task<Boolean>? = null
    private val main = Handler(Looper.getMainLooper())

    @Synchronized
    private fun remoteConfig(): FirebaseRemoteConfig {
        val remoteConfig = FirebaseRemoteConfig.getInstance()
        if (!settingsApplied) {
            settingsApplied = true
            remoteConfig.setConfigSettingsAsync(
                FirebaseRemoteConfigSettings.Builder()
                    .setMinimumFetchIntervalInSeconds(INTERVAL_SECONDS)
                    .setFetchTimeoutInSeconds(TIMEOUT_SECONDS)
                    .build()
            )
        }
        return remoteConfig
    }

    @Synchronized
    fun fetchAndActivate(): Task<Boolean> {
        running?.takeIf { !it.isComplete }?.let { return it }
        val remoteConfig = remoteConfig()
        // The interval is passed with the fetch: the settings above apply asynchronously.
        return remoteConfig.fetch(INTERVAL_SECONDS)
            .onSuccessTask { remoteConfig.activate() }
            .also { running = it }
    }

    /**
     * Calls [onChanged] on the main thread with the names of the values that changed, once the
     * values published in Firebase are active. Firebase keeps the connection only while the app
     * is in the foreground. Remove the registration when the screen stops.
     */
    fun listenForChanges(onChanged: (Set<String>) -> Unit): ConfigUpdateListenerRegistration? = try {
        val remoteConfig = remoteConfig()
        remoteConfig.addOnConfigUpdateListener(object : ConfigUpdateListener {
            override fun onUpdate(configUpdate: ConfigUpdate) {
                val keys = configUpdate.updatedKeys
                Log.i(TAG, "Changed in Firebase: $keys")
                remoteConfig.activate().addOnCompleteListener { task ->
                    if (task.isSuccessful) main.post { onChanged(keys) }
                    else Log.w(TAG, "Could not apply the change from Firebase", task.exception)
                }
            }

            override fun onError(error: FirebaseRemoteConfigException) {
                // Firebase reconnects by itself; the daily fetch covers the gap.
                Log.w(TAG, "Real-time updates error code=${error.code}", error)
            }
        })
    } catch (e: Exception) {
        Log.w(TAG, "Real-time updates unavailable; the daily fetch still runs", e)
        null
    }
}
