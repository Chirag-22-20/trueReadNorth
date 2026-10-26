package com.sujanix.trueread.engine

import android.content.Context
import android.graphics.Bitmap
import com.sujanix.trueread.engine.utils.AppLog as Log
import com.sujanix.trueread.engine.security.ModelCrypto
import com.sujanix.trueread.engine.security.ModelKeyManager
import ai.onnxruntime.OnnxJavaType
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfDouble
import org.opencv.core.Rect
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Single-image port of the local Python model pipeline. All ONNX model stages live here. */
internal class OnnxMeterPipeline(context: Context) : AutoCloseable {
    private val appContext = context.applicationContext
    private val environment = OrtEnvironment.getEnvironment()
    private val crypto = ModelCrypto(ModelKeyManager())
    private val sessions = linkedMapOf<String, OrtSession>()

    init {
        check(org.opencv.android.OpenCVLoader.initDebug()) { "OpenCV failed to initialize" }
        try {
            val options = OrtSession.SessionOptions().apply {
                setIntraOpNumThreads(2)
                setInterOpNumThreads(1)
            }
            try {
                for (model in MODELS) {
                    val sharedSession = if (model.id.startsWith("analog-ocr-") && model.id != "analog-ocr-short") {
                        sessions["analog-ocr-short"]
                    } else null
                    if (sharedSession != null) {
                        validateSession(model, sharedSession)
                        sessions[model.id] = sharedSession
                        Log.i(TAG, "Reusing shared dynamic analog OCR session for ${model.id}")
                        continue
                    }
                    val encrypted = File(appContext.filesDir, "$ACTIVE_DIR/${model.fileName}.enc")
                    check(encrypted.isFile && encrypted.length() > 0L) {
                        "Encrypted model missing: ${model.fileName}"
                    }
                    val bytes = crypto.decryptFileToBytes(encrypted)
                    try {
                        val session = environment.createSession(bytes, options)
                        validateSession(model, session)
                        sessions[model.id] = session
                        Log.i(TAG, "Loaded ${model.id}: in=${session.inputNames} out=${session.outputNames}")
                    } finally {
                        bytes.fill(0)
                    }
                }
            } finally {
                options.close()
            }
            warmupModels()
            Log.i(TAG, "All ${sessions.size} ONNX sessions initialized")
        } catch (error: Exception) {
            close()
            throw IllegalStateException("ONNX pipeline initialization failed: ${error.message}", error)
        }
    }

