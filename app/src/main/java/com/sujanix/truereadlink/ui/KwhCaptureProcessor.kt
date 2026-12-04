package com.sujanix.truereadlink.ui.kwh

import android.content.Intent
import android.net.Uri
import com.sujanix.truereadlink.utils.AppLog as Log
import androidx.core.content.FileProvider
import com.sujanix.truereadlink.ui.activity.MainActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Shares the original camera JPEG without resizing, rotating or recompressing it.
 * The Engine applies EXIF orientation in memory for local inference.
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
        check(photoFile.isFile && photoFile.length() > 0) { "Camera photo is missing or empty" }
        // Preserve camera bytes and EXIF. Re-encoding destroys small dial/decimal details.
        val imageUri = engineReadableUri(photoFile)
        Log.d(TAG, "Original JPEG: path=${photoFile.absolutePath}, size=${photoFile.length()}")
        return imageUri to photoFile
    }

    /**
     * A content URI for [jpegFile] that the Engine (a separate app) is allowed to read. A plain
     * file path is not readable by the Engine; the kWh offline re-verify sent one and always
     * got "Unable to decode image" (found 7 Nov 2026).
     */
    fun engineReadableUri(jpegFile: File): Uri {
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
        return imageUri
    }

    private companion object {
        const val TAG = "KWH_CAPTURE"
    }
}
