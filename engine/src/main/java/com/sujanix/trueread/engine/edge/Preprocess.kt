package com.sujanix.trueread.engine.edge

import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/**
 * Image preparation for every stage, matching the server byte for byte.
 *
 * The three things that go wrong silently if you deviate, all of which cost
 * accuracy without raising anything:
 *  1. Padding mode — digital replicates the border, analog pads with zero.
 *  2. Normalisation — some graphs take raw UINT8 and normalise internally, some
 *     take float already scaled to [-1,1]. Check [Contracts] per model.
 *  3. Channel order — every model wants RGB; OpenCV decodes BGR.
 */
object Preprocess {

    /** Result of a letterbox: the canvas plus what it takes to undo the mapping. */
    data class Letterboxed(val mat: Mat, val scale: Float, val padTop: Int, val padLeft: Int)

    /** Aspect-preserving resize onto a square grey (114) canvas, centred. */
    fun letterbox(rgb: Mat, size: Int): Letterboxed {
        val scale = minOf(size.toFloat() / rgb.rows(), size.toFloat() / rgb.cols())
        val nh = maxOf(1, (rgb.rows() * scale).toInt())
        val nw = maxOf(1, (rgb.cols() * scale).toInt())
        val resized = Mat()
        Imgproc.resize(rgb, resized, Size(nw.toDouble(), nh.toDouble()), 0.0, 0.0, Imgproc.INTER_LINEAR)
        val canvas = Mat(size, size, CvType.CV_8UC3, Scalar(
            Contracts.LETTERBOX_FILL.toDouble(),
            Contracts.LETTERBOX_FILL.toDouble(),
            Contracts.LETTERBOX_FILL.toDouble()))
        val dh = (size - nh) / 2
        val dw = (size - nw) / 2
        resized.copyTo(canvas.submat(dh, dh + nh, dw, dw + nw))
        resized.release()
        return Letterboxed(canvas, scale, dh, dw)
    }

    /**
     * Aspect-preserving resize centred on an h x w canvas.
     *
     * [replicateEdge] true replicates the border, which is what the digital OCR
     * model was trained on: a hard black band against light LCD glass reads like
     * an extra stroke. Analog was trained on zero padding, so it passes false.
     */
    fun fitPad(rgb: Mat, targetH: Int, targetW: Int, replicateEdge: Boolean): Mat {
        val scale = minOf(targetW.toFloat() / rgb.cols(), targetH.toFloat() / rgb.rows())
        val nw = maxOf(1, Math.round(rgb.cols() * scale))
        val nh = maxOf(1, Math.round(rgb.rows() * scale))
        val interp = if (scale < 1f) Imgproc.INTER_AREA else Imgproc.INTER_LINEAR
        val resized = Mat()
        Imgproc.resize(rgb, resized, Size(nw.toDouble(), nh.toDouble()), 0.0, 0.0, interp)
        val top = (targetH - nh) / 2
        val left = (targetW - nw) / 2
        val out = Mat()
        if (replicateEdge) {
            Core.copyMakeBorder(resized, out, top, targetH - nh - top, left, targetW - nw - left,
                Core.BORDER_REPLICATE)
        } else {
            Core.copyMakeBorder(resized, out, top, targetH - nh - top, left, targetW - nw - left,
                Core.BORDER_CONSTANT, Scalar(0.0, 0.0, 0.0))
        }
        resized.release()
        return out
    }

    /** First bin whose aspect-ratio ceiling the crop is under. */
    fun selectBin(aspect: Float, bins: List<Triple<String, Float, Int>>): Pair<String, Int> {
        for ((name, maxAr, width) in bins) if (aspect < maxAr) return name to width
        val last = bins.last()
        return last.first to last.third
    }

    /** BGR -> RGB, leaving the source untouched. */
    fun toRgb(bgr: Mat): Mat {
        val rgb = Mat()
        Imgproc.cvtColor(bgr, rgb, Imgproc.COLOR_BGR2RGB)
        return rgb
    }

