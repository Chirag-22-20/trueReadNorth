package com.sujanix.trueread.engine

import android.graphics.Bitmap
import com.sujanix.trueread.engine.utils.AppLog as Log
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import java.io.ByteArrayOutputStream
import java.math.BigDecimal
import java.util.concurrent.TimeUnit

/** Executes the reading API inside the Engine and maps its response to the V2 contract. */
internal class ApiMeterProcessor {
    fun process(bitmap: Bitmap, timeoutMs: Long): String {
        val imageBytes = ByteArrayOutputStream().use { output ->
            check(bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)) { "Unable to encode image" }
            output.toByteArray()
        }
        val requestBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                "image",
                "meter.jpg",
                imageBytes.toRequestBody(JPEG_MEDIA_TYPE)
            )
            .build()
        val client = OkHttpClient.Builder()
            .connectTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .readTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .writeTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .build()

        return try {
            client.newCall(Request.Builder().url(API_URL).post(requestBody).build()).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) return "ERROR|API_HTTP_${response.code}"
                val result = JSONArray(body).optJSONObject(0) ?: return "ERROR|API_EMPTY_RESPONSE"
                val reading = result.optString("Reading").trim()
                    .takeUnless { it.equals("null", ignoreCase = true) || it.equals("No dials found", ignoreCase = true) }
                    .orEmpty()
                val meterType = result.optString("Meter Type").trim().lowercase()
                val parameter = result.optString("Parameter").trim().lowercase()
                val spoof = result.optBoolean("Spoof", false)
                if (reading.isBlank() || runCatching { BigDecimal(reading) }.isFailure) return "ERROR|API_NO_READING"
                if (meterType !in METER_TYPES || parameter !in PARAMETERS) return "ERROR|API_INVALID_RESPONSE"
                String.format("%s|%s|%s|%s|0.0000", reading, meterType, spoof, parameter)
            }
        } catch (error: Exception) {
            Log.w(TAG, "API processing failed: ${error.javaClass.simpleName}")
            "ERROR|API_${error.javaClass.simpleName}"
        } finally {
            imageBytes.fill(0)
        }
    }

    companion object {
        private const val TAG = "ApiMeterProcessor"
        private const val API_URL = "https://bihar-router.true-read.com"
        private const val JPEG_QUALITY = 95
        private val JPEG_MEDIA_TYPE = "image/jpeg".toMediaType()
        private val METER_TYPES = setOf("analog", "digital", "unknown")
        private val PARAMETERS = setOf("kwh", "kvah", "md", "pf")
    }
}
