package com.sujanix.trueread.engine

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sujanix.trueread.engine.edge.BiharEdgeEngine
import com.sujanix.trueread.engine.edge.Contracts
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.opencv.imgcodecs.Imgcodecs
import java.io.File

/**
 * Opt-in raw ONNX evaluation. Does not use the reading API or insert billing records.
 * Fixtures: target app externalFilesDir/local-eval/{models,images}.
 */
@RunWith(AndroidJUnit4::class)
class LocalDatasetTest {
    @Test
    fun evaluateLocalModels() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        // Keep connectedDebugAndroidTest usable without the large dataset.
        org.junit.Assume.assumeTrue(
            InstrumentationRegistry.getArguments().getString("localDataset") == "true")
        val context = instrumentation.targetContext
        val directory = File(context.getExternalFilesDir(null), "local-eval")
        val models = File(directory, "models")
        // -Pandroid.testInstrumentationRunnerArguments.localDatasetLimit=N for a short parity/latency run.
        val limit = InstrumentationRegistry.getArguments().getString("localDatasetLimit")?.toIntOrNull() ?: Int.MAX_VALUE
        val images = File(directory, "images").walkTopDown()
            .filter { it.isFile && it.extension.lowercase() in setOf("jpg", "jpeg", "png") }
            .sortedBy { it.relativeTo(directory).path }.take(limit).toList()
        assertTrue("No dataset images in $directory/images", images.isNotEmpty())
        for (model in Contracts.ALL_MODELS) {
            assertTrue("Missing $model", File(models, "$model.int8.onnx").isFile)
        }
        assertTrue("OpenCV initialization failed", org.opencv.android.OpenCVLoader.initDebug())
        val report = File(directory, "results.jsonl")
        // Prefer the FP32 meter_classifier when pushed alongside the INT8 set (measured +27 pts analog).
        val fp32Classifier = File(models, "meter_classifier.onnx").let { it.isFile && it.length() > 0L }
        val engineFactory = BiharEdgeEngine(
            models.absolutePath,
            fileNameFor = { model ->
                if (model == "meter_classifier" && fp32Classifier) "meter_classifier.onnx"
                else "$model.int8.onnx"
            },
        )
        engineFactory.use { engine ->
            engine.warm(failOnError = true)
            engine.verify()
            report.bufferedWriter().use { writer ->
                for (image in images) {
                    val bitmap = Imgcodecs.imread(image.absolutePath)
                    val started = System.nanoTime()
                    val row = try {
                        check(!bitmap.empty()) { "Cannot decode " }
                        JSONObject(engine.read(bitmap).toMap()).put("source", "local")
                    } catch (error: Exception) {
                        JSONObject().put("error", error.toString())
                    } finally {
                        bitmap.release()
                    }
                    row.put("image", image.relativeTo(File(directory, "images")).invariantSeparatorsPath)
                        .put("elapsed_ms", (System.nanoTime() - started) / 1_000_000)
                    writer.appendLine(row.toString())
                    writer.flush()
                }
            }
        }
        assertTrue("Evaluation report missing", report.isFile && report.length() > 0)
    }
}
