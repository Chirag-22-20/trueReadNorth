package com.sujanix.truereadlink.ui.fragment

import android.animation.Animator
import android.annotation.SuppressLint
import android.app.AlertDialog
import android.app.Dialog
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.content.Intent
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
import android.view.inputmethod.InputMethodManager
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
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.core.widget.addTextChangedListener
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.navigation.fragment.navArgs
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.viewpager2.widget.ViewPager2
import com.amazonaws.mobile.auth.core.internal.util.ThreadUtils
import com.amazonaws.mobile.auth.core.internal.util.ThreadUtils.runOnUiThread
import com.bumptech.glide.Glide
import com.bumptech.glide.load.DataSource
import com.bumptech.glide.load.engine.GlideException
import com.bumptech.glide.request.RequestListener
import com.bumptech.glide.request.target.Target
import com.google.android.material.bottomsheet.BottomSheetDialog
//import com.sujanix.truereadlink.OCRModelExecutor
import com.sujanix.truereadlink.R
import com.sujanix.truereadlink.data.adapter.MenusAdapter
import com.sujanix.truereadlink.data.local.entity.Meter
import com.sujanix.truereadlink.data.model.CategoryData
import com.sujanix.truereadlink.databinding.AiConnectivityDialogBinding
import com.sujanix.truereadlink.databinding.CameraBottomSheetBinding
import com.sujanix.truereadlink.databinding.DialogMenusLayoutBinding
import com.sujanix.truereadlink.databinding.FragmentMdBinding
import com.sujanix.truereadlink.ui.activity.MainActivity
import com.sujanix.truereadlink.ui.viewmodel.MLExecutionViewModel
import com.sujanix.truereadlink.utils.ImageUtils
import com.sujanix.truereadlink.utils.SavedMeterImage
import com.sujanix.truereadlink.utils.changeColor
import com.sujanix.truereadlink.utils.copyImage
import com.sujanix.truereadlink.utils.hideKeyboard
import com.sujanix.truereadlink.utils.showDialog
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
 * A [Fragment] responsible for managing and executing meter reading operations for MD (Maximum Demand) meters.
 * This fragment includes functionalities for capturing and processing meter images, handling OCR operations,
 * and interacting with the user interface elements to display and manage meter readings.
 *
 * @property connDialog A [Dialog] used for showing connectivity-related animations and messages.
 * @property binding The binding instance for the fragment's layout.
 * @property viewModel The [MLExecutionViewModel] instance for managing meter reading data and processing.
 * @property status A string representing the current status of the fragment.
 * @property camera An optional [Camera] instance for capturing images.
 * @property flashMode The current flash mode of the [ImageCapture] instance.
 * @property preview The [PreviewView] used to display the camera preview.
 * @property imageCapture An optional [ImageCapture] instance for capturing images.
 * @property bitmap An optional [Bitmap] instance for storing the captured image.
 * @property inferenceThread A [CoroutineDispatcher] used for running inference operations on a separate thread.
 * @property mainScope A [MainScope] instance for managing coroutine scopes.
 * @property mutex A [Mutex] used to ensure thread-safe access to shared resources.
 * @property ocrModel An optional [OCRModelExecutor] instance for running OCR operations.
 * @property reading The current meter reading as a string.
 * @property readingType A string representing the type of meter reading (e.g., "MD").
 * @property uri An optional [Uri] representing the URI of the captured image.
 * @property photoFile An optional [File] representing the file where the captured image is saved.
 * @property outputDirectory A [File] representing the directory where output files are stored.
 * @property exception A string representing any exceptions related to the meter reading.
 * @property ocrStatus A string representing the status of OCR processing.
 * @property myAdapter The [MenusAdapter] instance for displaying menu items.
 * @property dialog The [BottomSheetDialog] instance used for showing various dialogs.
 * @property camDialog The [BottomSheetDialog] instance used for showing camera-related dialogs.
 * @property list A mutable list of [CategoryData] representing different categories of meter readings.
 * @property attempts The number of attempts made to process the meter reading.
 * @property readingTypeException A string representing exceptions related to the meter reading type.
 * @property isAnalogMeter A boolean flag indicating if the meter is an analog meter.
 */
