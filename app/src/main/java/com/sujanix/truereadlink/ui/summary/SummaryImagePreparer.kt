package com.sujanix.truereadlink.ui.summary

import android.content.ClipData
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import com.sujanix.truereadlink.utils.AppLog as Log
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Photo paths after stamping (sent in the upload record) and the ClipData for the billing app. */
class PreparedImages(
    val kwhImage: String,
    val kvahImage: String,
    val mdImage: String,
    val pfImage: String,
    val clipData: ClipData,
)

/**
 * Copies, stamps (date | lat | long | consumer) and resizes the photos for the billing app, as
 * SummaryScreen.sendDataBack() did, code moved unchanged. It decodes and re-encodes full-size
 * photos, so callers run it off the main thread.
 *
 * ClipData order expected by the billing app: 0 = KWH, 1 = KVAH, 2 = MD, 3 = PF.
 */
class SummaryImagePreparer(
    private val context: Context,
    private val consumerNo: String,
    private val outputDirectory: () -> File,
) {

    fun resolveStoredImage(path: String): File? {
        if (path.isBlank()) return null
        val uri = Uri.parse(path)
        val file = when (uri.scheme) {
            "file" -> uri.path?.let(::File)
            null, "" -> File(path)
            else -> null
        }
        return file?.takeIf { it.isFile && it.length() > 0L }
    }

    fun addLatLongToImageAtBottom(
        imagePath: String,
        lat: String,
        lng: String
    ): String {

        return try {
            val file = File(URI(imagePath))
            val original = BitmapFactory.decodeFile(file.absolutePath)

            val bitmap = original.copy(Bitmap.Config.ARGB_8888, true)
            val canvas = Canvas(bitmap)

            val sdf = SimpleDateFormat("dd-MM-yyyy HH:mm:ss", Locale.getDefault())
            val dateTime = sdf.format(Date())

            val text = "$dateTime|$lat|$lng|$consumerNo"

            val paintText = Paint().apply {
                color = android.graphics.Color.BLUE
                textSize = 12f
                typeface = Typeface.DEFAULT
                isAntiAlias = true
            }

            val paintBg = Paint().apply {
                color = android.graphics.Color.parseColor("#00FFFFFF")  // semi-transparent black
            }

            // Calculate text size & background height
            val padding = 20f
            val textWidth = paintText.measureText(text)
            val textHeight = paintText.fontMetrics.bottom - paintText.fontMetrics.top
            val bgTop = bitmap.height - textHeight - 2 * padding

            // Draw bottom bar
            canvas.drawRect(
                0f,
                bgTop,
                bitmap.width.toFloat(),
                bitmap.height.toFloat(),
                paintBg
            )

            // Draw text inside bar
            canvas.drawText(
                text,
                padding,
                bitmap.height - padding,
                paintText
            )
            val output = outputDirectory()
            val tempFile = File(output, file.name)

            FileOutputStream(tempFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 90, fos)
            }

            return tempFile.toURI().toString()

        } catch (e: Exception) {
            e.printStackTrace()
            imagePath
        }
    }

    fun resizeAndStoreImage(
        context: Context,
        srcUri: Uri,
        size: Int = 320
    ): Uri {

        val inputStream = context.contentResolver.openInputStream(srcUri)
            ?: throw IllegalArgumentException("Cannot open input stream")

        val original = BitmapFactory.decodeStream(inputStream)
        inputStream.close()

        val resized = Bitmap.createScaledBitmap(original, size, size, true)

        // ✅ INTERNAL STORAGE (filesDir)
        val dir = outputDirectory()

        val fileName = "resized_${System.currentTimeMillis()}.jpg"
        val outFile = File(dir, fileName)

        FileOutputStream(outFile).use { fos ->
            resized.compress(Bitmap.CompressFormat.JPEG, 90, fos)
        }

        // ✅ FileProvider with internal path
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile
        )

