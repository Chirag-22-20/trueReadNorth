package com.sujanix.truereadlink.ui.activity

import com.sujanix.truereadlink.ui.i18n.tr

import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.FirebaseRemoteConfigSettings
import com.sujanix.truereadlink.utils.AppLog as Log
import com.sujanix.truereadlink.utils.Constants.NEW_APK_URL
import com.sujanix.truereadlink.utils.DownloadHelper
import com.sujanix.truereadlink.service.ModelVersionStore
import org.json.JSONObject

/**
 * Forced app update, all from Firebase Remote Config, for the activity it belongs to
 * (MainActivity and StartActivity each have one):
 *
 *  1. reader ID -> subdivision from `mr_id` ([ReaderSubdivision])
 *  2. the subdivision's version policy from `new_sb_fg_version` (rule in AppUpdatePolicy); an
 *     older install gets the "Update Required" dialog that cannot be dismissed.
 *
 * Flow (decided 30 Oct 2026; the update rule is unchanged):
 *  1. "Checking for app updates…" with a progress bar (cannot be dismissed) while the latest
 *     values are fetched from Firebase, on every launch (TEMPORARY, see [FETCH_INTERVAL_SECONDS]).
 *  2. Fetched: decided from the fetched values (Update Required, or carry on).
 *  3. Fetch failed or took over [FETCH_TIMEOUT_SECONDS]: "Unable to get the latest version" and
 *     billing continues; the next launch checks again. A late answer is still applied.
 *
 * [onRemoteValues] receives the config for the other values each activity reads
 * (server_active, data_batch_size, mr_ids).
 */