@AndroidEntryPoint
class MdFragment: Fragment(R.layout.fragment_md), MenusAdapter.OnItemClickListener {

    private lateinit var connDialog: Dialog
    private lateinit var binding: FragmentMdBinding
    private val viewModel: MLExecutionViewModel by viewModels()
    private var status: String = "Ok"
    private var camera: Camera? = null
    private var flashMode = ImageCapture.FLASH_MODE_OFF
    lateinit var preview: PreviewView
    private var imageCapture: ImageCapture? = null
    private var bitmap: Bitmap? = null
    private var kwValue : Boolean = false
    private var kvaValue : Boolean = false
    private val inferenceThread = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private val mainScope = MainScope()
    private val mutex = Mutex()
    private var reading = ""
    private var readingType = "MD"
    private var uri: Uri? = null
    private var photoFile: File? = null
    private lateinit var outputDirectory: File
    private var exception = ""
    private var ocrStatus = ""
    private val File.size get() = if (!exists()) 0.0 else length().toDouble()
    private val File.sizeInKb get() = size / 1024
    private val File.sizeInMb get() = sizeInKb / 1024

    private val myAdapter = MenusAdapter(this)
    private lateinit var dialog : BottomSheetDialog
    private lateinit var camDialog : BottomSheetDialog
    private val list = mutableListOf<CategoryData>()
    private var attempts = 0
    private var isOflineMode = false
    private var readingTypeException = "Parameters Unavailable"
    private var isAnalogMeter: Boolean = false
    private var contractedLoad = "0"
    private var paramApiVal: String = ""
    private var paramValue = ""
    private var paramtimer: CountDownTimer? = null
    private val okHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    /**
     * Initializes the UI elements and sets up observers for meter data.
     * Configures camera and image capture functionalities, handles user input, and manages meter reading operations.
     *
     * @param view The root view of the fragment.
     * @param savedInstanceState A Bundle containing the saved state of the fragment.
     */
    @RequiresApi(Build.VERSION_CODES.O)
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        Log.d("KWH_FRAGMENT", "KWH Fragment viewCreated called")

        (requireActivity() as MainActivity).checkEngine()
        binding = FragmentMdBinding.bind(view)
        isOflineMode = !isInternetAvailable(requireContext())

        // instantiating the model instance in the start to avoid crash : ibshar
//        lifecycleScope.launch(Dispatchers.IO){
//            createModelExecutor()
//        }

        val args: MdFragmentArgs by navArgs()
        val allowManual = args.allowManual

        Log.d("FATAL", "onViewCreated: $allowManual")


        val exceptions = (activity as MainActivity).getExceptionList()
        val adapter = ArrayAdapter(requireContext(), R.layout.drop_down_item, exceptions)
        val viewPager = parentFragment?.view?.findViewById<ViewPager2>(R.id.viewpager)
        val extra = (activity as MainActivity).intent.extras
        val consumerNo = extra?.getString("CONSUMER_NO") ?: ""
        isAnalogMeter = MainActivity.isAnalogMeter(consumerNo)
        //Toast.makeText(requireContext(), extra?.getString("REQ_READING_VALUES"), Toast.LENGTH_SHORT).show()

