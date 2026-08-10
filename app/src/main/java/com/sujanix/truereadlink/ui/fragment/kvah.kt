package com.sujanix.truereadlink.ui.fragment

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.app.Dialog
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.drawable.ColorDrawable
import android.media.ExifInterface
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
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
import androidx.fragment.app.Fragment
import android.view.LayoutInflater
import android.view.Surface
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.ImageView
import android.widget.SeekBar
import android.widget.Toast
import androidx.annotation.RequiresApi
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.MeteringPoint
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceOrientedMeteringPointFactory
import androidx.camera.core.UseCaseGroup
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.core.widget.addTextChangedListener
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.amazonaws.mobile.auth.core.internal.util.ThreadUtils
import com.amazonaws.mobile.auth.core.internal.util.ThreadUtils.runOnUiThread
import com.bumptech.glide.Glide
import com.bumptech.glide.load.DataSource
import com.bumptech.glide.load.engine.GlideException
import com.bumptech.glide.request.RequestListener
import com.bumptech.glide.request.target.Target
import com.google.android.material.bottomsheet.BottomSheetDialog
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
import com.sujanix.truereadlink.data.repository.UserRepository
import com.sujanix.truereadlink.databinding.CameraBottomSheetBinding
import com.sujanix.truereadlink.databinding.FragmentKvahBinding
import com.sujanix.truereadlink.databinding.FragmentKwhBinding
import com.sujanix.truereadlink.ui.activity.MainActivity
import com.sujanix.truereadlink.ui.fragment.KwhFragment
import com.sujanix.truereadlink.ui.viewmodel.MLExecutionViewModel
import com.sujanix.truereadlink.utils.ImageUtils
import com.sujanix.truereadlink.utils.ImageUtils.Companion.toBitmap
import com.sujanix.truereadlink.utils.changeColor
import com.sujanix.truereadlink.utils.copyImage
import com.sujanix.truereadlink.utils.hideKeyboard
import com.sujanix.truereadlink.utils.showDialog
import com.sujanix.truereadlink.utils.visible
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.asCoroutineDispatcher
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
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlin.collections.contains
import kotlin.getValue

// TODO: Rename parameter arguments, choose names that match
// the fragment initialization parameters, e.g. ARG_ITEM_NUMBER
private const val ARG_PARAM1 = "param1"
private const val ARG_PARAM2 = "param2"
private const val nrf = "Not Found"

/**
 * A simple [Fragment] subclass.
 * Use the [kvah.newInstance] factory method to
 * create an instance of this fragment.
 */
@AndroidEntryPoint
class kvah : Fragment(R.layout.fragment_kvah), MenusAdapter.OnItemClickListener {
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
    private var _binding: FragmentKvahBinding? = null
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
    private var paramApiVal: String = ""
    private var paramValue = ""
    private var paramtimer: CountDownTimer? = null
    private var contractedLoad = "0"
    private var pastReadingStatus: Boolean? = null
    private var ltisPresent = false
    private var spoofTrigger = false
    private var originalImageTrigger = false
    private var uploadTimer: CountDownTimer? = null
    private var consumerNo = ""
    private var mrId = ""
    private var exceptionTemp = ""
    private var spoof: Boolean = false
    private var isOflineMode : Boolean = false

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

    private val okHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        Log.e("KVAH", "onViewCreated called")
        _binding = FragmentKvahBinding.bind(view)

        lifecycleScope.launch(Dispatchers.IO) {
            createModelExecutor()
        }


        if(!isInternetAvailable(requireContext())) isOflineMode = true

        val extra = (activity as MainActivity).intent.extras
        isSBPDCL = extra?.getString("BOARD_CODE") == "SBPDCL"
        readingType = extra?.getString("SCAN_TYPE") ?: ""
        val isReadingKvah = extra?.getStringArray("REQ_READING_VALUES")?.contains("KVAH")

        // ibshar added
        val readings = extra?.getStringArray("REQ_READING_VALUES")?.toList() ?: emptyList()
        val isReadingKwhAndKvah = readings.contains("KVAH")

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
        checkTrigger()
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
        Log.i("CONTRACTLOAD!!@", contractedLoad)
        if((contractedLoad.toDouble() < 7.0)) {
            showKVAHDialog()
        }

        binding.btnNext.isEnabled = false

