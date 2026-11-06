package com.sujanix.trueread.engine

import android.content.Context
import android.graphics.Bitmap
import com.sujanix.trueread.engine.data.model.InstalledModelStore
import com.sujanix.trueread.engine.edge.BiharEdgeEngine
import com.sujanix.trueread.engine.edge.Contracts
import com.sujanix.trueread.engine.edge.MeterReading
import com.sujanix.trueread.engine.utils.AppLog as Log
import com.sujanix.trueread.engine.security.ModelCrypto
import com.sujanix.trueread.engine.security.ModelKeyManager
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.core.MatOfDouble
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import java.io.File
import java.util.Locale
import kotlin.math.max

/**
 * The Engine's local reading: the ML team's on-device pipeline ([BiharEdgeEngine], 6 Nov 2026)
 * behind the same API the Engine already used, so the reply to the app does not change
 * ("reading|meter-type|spoof|parameter|confidence", see [PipelineReading.toV2Contract]).
 *
 * Kept from the previous pipeline around it:
 *  - models are read from the encrypted active files (decrypted in memory, wiped after);
 *  - all 11 models load (in parallel) and are checked when this is built; any failure throws,
 *    so [EngineRuntime] rolls a new model update back as before;
 *  - photo size limits;
 *  - the reading clean-up per parameter ([normalizeReading], e.g. MD/PF "056" -> "0.56");
 *  - no reading ("No dials found" / "NA") is reported as "NA|unknown|...|kwh|0.0000".
 */
internal class OnnxMeterPipeline(context: Context) : AutoCloseable {
    private val appContext = context.applicationContext
    private val crypto = ModelCrypto(ModelKeyManager())
    private val edge: BiharEdgeEngine

    init {
        check(org.opencv.android.OpenCVLoader.initDebug()) { "OpenCV failed to initialize" }
        val startedAt = System.nanoTime()
        val engine = BiharEdgeEngine(
            modelDir = File(appContext.filesDir, ACTIVE_DIR).absolutePath,
            threads = INFERENCE_THREADS,
            openFile = { path ->
                val encrypted = File("$path.enc")
                check(encrypted.isFile && encrypted.length() > 0L) { "Encrypted model missing: ${encrypted.name}" }
                crypto.decryptFileToBytes(encrypted)
            },
            sameFileAs = InstalledModelStore(appContext).let { store ->
                sharedFiles { store.installed(it) }.also { shared ->
                    if (shared.isNotEmpty()) Log.i(TAG, "Same model file, one session: $shared")
                }.let { shared -> { model: String -> shared[model] ?: model } }
            },
        )
        try {
            engine.warm(failOnError = true)
            val warmedAt = System.nanoTime()
            engine.verify()
            Log.i(TAG, "LOAD_TIME warm=${(warmedAt - startedAt) / 1_000_000}ms " +
                "verify=${(System.nanoTime() - warmedAt) / 1_000_000}ms")
        } catch (error: Exception) {
            engine.close()
            throw IllegalStateException("ONNX pipeline initialization failed: ${error.message}", error)
        }
        edge = engine
        Log.i(TAG, "All ${Contracts.ALL_MODELS.size} ONNX sessions initialized (edge pipeline, " +
            "threads=$INFERENCE_THREADS) in ${(System.nanoTime() - startedAt) / 1_000_000} ms")
    }

    fun process(bitmap: Bitmap): PipelineReading {
        val bgr = bitmapToBgr(bitmap)
        try {
            val startedAt = System.nanoTime()
            val result = edge.read(bgr)
            Log.i(TAG, "[edge] reading=${result.reading} type=${result.meterType} parameter=${result.parameter} " +
                "confidence=${result.confidence} spoof=${result.spoof} spoofP=${result.spoofConfidence} " +
                "ms=${(System.nanoTime() - startedAt) / 1_000_000} digits=${digitsLog(result)}")
            return toPipelineReading(result, isClean(bgr))
        } finally {
            bgr.release()
        }
    }