        val reqValues = extra?.getStringArray("REQ_READING_VALUES")?.toList() ?: emptyList()
        contractedLoad = extra?.getDouble("CONTRACTED_LOAD").toString() ?: "0"
        kwValue = extra?.getString("CATEGORY") == "DS-I (D)" || extra?.getString("CATEGORY") == "DS-II (D)" || extra?.getString("CATEGORY") == "DS-III (D)"
        kvaValue = extra?.getString("CATEGORY") == "LTIS-I (D)" || extra?.getString("CATEGORY") == "NDS-I (D)" || extra?.getString("CATEGORY") == "IAS-II (D)" || extra?.getString("CATEGORY") == "NDS-II (D) (Upto 70 KW)" ||
                extra?.getString("CATEGORY") == "LTIS-II (D)" || extra?.getString("CATEGORY") == "PWW (D)"
        val title = when {
            kwValue -> "Maximum Demand (KW)"
            kvaValue -> "Maximum Demand (KVA)"
            reqValues.contains("KVA") -> "Maximum Demand (KVA)"
            reqValues.contains("KW") -> "Maximum Demand (KW)"
            else -> "Maximum Demand"
        }
        if(kvaValue){
            if(contractedLoad.toDouble() < 7.0) {
                showKVADialog()
            }
        }

        viewModel.tempGetMeter.observe(viewLifecycleOwner) { list ->
            val currentConsumerData = list.filter {
                it.consumerNo == consumerNo
            }
            val list = currentConsumerData.filter { it.isKwhOrMD == "MD" }
            val saved = list.lastOrNull()
            if(saved != null){
                uri = SavedMeterImage.resolve(requireContext(), saved.imageKwhOrMd)
                photoFile = uri?.path?.let(::File)
                binding.ivKwh.scaleType = ImageView.ScaleType.CENTER_CROP
                if (uri != null) binding.ivKwh.setImageURI(uri)
                binding.etReading.setText(saved.readingKwh)
                binding.ACTExceptions.setText(saved.exceptions)
                binding.etManualReading.setText(saved.manual)
                exception = binding.ACTExceptions.text.toString()
                binding.radioGroup.isChecked = uri != null && saved.kwhStatus == "Passed"
            }
        }
        (activity as MainActivity).supportActionBar?.title = title

        binding.apply {
            if(uri != null) btnRecapture.visibility = View.VISIBLE
            else radioGroup.isEnabled = false
            etManualReading.addTextChangedListener {
                tilManualReading.error = null
            }
            ACTExceptions.addTextChangedListener {
                tilAbnormalities.error = null
            }
            if (radioGroup.isChecked) {
                radioGroup.changeColor(requireContext())
                tilAbnormalities.visible(false)
                tilManualReading.visible(false)
            }
            radioGroup.setOnCheckedChangeListener { _, isChecked ->
                radioGroup.changeColor(requireContext())
//                ACTExceptions.text?.clear()
                if (!isChecked) {
                    tilAbnormalities.visible(true)
                    tilManualReading.visible(true)
                    radioGroup.isEnabled = false
                }else{
                    tilAbnormalities.visible(false)
                    tilManualReading.visible(false)
                }
            }

            // Route correction taps to the editable manual reading while
            // preserving the original OCR/model value above.
            binding.etReading.isEnabled = true
            binding.etReading.isFocusable = false
            binding.etReading.setOnClickListener {
                binding.radioGroup.isChecked = false
                binding.tilAbnormalities.visible(true)
                binding.tilManualReading.visible(true)
                binding.etManualReading.post {
                    binding.etManualReading.requestFocus()
                    binding.etManualReading.setSelection(binding.etManualReading.text?.length ?: 0)
                    (requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager)
                        ?.showSoftInput(binding.etManualReading, InputMethodManager.SHOW_IMPLICIT)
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

                override fun onTextChanged(p0: CharSequence?, p1: Int, p2: Int, p3: Int) {
                }

                override fun afterTextChanged(p0: Editable?) {
                    exception = "Incorrect Reading"
                    ACTExceptions.setText(exception)
                }

            })
            etManualReading.setOnFocusChangeListener { view, focus ->
                if (!focus) view.hideKeyboard()
            }
            btnMdNext.setOnClickListener {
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
                            manual = reading,
                            isKwhOrMD = "MD",
                            isOflineMode = isOflineMode,
                            consumerNo = consumerNo

                        )
                        persistReadingAndReturn(meter)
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
                                    manual = etManualReading.text.toString().trim(),
                                    isKwhOrMD = "MD",
                                    isOflineMode = isOflineMode,
                                    consumerNo = consumerNo
                                )
//                                viewModel.insertMdData(
//                                    consumerNo, kwhStatus, uri.toString(), etReading.text.toString().trim(), etManualReading.text.toString().trim(), exception, readingTypeException
//                                )
                                persistReadingAndReturn(meter)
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

