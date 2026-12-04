package com.sujanix.trueread.engine.edge

/**
 * Every constant the Bihar pipeline depends on, in one place.
 *
 * Constants copied from the server gateway (v4/gateway/bihar/app.py).
 * The deskew algorithm (Preprocess.correctSkew) follows the edge Python
 * reference (mobile-interface/python/bihar_edge.py), NOT the server, which uses
 * a different method (Canny + HoughLines). See Preprocess.kt for details.
 * The server, the fallback Lambda and this engine must agree, so if you change a
 * value here, change it there too and re-test — a geometry or normalisation
 * mismatch does not throw, it just reads the wrong number confidently.
 */
object Contracts {

    /** CTC charset. Blank is index 0, so character c maps to logit index c+1. */
    const val ALPHABET = "0123456789."
    const val BLANK = 0

    /** Output tensor name per model — the gateway's OUTPUT_NAMES, verbatim. */
    val OUTPUT_NAMES = mapOf(
        "meter_presence" to "meter_probability",
        "meter_classifier" to "probabilities",
        "dial-obb" to "output0",
        "parameter_clf" to "probabilities",
        "spoof_clf" to "probabilities",
        "svtrv2-short" to "logits",
        "svtrv2-medium" to "logits",
        "svtrv2-long" to "logits",
        "analog-ocr-short" to "logits",
        "analog-ocr-medium" to "logits",
        "analog-ocr-long" to "logits",
    )

    val INPUT_NAMES = mapOf(
        "meter_presence" to "images",
        "meter_classifier" to "images",
        "dial-obb" to "images",
        "parameter_clf" to "images",
        "spoof_clf" to "images",
        "svtrv2-short" to "image",
        "svtrv2-medium" to "image",
        "svtrv2-long" to "image",
        "analog-ocr-short" to "image",
        "analog-ocr-medium" to "image",
        "analog-ocr-long" to "image",
    )

    /**
     * MSR bins: (name, exclusive aspect-ratio ceiling, canvas width).
     * Digital runs at height 96, analog at 80 — and analog pads with ZERO while
     * digital replicates the edge. The two models were trained that way.
     *
     * v5 (12 Nov 2026): analog height is 80 (was 64) with bins 240/320/440. These
     * MUST match the shipped analog-ocr weights (sha 6c44e446…, 14,154,023 bytes).
     * Mixing 80 px bins with the old 64 px model does not error — it reads worse.
     */
    const val SVTR_HEIGHT = 96
    val SVTR_BINS = listOf(
        Triple("short", 2.5f, 240),
        Triple("medium", 3.1f, 304),
        Triple("long", Float.MAX_VALUE, 408),
    )
    const val ANALOG_HEIGHT = 80
    val ANALOG_BINS = listOf(
        Triple("short", 3.0f, 240),
        Triple("medium", 4.0f, 320),
        Triple("long", Float.MAX_VALUE, 440),
    )

    const val DETECTOR_SIZE = 352
    const val LETTERBOX_FILL = 114
    const val SPOOF_SIZE = 256
    const val PRESENCE_SIZE = 256
    const val PARAMETER_SIZE = 256
    const val CLASSIFIER_W = 288
    const val CLASSIFIER_H = 96

    /** ImageFolder sorted order. Reordering silently relabels every prediction. */
    val PARAMETER_CLASSES = listOf("kvah", "kwh", "md", "pf")
    val METER_CLASSES = listOf("analog", "digital")

    fun svtrModel(bin: String) = "svtrv2-$bin"
    fun analogModel(bin: String) = "analog-ocr-$bin"

    /** A read below this is nulled in the response, like the server/Lambda. */
    const val READING_MIN_CONF = 0.40f

    /**
     * v5 dirty gate, matching the Bihar server defaults. The edge has no
     * dial-detection confidence in the final reading, so it gates on two soft
     * signals (mean, weakest character) where the server has three; the hard
     * structural failures are identical.
     */
    const val DIRTY_MIN_OCR_CONF = 0.90f
    const val DIRTY_MIN_CHAR_CONF = 0.70f
    const val DIRTY_MIN_SIGNALS = 2

    val ALL_MODELS = OUTPUT_NAMES.keys.toList()
}

/**
 * Decision thresholds, with the server's defaults.
 *
 * [meterPresence] is deliberately permissive: Bihar would rather let a marginal
 * photo reach the dial detector — which rejects a non-meter on its own — than
 * refuse it at the gate.
 *
 * [spoofThreshold] is 0.99 rather than a 0.5 argmax because this model does not
 * separate cleanly on the available data; 0.99 is the no-false-reject point.
 * And spoof is a FLAG, not a blocker: [spoofGate] false means the pipeline still
 * reads the meter and reports `spoof = true` alongside the answer.
 */