    fun classifyImage(bitmap: Bitmap): Boolean {
        val bgr = bitmapToBgr(bitmap)
        return try { edge.isMeter(bgr).first } finally { bgr.release() }
    }

    fun isClean(bitmap: Bitmap): Boolean {
        val bgr = bitmapToBgr(bitmap)
        return try { isClean(bgr) } finally { bgr.release() }
    }

    private fun bitmapToBgr(bitmap: Bitmap): Mat {
        val rgba = Mat()
        val bgr = Mat()
        try {
            Utils.bitmapToMat(bitmap, rgba)
            when (rgba.channels()) {
                4 -> Imgproc.cvtColor(rgba, bgr, Imgproc.COLOR_RGBA2BGR)
                3 -> Imgproc.cvtColor(rgba, bgr, Imgproc.COLOR_RGB2BGR)
                else -> throw IllegalArgumentException("Unsupported bitmap channels: ${rgba.channels()}")
            }
        } catch (error: Exception) {
            bgr.release()
            throw error
        } finally {
            rgba.release()
        }
        enforceImageBounds(bgr)
        return bgr
    }

    private fun enforceImageBounds(image: Mat) {
        require(image.rows() >= INPUT_MIN_DIM && image.cols() >= INPUT_MIN_DIM) { "Image is too small" }
        val longest = max(image.rows(), image.cols())
        if (longest > INPUT_MAX_DIM) {
            val scale = INPUT_MAX_DIM.toDouble() / longest
            val resized = Mat()
            Imgproc.resize(image, resized, Size(image.cols() * scale, image.rows() * scale), 0.0, 0.0, Imgproc.INTER_AREA)
            resized.copyTo(image)
            resized.release()
        }
    }

    override fun close() {
        edge.close()
    }