    fun process(bitmap: Bitmap): PipelineReading {
        val image = Mat()
        val bgr = Mat()
        var dialCrops: List<DialCrop> = emptyList()
        try {
            Utils.bitmapToMat(bitmap, image)
            when (image.channels()) {
                4 -> Imgproc.cvtColor(image, bgr, Imgproc.COLOR_RGBA2BGR)
                3 -> Imgproc.cvtColor(image, bgr, Imgproc.COLOR_RGB2BGR)
                else -> throw IllegalArgumentException("Unsupported camera image channels: ${image.channels()}")
            }
            enforceImageBounds(bgr)

            val spoofProbability = spoofProbability(bgr)
            val spoof = spoofProbability >= SPOOF_THRESHOLD
            Log.i(TAG, "[spoof_clf] probability=$spoofProbability flagged=$spoof")

            val meterProbability = meterProbability(bgr)
            val hasMeter = meterProbability >= METER_THRESHOLD
            Log.i(TAG, "[meter_presence] probability=$meterProbability hasMeter=$hasMeter")
            if (!hasMeter) return PipelineReading("NA", "unknown", spoof, "kwh", 0f, false, isClean(bgr))

            dialCrops = detectDials(bgr)
            Log.i(TAG, "[dial-obb] accepted=${dialCrops.size}")
            if (dialCrops.isEmpty()) return PipelineReading("NA", "unknown", spoof, "kwh", 0f, true, isClean(bgr))

            val readings = dialCrops.map { dial ->
                val meterType = classifyDial(dial.crop)
                val digital = readOcr(dial.crop, analog = false)
                val deskewCandidate = if (digital.text.isBlank() || digital.minConfidence < DESKEW_RETRY_CONF) {
                    val (deskewed, angle) = correctSkew(dial.crop)
                    try {
                        if (abs(angle) >= DESKEW_RETRY_ANGLE || digital.text.isBlank()) {
                            readOcr(deskewed, analog = false).copy(source = "digital_deskew")
                        } else null
                    } finally { deskewed.release() }
                } else null

                var chosen = digital
                if (deskewCandidate != null && isBetterSameModel(deskewCandidate, chosen)) chosen = deskewCandidate

                // Analog OCR is tried only when the dial is classified as analog (match app.py behavior).
                if (meterType == "analog") {
                    val rawAnalog = readOcr(dial.crop, analog = true)
                    val analog = rawAnalog.copy(
                        confidence = rawAnalog.confidence * min(rawAnalog.text.length, 7) / 7f,
                        minConfidence = rawAnalog.minConfidence * min(rawAnalog.text.length, 7) / 7f,
                        source = "analog"
                    )
                    if (analog.text.isNotBlank() && analog.text.length >= DIGITAL_MIN_LEN &&
                        analog.confidence >= DIGITAL_MIN_CONF &&
                        analog.confidence > chosen.confidence + CONFIDENCE_MARGIN
                    ) chosen = analog
                }

            val parameter = if (chosen.source == "analog") "kwh" else classifyParameter(dial.crop)
            val normalizedChosen = chosen.copy(text = normalizeReading(chosen.text, parameter))
            Log.i(TAG, "[dial] type=$meterType reading=${normalizedChosen.text} " +
                "winner=${chosen.source} confidence=${chosen.confidence} parameter=$parameter")
            normalizedChosen to parameter
            }

            val best = readings.maxByOrNull { it.first.confidence }
            val candidate = best?.first
            if (candidate == null || candidate.text.isBlank()) {
                return PipelineReading("NA", "unknown", spoof, "kwh", 0f, true, isClean(bgr))
            }
            val outputType = if (candidate.source == "analog") "analog" else "digital"
            val normalizedReading = normalizeReading(candidate.text, best.second)
            return PipelineReading(
                reading = normalizedReading,
                meterType = outputType,
                spoof = spoof,
                parameter = best.second,
                ocrConfidence = candidate.confidence.coerceIn(0f, 1f),
                hasMeter = true,
                isClean = isClean(bgr)
            )
        } finally {
            dialCrops.forEach { it.crop.release() }
            image.release()
            bgr.release()
        }
    }

    fun classifyImage(bitmap: Bitmap): Boolean {
        val bgr = bitmapToBgr(bitmap)
        return try { meterProbability(bgr) >= METER_THRESHOLD } finally { bgr.release() }
    }

    fun isClean(bitmap: Bitmap): Boolean {
        val bgr = bitmapToBgr(bitmap)
        return try { isClean(bgr) } finally { bgr.release() }
    }

    private fun meterProbability(bgr: Mat): Float {
        val rgb = resizedRgb(bgr, 256, 256)
        return try {
            val values = rgbToNchw(rgb, raw = true)
            val output = runFloat("meter_presence", "images", "meter_probability", values, longArrayOf(1, 3, 256, 256))
            output.values.firstOrNull() ?: 0f
        } finally { rgb.release() }
    }

    private fun spoofProbability(bgr: Mat): Float {
        val rgb = resizedRgb(bgr, 256, 256)
        return try {
            val output = runBytes("spoof_clf", "images", "probabilities", rgb, longArrayOf(1, 256, 256, 3))
            output.values.getOrElse(1) { 0f }
        } finally { rgb.release() }
    }

