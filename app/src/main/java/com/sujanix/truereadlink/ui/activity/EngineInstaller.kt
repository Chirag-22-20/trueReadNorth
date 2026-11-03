package com.sujanix.truereadlink.ui.activity

import com.sujanix.truereadlink.ui.i18n.tr

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import com.sujanix.truereadlink.utils.AppLog as Log
import kotlinx.coroutines.launch
import java.io.File

/**
 * Installs or updates the TrueRead Engine APK: download (with the progress dialog), the
 * "install unknown apps" permission screen, the system installer, and what to do when the
 * reader comes back.
 *
 * Forced Engine update (decided 27 Oct 2026): billing is blocked while the Engine is missing or
 * older than required. The required version is the app's minimum, or higher when Remote Config
 * `new_sb_fg_version` sets `engine_version_code` for the subdivision ([setRequiredVersion]).
 * Whenever the update cannot finish (download failed, installer cancelled, permission not given)
 * the same "Engine Update" dialog stays on screen with a way forward and "Back to billing app";
 * it used to show a toast or nothing, and billing carried on without the Engine.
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
    private var downloadInProgress = false

    /** True when the installed Engine is at the required version or newer. */
    private fun isEngineUpToDate(): Boolean =
        enginePackage.isInstalled() && enginePackage.installedVersion() >= enginePackage.requiredVersion

    /**
     * Remote Config `engine_version_code` for the reader's subdivision. Raises the required
     * version (never below the app's minimum) and starts the update if the Engine is older.
     */
    fun setRequiredVersion(remoteVersion: Int) {
        val required = EnginePackage.requiredVersion(remoteVersion)
        if (required == enginePackage.requiredVersion) return
        enginePackage.requiredVersion = required
        Log.i("ENGINE", "Required Engine version from Remote Config = $required")
        if (!isEngineUpToDate()) checkEngine()
    }

    /** MainActivity.onResume: finish an install the reader came back from, or check again. */
    fun onResume() {
        if (awaitingEngineInstallPermission) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || activity.packageManager.canRequestPackageInstalls()) {
                awaitingEngineInstallPermission = false
                val apkFile = pendingEngineApk
                pendingEngineApk = null
                if (apkFile != null) installEngine(apkFile) else checkEngine()
            } else {
                Log.d("ENGINE", "Unknown-app install permission not given; billing stays blocked")
                showPermissionNeeded()
            }
        } else if (engineInstallInProgress) {

            Log.d(
                "ENGINE",
                "Returned to TrueReadLink after Engine installation"
            )

            engineInstallInProgress = false
            if (enginePackage.isInstalled()) {

                val installedVersion = enginePackage.installedVersion()

                Log.d(
                    "ENGINE",
                    "Engine installed version = $installedVersion"
                )

                if (installedVersion >= enginePackage.requiredVersion) {
                    Log.d("ENGINE", "Engine installation/update successful")
                    engineDownloadDialog.dismiss()
                    bindToEngine()
                } else {
                    Log.e("ENGINE", "Engine installation cancelled or version is still outdated")
                    showInstallNeeded()
                }
            } else {
                Log.e("ENGINE", "Engine installation cancelled; package is still absent")
                showInstallNeeded()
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
        if (downloadInProgress) {
            Log.d("ENGINE", "Engine download already in progress")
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
            "Required version = ${enginePackage.requiredVersion}"
        )

        if (installedVersion < enginePackage.requiredVersion) {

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

        if (engineInstallInProgress || downloadInProgress) {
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

        downloadInProgress = true
        engineDownloadDialog.show()

        activity.lifecycleScope.launch {

            try {

                Log.e("ENGINE_FLOW", "Starting Engine download")

                val downloaded = enginePackage.download { progress -> engineDownloadDialog.update(progress) }

                Log.e(
                    "ENGINE_FLOW",
                    "Engine APK downloaded: ${downloaded.absolutePath}"
                )

                downloadInProgress = false
                engineDownloadDialog.dismiss()

                installEngine(downloaded)

            } catch (e: Exception) {

                Log.e(
                    "ENGINE_FLOW",
                    "Engine download failed",
                    e
                )

                downloadInProgress = false
                engineInstallInProgress = false

                engineDownloadDialog.showBlocked(
                    message = if (e is EnginePackage.EngineTooOldException) {
                        // Not a network problem: the server has an older Engine than required.
                        activity.tr(
                            "The TrueRead Engine on the server (version %1\$d) is older than the version needed (%2\$d).\n\nPlease contact your admin to update it.",
                            e.serverVersion, e.requiredVersion
                        )
                    } else {
                        activity.tr("Engine download failed. The TrueRead Engine is needed to continue billing.\n\nCheck the internet connection and try again.")
                    },
                    actionLabel = activity.tr("Retry"),
                    onAction = { checkEngine() },
                    onExit = { activity.finish() },
                )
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
            showInstallNeeded()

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
                pendingEngineApk = apkFile
                openInstallPermissionSettings()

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

    private fun openInstallPermissionSettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${activity.packageName}")
        )
        awaitingEngineInstallPermission = true
        activity.startActivity(intent)
    }

    /** Installer cancelled or the version is still too old: billing stays blocked. */
    private fun showInstallNeeded() {
        engineDownloadDialog.showBlocked(
            message = activity.tr("TrueRead Engine update required.\n\nInstall the Engine (version %1\$d or newer) to continue billing.", enginePackage.requiredVersion),
            actionLabel = activity.tr("Install"),
            onAction = { checkEngine() },
            onExit = { activity.finish() },
        )
    }

    /** "Install unknown apps" not allowed for TrueRead Link: billing stays blocked. */
    private fun showPermissionNeeded() {
        engineDownloadDialog.showBlocked(
            message = activity.tr("To install the TrueRead Engine, allow TrueRead Link to install apps (Install unknown apps), then come back."),
            actionLabel = activity.tr("Open settings"),
            onAction = { openInstallPermissionSettings() },
            onExit = {
                awaitingEngineInstallPermission = false
                activity.finish()
            },
        )
    }

    fun bindToEngine() {
        if (isEngineReady()) {
            return
        }
        connectEngine()
    }
}
