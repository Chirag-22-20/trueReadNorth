package com.sujanix.trueread.engine.edge

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import com.sujanix.trueread.engine.utils.AppLog as Log
import org.opencv.core.Mat
import org.opencv.core.Rect
import java.io.Closeable
import java.nio.ByteBuffer
import java.nio.FloatBuffer
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * The Bihar meter-OCR pipeline, on-device.
 *
 * Same flow and same constants as the EC2 gateway and the fallback Lambda, with
 * the Triton gRPC seam replaced by a local ONNX Runtime session per model:
 *
 *     spoof_clf -> meter_presence -> dial-obb -> meter_classifier
 *                                            |-- digital -> svtrv2-{s,m,l}
 *                                            |-- analog  -> analog-ocr-{s,m,l}
 *                                            \-- parameter_clf
 *
 * Sessions are built lazily and cached for the life of the engine, so call
 * [warm] at app start to keep that cost off the first user-visible read.
 * Always [close] it — ONNX Runtime holds native memory the GC cannot reclaim.
 *
 * Threading: [threads] is the number of big cores to use, NOT the core count.
 * Oversubscribing is slower, not faster — on the server build of this same
 * pipeline, letting it default to the host's core count on a 2-vCPU allowance
 * cost 11.8x in latency.
 *
 * ACCURACY NOTE for the INT8 weights this ships with. ~3.8x smaller than FP32,
 * but the cost is not spread evenly. Measured against the FP32 server pipeline:
 * digital lands within 0.7 points (94.3% vs 95.0%, n=475); analog falls 20
 * points (56.8% vs 76.9%, n=963). The cause is specific -- the INT8
 * meter_classifier mislabels 21% of analog meters as DIGITAL, so they go to
 * svtrv2 instead of analog-ocr. It is NOT a detection failure: only 2 of 963
 * returned "No dials found". Trust digital, treat analog as advisory, or ship
 * the FP32 meter_classifier (16.8 MB vs 4.5 MB) to recover most of that gap.
 *
 * TrueRead changes to the ML team's file (6 Nov 2026; reading logic untouched):
 *  - logs go to logcat ([Log]) instead of java.util.logging;
 *  - the decrypted model bytes are wiped once the session is built, and the
 *    session options are closed;
 *  - [warm] can fail on any model ([failOnError]) and [verify] runs every model
 *    once, so a bad model update fails while loading (the Engine then rolls back)
 *    instead of at the first reading.
 */