    private fun detectDials(bgr: Mat): List<DialCrop> {
        val originalWidth = bgr.cols()
        val originalHeight = bgr.rows()
        val scale = min(DETECT_SIZE.toDouble() / originalHeight, DETECT_SIZE.toDouble() / originalWidth)
        val resizedWidth = max(1, (originalWidth * scale).toInt())
        val resizedHeight = max(1, (originalHeight * scale).toInt())
        val resized = Mat()
        val canvas = Mat(DETECT_SIZE, DETECT_SIZE, CvType.CV_8UC3, Scalar(114.0, 114.0, 114.0))
        val rgb = Mat()
        try {
            Imgproc.cvtColor(bgr, rgb, Imgproc.COLOR_BGR2RGB)
            Imgproc.resize(rgb, resized, Size(resizedWidth.toDouble(), resizedHeight.toDouble()), 0.0, 0.0, Imgproc.INTER_LINEAR)
            val padX = (DETECT_SIZE - resizedWidth) / 2
            val padY = (DETECT_SIZE - resizedHeight) / 2
            val contentRegion = canvas.submat(Rect(padX, padY, resizedWidth, resizedHeight))
            try { resized.copyTo(contentRegion) } finally { contentRegion.release() }
            val tensor = rgbToNchw(canvas, raw = false)
            val output = runFloat("dial-obb", "images", "output0", tensor, longArrayOf(1, 3, DETECT_SIZE.toLong(), DETECT_SIZE.toLong()))
            val rowWidth = output.shape.lastOrNull()?.toInt() ?: 7
            check(rowWidth == 7 && output.values.size % rowWidth == 0) {
                "dial-obb output must be [batch, detections, 7], got ${output.shape.contentToString()}"
            }
            val crops = ArrayList<DialCrop>()
            for (offset in output.values.indices step rowWidth) {
                val score = output.values[offset + 4]
                if (score <= DETECTOR_CONF) continue
                val cx = output.values[offset]
                val cy = output.values[offset + 1]
                val width = output.values[offset + 2]
                val height = output.values[offset + 3]
                val x1 = (((cx - width / 2f - padX) / scale).toInt()).coerceIn(0, originalWidth - 1)
                val y1 = (((cy - height / 2f - padY) / scale).toInt()).coerceIn(0, originalHeight - 1)
                val x2 = (((cx + width / 2f - padX) / scale).toInt()).coerceIn(0, originalWidth - 1)
                val y2 = (((cy + height / 2f - padY) / scale).toInt()).coerceIn(0, originalHeight - 1)
                if (x2 > x1 && y2 > y1) {
                    val crop = Mat(bgr, Rect(x1, y1, x2 - x1, y2 - y1)).clone()
                    crops += DialCrop(crop, score)
                }
            }
            return crops.sortedByDescending { it.score }.take(MAX_DIALS).also { kept ->
                crops.filterNot { it in kept }.forEach { it.crop.release() }
            }
        } finally {
            resized.release(); canvas.release(); rgb.release()
        }
    }

    private fun classifyDial(bgr: Mat): String {
        val rgb = resizedRgb(bgr, 288, 96)
        return try {
            val output = runBytes("meter_classifier", "images", "probabilities", rgb, longArrayOf(1, 96, 288, 3))
            val probabilities = softmax(output.values)
            if (probabilities.indices.maxByOrNull { probabilities[it] } == 0) "analog" else "digital"
        } finally { rgb.release() }
    }

    private fun classifyParameter(bgr: Mat): String {
        val gray = Mat()
        val resized = Mat()
        return try {
            Imgproc.cvtColor(bgr, gray, Imgproc.COLOR_BGR2GRAY)
            Imgproc.resize(gray, resized, Size(256.0, 256.0), 0.0, 0.0, Imgproc.INTER_LINEAR)
            val bytes = ByteArray(256 * 256)
            resized.get(0, 0, bytes)
            val output = runBytes("parameter_clf", "images", "probabilities", bytes, longArrayOf(1, 256, 256, 1))
            val index = output.values.indices.maxByOrNull { output.values[it] } ?: return PARAMETER_DEFAULT
            if (output.values[index] < PARAMETER_MIN_CONF) PARAMETER_DEFAULT else PARAMETER_CLASSES[index]
        } finally { gray.release(); resized.release() }
    }