            outputDirectory = (activity as MainActivity).getOutputDirectory()
//            status = radioGroup.checkedRadioButtonId.toString()

            ivKwh.setOnClickListener {
                if(uri == null) showBottomSheet()
                btnRecapture.visibility = View.VISIBLE
            }
            btnRecapture.setOnClickListener {

                bitmap = null
                binding.ivKwh.setImageDrawable(resources.getDrawable(R.drawable.addimage))
                binding.etReading.setText("")
                showBottomSheet()
//                try {
//                    photoFile!!.delete()
//                }catch (e: Exception){
//                    e.printStackTrace()
//                }
                etManualReading.text?.clear()
                radioGroup.isEnabled = true
                it.isEnabled = false
            }
        }
    }

    private fun showKVADialog() {
        // get your prefs
        val prefs = requireContext()
            .getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        // clear any old answer so default is null
        prefs.edit().remove("meter_kva").apply()

        val items = arrayOf(
            "KVA is Available",
            "KVA is not Available"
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
                    0 -> editor.putString("meter_kva", "KVA")
                    1 -> editor.putString("meter_kva", "KVANOT")
//                    2 -> editor.putString("meter_kvah", "BOTHKVAHKVA")
                    // if still -1 you’ve effectively left it null
                }
                editor.apply()
                dlg.dismiss()
            }
//            .setNegativeButton("Cancel") { dlg, _ ->
//                // leave it null
//                dlg.dismiss()
//            }
            .setCancelable(false)
            .show()
    }

    /**
     * Initializes the camera and binds the necessary use cases for preview, image capture, and analysis.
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
     * Captures a photo using the [ImageCapture] instance and saves it to the output directory.
     * Displays a dialog for AI connectivity and processes the captured image.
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

                    val imageUri = FileProvider.getUriForFile(
                        requireContext(),
                        "${requireContext().packageName}.fileprovider",
                        jpegFile
                    )
                    requireContext().grantUriPermission(
                        "com.sujanix.trueread.engine",
                        imageUri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                    (requireActivity() as MainActivity).sendImageToEngine(
                        imageUri.toString()
                    ) { result ->
                        Log.d("ENGINE_RESULT", "======================")
                        Log.d("ENGINE_RESULT", "ENGINE RETURNED: $result")
                        Log.d("ENGINE_RESULT", "======================")

                        val response = com.sujanix.truereadlink.service.EngineReadingResponse.parse(result)
                        val readingFromEngine = response?.takeIf { it.hasReading }?.reading ?: nrf
                        Log.d("ENGINE_RESULT", "Parsed response=$response")
                        paramValue = response?.parameter.orEmpty()
                        exception = if (response?.spoof == true) "Image Spoofed" else ""
                        requireActivity().runOnUiThread {
                            if (!isAdded || binding == null)
                            { return@runOnUiThread }

                            binding.ParameterTxT.visibility = View.VISIBLE
                            binding.param.visibility = View.VISIBLE
                            binding.ParameterTxT.text = paramValue.uppercase()
                            showReading(readingFromEngine.toString())
                        } // Your existing UI code goes here // using: // // meterStatus // exception // engineReading }
//                        exceptionTemp = exception
                    }
                    camera?.cameraControl?.enableTorch(false)
                    camDialog.dismiss()
                    uri = savedUri
                    Log.d("fileSize", "$uri")
                    Log.d("ModelImage", "${outputFileResults.savedUri}")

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
     * Loads an image from the specified [Uri] using Glide and displays it in the [ImageView].
     * Also triggers OCR processing and saves the bitmap to a file.
     *
     * @param savedUri The URI of the saved image.
     */
    private fun loadImageWithGlide(savedUri: Uri?) {

        Glide.with(this@MdFragment)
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
                    binding.ivKwh.setImageBitmap(bitmap)
//                    runOcr()
                    binding.progressBar.visible(true)
                    FileOutputStream(photoFile).use { fos ->
                        bitmap?.compress(Bitmap.CompressFormat.PNG, 100, fos)
                    }
                    binding.radioGroup.isClickable = true
//                     val rotation = abs(ImageUtils.getRotationCompensation(requireActivity()) - 90)
//                     Log.d("FATAL", "imageSaved: $rotation ")
//                     bitmap = bitmap.rotate(rotation.toFloat())
//                     ivKwh.setImageBitmap(bitmap)

                    return true
                }
            }).into(binding.ivKwh)
    }

    /**
     * Copies the captured image to the cache directory and returns the cache file.
     *
     * @return The cache file containing the copied image.
     */
    private fun copyNsaveImageInCache(): File {
        val cacheFile = File(requireContext().cacheDir, "photoFileName.png")
        photoFile?.copyImage(cacheFile)
        Log.d("FATAL", "getReadingType: $cacheFile")
        return cacheFile
    }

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

    /**
     * Shows a dialog for AI connectivity and processes the image after the animation completes.
     *
     * @param cacheFile The file containing the image to be processed.
     */
    private fun showAiConnectivityDialog(cacheFile: File) {
        connDialog = Dialog(requireContext())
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
//                    getReadingType(cacheFile)
//                    getBarCodeData(cacheFile)
                    connDialog.dismiss()

                }

                override fun onAnimationCancel(p0: Animator) {}

                override fun onAnimationRepeat(p0: Animator) {}
            }
        )
    }

    /**
     * Runs OCR on the current bitmap using the [ocrModel] and updates the UI with the results.
     */
