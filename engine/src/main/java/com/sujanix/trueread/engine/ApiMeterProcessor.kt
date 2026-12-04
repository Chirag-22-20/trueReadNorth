package com.sujanix.trueread.engine

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import com.sujanix.trueread.engine.utils.AppLog as Log
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import java.math.BigDecimal
import java.util.Locale
import java.util.concurrent.TimeUnit

/** Executes the reading API inside the Engine and maps its response to the V2 contract. */
internal class ApiMeterProcessor {
    /**
     * The reading result (V2 contract), the confidence per character when the API sends
     * "Characters", and the server's v5 "Dirty" re-shoot flag (null when the server did not send it).
     */
    data class ApiReading(
        val result: String,
        val digits: List<DigitScore> = emptyList(),
        val dirty: Boolean? = null,
    )

    fun processDetailed(imageBytes: ByteArray, timeoutMs: Long): ApiReading {
        // API copy only: a 320x320 q95 JPEG (~33 KB) so the upload fits weak networks. The local
        // models read the full-size image; only this small downscaled copy goes to the server.
        val request = buildRequest(toApiJpeg(imageBytes))
        val client = OkHttpClient.Builder()
            .connectTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .readTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .writeTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .callTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .build()

        return try {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) return ApiReading("ERROR|API_HTTP_${response.code}")
                val result = JSONArray(body).optJSONObject(0) ?: return ApiReading("ERROR|API_EMPTY_RESPONSE")
                val reading = result.optString("Reading").trim()
                    .takeUnless { it.equals("null", ignoreCase = true) || it.equals("No dials found", ignoreCase = true) }
                    .orEmpty()
                val meterType = result.optString("Meter Type").trim().lowercase()
                val parameter = result.optString("Parameter").trim().lowercase()
                val spoof = result.optBoolean("Spoof", false)
                if (reading.isBlank() || runCatching { BigDecimal(reading) }.isFailure) return ApiReading("ERROR|API_NO_READING")
                if (meterType !in METER_TYPES || parameter !in PARAMETERS) return ApiReading("ERROR|API_INVALID_RESPONSE")
                // v5 server: "Confidence Score" is a number on a good read ("None"/null otherwise) and
                // "Dirty" a boolean re-shoot flag. Older servers send neither: confidence stays 0, dirty unknown.
                val confidence = result.optDouble("Confidence Score", 0.0).takeIf { it.isFinite() }?.coerceIn(0.0, 1.0) ?: 0.0
                val dirty = if (result.has("Dirty") && !result.isNull("Dirty")) result.optBoolean("Dirty") else null
                ApiReading(
                    String.format(Locale.US, "%s|%s|%s|%s|%.4f", reading, meterType, spoof, parameter, confidence),
                    // Newer API builds send "Characters" (ML team, 6 Nov 2026); older ones do not.
                    OnnxMeterPipeline.alignDigits(characters(result.optJSONArray("Characters")), reading),
                    dirty
                )
            }
        } catch (error: Exception) {
            Log.w(TAG, "API processing failed: ${error.javaClass.simpleName}")
            ApiReading("ERROR|API_${error.javaClass.simpleName}")
        } finally {
            imageBytes.fill(0)
        }
    }

    /** "Characters": [{"index":0,"char":"6","confidence":0.99}, ...] -> (char, confidence) in order. */
    private fun characters(array: JSONArray?): List<Pair<String, Float>> {
        if (array == null) return emptyList()
        return try {
            (0 until array.length()).map { i ->
                val o = array.getJSONObject(i)
                val confidence = o.getDouble("confidence").toFloat()
                if (!confidence.isFinite()) return emptyList()
                o.getString("char") to confidence
            }
        } catch (_: Exception) {
            emptyList() // unexpected shape: no per-digit scores, the reading itself is unaffected
        }
    }

    companion object {
        /**
         * Decode the camera JPEG, downscale to a 320x320 square and re-encode at q95 for the API
         * (~33 KB). An undecodable input is sent as-is rather than failing the whole API call.
         */
        internal fun toApiJpeg(imageBytes: ByteArray): ByteArray {
            val decoded = BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size) ?: return imageBytes
            // Apply EXIF so the 320x320 we POST is upright. The camera writes orientation in EXIF
            // (pixels stay in sensor orientation); the local path rotates the same way, so the
            // server must get the matching upright image or it reads a sideways meter.
            val src = try {
                val exif = ExifInterface(ByteArrayInputStream(imageBytes))
                val matrix = Matrix().apply {
                    if (exif.isFlipped) postScale(-1f, 1f)
                    postRotate(exif.rotationDegrees.toFloat())
                }
                if (matrix.isIdentity) decoded
                else Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
                    .also { if (it !== decoded) decoded.recycle() }
            } catch (e: Exception) {
                decoded
            }
            val scaled = Bitmap.createScaledBitmap(src, API_IMAGE_SIZE, API_IMAGE_SIZE, true)
            val out = ByteArrayOutputStream()
            try {
                scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            } finally {
                if (scaled !== src) scaled.recycle()
                src.recycle()
            }
            return out.toByteArray().also {
                Log.i(TAG, "API image ${API_IMAGE_SIZE}x$API_IMAGE_SIZE q$JPEG_QUALITY bytes=${it.size}")
            }
        }

        /** The 320x320 JPEG is the file part. */
        internal fun buildRequest(imageBytes: ByteArray): Request =
            Request.Builder().url(API_URL).post(
                MultipartBody.Builder()
                    .setType(MultipartBody.FORM)
                    .addFormDataPart("image", "meter.jpg", imageBytes.toRequestBody(JPEG_MEDIA_TYPE))
                    .build()
            ).build()

        private const val TAG = "ApiMeterProcessor"
        private const val API_URL = "https://bihar-router.true-read.com"
        /** API upload is a 320x320 square (the local path keeps the full-size image). */
        private const val API_IMAGE_SIZE = 320
        private const val JPEG_QUALITY = 95
        private val JPEG_MEDIA_TYPE = "image/jpeg".toMediaType()
        private val METER_TYPES = setOf("analog", "digital", "unknown")
        private val PARAMETERS = setOf("kwh", "kvah", "md", "pf")
    }
}