    private fun readOcr(bgr: Mat, analog: Boolean): OcrCandidate {
        val rgb = Mat()
        Imgproc.cvtColor(bgr, rgb, Imgproc.COLOR_BGR2RGB)
        try {
            val aspectRatio = rgb.cols().toFloat() / max(1, rgb.rows())
            val bin = if (analog) {
                when { aspectRatio < 3f -> OcrBin("analog-ocr-short", 64, 192); aspectRatio < 4f -> OcrBin("analog-ocr-medium", 64, 256); else -> OcrBin("analog-ocr-long", 64, 352) }
            } else {
                when { aspectRatio < 2.5f -> OcrBin("svtrv2-short", 96, 240); aspectRatio < 3.1f -> OcrBin("svtrv2-medium", 96, 304); else -> OcrBin("svtrv2-long", 96, 408) }
            }
            val tensor = fitPadNchw(rgb, bin.height, bin.width, edgePadding = !analog)
            val inputName = if (analog) "image" else "image"
            val outputName = "logits"
            val output = runFloat(bin.model, inputName, outputName, tensor, longArrayOf(1, 3, bin.height.toLong(), bin.width.toLong()))
            val classCount = output.shape.lastOrNull()?.toInt() ?: CTC_CLASSES
            check(classCount == CTC_CLASSES) { "${bin.model} expected $CTC_CLASSES CTC classes, got ${output.shape.contentToString()}" }
            val timeSteps = output.values.size / classCount
            val decoded = ctcDecode(output.values, timeSteps, classCount)
            return OcrCandidate(decoded.text, decoded.confidence, decoded.minimumConfidence, if (analog) "analog" else "digital")
        } finally { rgb.release() }
    }

    private fun ctcDecode(logits: FloatArray, timeSteps: Int, classCount: Int): DecodedText {
        val chars = StringBuilder()
        val confidences = ArrayList<Float>()
        var previous = -1
        for (t in 0 until timeSteps) {
            val start = t * classCount
            var maxIndex = 0
            var maxValue = Float.NEGATIVE_INFINITY
            for (index in 0 until classCount) {
                val value = logits[start + index]
                if (value > maxValue) { maxValue = value; maxIndex = index }
            }
            if (maxIndex != 0 && maxIndex != previous && maxIndex in 1..ALPHABET.length) {
                chars.append(ALPHABET[maxIndex - 1])
                confidences += kotlin.math.exp(maxValue)
            }
            previous = maxIndex
        }
        val confidence = if (confidences.isEmpty()) 0f else confidences.average().toFloat()
        val minimum = confidences.minOrNull() ?: 0f
        return DecodedText(chars.toString(), confidence, minimum)
    }

    private fun correctSkew(image: Mat): Pair<Mat, Float> {
        if (image.rows() < 50 || image.cols() < 50) return image.clone() to 0f
        val gray = Mat()
        val edges = Mat()
        val lines = Mat()
        try {
            Imgproc.cvtColor(image, gray, Imgproc.COLOR_BGR2GRAY)
            val longest = max(gray.rows(), gray.cols())
            if (longest > 640) Imgproc.resize(gray, gray, Size(gray.cols() * 640.0 / longest, gray.rows() * 640.0 / longest))
            val angles = ArrayList<Double>()
            for ((low, high) in CANNY_THRESHOLDS) {
                Imgproc.Canny(gray, edges, low.toDouble(), high.toDouble(), 3)
                Imgproc.HoughLines(edges, lines, 1.0, Math.PI / 180.0, 70)
                for (row in 0 until lines.rows()) {
                    val theta = lines.get(row, 0)?.getOrNull(1) ?: continue
                    val angle = Math.toDegrees(theta) - 90.0
                    if (angle > -45 && angle < 45) angles += angle
                }
                if (angles.isNotEmpty()) break
            }
            if (angles.isEmpty()) return image.clone() to 0f
            angles.sort()
            val angle = angles[angles.size / 2].toFloat()
            if (abs(angle) < DESKEW_MIN_ANGLE) return image.clone() to 0f
            val center = org.opencv.core.Point(image.cols() * .5, image.rows() * .5)
            val matrix = Imgproc.getRotationMatrix2D(center, angle.toDouble(), 1.0)
            val rotated = Mat()
            Imgproc.warpAffine(image, rotated, matrix, Size(image.cols().toDouble(), image.rows().toDouble()), Imgproc.INTER_LANCZOS4, Core.BORDER_REFLECT_101)
            matrix.release()
            return rotated to angle
        } finally { gray.release(); edges.release(); lines.release() }
    }

