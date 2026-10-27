package com.sujanix.truereadlink.ui.activity

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import com.sujanix.truereadlink.utils.AppLog as Log
import kotlinx.coroutines.launch
import java.io.File

/**
 * Installs or updates the TrueRead Engine APK: download (with the progress dialog), the
 * "install unknown apps" permission screen, the system installer, and what to do when the
 * reader comes back. Moved out of MainActivity unchanged.
 *
 * [isEngineReady] / [connectEngine] talk to MainActivity's EngineConnectionManager.
 */
internal class EngineInstaller(
    private val activity: AppCompatActivity,
    private val isEngineReady: () -> Boolean,
    private val connectEngine: () -> Unit,
) {

    private val enginePackage = EnginePackage(activity)
    private val engineDownloadDialog = EngineDownloadDialog(activity)
    private var awaitingEngineInstallPermission = false
    private var pendingEngineApk: File? = null
    private var engineInstallInProgress = false

    /** MainActivity.onResume: finish an install the reader came back from, or check again. */
    fun onResume() {
        if (awaitingEngineInstallPermission) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || activity.packageManager.canRequestPackageInstalls()) {
                awaitingEngineInstallPermission = false
                val apkFile = pendingEngineApk
                pendingEngineApk = null
                if (apkFile != null) installEngine(apkFile) else checkEngine()
            } else {
                Log.d("ENGINE", "Waiting for unknown-app install permission")
            }
        } else if (engineInstallInProgress) {

            Log.d(
                "ENGINE",
                "Returned to TrueReadLink after Engine installation"
            )

            if (enginePackage.isInstalled()) {

                val installedVersion = enginePackage.installedVersion()

                Log.d(
                    "ENGINE",
                    "Engine installed version = $installedVersion"
                )

                engineInstallInProgress = false
                if (installedVersion >= EnginePackage.REQUIRED_VERSION) {
                    Log.d("ENGINE", "Engine installation/update successful")
                    bindToEngine()
                } else {
                    Log.e("ENGINE", "Engine installation cancelled or version is still outdated")
                }
            } else {
                engineInstallInProgress = false
                Log.e("ENGINE", "Engine installation cancelled; package is still absent")
            }
        } else if (!isEngineReady()) {
            checkEngine()
        }
    }

    fun checkEngine() {

        if (engineInstallInProgress) {
            Log.d("ENGINE", "Engine installation already in progress")
            return
        }
        if (awaitingEngineInstallPermission) {
            Log.d("ENGINE", "Waiting for Engine install permission")
            return
        }
        if (!enginePackage.isInstalled()) {

            Log.d(
                "ENGINE",
                "Engine is NOT installed"
            )

            downloadEngine()

            return
        }

        val installedVersion = enginePackage.installedVersion()

        Log.d(
            "ENGINE",
            "Installed version = $installedVersion"
        )

        Log.d(
            "ENGINE",
            "Required version = ${EnginePackage.REQUIRED_VERSION}"
        )

        if (installedVersion < EnginePackage.REQUIRED_VERSION) {

            Log.d(
                "ENGINE",
                "Engine update required"
            )

            downloadEngine()

        } else {

            Log.d(
                "ENGINE",
                "Engine is up to date"
            )

            bindToEngine()
        }
    }

    private fun downloadEngine() {

        if (engineInstallInProgress) {
            return
        }

        val apkFile = File(
            activity.cacheDir,
            EnginePackage.APK_NAME
        )

        // APK already downloaded → don't download again, but only if it is a complete,
        // valid Engine build. A partial/corrupt file is discarded instead of being re-offered
        // to the installer on every launch.
        if (apkFile.exists() && !enginePackage.isValidApk(apkFile)) {
            Log.w("ENGINE_FLOW", "Discarding invalid cached Engine APK")
            apkFile.delete()
        }
        if (apkFile.exists() && apkFile.length() > 0) {

            Log.d(
                "ENGINE_FLOW",
                "Engine APK already downloaded: ${apkFile.absolutePath}"
            )



            installEngine(apkFile)

            return
        }



        engineDownloadDialog.show()

        activity.lifecycleScope.launch {

            try {

                Log.e("ENGINE_FLOW", "Starting Engine download")

                val apkFile = enginePackage.download { progress -> engineDownloadDialog.update(progress) }

                Log.e(
                    "ENGINE_FLOW",
                    "Engine APK downloaded: ${apkFile.absolutePath}"
                )

                engineDownloadDialog.dismiss()

                installEngine(apkFile)

            } catch (e: Exception) {

                Log.e(
                    "ENGINE_FLOW"
                    ,
                    "Engine download failed",
                    e
                )

                engineDownloadDialog.dismiss()

                engineInstallInProgress = false

                Toast.makeText(
                    activity,
                    "Engine download failed",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun installEngine(apkFile: File) {

        if (!apkFile.exists()) {
            engineInstallInProgress = false
            Log.e(
                "ENGINE",
                "APK file does not exist"
            )

            return
        }

        Log.d(
            "ENGINE",
            "Installing Engine APK"
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {

            if (!activity.packageManager.canRequestPackageInstalls()) {

                Log.d(
                    "ENGINE",
                    "Unknown sources permission required"
                )
                val intent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${activity.packageName}")
                )

                pendingEngineApk = apkFile
                awaitingEngineInstallPermission = true
                activity.startActivity(intent)

                return
            }
        }

        val apkUri = FileProvider.getUriForFile(
            activity,
            "${activity.packageName}.fileprovider",
            apkFile
        )

        val intent = Intent(
            Intent.ACTION_VIEW
        ).apply {

            setDataAndType(
                apkUri,
                "application/vnd.android.package-archive"
            )

            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )

        }

        engineInstallInProgress = true
        activity.startActivity(intent)
    }

    fun bindToEngine() {
        if (isEngineReady()) {
            return
        }
        connectEngine()
    }
}