//    private fun runOcr() {
//
//        // commented to avoid the crash
//
////        mainScope.async(inferenceThread) { createModelExecutor() }
//
//        mainScope.async(inferenceThread) {
//            mutex.withLock {
//                if (ocrModel != null) {
//                    Log.d("ModelImage", "sdfasdfadf")
//                    bitmap = bitmap?.copy(Bitmap.Config.ARGB_8888, true)
//
////                    bitmap = Bitmap.createScaledBitmap(bitmap, 320, 320, true)
//
//                    viewModel.onApplyModel(requireContext(), bitmap!!, ocrModel, inferenceThread)
//                    //ocrModel!!.execute(bitmap)
//
//                } else {
//                    Log.d(
//                        MainActivity.TAG,
//                        "Skipping running OCR since the ocrModel has not been properly initialized ..."
//                    )
//                }
//            }
//        }
//    }

    /**
     * Shows the bottom sheet dialog for camera controls and starts the camera if permissions are granted.
     */
    @RequiresApi(Build.VERSION_CODES.O)
    private fun showBottomSheet(){
        val bottomSheetBinding = CameraBottomSheetBinding.inflate(layoutInflater)
        preview = bottomSheetBinding.viewPreview
        camDialog = BottomSheetDialog(requireContext(), R.style.BottomSheetDialogTheme)
        camDialog.behavior.maxHeight = 3000
        camDialog.behavior.peekHeight = 3000
        camDialog.behavior.isDraggable = false
        camDialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        camDialog.setCancelable(true)
        val window = camDialog.window
        window!!.setBackgroundDrawable(ColorDrawable(ContextCompat.getColor(requireActivity() ,  R.color.GRAYCOLOR)))
        window.attributes.windowAnimations = R.style.DialogAnimation
        window.setGravity(Gravity.BOTTOM)
        camDialog.setContentView(bottomSheetBinding.root)
        startCamera()

//        if((activity as MainActivity).allPermissionsGranted()){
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
                    camera?.cameraControl!!.setLinearZoom(p1/100.toFloat())
                }
                override fun onStartTrackingTouch(p0: SeekBar?) { }
                override fun onStopTrackingTouch(p0: SeekBar?) { }
            })
            ivCamera.setOnClickListener {
                takePhoto()
//                dialog.dismiss()

            }
            btnFlash.setOnClickListener {
                when(flashMode) {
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
//        lifecycleScope.launchWhenStarted {
//            viewModel.resultingBitmap.take(1).collectLatest { resultImage ->
//                camDialog.dismiss()
//                binding.btnRecapture.isEnabled = true
//                binding.progressBar.visible(false)
//                if (resultImage != null) {
//                    //btnOk.isEnabled = true
//                    if(isAnalogMeter) {
//                        MainActivity.getAnalogReading(
//                            photoFile!!,
//                            connDialog
//                        ){ reading ->
//                            showReading(reading)
//                        }
//                    }
//                    bottomSheetBinding.progressBar.visibility = View.INVISIBLE
////                    showOcrExceptionBtmDialog()
//                    if (resultImage.reading != null) {
////                        if(ocrModel?.classifyImage(bitmap!!)!!) {
////                            reading = "${resultImage.reading}"
////                            reading = if (reading.length > 3) {
////                                reading.slice(0 until 2) + "." + reading.slice(2 until reading.length)
////                            } else {
////                                reading.slice(0 until 1) + "." + reading.slice(1 until reading.length)
////                            }
////                            radioGroup.isEnabled = true
////                        } else {
////                            Log.d("FATAL", "showBottomSheet: wtf")
////                            reading = nrf
////                            binding.radioGroup.isChecked = false
////                            radioGroup.isEnabled = false
////                        }
//                        reading = "${resultImage.reading}"
//                        reading = if (reading.length > 3) {
//                            reading.slice(0 until 2) + "." + reading.slice(2 until reading.length)
//                        } else {
//                            reading.slice(0 until 1) + "." + reading.slice(1 until reading.length)
//                        }
//                        try {
//                            reading = BigDecimal(reading)
//                                .setScale(2, RoundingMode.DOWN)
//                                .toPlainString()
//                        } catch (e: NumberFormatException) {
//                            e.printStackTrace()
//                            reading = ""
//                        }
//
//                        binding.radioGroup.isEnabled = true
//                    } else {
//                        reading = nrf
////                        if(!isAnalogMeter) {
////                            binding.radioGroup.isChecked = false
////                            radioGroup.isEnabled = false
////                        }
//                    }
//                } else {
//                    Log.d("MAIN ACTIVITY", "result image is null")
//                    Toast.makeText(
//                        requireContext(),
//                        "Error: Unable to connect to AI-model",
//                        Toast.LENGTH_SHORT
//                    ).show()
//                    reading = nrf
//                }
//                binding.progressBar.visible(false)
//                binding.btnMdNext.isEnabled = true
//                if(!isAnalogMeter) {
//                    showReading(reading)
//                }
//            }
//        }
    }

    /**
     * Displays the reading value in the UI.
     *
     * @param reading The reading value to display.
     */
    private fun showReading(readng: String){
        reading = readng
//        binding.etReading.setText(reading)


        if (reading != "Not Found") {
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
                var value = BigDecimal(reading)

                while (value > BigDecimal.ONE) {
                    value = value.divide(BigDecimal.TEN)
                }

                reading = value.toPlainString()
            } catch (e: Exception) {
                e.printStackTrace()
            }
            binding.etReading.setText(reading)
            binding.apply {
                radioGroup.isEnabled = true
                etReading.typeface = resources.getFont(R.font.digital_bold)
                etReading.setTextColor(resources.getColor(R.color.green_400))
                etReading.textSize = 35F
                etManualReading.setText(reading)
                binding.btnMdNext.isEnabled = true
                binding.progressBar.visible(false)
            }
        } else {
            binding.apply {
                radioGroup.isChecked = false
                radioGroup.isEnabled = false
                binding.btnMdNext.isEnabled = true
                binding.progressBar.visible(false)
                etReading.typeface = resources.getFont(R.font.montserrat_semibold)
                tvOcrReadingTxt.boxStrokeColor = Color.RED
                etReading.setTextColor(Color.RED)
                etReading.textSize = 18F
                binding.etReading.setText(reading)
            }
        }
    }

    /**
     * Creates and initializes the OCR model executor.
     */
