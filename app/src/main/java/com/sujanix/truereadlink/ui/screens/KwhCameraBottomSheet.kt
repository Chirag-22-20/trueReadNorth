
package com.sujanix.truereadlink.ui.screens

import com.sujanix.truereadlink.ui.i18n.tr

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
import java.util.concurrent.TimeUnit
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
    showAutoCaptureMessage: Boolean = false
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

    /** Zoom bar position, 0 = widest .. 1 = most zoomed (CameraX linear zoom). Starts where it always did. */
    var zoom by remember {
        mutableFloatStateOf(DEFAULT_LINEAR_ZOOM)
    }

    /** Zoom shown next to the bar, e.g. 2.0x (from the camera). */
    var zoomRatio by remember {
        mutableFloatStateOf(1f)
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

            // High-quality still so the on-device models get real detail (the API copy is
            // downscaled to 320x320 separately). ~3 MP keeps memory safe; 320x320 starved the models.
            val capture = ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                .setJpegQuality(95)
                .setTargetResolution(Size(1536, 2048))
                .setTargetRotation(previewView.display?.rotation ?: Surface.ROTATION_0)
                .build()

            imageCapture = capture

            val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA

            try {
                cameraProvider.unbindAll()

                camera = cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    cameraSelector,
                    preview,
                    capture
                )

                camera?.cameraControl?.setLinearZoom(zoom)

                // Focus the centre once the preview has a size, and allow tap-to-focus, so the
                // digits are sharp before the shutter (the still itself re-focuses and waits).
                previewView.post {
                    if (previewView.width > 0 && previewView.height > 0) {
                        val point = previewView.meteringPointFactory.createPoint(
                            previewView.width / 2f, previewView.height / 2f
                        )
                        camera?.cameraControl?.startFocusAndMetering(
                            FocusMeteringAction.Builder(point).build()
                        )
                    }
                }
                previewView.setOnTouchListener { view, event ->
                    if (event.action == android.view.MotionEvent.ACTION_UP) {
                        val point = previewView.meteringPointFactory.createPoint(event.x, event.y)
                        camera?.cameraControl?.startFocusAndMetering(
                            FocusMeteringAction.Builder(point).build()
                        )
                        view.performClick()
                    }
                    true
                }

            } catch (exc: Exception) {
                Log.e(
                    "CAMERAX",
                    "Use case binding failed",
                    exc
                )
            }

        }, ContextCompat.getMainExecutor(context))
    }

    // Keeps the "2.0x" label in step with what the camera actually applied.
    DisposableEffect(camera) {
        val zoomState = camera?.cameraInfo?.zoomState
        val observer = androidx.lifecycle.Observer<androidx.camera.core.ZoomState> { state ->
            zoomRatio = state.zoomRatio
        }
        zoomState?.observe(lifecycleOwner, observer)
        onDispose { zoomState?.removeObserver(observer) }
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

    fun setZoom(value: Float) {
        val linear = value.coerceIn(0f, 1f)
        zoom = linear
        camera?.cameraControl?.setLinearZoom(linear)
    }

    fun capturePhoto() {

        val capture = imageCapture ?: run { isCapturing = false; return }

        val activity = context as? MainActivity ?: run { isCapturing = false; return }

        val outputDirectory = activity.getOutputDirectory()

        val photoFile = File(
            outputDirectory,
            "${activity.mrId}-${
                SimpleDateFormat(
                    MainActivity.FILENAME_FORMAT,
                    Locale.US
                ).format(System.currentTimeMillis())}.jpg"
        )

        Log.d("KWH_IMAGE", "========== CAPTURE ==========")
        Log.d("KWH_IMAGE", "Path: ${photoFile.absolutePath}")
        Log.d("KWH_IMAGE", "Exists: ${photoFile.exists()}")
        Log.d("KWH_IMAGE", "Size: ${photoFile.length()}")

        val outputOptions =
            ImageCapture.OutputFileOptions.Builder(photoFile).build()

        capture.targetRotation = previewView.display?.rotation ?: Surface.ROTATION_0
        val mainExecutor = ContextCompat.getMainExecutor(context)
        val takePicture = {
            capture.takePicture(
                outputOptions,
                mainExecutor,
                object : ImageCapture.OnImageSavedCallback {

                    override fun onError(
                        exception: ImageCaptureException
                    ) {
                        isCapturing = false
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

        // Focus the centre and wait for the result (or FOCUS_WAIT_MS) before the still, so the
        // digits are sharp. A fire-and-forget focus could capture mid-sweep and blur them.
        val control = camera?.cameraControl
        if (control == null || previewView.width == 0 || previewView.height == 0) {
            takePicture()
            return
        }
        val point = previewView.meteringPointFactory.createPoint(
            previewView.width / 2f, previewView.height / 2f
        )
        val focus = control.startFocusAndMetering(
            FocusMeteringAction.Builder(point).setAutoCancelDuration(2, TimeUnit.SECONDS).build()
        )
        var fired = false
        val fireOnce = {
            if (!fired) {
                fired = true
                takePicture()
            }
        }
        focus.addListener({
            try {
                Log.d("KWH_CAMERA", "Focus before capture: success=${focus.get().isFocusSuccessful}")
            } catch (e: Exception) {
                Log.d("KWH_CAMERA", "Focus before capture: ${e.javaClass.simpleName}")
            }
            fireOnce()
        }, mainExecutor)
        previewView.postDelayed({ fireOnce() }, FOCUS_WAIT_MS)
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
                text = tr(title),
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )

            if (subtitle.isNotBlank()) {
                Text(
                    text = tr(subtitle),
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
            contentDescription = tr("Align meter"),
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
                    text = tr(instruction),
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
                    text = tr("Auto-capture when steady"),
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
        // ZOOM BAR (- / bar / +), above the capture button
        // ---------------------------------------------------------
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 16.dp, end = 16.dp, bottom = 104.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ZoomStepButton(label = "-", onClick = { setZoom(zoom - ZOOM_STEP) })

            Slider(
                value = zoom,
                onValueChange = { setZoom(it) },
                valueRange = 0f..1f,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp),
                colors = SliderDefaults.colors(
                    thumbColor = Color(0xFFEBA47C),
                    activeTrackColor = Color(0xFFEBA47C),
                    inactiveTrackColor = Color(0xFF697176)
                )
            )

            ZoomStepButton(label = "+", onClick = { setZoom(zoom + ZOOM_STEP) })

            Text(
                text = String.format(Locale.US, "%.1fx", zoomRatio),
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                textAlign = androidx.compose.ui.text.style.TextAlign.End,
                modifier = Modifier.width(44.dp)
            )
        }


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

/** Where the zoom bar starts (the camera always opened at this zoom). */
private const val DEFAULT_LINEAR_ZOOM = 0.2f

/** One tap on - or + moves the zoom bar by this much. */
private const val ZOOM_STEP = 0.1f

/** Longest wait for the pre-capture focus before the still is taken regardless. */
private const val FOCUS_WAIT_MS = 1500L

@Composable
private fun ZoomStepButton(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .background(Color(0xFF292D30), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        IconButton(onClick = onClick, modifier = Modifier.fillMaxSize()) {
            Text(text = label, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
    }
}