    private fun isClean(bgr: Mat): Boolean {
        val gray = Mat()
        val mean = MatOfDouble()
        val stddev = MatOfDouble()
        try {
            Imgproc.cvtColor(bgr, gray, Imgproc.COLOR_BGR2GRAY)
            Core.meanStdDev(gray, mean, stddev)
            return (stddev.get(0, 0)?.firstOrNull() ?: 0.0) >= DIRTY_STDDEV_MIN
        } finally { gray.release(); mean.release(); stddev.release() }
    }

    private fun runFloat(model: String, inputName: String, outputName: String, values: FloatArray, shape: LongArray): TensorOutput {
        val buffer = ByteBuffer.allocateDirect(values.size * Float.SIZE_BYTES).order(ByteOrder.nativeOrder()).asFloatBuffer()
        buffer.put(values).rewind()
        val tensor = OnnxTensor.createTensor(environment, buffer, shape)
        return try {
            sessions.getValue(model).run(mapOf(inputName to tensor)).use { result ->
                val output = result.get(outputName).orElseThrow { IllegalStateException("Missing output $outputName for $model") } as OnnxTensor
                val floatBuffer = output.floatBuffer ?: throw IllegalStateException("$model output is not float")
                val out = FloatArray(floatBuffer.remaining())
                floatBuffer.get(out)
                TensorOutput(out, (output.info as TensorInfo).shape)
            }
        } finally { tensor.close() }
    }

    private fun runBytes(model: String, inputName: String, outputName: String, mat: Mat, shape: LongArray): TensorOutput {
        val bytes = ByteArray(mat.total().toInt() * mat.channels())
        mat.get(0, 0, bytes)
        return runBytes(model, inputName, outputName, bytes, shape)
    }

