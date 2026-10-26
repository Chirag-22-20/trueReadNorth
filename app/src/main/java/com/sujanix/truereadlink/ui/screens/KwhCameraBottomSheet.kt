
@file:OptIn(
    androidx.camera.core.ExperimentalUseCaseGroup::class,
    androidx.camera.lifecycle.ExperimentalUseCaseGroupLifecycle::class
)
package com.sujanix.truereadlink.ui.screens

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.unit.dp
import com.sujanix.truereadlink.utils.AppLog as Log
import android.util.Size
import android.view.Surface

import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.sujanix.truereadlink.R
import androidx.compose.ui.viewinterop.AndroidView
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.SurfaceOrientedMeteringPointFactory
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.sujanix.truereadlink.ui.activity.MainActivity
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.Executors
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface

@Composable
fun KwhCameraBottomSheet(
    onImageCaptured: (File) -> Unit,
    onDismiss: () -> Unit,
    title: String = "kWh",
    subtitle: String = "",
    instruction: String = "Fit the kWh value inside the frame",
    showReadingProgress: Boolean = false,
    showAutoCaptureMessage: Boolean = true
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    val cameraProviderFuture = remember {
        ProcessCameraProvider.getInstance(context)
    }


    var imageCapture by remember {
        mutableStateOf<ImageCapture?>(null)
    }


    var camera by remember {
        mutableStateOf<Camera?>(null)
    }

    var zoom by remember {
        mutableFloatStateOf(20f)
    }

    var flashEnabled by remember {
        mutableStateOf(false)
    }

    var isCapturing by remember {
        mutableStateOf(false)
    }

    LaunchedEffect(Unit) {

        cameraProviderFuture.addListener({

            val cameraProvider = cameraProviderFuture.get()

            val preview = Preview.Builder()
                .build()
                .also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }

            val capture = ImageCapture.Builder()
                .setTargetResolution(Size(320, 320))
                .setTargetRotation(Surface.ROTATION_0)
                .build()

            imageCapture = capture

            val imageAnalysis = ImageAnalysis.Builder()
                .setTargetResolution(Size(320, 320))
                .setBackpressureStrategy(
                    ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
                )
                .build()

            imageAnalysis.setAnalyzer(
                Executors.newSingleThreadExecutor()
            ) { imageProxy ->

                val point =
                    SurfaceOrientedMeteringPointFactory(
                        0.5f,
                        0.5f
                    ).createPoint(
                        imageProxy.height.toFloat(),
                        imageProxy.width.toFloat()
                    )

                imageProxy.close()
            }

            val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA

            try {
                cameraProvider.unbindAll()

                camera = cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    cameraSelector,
                    preview,
                    capture,
                    imageAnalysis
                )

                camera?.cameraControl?.setLinearZoom(0.2f)

            } catch (exc: Exception) {
                Log.e(
                    "CAMERAX",
                    "Use case binding failed",
                    exc
                )
            }

        }, ContextCompat.getMainExecutor(context))
    }

    DisposableEffect(Unit) {
        onDispose {
            try {
                cameraProviderFuture.get().unbindAll()
            } catch (e: Exception) {
                Log.e("CAMERAX", "Camera cleanup failed", e)
            }
        }
    }

    fun capturePhoto() {

        val capture = imageCapture ?: return

        val activity = context as? MainActivity ?: return

        val outputDirectory = activity.getOutputDirectory()

        val photoFile = File(
            outputDirectory,
            "${activity.mrId}-${
                SimpleDateFormat(
                    MainActivity.FILENAME_FORMAT,
                    Locale.US
                ).format(System.currentTimeMillis())}.png"
        )

        Log.d("KWH_IMAGE", "========== CAPTURE ==========")
        Log.d("KWH_IMAGE", "Path: ${photoFile.absolutePath}")
        Log.d("KWH_IMAGE", "Exists: ${photoFile.exists()}")
        Log.d("KWH_IMAGE", "Size: ${photoFile.length()}")

        val outputOptions =
            ImageCapture.OutputFileOptions.Builder(photoFile).build()

        capture.takePicture(
            outputOptions,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {

                override fun onError(
                    exception: ImageCaptureException
                ) {
                    Log.e(
                        "KWH_CAMERA",
                        "Photo capture failed",
                        exception
                    )
                }

                override fun onImageSaved(
                    outputFileResults: ImageCapture.OutputFileResults
                ) {
                    Log.d(
                        "KWH_CAMERA",
                        "Photo saved: ${photoFile.absolutePath}"
                    )

                    onImageCaptured(photoFile)
                }
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {

        // CAMERA PREVIEW
        AndroidView(
            factory = {
                previewView
            },
            modifier = Modifier.fillMaxSize()
        )

        // ---------------------------------------------------------
        // DARK BOTTOM AREA
        // ---------------------------------------------------------
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
                .align(Alignment.BottomCenter)
                .background(Color(0xFF101417))
        )

        // ---------------------------------------------------------
        // TOP LEFT - CLOSE
        // ---------------------------------------------------------
        IconButton(
            onClick = onDismiss,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(
                    start = 12.dp,
                    top = 12.dp
                )
                .size(40.dp)
        ) {
            Text(
                text = "×",
                color = Color.White,
                fontSize = 30.sp,
                fontWeight = FontWeight.Light
            )
        }

        // ---------------------------------------------------------
        // TOP CENTER - TITLE + READING COUNT
        // ---------------------------------------------------------
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

            Text(
                text = title,
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )

            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 11.sp
                )
            }
        }

        // ---------------------------------------------------------
        // TOP RIGHT - FLASH
        // ---------------------------------------------------------
        IconButton(
            onClick = {
                flashEnabled = !flashEnabled
                camera?.cameraControl?.enableTorch(flashEnabled)
            },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(
                    end = 12.dp,
                    top = 12.dp
                )
                .size(40.dp)
        ) {
            Text(
                text = if (flashEnabled) "⚡" else "ϟ",
                color = Color.White,
                fontSize = 23.sp
            )
        }

        // ---------------------------------------------------------
        // PROGRESS INDICATOR
        // ---------------------------------------------------------
        if (showReadingProgress) Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(
                    top = 60.dp,
                    start = 28.dp,
                    end = 28.dp
                )
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(3.dp)
                    .background(
                        Color(0xFFFFA078),
                        RoundedCornerShape(4.dp)
                    )
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(3.dp)
                    .background(
                        Color(0xFF697176),
                        RoundedCornerShape(4.dp)
                    )
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(3.dp)
                    .background(
                        Color(0xFF697176),
                        RoundedCornerShape(4.dp)
                    )
            )
        }

        // ---------------------------------------------------------
        // ALIGNMENT FRAME
        // ---------------------------------------------------------
        Image(
            painter = painterResource(
                id = R.drawable.align_meter
            ),
            contentDescription = "Align meter",
            modifier = Modifier
                .fillMaxSize(),
            contentScale = ContentScale.FillBounds
        )

        // ---------------------------------------------------------
        // INSTRUCTION
        // ---------------------------------------------------------
        Surface(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(top = 225.dp),
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF292D30)
        ) {

            Row(
                modifier = Modifier.padding(
                    horizontal = 12.dp,
                    vertical = 7.dp
                ),
                verticalAlignment = Alignment.CenterVertically
            ) {

                Text(
                    text = "◉",
                    color = Color(0xFFFF8F65),
                    fontSize = 13.sp
                )

                Spacer(
                    modifier = Modifier.width(6.dp)
                )

                Text(
                    text = instruction,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        // ---------------------------------------------------------
        // AUTO CAPTURE MESSAGE
        // ---------------------------------------------------------
        if (showAutoCaptureMessage) Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 175.dp),
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFFE9F8F2)
        ) {

            Row(
                modifier = Modifier.padding(
                    horizontal = 12.dp,
                    vertical = 7.dp
                ),
                verticalAlignment = Alignment.CenterVertically
            ) {

                Text(
                    text = "◉",
                    color = Color(0xFF269B72),
                    fontSize = 13.sp
                )

                Spacer(
                    modifier = Modifier.width(6.dp)
                )

                Text(
                    text = "Auto-capture when steady",
                    color = Color(0xFF27765D),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        // ---------------------------------------------------------
        // TYPE BUTTON
        // ---------------------------------------------------------


        // ---------------------------------------------------------
        // CAPTURE BUTTON
        // ---------------------------------------------------------
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 18.dp)
                .size(72.dp),
            contentAlignment = Alignment.Center
        ) {

            // Outer ring
            Box(
                modifier = Modifier
                    .size(68.dp)
                    .background(
                        Color.White,
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {

                IconButton(
                    onClick = {
                        if (!isCapturing) {
                            isCapturing = true
                            capturePhoto()
                        }
                    },
                    enabled = !isCapturing,
                    modifier = Modifier.size(58.dp)
                ) {

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Color(0xFFEBA47C),
                                CircleShape
                            )
                    )
                }
            }

            if (isCapturing) {

                CircularProgressIndicator(
                    color = Color.White,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(72.dp)
                )
            }
        }

        // ---------------------------------------------------------
        // SKIP BUTTON
        // ---------------------------------------------------------

    }

}