//        FileLogger.logFileState("RESIZED", outFile.toURI().toString())
    }

    /**
     * The 320 x 320 copy for the billing app. If that copy cannot be made, the photo is still
     * sent (full size) rather than failing the Submit, and the problem is logged.
     */
    private fun resizedForBillingApp(uri: Uri, label: String): Uri =
        try {
            resizeAndStoreImage(context, uri)
        } catch (e: Exception) {
            Log.e("SUMMARY_IMAGE", "$label photo could not be resized to 320x320; sent as is", e)
            uri
        }

    /**
     * Returns null when the kWh (or Door Locked / Meter Defective) photo is missing, as before
     * (the screen then asks for a retake).
     */
    fun prepare(
        kwhImageIn: String,
        kvahImageIn: String,
        mdImageIn: String,
        pfImageIn: String,
        latitude: String,
        longitude: String,
    ): PreparedImages? {
        var kwhImage = kwhImageIn
        var kvahImage = kvahImageIn
        var mdImage = mdImageIn
        var pfImage = pfImageIn

        val originalFile = resolveStoredImage(kwhImage)
        if (originalFile == null) {
            Log.e("SUMMARY_IMAGE", "KWH image missing or unreadable: $kwhImage")
            return null
        }

        val outputDirectory = outputDirectory()

        val safeFile = File(
            outputDirectory,
            "upload_kwh${
                java.text.SimpleDateFormat(
                    "yyyy-MM-dd-HH-mm-ss-SSS",
                    Locale.getDefault()
                ).format(Date())
            }.jpg"
        )
        originalFile.copyTo(safeFile, overwrite = true)

        kwhImage = if (safeFile.exists()) addLatLongToImageAtBottom(
            safeFile.toURI().toString(),
            latitude!!,
            longitude!!
        )
        else addLatLongToImageAtBottom(originalFile.toURI().toString(), latitude!!, longitude!!)

        Log.i("NEW_PATH", kwhImage.toString())

        val shareFile = File(
            outputDirectory,
            "share_kwh${
                java.text.SimpleDateFormat(
                    "yyyy-MM-dd-HH-mm-ss-SSS",
                    Locale.getDefault()
                ).format(Date())
            }.jpg"
        )
        safeFile.copyTo(shareFile, overwrite = true)

        val imageUri = FileProvider.getUriForFile(
            context,
            "com.sujanix.truereadlink.fileprovider",
            shareFile
        )


        // 1. KWH image index at 0.
        //val kwh = if (readingType =="KWH") imageUri else dummyImageUri
        Log.d("KWHHIMGG", kwhImage.toString())
        val kwhUri = resizeAndStoreImage(context, imageUri)
        val clipData =
            ClipData.newUri(context.contentResolver, "null", kwhUri)

        // at index 1

        var kvahUri = if (resolveStoredImage(kvahImage) != null) {
            val kvahOriginal = resolveStoredImage(kvahImage)!!

            val kvahSafe = File(
                outputDirectory,
                "upload_kvah_${
                    java.text.SimpleDateFormat(
                        "yyyy-MM-dd-HH-mm-ss-SSS",
                        Locale.getDefault()
                    ).format(Date())
                }.jpg"
            )
            kvahOriginal.copyTo(kvahSafe, overwrite = true)

            kvahImage =
                if (kvahSafe.exists()) addLatLongToImageAtBottom(
                    kvahSafe.toURI().toString(),
                    latitude!!,
                    longitude!!
                )  // ⭐ store safe path
                else addLatLongToImageAtBottom(
                    kvahOriginal.toURI().toString(),
                    latitude!!,
                    longitude!!
                )

            val kvahShare = File(
                outputDirectory,
                "share_kvah_${
                    java.text.SimpleDateFormat(
                        "yyyy-MM-dd-HH-mm-ss-SSS",
                        Locale.getDefault()
                    ).format(Date())
                }.jpg"
            )
            kvahSafe.copyTo(kvahShare, overwrite = true)

            val imageUri2 = FileProvider.getUriForFile(
                context,
                "com.sujanix.truereadlink.fileprovider",
                kvahShare
            )
            resizeAndStoreImage(context, imageUri2)


