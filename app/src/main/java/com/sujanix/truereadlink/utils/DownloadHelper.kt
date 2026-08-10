package com.sujanix.truereadlink.utils

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.core.content.FileProvider
import com.sujanix.truereadlink.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File
import java.util.*


class DownloadHelper(
    private val context: Context,
    private val url: String
    ) {

    companion object {
        private const val FILE_NAME = "TrueRead Link.apk"
        private const val FILE_BASE_PATH = "file://"
        private const val MIME_TYPE = "application/vnd.android.package-archive"
        private const val PROVIDER_PATH = ".provider"
        private const val APP_INSTALL_PATH = "\"application/vnd.android.package-archive\""
    }

    fun enqueueDownload() {
        val downloadDialog = ProgressDialog(context, R.layout.progress_download)
        downloadDialog.setTitle("Downloading APK...")
        downloadDialog.show()
        CoroutineScope(Dispatchers.IO).launch {
            var destination =
                context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS).toString() + "/"
            destination += FILE_NAME
            val uri = Uri.parse("$FILE_BASE_PATH$destination")
            val file = File(destination)
            if (file.exists()) file.delete()
            val downloadManager =
                context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val downloadUri = Uri.parse(url)
            val request = DownloadManager.Request(downloadUri)
            request.setMimeType(MIME_TYPE)
            request.setTitle("TrueRead Link")
            request.setDescription("Downloading...")
            // set destination
            request.setDestinationUri(uri)
            showInstallOption(destination, uri)
            // Enqueue a new download and same the referenceId
            val downloadId = downloadManager.enqueue(request)

            var downloading = true

            // Loop until the download is complete or has failed
            while (downloading) {
                // Get the download progress
                val query = DownloadManager.Query().setFilterById(downloadId)
                val cursor = downloadManager.query(query)
                cursor.moveToFirst()

                val bytesDownloaded =
                    cursor.getInt(cursor.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                val bytesTotal =
                    cursor.getInt(cursor.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                val status = cursor.getInt(cursor.getColumnIndex(DownloadManager.COLUMN_STATUS))

                if (status == DownloadManager.STATUS_SUCCESSFUL) {
                    // Download completed, install the apk
                    val uri = Uri.fromFile(
                        File(
                            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                            FILE_NAME
                        )
                    )
                    Handler(Looper.getMainLooper()).post {
                        // write your code here
                        Toast.makeText(context, "downloading complete", Toast.LENGTH_LONG)
                            .show()
                        downloadDialog.dismiss()
                    }
//                    installApk(uri, context)
                    downloading = false
                } else if (status == DownloadManager.STATUS_FAILED) {
                    // Download failed
                    Toast.makeText(context, "Download failed", Toast.LENGTH_SHORT).show()
                    downloading = false
                }

                Handler(Looper.getMainLooper()).post {
                    // write your code here
                    val progress = (bytesDownloaded * 100f / bytesTotal).toInt()
                    downloadDialog.setProgress(progress)
                    downloadDialog.setSecondaryProgress(progress + 10)
                    downloadDialog.setProgressText("$progress%")
                    downloadDialog.setFileSize(
                        String.format(
                            Locale.getDefault(),
                            "%.2f MB / %.2f MB",
                            bytesDownloaded / 1024f / 1024f,
                            bytesTotal / 1024f / 1024f
                        )
                    )

                }
                cursor.close()
            }
        }
    }

    private fun showInstallOption(
        destination: String,
        uri: Uri
    ) {
        // set BroadcastReceiver to install app when .apk is downloaded
        val onComplete = object : BroadcastReceiver() {
            override fun onReceive(
                context: Context,
                intent: Intent
            ) {
                val contentUri = FileProvider.getUriForFile(
                    context,
                    "com.sujanix.truereadlink.fileprovider",
                    File(destination)
                )
                val install = Intent(Intent.ACTION_VIEW)
                install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                install.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
                install.putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true)
                install.data = contentUri
                context.startActivity(install)
                context.unregisterReceiver(this)
                // finish()
            }
        }
        context.registerReceiver(onComplete, IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE))
    }
fun installApk(uri: Uri, context: Context) {
    val intent = Intent(Intent.ACTION_VIEW).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        setDataAndType(uri, "application/vnd.android.package-archive")
    }
    context.startActivity(intent)
}
}