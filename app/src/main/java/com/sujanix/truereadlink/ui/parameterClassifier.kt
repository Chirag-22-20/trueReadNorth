package com.sujanix.truereadlink.ui

import android.content.Context
import android.graphics.Bitmap
import org.tensorflow.lite.Interpreter
import org.tensorflow.lite.support.common.FileUtil
import org.tensorflow.lite.support.tensorbuffer.TensorBuffer
import java.nio.ByteBuffer
import java.nio.ByteOrder

class ParameterClassifire(context : Context) {
    private var interpreter: Interpreter
    private val inputShape: IntArray
    private val outputShape: IntArray
    private val classNames = listOf("kvah", "kwh", "md", "pf")

    init {
        val model = FileUtil.loadMappedFile(context, "parameter_classification_float32.tflite")
        interpreter = Interpreter(model)
        inputShape = interpreter.getInputTensor(0).shape() // [1, height, width, 3]
        outputShape = interpreter.getOutputTensor(0).shape()
    }

    fun classify(bitmap: Bitmap): Pair<String, Float> {
        // Resize the image to model input size
        val resized = Bitmap.createScaledBitmap(bitmap, inputShape[2], inputShape[1], true)

        // Convert Bitmap → ByteBuffer (normalized to [0,1])
        val inputBuffer = convertBitmapToByteBuffer(resized)

        // Prepare output buffer
        val outputBuffer = TensorBuffer.createFixedSize(outputShape, org.tensorflow.lite.DataType.FLOAT32)

        // Run inference
        interpreter.run(inputBuffer, outputBuffer.buffer.rewind())

        val outputArray = outputBuffer.floatArray
        val maxIndex = outputArray.indices.maxByOrNull { outputArray[it] } ?: -1
        val confidence = if (maxIndex != -1) outputArray[maxIndex] else 0f
        val predictedClass = if (maxIndex in classNames.indices) classNames[maxIndex] else "Unknown"

        return predictedClass to confidence
    }

    private fun convertBitmapToByteBuffer(bitmap: Bitmap): ByteBuffer {
        val inputSize = inputShape[1] * inputShape[2] * 3
        val byteBuffer = ByteBuffer.allocateDirect(4 * inputSize)
        byteBuffer.order(ByteOrder.nativeOrder())

        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        for (pixel in pixels) {
            val r = ((pixel shr 16) and 0xFF) / 255.0f
            val g = ((pixel shr 8) and 0xFF) / 255.0f
            val b = (pixel and 0xFF) / 255.0f
            byteBuffer.putFloat(r)
            byteBuffer.putFloat(g)
            byteBuffer.putFloat(b)
        }
        return byteBuffer
    }

}