    private fun runBytes(model: String, inputName: String, outputName: String, bytes: ByteArray, shape: LongArray): TensorOutput {
        val buffer = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder())
        buffer.put(bytes).rewind()
        val tensor = OnnxTensor.createTensor(environment, buffer, shape, OnnxJavaType.UINT8)
        return try {
            sessions.getValue(model).run(mapOf(inputName to tensor)).use { result ->
                val output = result.get(outputName).orElseThrow { IllegalStateException("Missing output $outputName for $model") } as OnnxTensor
                val floatBuffer = output.floatBuffer ?: throw IllegalStateException("$model output is not float")
                val out = FloatArray(floatBuffer.remaining())
                floatBuffer.get(out)
                TensorOutput(out, (output.info as TensorInfo).shape)
            }
        } finally { tensor.close() }
    }

    private fun validateSession(model: ModelSpec, session: OrtSession) {
        check(session.inputNames == setOf(model.inputName)) {
            "${model.id} inputs ${session.inputNames} did not match ${model.inputName}"
        }
        check(model.outputName in session.outputNames) {
            "${model.id} is missing output ${model.outputName}; has ${session.outputNames}"
        }
        val tensorInfo = session.inputInfo.getValue(model.inputName).info as? TensorInfo
            ?: throw IllegalStateException("${model.id} input is not a tensor")
        val actual = tensorInfo.shape
        if (model.expectedShape != null && actual.size == model.expectedShape.size) {
            model.expectedShape.forEachIndexed { index, expected ->
                if (actual[index] > 0 && expected > 0) check(actual[index] == expected) {
                    "${model.id} input shape ${actual.contentToString()} conflicts with Python contract ${model.expectedShape.contentToString()}"
                }
            }
        }
    }

    private fun warmupModels() {
        for (model in MODELS) {
            val shape = model.expectedShape ?: continue
            val elementCount = shape.fold(1L) { count, dimension ->
                count * if (dimension > 0) dimension else 1L
            }.toInt()
            val output = if (model.id in UINT8_MODELS) {
                runBytes(model.id, model.inputName, model.outputName, ByteArray(elementCount), shape)
            } else {
                runFloat(model.id, model.inputName, model.outputName, FloatArray(elementCount), shape)
            }
            check(output.values.isNotEmpty()) { "${model.id} returned no warmup output" }
            Log.i(TAG, "Warmup ${model.id}: outputShape=${output.shape.contentToString()}")
        }
    }

    private fun bitmapToBgr(bitmap: Bitmap): Mat {
        val rgba = Mat()
        val bgr = Mat()
        Utils.bitmapToMat(bitmap, rgba)
        when (rgba.channels()) {
            4 -> Imgproc.cvtColor(rgba, bgr, Imgproc.COLOR_RGBA2BGR)
            3 -> Imgproc.cvtColor(rgba, bgr, Imgproc.COLOR_RGB2BGR)
            else -> throw IllegalArgumentException("Unsupported bitmap channels: ${rgba.channels()}")
        }
        rgba.release()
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

    private fun resizedRgb(bgr: Mat, width: Int, height: Int): Mat {
        val rgb = Mat()
        val resized = Mat()
        Imgproc.cvtColor(bgr, rgb, Imgproc.COLOR_BGR2RGB)
        Imgproc.resize(rgb, resized, Size(width.toDouble(), height.toDouble()), 0.0, 0.0, Imgproc.INTER_LINEAR)
        rgb.release()
        return resized
    }

    private fun rgbToNchw(rgb: Mat, raw: Boolean): FloatArray {
        val bytes = ByteArray(rgb.total().toInt() * 3)
        rgb.get(0, 0, bytes)
        val plane = rgb.rows() * rgb.cols()
        val result = FloatArray(plane * 3)
        for (pixel in 0 until plane) {
            for (channel in 0..2) {
                val value = (bytes[pixel * 3 + channel].toInt() and 0xff).toFloat()
                result[channel * plane + pixel] = if (raw) value else value / 255f
            }
        }
        return result
    }

    private fun fitPadNchw(rgb: Mat, targetHeight: Int, targetWidth: Int, edgePadding: Boolean): FloatArray {
        val scale = min(targetWidth.toDouble() / rgb.cols(), targetHeight.toDouble() / rgb.rows())
        val width = max(1, (rgb.cols() * scale).roundToInt())
        val height = max(1, (rgb.rows() * scale).roundToInt())
        val resized = Mat()
        val canvas = Mat(targetHeight, targetWidth, CvType.CV_8UC3, Scalar(0.0, 0.0, 0.0))
        try {
            Imgproc.resize(rgb, resized, Size(width.toDouble(), height.toDouble()), 0.0, 0.0,
                if (scale < 1) Imgproc.INTER_AREA else Imgproc.INTER_LINEAR)
            val x = (targetWidth - width) / 2
            val y = (targetHeight - height) / 2
            if (edgePadding) {
                Core.copyMakeBorder(resized, canvas, y, targetHeight - height - y, x,
                    targetWidth - width - x, Core.BORDER_REPLICATE)
            } else {
                val contentRegion = canvas.submat(Rect(x, y, width, height))
                try { resized.copyTo(contentRegion) } finally { contentRegion.release() }
            }
            val values = rgbToNchw(canvas, raw = false)
            for (i in values.indices) values[i] = (values[i] - .5f) / .5f
            return values
        } finally { resized.release(); canvas.release() }
    }

    private fun softmax(values: FloatArray): FloatArray {
        val maxValue = values.maxOrNull() ?: 0f
        val exp = FloatArray(values.size) { kotlin.math.exp(values[it] - maxValue) }
        val sum = exp.sum().coerceAtLeast(Float.MIN_VALUE)
        return FloatArray(exp.size) { exp[it] / sum }
    }

    private fun isBetterSameModel(challenger: OcrCandidate, incumbent: OcrCandidate): Boolean =
        challenger.text.isNotBlank() &&
            challenger.text.length >= incumbent.text.length &&
            challenger.confidence > incumbent.confidence

    private fun normalizeReading(reading: String?, parameter: String?): String {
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

    override fun close() {
        sessions.values.toSet().forEach { session ->
            try { session.close() } catch (error: Exception) { Log.w(TAG, "Session close failed", error) }
        }
        sessions.clear()
    }

    private data class ModelSpec(
        val id: String,
        val fileName: String,
        val inputName: String,
        val outputName: String,
        val expectedShape: LongArray?
    )
    private data class TensorOutput(val values: FloatArray, val shape: LongArray)
    private data class DialCrop(val crop: Mat, val score: Float)
    private data class OcrBin(val model: String, val height: Int, val width: Int)
    private data class DecodedText(val text: String, val confidence: Float, val minimumConfidence: Float)
    private data class OcrCandidate(
        val text: String,
        val confidence: Float,
        val minConfidence: Float,
        val source: String
    )

    companion object {
        private const val TAG = "TrueReadOnnxPipeline"
        private const val ACTIVE_DIR = "trueread_models/active"
        private const val DETECT_SIZE = 352
        private const val MAX_DIALS = 64
        private const val METER_THRESHOLD = 0.01f
        private const val DETECTOR_CONF = 0.25f
        private const val SPOOF_THRESHOLD = 0.99f
        private const val DIGITAL_MIN_CONF = 0.30f
        private const val DIGITAL_MIN_LEN = 4
        private const val CONFIDENCE_MARGIN = 0.05f
        private const val DESKEW_RETRY_CONF = 0.7f
        private const val DESKEW_RETRY_ANGLE = 1.5f
        private const val DESKEW_MIN_ANGLE = 2f
        private const val DIRTY_STDDEV_MIN = 30.0
        private const val INPUT_MIN_DIM = 32
        private const val INPUT_MAX_DIM = 4096
        private const val CTC_CLASSES = 12
        private const val PARAMETER_MIN_CONF = 0.0f
        private const val PARAMETER_DEFAULT = "kwh"
        private const val ANALOG_FALLBACK = false
        private val ALPHABET = "0123456789."
        private val PARAMETER_CLASSES = listOf("kvah", "kwh", "md", "pf")
        private val CANNY_THRESHOLDS = listOf(30 to 100, 10 to 80, 50 to 150, 70 to 200)
        private val UINT8_MODELS = setOf("meter_classifier", "spoof_clf", "parameter_clf")
        private val MODELS = listOf(
            ModelSpec("meter_presence", "meter_presence.int8.onnx", "images", "meter_probability", longArrayOf(1, 3, 256, 256)),
            ModelSpec("dial-obb", "dial-obb.int8.onnx", "images", "output0", longArrayOf(1, 3, 352, 352)),
            ModelSpec("meter_classifier", "meter_classifier.int8.onnx", "images", "probabilities", longArrayOf(1, 96, 288, 3)),
            ModelSpec("svtrv2-short", "svtrv2-short.int8.onnx", "image", "logits", longArrayOf(1, 3, 96, 240)),
            ModelSpec("svtrv2-medium", "svtrv2-medium.int8.onnx", "image", "logits", longArrayOf(1, 3, 96, 304)),
            ModelSpec("svtrv2-long", "svtrv2-long.int8.onnx", "image", "logits", longArrayOf(1, 3, 96, 408)),
            ModelSpec("analog-ocr-short", "analog-ocr-short.int8.onnx", "image", "logits", longArrayOf(1, 3, 64, 192)),
            ModelSpec("analog-ocr-medium", "analog-ocr-medium.int8.onnx", "image", "logits", longArrayOf(1, 3, 64, 256)),
            ModelSpec("analog-ocr-long", "analog-ocr-long.int8.onnx", "image", "logits", longArrayOf(1, 3, 64, 352)),
            ModelSpec("spoof_clf", "spoof_clf.int8.onnx", "images", "probabilities", longArrayOf(1, 256, 256, 3)),
            ModelSpec("parameter_clf", "parameter_clf.int8.onnx", "images", "probabilities", longArrayOf(1, 256, 256, 1))
        )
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
