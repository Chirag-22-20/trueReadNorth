package com.sujanix.truereadlink.ui.view
//
//import android.content.Context
//import android.graphics.Bitmap
//import android.graphics.Canvas
//import android.graphics.Color
//import android.graphics.Matrix
//import android.graphics.Paint
//import android.graphics.PointF
//import android.graphics.RectF
//import android.util.AttributeSet
//import android.util.Log
//import android.view.MotionEvent
//import androidx.appcompat.widget.AppCompatImageView
//import com.google.mlkit.vision.common.InputImage
//import com.google.mlkit.vision.text.Text
//import com.google.mlkit.vision.text.TextRecognition
//import com.google.mlkit.vision.text.latin.TextRecognizerOptions
//import com.sujanix.truereadlink.utils.ImageUtils
//import kotlinx.coroutines.CoroutineScope
//import kotlinx.coroutines.Dispatchers
//import kotlinx.coroutines.Job
//import kotlinx.coroutines.SupervisorJob
//import kotlinx.coroutines.launch
//import kotlinx.coroutines.tasks.await
//import kotlinx.coroutines.withContext
//import org.opencv.android.Utils
//import org.opencv.core.CvType
//import org.opencv.core.Mat
//import org.opencv.core.MatOfPoint2f
//import org.opencv.core.Point
//import org.opencv.core.Size
//import org.opencv.imgproc.Imgproc
//
//class CustomImageView @JvmOverloads constructor(
//    context: Context,
//    attrs: AttributeSet? = null,
//    defStyleAttr: Int = 0
//) : AppCompatImageView(context, attrs, defStyleAttr) {
//
//    private val TAG: String = "CustomImageView"
//    private var paint: Paint = Paint().apply {
//        color = Color.BLUE
//        style = Paint.Style.STROKE
//        strokeWidth = 5f
//    }
//
//    private var textRecognitionJob: Job? = null
//    private val coroutineScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
//    private var box: RectF? = null
//    private var initialWidth = 300f
//    private var initialHeight = 130f
//
//    private var currentBitmap: Bitmap? = null
//    var onTextRecognizedListener: ((Text?, Bitmap?) -> Unit)? = null
//    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
//
//    private val touchPadding = 30f
//    private var dragging = false
//    private var resizingCorner: Corner? = null
//    private var startX = 0f
//    private var startY = 0f
//
//    enum class Corner {
//        TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT, NONE
//    }
//
//    init {
//        isFocusable = true
//        isFocusableInTouchMode = true
//    }
//
////    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
////        super.onSizeChanged(w, h, oldw, oldh)
//////        if (box == null) {
//////            // Initialize box when the view size is known
//////            val initialWidth = w * initialWidthRatio
//////            val initialHeight = h * initialHeightRatio
//////            box = RectF(0f, 0f, initialWidth, initialHeight)
//////        }
////        box?.let {
////            canvas.drawRect(it, paint)
////        }
////    }
//
//    override fun setImageBitmap(bm: Bitmap?) {
//        super.setImageBitmap(bm)
//        currentBitmap = bm
//    }
//
//    override fun onDraw(canvas: Canvas) {
//        super.onDraw(canvas)
//        box?.let {
//            canvas.drawRect(it, paint)
//        }
//    }
//
//    override fun onTouchEvent(event: MotionEvent): Boolean {
//        // Adjust touch coordinates for image scaling (if needed)
//        val scaleX = currentBitmap!!.width / width
//        val scaleY = currentBitmap!!.height / height
//        val x = event.x //* scaleX
//        val y = event.y //* scaleY
//
//        when (event.action) {
//            MotionEvent.ACTION_DOWN -> {
//                startX = x
//                startY = y
//                if (box == null) {
//                    box = RectF(startX, startY, startX + initialWidth, startY + initialHeight)
//                } else {
//                    resizingCorner = getTouchedCorner(startX, startY, box!!)
//                    dragging = resizingCorner == Corner.NONE && box!!.contains(startX, startY)
//                }
//                invalidate()
//                return true
//            }
//            MotionEvent.ACTION_MOVE -> {
//                box?.let {
//                    if (dragging) {
//                        val dx = x - startX
//                        val dy = y - startY
//                        it.offset(dx, dy)
//                        startX = x
//                        startY = y
//                    } else if (resizingCorner != Corner.NONE) {
//                        resizeBox(x, y)
//                    }
//                    // Keep the box within the image bounds
////                    it.left = it.left.coerceAtLeast(0f).coerceAtMost(width.toFloat())
////                    it.right = it.right.coerceAtLeast(0f).coerceAtMost(width.toFloat())
////                    it.top = it.top.coerceAtLeast(0f).coerceAtMost(height.toFloat())
////                    it.bottom = it.bottom.coerceAtLeast(0f).coerceAtMost(height.toFloat())
//                    invalidate()
//                }
//                return true
//            }
//            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
//                dragging = false
//                resizingCorner = Corner.NONE
//                return true
//            }
//        }
//        performClick()
//        return super.onTouchEvent(event)
//    }
//
//    private fun resizeBox(x: Float, y: Float) {
//        box?.let {
//            when (resizingCorner) {
//                Corner.TOP_LEFT -> {
//                    it.left = x
//                    it.top = y
//                }
//                Corner.TOP_RIGHT -> {
//                    it.right = x
//                    it.top = y
//                }
//                Corner.BOTTOM_LEFT -> {
//                    it.left = x
//                    it.bottom = y
//                }
//                Corner.BOTTOM_RIGHT -> {
//                    it.right = x
//                    it.bottom = y
//                }
//                else -> {}
//            }
//        }
//    }
//
//    private fun getTouchedCorner(x: Float, y: Float, box: RectF): Corner {
//        return when {
//            isWithinBounds(x, y, box.left, box.top) -> Corner.TOP_LEFT
//            isWithinBounds(x, y, box.right, box.top) -> Corner.TOP_RIGHT
//            isWithinBounds(x, y, box.left, box.bottom) -> Corner.BOTTOM_LEFT
//            isWithinBounds(x, y, box.right, box.bottom) -> Corner.BOTTOM_RIGHT
//            else -> Corner.NONE
//        }
//    }
//
//    private fun isWithinBounds(x: Float, y: Float, boundX: Float, boundY: Float): Boolean {
//        return Math.abs(x - boundX) <= touchPadding && Math.abs(y - boundY) <= touchPadding
//    }
//
//    override fun performClick(): Boolean {
//        super.performClick()
//        return true
//    }
//
//    fun startTextRecognition(boundingBox: RectF) {
//        textRecognitionJob?.cancel() // Cancel any previous recognition job
//
//        textRecognitionJob = coroutineScope.launch {
//            val warpedBitmap = withContext(Dispatchers.Default) {
//                currentBitmap?.let { bitmap ->
////                    val destVertices = arrayOf(
////                        PointF(boundingBox.left, boundingBox.top),
////                        PointF(boundingBox.right, boundingBox.top),
////                        PointF(boundingBox.right, boundingBox.bottom),
////                        PointF(boundingBox.left, boundingBox.bottom)
////                    )
//                    val destVertices = arrayOf(
//                        PointF(boundingBox.left, boundingBox.bottom),
//                        PointF(boundingBox.left, boundingBox.top),
//                        PointF(boundingBox.right, boundingBox.top),
//                        PointF(boundingBox.right, boundingBox.bottom)
//                    )
//                    val outputSize = Size(boundingBox.width().toDouble(), boundingBox.height().toDouble())
//
//                    val srcVertices = arrayOf(
//                        PointF(0.0f, 0.0f),      // top-left corner
//                        PointF(319.0f, 0.0f),    // top-right corner
//                        PointF(319.0f, 319.0f),  // bottom-right corner
//                        PointF(0.0f, 319.0f)     // bottom-left corner
//                    )
////                    warpBitmap(bitmap, destVertices, outputSize)
//                    perspectiveWarp(bitmap, srcVertices, destVertices)
//                }
//            }
//
//            warpedBitmap?.let {
//                val image = InputImage.fromBitmap(it, 0)
//                try {
//                    val recognizedText = recognizer.process(image).await()
//                    onTextRecognizedListener?.invoke(recognizedText, warpedBitmap)
//                } catch (e: Exception) {
//                    // Handle text recognition failure
//                    onTextRecognizedListener?.invoke(null, warpedBitmap)
//                }
//            } ?: run {
//                // Handle the case where currentBitmap is null
//                Log.d(TAG, "startTextRecognition: bitmap is null")
//                onTextRecognizedListener?.invoke(null, null)
//            }
//        }
//    }
//
//    private fun warpBitmap(bitmap: Bitmap, srcPoints: Array<PointF>, outputSize: Size): Bitmap? {
//        val matrix = Matrix()
//        val src = FloatArray(srcPoints.size * 2)
//        val dst = FloatArray(srcPoints.size * 2)
//
//        Log.d(TAG, "warpBitmap: Bitmap dimensions: ${bitmap.width} ${bitmap.height}")
//
//        // Populate src and dst arrays
//        for (i in srcPoints.indices) {
//            src[i * 2] = srcPoints[i].x
//            src[i * 2 + 1] = srcPoints[i].y
//            dst[i * 2] = when (i) {
//                0 -> 0f
//                1 -> outputSize.width.toFloat()
//                2 -> outputSize.width.toFloat()
//                else -> 0f
//            }
//            dst[i * 2 + 1] = when (i) {
//                0 -> 0f
//                1 -> 0f
//                2 -> outputSize.height.toFloat()
//                else -> outputSize.height.toFloat()
//            }
//        }
//
//        // Set the matrix for perspective transformation
//        matrix.setPolyToPoly(src, 0, dst, 0, srcPoints.size)
//
//        return try {
//            // Create a new bitmap with the perspective transformation applied
//            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
//        } catch (e: Exception) {
//            // Handle exceptions during bitmap creation
//            Log.e(TAG, "warpBitmap: Exception while creating warped bitmap", e)
//            null
//        }
//    }
//
//    fun perspectiveWarp(
//        inputBitmap: Bitmap,
//        srcPoints: Array<PointF>,
//        dstPoints: Array<PointF>
//    ): Bitmap {
//        // Convert Bitmap to Mat
//        val srcMat = Mat()
//        Utils.bitmapToMat(inputBitmap, srcMat)
//
//        // Convert PointF arrays to Point arrays
//        val srcPointsArray = srcPoints.map { Point(it.x.toDouble(), it.y.toDouble()) }.toTypedArray()
//        val dstPointsArray = dstPoints.map { Point(it.x.toDouble(), it.y.toDouble()) }.toTypedArray()
//
//        //{55.31231689453125, 177.96551513671875}, {55.8544921875, 125.13053894042969}, {264.1991882324219, 127.26849365234375}, {263.6570129394531, 180.1034698486328}
//        // {0.0, 30.0}, {0.0, 0.0}, {199.0, 0.0}, {199.0, 30.0}
//        // Define source and destination points
////        val srcMatOfPoint2f = MatOfPoint2f(srcPointsArray[1], srcPointsArray[0], srcPointsArray[2], srcPointsArray[3])
//        val srcMatOfPoint2f = MatOfPoint2f(dstPointsArray[0], dstPointsArray[1], dstPointsArray[2], dstPointsArray[3])
////        Log.d(TAG, "srcPointsArray: ${srcPointsArray[1]}, ${srcPointsArray[0]}, ${srcPointsArray[2]}, ${srcPointsArray[3]}")
////        val dstMatOfPoint2f = MatOfPoint2f(dstPointsArray[1], dstPointsArray[0], dstPointsArray[2], dstPointsArray[3])
//        val dstMatOfPoint2f = MatOfPoint2f(Point(0.0, 30.0), Point(0.0, 0.0), Point(199.0, 0.0), Point(199.0, 30.0))
//        Log.d(TAG, "dstPointsArray: ${dstPointsArray[1]}, ${dstPointsArray[0]}, ${dstPointsArray[2]}, ${dstPointsArray[3]}")
//
//        // Calculate the perspective transformation matrix
//        val perspectiveTransform = Imgproc.getPerspectiveTransform(srcMatOfPoint2f, dstMatOfPoint2f)
//
//        // Apply the perspective warp
//        val outputMat = Mat()
//        Imgproc.warpPerspective(srcMat, outputMat, perspectiveTransform, Size(200.0, 50.0))
//
//        // Convert Mat back to Bitmap
//        val outputBitmap = ImageUtils.createEmptyBitmap(200, 50, 0, Bitmap.Config.ARGB_8888)
//        Utils.matToBitmap(outputMat, outputBitmap)
//
//        return outputBitmap
//    }
//
//    fun getBoundingBox(): RectF {
//
////        return OCRModelExecutor.BoundingBox().apply {
////            x_min = (box?.left!! * 0.3f) ?: 0f
////            y_min = (box?.top!! * 0.33f) ?: 0f
////            x_max = (box?.right!! * 0.3f) ?: 0f
////            y_max = (box?.bottom!! * 0.33f) ?: 0f
////        }
//        return RectF(
//            (box?.left!! * 0.1f) ?: 0f,
//            (box?.top!! * 0.33f) ?: 0f,
//            (box?.right!! * 0.3f) ?: 0f,
//            (box?.bottom!! * 0.33f) ?: 0f
//        )
//    }
//
//    // ... (Rest of the methods: getTouchedCorner, isWithinBounds, resizeBox, performClick, getBoundingBox remain the same)
//}
//