    /**
     * OCR input: fitPad -> /255 -> (x-0.5)/0.5 -> NCHW float32.
     * Shape is [1, 3, h, w].
     */
    fun ocrTensor(rgb: Mat, height: Int, width: Int, replicateEdge: Boolean): FloatBuffer {
        val canvas = fitPad(rgb, height, width, replicateEdge)
        try {
            // (v/255 - 0.5) / 0.5  ==  v/127.5 - 1
            return nchwTensor(canvas, 1.0 / 127.5, -1.0)
        } finally {
            canvas.release()
        }
    }

    /** Detector input: letterboxed RGB -> /255 -> NCHW float32, [1,3,s,s]. */
    fun detectorTensor(lb: Mat, size: Int): FloatBuffer = nchwTensor(lb, 1.0 / 255.0, 0.0)

    /**
     * HWC uint8 -> NCHW float32 in a direct buffer, done natively: convertTo applies
     * `v * scale + shift`, split yields the three planes, and each plane is copied in one
     * JNI call. Replaces a per-pixel Kotlin loop (~370k indexed puts for the detector) that
     * dominated preprocessing on mid-range phones. A direct buffer lets ONNX Runtime read
     * it without a second copy. convertTo computes in double, so values can differ from
     * float arithmetic in the last ulp only.
     */
    private fun nchwTensor(rgb8: Mat, scale: Double, shift: Double): FloatBuffer {
        val plane = rgb8.rows() * rgb8.cols()
        val f = Mat()
        val planes = ArrayList<Mat>(3)
        try {
            rgb8.convertTo(f, CvType.CV_32FC3, scale, shift)
            Core.split(f, planes)
            val buf = ByteBuffer.allocateDirect(4 * 3 * plane).order(ByteOrder.nativeOrder()).asFloatBuffer()
            val tmp = FloatArray(plane)
            for (p in planes) {
                p.get(0, 0, tmp)
                buf.put(tmp)
            }
            buf.rewind()
            return buf
        } finally {
            f.release()
            planes.forEach { it.release() }
        }
    }

    /**
     * meter_presence input: RGB resized to 256 -> RAW [0,255] float NCHW.
     * No scaling here on purpose — the ImageNet normalisation and the sigmoid
     * are both folded into the ONNX graph.
     */
    fun presenceTensor(rgb: Mat, size: Int): FloatBuffer {
        val r = Mat()
        try {
            Imgproc.resize(rgb, r, Size(size.toDouble(), size.toDouble()))
            return nchwTensor(r, 1.0, 0.0)
        } finally {
            r.release()
        }
    }

    /**
     * UINT8 NHWC for the classifier graphs that normalise internally
     * (meter_classifier at 288x96, spoof_clf at 256x256 RGB).
     */
    fun uint8Nhwc(rgb: Mat, width: Int, height: Int): ByteBuffer {
        val r = Mat()
        Imgproc.resize(rgb, r, Size(width.toDouble(), height.toDouble()), 0.0, 0.0, Imgproc.INTER_LINEAR)
        val px = ByteArray(width * height * 3)
        r.get(0, 0, px)
        r.release()
        return ByteBuffer.wrap(px)
    }

    /**
     * parameter_clf: GRAYSCALE 256x256, plain bilinear resize — deliberately NOT
     * aspect-preserving, because that is how the checkpoint was trained.
     * UINT8 NHWC with a trailing channel of 1.
     */
    fun grayNhwc(bgr: Mat, size: Int): ByteBuffer {
        val g = Mat()
        Imgproc.cvtColor(bgr, g, Imgproc.COLOR_BGR2GRAY)
        val r = Mat()
        Imgproc.resize(g, r, Size(size.toDouble(), size.toDouble()), 0.0, 0.0, Imgproc.INTER_LINEAR)
        val px = ByteArray(size * size)
        r.get(0, 0, px)
        g.release(); r.release()
        return ByteBuffer.wrap(px)
    }