internal class ForceUpdateChecker(
    private val activity: AppCompatActivity,
    /** `engine_version_code` of the subdivision entry, when set (MainActivity's forced Engine update). */
    private val onEngineVersion: (Int) -> Unit = {},
    private val onRemoteValues: (FirebaseRemoteConfig) -> Unit,
) {

    private var isFetchRunning = false
    private var settingsApplied = false
    private var isForcedUpdateDialogShowing = false
    private var forcedUpdateDialog: AlertDialog? = null
    private var checkingDialog: AlertDialog? = null
    private lateinit var downloadHelper: DownloadHelper
    private val handler = Handler(Looper.getMainLooper())

    private val remoteConfig: FirebaseRemoteConfig get() = FirebaseRemoteConfig.getInstance()

    /** Reader -> subdivision -> forced-update decision, from the values fetched now. */
    fun checkForReader(mrId: String?) = checkWithProgress { decideForReader(mrId, source = "fetched") }

    /** Forced-update decision for a known [subDiv], from the values fetched now. */
    fun checkSubdivision(subDiv: String) = checkWithProgress { decideForSubdivision(subDiv, source = "fetched") }

    private fun applySettingsOnce() {
        if (settingsApplied) return
        settingsApplied = true
        remoteConfig.setConfigSettingsAsync(
            FirebaseRemoteConfigSettings.Builder()
                .setMinimumFetchIntervalInSeconds(FETCH_INTERVAL_SECONDS)
                .setFetchTimeoutInSeconds(FETCH_TIMEOUT_SECONDS)
                .build()
        )
        remoteConfig.setDefaultsAsync(mapOf("new_sb_fg_version" to DEFAULT_POLICY))
    }

    /** Progress while fetching; [decide] runs with the fetched values. One fetch at a time. */
    private fun checkWithProgress(decide: () -> Unit) {
        if (isFetchRunning || activity.isFinishing || activity.isDestroyed) return
        applySettingsOnce()
        isFetchRunning = true
        var answered = false
        showChecking()
        val timeout = Runnable {
            if (answered) return@Runnable
            answered = true
            Log.e("UPDATE", "No answer from Firebase in ${FETCH_TIMEOUT_SECONDS}s; billing continues")
            hideChecking()
            showUnableToCheck()
        }
        handler.postDelayed(timeout, FETCH_TIMEOUT_SECONDS * 1000)
        Log.d("UPDATE", "Fetching the latest version from Firebase")
        // The interval is passed with the fetch (the settings above apply asynchronously).
        // Not tied to the activity's lifecycle: a result after onStop must still clear isFetchRunning.
        remoteConfig.fetch(FETCH_INTERVAL_SECONDS)
            .onSuccessTask { remoteConfig.activate() }
            .addOnCompleteListener { task ->
                isFetchRunning = false
                handler.removeCallbacks(timeout)
                val late = answered
                answered = true
                if (activity.isFinishing || activity.isDestroyed) return@addOnCompleteListener
                hideChecking()
                if (!task.isSuccessful) {
                    Log.e("UPDATE", "Remote Config fetch failed; billing continues", task.exception)
                    if (!late) showUnableToCheck()
                    return@addOnCompleteListener
                }
                if (late) Log.i("UPDATE", "Firebase answered after the timeout; applying it now")
                decide()
            }
    }

    private fun showChecking() {
        if (checkingDialog?.isShowing == true) return
        val pad = (20 * activity.resources.displayMetrics.density).toInt()
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(pad, pad, pad, pad)
            addView(ProgressBar(activity))
            addView(TextView(activity).apply {
                text = activity.tr("Checking for app updates…")
                textSize = 16f
                setPadding(pad, 0, 0, 0)
            })
        }
        checkingDialog = AlertDialog.Builder(activity)
            .setView(row)
            .setCancelable(false)
            .create()
            .also {
                it.setCanceledOnTouchOutside(false)
                it.show()
            }
    }

    private fun hideChecking() {
        runCatching { checkingDialog?.dismiss() }
        checkingDialog = null
    }

    private fun showUnableToCheck() {
        if (activity.isFinishing || activity.isDestroyed) return
        Toast.makeText(
            activity,
            activity.tr("Unable to get the latest version. You can continue billing."),
            Toast.LENGTH_LONG
        ).show()
    }

    private fun decideForReader(mrId: String?, source: String) {
        if (activity.isFinishing || activity.isDestroyed) return
        val subDiv = try {
            ReaderSubdivision.find(remoteConfig.getString("mr_id"), mrId)
        } catch (e: Exception) {
            Log.e("MR_SUBDIV", "mr_id JSON parsing error ($source values)", e)
            return
        }
        Log.d("MR_SUBDIV", "MR ID = $mrId, Subdivision = $subDiv ($source values)")
        if (subDiv.isNullOrBlank()) {
            Log.e("MR_SUBDIV", "MR ID not found in Remote Config: $mrId ($source values)")
            return
        }
        decideForSubdivision(subDiv, source)
    }

    private fun decideForSubdivision(subDiv: String, source: String) {
        if (activity.isFinishing || activity.isDestroyed) return

        if (subDiv.isBlank() || subDiv.equals("null", ignoreCase = true)) {
            Log.e("UPDATE", "Subdivision is missing. Cannot check app version.")
            return
        }

        try {
            val json = remoteConfig.getString("new_sb_fg_version").ifBlank { DEFAULT_POLICY }
            Log.d("UPDATE", "Deciding from $source values")
            when (val decision = AppUpdatePolicy.decide(json, subDiv) { getVersionCode() }) {
                AppUpdatePolicy.Decision.MissingSubdivisions,
                is AppUpdatePolicy.Decision.Invalid -> return

                is AppUpdatePolicy.Decision.MustUpdate -> {
                    showForcedUpdateDialog(
                        decision.currentVersion,
                        decision.latestVersion
                    )
                    // Keep existing model-version handling unchanged.
                    handleModelsVersionCheck(decision.entry)
                }

                is AppUpdatePolicy.Decision.UpToDate -> {
                    Log.d(
                        "UPDATE",
                        "App is up to date for ${decision.entry.optString("name").trim()}"
                    )
                    forcedUpdateDialog?.dismiss()
                    forcedUpdateDialog = null
                    isForcedUpdateDialogShowing = false
                    // Keep existing model-version handling unchanged.
                    handleModelsVersionCheck(decision.entry)
                    // Forced Engine update: only once the app itself is up to date
                    // (an outdated app shows the app's own update dialog first).
                    AppUpdatePolicy.engineVersion(decision.entry)?.let { required ->
                        Log.d("UPDATE", "engine_version_code=$required")
                        onEngineVersion(required)
                    }
                }

                AppUpdatePolicy.Decision.NotFound -> Log.e(
                    "UPDATE",
                    "No version policy found for subdivision=$subDiv"
                )
            }

            // Preserve the existing Remote Config values (server_active, batch size, mr_ids):
            // each activity handles them as before.
            onRemoteValues(remoteConfig)

        } catch (e: Exception) {
            Log.e("UPDATE", "App version check failed", e)
        }
    }




    private fun showForcedUpdateDialog(
        currentVersion: Int,
        latestVersion: Int
    ) {
        if (activity.isFinishing || activity.isDestroyed) return
        if (forcedUpdateDialog?.isShowing == true) return

        isForcedUpdateDialogShowing = true

        val dialog = AlertDialog.Builder(activity)
            .setTitle(activity.tr("Update Required"))
            .setMessage(
                activity.tr("Your installed version is %1\$d, but version %2\$d is required for your subdivision.\n\nPlease update TrueReadLink to continue.", currentVersion, latestVersion)
            )
            .setCancelable(false)
            .setPositiveButton(activity.tr("UPDATE"), null)
            .create()

        forcedUpdateDialog = dialog

        dialog.setCanceledOnTouchOutside(false)

        dialog.setOnDismissListener {
            isForcedUpdateDialogShowing = false
            if (forcedUpdateDialog === dialog) {
                forcedUpdateDialog = null
            }
        }

        dialog.show()

        // Do not allow the UPDATE button to dismiss the dialog automatically.
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            if (NEW_APK_URL.isBlank()) {
                Toast.makeText(
                    activity,
                    activity.tr("Update URL is not configured."),
                    Toast.LENGTH_LONG
                ).show()
                return@setOnClickListener
            }

            try {
                downloadHelper = DownloadHelper(activity, NEW_APK_URL)
                downloadHelper.enqueueDownload()
            } catch (e: Exception) {
                Log.e("UPDATE", "Unable to start APK download", e)

                Toast.makeText(
                    activity,
                    activity.tr("Unable to start the update. Please try again."),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }




    private fun handleModelsVersionCheck(rootObject: JSONObject) {
        val remoteModelsVersion = rootObject.optInt("models_version", -1)
        val localModelsVersion = ModelVersionStore.getLocalVersion(activity)

        Log.d("UPDATE", "models_version remote=$remoteModelsVersion local=$localModelsVersion")

        if (remoteModelsVersion > localModelsVersion) {
//            showDownloadPopup(remoteModelsVersion)
        }
    }


    private fun getVersionCode(): Int {
        return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            activity.packageManager.getPackageInfo(activity.packageName, 0).longVersionCode.toInt()
        } else {
            @Suppress("DEPRECATION")
            activity.packageManager.getPackageInfo(activity.packageName, 0).versionCode
        }
    }

    private companion object {
        const val DEFAULT_POLICY = """{"subdivisions": []}"""

        /**
         * TEMPORARY (30 Oct 2026, asked "make it instant for now"): fetch new Remote Config values
         * on every launch so a Firebase change applies on the next open. Was 3600 (1 hour).
         * To be revisited (real-time updates or a longer interval). If Firebase throttles the
         * fetches, the fetch fails: "Unable to get the latest version" and billing continues.
         */
        const val FETCH_INTERVAL_SECONDS = 0L

        /** Longest wait for Firebase before "Unable to get the latest version" (decided 30 Oct 2026). */
        const val FETCH_TIMEOUT_SECONDS = 20L
    }
}

/**
 * Reader -> subdivision from Remote Config `mr_id`:
 * {"data":[{"mr_id":123,"ofc_subdivision":"DAUD"}, ...]}. First matching entry wins (as before).
 * An entry whose mr_id is not a number (e.g. "MRCTEST") is skipped; it used to throw and stop
 * the lookup for every reader listed after it.
 */
internal object ReaderSubdivision {
    /** The reader's subdivision, or null when the reader is not listed. Throws on unreadable JSON. */
    fun find(json: String, mrId: String?): String? {
        if (mrId.isNullOrBlank()) return null
        val data = JSONObject(json).getJSONArray("data")
        for (i in 0 until data.length()) {
            val obj = data.optJSONObject(i) ?: continue
            val id = runCatching { obj.getLong("mr_id").toString() }.getOrNull() ?: continue
            if (id == mrId) return obj.optString("ofc_subdivision")
        }
        return null
    }
}
