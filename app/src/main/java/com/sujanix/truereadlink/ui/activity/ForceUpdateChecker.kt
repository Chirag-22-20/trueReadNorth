package com.sujanix.truereadlink.ui.activity

import com.sujanix.truereadlink.ui.i18n.tr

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
 *  1. [checkForReader]: reader ID -> subdivision from `mr_id`
 *  2. [checkSubdivision]: the subdivision's version policy from `new_sb_fg_version`
 *     (rule in AppUpdatePolicy); an older install gets the "Update Required" dialog that
 *     cannot be dismissed.
 *
 * Moved out of MainActivity unchanged so StartActivity and the screens can use the same check.
 * [onRemoteValues] receives the fetched config for the other values each activity reads
 * (server_active, data_batch_size, mr_ids).
 */
internal class ForceUpdateChecker(
    private val activity: AppCompatActivity,
    /** `engine_version_code` of the subdivision entry, when set (MainActivity's forced Engine update). */
    private val onEngineVersion: (Int) -> Unit = {},
    private val onRemoteValues: (FirebaseRemoteConfig) -> Unit,
) {

    private var isAppUpdateCheckRunning = false
    private var isForcedUpdateDialogShowing = false
    private var forcedUpdateDialog: AlertDialog? = null
    private lateinit var downloadHelper: DownloadHelper

    /** Reader -> subdivision from Remote Config `mr_id`, then the forced-update check. */
    fun checkForReader(mrId: String?) {

        val remoteConfig = FirebaseRemoteConfig.getInstance()

        remoteConfig.fetchAndActivate()
            .addOnCompleteListener { task ->

                if (!task.isSuccessful) {
                    Log.e("MR_SUBDIV", "Remote Config fetch failed")
                    return@addOnCompleteListener
                }

                try {
                    val json = remoteConfig.getString("mr_id")

                    Log.d("MR_SUBDIV", "Remote Config JSON fetched")

                    val rootObject = JSONObject(json)

                    val dataArray = rootObject.getJSONArray("data")

                    for (i in 0 until dataArray.length()) {

                        val obj = dataArray.getJSONObject(i)

                        val firebaseMrId = obj.getLong("mr_id").toString()

                        if (firebaseMrId == mrId) {

                            val subDiv = obj.optString("ofc_subdivision")

                            Log.d("MR_SUBDIV", "MR ID = $mrId")
                            Log.d("MR_SUBDIV", "Subdivision = $subDiv")

                            if (subDiv.isNotBlank()) {
                                checkSubdivision(subDiv)
                            }

                            return@addOnCompleteListener
                        }
                    }

                    Log.e(
                        "MR_SUBDIV",
                        "MR ID not found in Remote Config: $mrId"
                    )

                } catch (e: Exception) {

                    Log.e(
                        "MR_SUBDIV",
                        "JSON parsing error",
                        e
                    )
                }
            }
    }

    /** Forced-update check for [subDiv] (Remote Config `new_sb_fg_version`, see AppUpdatePolicy). */
    fun checkSubdivision(subDiv: String) {
        if (isAppUpdateCheckRunning || activity.isFinishing || activity.isDestroyed) return

        if (subDiv.isBlank() || subDiv.equals("null", ignoreCase = true)) {
            Log.e("UPDATE", "Subdivision is missing. Cannot check app version.")
            return
        }

        isAppUpdateCheckRunning = true

        val remoteConfig = FirebaseRemoteConfig.getInstance()

        val configSettings = FirebaseRemoteConfigSettings.Builder()
            .setMinimumFetchIntervalInSeconds(3600)
            .build()

        remoteConfig.setConfigSettingsAsync(configSettings)

        val defaults = mapOf(
            "new_sb_fg_version" to """{"subdivisions": []}"""
        )

        remoteConfig.setDefaultsAsync(defaults)
            .addOnCompleteListener(activity) defaultsListener@{
                remoteConfig.fetchAndActivate()
                    .addOnCompleteListener(activity) fetchListener@{ task ->

                        isAppUpdateCheckRunning = false

                        if (activity.isFinishing || activity.isDestroyed) return@fetchListener

                        if (!task.isSuccessful) {
                            Log.e(
                                "UPDATE",
                                "Remote Config fetch failed; checking available cached config",
                                task.exception
                            )
                        }

                        try {
                            val json = remoteConfig.getString("new_sb_fg_version")
                            when (val decision = AppUpdatePolicy.decide(json, subDiv) { getVersionCode() }) {
                                AppUpdatePolicy.Decision.MissingSubdivisions,
                                is AppUpdatePolicy.Decision.Invalid -> return@fetchListener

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
}
