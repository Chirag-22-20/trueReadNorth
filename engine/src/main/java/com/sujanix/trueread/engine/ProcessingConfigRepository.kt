package com.sujanix.trueread.engine

import android.content.Context
import android.util.Log
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.FirebaseRemoteConfigSettings
import kotlinx.coroutines.suspendCancellableCoroutine
import java.time.LocalDate
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/** Supplies a validated, cached routing configuration without delaying readings. */
internal class ProcessingConfigRepository private constructor(context: Context) {
    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    fun current(): ProcessingConfig = ProcessingConfig(
        mode = preferences.getString(KEY_MODE, DEFAULT_MODE)
            .orEmpty()
            .lowercase()
            .takeIf { it in ProcessingMode.values().map { mode -> mode.value } }
            ?.let(ProcessingMode::from)
            ?: ProcessingMode.LOCAL,
        source = preferences.getString(KEY_SOURCE, "default").orEmpty()
    )

    /** Starts a non-blocking fetch once per day after 10:00 AM local time. */
    fun refreshIfDue() {
        if (!isDue()) return
        refresh { success ->
            if (!success) Log.w(TAG, "Remote Config refresh failed; using ${current().source} configuration")
        }
    }

    suspend fun refreshForScheduledCheck(): Boolean = suspendCancellableCoroutine { continuation ->
        refresh { success ->
            if (continuation.isActive) continuation.resumeWith(Result.success(success))
        }
    }

    private fun refresh(onComplete: (Boolean) -> Unit) {
        try {
            val remoteConfig = FirebaseRemoteConfig.getInstance()
            remoteConfig.setDefaultsAsync(
                mapOf(
                    REMOTE_MODE to DEFAULT_MODE
                )
            )
            // Pass the interval per fetch instead of changing the shared Remote Config settings,
            // which the model manifest check (15 min) uses too.
            remoteConfig.fetch(DAILY_FETCH_INTERVAL_SECONDS)
                .continueWithTask { remoteConfig.activate() }
                .addOnCompleteListener { task ->
                if (!task.isSuccessful) {
                    Log.w(TAG, "Remote Config refresh failed; using ${current().source} configuration", task.exception)
                    onComplete(false)
                    return@addOnCompleteListener
                }
                val mode = remoteConfig.getString(REMOTE_MODE).lowercase()
                    .takeIf { it in ProcessingMode.values().map { value -> value.value } }
                    ?: DEFAULT_MODE
                preferences.edit()
                    .putString(KEY_MODE, mode)
                    .putString(KEY_SOURCE, "remote")
                    .putString(KEY_LAST_FETCH_DATE, LocalDate.now().toString())
                    .apply()
                Log.i(TAG, "Remote Config refreshed for ${LocalDate.now()}; mode=$mode")
                onComplete(true)
            }
        } catch (error: Exception) {
            Log.w(TAG, "Firebase unavailable; using ${current().source} configuration", error)
            onComplete(false)
        }
    }

    private fun isDue(): Boolean =
        LocalTime.now() >= FETCH_TIME &&
            preferences.getString(KEY_LAST_FETCH_DATE, "") != LocalDate.now().toString()

    companion object {
        private const val TAG = "ProcessingConfig"
        private const val PREFERENCES = "meter_processing_config"
        private const val KEY_MODE = "mode"
        private const val KEY_SOURCE = "source"
        private const val KEY_LAST_FETCH_DATE = "last_fetch_date"
        private const val REMOTE_MODE = "meter_processing_mode"
        private const val DEFAULT_MODE = "local"
        private val FETCH_TIME: LocalTime = LocalTime.of(10, 0)
        private val DAILY_FETCH_INTERVAL_SECONDS = TimeUnit.DAYS.toSeconds(1)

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
    }
}
