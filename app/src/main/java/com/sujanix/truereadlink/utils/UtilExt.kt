package com.sujanix.truereadlink.utils

import android.view.View
import com.google.android.material.snackbar.Snackbar
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.*

fun View.snackbar(message: String, action: (() -> Unit)? = null) {
    val snackbar = Snackbar.make(this, message, Snackbar.LENGTH_LONG)
    action?.let {
        snackbar.setAction("Retry") {
            it()
        }
    }
    snackbar.show()
}

fun Int?.orEmpty(default: Int = 0): Int {
    return this ?: default
}

fun String.toDateExit(): String {
    return DateTimeFormatter
         .ofPattern("yyyy-MM-dd HH:mm:ss")
         .withZone(ZoneId.systemDefault())
         .format(Instant.ofEpochMilli(this.toLong()))
}
fun String.toTimeStampExit(): Long? {
    val parsedDate = LocalDateTime.parse("${this}T00:00:00", DateTimeFormatter.ISO_DATE_TIME)
    val formattedDate = parsedDate.format(DateTimeFormatter.ofPattern("dd-MM-yyyy"))
    return SimpleDateFormat("dd-MM-yyyy", Locale.ENGLISH).parse(formattedDate)?.time

}

//private fun downloadApk(apkUrl: String) {
//    val downloadManager = getSystemService(DOWNLOAD_SERVICE) as DownloadManager
//    val request = DownloadManager.Request(Uri.parse(apkUrl))
//        .setAllowedNetworkTypes(DownloadManager.Request.NETWORK_MOBILE or DownloadManager.Request.NETWORK_WIFI)
//        .setTitle("MyApp Update")
//        .setDescription("Downloading MyApp update...")
//        .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "MyApp.apk")
//    val downloadId = downloadManager.enqueue(request)
//    val progressDialog = ProgressDialog(this)
//    progressDialog.setTitle("Downloading MyApp Update")
//    progressDialog.setMessage("Please wait...")
//    progressDialog.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL)
//    progressDialog.setCancelable(false)
//    progressDialog.show()
//    val query = DownloadManager.Query().setFilterById(downloadId)
//    var downloading = true
//    while (downloading) {
//        val cursor = downloadManager.query(query)
//        if (cursor != null && cursor.moveToFirst()) {
//            val status = cursor.getInt(cursor.getColumnIndex(DownloadManager.COLUMN_STATUS))
//            val totalBytes = cursor.getLong(cursor.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
//            val downloadedBytes = cursor.getLong(cursor.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
//            val progress = (downloadedBytes * 100 / totalBytes).toInt()
//            progressDialog.progress = progress
//            when (status) {
//                DownloadManager.STATUS_SUCCESSFUL -> {
//                    progressDialog.dismiss()
//                    installApk(Uri.parse(cursor.getString(cursor.getColumnIndex(DownloadManager.COLUMN_LOCAL_URI))))
//                    downloading = false
//                }
//                DownloadManager.STATUS_FAILED -> {
//                    progressDialog.dismiss()
//                    Toast.makeText(this, "Download failed", Toast.LENGTH_SHORT).show()
//                    downloading = false
//                }
//            }
//        } else {
//            // Handle error when cursor is null or empty
//            progressDialog.dismiss()
//            Toast.makeText(this, "Error downloading update", Toast.LENGTH_SHORT).show()
//            downloading = false
//        }
//        cursor?.close()
//    }
//}