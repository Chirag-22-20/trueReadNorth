package com.sujanix.truereadlink.utils

import android.annotation.SuppressLint
import android.graphics.Matrix
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.view.PreviewView
//import com.google.mlkit.vision.common.InputImage

class BarcodeAnalyzer(
    private val previewView: PreviewView,
//    private val graphicOverlay: GraphicOverlay
): ImageAnalysis.Analyzer {

    @SuppressLint("UnsafeOptInUsageError")
    override fun analyze(imageProxy: ImageProxy) {
        val mediaImage = imageProxy.image
        if (mediaImage != null) {
//            Log.d("FATAL", "analyze: ${imageProxy.imageInfo.rotationDegrees}")
//            val image = InputImage.fromMediaImage(mediaImage, 0)//imageProxy.imageInfo.rotationDegrees)
            // Pass image to an ML Kit Vision API
            // ...
//            val boundingBoxes = getBarCodeData(image)
            val correctionMatrix = getCorrectionMatrix(imageProxy, previewView)

//            graphicOverlay.setBoundingBoxes(boundingBoxes, correctionMatrix)

        }
        imageProxy.close()
    }

//    private fun getBarCodeData(image: InputImage): List<RectF>{
//
//        val listBB = mutableListOf<RectF>()
//        val option = BarcodeScannerOptions.Builder()
////            .setBarcodeFormats(Barcode.FORMAT_CODE_128)
//            .setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS)
//            .enableAllPotentialBarcodes()
//            .build()
//        val recognition = BarcodeScanning.getClient(option)
//        try {
////            image = InputImage.fromFilePath(context, Uri.fromFile(imageFile))
//            recognition.process(image)
//                .addOnSuccessListener { barcodes ->
//                    Log.d("FATAL", "getBarCodeData: ${barcodes.size}")
//                    var count = 0
//                    for(barcode in barcodes) {
//                        val isValidBarcode = barcode.rawValue?.split(" ")?.size!! < 2
//                        val barBounds = barcode.boundingBox
//                        if(isValidBarcode)
//                            Log.d("FATAL", "getBarCodeData: 1.${barcode.rawValue} 2.${barcode.displayValue} 3.${barcode.format} 4.${barcode.rawBytes} 5.${barBounds}")
//
////                        val alertBuilder = AlertDialog.Builder(context)
////                        alertBuilder.setTitle(context.getString(R.string.exit_app_title))
////                            .setMessage("BarCodeData: 1.${barcode.rawValue} 2.${barcode.displayValue} 3.${barcode.format} 4.${barcode.rawBytes}\")")
////                            .setCancelable(false)
////                            .setPositiveButton("Ok", null)
////                            .show()
//                        barcode.boundingBox?.toRectF()?.let { listBB.add(it) }
//
//                    }
//                }
//                .addOnFailureListener { e ->
//                    Log.d("BARCODESCANNER", "addOnFailureListener: ${e.message}")
//                }
//        } catch (e: IOException) {
//            e.printStackTrace()
//            Log.d("FATAL", "getBarCodeData: ${e.message}")
//        }
//        return listBB
//    }

    private fun getCorrectionMatrix(imageProxy: ImageProxy, previewView: PreviewView) : Matrix {
        val cropRect = imageProxy.cropRect
        val rotationDegrees = imageProxy.imageInfo.rotationDegrees
        val matrix = Matrix()

        // A float array of the source vertices (crop rect) in clockwise order.
        val source = floatArrayOf(
            cropRect.left.toFloat(),
            cropRect.top.toFloat(),
            cropRect.right.toFloat(),
            cropRect.top.toFloat(),
            cropRect.right.toFloat(),
            cropRect.bottom.toFloat(),
            cropRect.left.toFloat(),
            cropRect.bottom.toFloat()
        )

        // A float array of the destination vertices in clockwise order.
        val destination = floatArrayOf(
            0f,
            0f,
            previewView.width.toFloat(),
            0f,
            previewView.width.toFloat(),
            previewView.height.toFloat(),
            0f,
            previewView.height.toFloat()
        )

        // The destination vertexes need to be shifted based on rotation degrees. The
        // rotation degree represents the clockwise rotation needed to correct the image.

        // Each vertex is represented by 2 float numbers in the vertices array.
        val vertexSize = 2
        // The destination needs to be shifted 1 vertex for every 90° rotation.
        val shiftOffset = rotationDegrees / 90 * vertexSize;
        val tempArray = destination.clone()
        for (toIndex in source.indices) {
            val fromIndex = (toIndex + shiftOffset) % source.size
            destination[toIndex] = tempArray[fromIndex]
        }
        matrix.setPolyToPoly(source, 0, destination, 0, 4)
        return matrix
    }

}