//package com.sujanix.truereadlink
//
//import android.content.Context
//import android.graphics.*
//import android.util.Log
//
//import java.io.FileInputStream
//import java.io.IOException
//import java.lang.Math.*
//import java.nio.ByteBuffer
//import java.nio.ByteOrder
//import java.nio.MappedByteBuffer
//import java.nio.channels.FileChannel
//
//import android.graphics.Bitmap
//import com.sujanix.truereadlink.data.model.ModelExecutionResult
////import com.sujanix.truereadlink.ui.ParameterClassifire
//import com.sujanix.truereadlink.utils.rotate
//import java.io.File
//
///**
// * Class to run the OCR models. The OCR process is broken down into 3 stages:
// * 1. Object detection
// *    using mobilenetV2 SSD for detecting display
// * 2. Text detection
// *    using [EAST model]
// * 3. Text recognition
// *    using [Keras OCR model]
// */
//
////class OCRModelExecutor(context: Context) : AutoCloseable {
////
////  private lateinit var recognitionResult: ByteBuffer
//////  private lateinit var displayInterpreter: Interpreter
//////  private lateinit var detectionInterpreter: Interpreter
//////  private lateinit var recognitionInterpreter: Interpreter
//////  private lateinit var meterDirtyInterpreter: Interpreter
////
////  private var ratioHeight = 0.toFloat()
////  private var ratioWidth = 0.toFloat()
//////  private lateinit var indicesMat: MatOfInt
////  private var displayBox: BoundingBox? = null
//////  private lateinit var boundingBoxesMat: MatOfRotatedRect
//////  private lateinit var detectedConfidencesMat: MatOfFloat
////  private var ocrResults: String? = null
////  private lateinit var baseContext: Context
////
////  private var paramBitmap: Bitmap? = null
////  private lateinit var paramInstance: ParameterClassifire
////  private var paramValue: String = ""
////
////  init {
////    try {
////      baseContext = context
////
//////      if (!OpenCVLoader.initDebug()) throw Exception("Unable to load OpenCV")
//////      else Log.d(TAG, "OpenCV loaded")
////
////      // Initialize TensorFlow Lite interpreters with models from internal storage
////
//////      meterDirtyInterpreter = getInterpreter(context, meterdirtmodel)
//////      displayInterpreter = getInterpreter(context, displayDetectionModel)
//////      detectionInterpreter = getInterpreter(context, textDetectionModel)
//////      recognitionInterpreter = getInterpreter(context, textRecognitionModel)
////
////      // Initialize other resources
////      recognitionResult = ByteBuffer.allocateDirect(recognitionModelOutputSize * 8)
////      recognitionResult.order(ByteOrder.nativeOrder())
//////      indicesMat = MatOfInt()
//////      boundingBoxesMat = MatOfRotatedRect()
//////      detectedConfidencesMat = MatOfFloat()
////      ocrResults = null
////      displayBox = null
////
////    } catch (e: Exception) {
////      val exceptionLog = "Something went wrong: ${e.message}"
////      Log.d(TAG, exceptionLog)
////    }
////  }
////  /**
////   * Get reading from an image
////   * @param data
////   *  - Bitmap representation of the image with 3 channels (width x height x channel).
////   *  Needs a square image, with size >= 320 and multiple of 32. (Ex: 320x320x3, 512x512x3 etc)
////   *  @return ModelExecutionResult
////   */
//////  fun execute(data: Bitmap): ModelExecutionResult {
//////    if (data.height != data.width) {
//////      val exceptionLog = "Image should be square, got: (${data.height}, ${data.width}) pixels"
//////      Log.e(TAG, exceptionLog)
//////
//////      return ModelExecutionResult(data, exceptionLog, null, null)
//////    }
//////
//////    if (data.height < 320) {
//////      val exceptionLog = "Image size should be at least ${detectionImageHeight}, got: (${data.height} pixels"
//////      Log.e(TAG, exceptionLog)
//////
//////      return ModelExecutionResult(data, exceptionLog, null, null)
//////    }
//////
//////    if ((data.height % 32) != 0) {
//////      val exceptionLog = "Image size should be multiple of 32, got: (${data.height} pixels"
//////      Log.e(TAG, exceptionLog)
//////
//////      return ModelExecutionResult(data, exceptionLog, null, null)
//////    }
//////
//////    try {
//////      ratioHeight = data.height.toFloat() / detectionImageHeight
//////      ratioWidth = data.width.toFloat() / detectionImageWidth
//////      ocrResults = null
//////
//////      detectDisplay(data)
//////      detectTexts(data)
//////
////////      if (boundingBoxesMat.total() == 0L) {
////////        val exceptionLog = "No reading box detected"
////////        Log.e(TAG, exceptionLog)
////////
////////        return ModelExecutionResult(data, exceptionLog, null, null)
////////      }
//////
////////      val bitmapWithBoundingBoxes = recognizeTexts(data, displayBox, boundingBoxesMat, indicesMat)
//////      if(paramBitmap!=null){
//////
//////        val(parameter, confidence) = paramInstance.classify(paramBitmap!!)
//////        if(parameter == "md"){
//////          paramValue = "kw"
//////        }else{
//////          paramValue = parameter
//////
//////        }
//////        Log.d("PAram" , paramValue)
//////        Log.d("Parameter", "Detected: $parameter ($confidence)")
//////
//////      }
//////
////////      return ModelExecutionResult(bitmapWithBoundingBoxes, "OCR result", ocrResults, paramValue)
//////    } catch (e: Exception) {
//////      val exceptionLog = "something went wrong: ${e.message}"
//////      Log.e(TAG, exceptionLog)
//////
////////      val emptyBitmap = ImageUtils.createEmptyBitmap(displayImageSize, displayImageSize)
////////      return ModelExecutionResult(emptyBitmap, exceptionLog, null, null)
//////    }
//////  }
////
////  /**
////   * Detects display regions in the image using a machine learning model.
////   *
////   * @param data The image data as a [Bitmap].
////   */
//////  private fun detectDisplay(data: Bitmap) {
//////    val detectionTensorImage = ImageUtils.bitmapToTensorImageForDisplayDetection(
//////      data,
//////      detectionImageWidth,
//////      detectionImageHeight,
//////      displayDetectionImageMean,
//////      displayDetectionImageStd
//////    )
//////
//////    val detectionInputs = arrayOf(detectionTensorImage.buffer.rewind())
//////    val detectionOutputs: HashMap<Int, Any> = HashMap<Int, Any>()
//////
//////    val boxes = Array(1) {
//////      Array(10) {
//////        FloatArray(4)
//////      }
//////    }
//////    val classes = Array(1) {
//////      FloatArray(
//////        10
//////      )
//////    }
//////    val scores = Array(1) {
//////      FloatArray(
//////        10
//////      )
//////    }
//////    val numOf = FloatArray(1)
//////
//////    detectionOutputs.put(0, scores);
//////    detectionOutputs.put(1, boxes);
//////    detectionOutputs.put(2, numOf);
//////    detectionOutputs.put(3, classes);
//////
//////    displayInterpreter.runForMultipleInputsOutputs(detectionInputs, detectionOutputs)
//////    val idx = scores[0].withIndex().maxByOrNull { it.value }?.index
//////    val box = if (idx != null) boxes[0][idx.toInt()] else null
//////
//////    if (box != null) {
//////      //convert [ymin, xmin, ymax, xmax] to [xmin, ymin, xmax, ymax]
//////      val bbox = BoundingBox()
//////      bbox.x_min = minOf(maxOf(box[1], 0.0f), 1.0f) * detectionImageWidth
//////      bbox.y_min = minOf(maxOf(box[0], 0.0f), 1.0f) * detectionImageHeight
//////      bbox.x_max = minOf(maxOf(box[3], 0.0f), 1.0f) * detectionImageWidth
//////      bbox.y_max = minOf(maxOf(box[2], 0.0f), 1.0f) * detectionImageHeight
//////      displayBox = bbox
//////
//////    }
//////  }
////
////  /**
////   * Parses detection results from the model output.
////   *
////   * @param output The raw output from the detection model.
////   * @return A list of pairs containing bounding boxes and their confidence scores.
////   */
////  private fun parseDetections(output: FloatArray): List<Pair<BoundingBox, Float>> {
////    val detections = mutableListOf<Pair<BoundingBox, Float>>()
////    for (i in 0 until output.size / 6) {
////      val xc = output[i * 6]
////      val yc = output[i * 6 + 1]
////      val w = output[i * 6 + 2]
////      val h = output[i * 6 + 3]
////      val classConf = output[i * 6 + 4]
////      val sixthElement = output[i * 6 + 5]
////
////
////      val detectionThreshold = 0.6f
////      if (classConf >= detectionThreshold) {
////        val bbox = BoundingBox().apply {
////          x_min = (xc - w / 2) * 320
////          x_max = (yc - h / 2) * 320
////          y_min = (xc + w / 2) * 320
////          y_max = (yc + h / 2) * 320
////        }
////        if (bbox.x_min > 0 && bbox.y_min > 0 && bbox.x_max < 320 && bbox.y_max < 320) {
////          detections.add(Pair(bbox, classConf))
////          Log.d(
////            TAG,
////            "recognizeSerialNumber: $classConf $sixthElement {${bbox.x_min}, ${bbox.y_min}, ${bbox.x_max}, ${bbox.y_max}}"
////          )
////        }
////      }
////    }
////    return detections
////  }
////
////  /**
////   * Detects serial number regions in the image using a machine learning model.
////   *
////   * @param data The image data as a [Bitmap].
////   * @return The [Bitmap] with detected serial number regions.
////   */
//////  fun detectSerialNumber(data: Bitmap): Bitmap {
//////    val serialNumberInterpreter = getInterpreter(baseContext, serialNumberDetectionModel)
//////    val meterTensorImage = ImageUtils.bitmapToTensorImageForDisplayDetection(
//////      data,
//////      detectionImageWidth,
//////      detectionImageHeight,
//////      displayDetectionImageMean,
//////      displayDetectionImageStd
//////    )
//////
//////    val inputBuffer = TensorBuffer.createFixedSize(intArrayOf(1, 320, 320, 3), DataType.FLOAT32)
//////    inputBuffer.loadBuffer(meterTensorImage.buffer)
//////
//////    val outputBuffer = TensorBuffer.createFixedSize(intArrayOf(1, 5, 2100), DataType.FLOAT32)
//////    serialNumberInterpreter.run(inputBuffer.buffer, outputBuffer.buffer)
//////    Log.d(TAG, "detectSerialNumber: inputBuffer: ${inputBuffer.floatArray.size} \n outputBuffer: ${outputBuffer.floatArray.size}")
//////
//////    val detections = parseDetections(outputBuffer.floatArray)
//////    // Transpose the detections if necessary (depending on your model's output format)
////////    val transposedDetections = transposeDetections(detections)
//////
//////    // Apply NMS to filter out redundant bounding boxes
//////    val finalDetections = applyNMS(detections)
//////
//////    // Get the best detection (if needed)
//////    val bestDetection = finalDetections.maxByOrNull { it.second }?.first
//////    Log.d(TAG, "detectSerialNumber: ${bestDetection!!.x_min} ${bestDetection.y_min} ${bestDetection.x_max} ${bestDetection.y_max}")
//////
//////    // Close the interpreter to release resources
//////    serialNumberInterpreter.close()
//////
//////    return recognizeSerialNumber(data, bestDetection!!)
//////  }
////
////  private fun applyNMS(detections: List<Pair<BoundingBox, Float>>): List<Pair<BoundingBox, Float>> {
////    // Implement Non-Maximum Suppression here
////    // This is a simplified example; for rotated bounding boxes or more complex cases,
////    // you may need a more sophisticated NMS approach.
////    val nmsDetections = mutableListOf<Pair<BoundingBox, Float>>()
////    // Sort detections by confidence
////    val sortedDetections = detections.sortedByDescending { it.second }
////
////    val selectedDetections = BooleanArray(sortedDetections.size) { true }
////    val iouThreshold = 0.5f
////
////    for (i in sortedDetections.indices) {
////      if (!selectedDetections[i]) continue
////      val detectionA = sortedDetections[i].first
////      for (j in i + 1 until sortedDetections.size) {
////        if (selectedDetections[j] && calculateIoU(detectionA, sortedDetections[j].first) > iouThreshold) {
////          selectedDetections[j] = false
////        }
////      }
////      nmsDetections.add(sortedDetections[i])
////    }
////    return nmsDetections
////  }
////
////  private fun calculateIoU(bbox1: BoundingBox, bbox2: BoundingBox): Float {
////    // Implement IoU (Intersection over Union) calculation
////    val xMin = max(bbox1.x_min, bbox2.x_min)
////    val yMin = max(bbox1.y_min, bbox2.y_min)
////    val xMax = min(bbox1.x_max, bbox2.x_max)
////    val yMax = min(bbox1.y_max, bbox2.y_max)
////
////    val intersectionArea = max(0f, xMax - xMin) * max(0f, yMax - yMin)
////    val bbox1Area = (bbox1.x_max - bbox1.x_min) * (bbox1.y_max - bbox1.y_min)
////    val bbox2Area = (bbox2.x_max - bbox2.x_min) * (bbox2.y_max - bbox2.y_min)
////    val unionArea = bbox1Area + bbox2Area - intersectionArea
////
////    return if (unionArea > 0f) intersectionArea / unionArea else 0f
////  }
////
////  /**
////   * Recognizes serial number from the given region in the image.
////   *
////   * @param data The image data as a [Bitmap].
////   * @param box The bounding box specifying the region of interest.
////   * @param function An optional function to handle the recognized text.
////   * @return The [Bitmap] with the recognized serial number highlighted.
////   */
////  private fun recognizeSerialNumber(
////    data: Bitmap,
////    box: BoundingBox?,
//////    detections: List<BoundingBox>,
////    function: ((String) -> Unit)? = null
////  ): Bitmap {
////    val bitmapWithBoundingBoxes = data.copy(Bitmap.Config.ARGB_8888, true)
////    val canvas = Canvas(bitmapWithBoundingBoxes)
////
////    val paint2 = Paint()
////    paint2.style = Paint.Style.STROKE
////    paint2.strokeWidth = 5.toFloat()
////    paint2.setColor(Color.BLUE)
////
////    val scaleX = data.width / 320f
////    val scaleY = data.height / 320f
////
////    Log.d(TAG, "Scales: $scaleX $scaleY")
////    val boundingBox = RectF(
////      box!!.x_min,
////      box.y_min,
////      box.x_max,
////      box.y_max
////    )
////    if (box != null) {
////      Log.d(TAG, "recognizeSerialNumber: ${box.x_min} ${box.y_min} ${box.x_max} ${box.y_max}")
////      canvas.drawRect(
////        boundingBox,
////        paint2
////      )
////    }
////
////    val destVertices = arrayOf(
////      PointF(boundingBox.left, boundingBox.bottom),
////      PointF(boundingBox.left, boundingBox.top),
////      PointF(boundingBox.right, boundingBox.top),
////      PointF(boundingBox.right, boundingBox.bottom)
////    )
////
////    return bitmapWithBoundingBoxes
////  }
////
////  fun perspectiveWarp(
////    inputBitmap: Bitmap,
////    dstPoints: Array<PointF>
////  ): Bitmap {
////    // Convert Bitmap to Mat
//////    val srcMat = Mat()
//////    Utils.bitmapToMat(inputBitmap, srcMat)
////
////    // Convert PointF arrays to Point arrays
//////    val dstPointsArray = dstPoints.map { Point(it.x.toDouble(), it.y.toDouble()) }.toTypedArray()
////
//////    val srcMatOfPoint2f = MatOfPoint2f(dstPointsArray[0], dstPointsArray[1], dstPointsArray[2], dstPointsArray[3])
//////        Log.d(TAG, "srcPointsArray: ${srcPointsArray[1]}, ${srcPointsArray[0]}, ${srcPointsArray[2]}, ${srcPointsArray[3]}")
//////        val dstMatOfPoint2f = MatOfPoint2f(dstPointsArray[1], dstPointsArray[0], dstPointsArray[2], dstPointsArray[3])
//////    val dstMatOfPoint2f = MatOfPoint2f(Point(0.0, 30.0), Point(0.0, 0.0), Point(199.0, 0.0), Point(199.0, 30.0))
//////    Log.d(TAG, "dstPointsArray: ${dstPointsArray[1]}, ${dstPointsArray[0]}, ${dstPointsArray[2]}, ${dstPointsArray[3]}")
//////
//////    // Calculate the perspective transformation matrix
//////    val perspectiveTransform = Imgproc.getPerspectiveTransform(srcMatOfPoint2f, dstMatOfPoint2f)
//////
//////    // Apply the perspective warp
//////    val outputMat = Mat()
//////    Imgproc.warpPerspective(srcMat, outputMat, perspectiveTransform, Size(200.0, 50.0))
////
////    // Convert Mat back to Bitmap
//////    val outputBitmap = ImageUtils.createEmptyBitmap(200, 50, 0, Bitmap.Config.ARGB_8888)
//////    Utils.matToBitmap(outputMat, outputBitmap)
////
//////    return outputBitmap
//////  }
////
//////  fun recognizeSerialNumber(bitmap: Bitmap, onTextDetect: (String, Bitmap) -> Unit){
//////
//////    val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
//////    val image = InputImage.fromBitmap(bitmap, 0)
//////
//////    recognizer.process(image)
//////      .addOnSuccessListener { visionText ->
//////        Log.d(TAG, "recognizeSerialNumber: ${visionText.text}")
//////        onTextDetect(visionText.text, bitmap)
//////      }
//////      .addOnFailureListener { Log.d(TAG, "getReadingType: ${it.message}") }
//////  }
////
//////  fun perspectiveWarp(image: Bitmap, bbox: BoundingBox): Bitmap {
//////    val srcPoints = Mat(4, 1, CvType.CV_32FC2).apply {
//////      put(0, 0, bbox.x_min.toDouble(), bbox.y_min.toDouble())
//////      put(1, 0, bbox.x_max.toDouble(), bbox.y_min.toDouble())
//////      put(2, 0, bbox.x_max.toDouble(), bbox.y_max.toDouble())
//////      put(3, 0, bbox.x_min.toDouble(), bbox.y_max.toDouble())
//////    }
//////
//////    val dstPoints = Mat(4, 1, CvType.CV_32FC2).apply {
//////      put(0, 0, 0.0, 0.0)
//////      put(1, 0, bbox.x_max - bbox.x_min.toDouble(), 0.0)
//////      put(2, 0, bbox.x_max - bbox.x_min.toDouble(), bbox.y_max - bbox.y_min.toDouble())
//////      put(3, 0, 0.0, bbox.y_max - bbox.y_min.toDouble())
//////    }
//////
//////    val perspectiveTransform = getPerspectiveTransform(srcPoints, dstPoints)
//////
//////    val outputMat = Mat()
//////    val originalMat = Mat()
//////    bitmapToMat(image, originalMat)
//////
//////    warpPerspective(
//////      originalMat,
//////      outputMat,
//////      perspectiveTransform,
//////      Size(((bbox.x_max + 40) - (bbox.x_min + 40)).toDouble(), ((bbox.y_max + 30) - (bbox.y_min + 30)).toDouble())
//////    )
//////
//////    val outputBitmap = Bitmap.createBitmap(outputMat.cols(), outputMat.rows(), Bitmap.Config.ARGB_8888)
//////    matToBitmap(outputMat, outputBitmap)
//////
//////    return outputBitmap
//////  }
////
////  /**
////   * Detects text regions in the image using a machine learning model.
////   *
////   * @param data The image data as a [Bitmap].
////   */
//////  private fun detectTexts(data: Bitmap) {
//////    val detectionTensorImage =
//////      ImageUtils.bitmapToTensorImageForDetection(
//////        data,
//////        detectionImageWidth,
//////        detectionImageHeight
//////      )
//////
//////    val detectionInputs = arrayOf(detectionTensorImage.buffer.rewind())
//////    val detectionOutputs: HashMap<Int, Any> = HashMap()
//////
//////    val detectionScores =
//////      Array(1) { Array(detectionOutputNumRows) { Array(detectionOutputNumCols) { FloatArray(1) } } }
//////    val detectionGeometries =
//////      Array(1) { Array(detectionOutputNumRows) { Array(detectionOutputNumCols) { FloatArray(5) } } }
//////    detectionOutputs.put(0, detectionScores)
//////    detectionOutputs.put(1, detectionGeometries)
//////
//////    detectionInterpreter.runForMultipleInputsOutputs(detectionInputs, detectionOutputs)
//////
//////    val transposeddetectionScores =
//////      Array(1) { Array(1) { Array(detectionOutputNumRows) { FloatArray(detectionOutputNumCols) } } }
//////    val transposedDetectionGeometries =
//////      Array(1) { Array(5) { Array(detectionOutputNumRows) { FloatArray(detectionOutputNumCols) } } }
//////
//////    // transpose detection output tensors
//////    for (i in 0 until transposeddetectionScores[0][0].size) {
//////      for (j in 0 until transposeddetectionScores[0][0][0].size) {
//////        for (k in 0 until 1) {
//////          transposeddetectionScores[0][k][i][j] = detectionScores[0][i][j][k]
//////        }
//////        for (k in 0 until 5) {
//////          transposedDetectionGeometries[0][k][i][j] = detectionGeometries[0][i][j][k]
//////        }
//////      }
//////    }
//////
//////    val detectedRotatedRects = ArrayList<RotatedRect>()
//////    val detectedConfidences = ArrayList<Float>()
//////
//////    for (y in 0 until transposeddetectionScores[0][0].size) {
//////      val detectionScoreData = transposeddetectionScores[0][0][y]
//////      val detectionGeometryX0Data = transposedDetectionGeometries[0][0][y]
//////      val detectionGeometryX1Data = transposedDetectionGeometries[0][1][y]
//////      val detectionGeometryX2Data = transposedDetectionGeometries[0][2][y]
//////      val detectionGeometryX3Data = transposedDetectionGeometries[0][3][y]
//////      val detectionRotationAngleData = transposedDetectionGeometries[0][4][y]
//////
//////      for (x in 0 until transposeddetectionScores[0][0][0].size) {
//////        if (detectionScoreData[x] < 0.5) {
//////          continue
//////        }
//////        val offsetX = x * 4.0
//////        val offsetY = y * 4.0
//////
//////        val h = detectionGeometryX0Data[x] + detectionGeometryX2Data[x]
//////        val w = detectionGeometryX1Data[x] + detectionGeometryX3Data[x]
//////
//////        val angle = detectionRotationAngleData[x]
//////        val cos = Math.cos(angle.toDouble())
//////        val sin = Math.sin(angle.toDouble())
//////
//////        val offset =
//////          Point(
//////            offsetX + cos * detectionGeometryX1Data[x] + sin * detectionGeometryX2Data[x],
//////            offsetY - sin * detectionGeometryX1Data[x] + cos * detectionGeometryX2Data[x]
//////          )
//////        val p1 = Point(-sin * h + offset.x, -cos * h + offset.y)
//////        val p3 = Point(-cos * w + offset.x, sin * w + offset.y)
//////        val center = Point(0.5 * (p1.x + p3.x), 0.5 * (p1.y + p3.y))
//////
//////        val textDetection =
//////          RotatedRect(
//////            center,
//////            Size(w.toDouble(), h.toDouble()),
//////            (-1 * angle * 180.0 / Math.PI)
//////          )
//////        detectedRotatedRects.add(textDetection)
//////        detectedConfidences.add(detectionScoreData[x])
//////      }
//////    }
//////
//////    detectedConfidencesMat = if (detectedConfidences.size > 0) MatOfFloat(vector_float_to_Mat(detectedConfidences)) else MatOfFloat()
//////    boundingBoxesMat = if (detectedRotatedRects.size > 0) MatOfRotatedRect(vector_RotatedRect_to_Mat(detectedRotatedRects)) else MatOfRotatedRect()
//////
//////    NMSBoxesRotated(
//////      boundingBoxesMat,
//////      detectedConfidencesMat,
//////      detectionConfidenceThreshold.toFloat(),
//////      detectionNMSThreshold.toFloat(),
//////      indicesMat
//////    )
//////  }
////
////  /**
////   * Recognizes text from the detected regions in the image.
////   *
////   * @param data The image data as a [Bitmap].
////   * @param displayBox The bounding box specifying the display region.
////   * @param boundingBoxesMat The matrix containing bounding boxes of detected regions.
////   * @param indicesMat The matrix containing indices of detected regions.
////   * @return The [Bitmap] with recognized texts highlighted.
////   */
////  private fun recognizeTexts(
////    data: Bitmap,
////    displayBox: BoundingBox?,
////    boundingBoxesMat: MatOfRotatedRect,
////    indicesMat: MatOfInt
////  ): Bitmap {
////    Log.d(TAG, "recognizeTexts: $displayBox 1")
////    val bitmapWithBoundingBoxes = data.copy(Bitmap.Config.ARGB_8888, true)
////    val canvas = Canvas(bitmapWithBoundingBoxes)
////    val paint = Paint()
////    paint.style = Paint.Style.STROKE
////    paint.strokeWidth = 5.toFloat()
////    paint.setColor(Color.GREEN)
////
////    val paint2 = Paint()
////    paint2.style = Paint.Style.STROKE
////    paint2.strokeWidth = 5.toFloat()
////    paint2.setColor(Color.BLUE)
////
////    if (displayBox != null)
////      canvas.drawRect(
////        displayBox.x_min*ratioWidth,
////        displayBox.y_min*ratioHeight,
////        displayBox.x_max*ratioWidth,
////        displayBox.y_max*ratioHeight,
////        paint2)
////
////    // Find the text box has the maximum IOU with display box
////    val ious:MutableList<Float> = ArrayList()
////    for (i in indicesMat.toArray()) {
////      val boundingBox = boundingBoxesMat.toArray()[i]
////      val srcVertices = ArrayList<Point>()
////
////      val boundingBoxPointsMat = Mat()
////      boxPoints(boundingBox, boundingBoxPointsMat)
////
////      for (j in 0 until 4) {
////        srcVertices.add(
////          Point(
////            boundingBoxPointsMat.get(j, 0)[0],
////            boundingBoxPointsMat.get(j, 1)[0]
////          )
////        )
////      }
////
////      val srcVerticesMat =
////        MatOfPoint2f(srcVertices[0], srcVertices[1], srcVertices[2], srcVertices[3])
////
////      val r = srcVerticesMat.toArray()
////      val x_min = minOf(r[0].x, r[1].x, r[2].x, r[3].x).toFloat()
////      val y_min = minOf(r[0].y, r[1].y, r[2].y, r[3].y).toFloat()
////      val x_max = maxOf(r[0].x, r[1].x, r[2].x, r[3].x).toFloat()
////      val y_max = maxOf(r[0].y, r[1].y, r[2].y, r[3].y).toFloat()
////
////      val textBox = BoundingBox()
////      textBox.x_min = x_min
////      textBox.y_min = y_min
////      textBox.x_max = x_max
////      textBox.y_max = y_max
////
////      val iou = if (displayBox != null) iou(textBox, displayBox) else 0.0f
////      ious += iou
////    }
////
////    var best_iou_idx =  ious.withIndex().maxByOrNull { it.value }?.index
////    if (best_iou_idx == null)
////      best_iou_idx = 0
////
////    val boundingBox = boundingBoxesMat.toArray()[indicesMat.toArray()[best_iou_idx]]
////    boundingBox.size.height += 10.toDouble()
////    boundingBox.size.width += 10.toDouble()
////    val targetVertices = ArrayList<Point>()
////    targetVertices.add(Point(0.toDouble(), (recognitionImageHeight - 1).toDouble()))
////    targetVertices.add(Point(0.toDouble(), 0.toDouble()))
////    targetVertices.add(Point((recognitionImageWidth - 1).toDouble(), 0.toDouble()))
////    targetVertices.add(
////      Point((recognitionImageWidth - 1).toDouble(), (recognitionImageHeight - 1).toDouble())
////    )
////
////    val srcVertices = ArrayList<Point>()
////
////    val boundingBoxPointsMat = Mat()
////    boxPoints(boundingBox, boundingBoxPointsMat)
////    for (j in 0 until 4) {
////      srcVertices.add(
////        Point(
////          boundingBoxPointsMat.get(j, 0)[0] * ratioWidth,
////          boundingBoxPointsMat.get(j, 1)[0] * ratioHeight
////        )
////      )
////      if (j != 0) {
////        canvas.drawLine(
////          (boundingBoxPointsMat.get(j, 0)[0] * ratioWidth).toFloat(),
////          (boundingBoxPointsMat.get(j, 1)[0] * ratioHeight).toFloat(),
////          (boundingBoxPointsMat.get(j - 1, 0)[0] * ratioWidth).toFloat(),
////          (boundingBoxPointsMat.get(j - 1, 1)[0] * ratioHeight).toFloat(),
////          paint
////        )
////      }
////    }
////    canvas.drawLine(
////      (boundingBoxPointsMat.get(0, 0)[0] * ratioWidth).toFloat(),
////      (boundingBoxPointsMat.get(0, 1)[0] * ratioHeight).toFloat(),
////      (boundingBoxPointsMat.get(3, 0)[0] * ratioWidth).toFloat(),
////      (boundingBoxPointsMat.get(3, 1)[0] * ratioHeight).toFloat(),
////      paint
////    )
////
////    val srcVerticesMat =
////      MatOfPoint2f(srcVertices[0], srcVertices[1], srcVertices[2], srcVertices[3])
////    Log.d(TAG, "srcVertices: ${srcVertices[0]}, ${srcVertices[1]}, ${srcVertices[2]}, ${srcVertices[3]}")
////    val targetVerticesMat =
////      MatOfPoint2f(targetVertices[0], targetVertices[1], targetVertices[2], targetVertices[3])
////    Log.d(TAG, "targetVertices: ${targetVertices[0]}, ${targetVertices[1]}, ${targetVertices[2]}, ${targetVertices[3]}")
////    val rotationMatrix = getPerspectiveTransform(srcVerticesMat, targetVerticesMat)
////    val recognitionBitmapMat = Mat()
////    val srcBitmapMat = Mat()
////    bitmapToMat(data, srcBitmapMat)
////    warpPerspective(
////      srcBitmapMat,
////      recognitionBitmapMat,
////      rotationMatrix,
////      Size(recognitionImageWidth.toDouble(), recognitionImageHeight.toDouble())
////    )
////
////    val recognitionBitmap =
////      ImageUtils.createEmptyBitmap(
////        recognitionImageWidth,
////        recognitionImageHeight,
////        0,
////        Bitmap.Config.ARGB_8888
////      )
////    matToBitmap(recognitionBitmapMat, recognitionBitmap)
////
////    val recognitionTensorImage =
////      ImageUtils.bitmapToTensorImageForRecognition(
////        recognitionBitmap,
////        recognitionImageWidth,
////        recognitionImageHeight,
////        recognitionImageMean,
////        recognitionImageStd
////      )
////
////    recognitionResult.rewind()
////    recognitionInterpreter.run(recognitionTensorImage.buffer, recognitionResult)
////
////    var recognizedText = ""
////    for (k in 0 until recognitionModelOutputSize) {
////      var alphabetIndex = recognitionResult.getInt(k * 8)
////      if (alphabetIndex in 0..alphabets.length - 1)
////        recognizedText = recognizedText + alphabets[alphabetIndex]
////    }
////
////    Log.d("Recognition result:", recognizedText)
////    if (recognizedText != "")
////      ocrResults = recognizedText
////
////    return bitmapWithBoundingBoxes
////  }
////
////  /**
////   * Classifies an image using a pre-trained model.
////   *
////   * @param image The bitmap image to classify.
////   * @return `true` if the image belongs to the desired class; `false` otherwise.
////   */
////  fun classifyImage(image: Bitmap): Boolean {
////    return try {
////      // Initialize interpreter and tensor image
////      val meterInterpreter = getInterpreter(baseContext, meterDetectionModel)
////      val meterTensorImage = ImageUtils.bitmapToTensorImageForDisplayDetection(
////        image,
////        exceptionImageWidth,
////        exceptionImageHeight,
////        displayDetectionImageMean,
////        displayDetectionImageStd
////      )
////
////      val inputBuffer = TensorBuffer.createFixedSize(intArrayOf(1, 224, 224, 3), DataType.FLOAT32)
////      inputBuffer.loadBuffer(meterTensorImage.buffer)
////
////      // Create output buffer
////      val outputBuffer = TensorBuffer.createFixedSize(intArrayOf(1, 2), DataType.FLOAT32)
////
////      // Run model inference and close interpreter
////      meterInterpreter.use { interpreter ->
////        interpreter.run(inputBuffer.buffer, outputBuffer.buffer)
////      }
////
////      // Get the predicted class
////      val predictedClassIndex = outputBuffer.floatArray.indices.maxByOrNull { outputBuffer.floatArray[it] } ?: -1
////      Log.d("FATAL", "predictedClassIndex: $predictedClassIndex")
////
////      // Return true if the predicted class index is 1 (or any specific index you want to consider as the positive class)
////      predictedClassIndex == 1
////    } catch (e: Exception) {
////      e.printStackTrace()
////      Log.d(TAG, "Error during classification: $e")
////      false
////    }
////  }
////
////
////  /**
////   * Checks if the meter in the image is dirty.
////   *
////   * @param image The bitmap image of the meter.
////   * @return `true` if the meter is detected as dirty; `false` otherwise.
////   */
////  fun checkMeterDirty(image: Bitmap): Boolean {
////    return try {
////      val imageSize = 224
////      val bmp = ImageUtils.resizeBitmap(image, imageSize, imageSize)
////
////      // Prepare the input tensor buffer
////      val inputFeature0 =
////        TensorBuffer.createFixedSize(intArrayOf(1, imageSize, imageSize, 3), DataType.FLOAT32)
////      val byteBuffer = ByteBuffer.allocateDirect(4 * imageSize * imageSize * 3)
////      byteBuffer.order(ByteOrder.nativeOrder())
////      val intValues = IntArray(imageSize * imageSize)
////      bmp.getPixels(intValues, 0, bmp.width, 0, 0, bmp.width, bmp.height)
////      var pixel = 0
////      // Convert the bitmap into ByteBuffer format suitable for the model
////      for (i in 0 until imageSize) {
////        for (j in 0 until imageSize) {
////          val value = intValues[pixel++] // RGB
////          byteBuffer.putFloat((value shr 16 and 0xFF) * (1f / 255 / 2) - 1)
////          byteBuffer.putFloat((value shr 8 and 0xFF) * (1f / 255 / 2) - 1)
////          byteBuffer.putFloat((value and 0xFF) * (1f / 255 / 2) - 1)
////        }
////      }
////      inputFeature0.loadBuffer(byteBuffer)
////
////      // Run the meter_dirty_model interpreter
////      val outputFeature0 = TensorBuffer.createFixedSize(intArrayOf(1, 2), DataType.FLOAT32)
////      meterDirtyInterpreter.run(inputFeature0.buffer, outputFeature0.buffer)
////
////      // Get the model's prediction result
////      val confidences = outputFeature0.floatArray
////      var maxPos = 0
////      var maxConfidence = 0.0f
////      for (i in confidences.indices) {
////        if (confidences[i] > maxConfidence) {
////          maxConfidence = confidences[i]
////          maxPos = i
////        }
////      }
////      val classes = arrayOf("OK", "Blurred")
////
////      // Return true if the prediction is "OK", otherwise false
////      maxPos == 0
////
////    } catch (e: IOException) {
////      e.printStackTrace()
////      false
////    }
////  }
////
////  /**
////   * Recognizes reading type from an image and performs additional processing.
////   *
////   * @param data The bitmap image containing the text.
////   * @param originalPhoto The file path to the original photo for additional processing.
////   * @param onTextDetection Callback function to handle detected text and processed bitmap.
////   */
////  fun recognizeType(
////    data: Bitmap,
////    originalPhoto: String,
////    onTextDetection: (text: String, bmp: Bitmap) -> Unit
////  ){
////    val bitmapWithBoundingBoxes = data.copy(Bitmap.Config.ARGB_8888, true)
////    val canvas = Canvas(bitmapWithBoundingBoxes)
////    val paint = Paint()
////    paint.style = Paint.Style.STROKE
////    paint.strokeWidth = 5.toFloat()
////    paint.setColor(Color.GREEN)
////
////    val paint2 = Paint()
////    paint2.style = Paint.Style.STROKE
////    paint2.strokeWidth = 5.toFloat()
////    paint2.setColor(Color.BLUE)
////
////    Log.d(TAG, "recognizeType: $displayBox 2")
////    if (displayBox != null)
////      canvas.drawRect(
////        displayBox?.x_min?.times(ratioWidth) ?: 0f,
////        displayBox?.y_min?.times(ratioHeight) ?: 0f,
////        displayBox?.x_max?.times(ratioWidth) ?: 0f,
////        displayBox?.y_max?.times(ratioHeight) ?: 0f,
////        paint2)
////
////    // Find the text box has the maximum IOU with display box
////    val ious:MutableList<Float> = ArrayList()
////    for (i in indicesMat.toArray()) {
////      val boundingBox = boundingBoxesMat.toArray()[i]
////      val srcVertices = ArrayList<Point>()
////
////      val boundingBoxPointsMat = Mat()
////      boxPoints(boundingBox, boundingBoxPointsMat)
////
////      for (j in 0 until 4) {
////        srcVertices.add(
////          Point(
////            boundingBoxPointsMat.get(j, 0)[0],
////            boundingBoxPointsMat.get(j, 1)[0]
////          )
////        )
////      }
////
////      val srcVerticesMat =
////        MatOfPoint2f(srcVertices[0], srcVertices[1], srcVertices[2], srcVertices[3])
////
////      val r = srcVerticesMat.toArray()
////      val x_min = minOf(r[0].x, r[1].x, r[2].x, r[3].x).toFloat()
////      val y_min = minOf(r[0].y, r[1].y, r[2].y, r[3].y).toFloat()
////      val x_max = maxOf(r[0].x, r[1].x, r[2].x, r[3].x).toFloat()
////      val y_max = maxOf(r[0].y, r[1].y, r[2].y, r[3].y).toFloat()
////
////      val textBox = BoundingBox()
////      textBox.x_min = x_min
////      textBox.y_min = y_min
////      textBox.x_max = x_max
////      textBox.y_max = y_max
////
////      val iou = if (displayBox != null) iou(textBox, displayBox!!) else 0.0f
////      ious += iou
////    }
////
////    var best_iou_idx =  ious.withIndex().maxByOrNull { it.value }?.index
////    if (best_iou_idx == null)
////      best_iou_idx = 0
////
////    val boundingBox = boundingBoxesMat.toArray()[indicesMat.toArray()[best_iou_idx]]
////    boundingBox.size.height += 40.toDouble()
////    boundingBox.size.width += 30.toDouble()
////    val targetVertices = ArrayList<Point>()
////    val srcVertices = ArrayList<Point>()
////
////    val boundingBoxPointsMat = Mat()
////    boxPoints(boundingBox, boundingBoxPointsMat)
////    for (j in 0 until 4) {
////      srcVertices.add(
////        Point(
////          boundingBoxPointsMat.get(j, 0)[0] * ratioWidth,
////          boundingBoxPointsMat.get(j, 1)[0] * ratioHeight
////        )
////      )
////      if (j != 0) {
////        canvas.drawLine(
////          (boundingBoxPointsMat.get(j, 0)[0] * ratioWidth).toFloat(),
////          (boundingBoxPointsMat.get(j, 1)[0] * ratioHeight).toFloat(),
////          (boundingBoxPointsMat.get(j - 1, 0)[0] * ratioWidth).toFloat(),
////          (boundingBoxPointsMat.get(j - 1, 1)[0] * ratioHeight).toFloat(),
////          paint
////        )
////      }
////    }
////    canvas.drawLine(
////      (boundingBoxPointsMat.get(0, 0)[0] * ratioWidth).toFloat(),
////      (boundingBoxPointsMat.get(0, 1)[0] * ratioHeight).toFloat(),
////      (boundingBoxPointsMat.get(3, 0)[0] * ratioWidth).toFloat(),
////      (boundingBoxPointsMat.get(3, 1)[0] * ratioHeight).toFloat(),
////      paint
////    )
////
////    val height = data.height
////    val width = data.width
////    var originalImageBitmap = BitmapFactory.decodeFile(originalPhoto)
////    var isBlur = ImageUtils.isBlurredImage(originalImageBitmap)
////    originalImageBitmap = originalImageBitmap.rotate(90f)
////    val dimension: Pair<Float, Float> =
////      Pair(
////        first = (originalImageBitmap.height/height).toFloat(),
////        second = (originalImageBitmap.width/width).toFloat()
////      )
////
////    var x1 = srcVertices[0].x.times(dimension.second)
////    var x2 = srcVertices[1].x.times(dimension.second)
////    var x3 = srcVertices[2].x.times(dimension.second)
////    var x4 = srcVertices[3].x.times(dimension.second)
////
////    var y1 = srcVertices[0].y.times(dimension.first)
////    var y2 = srcVertices[1].y.times(dimension.first)
////    var y3 = srcVertices[2].y.times(dimension.first)
////    var y4 = srcVertices[3].y.times(dimension.first)
////
////    val H = (max(y1 - y2, y4 - y3) / 10) * 1.0
////    val W = (max(x1 - x4, x3 - x2) / 10) * 1.0
////
//////    x1 -= W
//////    x2 -= W
//////    x3 += W
//////    x4 += W
////    y1 += H
////    y4 += H
////    y2 -= H
////    y3 -= H
////    if (y1 < 0 || y2 < 0) {
////      y1 = 0.0
////      y2 = 0.0
////    }
////    if (x1 < 0 || x4 < 0) {
////      x1 = 0.0
////      x4 = 0.0
////    }
////    if (y3 > originalImageBitmap.height || y4 > originalImageBitmap.height) {
////      y3 = height.toDouble()
////      y4 = height.toDouble()
////    }
////    if (x2 > originalImageBitmap.width || x3 > originalImageBitmap.width) {
////      x2 = width.toDouble()
////      x3 = width.toDouble()
////    }
////
////
////    val xMin = min(x1, x2)
////    val yMin = min(y2, y3)
////    val xMax = max(x3, x4)
////    val yMax = max(y1, y4)
////
////    targetVertices.add(Point(0.0, yMax - yMin))
////    targetVertices.add(Point(0.0, 0.0))
////    targetVertices.add(Point(xMax - xMin, 0.0))
////    targetVertices.add(Point(xMax - xMin, yMax - yMin))
////
////    val p1 = Point(x1, y1)
////    val p2 = Point(x2, y2)
////    val p3 = Point(x3, y3)
////    val p4 = Point(x4, y4)
////
////    val points = listOf(p1, p2, p3, p4)
////
////    val srcVerticesMat =
////      MatOfPoint2f(p1, p2, p3, p4)
////
////    val targetVerticesMat =
////      MatOfPoint2f(targetVertices[0], targetVertices[1], targetVertices[2], targetVertices[3])
////    val rotationMatrix = getPerspectiveTransform(srcVerticesMat, targetVerticesMat)
////    val recognitionBitmapMat = Mat()
////    val srcBitmapMat = Mat()
////    bitmapToMat(originalImageBitmap, srcBitmapMat)
////    warpPerspective(
////      srcBitmapMat,
////      recognitionBitmapMat,
////      rotationMatrix,
//////      Size(recognitionImageWidth.toDouble(), recognitionImageHeight.toDouble())
////      Size(xMax - xMin, yMax - yMin)
////    )
////
////    val recognitionBitmap =
////      ImageUtils.createEmptyBitmap(
////        (xMax - xMin).toInt(),
////        (yMax - yMin).toInt(),
////        0,
////        Bitmap.Config.ARGB_8888
////      )
////    matToBitmap(recognitionBitmapMat, recognitionBitmap)
////
////    val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
////    val image = InputImage.fromBitmap(recognitionBitmap, 0)
////
////    recognizer.process(image)
////      .addOnSuccessListener {visionText ->
////        // Task completed successfully
////        // ...
////        Log.d("FATAL", "recognizeReadingType: ${visionText.text}")
////        onTextDetection(visionText.text, recognitionBitmap)
////      }
////      .addOnFailureListener { Log.d("FATAL", "getReadingType: ${it.message}") }
////  }
////
////  /**
////   * Crops a bitmap image based on a list of points.
////   *
////   * @param bitmap The original bitmap image.
////   * @param points A list of points defining the region to crop.
////   * @return The cropped bitmap.
////   */
////  fun cropBitmap(bitmap: Bitmap, points: List<Point>): Bitmap {
////    // Create a new bitmap with the same width and height as the original bitmap.
////    val croppedBitmap = Bitmap.createBitmap(bitmap.width, bitmap.height, bitmap.config)
////
////    // Create a path that will be used to crop the bitmap.
////    val path = Path()
////    for (point in points) {
////      path.moveTo(point.x.toFloat(), point.y.toFloat())
////    }
////    path.close()
////
////    // Crop the bitmap using the path.
////    val canvas = Canvas(croppedBitmap)
////    canvas.clipPath(path)
////    canvas.drawBitmap(bitmap, 0f, 0f, null)
////
////    return croppedBitmap
////  }
////
////  // base:
////  // https://github.com/tensorflow/tensorflow/blob/master/tensorflow/lite/java/demo/app/src/main/java/com/example/android/tflitecamerademo/ImageClassifier.java
////  /**
////   * Loads a model file from the assets folder.
////   *
////   * @param context The application context.
////   * @param modelFile The name of the model file in the assets folder.
////   * @return A mapped byte buffer containing the model data.
////   * @throws IOException If the model file cannot be loaded.
////   */
////  @Throws(IOException::class)
////  private fun loadModelFileFromInternalStorage(context: Context, modelFileName: String): MappedByteBuffer {
////    val file = File(context.filesDir, modelFileName)
////    val inputStream = FileInputStream(file)
////    val fileChannel = inputStream.channel
////    val fileSize = file.length()
////    return fileChannel.map(FileChannel.MapMode.READ_ONLY, 0, fileSize)
////  }
////
////  @Throws(IOException::class)
////  private fun loadModelFile(context: Context, modelFile: String): MappedByteBuffer {
////    val fileDescriptor = context.assets.openFd(modelFile)
////    val inputStream = FileInputStream(fileDescriptor.fileDescriptor)
////    val fileChannel = inputStream.channel
////    val startOffset = fileDescriptor.startOffset
////    val declaredLength = fileDescriptor.declaredLength
////    val retFile = fileChannel.map(FileChannel.MapMode.READ_ONLY, startOffset, declaredLength)
////    fileDescriptor.close()
////    return retFile
////  }
////
////
////
////  /**
////   * Retrieves an Interpreter for running TensorFlow Lite models.
////   *
////   * @param context The application context.
////   * @param modelName The name of the model file.
////   * @return An instance of the TensorFlow Lite Interpreter.
////   * @throws IOException If the interpreter cannot be created.
////   */
////  @Throws(IOException::class)
////  private fun getInterpreter(context: Context, modelFileName: String): Interpreter {
////    val tfliteOptions = Interpreter.Options()
////    tfliteOptions.setNumThreads(numberThreads)
////    //return Interpreter(loadModelFileFromInternalStorage(context, modelFileName), tfliteOptions)
////    return Interpreter(loadModelFileFromInternalStorage(context, modelFileName), tfliteOptions)
////  }
////
////
////
////  /**
////   * Releases resources used by the interpreters.
////   */
////  override fun close() {
////    detectionInterpreter.close()
////    recognitionInterpreter.close()
////    meterDirtyInterpreter.close()
////  }
////
////  /**
////   * Calculates the Intersection over Union (IoU) between two bounding boxes.
////   * Given two bounding , compute the intersecton over union of the two, which is area of overlap divided by area of union
////   * Returns: iou: `float32`Intersection over union value with a range `0~1`
////   *
////   * @param boxA The first bounding box.
////   * @param boxB The second bounding box.
////   * @return The IoU value, ranging from 0 to 1.
////   */
////  private fun iou(boxA: BoundingBox, boxB: BoundingBox): Float {
////    // determine the (x, y)-coordinates of the intersection rectangle
////    val xA = maxOf(boxA.x_min, boxB.x_min)
////    val yA = maxOf(boxA.y_min, boxB.y_min)
////    val xB = minOf(boxA.x_max, boxB.x_max)
////    val yB = minOf(boxA.y_max, boxB.y_max)
////
////    // compute the area of intersection rectangle
////    val interArea = abs(maxOf(xB - xA, 0.0f) * maxOf(yB - yA, 0.0f))
////    if (interArea.toInt() == 0)
////      return 0.0f
////
////    // compute the area of both the prediction and ground-truth
////    val boxAArea = abs((boxA.x_max - boxA.x_min) * (boxA.y_max - boxA.y_min))
////    val boxBArea = abs((boxB.x_max - boxB.x_min) * (boxB.y_max - boxB.y_min))
////
////    val iou = interArea / (boxAArea + boxBArea - interArea)
////    return iou
////  }
////
////  /**
////   * Rectangle for representing bounding box detected by display detection
////   */
////  class BoundingBox {
////    var x_min: Float = 0.0f
////    var y_min: Float = 0.0f
////    var x_max: Float = 0.0f
////    var y_max: Float = 0.0f
////  }
////
////  companion object {
////    const val TAG = "OCRModelExecutor"
////    private const val displayDetectionModel = "display_detection.tflite"
////    private const val serialNumberDetectionModel = "serial_number_detection.tflite"
////    private const val textDetectionModel = "reading_detectionV2.tflite"
////    private const val textRecognitionModel = "reading_ocrV3.tflite"
////    private const val meterdirtmodel = "meter_dirty_model.tflite"
////    private const val meterDetectionModel = "model.tflite"
////    private const val numberThreads = 5
////    private const val alphabets = "0123456789."
////    private const val displayDetectionImageMean = 0.toFloat()
////    private const val displayDetectionImageStd = 255.toFloat()
////    private const val displayImageSize = 257
////    private const val detectionImageHeight = 320
////    private const val detectionImageWidth = 320
////    private val detectionOutputNumRows = 80
////    private val detectionOutputNumCols = 80
////    private val detectionConfidenceThreshold = 0.1
////    private val detectionNMSThreshold = 0.2
////    private const val recognitionImageHeight = 31
////    private const val recognitionImageWidth = 200
////    private const val recognitionImageMean = 0.toFloat()
////    private const val recognitionImageStd = 255.toFloat()
////    private const val recognitionModelOutputSize = 48
////
////    private const val exceptionImageHeight = 224
////    private const val exceptionImageWidth = 224
////  }
////}
//
