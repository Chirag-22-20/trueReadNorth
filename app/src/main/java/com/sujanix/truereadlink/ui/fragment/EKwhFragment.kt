package com.sujanix.truereadlink.ui.fragment

import android.animation.Animator
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.app.Dialog
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.drawable.ColorDrawable
import android.media.ExifInterface
import android.media.Image
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CountDownTimer
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.InputFilter
import android.text.TextWatcher
import android.util.Log
import android.util.Size
import android.view.Gravity
import android.view.LayoutInflater
import android.view.Surface
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.ImageView
import android.widget.SeekBar
import android.widget.Toast
import androidx.annotation.RequiresApi
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toFile
import androidx.core.net.toUri
import androidx.core.widget.addTextChangedListener
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.amazonaws.mobile.auth.core.internal.util.ThreadUtils
import com.bumptech.glide.Glide
import com.bumptech.glide.load.DataSource
import com.bumptech.glide.load.engine.GlideException
import com.bumptech.glide.request.RequestListener
import com.bumptech.glide.request.target.Target
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.gson.Gson
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.sujanix.truereadlink.OCRModelExecutor
import com.sujanix.truereadlink.R
import com.sujanix.truereadlink.data.adapter.MenusAdapter
import com.sujanix.truereadlink.data.local.entity.Meter
import com.sujanix.truereadlink.data.model.CategoryData
import com.sujanix.truereadlink.data.remote.Resource
import com.sujanix.truereadlink.data.remote.request.MrId
import com.sujanix.truereadlink.data.remote.request.PastStatusRequest
import com.sujanix.truereadlink.data.remote.response.SpoofResponse
import com.sujanix.truereadlink.data.repository.UserRepository
import com.sujanix.truereadlink.databinding.*
import com.sujanix.truereadlink.ui.activity.MainActivity
import com.sujanix.truereadlink.ui.fragment.KwhFragment
import com.sujanix.truereadlink.ui.view.SerialNumberBottomSheet
import com.sujanix.truereadlink.ui.viewmodel.MLExecutionViewModel
import com.sujanix.truereadlink.utils.*
import com.sujanix.truereadlink.utils.ImageUtils.Companion.toBitmap
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.RequestBody.Companion.asRequestBody
import org.json.JSONArray
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.inject.Inject

// TODO: Rename parameter arguments, choose names that match
// the fragment initialization parameters, e.g. ARG_ITEM_NUMBER
private const val ARG_PARAM1 = "param1"
private const val ARG_PARAM2 = "param2"

/**
 * A simple [Fragment] subclass.
 * Use the [EKwhFragment.newInstance] factory method to
 * create an instance of this fragment.
 */
private const val nrf = "Not Found"
@AndroidEntryPoint
class EKwhFragment : Fragment(R.layout.fragment_e_kwh), MenusAdapter.OnItemClickListener {
    // TODO: Rename and change types of parameters
    private var param1: String? = null
    private var param2: String? = null
    private val TAG: String = "KwhFragment"

    //    private lateinit var graphicOverlay: GraphicOverlay
    /**
     * Flag indicating if the meter is an analog meter.
     */
    private var isAnalogMeter: Boolean = false

    /**
     * The user who updated the meter reading.
     */
    private var updatedBy: String = ""

    /**
     * Flag indicating if the camera is in obstruction state.
     */
    private var checkCameraObstruction: Boolean = false

    /**
     * The metering point used for focus and metering in camera capture.
     */
    private lateinit var point: MeteringPoint

    /**
     * View binding for the fragment layout.
     */
    private var _binding: FragmentEKwhBinding? = null
    private val binding get() = _binding!!

    /**
     * ViewModel associated with this Fragment for managing UI-related data in a lifecycle-conscious way.
     */
    private val viewModel: MLExecutionViewModel by viewModels()
    private var status: String = "Ok"
    private var camera: Camera? = null
    private var viewFinder: PreviewView? = null
    private var imageCapture: ImageCapture? = null
    private var bitmap: Bitmap? = null
    private var flashMode = ImageCapture.FLASH_MODE_OFF
    private lateinit var recognizer: TextRecognizer
    private var connDialog: Dialog? = null

    private val inferenceThread = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private val mainScope = MainScope()
    private val mutex = Mutex()
    private var ocrModel: OCRModelExecutor? = null
    private var reading = ""
    private var readingType = "KWH"
    private var uri: Uri? = null
    private var photoFile: File? = null
    private lateinit var outputDirectory: File
    private var exception = "No Exception Found"
    private var meterStatus = "YES"
    private var mrRemark = "None"
    private val File.size get() = if (!exists()) 0.0 else length().toDouble()
    private val File.sizeInKb get() = size / 1024
    private val File.sizeInMb get() = sizeInKb / 1024

    private val myAdapter = MenusAdapter(this)
    private var dialog: BottomSheetDialog? = null
    private lateinit var camDialog: BottomSheetDialog
    var attempts = 0
    private val list = mutableListOf<CategoryData>()
    private var isNoManualCategoryPresent = false
    private var isSBPDCL: Boolean = false
    private var readingTypeException = "Parameters Unavailable"
    private var contractedLoad = "0"
    private var pastReadingStatus = false
    private var ltisPresent = false
    private var spoofTrigger = false
    private var originalImageTrigger = false
    private var consumerNo = ""
    private var mrId = ""
    private var exceptionTemp = ""
    private var spoof: Boolean = false

