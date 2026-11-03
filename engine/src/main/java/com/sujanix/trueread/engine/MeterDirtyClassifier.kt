package com.sujanix.trueread.engine

import android.content.Context
import android.graphics.Bitmap
import com.sujanix.trueread.engine.security.ModelCrypto
import org.opencv.android.Utils
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * The old app's meter dirty model (meter_dirty.tflite, asked 3 Nov 2026), run on every photo.
 *
 * Same input and decision as the old OCRModelExecutor.checkMeterDirty:
 *  - the photo resized to 224x224 with OpenCV (default bilinear), as ImageUtils.resizeBitmap did;
 *  - each R, G, B value as `value * (1f / 255 / 2) - 1`, exactly the old formula;
 *  - output [OK, Blurred]: the first highest score wins, index 0 means clean.
 *
 * Optional: it is not one of the 11 models the reading needs. Missing or failing, the result is
 * "unknown" and the reading goes on as before.
 */
internal class MeterDirtyClassifier private constructor(
    private val interpreter: Interpreter,
    /** TFLite reads the model from this buffer for as long as the interpreter lives. */
    private val modelBuffer: ByteBuffer
) : AutoCloseable {

    data class Result(val dirty: Boolean, val cleanScore: Float, val dirtyScore: Float)

    private var closed = false

    @Synchronized
    fun classify(bitmap: Bitmap): Result {
        check(!closed) { "Dirty model is closed" }
        val rgba = resizedRgba(bitmap)
        val input = ByteBuffer.allocateDirect(Float.SIZE_BYTES * INPUT_VALUES).order(ByteOrder.nativeOrder())
        val values = FloatArray(INPUT_VALUES)
        toInput(rgba, values)
        input.asFloatBuffer().put(values)
        input.rewind()
        val output = Array(1) { FloatArray(CLASS_COUNT) }
        interpreter.run(input, output)
        return decide(output[0])
    }

    @Synchronized
    override fun close() {
        if (closed) return
        closed = true
        interpreter.close()
        // Do not leave the decrypted model in memory longer than needed.
        modelBuffer.clear()
        while (modelBuffer.hasRemaining()) modelBuffer.put(0)
    }

    companion object {
        const val MODEL_ID = "meter_dirty"
        const val FILE_NAME = "meter_dirty.tflite"
        const val INPUT_SIZE = 224
        private const val CLASS_COUNT = 2
        private const val INPUT_VALUES = INPUT_SIZE * INPUT_SIZE * 3
        private const val ACTIVE_DIR = "trueread_models/active"

        /** The encrypted installed file, or null when it has not been downloaded yet. */
        fun installedFile(context: Context): File? =
            File(context.filesDir, "$ACTIVE_DIR/$FILE_NAME.enc").takeIf { it.isFile && it.length() > 0L }

        /** Null when the model is not installed. Throws when the file is there but cannot be used. */
        fun load(context: Context, crypto: ModelCrypto): MeterDirtyClassifier? {
            val file = installedFile(context) ?: return null
            check(org.opencv.android.OpenCVLoader.initDebug()) { "OpenCV failed to initialize" }
            val bytes = crypto.decryptFileToBytes(file)
            val buffer = try {
                ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).apply {
                    put(bytes)
                    rewind()
                }
            } finally {
                bytes.fill(0)
            }
            val interpreter = Interpreter(buffer, Interpreter.Options().setNumThreads(2))
            try {
                val input = interpreter.getInputTensor(0)
                val output = interpreter.getOutputTensor(0)
                check(
                    input.dataType() == DataType.FLOAT32 &&
                        input.shape().contentEquals(intArrayOf(1, INPUT_SIZE, INPUT_SIZE, 3))
                ) { "Dirty model input is ${input.dataType()} ${input.shape().contentToString()}, expected FLOAT32 [1, 224, 224, 3]" }
                check(
                    output.dataType() == DataType.FLOAT32 &&
                        output.shape().contentEquals(intArrayOf(1, CLASS_COUNT))
                ) { "Dirty model output is ${output.dataType()} ${output.shape().contentToString()}, expected FLOAT32 [1, 2]" }
            } catch (error: Exception) {
                interpreter.close()
                throw error
            }
            return MeterDirtyClassifier(interpreter, buffer)
        }

        /** RGBA bytes of the photo at 224x224 (OpenCV bilinear, like the old ImageUtils.resizeBitmap). */
        private fun resizedRgba(bitmap: Bitmap): ByteArray {
            val source = Mat()
            val resized = Mat()
            try {
                Utils.bitmapToMat(bitmap, source) // CV_8UC4, RGBA
                Imgproc.resize(source, resized, Size(INPUT_SIZE.toDouble(), INPUT_SIZE.toDouble()))
                val bytes = ByteArray(INPUT_SIZE * INPUT_SIZE * 4)
                resized.get(0, 0, bytes)
                return bytes
            } finally {
                source.release()
                resized.release()
            }
        }

        /** The old formula, value by value: R, G, B of each pixel, row by row. */
        internal fun toInput(rgba: ByteArray, out: FloatArray) {
            require(rgba.size / 4 * 3 == out.size) { "Expected ${out.size / 3} pixels" }
            var o = 0
            var p = 0
            while (o < out.size) {
                out[o++] = (rgba[p].toInt() and 0xFF) * (1f / 255 / 2) - 1
                out[o++] = (rgba[p + 1].toInt() and 0xFF) * (1f / 255 / 2) - 1
                out[o++] = (rgba[p + 2].toInt() and 0xFF) * (1f / 255 / 2) - 1
                p += 4
            }
        }

        /** The old decision: the first strictly highest score above 0 wins; index 0 ("OK") is clean. */
        internal fun decide(scores: FloatArray): Result {
            var maxPos = 0
            var maxConfidence = 0.0f
            for (i in scores.indices) {
                if (scores[i] > maxConfidence) {
                    maxConfidence = scores[i]
                    maxPos = i
                }
            }
            return Result(
                dirty = maxPos != 0,
                cleanScore = scores.getOrElse(0) { 0f },
                dirtyScore = scores.getOrElse(1) { 0f }
            )
        }
    }
}
