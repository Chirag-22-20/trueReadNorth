package com.sujanix.truereadlink.ui.fragment

import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.MeteringPoint
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.sujanix.truereadlink.R
import com.sujanix.truereadlink.databinding.FragmentCameraCheckBinding
import com.sujanix.truereadlink.ui.activity.MainActivity
import java.io.File
import java.util.concurrent.Executors

class CameraCheckFragment : Fragment(R.layout.fragment_camera_check) {

    private lateinit var outputDirectory: File
    private var viewFinder: PreviewView? = null
    private var imageCapture: ImageCapture? = null
    private var flashMode = ImageCapture.FLASH_MODE_OFF
    private lateinit var point: MeteringPoint


    lateinit var binding: FragmentCameraCheckBinding
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding = FragmentCameraCheckBinding.bind(view)

//        if ((activity as MainActivity).allPermissionsGranted()) {
//            startCamera()
//        }
//
//        else {
//            ActivityCompat.requestPermissions(
//                requireActivity(),
//                MainActivity.REQUIRED_PERMISSIONS,
//                MainActivity.REQUEST_CODE_PERMISSIONS
//            )
//        }

        viewFinder = binding.viewPreview
        startCamera()

    }

    private fun startCamera() {

        val cameraProviderFuture = ProcessCameraProvider.getInstance(requireActivity())

        outputDirectory = (activity as MainActivity).getOutputDirectory()
        cameraProviderFuture.addListener({

            val cameraProvider: ProcessCameraProvider = cameraProviderFuture.get()

            val cameraExecutor = Executors.newSingleThreadExecutor()
            val preview = Preview.Builder()
                .build()
                .also { it.setSurfaceProvider(viewFinder?.surfaceProvider) }
//
//            imageCapture = ImageCapture.Builder()
//                .setTargetResolution(Size(320, 320))
//                .setTargetRotation(Surface.ROTATION_0)
//                .setFlashMode(flashMode)
//                .build()
//
//            val imageAnalysis = ImageAnalysis.Builder()
//                .setTargetResolution(Size(320, 320))
//                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
//                .build()

//            imageAnalysis.setAnalyzer(cameraExecutor, BarcodeAnalyzer(viewFinder!!))
//            imageAnalysis.setAnalyzer(cameraExecutor) {
//                point = SurfaceOrientedMeteringPointFactory(0.5f, 0.5f)
//                    .createPoint(it.height.toFloat(), it.width.toFloat())
//            }

            val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA

//            val useCases = UseCaseGroup.Builder()
//                .addUseCase(preview)
//                .addUseCase(imageCapture!!)
//                .addUseCase(imageAnalysis)
//                .build()

            try {
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(this@CameraCheckFragment, cameraSelector, preview)
//                camera?.cameraControl!!.setLinearZoom(0.2.toFloat())
//                camera?.cameraControl!!.startFocusAndMetering(FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AWB).build())
            } catch (exc: Exception) {
                Log.e("CAMERAX", "Use case binding failed", exc)
            }
        }, ContextCompat.getMainExecutor(requireActivity()))
    }
}