class BiharEdgeEngine(
    private val modelDir: String,
    private val thresholds: Thresholds = Thresholds(),
    private val threads: Int = 4,
    private val suffix: String = ".int8.onnx",
    private val openFile: (String) -> ByteArray = { java.io.File(it).readBytes() },
    /**
     * TrueRead: the model whose file is byte-for-byte the same as [model]'s (same SHA-256), so
     * one session serves both. analog-ocr-short/medium/long are one file today; loading it once
     * saves two decrypts and ~28 MB. Default: every model has its own file.
     */
    private val sameFileAs: (String) -> String = { it },
    /**
     * TrueRead: the file name (without [modelDir]) for a model, so one model can load a different
     * precision than the [suffix] default. v5 ships an FP32 meter_classifier ("meter_classifier.onnx",
     * +13 MB) that recovers ~27 points of analog accuracy at no cost to digital or latency; pass a
     * resolver that returns it to use FP32 for that one model while the rest stay INT8. Default:
     * "<model>.int8.onnx".
     */
    private val fileNameFor: (String) -> String = { "$it$suffix" },
) : Closeable {

    private val env: OrtEnvironment = OrtEnvironment.getEnvironment()
    private val sessions = ConcurrentHashMap<String, OrtSession>()

    /** Thread-safe: computeIfAbsent guarantees at most one session per key. */
    private fun session(model: String): OrtSession = sessions.computeIfAbsent(sameFileAs(model)) { fileModel ->
        val opts = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(threads)
            setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
            setMemoryPatternOptimization(true)
            // Worker threads sleep between runs instead of spin-waiting: 11 sessions
            // spinning on 4 big cores cost battery and slowed the other sessions.
            addConfigEntry("session.intra_op.allow_spinning", "0")
        }
        val startedAt = System.nanoTime()
        val bytes = openFile("$modelDir/${fileNameFor(fileModel)}")
        val openedAt = System.nanoTime()
        try {
            env.createSession(bytes, opts).also {
                Log.i(TAG, "LOAD_TIME $fileModel open=${(openedAt - startedAt) / 1_000_000}ms " +
                    "build=${(System.nanoTime() - openedAt) / 1_000_000}ms")
            }
        } finally {
            bytes.fill(0) // do not keep the decrypted model in memory
            opts.close()
        }
    }

    /**
     * Pre-build every session **in parallel**.
     *
     * Loading 11 ONNX graphs sequentially takes 3-8 s on a mid-range phone;
     * parallelising cuts that to wall-time of the single slowest model.
     * Missing optional models are logged and skipped — a model that did not warm
     * will still throw at inference time so the caller knows which one is absent.
     *
     * @param models  list of model names (defaults to all 11).
     * @param parallelism  number of threads to load concurrently. Default 4 — on
     *        most Android devices this saturates the I/O and the ONNX internal
     *        graph-optimisation passes without over-subscribing the big cores.
     * @param failOnError  true: throw after the others finish if any model failed
     *        (TrueRead: the Engine must know at load time, to roll back).
     */
    fun warm(
        models: List<String> = Contracts.ALL_MODELS,
        parallelism: Int = 4,
        failOnError: Boolean = false,
    ) {
        val failed = Collections.synchronizedList(ArrayList<String>())
        val pool = Executors.newFixedThreadPool(minOf(parallelism, models.size))
        try {
            // One task per file: models that share a file would only wait for each other.
            val futures = models.distinctBy { sameFileAs(it) }.map { model ->
                pool.submit {
                    try {
                        session(model)
                    } catch (e: Exception) {
                        failed += "$model (${e.message ?: e.javaClass.simpleName})"
                        Log.w(TAG, "warm: skipping $model — ${e.message}", e)
                    }
                }
            }
            // Wait for all of them; timeout gives a backstop against hangs.
            futures.forEach { it.get(60, TimeUnit.SECONDS) }
        } finally {
            pool.shutdown()
        }
        if (failOnError && failed.isNotEmpty()) {
            throw IllegalStateException("Models failed to load: ${failed.joinToString()}")
        }
    }

    /**
     * TrueRead addition: every model has the input/output names of [Contracts] and runs
     * once on a blank input of its contract shape. Throws at the first model that does not.
     */
    fun verify() {
        // One by one: in parallel it was not faster on a Redmi Note 9 Pro (15.4 s vs 13.7 s).
        Contracts.ALL_MODELS.forEach { verifyOne(it) }
    }

    private fun verifyOne(model: String) {
        val s = session(model)
        val input = Contracts.INPUT_NAMES.getValue(model)
        val output = Contracts.OUTPUT_NAMES.getValue(model)
        check(input in s.inputNames) { "$model: input '$input' not in ${s.inputNames}" }
        check(output in s.outputNames) { "$model: output '$output' not in ${s.outputNames}" }
        val rows = when (model) {
            "spoof_clf" -> runUint8(model, ByteBuffer.wrap(ByteArray(Contracts.SPOOF_SIZE * Contracts.SPOOF_SIZE * 3)),
                longArrayOf(1, Contracts.SPOOF_SIZE.toLong(), Contracts.SPOOF_SIZE.toLong(), 3))
            "meter_classifier" -> runUint8(model, ByteBuffer.wrap(ByteArray(Contracts.CLASSIFIER_W * Contracts.CLASSIFIER_H * 3)),
                longArrayOf(1, Contracts.CLASSIFIER_H.toLong(), Contracts.CLASSIFIER_W.toLong(), 3))
            "parameter_clf" -> runUint8(model, ByteBuffer.wrap(ByteArray(Contracts.PARAMETER_SIZE * Contracts.PARAMETER_SIZE)),
                longArrayOf(1, Contracts.PARAMETER_SIZE.toLong(), Contracts.PARAMETER_SIZE.toLong(), 1))
            "meter_presence" -> runFloat(model, FloatBuffer.allocate(3 * Contracts.PRESENCE_SIZE * Contracts.PRESENCE_SIZE),
                longArrayOf(1, 3, Contracts.PRESENCE_SIZE.toLong(), Contracts.PRESENCE_SIZE.toLong()))
            "dial-obb" -> runFloat(model, FloatBuffer.allocate(3 * Contracts.DETECTOR_SIZE * Contracts.DETECTOR_SIZE),
                longArrayOf(1, 3, Contracts.DETECTOR_SIZE.toLong(), Contracts.DETECTOR_SIZE.toLong()))
            else -> {
                val digital = model.startsWith("svtrv2-")
                val bins = if (digital) Contracts.SVTR_BINS else Contracts.ANALOG_BINS
                val height = if (digital) Contracts.SVTR_HEIGHT else Contracts.ANALOG_HEIGHT
                val width = bins.first {
                    (if (digital) Contracts.svtrModel(it.first) else Contracts.analogModel(it.first)) == model
                }.third
                runFloat(model, FloatBuffer.allocate(3 * height * width), longArrayOf(1, 3, height.toLong(), width.toLong()))
            }
        }
        check(rows.isNotEmpty() && rows[0].isNotEmpty()) { "$model returned no output" }
        if (model == "dial-obb") check(rows[0].size == 7) { "dial-obb rows have ${rows[0].size} values, expected 7" }
        if (model.startsWith("svtrv2-") || model.startsWith("analog-ocr-")) {
            check(rows[0].size == Contracts.ALPHABET.length + 1) {
                "$model has ${rows[0].size} CTC classes, expected ${Contracts.ALPHABET.length + 1}"
            }
        }
    }

    override fun close() {
        sessions.values.forEach { runCatching { it.close() } }
        sessions.clear()
        runOptions.getAndSet(null)?.let { runCatching { it.close() } }
        runCatching { defaultRunOptions.close() }
    }

    // ----------------------------------------------------------- cancel
    /** Options of the [read] in progress, so [cancel] can stop it; [defaultRunOptions] outside a read. */
    private val runOptions = java.util.concurrent.atomic.AtomicReference<OrtSession.RunOptions?>(null)
    private val defaultRunOptions = OrtSession.RunOptions()
    private fun runOptions(): OrtSession.RunOptions = runOptions.get() ?: defaultRunOptions

    /**
     * TrueRead: stop the [read] in progress at the next kernel boundary. ONNX Runtime cannot be
     * interrupted any other way, so without this a read the caller timed out kept burning CPU to
     * the end. The run throws OrtException, which the abandoned caller ignores.
     */
    fun cancel() {
        runOptions.get()?.let { runCatching { it.setTerminate(true) } }
    }

    // ------------------------------------------------------------ inference
    private fun runFloat(model: String, buf: FloatBuffer, shape: LongArray): Array<FloatArray> {
        OnnxTensor.createTensor(env, buf, shape).use { t ->
            session(model).run(mapOf(Contracts.INPUT_NAMES[model]!! to t), runOptions()).use { res ->
                return flatten2d(res[0].value)
            }
        }
    }

    private fun runUint8(model: String, buf: ByteBuffer, shape: LongArray): Array<FloatArray> {
        OnnxTensor.createTensor(env, buf, shape, ai.onnxruntime.OnnxJavaType.UINT8).use { t ->
            session(model).run(mapOf(Contracts.INPUT_NAMES[model]!! to t), runOptions()).use { res ->
                return flatten2d(res[0].value)
            }
        }
    }

    /** Collapses a [1,N] or [1,T,C] result to rows, which is all the callers need. */
    @Suppress("UNCHECKED_CAST")
    private fun flatten2d(value: Any?): Array<FloatArray> = when (value) {
        is Array<*> -> when (val first = value.firstOrNull()) {
            is FloatArray -> value.map { it as FloatArray }.toTypedArray()
            is Array<*> -> (first as Array<FloatArray>)          // [1,T,C] -> [T,C]
            else -> arrayOf(FloatArray(0))
        }
        else -> arrayOf(FloatArray(0))
    }

    // --------------------------------------------------------------- stages
    /**
     * Spoof probability for the WHOLE photo, never a dial crop: a picture of a
     * printed reading looks perfectly fine once cropped out of its screen.
     * Class order is ["real","spoof"], so column 1 is the spoof probability.
     */
    fun spoofScore(bgr: Mat): Float {
        val rgb = Preprocess.toRgb(bgr)
        val buf = Preprocess.uint8Nhwc(rgb, Contracts.SPOOF_SIZE, Contracts.SPOOF_SIZE)
        rgb.release()
        val out = runUint8("spoof_clf", buf,
            longArrayOf(1, Contracts.SPOOF_SIZE.toLong(), Contracts.SPOOF_SIZE.toLong(), 3))
        return out[0].getOrElse(1) { 0f }
    }

    fun isMeter(bgr: Mat): Pair<Boolean, Float> {
        val rgb = Preprocess.toRgb(bgr)
        val buf = Preprocess.presenceTensor(rgb, Contracts.PRESENCE_SIZE)
        rgb.release()
        val out = runFloat("meter_presence", buf,
            longArrayOf(1, 3, Contracts.PRESENCE_SIZE.toLong(), Contracts.PRESENCE_SIZE.toLong()))
        val p = out[0].getOrElse(0) { 0f }
        return (p >= thresholds.meterPresence) to p
    }

    data class Dial(val crop: Mat, val score: Float)

    /**
     * OBB detector at 352. Rows are [cx, cy, w, h, score, class, angle] in
     * letterbox space, so each box is mapped back through (coord - pad) / scale
     * before cropping, then clamped to the image.
     */
    fun detectDials(bgr: Mat): List<Dial> {
        val rgb = Preprocess.toRgb(bgr)
        val lb = Preprocess.letterbox(rgb, Contracts.DETECTOR_SIZE)
        rgb.release()
        val buf = Preprocess.detectorTensor(lb.mat, Contracts.DETECTOR_SIZE)
        val dets = runFloat("dial-obb", buf,
            longArrayOf(1, 3, Contracts.DETECTOR_SIZE.toLong(), Contracts.DETECTOR_SIZE.toLong()))
        lb.mat.release()

        val out = ArrayList<Dial>()
        for (d in dets) {
            if (d.size < 5 || d[4] <= thresholds.detector) continue
            val cx = d[0]; val cy = d[1]; val w = d[2]; val h = d[3]
            val x1 = (((cx - w / 2) - lb.padLeft) / lb.scale).toInt().coerceIn(0, bgr.cols() - 1)
            val y1 = (((cy - h / 2) - lb.padTop) / lb.scale).toInt().coerceIn(0, bgr.rows() - 1)
            val x2 = (((cx + w / 2) - lb.padLeft) / lb.scale).toInt().coerceIn(0, bgr.cols() - 1)
            val y2 = (((cy + h / 2) - lb.padTop) / lb.scale).toInt().coerceIn(0, bgr.rows() - 1)
            if (x2 > x1 && y2 > y1) {
                out.add(Dial(Mat(bgr, Rect(x1, y1, x2 - x1, y2 - y1)), d[4]))
            }
        }
        return out.sortedByDescending { it.score }.take(thresholds.maxDials)
    }

    fun dialType(crop: Mat): Pair<String, Float> {
        val rgb = Preprocess.toRgb(crop)
        val buf = Preprocess.uint8Nhwc(rgb, Contracts.CLASSIFIER_W, Contracts.CLASSIFIER_H)
        rgb.release()
        val out = runUint8("meter_classifier", buf,
            longArrayOf(1, Contracts.CLASSIFIER_H.toLong(), Contracts.CLASSIFIER_W.toLong(), 3))[0]
        var k = 0
        for (i in out.indices) if (out[i] > out[k]) k = i
        return Contracts.METER_CLASSES.getOrElse(k) { "digital" } to out.getOrElse(k) { 0f }
    }

    fun parameter(crop: Mat): Pair<String, Float> {
        val buf = Preprocess.grayNhwc(crop, Contracts.PARAMETER_SIZE)
        val out = runUint8("parameter_clf", buf,
            longArrayOf(1, Contracts.PARAMETER_SIZE.toLong(), Contracts.PARAMETER_SIZE.toLong(), 1))[0]
        var k = 0
        for (i in out.indices) if (out[i] > out[k]) k = i
        return Contracts.PARAMETER_CLASSES.getOrElse(k) { "kwh" } to out.getOrElse(k) { 0f }
    }

    private fun ocr(cropBgr: Mat, digital: Boolean): Ctc.Decoded {
        val rgb = Preprocess.toRgb(cropBgr)
        val bins = if (digital) Contracts.SVTR_BINS else Contracts.ANALOG_BINS
        val height = if (digital) Contracts.SVTR_HEIGHT else Contracts.ANALOG_HEIGHT
        val aspect = rgb.cols().toFloat() / maxOf(1, rgb.rows())
        val (bin, width) = Preprocess.selectBin(aspect, bins)
        val model = if (digital) Contracts.svtrModel(bin) else Contracts.analogModel(bin)
        val buf = Preprocess.ocrTensor(rgb, height, width, replicateEdge = digital)
        rgb.release()
        val logits = runFloat(model, buf, longArrayOf(1, 3, height.toLong(), width.toLong()))
        return Ctc.decode(logits)
    }

    // --------------------------------------------- candidate selection
    private data class Candidate(
        val text: String, val conf: Float, val source: String,
        val meterType: String, val minConf: Float,
        // Rides WITH the candidate, never on the engine: three decodes can run
        // for one dial (digital, deskewed re-read, analog) and only the winner's
        // confidences may reach the caller.
        val charConfs: List<Float> = emptyList(),
    )

    /**
     * A deskewed re-read only has to beat the first attempt. An analog read must
     * also clear an absolute floor, a minimum length and a margin, so a weak
     * analog guess cannot displace a confident digital one. Mirrors the
     * server's `select_candidate` so the two cannot drift.
     */
    private fun select(primary: Candidate, challengers: List<Candidate>): Candidate {
        var best = primary
        for (c in challengers) {
            if (c.text.isEmpty()) continue
            val sameModel = c.meterType == primary.meterType
            val floor = if (sameModel) 0f else thresholds.digitalMinConf
            val minLen = if (sameModel) 0 else thresholds.digitalMinLen
            val margin = if (sameModel) 0f else thresholds.confidenceMargin
            // a re-read that lost a digit is not a better read
            if (sameModel && best.text.isNotEmpty() && c.text.trim().length < best.text.trim().length) continue
            if (c.conf < floor || c.text.trim().length < minLen) continue
            if (c.conf > best.conf + margin) best = c
        }
        return best
    }

    private fun readDial(crop: Mat): Candidate {
        val (mtype, _) = dialType(crop)
        val first = ocr(crop, digital = true)
        val primary = Candidate(first.text, first.meanConf, "digital", "digital",
            first.minConf, first.charConfs)

        val challengers = ArrayList<Candidate>()
        if (first.text.isEmpty() || first.minConf < thresholds.deskewMinCharConf) {
            val (deskewed, angle) = Preprocess.correctSkew(crop)
            if (first.text.isEmpty() || Math.abs(angle) >= thresholds.skewRetryAngleDeg) {
                val d = ocr(deskewed, digital = true)
                challengers.add(Candidate(d.text, d.meanConf, "digital_deskew", "digital",
                    d.minConf, d.charConfs))
            }
            if (deskewed !== crop) deskewed.release()
        }
        if (mtype == "analog") {
            val a = ocr(crop, digital = false)
            // Analog confidence is scaled by read length: a two-digit guess out
            // of a six-digit register is not worth its raw score.
            val penalty = minOf(a.text.length, 7) / 7f
            // The penalty scales the SCORES only. charConfs stays raw, so for a
            // read under 7 characters its average will not equal conf -- see
            // Ctc.Decoded.
            challengers.add(Candidate(a.text, a.meanConf * penalty, "analog", "analog",
                a.minConf * penalty, a.charConfs))
        }
        return select(primary, challengers)
    }

    /** The whole pipeline. [bgr] is a BGR Mat, as OpenCV decodes. */
    fun read(bgr: Mat): MeterReading {
        // Fresh options per read: a cancel() aimed at the previous read cannot hit this one.
        runOptions.getAndSet(OrtSession.RunOptions())?.let { runCatching { it.close() } }
        val spoofP = spoofScore(bgr)
        val isSpoof = spoofP >= thresholds.spoofThreshold
        // Spoof is a FLAG by default: still read the meter, report it alongside.
        if (isSpoof && thresholds.spoofGate) return MeterReading.noDials(true, spoofP)

        val (present, _) = isMeter(bgr)
        if (!present) return MeterReading.noDials(isSpoof, spoofP)

        val dials = detectDials(bgr)
        if (dials.isEmpty()) return MeterReading.noDials(isSpoof, spoofP)

        try {
            var best: Candidate? = null
            var bestCrop: Mat? = null
            for (d in dials) {
                val c = readDial(d.crop)
                if (c.text.isNotEmpty() && (best == null || c.conf > best!!.conf)) {
                    best = c; bestCrop = d.crop
                }
            }
            val b = best
            if (b == null || b.text.isEmpty()) return MeterReading.unreadable(isSpoof, spoofP)

            // Mechanical meters are always reported as kWh in the Bihar
            // contract — do not let the display-quantity classifier override it.
            val param = if (b.meterType == "analog") "kwh"
                        else parameter(bestCrop!!).first
            return MeterReading(b.text, b.conf, b.meterType, param, isSpoof, spoofP,
                MeterReading.charScores(b.text, b.charConfs))
        } finally {
            dials.forEach { it.crop.release() }
        }
    }

    private companion object {
        const val TAG = "BiharEdgeEngine"
    }
}
