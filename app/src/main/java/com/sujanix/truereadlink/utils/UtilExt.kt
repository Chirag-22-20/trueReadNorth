package com.sujanix.truereadlink.utils

import android.app.AlertDialog
import android.app.DownloadManager
import android.app.ProgressDialog
import android.content.Context
import android.content.Context.DOWNLOAD_SERVICE
import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.util.Log
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import android.widget.Toast
import androidx.annotation.IdRes
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import androidx.core.content.ContextCompat.getSystemService
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LiveData
import androidx.lifecycle.Observer
import androidx.navigation.NavController
import androidx.navigation.NavDirections
import androidx.navigation.NavGraph
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.switchmaterial.SwitchMaterial
import com.sujanix.truereadlink.R
import com.sujanix.truereadlink.data.model.MeterData
import com.sujanix.truereadlink.data.remote.request.MeterDataRemote
import java.io.File
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.*


fun ViewPager2.nextPage(smoothScroll: Boolean = true) {
    if ((currentItem + 1) < (adapter?.itemCount ?: 0)) {
        setCurrentItem(currentItem + 1, smoothScroll)

    }
    //can't move to next page, maybe current page is last or adapter not set.
    //    return false
}

fun ViewPager2.previousPage(smoothScroll: Boolean = true) {
    if ((currentItem - 1) >= 0) {
        setCurrentItem(currentItem - 1, smoothScroll)

    }
}

fun View.visible(isVisible: Boolean) {
    visibility = if (isVisible) View.VISIBLE else View.GONE
}

fun showDialog(title: String = "Alert", message: String, context: Context) {
    val alertBuilder = AlertDialog.Builder(context)
    alertBuilder.setTitle(title)
        .setMessage(message)
        .setPositiveButton("OK") { dialog, id ->
            dialog.dismiss()
        }
    alertBuilder.show()
}

fun View.hideKeyboard() {
    val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
    imm.hideSoftInputFromWindow(windowToken, 0)
}

fun SwitchMaterial.changeColor(context: Context) {
    val colorRed = ContextCompat.getColor(context, R.color.red)
    val colorRedTra = ContextCompat.getColor(context, R.color.red_transparent)

    val colorGreen = ContextCompat.getColor(context, R.color.green)
    val colorGreenTra = ContextCompat.getColor(context, R.color.green_transparent)
    if (!isChecked) {
        thumbDrawable.setTint(colorRed)
        trackDrawable.setTint(colorRedTra)

    } else {
        thumbDrawable.setTint(colorGreen)
        trackDrawable.setTint(colorGreenTra)
    }
}

fun NavController.navigateSafe(@IdRes resId: Int, args: Bundle? = null) {
    val destinationId = currentDestination?.getAction(resId)?.destinationId.orEmpty()
    currentDestination?.let { node ->
        val currentNode = when (node) {
            is NavGraph -> node
            else -> node.parent
        }
        if (destinationId != 0) {
            currentNode?.findNode(destinationId)?.let { navigate(resId, args) }
        }
    }
}

fun View.snackbar(message: String, action: (() -> Unit)? = null) {
    val snackbar = Snackbar.make(this, message, Snackbar.LENGTH_LONG)
    action?.let {
        snackbar.setAction("Retry") {
            it()
        }
    }
    snackbar.show()
}

fun NavController.navigateSafely(direction: NavDirections) {
    val currentDestination = this.currentDestination
    if (currentDestination != null) {
        val navAction = currentDestination.getAction(direction.actionId)
        if (navAction != null) {
            val destinationId: Int = navAction.destinationId.orEmpty()
            val currentNode: NavGraph? =
                if (currentDestination is NavGraph) currentDestination else currentDestination.parent
            if (destinationId != 0 && currentNode != null && currentNode.findNode(destinationId) != null) {
                this.navigate(direction)
            }
        }
    }
}

fun <T> LiveData<T>.observeOnce(lifecycleOwner: LifecycleOwner, observer: Observer<T>) {
    observe(lifecycleOwner, object : Observer<T> {
        override fun onChanged(value: T) {
            observer.onChanged(value)
            removeObserver(this)
        }
    })
}


fun Int?.orEmpty(default: Int = 0): Int {
    return this ?: default
}

fun LinearLayout.setEnable(state: Boolean){
    for (i in 0 until this.childCount) {
        val child = this.getChildAt(i)
        child.isEnabled = state
    }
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

fun Bitmap.rotate(degrees: Float): Bitmap {
    val matrix = Matrix().apply { postRotate(degrees) }
    return Bitmap.createBitmap(this, 0, 0, width, height, matrix, true)
}

fun String.toOneDecimalPoint(): String {
    var reading = this
    try {
        if(reading.toFloat() > 1.0f){
            reading = reading.split(".").toTypedArray()[0]
            reading = reading.slice(0 until 1) + "." + reading.slice(1 until reading.length)  + this.split(".").toTypedArray()[1]

        }
    } catch(e: Exception) {
        e.printStackTrace()
        val readingArray = reading.split(".").toTypedArray()
        val readingSize = reading.split(".").toTypedArray().size
        if(readingSize > 2) reading = readingArray[0] + readingArray[1]
        if(reading.toFloat() > 1.0f){
            reading = reading.slice(0 until 1) + "." + reading.slice(1 until reading.length)
        }
    }
    return reading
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