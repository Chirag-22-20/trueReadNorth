package com.sujanix.truereadlink.ui.fragment

import android.animation.Animator
import android.annotation.SuppressLint
import android.app.AlertDialog
import android.app.Dialog
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.drawable.ColorDrawable
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CountDownTimer
import android.text.Editable
import android.text.TextWatcher
import android.util.Log
import android.util.Size
import android.view.Gravity
import android.view.View
import android.view.Window
import android.widget.ArrayAdapter
import android.widget.ImageView
import android.widget.SeekBar
import android.widget.Toast
import androidx.annotation.RequiresApi
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.core.widget.addTextChangedListener
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.navigation.fragment.navArgs
import androidx.recyclerview.widget.LinearLayoutManager
import com.amazonaws.mobile.auth.core.internal.util.ThreadUtils
import com.amazonaws.mobile.auth.core.internal.util.ThreadUtils.runOnUiThread
import com.bumptech.glide.Glide
import com.bumptech.glide.load.DataSource
import com.bumptech.glide.load.engine.GlideException
import com.bumptech.glide.request.RequestListener
import com.bumptech.glide.request.target.Target
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.sujanix.truereadlink.ui.viewmodel.MLExecutionViewModel
import com.sujanix.truereadlink.ui.activity.MainActivity
import com.sujanix.truereadlink.OCRModelExecutor
import com.sujanix.truereadlink.R
import com.sujanix.truereadlink.data.adapter.MenusAdapter
import com.sujanix.truereadlink.data.local.entity.Meter
import com.sujanix.truereadlink.data.model.CategoryData
import com.sujanix.truereadlink.databinding.AiConnectivityDialogBinding
import com.sujanix.truereadlink.databinding.CameraBottomSheetBinding
import com.sujanix.truereadlink.databinding.DialogMenusLayoutBinding
import com.sujanix.truereadlink.databinding.FragmentPowerFactorBinding
import com.sujanix.truereadlink.utils.ImageUtils
import com.sujanix.truereadlink.utils.changeColor
import com.sujanix.truereadlink.utils.copyImage
import com.sujanix.truereadlink.utils.hideKeyboard
import com.sujanix.truereadlink.utils.showDialog
import com.sujanix.truereadlink.utils.toOneDecimalPoint
import com.sujanix.truereadlink.utils.visible
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.Response
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

private const val nrf = "Not Found"

/**
 * Fragment responsible for handling power factor measurements and interacting with the camera
 * for capturing images and performing OCR (Optical Character Recognition).
 */