data class Thresholds(
    val meterPresence: Float = 0.01f,
    val detector: Float = 0.25f,
    val spoofThreshold: Float = 0.99f,
    val digitalMinConf: Float = 0.30f,
    val digitalMinLen: Int = 4,
    val confidenceMargin: Float = 0.05f,
    val deskewMinCharConf: Float = 0.7f,
    val skewRetryAngleDeg: Float = 1.5f,
    val maxDials: Int = 64,
    val spoofGate: Boolean = false,
)

/**
 * One character of the reading and how sure the model was of it.
 *
 * [index] is the position in [MeterReading.reading], so a UI can underline the
 * weak digit in place. The decimal point is a character like any other and has
 * its own confidence.
 */
data class CharScore(val index: Int, val char: String, val confidence: Float)

/** The five-field Bihar contract, exactly as the server returns it. */
data class MeterReading(
    val reading: String,
    val confidence: Float,
    val meterType: String,
    val parameter: String,
    val spoof: Boolean,
    val spoofConfidence: Float,
    /**
     * Per-character confidence, index-aligned with [reading]. Empty when
     * nothing was read -- never partially filled, so `size == reading.length`
     * whenever it is non-empty.
     */
    val characters: List<CharScore> = emptyList(),
) {
    /** The character the model was least sure of, or null if nothing was read. */
    val weakest: CharScore? get() = characters.minByOrNull { it.confidence }

    /** Characters below [floor] -- what a review UI should highlight. */
    fun suspect(floor: Float = 0.90f): List<CharScore> =
        characters.filter { it.confidence < floor }

    /**
     * The v5 "re-shoot this photo" flag, mirroring the Bihar server gate. Bool
     * only -- the server dropped the reason string. Hard structural failures
     * (no reading, no dial, an implausible read) match the server exactly; the
     * soft signals are mean-below-floor and weakest-character-below-floor, two
     * where the server has three, so the edge flags marginally less.
     */
    fun dirty(
        minOcrConf: Float = Contracts.DIRTY_MIN_OCR_CONF,
        minCharConf: Float = Contracts.DIRTY_MIN_CHAR_CONF,
        minSignals: Int = Contracts.DIRTY_MIN_SIGNALS,
    ): Boolean {
        val text = reading.trim()
        if (text.isEmpty() || text == "NA" || text == "No dials found") return true
        val digits = text.count { it.isDigit() }
        val plausible = digits in 3..8 && text.all { it.isDigit() || it == '.' }
        if (!plausible) return true
        var signals = 0
        if (confidence < minOcrConf) signals++
        if ((weakest?.confidence ?: 1f) < minCharConf) signals++
        return signals >= minSignals
    }

    /**
     * The v5 server response shape, field for field and in order: Confidence
     * Score, Meter Type, Reading, Characters, Parameter, Spoof, Dirty.
     * Characters is ALWAYS present (empty list on a non-read), Dirty is a bool,
     * and a read below [Contracts.READING_MIN_CONF] is nulled exactly as the
     * gateway and the Lambda null it.
     */
    fun toMap(): Map<String, Any?> {
        val m = LinkedHashMap<String, Any?>()
        val text = reading.trim()
        if (text.isEmpty() || text == "NA" || text == "No dials found") {
            m["Confidence Score"] = "None"
            m["Meter Type"] = "None"
            m["Reading"] = "No dials found"
            m["Characters"] = emptyList<Map<String, Any>>()
            m["Parameter"] = parameter
            m["Spoof"] = spoof
            m["Dirty"] = true
            return m
        }
        val conf = "%.4f".format(confidence).toFloat()
        if (conf < Contracts.READING_MIN_CONF) {
            m["Confidence Score"] = null
            m["Meter Type"] = null
            m["Reading"] = null
            m["Characters"] = emptyList<Map<String, Any>>()
            m["Parameter"] = parameter
            m["Spoof"] = spoof
            m["Dirty"] = true
            return m
        }
        m["Confidence Score"] = conf
        m["Meter Type"] = meterType
        m["Reading"] = text
        m["Characters"] = characters.map {
            mapOf("index" to it.index, "char" to it.char,
                  "confidence" to "%.4f".format(it.confidence).toFloat())
        }
        m["Parameter"] = parameter
        m["Spoof"] = spoof
        m["Dirty"] = dirty()
        return m
    }

    companion object {
        fun noDials(spoof: Boolean, spoofConf: Float) =
            MeterReading("No dials found", 0f, "None", "kwh", spoof, spoofConf)
        fun unreadable(spoof: Boolean, spoofConf: Float) =
            MeterReading("NA", 0f, "None", "kwh", spoof, spoofConf)

        /**
         * Zip a decoded reading with its per-character confidences.
         *
         * Returns empty on a length mismatch rather than a misaligned list: a
         * wrong index pointing at the wrong digit is worse than no index at
         * all. A mismatch means the text was reformatted after decoding, which
         * nothing in this pipeline does -- so it is a guard, not a code path.
         */
        fun charScores(text: String, confs: List<Float>): List<CharScore> {
            if (text.isEmpty() || text.length != confs.size) return emptyList()
            return text.mapIndexed { i, c -> CharScore(i, c.toString(), confs[i]) }
        }
    }
}
