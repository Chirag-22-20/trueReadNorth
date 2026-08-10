/* Copyright 2021 The TensorFlow Authors. All Rights Reserved.

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

    http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.
==============================================================================
*/

package com.sujanix.truereadlink.utils

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Context.CAMERA_SERVICE
import android.content.SharedPreferences
import android.graphics.*
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.Image
import android.media.Image.Plane
import android.net.Uri
import android.util.Log
import android.util.SparseIntArray
import android.view.Surface
import androidx.camera.core.ImageProxy
import androidx.core.net.toFile
import androidx.exifinterface.media.ExifInterface
import com.sujanix.truereadlink.OCRModelExecutor
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfDouble
import org.opencv.core.MatOfPoint
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import org.tensorflow.lite.DataType
import org.tensorflow.lite.support.common.ops.NormalizeOp
import org.tensorflow.lite.support.image.ImageProcessor
import org.tensorflow.lite.support.image.TensorImage
import org.tensorflow.lite.support.image.ops.ResizeOp
import org.tensorflow.lite.support.image.ops.TransformToGrayscaleOp
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.util.*
import kotlin.math.sqrt


/** Collection of image reading and manipulation utilities in the form of static functions. */
abstract class ImageUtils {
  companion object {

    /**
     * Helper function used to convert an EXIF orientation enum into a transformation matrix that
     * can be applied to a bitmap.
     *
     * @param orientation
     * - One of the constants from [ExifInterface]
     */
    private fun decodeExifOrientation(orientation: Int): Matrix {
      val matrix = Matrix()

      // Apply transformation corresponding to declared EXIF orientation
      when (orientation) {
        ExifInterface.ORIENTATION_NORMAL, ExifInterface.ORIENTATION_UNDEFINED -> Unit
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90F)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180F)
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270F)
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1F, 1F)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1F, -1F)
        ExifInterface.ORIENTATION_TRANSPOSE -> {
          matrix.postScale(-1F, 1F)
          matrix.postRotate(270F)
        }
        ExifInterface.ORIENTATION_TRANSVERSE -> {
          matrix.postScale(-1F, 1F)
          matrix.postRotate(90F)
        }

        // Error out if the EXIF orientation is invalid
        else -> throw IllegalArgumentException("Invalid orientation: $orientation")
      }

      // Return the resulting matrix
      return matrix
    }

    /**
     * sets the Exif orientation of an image. this method is used to fix the exit of pictures taken
     * by the camera
     *
     * @param filePath
     * - The image file to change
     * @param value
     * - the orientation of the file
     */
    fun setExifOrientation(filePath: String, value: String) {
      val exif = ExifInterface(filePath)
      exif.setAttribute(ExifInterface.TAG_ORIENTATION, value)
      exif.saveAttributes()
    }

    /** Transforms rotation and mirroring information into one of the [ExifInterface] constants */
    fun computeExifOrientation(rotationDegrees: Int, mirrored: Boolean) =
      when {
        rotationDegrees == 0 && !mirrored -> ExifInterface.ORIENTATION_NORMAL
        rotationDegrees == 0 && mirrored -> ExifInterface.ORIENTATION_FLIP_HORIZONTAL
        rotationDegrees == 180 && !mirrored -> ExifInterface.ORIENTATION_ROTATE_180
        rotationDegrees == 180 && mirrored -> ExifInterface.ORIENTATION_FLIP_VERTICAL
        rotationDegrees == 270 && mirrored -> ExifInterface.ORIENTATION_TRANSVERSE
        rotationDegrees == 90 && !mirrored -> ExifInterface.ORIENTATION_ROTATE_90
        rotationDegrees == 90 && mirrored -> ExifInterface.ORIENTATION_TRANSPOSE
        rotationDegrees == 270 && mirrored -> ExifInterface.ORIENTATION_ROTATE_270
        rotationDegrees == 270 && !mirrored -> ExifInterface.ORIENTATION_TRANSVERSE
        else -> ExifInterface.ORIENTATION_UNDEFINED
      }

    /**
     * Decode a bitmap from a file and apply the transformations described in its EXIF data
     *
     * @param file
     * - The image file to be read using [BitmapFactory.decodeFile]
     */
    fun decodeBitmap(file: File): Bitmap {
      // First, decode EXIF data and retrieve transformation matrix
      val exif = ExifInterface(file.absolutePath)
      val transformation =
        decodeExifOrientation(
          exif.getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_ROTATE_90
          )
        )

      // Read bitmap using factory methods, and transform it using EXIF data
      val options = BitmapFactory.Options()
      val bitmap = BitmapFactory.decodeFile(file.absolutePath, options)
      return Bitmap.createBitmap(
        BitmapFactory.decodeFile(file.absolutePath),
        0,
        0,
        bitmap.width,
        bitmap.height,
        transformation,
        true
      )
    }

    /**
     * Convert a bitmap to a TensorImage for the recognition model with target size and
     * normalization
     *
     * @param bitmapIn
     * - the bitmap to convert
     * @param width
     * - target width of the converted TensorImage
     * @param height
     * - target height of the converted TensorImage
     * @param means
     * - means of the images
     * @param stds
     * - stds of the images
     */
    fun bitmapToTensorImageForRecognition(
      bitmapIn: Bitmap,
      width: Int,
      height: Int,
      mean: Float,
      std: Float,
    ): TensorImage {
      val imageProcessor =
        ImageProcessor.Builder()
          .add(ResizeOp(height, width, ResizeOp.ResizeMethod.BILINEAR))
          .add(TransformToGrayscaleOp())
          .add(NormalizeOp(mean, std))
          .build()
      var tensorImage = TensorImage(DataType.FLOAT32)

      tensorImage.load(bitmapIn)
      tensorImage = imageProcessor.process(tensorImage)

      return tensorImage
    }

    /**
     * Convert a bitmap to a TensorImage for the detection model with target size
     *
     * @param bitmapIn
     * - the bitmap to convert
     * @param width
     * - target width of the converted TensorImage
     * @param height
     * - target height of the converted TensorImage
     */
    fun bitmapToTensorImageForDetection(
      bitmapIn: Bitmap,
      width: Int,
      height: Int,
    ): TensorImage {
      val imageProcessor =
        ImageProcessor.Builder()
          .add(ResizeOp(height, width, ResizeOp.ResizeMethod.BILINEAR))
          .build()
      var tensorImage = TensorImage(DataType.FLOAT32)

      tensorImage.load(bitmapIn)
      tensorImage = imageProcessor.process(tensorImage)

      return tensorImage
    }


    /**
     * Convert a bitmap to a TensorImage for the display detection model with target size and normalization
     *
     * @param bitmapIn
     * - the bitmap to convert
     * @param width
     * - target width of the converted TensorImage
     * @param height
     * - target height of the converted TensorImage
     * @param means
     * - means of the images
     * @param stds
     * - stds of the images
     */
    fun bitmapToTensorImageForDisplayDetection(
      bitmapIn: Bitmap,
      width: Int,
      height: Int,
      mean: Float,
      std: Float,
    ): TensorImage {
      val imageProcessor =
        ImageProcessor.Builder()
          .add(ResizeOp(height, width, ResizeOp.ResizeMethod.BILINEAR))
          .add(NormalizeOp(mean, std))
          .build()
      var tensorImage = TensorImage(DataType.FLOAT32)

      tensorImage.load(bitmapIn)
      tensorImage = imageProcessor.process(tensorImage)

      return tensorImage
    }

    fun createEmptyBitmap(
      imageWidth: Int,
      imageHeigth: Int,
      color: Int = 0,
      imageConfig: Bitmap.Config = Bitmap.Config.RGB_565,
    ): Bitmap {
      val ret = Bitmap.createBitmap(imageWidth, imageHeigth, imageConfig)
      if (color != 0) {
        ret.eraseColor(color)
      }
      return ret
    }

    fun reduceBitmapSize(bitmap: Bitmap, MAX_SIZE: Int): Bitmap? {
      val ratioSquare: Double
      val bitmapHeight: Int = bitmap.height
      val bitmapWidth: Int = bitmap.width
      ratioSquare = (bitmapHeight * bitmapWidth / MAX_SIZE).toDouble()
      if (ratioSquare <= 1) return bitmap
      val ratio = sqrt(ratioSquare)
      Log.d("mylog", "Ratio: $ratio")
      val requiredHeight = Math.round(bitmapHeight / ratio).toInt()
      val requiredWidth = Math.round(bitmapWidth / ratio).toInt()
      return Bitmap.createScaledBitmap(bitmap, requiredWidth, requiredHeight, true)
    }