//                clipData.addItem(ClipData.Item(imageUri2))
        } else null
        if (kvahUri != null) {
            clipData.addItem(ClipData.Item(kvahUri))
        } else {
            clipData.addItem(ClipData.Item(null as Uri?))
        }


//            val kvahIm = readings.contains("KVAH")
//            val kvah = if (kvahIm) imageUri2 else dummyImageUri

        // at index 2
        ///// temporaray changes ibshar


        val mdImages = if (resolveStoredImage(mdImage) != null) {
            val mdOriginal = resolveStoredImage(mdImage)!!
            val safeMDFile = File(
                outputDirectory,
                "upload_md${
                    java.text.SimpleDateFormat(
                        "yyyy-MM-dd-HH-mm-ss-SSS",
                        Locale.getDefault()
                    ).format(Date())
                }.jpg"
            )
            mdOriginal.copyTo(safeMDFile, overwrite = true)

            mdImage = if (safeMDFile.exists()) addLatLongToImageAtBottom(
                safeMDFile.toURI().toString(), latitude!!, longitude!!
            )
            else addLatLongToImageAtBottom(
                mdOriginal.toURI().toString(),
                latitude!!,
                longitude!!
            )
            Log.i("NEW_PATH", mdImage.toString())

            val shareMDFile = File(
                outputDirectory,
                "share_md${
                    java.text.SimpleDateFormat(
                        "yyyy-MM-dd-HH-mm-ss-SSS",
                        Locale.getDefault()
                    ).format(Date())
                }.jpg"
            )
            safeMDFile.copyTo(shareMDFile, overwrite = true)
            val mdImage = FileProvider.getUriForFile(
                context,
                "com.sujanix.truereadlink.fileprovider",
                shareMDFile
            )
            // Billing app gets 320 x 320, like kWh / kVAh (asked 6 Nov 2026; was full size).
            resizedForBillingApp(mdImage, "MD")
//                resizeAndStoreImage(requireContext(),mdImage)
//                clipData.addItem(ClipData.Item(mdImage))
        } else null

        if (mdImages != null) {
            clipData.addItem(ClipData.Item(mdImages))
        } else {
            clipData.addItem(ClipData.Item(null as Uri?))
        }


        // at index 3
        val pfImages = if (resolveStoredImage(pfImage) != null) {
            val pfOriginal = resolveStoredImage(pfImage)!!
            val safePFFile = File(
                outputDirectory,
                "upload_pf${
                    java.text.SimpleDateFormat(
                        "yyyy-MM-dd-HH-mm-ss-SSS",
                        Locale.getDefault()
                    ).format(Date())
                }.jpg"
            )
            pfOriginal.copyTo(safePFFile, overwrite = true)

            pfImage = if (safePFFile.exists()) addLatLongToImageAtBottom(
                safePFFile.toURI().toString(), latitude!!, longitude!!
            )
            else addLatLongToImageAtBottom(
                pfOriginal.toURI().toString(),
                latitude!!,
                longitude!!
            )
            Log.i("NEW_PATH", pfImage.toString())

            val sharePFFile = File(
                outputDirectory,
                "share_pf${
                    java.text.SimpleDateFormat(
                        "yyyy-MM-dd-HH-mm-ss-SSS",
                        Locale.getDefault()
                    ).format(Date())
                }.jpg"
            )
            safePFFile.copyTo(sharePFFile, overwrite = true)
            val pfImage = FileProvider.getUriForFile(
                context,
                "com.sujanix.truereadlink.fileprovider",
                sharePFFile
            )
            // Billing app gets 320 x 320, like kWh / kVAh (asked 6 Nov 2026; was full size).
            resizedForBillingApp(pfImage, "PF")
//                resizeAndStoreImage(requireContext(),pfImage)
//                clipData.addItem(ClipData.Item(pfImage))
        } else null
        if (pfImages != null) {
            clipData.addItem(ClipData.Item(pfImages))
        } else {
            clipData.addItem(ClipData.Item(null as Uri?))
        }



        return PreparedImages(
            kwhImage = kwhImage,
            kvahImage = kvahImage,
            mdImage = mdImage,
            pfImage = pfImage,
            clipData = clipData,
        )
    }
}