    companion object {
        private const val TAG = "TrueReadOnnxPipeline"
        private const val ACTIVE_DIR = "trueread_models/active"
        private const val INPUT_MIN_DIM = 32
        private const val INPUT_MAX_DIM = 4096
        private const val DIRTY_STDDEV_MIN = 30.0

        /** The ML team's default (big cores), never more than the phone has. */
        private val INFERENCE_THREADS = minOf(4, Runtime.getRuntime().availableProcessors()).coerceAtLeast(1)

        /**
         * Models whose installed file is the same as an earlier model's (same SHA-256 and size),
         * mapped to that earlier model, so both use one session. A model without an install
         * record, or with its own file, is not in the map and loads its own file as before.
         */
        internal fun sharedFiles(installed: (String) -> InstalledModelStore.Installed?): Map<String, String> {
            val firstWithFile = HashMap<String, String>()
            val shared = LinkedHashMap<String, String>()
            for (model in Contracts.ALL_MODELS) {
                val file = installed(model)?.takeIf { it.sha256.isNotBlank() && it.size > 0L } ?: continue
                val first = firstWithFile.getOrPut("${file.sha256}|${file.size}") { model }
                if (first != model) shared[model] = first
            }
            return shared
        }

        /**
         * Log text of the model's confidence per character of its raw reading (before
         * [normalizeReading]), e.g. "6:0.99 3:0.98 5:0.71 0:0.99 weakest=5@2". Log only.
         */
        internal fun digitsLog(result: MeterReading): String {
            if (result.characters.isEmpty()) return "-"
            val chars = result.characters.joinToString(" ") {
                "${it.char}:${String.format(Locale.US, "%.2f", it.confidence)}"
            }
            val weakest = result.weakest?.let { " weakest=${it.char}@${it.index}" }.orEmpty()
            return chars + weakest
        }

        /** "No dials found" (no meter / no dial) and "NA" (unreadable) from the edge pipeline. */
        private const val EDGE_NO_DIALS = "No dials found"

        /**
         * The edge result as the Engine's [PipelineReading]: the reading cleaned up per parameter;
         * no reading -> "NA", "unknown", "kwh", 0 (as the previous pipeline reported it).
         */
        internal fun toPipelineReading(result: MeterReading, isClean: Boolean): PipelineReading {
            val noDials = result.reading == EDGE_NO_DIALS
            val reading = if (noDials || result.reading == "NA") "" else normalizeReading(result.reading, result.parameter)
            if (reading.isBlank()) {
                return PipelineReading("NA", "unknown", result.spoof, "kwh", 0f, !noDials, isClean)
            }
            return PipelineReading(
                reading = reading,
                meterType = result.meterType,
                spoof = result.spoof,
                parameter = result.parameter,
                ocrConfidence = result.confidence.coerceIn(0f, 1f),
                hasMeter = true,
                isClean = isClean
            )
        }

        internal fun isClean(bgr: Mat): Boolean {
            val gray = Mat()
            val mean = MatOfDouble()
            val stddev = MatOfDouble()
            try {
                Imgproc.cvtColor(bgr, gray, Imgproc.COLOR_BGR2GRAY)
                Core.meanStdDev(gray, mean, stddev)
                return (stddev.get(0, 0)?.firstOrNull() ?: 0.0) >= DIRTY_STDDEV_MIN
            } finally { gray.release(); mean.release(); stddev.release() }
        }

        internal fun normalizeReading(reading: String?, parameter: String?): String {
            val r = reading?.trim() ?: ""
            if (r.isEmpty() || r.any { it.isLetter() }) {
                return r
            }
            val text = StringBuilder(r.length)
            for (ch in r) {
                if (ch.isDigit() || ch == '.') {
                    text.append(ch)
                }
            }
            val cleaned = text.toString()
            if (cleaned.isEmpty()) {
                return r
            }
            val digits = cleaned.replace(".", "")
            if (digits.isEmpty()) {
                return digits
            }
            val p = parameter?.trim()?.uppercase(Locale.US) ?: ""

            if (p.isEmpty()) {
                val dc = cleaned.count { it == '.' }
                return when {
                    dc > 1 -> digits
                    dc == 0 -> cleaned
                    else -> {
                        val dotIndex = cleaned.indexOf('.')
                        if (dotIndex == 0 || dotIndex == cleaned.length - 1) {
                            digits
                        } else {
                            cleaned
                        }
                    }
                }
            }

            if (p == "KWH" || p == "KVAH") {
                val dc = cleaned.count { it == '.' }
                return when {
                    dc > 1 -> digits
                    dc == 1 -> {
                        val dotIndex = cleaned.indexOf('.')
                        val left = cleaned.substring(0, dotIndex)
                        val right = cleaned.substring(dotIndex + 1)
                        if (left.isEmpty() || right.isEmpty()) {
                            digits
                        } else if (left.length == 1 && right.length == 2) {
                            digits
                        } else if (left.length == 2 && right.length == 3) {
                            digits
                        } else {
                            cleaned
                        }
                    }
                    else -> digits
                }
            }

            if (p == "MD" || p == "PF") {
                val dc = cleaned.count { it == '.' }
                return when {
                    dc > 1 -> digits
                    dc == 1 -> {
                        val dotIndex = cleaned.indexOf('.')
                        val left = cleaned.substring(0, dotIndex)
                        val right = cleaned.substring(dotIndex + 1)
                        if (left.isEmpty() || right.isEmpty()) {
                            digits
                        } else {
                            cleaned
                        }
                    }
                    else -> {
                        if (digits.length == 3) {
                            digits.substring(0, 1) + "." + digits.substring(1)
                        } else {
                            digits
                        }
                    }
                }
            }

            return digits
        }
    }
}

internal data class PipelineReading(
    val reading: String,
    val meterType: String,
    val spoof: Boolean,
    val parameter: String,
    val ocrConfidence: Float,
    val hasMeter: Boolean,
    val isClean: Boolean
) {
    fun toV2Contract(): String = String.format(
        Locale.US,
        "%s|%s|%s|%s|%.4f",
        reading,
        meterType,
        spoof,
        parameter,
        ocrConfidence
    )
}