    private var readingEmitt: String = ""
    private var isApi = ""
    var time = 0L

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }


    @Inject
    lateinit var repository: UserRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        arguments?.let {
            param1 = it.getString(ARG_PARAM1)
            param2 = it.getString(ARG_PARAM2)
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentEKwhBinding.bind(view)

        // instantiating the model instance in the start to avoid crash : ibshar
        lifecycleScope.launch(Dispatchers.IO) {
            createModelExecutor()
        }


        val extra = (activity as MainActivity).intent.extras
        isSBPDCL = extra?.getString("BOARD_CODE") == "SBPDCL"
        readingType = extra?.getString("SCAN_TYPE") ?: ""
        val isReadingKwh = extra?.getStringArray("REQ_READING_VALUES")?.contains("EKWH")

        // ibshar added
        val readings = extra?.getStringArray("REQ_READING_VALUES")?.toList() ?: emptyList()
        val isReadingKwhAndKvah = readings.contains("EKWH")


        Log.d("ReadingValues", Arrays.toString(extra?.getStringArray("REQ_READING_VALUES")))

        val onlyOneDot = InputFilter { source, start, end, dest, dstart, dend ->
            // if user is trying to insert “.” but there’s already one in the existing text, block it

            // temporaraily added by the ibshar
            if (source == "." && dest.toString().contains(".")) {
                ""  // reject this input
            } else null // accept
        }

        binding.etManualReading.filters = arrayOf(
            InputFilter.LengthFilter(9), // from XML too, but safe to duplicate
            onlyOneDot
        )

        ltisPresent = extra?.getString("CATEGORY") == "LTIS"
        isNoManualCategoryPresent =
            ((extra?.getString("CATEGORY") == "IAS1" || extra?.getString("CATEGORY") == "LTIS" ||
                    extra?.getString("CATEGORY") == "HGN" || extra?.getString("CATEGORY") == "SS" ||
                    extra?.getString("CATEGORY") == "LTEV") && isSBPDCL)
        contractedLoad = extra?.getDouble("CONTRACTED_LOAD").toString() ?: "0"
        recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        consumerNo = extra?.getString("CONSUMER_NO") ?: ""
        mrId = extra?.getString("METER_READER_ID") ?: ""
        isAnalogMeter = MainActivity.isAnalogMeter(consumerNo)

        val category = extra?.getString("CATEGORY")
        if (category == "KJ" || category == "SS1D") {
            contractedLoad = try {
                (contractedLoad.toDouble() / 1000).toString()
            } catch (e: Exception) {
                "0"
            }
        }

        viewModel.tempGetMeter.observe(viewLifecycleOwner) { list ->

            val count = getClickCountFromPrefs()
            if (count == 0) {
                val kwhList = list.filter { it.isKwhOrMD == "EKWH" }
                if (kwhList.isNotEmpty()) {
                    binding.apply {
                        uri = kwhList.last().imageKwhOrMd.toUri()
                        photoFile = File(kwhList.last().imageKwhOrMd)
                        ivKwh.scaleType = ImageView.ScaleType.CENTER_CROP
                        ivKwh.setImageURI(uri)
                        etReading.setText(kwhList.last().readingKwh)
                        ACTExceptions.setText(kwhList.last().exceptions)
                        etManualReading.setText(kwhList.last().manual)
                        radioGroup.isChecked = kwhList.last().kwhStatus == "Passed"
                        exception = ACTExceptions.text.toString()
                    }
                }
            }

        }
        binding.apply {

            radioGroup.changeColor(requireContext())

            tvCategory.text = extra?.getString("CATEGORY")

            tvOcrReadingTxt.hint = "EKWH OCR Reading"
            (activity as MainActivity).supportActionBar?.title = "EKWH Reading"


            etManualReading.addTextChangedListener {
                tilManualReading.error = null
            }
            ACTExceptions.addTextChangedListener {
                tilAbnormalities.error = null
            }

            etManualReading.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(p0: CharSequence?, p1: Int, p2: Int, p3: Int) {
                }

                override fun onTextChanged(p0: CharSequence?, p1: Int, p2: Int, p3: Int) {
                }

                override fun afterTextChanged(p0: Editable?) {
                    if (etReading.text.toString().trim() != nrf) {
                        exception =
                            if (etReading.text.toString().trim() == etManualReading.text.toString()
                                    .trim()
                            ) "" else "Incorrect Reading"
                    }
                    Log.d("FATAL", "afterTextChanged: $exception")
                    ACTExceptions.setText(exception)
                }
            })

            if (uri != null) {
                btnRecapture.visibility = View.VISIBLE
            } else {
                radioGroup.isEnabled = false
            }

            btnNext.setOnClickListener {
                val kwhStatus = if(radioGroup.isChecked)"Passed" else "Failed"
//                val isReadingPf = extra?.getStringArray("REQ_READING_VALUES")?.contains("Power_Factor") == true || extra?.getStringArray("REQ_READING_VALUES")?.contains("PF") == true
                val isReadingPf = extra?.getString("CATEGORY") == "KJ" || extra?.getString("CATEGORY") == "DS1D" || extra?.getString("CATEGORY") == "DS2D"
                if(uri != null){
                    if (kwhStatus == "Passed") {
//                        viewModel.insertMdData(
//                            consumerNo, kwhStatus, uri.toString(), etReading.text.toString().trim(), reading, exception, readingTypeException
//                        )
                        val meter = Meter(
                            imageKwhOrMd = uri.toString(),
                            evOk = readingTypeException,
                            readingKwh = etReading.text.toString().trim(),
                            kwhStatus = kwhStatus,
                            exceptions = exception,
                            abnormalities = exceptionTemp,
                            manual = reading,
                            isKwhOrMD = "EKWH"
                        )
                        viewModel.tempMeterInsert(meter)
//                        if (!isReadingPf) {
//                            findNavController().navigate(
//                                MdFragmentDirections.actionMdFragmentToPowerFactorFragment(
//                                    allowManual
//                                )
//                            )
//                        } else {
//                            findNavController().navigate(R.id.action_mdFragment_to_summaryFragment)
//                        }
                        findNavController().navigateUp()
//                        findNavController().navigate(R.id.action_mdFragment_to_powerFactorFragment)
                    } else {
                        if(exception != ""){
                            if(etManualReading.text.toString().trim() != ""){
                                val meter = Meter(
                                    imageKwhOrMd = uri.toString(),
                                    evOk = readingTypeException,
                                    readingKwh = etReading.text.toString().trim(),
                                    kwhStatus = kwhStatus,
                                    exceptions = exception,
                                    abnormalities = exceptionTemp,
                                    manual = etManualReading.text.toString().trim(),
                                    isKwhOrMD = "EKWH"
                                )
//                                viewModel.insertMdData(
//                                    consumerNo, kwhStatus, uri.toString(), etReading.text.toString().trim(), etManualReading.text.toString().trim(), exception, readingTypeException
//                                )
                                viewModel.tempMeterInsert(meter)
//                                if(!isReadingPf) {
////                                    findNavController().navigate(MdFragmentDirections.actionMdFragmentToPowerFactorFragment(allowManual))
//                                    findNavController().navigateUp()
//                                }
//                                else{
////                                    findNavController().navigate(R.id.action_mdFragment_to_summaryFragment)
//
//                                }
                                findNavController().navigateUp()
//                                findNavController().navigate(R.id.action_mdFragment_to_powerFactorFragment)
                            }else tilManualReading.error = getString(R.string.enter_manual_reading)                      //showDialog(message = "Please enter reading manually.", context = requireContext())
                        }else tilAbnormalities.error = getString(R.string.select_exception)                          //showDialog(message = "Please select exception and enter reading manually.", context = requireContext())
                    }
                }else showDialog(
                    message = getString(R.string.meter_image_to_proceed),
                    context = requireContext()
                )
            }

            etManualReading.setOnFocusChangeListener { view, focus ->

                if (!focus) view.hideKeyboard()
                else etManualReading.text?.clear()
            }

            if (radioGroup.isChecked) {
                tilAbnormalities.visible(false)
                tilManualReading.visible(false)
            }

            radioGroup.setOnCheckedChangeListener { _, isChecked ->
                radioGroup.changeColor(requireContext())
                if (!isChecked) {
                    tilAbnormalities.visible(true)
                    tilManualReading.visible(true)

                } else {
                    tilAbnormalities.visible(false)
                    tilManualReading.visible(false)

                }
            }

            ivKwh.setOnClickListener {
                if (uri == null) {
                    // findNavController().navigate(R.id.cameraCheckFragment)
                    showBottomSheet()
                } else {
                    Log.d("URIII", "Your uri is not Null")
                }
                btnRecapture.visibility = View.VISIBLE
            }

            btnRecapture.setOnClickListener {

                retakeImage()
            }


        }
        checkTrigger()



    }

    @SuppressLint("UnsafeOptInUsageError")
    private fun startCamera() {

        val cameraProviderFuture = ProcessCameraProvider.getInstance(requireActivity())

        outputDirectory = (activity as MainActivity).getOutputDirectory()
        cameraProviderFuture.addListener(kotlinx.coroutines.Runnable {
            val cameraProvider: ProcessCameraProvider = cameraProviderFuture.get()

            val cameraExecutor = Executors.newSingleThreadExecutor()
            val preview = Preview.Builder()
                .build()
                .also { it.setSurfaceProvider(viewFinder?.surfaceProvider) }

            imageCapture = ImageCapture.Builder()
                .setTargetResolution(Size(320, 320))
                .setTargetRotation(Surface.ROTATION_0)
                .setFlashMode(flashMode)
                .build()

            val imageAnalysis = ImageAnalysis.Builder()
                .setTargetResolution(Size(320, 320))
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()

//            imageAnalysis.setAnalyzer(cameraExecutor, BarcodeAnalyzer(viewFinder!!))
            imageAnalysis.setAnalyzer(cameraExecutor) {
                point = SurfaceOrientedMeteringPointFactory(0.5f, 0.5f)
                    .createPoint(it.height.toFloat(), it.width.toFloat())
            }

            val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
            val useCases = UseCaseGroup.Builder()
                .addUseCase(preview)
                .addUseCase(imageCapture!!)
                .addUseCase(imageAnalysis)
                .build()
            try {
                cameraProvider.unbindAll()
                camera = cameraProvider.bindToLifecycle(this@EKwhFragment, cameraSelector, useCases)
                camera?.cameraControl!!.setLinearZoom(0.2.toFloat())
                camera?.cameraControl!!.startFocusAndMetering(
                    FocusMeteringAction.Builder(
                        point,
                        FocusMeteringAction.FLAG_AWB
                    ).build()
                )
            } catch (exc: Exception) {
                Log.e("CAMERAX", "Use case binding failed", exc)
            }
        }, ContextCompat.getMainExecutor(requireActivity()))
    }

    private fun takePhoto() {
        attempts += 1
//        binding.btnNext.isEnabled = false

        binding.apply {
            if (attempts >= 3 && pastReadingStatus == false) {
                radioGroup.isEnabled = true
                radioGroup.isClickable = true
                radioGroup.changeColor(requireContext())
            } else {
                radioGroup.isEnabled = false
                radioGroup.isClickable = false
            }
        }

        val imageCapture = imageCapture ?: return
        photoFile = File(
            outputDirectory,
            "$mrId-" + SimpleDateFormat(
                MainActivity.FILENAME_FORMAT,
                Locale.US
            ).format(System.currentTimeMillis()) + ".png"
        )

        val outputOptions = ImageCapture.OutputFileOptions.Builder(photoFile!!).build()
        imageCapture.takePicture(
            outputOptions, ContextCompat.getMainExecutor(requireContext()),
            object : ImageCapture.OnImageSavedCallback, ImageCapture.OnImageCapturedCallback() {
                override fun onError(exception: ImageCaptureException) {
                    Log.e(MainActivity.TAG, "Photo capture failed: ${exception.message}", exception)
//                    ivKwh.snackbar("Photo capture failed: ${exception.message}")
                    Toast.makeText(requireContext(), "${exception.message}", Toast.LENGTH_SHORT)
                        .show()
                    showBottomSheet()
                }

                @SuppressLint("UnsafeOptInUsageError")
                override fun onCaptureSuccess(image: ImageProxy) {
                    val rotationDegrees = image.imageInfo.rotationDegrees
                    Log.d("FATAL", "onCaptureSuccess: $rotationDegrees")
                    bitmap = image.image?.toBitmap(rotationDegrees)
                    super.onCaptureSuccess(image)
                }

                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    val savedUri = Uri.fromFile(photoFile)
                    val msg = "Photo captured succeeded: $savedUri"

                    val correctedBitmap = handleImageRotation(photoFile!!)
                    val jpegFile =
                        File(photoFile!!.parent, "${photoFile!!.nameWithoutExtension}.jpg")
                    FileOutputStream(jpegFile).use { out ->
                        correctedBitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)
                        out.flush()
                        out.fd.sync()
                    }
                    lifecycleScope.launch(Dispatchers.IO) {
                        uploadImageToApii(jpegFile)
                    }

                    binding.btnNext.isEnabled = true

                    camera?.cameraControl?.enableTorch(false)
                    camDialog.dismiss()
                    uri = savedUri
                    Log.d("fileSize", "$uri")
                    Log.d("ModelImage", "${outputFileResults.savedUri}")

                    CoroutineScope(Dispatchers.IO).launch {
                        try {
                            if (originalImageTrigger) {
                                Log.i("IMAGE TO S4", photoFile.toString())
                                val cleanName = when {
                                    photoFile!!.name.endsWith(".tmp") ->
                                        photoFile!!.name.removeSuffix(".tmp") + ".jpg"

                                    photoFile!!.name.endsWith(".png.tmp") ->
                                        photoFile!!.name.removeSuffix(".png.tmp") + ".png"

                                    photoFile!!.name.endsWith(".png.jpg.tmp") ->
                                        photoFile!!.name.removeSuffix(".png.jpg.tmp") + ".png"

                                    else -> photoFile!!.name
                                }
                                val tempFile = File(outputDirectory, cleanName)
                                photoFile!!.copyTo(tempFile, overwrite = true)
                                repository.uploadImageToS3(tempFile, "Original Image") {
                                    Log.d("FATAL", "uploadImageToS3: true")
                                }

                                tempFile.delete()
                            }
                        } catch (e: Exception) {
                            Log.d("FATAL", "uploadImageToS3Exception: ${e.message}")
                        }
                    }

//                    bitmap = ImageUtils.correctSkew(savedUri)
                    val cacheFile = copyNsaveImageInCache()
//                    showAiConnectivityDialog(cacheFile)
                    loadImageWithGlide(savedUri)
//                    ivKwh.setImageBitmap(bitmap)
//                    runOcr()
                }

            })
    }

    private fun loadImageWithGlide(savedUri: Uri?) {

        Glide.with(this@EKwhFragment)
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

                    CoroutineScope(Dispatchers.IO).launch {
//                        createModelExecutor()

//                        val serialBmp = try {
//                            ocrModel?.detectSerialNumber(resource)
//                        } catch (e: Exception){
//                            Log.d(TAG, "onResourceReady: $e")
//                            resource
//                        }

//                        val serialBmp = ocrModel?.detectSerialNumber(resource)

                        Handler(Looper.getMainLooper()).post {
                            // write your code here
                            binding.ivKwh.setImageBitmap(bitmap)
//                            val serialNoBottomSheet = SerialNumberBottomSheet(requireContext(), resource, ocrModel).apply {
//                                show()
//                            }
                        }
//                        ocrModel?.recognizeSerialNumber(serialBmp!!) { serialNumber, bmp ->
//                            Log.d("OCRModelExecutor", "onResourceReady: $serialNumber")
////                            binding.ivKwh.setImageBitmap(bmp)
//                            val serialNoBottomSheet = SerialNumberBottomSheet(requireContext(), bmp, ocrModel).apply {
//                                show()
//                            }
//                        }
                    }

//                    binding.ivKwh.setImageBitmap(bitmap)

                    runOcr()
                    binding.progressBar.visible(true)
                    FileOutputStream(photoFile).use { fos ->
                        bitmap?.compress(Bitmap.CompressFormat.PNG, 100, fos)
                    }
                    if (!isSBPDCL) binding.radioGroup.isClickable = true
//                     val rotation = abs(ImageUtils.getRotationCompensation(requireActivity()) - 90)
//                     Log.d("FATAL", "imageSaved: $rotation ")
//                     bitmap = bitmap.rotate(rotation.toFloat())
//                     ivKwh.setImageBitmap(bitmap)

                    return true
                }
            }).into(binding.ivKwh)
    }

    private fun copyNsaveImageInCache(): File {
        val cacheFile = File(requireContext().cacheDir, "photoFileName.png")
        photoFile?.copyImage(cacheFile)
        Log.d("FATAL", "getReadingType: $cacheFile")
        return cacheFile
    }

    private fun runOcr() {

        // commented to avoid the crash
//        mainScope.async(inferenceThread) { createModelExecutor() }

        lifecycleScope.launch(Dispatchers.IO) {
            mutex.withLock {
                if (ocrModel != null) {
                    bitmap = bitmap?.copy(Bitmap.Config.ARGB_8888, true)

//                    bitmap = Bitmap.createScaledBitmap(bitmap, 320, 320, true)
                    Log.d("FATAL", "runOcr: HELLO WORLD")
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

    @RequiresApi(Build.VERSION_CODES.O)
    private fun showBottomSheet() {
        val bottomSheetBinding = CameraBottomSheetBinding.inflate(layoutInflater)
        viewFinder = bottomSheetBinding.viewPreview

        //var cameraExecutor: ExecutorService = Executors.newSingleThreadExecutor()
//        graphicOverlay = bottomSheetBinding.graphicOverlay
        camDialog = BottomSheetDialog(requireContext(), R.style.BottomSheetDialogTheme)
        camDialog.behavior.maxHeight = 3000
        camDialog.behavior.peekHeight = 3000
        camDialog.behavior.isDraggable = false
        camDialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        camDialog.setCancelable(true)
        val window = camDialog.window
        window!!.setBackgroundDrawable(
            ColorDrawable(
                ContextCompat.getColor(
                    requireActivity(),
                    R.color.GRAYCOLOR
                )
            )
        )
        window.attributes.windowAnimations = R.style.DialogAnimation
        window.setGravity(Gravity.BOTTOM)
        camDialog.setContentView(bottomSheetBinding.root)
        Log.d("FATAL", "showBottomSheet: alsdfj")



        startCamera()

        bottomSheetBinding.apply {
            ivCamera.isEnabled = true
            sbZoom.progress = 20
            sbZoom.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(p0: SeekBar?, p1: Int, p2: Boolean) {
                    camera?.cameraControl?.setLinearZoom(p1 / 100.toFloat())
                }

                override fun onStartTrackingTouch(p0: SeekBar?) {}
                override fun onStopTrackingTouch(p0: SeekBar?) {}
            })
            ivCamera.setOnClickListener {
                takePhoto()
                ivCamera.isEnabled = false
                progressBar.visible(true)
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


        lifecycleScope.launchWhenStarted {

            viewModel.resultingBitmap.take(1).collectLatest { resultImage ->
                Log.d("FATAL", "showBottomSheet: $resultImage")

//                if(resultImage!!.parameter != null){
//
//                    paramValue = resultImage!!.parameter.toString()
//
//                    if(paramValue == "md"){
//                        paramValue = "kw"
//                    }
//
//                }

                Handler(Looper.getMainLooper()).post {
                    // write your code here
                    // commneted for now
//                    bottomSheetBinding.progressBar.visible(false)
                    camDialog.dismiss()
                    binding.btnRecapture.isEnabled = true
                    binding.tvAttemptsInfo.text =
                        "अगर पिछला प्रयास असफल रहा तो आपको ${3 - attempts} प्रयास के बाद मैन्युअल का विकल्प मिलेगा।"
                    // commneted for now
//                    binding.progressBar.visible(false)
                    if (resultImage != null) {
                        if (isAnalogMeter) {
                            MainActivity.getAnalogReading(
                                photoFile!!,
                                connDialog!!
                            ) { reading ->
                                //readingEmitt = reading
//                                showReading(reading)
                            }
                        }
                        // commneted for now
//                        bottomSheetBinding.progressBar.visible(false)

                        // temporary commnet now
//                        showOcrExceptionBtmDialog()

                        if (resultImage.reading != null) {
//                            getReadingType(bitmap)

//                            exception = if(exception == "Image blur"){
//                                "Image blur"
//                            }
//                            else {
//                                // commnent for now
//                                if(!ocrModel!!.checkMeterDirty(bitmap!!)) {
//                                    "Meter Dirty"
//                                } else {
//                                    "No Exception Found"
//                                }
//                            }
                            exceptionTemp = exception
                            //commented for testing now
                            binding.radioGroup.isChecked = true

                            if (ocrModel?.classifyImage(bitmap!!) == true) {
                                meterStatus = "YES"

                                binding.apply {
                                    tvMeterStatusTxt.visible(true)
                                    tvMeterStatus.visible(true)
                                    tvContractedLoadTxt.visible(true)
                                    tvContractedLoad.visible(true)
                                    tvContractedLoad.text = contractedLoad
                                    tvMeterStatus.background = ContextCompat.getDrawable(
                                        requireContext(),
                                        R.drawable.btn_background_green
                                    )
                                    tvMeterStatus.text = getString(R.string.meter_found)
                                }
                                if (spoofTrigger) {
//                                    checkSpoof(photoFile!!)
                                    Log.i("SPOOFCHECK", photoFile.toString())
                                    val bitmap = BitmapFactory.decodeFile(photoFile!!.absolutePath)
                                    checkSpoof(bitmap) { isSpoof, labels ->
                                        if (isSpoof) {
                                            spoof = true

                                        }
                                    }
                                }

                            } else {
                                dialog?.dismiss()
                                if (isSBPDCL && attempts >= 3) {
//                                    val alertBuilder = AlertDialog.Builder(context)
//                                    alertBuilder.setTitle(getString(R.string.exit_app_title))
//                                        .setMessage(getString(R.string.exit_app_message))
//                                        .setCancelable(false)
//                                        .setPositiveButton(getString(R.string.exit)) { box, id ->
//                                            (activity as MainActivity).apply {
//                                                setResult(Activity.RESULT_CANCELED)
//                                                finish()
//                                            }
//                                        }
//                                    alertBuilder.show()
                                } else {

                                    binding.apply {
                                        tvMeterStatusTxt.visible(true)
                                        tvMeterStatus.visible(true)
                                        tvContractedLoadTxt.visible(true)
                                        tvContractedLoad.visible(true)
                                        tvContractedLoad.text = contractedLoad
                                        tvMeterStatus.background = ContextCompat.getDrawable(
                                            requireContext(),
                                            R.drawable.btn_background_red
                                        )
                                        tvMeterStatus.text = getString(R.string.meter_not_found)
                                    }
                                    meterStatus = "NO"
                                }
                            }

                            Log.d(MainActivity.TAG, resultImage.executionLog)
                            reading = "${resultImage.reading}"

//                            paramValue = "${resultImage.parameter}"

//                            Log.d("ParamValue" , paramValue)

//                            runOnUiThread {
//                                binding.ParameterTxT.setText(paramValue)
//                            }

                            //reading = removeDecimalFromReading(resultImage.reading!!)
//                            getReadingType()
                            val dur = (System.currentTimeMillis() - time) / 1000
                            Log.d("TIMEANIMEND", dur.toString())
                            Toast.makeText(requireContext(), "$dur Seconds", Toast.LENGTH_SHORT)
                                .show()
                            binding.radioGroup.isEnabled = true
                        } else {
                            exception = if (exception == "Image blur") {
                                "Image blur"
                            } else {
                                if (!ocrModel!!.checkMeterDirty(bitmap!!)) {
                                    "Meter Dirty"
                                } else {
                                    "No Exception Found"
                                }
                            }
                            exceptionTemp = exception
                            // commneted for now
//                            binding.progressBar.visible(false)
                            if (attempts < 3) {
                                if (!ocrModel?.classifyImage(bitmap!!)!!) {
                                    dialog?.dismiss()
                                    binding.apply {
                                        tvMeterStatusTxt.visible(true)
                                        tvMeterStatus.visible(true)
                                        tvContractedLoadTxt.visible(true)
                                        tvContractedLoad.visible(true)
                                        tvContractedLoad.text = contractedLoad
                                        tvMeterStatus.background = ContextCompat.getDrawable(
                                            requireContext(),
                                            R.drawable.btn_background_red
                                        )
                                        tvMeterStatus.text = getString(R.string.not_found)
                                    }
                                    meterStatus = "NO"

                                } else {
                                    if (spoofTrigger) {
//                                    checkSpoof(photoFile!!)
                                        Log.i("SPOOFCHECK", photoFile.toString())
                                        val bitmap =
                                            BitmapFactory.decodeFile(photoFile!!.absolutePath)
                                        checkSpoof(bitmap) { isSpoof, labels ->
                                            if (isSpoof) {
                                                spoof = true

                                            }
                                        }
                                    }
//                                    getReadingType()
                                    binding.apply {
                                        tvMeterStatusTxt.visible(true)
                                        tvMeterStatus.visible(true)
                                        tvContractedLoadTxt.visible(true)
                                        tvContractedLoad.visible(true)
                                        tvContractedLoad.text = contractedLoad
                                        tvMeterStatus.background = ContextCompat.getDrawable(
                                            requireContext(),
                                            R.drawable.btn_background_green
                                        )
                                        tvMeterStatus.text = getString(R.string.meter_found)
                                    }
                                    meterStatus = "YES"
                                }
                            } else {
                                if ((isSBPDCL && ltisPresent) ||
                                    (isSBPDCL && pastReadingStatus && (contractedLoad.toDouble() < 7))
//                                    || (isSBPDCL && (contractedLoad.toDouble() > 7))
                                ) {
//                                    dialog?.dismiss()
//                                    val alertBuilder = AlertDialog.Builder(context)
//                                    alertBuilder.setTitle(getString(R.string.exit_app_title))
//                                        .setMessage(getString(R.string.exit_app_message))
//                                        .setCancelable(false)
//                                        .setPositiveButton(getString(R.string.exit)) { box, id ->
//                                            (activity as MainActivity).apply {
//                                                setResult(Activity.RESULT_CANCELED)
//                                                finish()
//                                            }
//                                        }
//                                    alertBuilder.show()
                                } else {
                                    binding.apply {
//                                        tilAbnormalities.visible(true)
//                                        tilManualReading.visible(true)
                                    }
                                }
                            }
                            checkCameraObstruction =
                                ImageUtils.checkCameraObstruction(bitmap!!, 10.0)
                            if (checkCameraObstruction) {
                                meterStatus += " and camera blocked"
                            }
                            Log.d("FATAL", "showBottomSheet: $meterStatus")
                            reading = nrf
//                            if (!isAnalogMeter) {
//                            binding.radioGroup.isChecked = false
//                            radioGroup.isEnabled = false
//                            }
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

//                    binding.etReading.setText(reading)
//                    if(meterStatus == "YES") {
//
//                    }
//                    else {
//                        binding.etReading.setText(getString(R.string.meter_not_found))
////                        binding.etManualReading.setText("")
//                    }
                    if (!isAnalogMeter)

//                        showReading(reading)

                        binding.apply {
//                        btnNext.isEnabled = true
                            ACTExceptions.setText(exception)
                        }

                }
            }
        }


    }


    private fun removeDecimalFromReading(readng: String): String {
        return if (readng.contains('.', true)) {
            reading.split(".").toTypedArray()[0]
        } else readng
    }

    private fun checkSpoof(bitmap: Bitmap, onResult: (Boolean, List<String>) -> Unit) {

        Log.i("Check Spoof Hit", "Hitting Spoof")
//        Log.i("File", )

        val image = InputImage.fromBitmap(bitmap, 0)

        val options = ImageLabelerOptions.Builder()
            .setConfidenceThreshold(0.4f) // adjust
            .build()

        val labeler = ImageLabeling.getClient(options)

        labeler.process(image)
            .addOnSuccessListener { labels ->

                val detectedLabels = labels.map { it.text.lowercase() }


                val logText = labels.joinToString("\n") {
                    "Label: ${it.text}, Confidence: ${"%.2f".format(it.confidence)}"
                }

                Log.d("MLKIT", "\n$logText")

                // Spoof indicators
                val spoofKeywords = listOf(
                    "screen", "display", "monitor", "mobile phone",
                    "cell phone", "electronics", "tv", "screenshot"
                )

                val isSpoof = detectedLabels.any { label ->
                    spoofKeywords.any { keyword -> label.contains(keyword) }
                }

                onResult(isSpoof, detectedLabels)
            }
            .addOnFailureListener {
                onResult(false, emptyList())
            }

//        if (response.isSuccessful) {
//            val result = Gson().fromJson(response.body!!.string(), SpoofResponse::class.java)
//
//            if (result.fake) { exception = "$exception and Spoofed Image" }
//        }
    }

    private fun showReading(readng: String) {

        reading = readng
        if (reading != "Not Found" && reading != null) {

            binding.radioGroup.isEnabled = true
            Log.d("FATAL", "getAnalogReading: $reading")
            reading = removeDecimalFromReading(readng)
            binding.apply {
                if (Build.VERSION.SDK_INT > Build.VERSION_CODES.N) {

                    etReading.typeface = resources.getFont(R.font.digital_bold)
                    etReading.setTextColor(resources.getColor(R.color.green_400))
                }

                etManualReading.setText(reading)
                etReading.textSize = 35F
            }
        } else {
            binding.apply {

                binding.btnNext.isEnabled = false
            }
        }
        binding.etReading.setText(reading)
    }

    private suspend fun createModelExecutor() {
        mutex.withLock {
            if (ocrModel != null) {
                ocrModel!!.close()
                ocrModel = null
            }
            try {
                ocrModel = OCRModelExecutor(requireContext())
            } catch (e: Exception) {
                Log.e(MainActivity.TAG, "Fail to create OCRModelExecutor: ${e.message}")
            }
        }
    }

    override fun onItemClickListener(
        myCategoryData: CategoryData,
        position: Int
    ) {
        list.clear()
        dataList()
        list[position].isSelected = true
        myAdapter.notifyDataSetChanged()

        mrRemark = myCategoryData.postContent
//        binding.ACTExceptions.setText(myCategoryData.postContent)
        dialog?.dismiss()
        dialog = null
    }

    private fun dataList() {
        list.add(CategoryData("Meter Reader Feedback", "Meter on height", "Meter on height", 1))
        list.add(CategoryData("Parameters", "Meter glass broken", "Meter glass broken", 2))
        list.add(CategoryData("Parameters", "None", "None", 3))
    }

    fun getReadingType(originalPhoto: File) {
        try {
            ocrModel?.recognizeType(bitmap!!, originalPhoto.path) { text, bmp ->
                binding.btnNext.isEnabled = true
//                binding.ivKwh.setImageBitmap(bmp)
                try {
                    activity?.deleteFile(originalPhoto.name)
                } catch (e: IOException) {
                    e.printStackTrace()
                }

                val kwhRegexPattern =
                    "(k(?:Wh)?)|(?:[a-zA-Z]?h|W\\\\sh|W)".toRegex(RegexOption.IGNORE_CASE)
                val kvahRegexPattern = "k(?:VAh|VA\\\\sh|Ah)".toRegex(RegexOption.IGNORE_CASE)
                val isKwhPresent = kwhRegexPattern.containsMatchIn(text)
                val isKvahPresent = kvahRegexPattern.containsMatchIn(text)
                readingTypeException =
                    if ((readingType == "KWH" && isKwhPresent) || (readingType == "KVAH" && isKvahPresent)) {
                        showParameterUi()
                        ""
                    } else if ((readingType == "KWH" && isKvahPresent) || (readingType == "KVAH" && isKwhPresent)) {
                        val alertBuilder = AlertDialog.Builder(context)
                        alertBuilder.setTitle(getString(R.string.parameters_mismatch))
//                        .setMessage("Parameter expected $readingType but found ${it.toList()[0]}")
                            .setMessage("दर्ज किया गया पैरामीटर आवश्यक पैरामीटर $readingType से मेल नहीं खाता. कृपया समीक्षा करें और आगे बढ़ने के लिए सही पैरामीटर दर्ज करें।")
                            .setCancelable(false)
                            .setPositiveButton("Ok", null)
                            .show()
                        "Parameters Mismatch@${text}"
                    } else {
                        "Parameters Unavailable@${text}"
                    }
            }
        } catch (e: Exception) {
            binding.progressBar.visible(false)
            binding.btnNext.isEnabled = true
            e.printStackTrace()
            readingTypeException = "Parameters Unavailable"
        }
    }

    private fun showParameterUi() {
        binding.apply {
            tvReadingTypeTxt.visible(true)
            tvReadingType.visible(true)
            tvReadingType.text = readingType
        }
    }


    private fun getClickCountFromPrefs(): Int {
        val prefs =
            requireContext().getSharedPreferences("truereadlink_prefs", Activity.MODE_PRIVATE)
        return prefs.getInt("CLICK_COUNT", 0)
    }

    private fun retakeImage() {

        bitmap = null
        binding.ivKwh.setImageDrawable(resources.getDrawable(R.drawable.addimage))
        binding.etReading.setText("")
        binding.btnRecapture.isEnabled = false
        meterStatus = ""
        showBottomSheet()
        uri = null
        binding.apply {
            ACTExceptions.text?.clear()
            etManualReading.text?.clear()

        }
    }

    override fun onDestroy() {
        super.onDestroy()
        _binding = null
        bitmap?.recycle()
        bitmap = null
        camera = null
        imageCapture = null
        ocrModel?.close()
        ocrModel = null
        super.onDestroyView()
    }

    private fun checkTrigger() {
        try {
            viewModel.spoofTriggered()
            viewModel.spoofTriggeredResponse.observe(viewLifecycleOwner) {
                when (it) {
                    is Resource.Success -> {
                        if (it.value.status) {
                            spoofTrigger = false
                        }
                    }

                    is Resource.Failure -> {}
                    Resource.Loading -> {}
                }
            }

            viewModel.checkPastBillingStatus(PastStatusRequest(consumerNo))
            Log.d("FATAL", "onViewCreated: ${PastStatusRequest(consumerNo)}")
            viewModel.pastStatusResponse.observe(viewLifecycleOwner) {
                when (it) {
                    is Resource.Success -> {
                        pastReadingStatus = it.value.status == "Passed"
//                    pastReadingStatus = true
                        if (pastReadingStatus) {

                            binding.apply {
                                tvPastStatus.text = getString(R.string.passed)
                                tvPastStatusTxt.visible(true)
                                tvPastStatus.visible(true)
                            }
                        } else {
                            binding.apply {
                                tvPastStatus.text = getString(R.string.failed)
                                tvPastStatusTxt.visible(true)
                                tvPastStatus.visible(true)
                                tvPastStatus.background = ContextCompat.getDrawable(
                                    requireContext(),
                                    R.drawable.btn_background_red
                                )
                                spoofTrigger = true
                            }
                        }
                    }

                    else -> {

                    }
                }
            }

            viewModel.originalImageTrigger(MrId(mrId))
            viewModel.originalImageTriggerResponse.observe(viewLifecycleOwner) {
                when (it) {
                    is Resource.Success -> {
                        if (it.value.status) {
                            originalImageTrigger = true
                        } else Log.d("FATAL", "checkTrigger: ${it.value}")
                    }

                    else -> {}
                }
            }
        } catch (e: Exception) {
            Log.d("FATAL", "checkTrigger: ${e.message}")
        }
    }

    override fun onResume() {
        super.onResume()
        val activity = activity as MainActivity
        activity.apply {
            checkDateTimeAutomatic()
            checkInternetConnectivity()
        }
    }



    private fun uploadImageToApii(imageFile: File) {
        var timer: CountDownTimer? = null
        readingEmitt = "" // Reset before upload
        var isTimeOut = false // flag to check is timer timed out
        //5 second  timer

        ThreadUtils.runOnUiThread {
            timer = object : CountDownTimer(8_000, 1_000) {
                override fun onTick(millisUntilFinished: Long) {
                    Log.d("Timer", "Seconds left: ${millisUntilFinished / 1000}")
                }

                override fun onFinish() {
                    // If still no reading from API, proceed with fallback
                    if (readingEmitt.isEmpty()) {
                        isTimeOut = true
                        Log.d("TimerFIn", "Timeout reached. No reading received.")
                        val savedUri = Uri.fromFile(photoFile)
                        uri = savedUri
                        isApi = "Local Reading"
                        mrRemark = isApi
                        if (reading == "") {
                            showReading(nrf)
                        } else {
                            showReading(reading)
                        }

                        binding.progressBar.visible(false)
//                        loadImageWithGlide(savedUri)
                    }
                }
            }.start()
        }

        val imageRequestBody = imageFile.asRequestBody("image/png".toMediaTypeOrNull())
        val requestBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("image", imageFile.name, imageRequestBody)
//            .addFormDataPart("consumerId" , "abc")
            .build()

        //working one
        val request = Request.Builder()
            .url("https://mdl.true-read.com")
            .post(requestBody)
            .build()


        Log.d("Upload", "Uploading file: ${imageFile.name} (${imageFile.length()} bytes)")

        client.newCall(request).enqueue(object : Callback {

            override fun onFailure(call: Call, e: IOException) {
                Log.e("Upload", "Upload failed: ${e.message}", e)
                ThreadUtils.runOnUiThread {

                }
            }

            override fun onResponse(call: Call, response: Response) {

                response.use {  // Safely manage response lifecycle
                    val responseBody = it.body?.string()  // 🔥 Read it once here

                    if (it.isSuccessful) {
                        Log.d("Upload", "Upload successful: $responseBody")
                        // to check if the timer is out then only do the
                        if (!isTimeOut) {
                            try {
                                val savedUri = Uri.fromFile(imageFile!!)
                                uri = savedUri
                                ThreadUtils.runOnUiThread {
                                    binding.ivKwh.setImageURI(savedUri)
//                                val jsonObject = JSONObject(responseBody)
                                    binding.progressBar.visible(false)
                                }

                                val jsonArray = JSONArray(responseBody)
                                val firstObj = jsonArray.getJSONObject(0)
                                val readiing = firstObj.getString("Reading")


                                readingEmitt = readiing
                                isApi = "API Reading"
                                mrRemark = isApi

                                if (readingEmitt == "No dials found") {
                                    readingEmitt = nrf
                                }

                                if (readingEmitt.isNotEmpty()) {
                                    timer?.cancel()
                                    ThreadUtils.runOnUiThread {
                                        showReading(readingEmitt)
                                        readingEmitt = removeDecimalFromReading(readingEmitt)
                                        binding.tvMeterStatus.background =
                                            ContextCompat.getDrawable(
                                                requireContext(),
                                                R.drawable.btn_background_green
                                            )
                                        binding.tvMeterStatus.text = getString(R.string.meter_found)
                                    }
                                }
                                Log.d("RPNSS", "Upload successful: $readiing")

//
                                ThreadUtils.runOnUiThread {
                                }

                                ThreadUtils.runOnUiThread {
                                    Toast.makeText(
                                        requireContext(),
                                        "Reading: $readiing",
                                        Toast.LENGTH_SHORT
                                    ).show()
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
                            Toast.makeText(
                                requireContext(),
                                "Upload failed: ${it.code}",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                }

            }
        })
    }

    private fun handleImageRotation(photoFile: File): Bitmap {
        val bitmap = BitmapFactory.decodeFile(photoFile.absolutePath)

        try {
            // Get EXIF data from the image file
            val exif = ExifInterface(photoFile.absolutePath)

            // Get the rotation angle
            val rotation = when (exif.getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_UNDEFINED
            )) {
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


}