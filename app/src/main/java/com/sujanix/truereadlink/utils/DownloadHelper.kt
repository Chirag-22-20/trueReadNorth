package com.sujanix.truereadlink.utils

import com.sujanix.truereadlink.ui.i18n.tr

import android.app.DownloadManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import com.sujanix.truereadlink.utils.AppLog as Log
import android.widget.Toast
import androidx.core.content.FileProvider
import com.sujanix.truereadlink.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/**
 * Downloads the app update APK with [DownloadManager] and opens the system installer.
 *
 * - Polls progress every 500 ms instead of busy-looping.
 * - Does not register a broadcast receiver (that crashed on Android 14 without an export flag).
 * - Verifies the APK is a newer build of this same app before handing it to the installer,
 *   so a truncated or wrong file never reaches the "problem parsing the package" screen.
 */
class DownloadHelper(
    private val context: Context,
    private val url: String
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null

    fun enqueueDownload() {
        if (job?.isActive == true) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            toast("Allow installs from TrueRead Link, then tap UPDATE again.")
            try {
                context.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${context.packageName}")
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (e: ActivityNotFoundException) {
                Log.e(TAG, "Unknown-sources settings screen not available", e)
            }
            return
        }

        val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
        val apk = File(dir, FILE_NAME).also { if (it.exists()) it.delete() }

        val dialog = ProgressDialog(context, R.layout.progress_download).apply {
            setTitle(context.tr("Downloading update…"))
            show()
        }

        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val request = DownloadManager.Request(Uri.parse(url))
            .setMimeType(MIME_TYPE)
            .setTitle("TrueRead Link")
            .setDescription(context.tr("Downloading update…"))
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
            .setDestinationUri(Uri.fromFile(apk))
        val downloadId = try {
            manager.enqueue(request)
        } catch (e: Exception) {
            Log.e(TAG, "Unable to enqueue download", e)
            dialog.dismiss()
            toast("Unable to start the update. Please try again.")
            return
        }

        job = scope.launch {
            try {
                when (val outcome = awaitDownload(manager, downloadId, dialog)) {
                    Outcome.Success -> {
                        dialog.dismiss()
                        if (withContext(Dispatchers.IO) { isValidUpdate(apk) }) install(apk)
                        else {
                            apk.delete()
                            toast("The downloaded update is not valid. Please try again.")
                        }
                    }
                    is Outcome.Failed -> {
                        dialog.dismiss()
                        toast(context.tr("Update download failed (%1\$s). Please try again.", outcome.reason.toString()))
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Update download crashed", e)
                dialog.dismiss()
                manager.remove(downloadId)
                toast("Update download failed. Please try again.")
            }
        }
    }

    private sealed interface Outcome {
        object Success : Outcome
        data class Failed(val reason: Int) : Outcome
    }

    private suspend fun awaitDownload(
        manager: DownloadManager,
        id: Long,
        dialog: ProgressDialog
    ): Outcome {
        while (scope.isActive) {
            val snapshot = withContext(Dispatchers.IO) {
                manager.query(DownloadManager.Query().setFilterById(id))?.use { c ->
                    if (!c.moveToFirst()) return@use null
                    Triple(
                        c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)),
                        c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)),
                        c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)) to
                            c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
                    )
                }
            } ?: return Outcome.Failed(-1) // download was cancelled from the notification

            val (status, done, totalAndReason) = snapshot
            val (total, reason) = totalAndReason
            when (status) {
                DownloadManager.STATUS_SUCCESSFUL -> return Outcome.Success
                DownloadManager.STATUS_FAILED -> return Outcome.Failed(reason)
            }
            if (total > 0) {
                val progress = (done * 100 / total).toInt().coerceIn(0, 100)
                dialog.setProgress(progress)
                dialog.setProgressText("$progress%")
                dialog.setFileSize(
                    String.format(Locale.US, "%.2f MB / %.2f MB", done / MB, total / MB)
                )
            }
            delay(POLL_MS)
        }
        return Outcome.Failed(-1)
    }

    /** Only open the installer for a complete APK of this same app with a higher version code. */
    @Suppress("DEPRECATION")
    private fun isValidUpdate(apk: File): Boolean {
        if (!apk.isFile || apk.length() == 0L) return false
        val pm = context.packageManager
        val archive = pm.getPackageArchiveInfo(apk.absolutePath, 0) ?: return false
        if (archive.packageName != context.packageName) {
            Log.e(TAG, "Update APK has package ${archive.packageName}")
            return false
        }
        val installed = pm.getPackageInfo(context.packageName, 0)
        val newCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) archive.longVersionCode else archive.versionCode.toLong()
        val oldCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) installed.longVersionCode else installed.versionCode.toLong()
        if (newCode <= oldCode) Log.w(TAG, "Update APK version $newCode is not newer than $oldCode")
        return newCode > oldCode
    }

    private fun install(apk: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, MIME_TYPE)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Log.e(TAG, "No package installer available", e)
            toast("Unable to open the installer.")
        }
    }

    private fun toast(message: String) {
        scope.launch { Toast.makeText(context, context.tr(message), Toast.LENGTH_LONG).show() }
    }

    companion object {
        private const val TAG = "DownloadHelper"
        private const val FILE_NAME = "TrueReadLink-update.apk"
        private const val MIME_TYPE = "application/vnd.android.package-archive"
        private const val POLL_MS = 500L
        private const val MB = 1024f * 1024f
    }
}
