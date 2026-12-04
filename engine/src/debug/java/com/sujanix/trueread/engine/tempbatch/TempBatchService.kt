package com.sujanix.trueread.engine.tempbatch

import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.os.Binder
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.os.Process
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import com.sujanix.trueread.engine.ApiMeterProcessor
import com.sujanix.trueread.engine.OnnxMeterPipeline
import okhttp3.OkHttpClient
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.util.Locale
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * TEMPORARY (23 Nov 2026), debug builds only: runs ONE path for a photo, without the router's
 * fallback, so the 20k dataset gets both an API and a local answer.
 */
class TempBatchService : Service() {
    private val inference = Executors.newSingleThreadExecutor()
    private var pipeline: OnnxMeterPipeline? = null // inference thread only
    private val client = OkHttpClient.Builder() // same 8 s limits as the app's API path
        .connectTimeout(API_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .readTimeout(API_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .writeTimeout(API_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .callTimeout(API_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .build()

    private val binder = object : ITempBatchEngine.Stub() {
        override fun readLocal(image: ParcelFileDescriptor): String {
            enforceTrustedCaller()
            return local(bytes(image)).toString()
        }

        override fun readApi(image: ParcelFileDescriptor): String {
            enforceTrustedCaller()
            return api(bytes(image)).toString()
        }
    }

    private fun bytes(fd: ParcelFileDescriptor) =
        ParcelFileDescriptor.AutoCloseInputStream(fd).use { it.readBytes() }

    private fun enforceTrustedCaller() {
        if (packageManager.checkSignatures(Binder.getCallingUid(), Process.myUid()) != PackageManager.SIGNATURE_MATCH)
            throw SecurityException("Caller is not authorised")
    }

    private fun local(jpeg: ByteArray): JSONObject {
        // Loads once, on the inference thread; not under the reading's time limit.
        val ready = try {
            inference.submit<OnnxMeterPipeline> {
                pipeline ?: OnnxMeterPipeline(applicationContext).also { pipeline = it }
            }.get()
        } catch (e: ExecutionException) {
            Log.w(TAG, "Local models not ready", e.cause)
            return JSONObject().put("not_ready", true).put("error", "LOCAL_NOT_READY: ${e.cause?.message}")
        }
        val task = inference.submit<JSONObject> {
            val bitmap = decode(jpeg) ?: return@submit JSONObject().put("error", "IMAGE_NOT_DECODED")
            val started = System.nanoTime()
            val r = ready.process(bitmap)
            JSONObject()
                .put("reading", r.reading)
                .put("meter_type", r.meterType)
                .put("parameter", r.parameter)
                .put("confidence", Math.round(r.ocrConfidence * 10_000f) / 10_000.0)
                .put("spoof", r.spoof)
                .put("dirty", r.dirty ?: JSONObject.NULL)
                .put("has_meter", r.hasMeter)
                .put("is_clean", r.isClean)
                .put("characters", r.digits.joinToString(" ") {
                    "${it.char}:${it.confidence?.let { p -> String.format(Locale.US, "%.4f", p) } ?: "-"}"
                })
                .put("time_ms", (System.nanoTime() - started) / 1_000_000)
        }
        return try {
            // Counts behind the other queued photos: long, it only guards a stuck run.
            task.get(LOCAL_GUARD_MS, TimeUnit.MILLISECONDS)
        } catch (_: TimeoutException) {
            task.cancel(false)
            runCatching { ready.cancel() }
            JSONObject().put("error", "LOCAL_TIMEOUT")
        } catch (e: ExecutionException) {
            JSONObject().put("error", "LOCAL_${e.cause?.javaClass?.simpleName}: ${e.cause?.message}")
        }
    }

    /** Same upload as the app's API path: 320x320 q95 JPEG, field "image". */
    private fun api(jpeg: ByteArray): JSONObject {
        val request = ApiMeterProcessor.buildRequest(ApiMeterProcessor.toApiJpeg(jpeg))
        val started = System.nanoTime()
        val out = JSONObject()
        try {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                out.put("http_code", response.code).put("raw_response", body)
                if (!response.isSuccessful) out.put("error", "API_HTTP_${response.code}")
            }
        } catch (e: Exception) {
            out.put("error", "API_${e.javaClass.simpleName}")
        }
        return out.put("time_ms", (System.nanoTime() - started) / 1_000_000)
    }

    /** Same decode as EngineRuntime.loadBitmap. */
    private fun decode(jpeg: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 3072) sample *= 2
        val bitmap = BitmapFactory.decodeByteArray(
            jpeg, 0, jpeg.size, BitmapFactory.Options().apply { inSampleSize = sample }
        ) ?: return null
        val exif = ExifInterface(ByteArrayInputStream(jpeg))
        val matrix = Matrix().apply {
            if (exif.isFlipped) postScale(-1f, 1f)
            postRotate(exif.rotationDegrees.toFloat())
        }
        return if (matrix.isIdentity) bitmap
        else Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onDestroy() {
        inference.execute { pipeline?.close(); pipeline = null }
        inference.shutdown()
        super.onDestroy()
    }

    private companion object {
        const val TAG = "TEMP_BATCH"
        const val API_TIMEOUT_MS = 8_000L
        const val LOCAL_GUARD_MS = 180_000L
    }
}