@AndroidEntryPoint
class PowerFactorFragment : Fragment(R.layout.fragment_power_factor),
    MenusAdapter.OnItemClickListener {

    private lateinit var binding: FragmentPowerFactorBinding

    private val viewModel: MLExecutionViewModel by viewModels()
    private var status: String = "Ok"
    private var camera: Camera? = null
    private var flashMode = ImageCapture.FLASH_MODE_OFF
    lateinit var preview: PreviewView
    private var imageCapture: ImageCapture? = null
    private var bitmap: Bitmap? = null

    private val inferenceThread = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private val mainScope = MainScope()
    private val mutex = Mutex()
    private var ocrModel: OCRModelExecutor? = null
    private var reading = ""
    private var readingType = "PF"
    private var uri: Uri? = null
    private var photoFile: File? = null
    private lateinit var outputDirectory: File
    private var exception = ""
    private var ocrStatus = ""

    private var paramApiVal: String = ""
    private var paramValue = ""
    private var paramtimer: CountDownTimer? = null

    /**
     * Extension property to get the size of a file in bytes.
     */
    private val File.size get() = if (!exists()) 0.0 else length().toDouble()
    /**
     * Extension property to get the size of a file in kilobytes.
     */
    private val File.sizeInKb get() = size / 1024
    /**
     * Extension property to get the size of a file in megabytes.
     */
    private val File.sizeInMb get() = sizeInKb / 1024

    private val myAdapter = MenusAdapter(this)
    private lateinit var camDialog: BottomSheetDialog
    private lateinit var dialog: BottomSheetDialog
    private val list = mutableListOf<CategoryData>()
    private var attempts = 0
    private var readingTypeException = ""
    private var consumerNo = ""
    private var contractedLoad = "0"

    private val okHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    /**
     * Called when the fragment's view has been created. Initializes view bindings,
     * sets up listeners, and configures UI elements.
     *
     * @param view The view returned by `Fragment.onCreateView()`.
     * @param savedInstanceState If non-null, this fragment is being re-constructed from a previous saved state.
     */
    @RequiresApi(Build.VERSION_CODES.O)
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding = FragmentPowerFactorBinding.bind(view)

        // instantiating the model instance in the start to avoid crash : ibshar
        lifecycleScope.launch(Dispatchers.IO){
            createModelExecutor()
        }
        val extra = (activity as MainActivity).intent.extras
        contractedLoad = extra?.getDouble("CONTRACTED_LOAD").toString() ?: "0"
        Log.i("CONTRACTLOAD!!", contractedLoad)
        if(contractedLoad.toDouble() < 7.0) {
            showPfDialog()
        }
        val args: MdFragmentArgs by navArgs()
        val allowManual = args.allowManual

        val activity = activity as MainActivity
        val exceptions = activity.getExceptionList()
        val adapter = ArrayAdapter(requireContext(), R.layout.drop_down_item, exceptions)
        consumerNo = activity.intent.extras?.getString("CONSUMER_NO") ?: ""

        viewModel.tempGetMeter.observe(viewLifecycleOwner) { list ->
            val currentConsumerData = list.filter {
                it.consumerNo == consumerNo
            }
            val list1 = currentConsumerData.filter { it.isKwhOrMD == "PF" }
            if (list1.isNotEmpty()) {
                uri = list1.last().imageKwhOrMd.toUri()
                photoFile = File(list1.last().imageKwhOrMd)
                binding.ivKwh.scaleType = ImageView.ScaleType.CENTER_CROP
                binding.ivKwh.setImageURI(uri)
                binding.etReading.setText(list1.last().readingKwh)
                binding.ACTExceptions.setText(list1.last().exceptions)
                binding.etManualReading.setText(list1.last().manual)
                exception = binding.ACTExceptions.text.toString()
                binding.radioGroup.isChecked = list1.last().kwhStatus == "Passed"
            }
        }



        binding.apply {
            if (uri != null) btnRecapture.visibility = View.VISIBLE
            else radioGroup.isEnabled = false
            etManualReading.addTextChangedListener {
                tilManualReading.error = null
            }
            ACTExceptions.addTextChangedListener {
                tilAbnormalities.error = null
            }

//            ACTExceptions.apply {
//                //setAdapter(adapter)
//                setOnItemClickListener { adapterView, view, i, l ->
//                    val temp = adapter.getItem(i)
//                    exception = exceptions[exceptions.indexOf(temp)]
//                    Toast.makeText(requireContext(), exception, Toast.LENGTH_LONG).show()
//                }
//            }
            etManualReading.setOnFocusChangeListener { view, focus ->
                if (!focus) view.hideKeyboard()
                else etManualReading.text?.clear()
            }
            if (radioGroup.isChecked) {
                radioGroup.changeColor(requireContext())
                tilAbnormalities.visible(false)
                tilManualReading.visible(false)
            }
            radioGroup.setOnCheckedChangeListener { _, isChecked ->
                radioGroup.changeColor(requireContext())
                if (!isChecked) {
                    tilAbnormalities.visible(true)
                    tilManualReading.visible(true)
                    radioGroup.isEnabled = false
                } else {
                    tilAbnormalities.visible(false)
                    tilManualReading.visible(false)
                }
            }
            tilAbnormalities.setEndIconOnClickListener {
//                showOcrExceptionBtmDialog()
            }
            ACTExceptions.setOnClickListener {
//                showOcrExceptionBtmDialog()
            }

            etManualReading.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(p0: CharSequence?, p1: Int, p2: Int, p3: Int) {
                }

                override fun onTextChanged(text: CharSequence?, p1: Int, p2: Int, p3: Int) {}

                override fun afterTextChanged(p0: Editable?) {
                    exception = "Incorrect Reading"
                    ACTExceptions.setText(exception)
                    if(etManualReading.text?.isNotEmpty() == true) {
                        try {
                            if (etManualReading.text.toString().trim().toDouble() > 1.0) {
                                tilManualReading.error = getString(R.string.pf_greater_than_1_error)
                            }
                        }catch (e: Exception){
                            Log.d("FATAL", "afterTextChanged: ${e.message}")
                            tilManualReading.error = "कृपया दशमलव के पहले 0 लगाएं"
                        }
                    }
                }
            })

            btnMdNext.setOnClickListener {
                val kwhStatus = if (radioGroup.isChecked) "Passed" else "Failed"
                if (uri != null) {
                    if (kwhStatus == "Passed") {
                        if (etManualReading.text.toString().trim() == "") {
                            val meter = Meter(
                                imageKwhOrMd = uri.toString(),
                                evOk = readingTypeException,
                                readingKwh = etReading.text.toString().trim(),
                                kwhStatus = kwhStatus,
                                exceptions = exception,
                                manual = reading,
                                isKwhOrMD = "PF",
                                consumerNo = consumerNo
                            )
//                            viewModel.insertPfData(
//                                consumerNo, kwhStatus, uri.toString(), etReading.text.toString().trim(), etManualReading.text.toString().trim(), exception, readingTypeException
//                            )
                            viewModel.tempMeterInsert(meter)
                        }
//                        findNavController().navigate(R.id.action_powerFactorFragment_to_summaryFragment)
                        findNavController().navigateUp()
                    } else {
                        if (exception != "") {
                            if (etManualReading.text.toString().trim() != "") {
                                val meter = Meter(
                                    imageKwhOrMd = uri.toString(),
                                    evOk = readingTypeException,
                                    readingKwh = etReading.text.toString().trim(),
                                    kwhStatus = kwhStatus,
                                    exceptions = exception,
                                    manual = etManualReading.text.toString().trim(),
                                    isKwhOrMD = "PF",
                                    consumerNo = consumerNo
                                )
//                                viewModel.insertPfData(
//                                    consumerNo, kwhStatus, uri.toString(), etReading.text.toString().trim(), etManualReading.text.toString().trim(), exception, readingTypeException
//                                )
                                viewModel.tempMeterInsert(meter)
//                                findNavController().navigate(R.id.action_powerFactorFragment_to_summaryFragment)
                                findNavController().navigateUp()
                            } else tilManualReading.error =
                                getString(R.string.enter_manual_reading)                                           //showDialog(message = "Please enter reading manually.", context = requireContext())
                        } else tilAbnormalities.error =
                            getString(R.string.select_exception)                          //showDialog(message = "Please select exception and enter reading manually.", context = requireContext())
                    }
                } else showDialog(
                    message = getString(R.string.meter_image_to_proceed),
                    context = requireContext()
                )
            }

            outputDirectory = activity.getOutputDirectory()

            ivKwh.setOnClickListener {
                if (uri == null) showBottomSheet()
                btnRecapture.visibility = View.VISIBLE
            }
            btnRecapture.setOnClickListener {
                bitmap = null
                binding.ivKwh.setImageDrawable(resources.getDrawable(R.drawable.addimage))
                binding.etReading.setText("")
                showBottomSheet()
                try {
                    photoFile!!.delete()
                } catch (e: Exception) {
                    e.printStackTrace()
                }
                etManualReading.text?.clear()
                radioGroup.isEnabled = true
                it.isEnabled = false
            }
        }
    }

    private fun showPfDialog() {
        // get your prefs
        val prefs = requireContext()
            .getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        // clear any old answer so default is null
        prefs.edit().remove("meter_pf").apply()

        val items = arrayOf(
            "PF is Available",
            "PF is not Available"
        )
        var selectedIndex = -1

        AlertDialog.Builder(requireContext())
            .setTitle("Select Meter Type")
            .setSingleChoiceItems(items, selectedIndex) { _, which ->
                selectedIndex = which
            }
            .setPositiveButton("OK") { dlg, _ ->
                val editor = prefs.edit()
                when (selectedIndex) {
                    0 -> editor.putString("meter_pf", "PF")
                    1 -> {
                        prefs.edit().putString("meter_pf", "PFNOT").apply()

                        val meter = Meter(
                            imageKwhOrMd = "",
                            evOk = "",
                            readingKwh = "0.9",
                            kwhStatus = "Passed",
                            exceptions = "",
                            manual = "0.9",
                            isKwhOrMD = "PF",
                            consumerNo = consumerNo
                        )

                        viewModel.tempMeterInsert(meter)

                        findNavController().navigateUp()
                    }
                }

                dlg.dismiss()

//                    2 -> editor.putString("meter_kvah", "BOTHKVAHKVA")
                    // if still -1 you’ve effectively left it null

            }
//            .setNegativeButton("Cancel") { dlg, _ ->
//                // leave it null
//                dlg.dismiss()
//            }
            .setCancelable(false)
            .show()
    }

    /**
     * Starts the camera and binds the necessary use cases for preview, image capture, and analysis.
     */
    @SuppressLint("UnsafeOptInUsageError")
    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(requireContext())

        cameraProviderFuture.addListener(kotlinx.coroutines.Runnable {
            val cameraProvider: ProcessCameraProvider = cameraProviderFuture.get()
            val preview = Preview.Builder()
                .build()
                .also { it.setSurfaceProvider(preview.surfaceProvider) }
            imageCapture = ImageCapture.Builder()
                .setTargetResolution(Size(320, 320))
                .setTargetRotation(0)
                .setFlashMode(flashMode)
                .build()
            val imageAnalysis = ImageAnalysis.Builder()
                .setTargetAspectRatio(AspectRatio.RATIO_16_9)
                .build()

            val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
            val useCases = UseCaseGroup.Builder()
                .addUseCase(preview)
                .addUseCase(imageCapture!!)
                .addUseCase(imageAnalysis)
                .build()
            try {
                cameraProvider.unbindAll()
                camera = cameraProvider.bindToLifecycle(this, cameraSelector, useCases)
                camera?.cameraControl!!.setLinearZoom(0.2.toFloat())
            } catch (exc: Exception) {
                Log.e("CAMERAX", "Use case binding failed", exc)
            }
        }, ContextCompat.getMainExecutor(requireContext()))
    }

    /**
     * Takes a photo using the cameraX and saves it to a file.
     */
    private fun takePhoto() {
        //bottomSheetBinding.progressBar.visibility = View.VISIBLE
        binding.btnMdNext.isEnabled = false
        val imageCapture = imageCapture ?: return
        photoFile = File(
            outputDirectory,
            SimpleDateFormat(
                MainActivity.FILENAME_FORMAT,
                Locale.US
            ).format(System.currentTimeMillis()) + ".png"
        )

        val outputOptions = ImageCapture.OutputFileOptions.Builder(photoFile!!).build()
        imageCapture.takePicture(outputOptions, ContextCompat.getMainExecutor(requireContext()),
            object : ImageCapture.OnImageSavedCallback {
                override fun onError(exception: ImageCaptureException) {
                    Log.e(MainActivity.TAG, "Photo capture failed: ${exception.message}", exception)
//                    ivKwh.snackbar("Photo capture failed: ${exception.message}")
                    Toast.makeText(requireContext(), "${exception.message}", Toast.LENGTH_SHORT).show()
                    showBottomSheet()
                }

                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    val savedUri = Uri.fromFile(photoFile)
                    val msg = "Photo captured succeeded: $savedUri"
                    val correctedBitmap = handleImageRotation(photoFile!!)
                    val jpegFile = File(photoFile!!.parent, "${photoFile!!.nameWithoutExtension}.jpg")
                    FileOutputStream(jpegFile).use { out ->
                        correctedBitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)
                        out.flush()
                        out.fd.sync()
                    }

                    lifecycleScope.launch (Dispatchers.IO){
                        getParam(jpegFile)
                    }

                    camera?.cameraControl?.enableTorch(false)
                    camDialog.dismiss()
                    uri = savedUri
                    Log.d("fileSize", "$uri")
//                    Log.d("ModelImage", "${outputFileResults.savedUri}")

//                    bitmap = ImageUtils.correctSkew(savedUri)
                    val cacheFile = copyNsaveImageInCache()
                    showAiConnectivityDialog(cacheFile)
                    loadImageWithGlide(savedUri)
//                    ivKwh.setImageBitmap(bitmap)
//                    runOcr()
                }
            })
    }

    /**
     * Loads the image into an ImageView using Glide and performs OCR.
     *
     * @param savedUri URI of the saved image.
     */
    private fun loadImageWithGlide(savedUri: Uri?) {

        Glide.with(this@PowerFactorFragment)
            .asBitmap()
            .load(savedUri)
            .override(320, 320)
            .listener(object : RequestListener<Bitmap> {
                override fun onLoadFailed(
                    e: GlideException?,
                    model: Any?,
                    target: Target<Bitmap>?,
                    isFirstResource: Boolean,
                ): Boolean {
                    Toast.makeText(
                        requireContext(),
                        getString(R.string.image_load_error),
                        Toast.LENGTH_SHORT
                    ).show()
                    return false
                }

                override fun onResourceReady(
                    resource: Bitmap?,
                    model: Any?,
                    target: Target<Bitmap>?,
                    dataSource: DataSource?,
                    isFirstResource: Boolean,
                ): Boolean {
                    bitmap = resource!!
                    binding.apply {
                        ivKwh.setImageBitmap(bitmap)
                        runOcr()
                        progressBar.visible(true)
                        FileOutputStream(photoFile).use { fos ->
                            bitmap?.compress(Bitmap.CompressFormat.PNG, 100, fos)
                        }
                        radioGroup.isClickable = true
                    }
                    return true
                }
            }).into(binding.ivKwh)
    }

    /**
     * Copies the captured image to a cache directory for further processing.
     *
     * @return The cached file.
     */
    private fun copyNsaveImageInCache(): File {
        val cacheFile = File(requireContext().cacheDir, "photoFileName.png")
        photoFile?.copyImage(cacheFile)
        Log.d("FATAL", "getReadingType: $cacheFile")
        return cacheFile
    }

    /**
     * Shows a dialog indicating the connectivity status of AI processing.
     *
     * @param cacheFile The file used for checking AI connectivity.
     */
    private fun showAiConnectivityDialog(cacheFile: File) {
        val connDialog = Dialog(requireContext())
        val connDialogBinding = AiConnectivityDialogBinding.inflate(layoutInflater)
        connDialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        connDialog.setCancelable(false)
        val window = camDialog.window
        window!!.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        window.attributes.windowAnimations = R.style.DialogAnimation
        window.setGravity(Gravity.CENTER)
        connDialog.setContentView(connDialogBinding.root)
        connDialog.show()

        connDialogBinding.connectivityAnim.addAnimatorListener(
            object : Animator.AnimatorListener {

                override fun onAnimationStart(p0: Animator) {}

                override fun onAnimationEnd(p0: Animator) {
                    val originalImageBitmap = BitmapFactory.decodeFile(cacheFile.path)
                    exception = if(ImageUtils.isBlurredImage(originalImageBitmap)) "Image blur" else ""
                    getReadingType(cacheFile)
//                    getBarCodeData(cacheFile)
                    connDialog.dismiss()

                }

                override fun onAnimationCancel(p0: Animator) {}

                override fun onAnimationRepeat(p0: Animator) {}
            }
        )
    }

    /**
     * Runs Optical Character Recognition (OCR) on the captured image.
     */
    private fun runOcr() {

        // commented for avoiding the crash
//        mainScope.async(inferenceThread) { createModelExecutor() }

        mainScope.async(inferenceThread) {
            mutex.withLock {
                if (ocrModel != null) {
                    Log.d("ModelImage", "sdfasdfadf")
                    bitmap = bitmap?.copy(Bitmap.Config.ARGB_8888, true)

//                    bitmap = Bitmap.createScaledBitmap(bitmap, 320, 320, true)

                    viewModel.onApplyModel(requireContext(), bitmap!!, ocrModel, inferenceThread)
                    //ocrModel!!.execute(bitmap)

                } else {
                    Log.d(
                        MainActivity.TAG,
                        "Skipping running OCR since the ocrModel has not been properly initialized ..."
                    )
                }
            }
        }
    }

    /**
     * Displays a bottom sheet dialog for camera interactions and processing.
     *
     * This function initializes the camera preview and bottom sheet dialog. It sets up camera controls,
     * handles user interactions, and processes the captured image. The method includes setting up
     * camera zoom, flash mode, and taking a photo. It also processes the result image to update the UI
     * with meter status, reading, and exceptions.
     *
     * @requires Api(Build.VERSION_CODES.O) This method requires Android Oreo (API 26) or later.
     */

    private fun handleImageRotation(photoFile: File): Bitmap {
        val bitmap = BitmapFactory.decodeFile(photoFile.absolutePath)

        try {
            // Get EXIF data from the image file
            val exif = ExifInterface(photoFile.absolutePath)

            // Get the rotation angle
            val rotation = when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_UNDEFINED)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0 // No rotation
            }

            // Rotate the bitmap if necessary
            if (rotation != 0) {
                val matrix = Matrix()
                matrix.postRotate(rotation.toFloat())
                return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            }
        } catch (e: IOException) {
            e.printStackTrace()
        }
        return bitmap // Return original bitmap if no rotation is needed
    }
    @RequiresApi(Build.VERSION_CODES.O)
    private fun showBottomSheet() {
        val bottomSheetBinding = CameraBottomSheetBinding.inflate(layoutInflater)

        preview = bottomSheetBinding.viewPreview
        camDialog = BottomSheetDialog(requireContext(), R.style.BottomSheetDialogTheme)
        camDialog.behavior.maxHeight = 3000
        camDialog.behavior.peekHeight = 3000
        camDialog.behavior.isDraggable = false
        camDialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        camDialog.setCancelable(true)
        val window = camDialog.window
        window!!.setBackgroundDrawable(ColorDrawable(ContextCompat.getColor(requireContext() , R.color.GRAYCOLOR)))
        window.attributes.windowAnimations = R.style.DialogAnimation
        window.setGravity(Gravity.BOTTOM)
        camDialog.setContentView(bottomSheetBinding.root)

        startCamera()

//        if ((activity as MainActivity).allPermissionsGranted()) {
//            startCamera()
//        } else {
//            ActivityCompat.requestPermissions(
//                requireActivity(),
//                MainActivity.REQUIRED_PERMISSIONS,
//                MainActivity.REQUEST_CODE_PERMISSIONS
//            )
//        }
        attempts++
        bottomSheetBinding.apply {

            sbZoom.progress = 20
            sbZoom.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(p0: SeekBar?, p1: Int, p2: Boolean) {
                    camera?.cameraControl!!.setLinearZoom(p1 / 100.toFloat())
                }

                override fun onStartTrackingTouch(p0: SeekBar?) {}
                override fun onStopTrackingTouch(p0: SeekBar?) {}
            })
            ivCamera.setOnClickListener {
                takePhoto()
//                camDialog.dismiss()

            }
            btnFlash.setOnClickListener {
                when (flashMode) {
                    ImageCapture.FLASH_MODE_OFF -> {
                        flashMode = ImageCapture.FLASH_MODE_ON
                        camera?.cameraControl?.enableTorch(true)
                        btnFlash.setImageDrawable(resources.getDrawable(R.drawable.ic_flashlight_off))
                    }
                    ImageCapture.FLASH_MODE_ON -> {
                        flashMode = ImageCapture.FLASH_MODE_OFF
                        camera?.cameraControl?.enableTorch(false)
                        btnFlash.setImageDrawable(resources.getDrawable(R.drawable.ic_flashlight_on))
                    }
                    else -> {
                        flashMode = ImageCapture.FLASH_MODE_AUTO
                    }
                }
            }
        }
        camDialog.show()