//    @SuppressLint("UnsafeOptInUsageError")
//    fun getBitmapFromImageProxy(image: ImageProxy): Bitmap? {
//      val frameMetadata = FrameMetadata.Builder()
//        .setWidth(image.width)
//        .setHeight(image.height)
//        .setRotation(image.imageInfo.rotationDegrees)
//        .build()
//
//      val nv21Buffer: ByteBuffer = yuv420ThreePlanesToNV21(
//        image.image!!.planes, image.width, image.height
//      )
//      return getBitmap(nv21Buffer, frameMetadata)
//    }
//
//    fun getBitmap(data: ByteBuffer, metadata: FrameMetadata): Bitmap? {
//      data.rewind()
//      val imageInBuffer = ByteArray(data.limit())
//      data[imageInBuffer, 0, imageInBuffer.size]
//      try {
//        val image = YuvImage(
//          imageInBuffer, ImageFormat.NV21, metadata.width, metadata.height, null
//        )
//        val stream = ByteArrayOutputStream()
//        image.compressToJpeg(Rect(0, 0, metadata.width, metadata.height), 80, stream)
//        val bmp = BitmapFactory.decodeByteArray(stream.toByteArray(), 0, stream.size())
//        stream.close()
//        return rotateBitmap(
//          bmp,
//          metadata.rotation,
//          false,
//          false
//        )
//      } catch (e: java.lang.Exception) {
//        Log.e("VisionProcessorBase", "Error: " + e.message)
//      }
//      return null
//    }

    private fun rotateBitmap(
      bitmap: Bitmap, rotationDegrees: Int, flipX: Boolean, flipY: Boolean
    ): Bitmap {
      val matrix = Matrix()

      // Rotate the image back to straight.
      matrix.postRotate(rotationDegrees.toFloat())

      // Mirror the image along the X or Y axis.
      matrix.postScale(if (flipX) -1.0f else 1.0f, if (flipY) -1.0f else 1.0f)
      val rotatedBitmap =
        Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)

      // Recycle the old bitmap if it has changed.
      if (rotatedBitmap != bitmap) {
        bitmap.recycle()
      }
      return rotatedBitmap
    }

    fun saveBitmapToFile(file: File): File? {
      return try {

        // BitmapFactory options to downsize the image
        val o = BitmapFactory.Options()
        o.inJustDecodeBounds = true
        o.inSampleSize = 6
        // factor of downsizing the image
        var inputStream = FileInputStream(file)
        //Bitmap selectedBitmap = null;
        BitmapFactory.decodeStream(inputStream, null, o)
        inputStream.close()

        // The new size we want to scale to
        val REQUIRED_SIZE = 50

        // Find the correct scale value. It should be the power of 2.
        var scale = 1
        while (o.outWidth / scale / 2 >= REQUIRED_SIZE &&
          o.outHeight / scale / 2 >= REQUIRED_SIZE
        ) {
          scale *= 2
        }
        val o2 = BitmapFactory.Options()
        o2.inSampleSize = scale
        inputStream = FileInputStream(file)
        val selectedBitmap = BitmapFactory.decodeStream(inputStream, null, o2)
        inputStream.close()

        // here i override the original image file
        file.createNewFile()
        val outputStream = FileOutputStream(file)
        selectedBitmap!!.compress(Bitmap.CompressFormat.JPEG, 80, outputStream)
        file
      } catch (e: Exception) {
        Log.d("imageUtils", e.message.toString())
        null
      }
    }

    @Synchronized
    fun isBlurredImage(image: Bitmap?): Boolean {
      return try {
        if (image != null) {
          if (!OpenCVLoader.initDebug()) throw Exception("Unable to load OpenCV")
          else Log.d(OCRModelExecutor.TAG, "OpenCV loaded")
          val opt = BitmapFactory.Options()
          opt.inDither = true
          opt.inPreferredConfig = Bitmap.Config.ARGB_8888
          val l = CvType.CV_8UC1
          val matImage = Mat()
          Utils.bitmapToMat(image, matImage)
          val matImageGrey = Mat()
          Imgproc.cvtColor(matImage, matImageGrey, Imgproc.COLOR_BGR2GRAY)
          val dst2 = Mat()
          Utils.bitmapToMat(image, dst2)
          val laplacianImage = Mat()
          dst2.convertTo(laplacianImage, l)
          Imgproc.Laplacian(matImageGrey, laplacianImage, CvType.CV_8U)
          val laplacianImage8bit = Mat()
          laplacianImage.convertTo(laplacianImage8bit, l)
          System.gc()
          val bmp = Bitmap.createBitmap(laplacianImage8bit.cols(),
            laplacianImage8bit.rows(),
            Bitmap.Config.ARGB_8888)
          Utils.matToBitmap(laplacianImage8bit, bmp)
          val pixels = IntArray(bmp!!.height * bmp.width)
          bmp.getPixels(pixels, 0, bmp.width, 0, 0, bmp.width, bmp.height)
          if (bmp != null) if (!bmp.isRecycled) {
            bmp.recycle()
          }
          var maxLap = -16777216
          for (i in pixels.indices) {
            if (pixels[i] > maxLap) {
              maxLap = pixels[i]
            }
          }
          val threshold = -6118750
          maxLap < threshold || maxLap == threshold

        } else {
          false
        }
      } catch (e: NullPointerException) {
        false
      } catch (e: OutOfMemoryError) {
        false
      }
    }
    fun getRotationCompensation(activity: Activity): Int {
      val ORIENTATIONS = SparseIntArray()
      ORIENTATIONS.append(Surface.ROTATION_0, 0)
      ORIENTATIONS.append(Surface.ROTATION_90, 90)
      ORIENTATIONS.append(Surface.ROTATION_180, 180)
      ORIENTATIONS.append(Surface.ROTATION_270, 270)
      // Get the device's current rotation relative to its "native" orientation.
      // Then, from the ORIENTATIONS table, look up the angle the image must be
      // rotated to compensate for the device's rotation.
      val deviceRotation = activity.windowManager.defaultDisplay.rotation
      var rotationCompensation = ORIENTATIONS.get(deviceRotation)

      // Get the device's sensor orientation.
      val cameraManager = activity.getSystemService(CAMERA_SERVICE) as CameraManager
      val cameraId = getFrontFacingCameraId(cameraManager)
      val sensorOrientation = cameraId?.let {
        cameraManager
          .getCameraCharacteristics(it)
          .get(CameraCharacteristics.SENSOR_ORIENTATION)
      }!!

//      if (isFrontFacing) {
//        rotationCompensation = (sensorOrientation + rotationCompensation) % 360
//      } else { // back-facing
//        rotationCompensation = (sensorOrientation - rotationCompensation + 360) % 360
//      }
      return (sensorOrientation - rotationCompensation + 360) % 360
    }

    fun getFrontFacingCameraId(cManager: CameraManager): String? {
      for (cameraId in cManager.cameraIdList) {
        val characteristics = cManager.getCameraCharacteristics(cameraId!!)
        val cOrientation = characteristics.get(CameraCharacteristics.LENS_FACING)!!
        if (cOrientation == CameraCharacteristics.LENS_FACING_BACK) return cameraId
      }
      return null
    }

    fun checkReading(prsntOcrRdng: String, prsntRdng: String): String {
//      Log.d("FATAL", "digitChecker: $prsnt_rdng, $prsnt_ocr_rdng")
      if (prsntOcrRdng == "Not Found") return "diff"
      var status = ""
      var char = 0
      var flag = false
      try {
        if (prsntOcrRdng != "" && prsntRdng != "") {
          var prsnt_ocr_rdng = (prsntOcrRdng.toInt()).toString()
          var prsnt_rdng = (prsntRdng.toInt()).toString()
          val temp = maxOf(prsnt_ocr_rdng.toInt(), prsnt_rdng.toInt())
          val temp1 = minOf(prsnt_ocr_rdng.toInt(), prsnt_rdng.toInt())
          if (prsnt_ocr_rdng == prsnt_rdng) {
            status = "Exact"
          } else if ((prsnt_ocr_rdng.length - prsnt_rdng.length) in listOf(-1, 1)) {

            for (x in 0 until temp.toString().length) {
              val temp_t = temp.toString()
              val l = temp_t.toMutableList()
              l.removeAt(x)

              if (l == temp1.toString().toList()) {
                flag = true
              }
            }

            status = if (flag) {
              "1_val_miss"
            } else {
              "diff"
            }
          } else if (prsnt_ocr_rdng.length == prsnt_rdng.length) {
            for (x in prsnt_ocr_rdng.indices) {
              val u = prsnt_ocr_rdng
              val v = prsnt_rdng

              if (u[x] != v[x]) {
                char++
              }
            }

            status = if (char == 1) {
              "1_val_diff"
            } else {
              "diff"
            }
          } else {
            status = if (temp1.toString() in temp.toString() && temp1.toString().length > 1) {
              "subs"
            } else "diff"
          }
        }
        return status
      } catch (e: Exception){
          e.printStackTrace()
        return status
      }
    }

    fun hasFunctionExecutedToday(context: Context): Boolean {
      val sharedPreferences: SharedPreferences = context.getSharedPreferences("AppPreferences", Context.MODE_PRIVATE)
      val lastExecutionDate: Long = sharedPreferences.getLong("LastExecutionDate", 0)

      val calendar = Calendar.getInstance()
      val currentDate = calendar.timeInMillis

      // Compare the current date with the stored last execution date
      return (currentDate - lastExecutionDate) < (24 * 60 * 60 * 1000) // 24 hours in milliseconds
    }

    fun updateLastExecutionDate(context: Context) {
      val sharedPreferences: SharedPreferences = context.getSharedPreferences("AppPreferences", Context.MODE_PRIVATE)
      val editor: SharedPreferences.Editor = sharedPreferences.edit()

      val calendar = Calendar.getInstance()
      val currentDate = calendar.timeInMillis

      editor.putLong("LastExecutionDate", currentDate)
      editor.apply()
    }

    fun resizeBitmap(source: Bitmap, newWidth: Int, newHeight: Int): Bitmap {
      val inputMat = Mat(source.height, source.width, CvType.CV_8UC4)
      val outputMat = Mat(newHeight, newWidth, CvType.CV_8UC4)

      // Convert the source bitmap to an OpenCV Mat object
      Utils.bitmapToMat(source, inputMat)

      // Resize the inputMat to the desired dimensions
      Imgproc.resize(inputMat, outputMat, Size(newWidth.toDouble(), newHeight.toDouble()))

      // Convert the output Mat back to a bitmap
      val outputBitmap = Bitmap.createBitmap(newWidth, newHeight, Bitmap.Config.ARGB_8888)
      Utils.matToBitmap(outputMat, outputBitmap)

      return outputBitmap
    }

    fun checkCameraObstruction(image: Bitmap, varianceThreshold: Double): Boolean {
      // Load the image
      if (!OpenCVLoader.initDebug()) throw Exception("Unable to load OpenCV")
//      val image = Imgcodecs.imread(imagePath, Imgcodecs.IMREAD_GRAYSCALE)
      val matImage = Mat()
      Utils.bitmapToMat(image, matImage)
      val matImageGrey = Mat()
      Imgproc.cvtColor(matImage, matImageGrey, Imgproc.COLOR_BGR2GRAY)

      // Calculate the mean and standard deviation of pixel intensities
      val mean = MatOfDouble()
      val stdDev = MatOfDouble()
      Core.meanStdDev(matImageGrey, mean, stdDev)

      val variance = stdDev.get(0, 0)[0]

      Log.d("FATAL", "checkCameraObstruction: ${stdDev.get(0, 0).asList()}")
      Log.d("FATAL", "checkCameraObstruction: $variance")
      // Compare with the threshold
      return variance <= varianceThreshold
    }

    fun correctSkew(imagePath: Uri): Bitmap {
      val photoFile = imagePath.toFile()
      Log.d("FATAL", "correctSkew: ${photoFile.absoluteFile}")
      var bitmap = BitmapFactory.decodeFile(photoFile.absolutePath)
      if (!OpenCVLoader.initDebug()) throw Exception("Unable to load OpenCV")
      val inputMat = Mat(bitmap.height, bitmap.width, CvType.CV_8UC4)
      val grayMat = Mat()
      Imgproc.cvtColor(inputMat, grayMat, Imgproc.COLOR_BGR2GRAY)

      // Apply thresholding to obtain a binary image
      val binaryMat = Mat()
      Imgproc.threshold(grayMat, binaryMat, 0.0, 255.0, Imgproc.THRESH_BINARY_INV or Imgproc.THRESH_OTSU)

      // Find contours in the binary image
      val contours = ArrayList<MatOfPoint>()
      Imgproc.findContours(binaryMat, contours, Mat(), Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE)

      // Find the contour with the maximum area (presumably the text region)
      val maxContour = contours.maxByOrNull { Imgproc.contourArea(it) }

      // Find the minimum area rectangle enclosing the text region
      val rotatedRect = Imgproc.minAreaRect(MatOfPoint2f(*maxContour!!.toArray()))

      // Determine the angle of rotation
      var angle = rotatedRect.angle.toDouble()
      if (rotatedRect.size.width < rotatedRect.size.height) {
        angle += 90.0
      }

      // Rotate the image to correct the skew
      val rotatedMat = Mat(inputMat.size(), CvType.CV_8UC3)
      val rotationMatrix = Imgproc.getRotationMatrix2D(rotatedRect.center, angle, 1.0)
      Imgproc.warpAffine(inputMat, rotatedMat, rotationMatrix, inputMat.size(), Imgproc.INTER_LINEAR, Core.BORDER_CONSTANT)

      bitmap = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
      Utils.matToBitmap(rotatedMat, bitmap)

      return bitmap
    }

    fun Image.toBitmap(rotationDegrees: Int): Bitmap {
      val buffer = planes[0].buffer
      val bytes = ByteArray(buffer.remaining())
      buffer.get(bytes)
      val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, null)
      val matrix = Matrix()
      matrix.postRotate(rotationDegrees.toFloat())
      return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun unpackPlane(
      plane: Plane, width: Int, height: Int, out: ByteArray, offset: Int, pixelStride: Int
    ) {
      val buffer = plane.buffer
      buffer.rewind()

      // Compute the size of the current plane.
      // We assume that it has the aspect ratio as the original image.
      val numRow = (buffer.limit() + plane.rowStride - 1) / plane.rowStride
      if (numRow == 0) {
        return
      }
      val scaleFactor = height / numRow
      val numCol = width / scaleFactor

      // Extract the data in the output buffer.
      var outputPos = offset
      var rowStart = 0
      for (row in 0 until numRow) {
        var inputPos = rowStart
        for (col in 0 until numCol) {
          out[outputPos] = buffer[inputPos]
          outputPos += pixelStride
          inputPos += plane.pixelStride
        }
        rowStart += plane.rowStride
      }
    }

    private fun areUVPlanesNV21(planes: Array<Plane>, width: Int, height: Int): Boolean {
      val imageSize = width * height
      val uBuffer = planes[1].buffer
      val vBuffer = planes[2].buffer

      // Backup buffer properties.
      val vBufferPosition = vBuffer.position()
      val uBufferLimit = uBuffer.limit()

      // Advance the V buffer by 1 byte, since the U buffer will not contain the first V value.
      vBuffer.position(vBufferPosition + 1)
      // Chop off the last byte of the U buffer, since the V buffer will not contain the last U value.
      uBuffer.limit(uBufferLimit - 1)

      // Check that the buffers are equal and have the expected number of elements.
      val areNV21 = (vBuffer.remaining() == (2 * imageSize / 4 - 2)) && (vBuffer.compareTo(uBuffer) == 0)

      // Restore buffers to their initial state.
      vBuffer.position(vBufferPosition)
      uBuffer.limit(uBufferLimit)
      return areNV21
    }
    private fun yuv420ThreePlanesToNV21(
      yuv420888planes: Array<Plane>, width: Int, height: Int
    ): ByteBuffer {
      val imageSize = width * height
      val out = ByteArray(imageSize + 2 * (imageSize / 4))
      if (areUVPlanesNV21(
          yuv420888planes,
          width,
          height
        )
      ) {
        // Copy the Y values.
        yuv420888planes[0].buffer[out, 0, imageSize]
        val uBuffer = yuv420888planes[1].buffer
        val vBuffer = yuv420888planes[2].buffer
        // Get the first V value from the V buffer, since the U buffer does not contain it.
        vBuffer[out, imageSize, 1]
        // Copy the first U value and the remaining VU values from the U buffer.
        uBuffer[out, imageSize + 1, 2 * imageSize / 4 - 1]
      } else {
        // Fallback to copying the UV values one by one, which is slower but also works.
        // Unpack Y.
        unpackPlane(
          yuv420888planes[0],
          width,
          height,
          out,
          0,
          1
        )
        // Unpack U.
        unpackPlane(
          yuv420888planes[1],
          width,
          height,
          out,
          imageSize + 1,
          2
        )
        // Unpack V.
        unpackPlane(
          yuv420888planes[2],
          width,
          height,
          out,
          imageSize,
          2
        )
      }
      return ByteBuffer.wrap(out)
    }
  }
}
