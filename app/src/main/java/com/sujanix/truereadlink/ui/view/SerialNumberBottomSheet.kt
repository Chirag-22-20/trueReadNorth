package com.sujanix.truereadlink.ui.view

//import android.content.Context
//import android.graphics.Bitmap
//import android.graphics.RectF
//import android.util.Log
//import android.view.LayoutInflater
//import android.view.MotionEvent
//import android.widget.Toast
//import com.google.android.material.bottomsheet.BottomSheetBehavior
//import com.google.android.material.bottomsheet.BottomSheetDialog
//import com.sujanix.truereadlink.OCRModelExecutor
//import com.sujanix.truereadlink.databinding.LayoutSerialNumberDetectionBinding
//
//class SerialNumberBottomSheet(
//    private val context: Context,
//    private val bitmap: Bitmap,
//    private val ocrModel: OCRModelExecutor?
//): BottomSheetDialog(context) {
//
//    private val TAG: String = "SerialNumberBottomSheet"
//    private var _binding: LayoutSerialNumberDetectionBinding? = null
//    private val binding: LayoutSerialNumberDetectionBinding get() = _binding!!
////    private var boundingBox: OCRModelExecutor.BoundingBox = OCRModelExecutor.BoundingBox()
//
//    init {
//        _binding = LayoutSerialNumberDetectionBinding.inflate(LayoutInflater.from(context))
//        behavior.apply {
//            isDraggable = false
//            state = BottomSheetBehavior.STATE_EXPANDED
//        }
//        binding.apply {
//            imageView.setImageBitmap(bitmap)
//            imageView.setOnTouchListener { v, event ->
//                val handled = imageView.onTouchEvent(event)
//                v.performClick()
//                handled
//            }
//
//            imageView.onTextRecognizedListener = { recognizedText, bmp ->
//
////                imageView.setImageBitmap(bmp)
//                val serialNumberPattern = Regex("\\b[A-Z0-9]{7,}\\b")
////                val serialNumberPattern = Regex("\\b(?=[A-Z0-9]{7,})(?=.*\\d)(?=.*[A-Z])[A-Z0-9]{7,}\\b")
//
//                if (recognizedText != null) {
//                    // Process the recognized text
//                    for (block in recognizedText.textBlocks) {
//                        // ... (Extract text and bounding boxes as needed)
//                        Log.d(TAG, "recognizedText: ${block.text}")
//                        val matchResult = serialNumberPattern.find(block.text)
//                        if (matchResult != null) {
//                            temp.text = "Serial no. : ${matchResult.value}"
//                        }
//                    }
//                } else {
//                    // Handle text recognition failure
//                    Log.d(TAG, "recognizedText: null")
//                }
//            }
//
//            btnScan.setOnClickListener {
//                processImage()
//            }
//            btnClose.setOnClickListener {
//                dismiss()
//            }
//        }
//
//        setContentView(binding.root)
//    }
//
//    private fun processImage() {
//
//        binding.apply {
//            try {
//                val boundingBox = imageView.getBoundingBox()
//                Log.d("BoundingBox", "Box coordinates: $boundingBox ${boundingBox.width().toDouble()}, ${boundingBox.height().toDouble()}")
//                imageView.startTextRecognition(boundingBox)
//            } catch (e: Exception) {
//                Toast.makeText(
//                    context,
//                    "Click on serial number to draw a bounding box",
//                    Toast.LENGTH_SHORT
//                ).show()
//            }
//        }
//    }
//
//    override fun dismiss() {
//        super.dismiss()
//        _binding = null
//    }
//}