//        val ocrModelExecutor = OCRModelExecutor(requireContext())
        lifecycleScope.launchWhenStarted {
            viewModel.resultingBitmap.take(1).collectLatest { resultImage ->
                camDialog.dismiss()
                binding.btnRecapture.isEnabled = true
                Log.d("MAIN ACTIV", resultImage.toString())
                binding.progressBar.visible(false)
                if (resultImage != null) {
                    //btnOk.isEnabled = true
                    bottomSheetBinding.progressBar.visibility = View.INVISIBLE
//                    showOcrExceptionBtmDialog()
                    if (resultImage.reading != null) {
                        reading = "${resultImage.reading}"
                        reading = if (reading.length > 3) {
                            reading.slice(0 until 2) + "." + reading.slice(2 until reading.length)
                        } else {
                            reading.slice(0 until 1) + "." + reading.slice(1 until reading.length)
                        }
                        try {
                            reading = BigDecimal(reading)
                                .setScale(2, RoundingMode.DOWN)
                                .toPlainString()
                        } catch (e: NumberFormatException) {
                            e.printStackTrace()
                            reading = ""
                        }

                        try {
                            while (reading.toFloat() > 1.0f) {
                                reading = (reading.toFloat() / 10).toString()
                            }
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
//                        reading = reading.toOneDecimalPoint()
                        binding.radioGroup.isEnabled = true
                    } else {
//                        if(!ocrModelExecutor.checkBlur(bitmap!!)){
//                            exception = "Image blur"
//                        }
                        reading = nrf
                        binding.radioGroup.isChecked = false
                        binding.radioGroup.isEnabled = false
                    }
                } else {
                    Log.d("MAIN ACTIVITY", "result image is null")
                    Toast.makeText(
                        requireContext(),
                        "Error: Unable to connect to AI-model",
                        Toast.LENGTH_SHORT
                    ).show()

                    reading = nrf
                }
                binding.progressBar.visible(false)
                binding.btnMdNext.isEnabled = true
                binding.etReading.setText(reading)
                if (reading != "Not Found") {
                    binding.etReading.typeface = resources.getFont(R.font.digital_bold)
                    binding.etReading.setTextColor(resources.getColor(R.color.green_400))
                    binding.etReading.textSize = 35F
//                    binding.etManualReading.setText(reading)
                } else {
                    binding.etReading.typeface = resources.getFont(R.font.montserrat_semibold)
                    binding.tvOcrReadingTxt.boxStrokeColor = Color.RED
                    binding.etReading.setTextColor(Color.RED)
                    binding.etReading.textSize = 18F
                    binding.radioGroup.isEnabled = false
                }
            }
        }
    }

    /**
     * Creates or reinitializes the OCR model executor.
     * This method runs on a separate coroutine context and ensures that any existing OCR model is closed before creating a new one.
     */
    private suspend fun createModelExecutor() {
        mutex.withLock {
            if (ocrModel != null) {
                ocrModel!!.close()
                ocrModel = null
            }
            try {
//                ocrModel = OCRModelExecutor(this)
                ocrModel = OCRModelExecutor(requireContext())
                Log.d("Model ", "Model Instance created")
            } catch (e: Exception) {
                Log.e(MainActivity.TAG, "Fail to create OCRModelExecutor: ${e.message}")
            }
        }
    }

    /**
     * Shows a bottom sheet dialog containing a list of exceptions or parameters.
     * The dialog includes a RecyclerView with a list of categories and allows the user to select an item.
     */
    private fun showOcrExceptionBtmDialog() {
        dialog = BottomSheetDialog(requireActivity(), R.style.BottomSheetDialogTheme)
        val sheetView = layoutInflater.inflate(R.layout.dialog_menus_layout, null)
        val sheetBinding = DialogMenusLayoutBinding.bind(sheetView)

        sheetBinding.dialogRecyclerView.apply {
            adapter = myAdapter
            layoutManager = LinearLayoutManager(requireContext())
        }
        dialog.behavior.maxHeight = 1600
        dialog.behavior.peekHeight = 1600

        if (list.isEmpty()) dataList()
        myAdapter.submitList(list)
        dialog.setCancelable(true)
        dialog.setContentView(sheetView)

        dialog.show()
    }

    /**
     * Handles the click event for an item in the category list.
     * Updates the selected item and dismisses the dialog.
     *
     * @param myCategoryData The selected category data.
     * @param position The position of the selected item in the list.
     */
    override fun onItemClickListener(myCategoryData: CategoryData, position: Int) {
        list.clear()
        dataList()
        list[position].isSelected = true

        myAdapter.notifyDataSetChanged()
//        exception = myCategoryData.postContent
//        Toast.makeText(requireContext(), myCategoryData.content, Toast.LENGTH_SHORT).show()
//        binding.ACTExceptions.setText(myCategoryData.postContent)
        dialog.dismiss()
    }

    /**
     * Populates the list with predefined category data.
     */
    private fun dataList() {
        list.add(CategoryData("Parameters", "Incorrect", "Parameters Incorrect", 1))
        list.add(CategoryData("Parameters", "Unclear", "Parameters Unclear", 2))
        list.add(CategoryData("Parameters", "Unavailable", "Parameters Unavailable", 3))

        list.add(CategoryData("Image", "Invalid", "Image Invalid", 4))
        list.add(CategoryData("Image", "Unclear", "Image Unclear", 5))
        list.add(CategoryData("Image", "Spoofed", "Image Spoofed", 6))
        list.add(CategoryData("Image", "Stain on Decimal", "Image Stain on Decimal", 7))

        list.add(CategoryData("Meter", "Mismatched", "Meter Mismatched", 8))
        list.add(CategoryData("Meter", "On Height", "Meter On Height", 9))
        list.add(CategoryData("Meter", "Dirty", "Meter Dirty", 10))
        list.add(CategoryData("Meter", "Display Broken", "Meter Display Broken", 11))

        list.add(
            CategoryData(
                "Reflection",
                "Daylight On Meter",
                "Daylight Reflection On Meter",
                12
            )
        )
        list.add(CategoryData("Reflection", "Backlight Reflection", "Backlight Reflection", 13))
    }

    /**
     * Determines the reading type from the OCR model and performs validation.
     *
     * @param originalPhoto The original photo file used for OCR processing.
     */
    fun getReadingType(originalPhoto: File) {

        try{
            ocrModel?.recognizeType(bitmap!!, originalPhoto.path){ text,_ ->
                binding.btnMdNext.isEnabled = true
                try{
                    activity?.deleteFile(originalPhoto.name)
                } catch (e: IOException) { e.printStackTrace() }

                val isMDPresent = text.contains("MD")
                val isPFPresent = text.contains("PF")
                readingTypeException = if (readingType == "PF" && isPFPresent) {
//                    showParameterUi()
                    binding.apply {
                        tvReadingTypeTxt.visible(true)
                        tvReadingType.visible(true)
                        tvReadingType.text = readingType
                    }
                    ""
                } else if (readingType == "PF" && isMDPresent) {
                    val alertBuilder = AlertDialog.Builder(context)
                    alertBuilder.setTitle(getString(R.string.parameters_mismatch))
//                        .setMessage("Parameter expected $readingType but found ${it.toList()[0]}")
                        .setMessage("दर्ज किया गया पैरामीटर आवश्यक पैरामीटर $readingType से मेल नहीं खाता. कृपया समीक्षा करें और आगे बढ़ने के लिए सही पैरामीटर दर्ज करें।")
                        .setCancelable(false)
                        .setPositiveButton("Ok", null)
                        .show()
                    "Parameters Mismatch"
                } else {
                    "Parameters Unavailable"
                }
            }
        } catch (e: Exception){
            binding.progressBar.visible(false)
            binding.btnMdNext.isEnabled = true
            e.printStackTrace()
            readingTypeException = "Parameters Unavailable"
        }
    }

    private fun getParam(imageFile: File) {
        var timer: CountDownTimer? = null
        var isTimeOut = false // flag to check is timer timed out
        paramApiVal = ""

        runOnUiThread {
            paramtimer = object : CountDownTimer(8_000, 1_000) {
                override fun onTick(millisUntilFinished: Long) {
                    Log.d("Timer", "Seconds left: ${millisUntilFinished / 1000}")
                }

                override fun onFinish() {
                    // If still no reading from API, proceed with fallback
                    if (paramApiVal.isEmpty()) {
                        isTimeOut = true
                        binding.ParameterTxT.visibility = View.VISIBLE
                        binding.param.visibility = View.VISIBLE
                        binding.ParameterTxT.setText(paramValue)

                    }
                }
            }.start()
        }

        val client = OkHttpClient.Builder()
            .connectTimeout(60, TimeUnit.SECONDS)
            .readTimeout(60,TimeUnit.SECONDS)
            .writeTimeout(60,TimeUnit.SECONDS)
            .build()



        val imageRequestBody = imageFile.asRequestBody("image/png".toMediaTypeOrNull())

        val requestBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("image", imageFile.name, imageRequestBody)
            .build()

        //working one
        val request = Request.Builder()
//            .url("https://uhos3qseari6zp4eldp5agzzgq0cfkmk.lambda-url.us-east-1.on.aws/")
            .url("https://9pl9nzpz9j.execute-api.us-east-2.amazonaws.com/")
            .post(requestBody)
            .build()


        okHttpClient.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                Log.e("Upload", "Upload failed: ${e.message}", e)

            }

            override fun onResponse(call: Call, response: Response) {

                response.use {  // Safely manage response lifecycle
                    val responseBody = it.body?.string()  // 🔥 Read it once here

                    if (it.isSuccessful) {
                        Log.d("Upload", "Upload successful: $responseBody")
                        // to check if the timer is out then only do the
                        if(!isTimeOut){
                            try {

                                val jsonObject = JSONObject(responseBody)
                                paramApiVal = jsonObject.getString("predicted_class")

                                if(paramApiVal == "md"){
                                    paramApiVal = "kw"
                                }
                                if (paramApiVal.isNotEmpty()) {
                                    timer?.cancel()
                                    ThreadUtils.runOnUiThread {

                                        binding.ParameterTxT.visibility = View.VISIBLE
                                        binding.param.visibility = View.VISIBLE
                                        binding.ParameterTxT.setText(paramApiVal)

                                    }
                                }



                            } catch (e: Exception) {
                                Log.e("JSONParse_API1", "Error parsing reading from response", e)
                            }

                            // Parse and store the reading from response
                            //readingEmitt = extractReadingFromResponse(responseBody)
                        }


                    } else {
                        Log.e("Upload", "Upload failed - Code: ${it.code}, Body: $responseBody")
                        requireActivity().runOnUiThread {
                            Toast.makeText(requireContext(), "Upload failed: ${it.code}", Toast.LENGTH_LONG).show()
                        }
                    }
                }

            }
        })
    }

    override fun onResume() {
        super.onResume()
        val activity = activity as MainActivity
        activity.apply {
            checkDateTimeAutomatic()
            checkInternetConnectivity()
        }
    }

//    override fun onStop() {
//        camera = null
//        imageCapture = null
//        bitmap?.recycle()
//        bitmap = null
//        ocrModel?.close()
//        ocrModel = null
//        super.onStop()
//    }

    override fun onDestroyView() {
        super.onDestroyView()

        camera = null
        imageCapture = null
        bitmap?.recycle()
        bitmap = null
        ocrModel?.close()
        ocrModel = null
        paramtimer?.cancel()
        paramtimer = null
    }
}