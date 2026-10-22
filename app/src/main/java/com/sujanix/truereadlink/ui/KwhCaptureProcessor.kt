package com.sujanix.truereadlink.ui.kwh

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import com.sujanix.truereadlink.ui.activity.MainActivity
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

class KwhCaptureProcessor(
    private val activity: MainActivity
) {

    fun processCapturedPhoto(
        photoFile: File,
        onImageReady: (Uri, File) -> Unit
    ) {
        try {

            // 1. Rotate image using the existing logic
            val correctedBitmap = handleImageRotation(photoFile)
            val outputDirectory = activity.getOutputDirectory()
            // 2. Create JPEG
            val jpegFile = File(
                outputDirectory,
                "${photoFile.nameWithoutExtension}.jpg"
            )

            FileOutputStream(jpegFile).use { out ->
                correctedBitmap.compress(
                    Bitmap.CompressFormat.JPEG,
                    80,
                    out
                )
                out.flush()
                out.fd.sync()
            }

            // 3. Create FileProvider URI
            val imageUri = FileProvider.getUriForFile(
                activity,
                "${activity.packageName}.fileprovider",
                jpegFile
            )

            // 4. Give Engine permission
            activity.grantUriPermission(
                "com.sujanix.trueread.engine",
                imageUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )

            Log.d(
                "KWH_CAPTURE",
                "JPEG created: path=${jpegFile.absolutePath}, exists=${jpegFile.isFile}, size=${jpegFile.length()}, lastModified=${jpegFile.lastModified()}"
            )

            // 5. Return the processed image
            onImageReady(imageUri, jpegFile)


        } catch (e: Exception) {

            Log.e(
                "KWH_CAPTURE",
                "Image processing failed",
                e
            )
        }
    }

    private fun handleImageRotation(
        photoFile: File
    ): Bitmap {

        val bitmap = BitmapFactory.decodeFile(
            photoFile.absolutePath
        ) ?: throw IllegalStateException(
            "Unable to decode image"
        )

        try {

            val exif = ExifInterface(
                photoFile.absolutePath
            )

            val rotation = when (
                exif.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_UNDEFINED
                )
            ) {

                ExifInterface.ORIENTATION_ROTATE_90 -> 90

                ExifInterface.ORIENTATION_ROTATE_180 -> 180

                ExifInterface.ORIENTATION_ROTATE_270 -> 270

                else -> 0
            }

            if (rotation != 0) {

                val matrix = Matrix()

                matrix.postRotate(
                    rotation.toFloat()
                )

                return Bitmap.createBitmap(
                    bitmap,
                    0,
                    0,
                    bitmap.width,
                    bitmap.height,
                    matrix,
                    true
                )
            }

        } catch (e: IOException) {

            e.printStackTrace()
        }

        return bitmap
    }
}