//    private suspend fun createModelExecutor() {
//        mutex.withLock {
//            if (ocrModel != null) {
//                ocrModel!!.close()
//                ocrModel = null
//            }
//            try {
////                ocrModel = OCRModelExecutor(this)
//                ocrModel = OCRModelExecutor(requireContext())
//                Log.d("Model ", "Model Instance created")
//            } catch (e: Exception) {
//                Log.e(MainActivity.TAG, "Fail to create OCRModelExecutor: ${e.message}")
//            }
//        }
//    }

    /**
     * Shows a dialog for OCR exceptions.
     */
    private fun showOcrExceptionBtmDialog(){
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
     * Populates the list with exception categories.
     */
    private fun dataList(){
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
     * Gets the reading type from the OCR model.
     *
     * @param originalPhoto The file of the original photo.
     */
//    fun getReadingType(originalPhoto: File) {
//
//        try{
//            ocrModel?.recognizeType(bitmap!!, originalPhoto.path){ text, _ ->
//
//                binding.btnMdNext.isEnabled = true
//                try{
//                    activity?.deleteFile(originalPhoto.name)
//                } catch (e: IOException) { e.printStackTrace() }
//
//                val isMDPresent = text.contains("MD")
//                val isPFPresent = text.contains("PF")
//                readingTypeException = if (readingType == "MD" && isMDPresent) {
////                    showParameterUi()
//                    binding.apply {
//                        tvReadingTypeTxt.visible(true)
//                        tvReadingType.visible(true)
//                        tvReadingType.text = readingType
//                    }
//
//                    ""
//                } else if (readingType == "MD" && isPFPresent) {
//                    val alertBuilder = AlertDialog.Builder(context)
//                    alertBuilder.setTitle(getString(R.string.parameters_mismatch))
////                        .setMessage("Parameter expected $readingType but found ${it.toList()[0]}")
//                        .setMessage("दर्ज किया गया पैरामीटर आवश्यक पैरामीटर $readingType से मेल नहीं खाता. कृपया समीक्षा करें और आगे बढ़ने के लिए सही पैरामीटर दर्ज करें।")
//                        .setCancelable(false)
//                        .setPositiveButton("Ok", null)
//                        .show()
//                    "Parameters Mismatch"
//                } else {
//                    "Parameters Unavailable"
//                }
//            }
//        } catch (e: Exception){
//            binding.progressBar.visible(false)
//            binding.btnMdNext.isEnabled = true
//            e.printStackTrace()
//            readingTypeException = "Parameters Unavailable"
//        }
//    }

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
        Log.d("KWH_FRAGMENT", "KWH Fragment viewCreated called")

        (requireActivity() as MainActivity).checkEngine()
        val activity = activity as MainActivity
        activity.apply {
            checkDateTimeAutomatic()
            checkInternetConnectivity()
        }
    }

    private fun persistReadingAndReturn(meter: Meter) {
        binding.btnMdNext.isEnabled = false
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                viewModel.saveTempMeter(meter)
                if (isAdded) findNavController().navigateUp()
            } catch (error: Exception) {
                Log.e("MdFragment", "Failed to persist MD reading", error)
                if (isAdded) {
                    binding.btnMdNext.isEnabled = true
                    Toast.makeText(requireContext(), "Could not save reading locally", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun isInternetAvailable(context: Context): Boolean {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        camera = null
        imageCapture = null
        bitmap = null
        paramtimer?.cancel()
        paramtimer = null
    }
}
