package com.sujanix.truereadlink.ui.kwh

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import com.sujanix.truereadlink.utils.AppLog as Log
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import com.sujanix.truereadlink.ui.activity.MainActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * Turns a camera photo into an upright JPEG the Engine can read (and the S3 upload sends).
 * Decoding, rotating and compressing a full-size photo takes hundreds of milliseconds, so
 * [prepare] does it off the main thread.
 */
class KwhCaptureProcessor(
    private val activity: MainActivity
) {

    /** Background-thread version. Throws if the photo cannot be read or written. */
    suspend fun prepare(photoFile: File): Pair<Uri, File> =
        withContext(Dispatchers.IO) { prepareBlocking(photoFile) }

    /** Original callback API (still used by the status screen). Errors are logged. */
    fun processCapturedPhoto(
        photoFile: File,
        onImageReady: (Uri, File) -> Unit
    ) {
        try {
            val (uri, file) = prepareBlocking(photoFile)
            onImageReady(uri, file)
        } catch (e: Exception) {
            Log.e(TAG, "Image processing failed", e)
        }
    }

    private fun prepareBlocking(photoFile: File): Pair<Uri, File> {
        val jpegFile = File(activity.getOutputDirectory(), "${photoFile.nameWithoutExtension}.jpg")

        val bitmap = uprightBitmap(photoFile)
        try {
            FileOutputStream(jpegFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)
                out.flush()
                out.fd.sync()
            }
        } finally {
            bitmap.recycle()
        }

        val imageUri = FileProvider.getUriForFile(
            activity,
            "${activity.packageName}.fileprovider",
            jpegFile
        )
        activity.grantUriPermission(
            "com.sujanix.trueread.engine",
            imageUri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION
        )
        Log.d(TAG, "JPEG created: path=${jpegFile.absolutePath}, size=${jpegFile.length()}")
        return imageUri to jpegFile
    }

    private fun uprightBitmap(photoFile: File): Bitmap {
        val bitmap = BitmapFactory.decodeFile(photoFile.absolutePath)
            ?: throw IllegalStateException("Unable to decode image")

        val rotation = try {
            when (
                ExifInterface(photoFile.absolutePath).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_UNDEFINED
                )
            ) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        } catch (e: IOException) {
            Log.w(TAG, "Could not read EXIF orientation", e)
            0
        }
        if (rotation == 0) return bitmap

        val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) bitmap.recycle() // free the un-rotated copy (~50 MB on a 12 MP photo)
        return rotated
    }

    private companion object {
        const val TAG = "KWH_CAPTURE"
    }
}
