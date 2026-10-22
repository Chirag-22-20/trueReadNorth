package com.sujanix.truereadlink.data.repository

import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.RequestBody.Companion.asRequestBody
import android.util.Log
import com.sujanix.truereadlink.data.model.KwhOcrResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.*
import org.json.JSONArray
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class KwhOcrRepository @Inject constructor(){
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .writeTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()
    suspend fun uploadImage(
        imageFile: File
    ): Result<KwhOcrResult> = withContext(Dispatchers.IO) {

        try {

            val imageRequestBody =
                imageFile.asRequestBody("image/jpeg".toMediaTypeOrNull())

            val requestBody = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart(
                    "image",
                    imageFile.name,
                    imageRequestBody
                )
                .build()

            val request = Request.Builder()
                .url("https://bihar-router.true-read.com")
                .post(requestBody)
                .build()

            Log.d(
                "KWH_API",
                "Uploading: ${imageFile.name} (${imageFile.length()} bytes)"
            )

            client.newCall(request).execute().use { response ->

                val responseBody = response.body?.string().orEmpty()

                if (!response.isSuccessful) {

                    Log.e(
                        "KWH_API",
                        "Upload failed: ${response.code}, $responseBody"
                    )

                    return@withContext Result.failure(
                        IOException(
                            "Upload failed: ${response.code}"
                        )
                    )
                }

                Log.d(
                    "KWH_API",
                    "Upload successful: $responseBody"
                )

                val firstObject = JSONArray(responseBody).optJSONObject(0)
                    ?: throw IOException("Reading API returned no result object")
                val apiReading = firstObject.optString("Reading", "").trim()
                    .takeUnless { it.equals("null", ignoreCase = true) }.orEmpty()
                val reading = if (apiReading.equals("No dials found", ignoreCase = true)) {
                    "Not Found"
                } else {
                    apiReading
                }
                val meterType = firstObject.optString("Meter Type", "").trim()
                val parameter = firstObject.optString("Parameter", "").trim()
                val spoof = firstObject.optBoolean("Spoof", false)

                Result.success(
                    KwhOcrResult(
                        reading = reading,
                        meterType = meterType,
                        parameter = parameter,
                        spoof = spoof
                    )
                )
            }

        } catch (e: Exception) {

            Log.e(
                "KWH_API",
                "API processing failed",
                e
            )

            Result.failure(e)
        }
    }
}