    /**
     * Deskew by the dominant text angle. Returns the rotated crop and the angle
     * applied, which the caller compares against the retry threshold — a re-read
     * is only worth a second inference when the crop was actually skewed.
     *
     * COORDINATE CONVENTION: Core.findNonZero yields (x, y) column vectors, but
     * minAreaRect on (x, y) and (y, x) gives equal-magnitude, opposite-sign
     * angles. The Python reference uses np.column_stack(np.where(thr > 0)) which
     * is (row, col) = (y, x), so we transpose the point set here to match.
     */
    fun correctSkew(bgr: Mat): Pair<Mat, Float> {
        val gray = Mat()
        val thr = Mat()
        val pts = Mat()
        try {
            Imgproc.cvtColor(bgr, gray, Imgproc.COLOR_BGR2GRAY)
            Imgproc.threshold(gray, thr, 0.0, 255.0,
                Imgproc.THRESH_BINARY_INV or Imgproc.THRESH_OTSU)
            Core.findNonZero(thr, pts)
            if (pts.empty() || pts.rows() < 10) return bgr to 0f

            // pts is Nx1 of CV_32SC2 with (x, y) — transpose to (y, x) so
            // minAreaRect gives the same sign as the Python reference.
            // One bulk get/put instead of two JNI calls per point.
            val n = pts.rows()
            val xy = IntArray(n * 2)
            pts.get(0, 0, xy)
            for (i in 0 until n) {
                val x = xy[2 * i]
                xy[2 * i] = xy[2 * i + 1]
                xy[2 * i + 1] = x
            }
            val transposed = Mat(n, 1, CvType.CV_32SC2)
            transposed.put(0, 0, xy)
            val f = Mat()
            try {
                transposed.convertTo(f, CvType.CV_32F)
                val rect = Imgproc.minAreaRect(MatOfPoint2f(f))
                var angle = rect.angle.toFloat()
                angle = if (angle < -45f) -(90f + angle) else -angle
                if (Math.abs(angle) < 0.1f) return bgr to 0f
                val m = Imgproc.getRotationMatrix2D(
                    org.opencv.core.Point(bgr.cols() / 2.0, bgr.rows() / 2.0),
                    angle.toDouble(), 1.0)
                val out = Mat()
                Imgproc.warpAffine(bgr, out, m,
                    Size(bgr.cols().toDouble(), bgr.rows().toDouble()),
                    Imgproc.INTER_CUBIC, Core.BORDER_REPLICATE, Scalar(0.0))
                m.release()
                return out to angle
            } finally {
                f.release()
                transposed.release()
            }
        } finally {
            gray.release()
            thr.release()
            pts.release()
        }
    }
}

/** Greedy CTC decoding. */
object Ctc {
    /**
     * text, mean character confidence, the WEAKEST character's confidence, and
     * the confidence of every emitted character in reading order.
     *
     * [charConfs] is index-aligned with [text]: charConfs[i] is the model's
     * confidence in text[i], the decimal point included, so the two always have
     * the same length.
     *
     * These are the RAW per-character probabilities. The analog length penalty
     * is applied to [meanConf] and [minConf] only, so for an analog read under
     * 7 characters charConfs.average() will NOT equal meanConf. That is
     * deliberate -- these are the model's own numbers, not a derived score.
     */
    data class Decoded(
        val text: String,
        val meanConf: Float,
        val minConf: Float,
        val charConfs: List<Float> = emptyList(),
    )

    /**
     * @param logits [T, C] log-probabilities, C = alphabet + 1 for blank at 0.
     *
     * The weakest character is returned because that is what gates the deskew
     * retry: one bad digit in an otherwise confident read is the common failure,
     * and a mean hides it.
     */
    fun decode(logits: Array<FloatArray>): Decoded {
        val chars = StringBuilder()
        val confs = ArrayList<Float>()
        var sum = 0f
        var min = Float.MAX_VALUE
        var count = 0
        var prev = -1
        for (row in logits) {
            var best = 0
            for (i in row.indices) if (row[i] > row[best]) best = i
            if (best != Contracts.BLANK && best != prev) {
                chars.append(Contracts.ALPHABET[best - 1])
                val p = Math.exp(row[best].toDouble()).toFloat()
                confs.add(p)
                sum += p; count++
                if (p < min) min = p
            }
            prev = best
        }
        if (count == 0) return Decoded("", 0f, 0f)
        return Decoded(chars.toString(), sum / count, min, confs)
    }
}