        viewModel.tempGetMeter.observe(viewLifecycleOwner) { list ->

            val currentConsumerData = list.filter {
                it.consumerNo == consumerNo
            }
            val count = 1
            if (count == 0) {
                val kwhList = currentConsumerData.filter { it.isKwhOrMD == "KWH" || it.isKwhOrMD == "KVAH" }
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

                    lifecycleScope.launch(Dispatchers.IO) {

                        val file = File(uri!!.path!!)

                        Log.e("UPLOAD", "path=${file.absolutePath}")
                        Log.e("UPLOAD", "exists=${file.exists()}")
                        uploadImageToApii(file)
                    }
                    viewModel.pastStatusResponse.observe(viewLifecycleOwner) {
                        when (it) {
                            is Resource.Success -> {
                                pastReadingStatus = it.value.status == "Passed"
//                    pastReadingStatus = true
                                Log.i("PASTSTATUS101", "STAUS: $pastReadingStatus")
                                if (pastReadingStatus == true) {
                                    binding.apply {
                                        btnNext.isEnabled = true
                                        btnNext.isClickable = true

                                        Log.i("PASTSTATUS", pastReadingStatus.toString())
                                        if (pastReadingStatus == false) {
                                            if (!isOflineMode) {
                                                radioGroup.isEnabled = true
                                                radioGroup.isClickable = true
                                                radioGroup.changeColor(requireContext())
                                            }
                                        } else {
                                            radioGroup.isEnabled = false
                                            radioGroup.isClickable = false
                                        }
                                    }
                                } else {
                                    Log.i("PASTSTATUS101", "STAUS: $pastReadingStatus")
                                    binding.apply {
                                        btnNext.isEnabled = true
                                        btnNext.isClickable = true

                                        Log.i("PASTSTATUS", pastReadingStatus.toString())
                                        if (pastReadingStatus == false) {
                                            if(!isOflineMode) {
                                                radioGroup.isEnabled = true
                                                radioGroup.isClickable = true
                                                radioGroup.changeColor(requireContext())
                                            }
                                        } else {
                                            radioGroup.isEnabled = false
                                            radioGroup.isClickable = false
                                        }
                                    }
                                }
                            }

                            else -> {
                                //pastReadingStatus = null
                            }
                        }
                    }

                    isOflineMode = false
                }



            }




        }

        binding.apply {

            radioGroup.changeColor(requireContext())

            tvCategory.text = extra?.getString("CATEGORY")

//            if(readingArrLength!!>2){
//                tvOcrReadingTxt.hint = getString(R.string.kwh_ocr_reading)
//                (activity as MainActivity).supportActionBar?.title = "Kwh & Kvah Reading"
//            }
//            else{
//                if (isReadingKwh == true) {
//                    tvOcrReadingTxt.hint = getString(R.string.kwh_ocr_reading)
//                    (activity as MainActivity).supportActionBar?.title = getString(R.string.kwh_reading)
//                } else {
//                    tvOcrReadingTxt.hint = getString(R.string.kvah_ocr_reading)
//                    (activity as MainActivity).supportActionBar?.title = getString(R.string.kvah_reading)
//                }
//            }
            // code before changes
//            if (isReadingKwh == true) {
//                tvOcrReadingTxt.hint = getString(R.string.kwh_ocr_reading)
//                (activity as MainActivity).supportActionBar?.title = getString(R.string.kwh_reading)
//            } else {
//                tvOcrReadingTxt.hint = getString(R.string.kvah_ocr_reading)
//                (activity as MainActivity).supportActionBar?.title = getString(R.string.kvah_reading)
//            }

            if (isReadingKwhAndKvah) {
                val count = 1
                if (count == 1) {
                    tvOcrReadingTxt.hint = "KVAH OCR Reading"
                } else {
                    tvOcrReadingTxt.hint = getString(R.string.kwh_ocr_reading)
                }
                (activity as MainActivity).supportActionBar?.title = "Kvah"
            } else {
                if (isReadingKvah == true) {
                    tvOcrReadingTxt.hint = getString(R.string.kvah_ocr_reading)
                    (activity as MainActivity).supportActionBar?.title =
                        getString(R.string.kvah_reading)
                } else {
                    tvOcrReadingTxt.hint = getString(R.string.kwh_ocr_reading)
                    (activity as MainActivity).supportActionBar?.title =
                        getString(R.string.kwh_reading)
                }

            }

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

                if(reading == "Not Found" || reading.isNullOrEmpty()){
                    Toast.makeText(requireContext(), "Meter Not Found", Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
                Log.d("FATAL", "onViewCreated: $exception")
                val kwhStatus = if (radioGroup.isChecked) "Passed" else "Failed"

                if (isReadingKwhAndKvah) {
                    val nextButtonClicks = 1
                    if (nextButtonClicks == 0) {

                        if (uri != null) {
                            if (kwhStatus == "Passed") {

                                // older one working
//                                val meter = Meter(
//                                    meterStatus = meterStatus,
//                                    imageKwhOrMd = uri.toString(),
//                                    evOk = readingTypeException,
//                                    readingKwh = reading,
//                                    kwhStatus = kwhStatus,
//                                    exceptions = exception,
//                                    manual = reading,
//                                    isKwhOrMD = "KWH",
//                                    remark = mrRemark,
//                                    abnormalities = exceptionTemp
//                                )
//                                Log.d("DbData" , meter.toString())
//                                viewModel.tempMeterInsert(meter)

                                if (readingEmitt.isEmpty()) {
                                    Log.d("CHECKING", "local")
                                    val meter = Meter(
                                        meterStatus = meterStatus,
                                        imageKwhOrMd = uri.toString(),
                                        evOk = readingTypeException,
                                        readingKwh = reading,
                                        kwhStatus = kwhStatus,
                                        exceptions = exception,
                                        manual = reading,
                                        isKwhOrMD = "KWH",
                                        remark = mrRemark,
                                        abnormalities = exceptionTemp,
                                        isSpoof = spoof,
                                        isOflineMode = isOflineMode,
                                        consumerNo = consumerNo

                                    )
                                    viewModel.tempMeterInsert(meter)
                                } else if (readingEmitt.isNotEmpty()) {
                                    Log.d("CHECKING", "Apii")
                                    val meter = Meter(
                                        meterStatus = meterStatus,
                                        imageKwhOrMd = uri.toString(),
                                        evOk = readingTypeException,
                                        readingKwh = readingEmitt,
                                        kwhStatus = kwhStatus,
                                        exceptions = exception,
                                        manual = readingEmitt,
                                        isKwhOrMD = "KWH",
                                        remark = mrRemark,
                                        abnormalities = exceptionTemp,
                                        isSpoof = spoof,
                                        isOflineMode = isOflineMode,
                                        consumerNo = consumerNo
                                    )
                                    viewModel.tempMeterInsert(meter)
                                }

                                saveClickCountToPrefs(1)
                                findNavController().popBackStack()
                                findNavController().navigate(R.id.kwhFragment)

                            } else {
//                        if(exception != ""){
                                if (etManualReading.text.toString().trim() != "") {
//                                    var ocrReading = reading
                                    var ocrReading = ""
                                    if (readingEmitt.isEmpty()) {
                                        ocrReading = reading
                                    }
                                    if (readingEmitt.isNotEmpty()) {
                                        ocrReading = readingEmitt
                                    }
                                    var manReading = etManualReading.text.toString().trim()
                                    var ocrStatus = kwhStatus
                                    var excep = exception


                                    // used for the edgeCases

//                            val edgeCase = ImageUtils.checkReading(
//                                reading,
//                                etManualReading.text.toString().trim()
//                            )
//                            when (edgeCase) {
//                                "diff" -> {
//                                    ocrReading = reading
//                                    manReading = etManualReading.text.toString().trim()
//                                    ocrStatus = kwhStatus
//                                    excep = exception
//                                }
//                                "1_val_miss", "1_val_diff", "subs" -> {
//                                    ocrReading = etManualReading.text.toString().trim()
//                                    manReading = etManualReading.text.toString().trim()
//                                    ocrStatus = "Passed"
//                                    excep = ""
//                                    updatedBy = "truereadlink_app,$reading,$kwhStatus,$exception"
//                                }
//                            }


//                            viewModel.insertReadingData(consumerNo, ocrStatus, uri.toString(), ocrReading, manReading, excep, readingTypeException, meterStatus, "$mrRemark  $pastReadingStatus ")
                                    val meter = Meter(
                                        meterStatus = meterStatus,
                                        imageKwhOrMd = uri.toString(),
                                        evOk = readingTypeException,
                                        readingKwh = ocrReading,
                                        kwhStatus = ocrStatus,
                                        exceptions = excep,
                                        manual = manReading,
                                        isKwhOrMD = "KWH",
                                        remark = mrRemark,
                                        abnormalities = exceptionTemp,
                                        readingType = updatedBy,
                                        isSpoof = spoof,
                                        isOflineMode = isOflineMode,
                                        consumerNo = consumerNo
                                    )
                                    viewModel.tempMeterInsert(meter)
//                            findNavController().navigate(
//                                KwhFragmentDirections.actionKwhFragmentToMdFragment(
//                                    allowManual
//                                )
//                            )
//                                    findNavController().navigateUp()

                                    saveClickCountToPrefs(1)
                                    findNavController().popBackStack()
                                    findNavController().navigate(R.id.kwhFragment)

                                } else tilManualReading.error =
                                    getString(R.string.enter_manual_reading)                             //showDialog( message = "Please enter reading manually.", context = requireContext())
//                        } else tilAbnormalities.error = "Select Exception."            //showDialog(message = "Please select exception and enter reading manually.", context = requireContext())
                            }
                        } else showDialog(
                            message = getString(R.string.meter_image_to_proceed),
                            context = requireContext()
                        )

                    } else if (nextButtonClicks == 1) {
                        if (uri != null) {
                            if (kwhStatus == "Passed") {

                                // older one commented

//                                val meter = Meter(
//                                    meterStatus = meterStatus,
//                                    imageKwhOrMd = uri.toString(),
//                                    evOk = readingTypeException,
//                                    readingKwh = reading,
//                                    kwhStatus = kwhStatus,
//                                    exceptions = exception,
//                                    manual = reading,
//                                    isKwhOrMD = "KVAH",
//                                    remark = mrRemark,
//                                    abnormalities = exceptionTemp
//                                )
//                                Log.d("DbDataKVAH" , meter.toString())
//                                viewModel.tempMeterInsert(meter)

                                if (readingEmitt.isEmpty()) {
                                    val meter = Meter(
                                        meterStatus = meterStatus,
                                        imageKwhOrMd = uri.toString(),
                                        evOk = readingTypeException,
                                        readingKwh = reading,
                                        kwhStatus = kwhStatus,
                                        exceptions = exception,
                                        manual = reading,
                                        isKwhOrMD = "KVAH",
                                        remark = mrRemark,
                                        abnormalities = exceptionTemp,
                                        isSpoof = spoof,
                                        isOflineMode = isOflineMode,
                                        consumerNo = consumerNo
                                    )
                                    viewModel.tempMeterInsert(meter)

                                } else {
                                    val meter = Meter(
                                        meterStatus = meterStatus,
                                        imageKwhOrMd = uri.toString(),
                                        evOk = readingTypeException,
                                        readingKwh = readingEmitt,
                                        kwhStatus = kwhStatus,
                                        exceptions = exception,
                                        manual = readingEmitt,
                                        isKwhOrMD = "KVAH",
                                        remark = mrRemark,
                                        abnormalities = exceptionTemp,
                                        isSpoof = spoof,
                                        isOflineMode = isOflineMode,
                                        consumerNo = consumerNo
                                    )
                                    viewModel.tempMeterInsert(meter)

                                }

                                resetClickCountInPrefs()
                                findNavController().navigateUp()
                            } else {
//                        if(exception != ""){
                                if (etManualReading.text.toString().trim() != "") {

//                                    var ocrReading = reading
                                    var ocrReading = ""
                                    if (readingEmitt.isEmpty()) {
                                        ocrReading = reading
                                    }
                                    if (readingEmitt.isNotEmpty()) {
                                        ocrReading = readingEmitt
                                    }
                                    var manReading = etManualReading.text.toString().trim()
                                    var ocrStatus = kwhStatus
                                    var excep = exception


                                    // used for the edgeCases

//                            val edgeCase = ImageUtils.checkReading(
//                                reading,
//                                etManualReading.text.toString().trim()
//                            )
//                            when (edgeCase) {
//                                "diff" -> {
//                                    ocrReading = reading
//                                    manReading = etManualReading.text.toString().trim()
//                                    ocrStatus = kwhStatus
//                                    excep = exception
//                                }
//                                "1_val_miss", "1_val_diff", "subs" -> {
//                                    ocrReading = etManualReading.text.toString().trim()
//                                    manReading = etManualReading.text.toString().trim()
//                                    ocrStatus = "Passed"
//                                    excep = ""
//                                    updatedBy = "truereadlink_app,$reading,$kwhStatus,$exception"
//                                }
//                            }


//                            viewModel.insertReadingData(consumerNo, ocrStatus, uri.toString(), ocrReading, manReading, excep, readingTypeException, meterStatus, "$mrRemark  $pastReadingStatus ")
                                    val meter = Meter(
                                        meterStatus = meterStatus,
                                        imageKwhOrMd = uri.toString(),
                                        evOk = readingTypeException,
                                        readingKwh = ocrReading,
                                        kwhStatus = ocrStatus,
                                        exceptions = excep,
                                        manual = manReading,
                                        isKwhOrMD = "KVAH",
                                        remark = mrRemark,
                                        abnormalities = exceptionTemp,
                                        readingType = updatedBy,
                                        isSpoof = spoof,
                                        isOflineMode = isOflineMode,
                                        consumerNo = consumerNo
                                    )
                                    viewModel.tempMeterInsert(meter)
//                            findNavController().navigate(
//                                KwhFragmentDirections.actionKwhFragmentToMdFragment(
//                                    allowManual
//                                )
//                            )
                                    resetClickCountInPrefs()
                                    findNavController().navigateUp()
                                } else tilManualReading.error =
                                    getString(R.string.enter_manual_reading)                             //showDialog( message = "Please enter reading manually.", context = requireContext())
//                        } else tilAbnormalities.error = "Select Exception."            //showDialog(message = "Please select exception and enter reading manually.", context = requireContext())
                            }
                        } else showDialog(
                            message = getString(R.string.meter_image_to_proceed),
                            context = requireContext()
                        )
                    }

                } else {
                    if (uri != null) {
                        if (kwhStatus == "Passed") {

                            // older one commented
//                            val meter = Meter(
//                                meterStatus = meterStatus,
//                                imageKwhOrMd = uri.toString(),
//                                evOk = readingTypeException,
//                                readingKwh = reading,
//                                kwhStatus = kwhStatus,
//                                exceptions = exception,
//                                manual = reading,
//                                isKwhOrMD = "KWH",
//                                remark = mrRemark,
//                                abnormalities = exceptionTemp
//                            )
//                            Log.d("DbData" , meter.toString())
//                            viewModel.tempMeterInsert(meter)

                            if (readingEmitt.isEmpty()) {
                                Log.d("CHECKING", "local")
                                val meter = Meter(
                                    meterStatus = meterStatus,
                                    imageKwhOrMd = uri.toString(),
                                    evOk = readingTypeException,
                                    readingKwh = reading,
                                    kwhStatus = kwhStatus,
                                    exceptions = exception,
                                    manual = reading,
                                    isKwhOrMD = "KWH",
                                    remark = mrRemark,
                                    abnormalities = exceptionTemp,
                                    isSpoof = spoof,
                                    isOflineMode = isOflineMode,
                                    consumerNo = consumerNo
                                )
                                viewModel.tempMeterInsert(meter)
                            } else if (readingEmitt.isNotEmpty()) {
                                Log.d("CHECKING", "api")
                                val meter = Meter(
                                    meterStatus = meterStatus,
                                    imageKwhOrMd = uri.toString(),
                                    evOk = readingTypeException,
                                    readingKwh = readingEmitt,
                                    kwhStatus = kwhStatus,
                                    exceptions = exception,
                                    manual = readingEmitt,
                                    isKwhOrMD = "KWH",
                                    remark = mrRemark,
                                    abnormalities = exceptionTemp,
                                    isSpoof = spoof,
                                    isOflineMode = isOflineMode,
                                    consumerNo = consumerNo
                                )
                                viewModel.tempMeterInsert(meter)

                            }

                            findNavController().navigateUp()

                        } else {
//                        if(exception != ""){
                            if (etManualReading.text.toString().trim() != "") {
//                                var ocrReading = reading

                                var ocrReading = ""
                                if (readingEmitt.isEmpty()) {
                                    ocrReading = reading
                                }
                                if (readingEmitt.isNotEmpty()) {
                                    ocrReading = readingEmitt
                                }

                                var manReading = etManualReading.text.toString().trim()
                                var ocrStatus = kwhStatus
                                var excep = exception


                                // used for the edgeCases

//                            val edgeCase = ImageUtils.checkReading(
//                                reading,
//                                etManualReading.text.toString().trim()
//                            )
//                            when (edgeCase) {
//                                "diff" -> {
//                                    ocrReading = reading
//                                    manReading = etManualReading.text.toString().trim()
//                                    ocrStatus = kwhStatus
//                                    excep = exception
//                                }
//                                "1_val_miss", "1_val_diff", "subs" -> {
//                                    ocrReading = etManualReading.text.toString().trim()
//                                    manReading = etManualReading.text.toString().trim()
//                                    ocrStatus = "Passed"
//                                    excep = ""
//                                    updatedBy = "truereadlink_app,$reading,$kwhStatus,$exception"
//                                }
//                            }


//                            viewModel.insertReadingData(consumerNo, ocrStatus, uri.toString(), ocrReading, manReading, excep, readingTypeException, meterStatus, "$mrRemark  $pastReadingStatus ")
                                val meter = Meter(
                                    meterStatus = meterStatus,
                                    imageKwhOrMd = uri.toString(),
                                    evOk = readingTypeException,
                                    readingKwh = ocrReading,
                                    kwhStatus = ocrStatus,
                                    exceptions = excep,
                                    manual = manReading,
                                    isKwhOrMD = "KWH",
                                    remark = mrRemark,
                                    abnormalities = exceptionTemp,
                                    readingType = updatedBy,
                                    isSpoof = spoof,
                                    isOflineMode = isOflineMode,
                                    consumerNo = consumerNo
                                )
                                viewModel.tempMeterInsert(meter)
//                            findNavController().navigate(
//                                KwhFragmentDirections.actionKwhFragmentToMdFragment(
//                                    allowManual
//                                )
//                            )
                                findNavController().navigateUp()
                            } else tilManualReading.error =
                                getString(R.string.enter_manual_reading)                             //showDialog( message = "Please enter reading manually.", context = requireContext())
//                        } else tilAbnormalities.error = "Select Exception."            //showDialog(message = "Please select exception and enter reading manually.", context = requireContext())
                        }
                    } else showDialog(
                        message = getString(R.string.meter_image_to_proceed),
                        context = requireContext()
                    )
                }
            }

            etManualReading.setOnFocusChangeListener { view, focus ->

                if (!focus) view.hideKeyboard()
                else etManualReading.text?.clear()
            }

            if (radioGroup.isChecked) {
                tilAbnormalities.visible(false)
                tilManualReading.visible(false)
            }

//            radioGroup.setOnCheckedChangeListener { _, isChecked ->
//                radioGroup.changeColor(requireContext())
//                if (!isChecked) {
////                    etManualReading.setText("")
//                    if (isSBPDCL && contractedLoad.toDouble() < 7 && !pastReadingStatus /*&& !ltisPresent*/) {
//                        tvAttemptsInfo.visible(true)
//                    }
//                    if (!isSBPDCL || (!pastReadingStatus && (attempts == 3))
////                    if (!isSBPDCL || (!ltisPresent && !pastReadingStatus && (contractedLoad.toDouble() < 7) && (attempts == 3))
////                        || (isSBPDCL && !pastReadingStatus && !isNoManualCategoryPresent && (attempts == 3))
//                    ) {
//                        tilAbnormalities.visible(true)
//                        tilManualReading.visible(true)
//                    }else {
//                        if(attempts == 3)
//                            showManualReadingBottomSheet()
//                    }
//                    radioGroup.isEnabled = false
//                } else {
//                    tilAbnormalities.visible(false)
//                    tilManualReading.visible(false)
//                }
//            }

            radioGroup.setOnCheckedChangeListener { _, isChecked ->
                radioGroup.changeColor(requireContext())
                if (!isChecked) {
                    tilAbnormalities.visible(true)
                    tilManualReading.visible(true)

                } else {
                    tilAbnormalities.visible(false)
                    tilManualReading.visible(false)

                }


//                if(manualAllowed){
//                    radioGroup.isEnabled = false
//                    radioGroup.isClickable = false
//
//                }else{
//                    if(attempts>=3 && pastReadingStatus == false){
//
//                        Log.d("RADGRR" , "$attempts ,$pastReadingStatus")
//                        radioGroup.isEnabled = true
//                        radioGroup.isClickable = true
//
//                        radioGroup.changeColor(requireContext())
////                        showManualReadingBottomSheet()
//
//                        if (!isChecked) {
//                            tilAbnormalities.visible(true)
//                            tilManualReading.visible(true)
////                    etManualReading.setText("")
//
//                            //commented foe now ibshar
////                    if (isSBPDCL && contractedLoad.toDouble() < 7 && !pastReadingStatus /*&& !ltisPresent*/) {
////                        tvAttemptsInfo.visible(true)
////                    }
//
////                    if (!isSBPDCL || (!pastReadingStatus && (attempts == 3))
//////                    if (!isSBPDCL || (!ltisPresent && !pastReadingStatus && (contractedLoad.toDouble() < 7) && (attempts == 3))
//////                        || (isSBPDCL && !pastReadingStatus && !isNoManualCategoryPresent && (attempts == 3))
////                    ) {
////                        tilAbnormalities.visible(true)
////                        tilManualReading.visible(true)
////                    }else {
////                        if(attempts == 3)
////                            showManualReadingBottomSheet()
////                    }
////                    radioGroup.isEnabled = false
//
//
//                        } else {
//                            tilAbnormalities.visible(false)
//                            tilManualReading.visible(false)
//                        }
//                    }else{
//                        radioGroup.isChecked = true
//                        radioGroup.isEnabled = false
//                        radioGroup.isClickable = false
//                    }
//                }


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
//                if (!isSBPDCL || (!ltisPresent && !pastReadingStatus && (contractedLoad.toDouble() < 7) && (attempts == 3))
//                if ((isSBPDCL && !pastReadingStatus && (attempts == 3)) /*|| (!ltisPresent && !pastReadingStatus && (attempts == 3))*/
////                        || (isSBPDCL && !pastReadingStatus && !isNoManualCategoryPresent && (attempts == 3))
//                ) {
//                    tilAbnormalities.visible(true)
//                    tilManualReading.visible(true)
//                    radioGroup.isChecked = false
//                } else retakeImage()
            }
        }
//        checkTrigger()


    }

    fun isInternetAvailable(context: Context): Boolean {
        val connectivityManager =
            context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

        val network = connectivityManager.activeNetwork ?: return false

        val capabilities =
            connectivityManager.getNetworkCapabilities(network) ?: return false

        return capabilities.hasCapability(
            NetworkCapabilities.NET_CAPABILITY_VALIDATED
        )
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
                camera = cameraProvider.bindToLifecycle(this@kvah, cameraSelector, useCases)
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

    private fun showKVAHDialog() {
        // get your prefs
        val prefs = requireContext()
            .getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        // clear any old answer so default is null
        prefs.edit().remove("meter_kvah").apply()

        val items = arrayOf(
            "KVAH is Available",
            "KVAH is not Available"
        )
        var selectedIndex = -1

        AlertDialog.Builder(requireContext())
            .setTitle("Select Meter Type")
            .setSingleChoiceItems(items, selectedIndex) { _, which ->
                selectedIndex = which
            }
            .setPositiveButton("OK") { dlg, _ ->
                val editor = prefs.edit()
                Log.d("DIALOG", "selectedIndex = $selectedIndex")
                when (selectedIndex) {
                    0 -> editor.putString("meter_kvah", "KVAH")
                    1 -> {editor.putString("meter_kvah", "KVAHNOT")
                        editor.putBoolean("Edit", true)
                        Log.e("CASE1", "2")
                        val kwhReading = prefs.getString("KWH_Reading", "") ?: ""
                        Log.i("kwh_reading", kwhReading)
                        val meter = Meter(
                            imageKwhOrMd = "",
                            evOk = "",
                            readingKwh = kwhReading,
                            kwhStatus = "Passed",
                            exceptions = "",
                            manual = kwhReading,
                            isKwhOrMD = "KVAH",
                            consumerNo = consumerNo
                        )

                        viewModel.tempMeterInsert(meter)

                        findNavController().navigateUp()
                    }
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

    private fun takePhoto() {
        attempts += 1
//        binding.btnNext.isEnabled = false
        val restrictedMrIds = listOf(
            "21096532",
            "21096318",
            "21072986"
        )

        binding.apply {

            if (attempts >= 3 && pastReadingStatus == false) {
                if(!isOflineMode) {
                    if (mrId !in restrictedMrIds) {
                        radioGroup.isEnabled = true
                        radioGroup.isClickable = true
                        radioGroup.changeColor(requireContext())
                    } else {
                        radioGroup.isEnabled = false
                        radioGroup.isClickable = false
                    }
                }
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
                    viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
                        getParam(jpegFile)
                    }
                    lifecycleScope.launch(Dispatchers.IO) {
                        uploadImageToApii(jpegFile)
                    }

//                    binding.btnNext.isEnabled = true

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

        Glide.with(this@kvah)
            .asBitmap()
            .load(savedUri)
            .override(320, 320)
            .listener(object : RequestListener<Bitmap> {
                override fun onLoadFailed(
                    e: GlideException?,
                    model: Any?,
                    target: com.bumptech.glide.request.target.Target<Bitmap>?,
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



//        mainScope.async(inferenceThread) {
//            mutex.withLock {
//                if (ocrModel != null) {
//                    bitmap = bitmap?.copy(Bitmap.Config.ARGB_8888, true)
//
////                    bitmap = Bitmap.createScaledBitmap(bitmap, 320, 320, true)
//                    Log.d("FATAL", "runOcr: HELLO WORLD")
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
        //bottomSheetBinding.textView.setText("Its Working")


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

        // working  one
//        lifecycleScope.launchWhenStarted {
//            viewModel.resultingBitmap.take(1).collectLatest { resultImage ->
//                Log.d("FATAL", "showBottomSheet: $resultImage")
//                Handler(Looper.getMainLooper()).post {
//                    // write your code here
//                    bottomSheetBinding.progressBar.visible(false)
//                    camDialog.dismiss()
//                    binding.btnRecapture.isEnabled = true
//                    binding.tvAttemptsInfo.text =
//                        "अगर पिछला प्रयास असफल रहा तो आपको ${3 - attempts} प्रयास के बाद मैन्युअल का विकल्प मिलेगा।"
//                    binding.progressBar.visible(false)
//                    if (resultImage != null) {
//                        if(isAnalogMeter) {
//                            MainActivity.getAnalogReading(
//                                photoFile!!,
//                                connDialog!!
//                            ) { reading ->
//                                showReading(reading)
//                            }
//                        }
//                        bottomSheetBinding.progressBar.visible(false)
//                        showOcrExceptionBtmDialog()
//                        if (resultImage.reading != null) {
////                            getReadingType(bitmap)
//
//                            exception = if(exception == "Image blur"){
//                                "Image blur"
//                            } else {
//                                if(!ocrModel!!.checkMeterDirty(bitmap!!)) {
//                                    "Meter Dirty"
//                                } else {
//                                    "No Exception Found"
//                                }
//                            }
//                            exceptionTemp = exception
//                            binding.radioGroup.isChecked = true
//                            if (ocrModel?.classifyImage(bitmap!!) == true) {
//                                meterStatus = "YES"
//
//                                binding.apply {
//                                    tvMeterStatusTxt.visible(true)
//                                    tvMeterStatus.visible(true)
//                                    tvContractedLoadTxt.visible(true)
//                                    tvContractedLoad.visible(true)
//                                    tvContractedLoad.text = contractedLoad
//                                    tvMeterStatus.background = ContextCompat.getDrawable(
//                                        requireContext(),
//                                        R.drawable.btn_background_green
//                                    )
//                                    tvMeterStatus.text = getString(R.string.meter_found)
//                                }
//                                if (spoofTrigger)
//                                    checkSpoof(photoFile!!)
//
//                            } else {
//                                dialog?.dismiss()
//                                if (isSBPDCL && attempts >= 3) {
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
//                                } else {
////
//                                    binding.apply {
//                                        tvMeterStatusTxt.visible(true)
//                                        tvMeterStatus.visible(true)
//                                        tvContractedLoadTxt.visible(true)
//                                        tvContractedLoad.visible(true)
//                                        tvContractedLoad.text = contractedLoad
//                                        tvMeterStatus.background = ContextCompat.getDrawable(
//                                            requireContext(),
//                                            R.drawable.btn_background_red
//                                        )
//                                        tvMeterStatus.text = getString(R.string.meter_not_found)
//                                    }
//                                    meterStatus = "NO"
//                                }
//                            }
//                            Log.d(MainActivity.TAG, resultImage.executionLog)
////                            reading = "${resultImage.reading}"
//                            reading = removeDecimalFromReading(resultImage.reading!!)
////                            getReadingType()
//                            binding.radioGroup.isEnabled = true
//
//                        } else {
//                            exception = if(exception == "Image blur"){
//                                "Image blur"
//                            } else {
//                                if(!ocrModel!!.checkMeterDirty(bitmap!!)) {
//                                    "Meter Dirty"
//                                } else {
//                                    "No Exception Found"
//                                }
//                            }
//                            exceptionTemp = exception
//                            binding.progressBar.visible(false)
//                            if (attempts < 3) {
//
//                                if (!ocrModel?.classifyImage(bitmap!!)!!) {
//                                    dialog?.dismiss()
//                                    binding.apply {
//                                        tvMeterStatusTxt.visible(true)
//                                        tvMeterStatus.visible(true)
//                                        tvContractedLoadTxt.visible(true)
//                                        tvContractedLoad.visible(true)
//                                        tvContractedLoad.text = contractedLoad
//                                        tvMeterStatus.background = ContextCompat.getDrawable(
//                                            requireContext(),
//                                            R.drawable.btn_background_red
//                                        )
//                                        tvMeterStatus.text = getString(R.string.not_found)
//                                    }
//                                    meterStatus = "NO"
//
//                                } else {
//                                    if (spoofTrigger)
//                                        checkSpoof(photoFile!!)
////                                    getReadingType()
//                                    binding.apply {
//                                        tvMeterStatusTxt.visible(true)
//                                        tvMeterStatus.visible(true)
//                                        tvContractedLoadTxt.visible(true)
//                                        tvContractedLoad.visible(true)
//                                        tvContractedLoad.text = contractedLoad
//                                        tvMeterStatus.background = ContextCompat.getDrawable(
//                                            requireContext(),
//                                            R.drawable.btn_background_green
//                                        )
//                                        tvMeterStatus.text = getString(R.string.meter_found)
//                                    }
//                                    meterStatus = "YES"
//                                }
//                            } else {
//                                if ((isSBPDCL && ltisPresent) ||
//                                    (isSBPDCL && pastReadingStatus && (contractedLoad.toDouble() < 7))
////                                    || (isSBPDCL && (contractedLoad.toDouble() > 7))
//                                ) {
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
//                                } else {
//                                    binding.apply {
//                                        tilAbnormalities.visible(true)
//                                        tilManualReading.visible(true)
//                                    }
//                                }
//                            }
//                            checkCameraObstruction = ImageUtils.checkCameraObstruction(bitmap!!, 10.0)
//                            if(checkCameraObstruction){
//                                meterStatus += " and camera blocked"
//                            }
//                            Log.d("FATAL", "showBottomSheet: $meterStatus")
//                            reading = nrf
////                            if (!isAnalogMeter) {
////                            binding.radioGroup.isChecked = false
////                            radioGroup.isEnabled = false
////                            }
//                        }
//                    } else {
//                        Log.d("MAIN ACTIVITY", "result image is null")
//                        Toast.makeText(
//                            requireContext(),
//                            "Error: Unable to connect to AI-model",
//                            Toast.LENGTH_SHORT
//                        ).show()
//                        reading = nrf
//                    }
//
//                    binding.etReading.setText(reading)
////                    if(meterStatus == "YES") {
////
////                    }
////                    else {
////                        binding.etReading.setText(getString(R.string.meter_not_found))
//////                        binding.etManualReading.setText("")
////                    }
//                    if(!isAnalogMeter)
//                        showReading(reading)
//                    binding.apply {
//                        btnNext.isEnabled = true
//                        ACTExceptions.setText(exception)
//                    }
//                }
//            }
//        }

//        lifecycleScope.launchWhenStarted {
//
//            viewModel.resultingBitmap.take(1).collectLatest { resultImage ->
//                Log.d("FATAL", "showBottomSheet: $resultImage")
//                Handler(Looper.getMainLooper()).post {
//                    // write your code here
//                    // commneted for now
////                    bottomSheetBinding.progressBar.visible(false)
//                    camDialog.dismiss()
//                    binding.btnRecapture.isEnabled = true
//                    binding.tvAttemptsInfo.text =
//                        "अगर पिछला प्रयास असफल रहा तो आपको ${3 - attempts} प्रयास के बाद मैन्युअल का विकल्प मिलेगा।"
//                    // commneted for now
////                    binding.progressBar.visible(false)
//                    if (resultImage != null) {
//                        if(isAnalogMeter) {
//                            MainActivity.getAnalogReading(
//                                photoFile!!,
//                                connDialog!!
//                            ) { reading ->
//                                //readingEmitt = reading
////                                showReading(reading)
//                            }
//                        }
//                        // commneted for now
////                        bottomSheetBinding.progressBar.visible(false)
//
//                        // temporary commnet now
////                        showOcrExceptionBtmDialog()
//
//                        if (resultImage.reading != null) {
////                            getReadingType(bitmap)
//
////                            exception = if(exception == "Image blur"){
////                                "Image blur"
////                            }
////                            else {
////                                // commnent for now
////                                if(!ocrModel!!.checkMeterDirty(bitmap!!)) {
////                                    "Meter Dirty"
////                                } else {
////                                    "No Exception Found"
////                                }
////                            }
//                            exceptionTemp = exception
//                            //commented for testing now
//                            binding.radioGroup.isChecked = true
//
//                            if (ocrModel?.classifyImage(bitmap!!) == true) {
//                                meterStatus = "YES"
//
//                                binding.apply {
//                                    tvMeterStatusTxt.visible(true)
//                                    tvMeterStatus.visible(true)
//                                    tvContractedLoadTxt.visible(true)
//                                    tvContractedLoad.visible(true)
//                                    tvContractedLoad.text = contractedLoad
//                                    tvMeterStatus.background = ContextCompat.getDrawable(
//                                        requireContext(),
//                                        R.drawable.btn_background_green
//                                    )
//                                    tvMeterStatus.text = getString(R.string.meter_found)
//                                }
//                                if (spoofTrigger)
//                                    checkSpoof(photoFile!!)
//
//                            } else {
//                                dialog?.dismiss()
//                                if (isSBPDCL && attempts >= 3) {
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
//                                } else {
//
//                                    binding.apply {
//                                        tvMeterStatusTxt.visible(true)
//                                        tvMeterStatus.visible(true)
//                                        tvContractedLoadTxt.visible(true)
//                                        tvContractedLoad.visible(true)
//                                        tvContractedLoad.text = contractedLoad
//                                        tvMeterStatus.background = ContextCompat.getDrawable(
//                                            requireContext(),
//                                            R.drawable.btn_background_red
//                                        )
//                                        tvMeterStatus.text = getString(R.string.meter_not_found)
//                                    }
//                                    meterStatus = "NO"
//                                }
//                            }
//
//                            Log.d(MainActivity.TAG, resultImage.executionLog)
//                            reading = "${resultImage.reading}"
//                            //reading = removeDecimalFromReading(resultImage.reading!!)
////                            getReadingType()
//                            val dur = (System.currentTimeMillis() - time)/1000
//                            Log.d("TIMEANIMEND" , dur.toString())
//                            Toast.makeText(requireContext(), "$dur Seconds", Toast.LENGTH_SHORT).show()
//                            binding.radioGroup.isEnabled = true
//                        } else {
//                            exception = if(exception == "Image blur"){
//                                "Image blur"
//                            } else {
//                                if(!ocrModel!!.checkMeterDirty(bitmap!!)) {
//                                    "Meter Dirty"
//                                } else {
//                                    "No Exception Found"
//                                }
//                            }
//                            exceptionTemp = exception
//                            // commneted for now
////                            binding.progressBar.visible(false)
//                            if (attempts < 3) {
//                                if (!ocrModel?.classifyImage(bitmap!!)!!) {
//                                    dialog?.dismiss()
//                                    binding.apply {
//                                        tvMeterStatusTxt.visible(true)
//                                        tvMeterStatus.visible(true)
//                                        tvContractedLoadTxt.visible(true)
//                                        tvContractedLoad.visible(true)
//                                        tvContractedLoad.text = contractedLoad
//                                        tvMeterStatus.background = ContextCompat.getDrawable(
//                                            requireContext(),
//                                            R.drawable.btn_background_red
//                                        )
//                                        tvMeterStatus.text = getString(R.string.not_found)
//                                    }
//                                    meterStatus = "NO"
//
//                                } else {
//                                    if (spoofTrigger)
//                                        checkSpoof(photoFile!!)
////                                    getReadingType()
//                                    binding.apply {
//                                        tvMeterStatusTxt.visible(true)
//                                        tvMeterStatus.visible(true)
//                                        tvContractedLoadTxt.visible(true)
//                                        tvContractedLoad.visible(true)
//                                        tvContractedLoad.text = contractedLoad
//                                        tvMeterStatus.background = ContextCompat.getDrawable(
//                                            requireContext(),
//                                            R.drawable.btn_background_green
//                                        )
//                                        tvMeterStatus.text = getString(R.string.meter_found)
//                                    }
//                                    meterStatus = "YES"
//                                }
//                            } else {
//                                if ((isSBPDCL && ltisPresent) ||
//                                    (isSBPDCL && pastReadingStatus && (contractedLoad.toDouble() < 7))
////                                    || (isSBPDCL && (contractedLoad.toDouble() > 7))
//                                ) {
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
//                                } else {
//                                    binding.apply {
//                                        tilAbnormalities.visible(true)
//                                        tilManualReading.visible(true)
//                                    }
//                                }
//                            }
//                            checkCameraObstruction = ImageUtils.checkCameraObstruction(bitmap!!, 10.0)
//                            if(checkCameraObstruction){
//                                meterStatus += " and camera blocked"
//                            }
//                            Log.d("FATAL", "showBottomSheet: $meterStatus")
//                            reading = nrf
////                            if (!isAnalogMeter) {
////                            binding.radioGroup.isChecked = false
////                            radioGroup.isEnabled = false
////                            }
//                        }
//                    } else {
//                        Log.d("MAIN ACTIVITY", "result image is null")
//                        Toast.makeText(
//                            requireContext(),
//                            "Error: Unable to connect to AI-model",
//                            Toast.LENGTH_SHORT
//                        ).show()
//                        reading = nrf
//                    }
//
////                    binding.etReading.setText(reading)
////                    if(meterStatus == "YES") {
////
////                    }
////                    else {
////                        binding.etReading.setText(getString(R.string.meter_not_found))
//////                        binding.etManualReading.setText("")
////                    }
//                    if(!isAnalogMeter)
//
////                        showReading(reading)
//
//                        binding.apply {
//                            btnNext.isEnabled = true
//                            ACTExceptions.setText(exception)
//                        }
//                }
//            }
//        }

        lifecycleScope.launchWhenStarted {

            viewModel.resultingBitmap.take(1).collectLatest { resultImage ->
                Log.d("FATAL", "showBottomSheet: $resultImage")

                if(resultImage!!.parameter != null){

                    paramValue = resultImage!!.parameter.toString()

                    if(paramValue == "md"){
                        paramValue = "kw"
                    }

                }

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
                                    checkSpoof(photoFile!!) { isSpoof->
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
                                        checkSpoof(photoFile!!) { isSpoof->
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
                                    (isSBPDCL && pastReadingStatus == true && (contractedLoad.toDouble() < 7))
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

    private fun getParam(imageFile: File) {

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
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()


        val imageRequestBody = imageFile.asRequestBody("image/png".toMediaTypeOrNull())

        val requestBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("image", imageFile.name, imageRequestBody)
            .build()

        //working one
        val request = Request.Builder()
//            .url("https://spbdclparameter.true-read.com")
            .url("https://uhos3qseari6zp4eldp5agzzgq0cfkmk.lambda-url.us-east-1.on.aws/")
            .post(requestBody)
            .build()



        okHttpClient.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                Log.e("Upload", "Upload failed: ${e.message}", e)
                paramtimer?.cancel()

                runOnUiThread {
                    binding.ParameterTxT.visibility = View.VISIBLE
                    binding.param.visibility = View.VISIBLE
                    binding.ParameterTxT.setText("NF")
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

                                val jsonObject = JSONObject(responseBody)
                                paramApiVal = jsonObject.getString("predicted_class")

                                if (paramApiVal == "md") {
                                    paramApiVal = "kw"
                                }

                                if (paramApiVal.isNotEmpty()) {
                                    paramtimer?.cancel()
                                    runOnUiThread {

                                        if (!isAdded || view == null) return@runOnUiThread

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
                        paramtimer?.cancel()
                        requireActivity().runOnUiThread {
                            binding.ParameterTxT.visibility = View.VISIBLE
                            binding.param.visibility = View.VISIBLE
                            binding.ParameterTxT.setText("NF")

                            //Toast.makeText(requireContext(), "Upload failed: ${it.code}", Toast.LENGTH_LONG).show()
                        }
                    }
                }

            }
        })
    }

    private fun checkSpoof(
        imageFile: File,
        onResult: (Boolean) -> Unit
    ) {

        val client = OkHttpClient.Builder()
            .connectTimeout(60, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()

        val imageRequestBody =
            imageFile.asRequestBody("image/png".toMediaTypeOrNull())

        val requestBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                "image",
                imageFile.name,
                imageRequestBody
            )
            .build()

        val request = Request.Builder()
            .url("https://als56swqq4.execute-api.us-east-1.amazonaws.com/")
            .post(requestBody)
            .build()

        client.newCall(request).enqueue(object : Callback {

            override fun onFailure(call: Call, e: IOException) {

                Log.e(
                    "SpoofAPI",
                    "Upload failed: ${e.message}",
                    e
                )

                onResult(false)
            }

            override fun onResponse(
                call: Call,
                response: Response
            ) {

                response.use {

                    val responseBody = it.body?.string()

                    if (it.isSuccessful) {

                        try {

                            Log.d(
                                "SpoofAPI",
                                "Response: $responseBody"
                            )

                            val jsonObject =
                                JSONObject(responseBody)

                            val isSpoof =
                                jsonObject.getBoolean(
                                    "predicted_class"
                                )

                            val confidence =
                                jsonObject.getDouble(
                                    "confidence"
                                )

                            Log.d(
                                "SpoofAPI",
                                "Spoof: $isSpoof Confidence: $confidence"
                            )

                            onResult(isSpoof)

                        } catch (e: Exception) {

                            Log.e(
                                "SpoofParse",
                                "Parsing Error",
                                e
                            )

                            onResult(false)
                        }

                    } else {

                        Log.e(
                            "SpoofAPI",
                            "Failed Code: ${it.code}"
                        )

                        onResult(false)
                    }
                }
            }
        })
    }

    private fun showReading(readng: String) {

        reading = readng
        if (reading != "Not Found" && reading != null) {

            binding.btnNext.isEnabled = true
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

//                binding.btnNext.isEnabled = false
//                radioGroup.isChecked = false
//                radioGroup.isEnabled = false
//                if (Build.VERSION.SDK_INT > Build.VERSION_CODES.N) {
//                    etReading.typeface =
//                        resources.getFont(R.font.montserrat_semibold)
//                }
//                tvOcrReadingTxt.boxStrokeColor = Color.RED
//                etReading.setTextColor(Color.RED)
//                etReading.textSize = 18F
            }
            //                        radioGroup.isChecked = false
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

    override fun onItemClickListener(myCategoryData: CategoryData, position: Int) {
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

    private fun retakeImage() {

        bitmap = null
        binding.ivKwh.setImageDrawable(resources.getDrawable(R.drawable.addimage))
        binding.etReading.setText("")
        binding.btnRecapture.isEnabled = false
        meterStatus = ""
        showBottomSheet()
        uri = null
//        if (isSBPDCL && (attempts == 3)) { showManualReadingBottomSheet() }
//        else {
//            bitmap = null
//            binding.ivKwh.setImageDrawable(resources.getDrawable(R.drawable.addimage))
//            binding.etReading.setText("")
//            binding.btnRecapture.isEnabled = false
//            meterStatus = ""
//            showBottomSheet()
//            uri = null
//        }
//        try { photoFile!!.delete() }
//        catch (e: Exception) { e.printStackTrace() }
        binding.apply {
            ACTExceptions.text?.clear()
            etManualReading.text?.clear()
//        exception = "No Exception Found"
//            if (!isSBPDCL) radioGroup.isEnabled = true

        }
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
                        Log.i("PASTSTATUS101", "STAUS: $pastReadingStatus")
                        if (pastReadingStatus == true) {

                            binding.apply {
                                tvPastStatus.text = getString(R.string.passed)
                                tvPastStatusTxt.visible(true)
                                tvPastStatus.visible(true)
                            }
                        } else {
                            Log.i("PASTSTATUS101", "STAUS: $pastReadingStatus")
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
                        //pastReadingStatus = null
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

//        if (!isInternetAvailable()) {
//            Toast.makeText(
//                requireContext(),
//                "No Internet Connection",
//                Toast.LENGTH_SHORT
//            ).show()
//
//            findNavController().popBackStack()
//            return
//        }
    }

    override fun onDestroyView() {
        uploadTimer?.cancel()
        uploadTimer = null
        _binding = null
        bitmap?.recycle()
        bitmap = null
        camera = null
        imageCapture = null
        ocrModel?.close()
        ocrModel = null
        super.onDestroyView()
        paramtimer?.cancel()
        paramtimer = null
    }

    private fun saveClickCountToPrefs(count: Int) {
        val prefs =
            requireContext().getSharedPreferences("truereadlink_prefs", Activity.MODE_PRIVATE)
        prefs.edit().putInt("CLICK_COUNT", count).apply()
    }
//
//    private fun getClickCountFromPrefs(): Int {
//        val prefs =
//            requireContext().getSharedPreferences("truereadlink_prefs", Activity.MODE_PRIVATE)
//        return prefs.getInt("CLICK_COUNT", 0)
//    }

    private fun resetClickCountInPrefs() {
        val prefs =
            requireContext().getSharedPreferences("truereadlink_prefs", Activity.MODE_PRIVATE)
        prefs.edit().remove("CLICK_COUNT").apply()
    }

    private fun uploadImageToApii(imageFile: File) {
//        uploadTimer : CountDownTimer? = null
        readingEmitt = "" // Reset before upload
        var isTimeOut = false // flag to check is timer timed out
        //5 second  timer

        ThreadUtils.runOnUiThread {
            uploadTimer = object : CountDownTimer(8_000, 1_000) {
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
// 5) show it in your ImageView
                                ThreadUtils.runOnUiThread {
                                    binding.ivKwh.setImageURI(savedUri)
//                                val jsonObject = JSONObject(responseBody)
                                    binding.progressBar.visible(false)
                                }
//                                val ocrArr = jsonObject.getJSONArray("OCR")
//                                val obj = ocrArr.getJSONObject(0)
//                                val readiing = obj.getString("reading")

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
                                    uploadTimer?.cancel()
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

//                                if(reading == "No dials found"){
//                                    reading = nrf
//                                }
                                ThreadUtils.runOnUiThread {
//                            apiReading = reading
//                            findViewById<TextView>(R.id.tvReading).text = reading
                                    //binding.progressBar.visibility = View.INVISIBLE
                                    //showReading(readiing)
//                            if (findViewById<TextView>(R.id.tvReading).text != "") {
//                                binding.savebtn.visibility = View.VISIBLE
//                            }
//                           ocrReadingResult = reading
//                            ocrReadingResult = reading
//                            binding.capture.visibility = View.INVISIBLE
//                            Image.trueReadReading = ""
//                            Image.trueReadReading = reading.toString()
//                            Image.manualReading = ""
//                            Image.manualReading = reading.toString()
//                            binding.etManual.setText(reading)
//                            binding.button.visibility = View.VISIBLE
//                            binding.startCaptureButton.visibility = View.INVISIBLE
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