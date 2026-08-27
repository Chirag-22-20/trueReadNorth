package com.sujanix.truereadlink.ui.fragment

import JsonBuilder
import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.location.Location
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log
import android.view.View
import androidx.core.app.ActivityCompat
import androidx.core.content.FileProvider
import androidx.core.net.toFile
import androidx.exifinterface.media.ExifInterface
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.PagerSnapHelper
import androidx.recyclerview.widget.SnapHelper
import com.google.android.gms.location.LocationServices
import com.google.gson.Gson
import com.sujanix.truereadlink.R
import com.sujanix.truereadlink.data.adapter.SlideAdapter
import com.sujanix.truereadlink.data.model.MeterData
import com.sujanix.truereadlink.data.model.PreviousReadingData
import com.sujanix.truereadlink.data.model.SlideData
import com.sujanix.truereadlink.data.repository.UserRepository
import com.sujanix.truereadlink.databinding.FragmentSecondBinding
import com.sujanix.truereadlink.ui.activity.MainActivity
import com.sujanix.truereadlink.ui.viewmodel.MLExecutionViewModel
import com.sujanix.truereadlink.utils.ImageUtils
import com.sujanix.truereadlink.utils.UserPreferences
import com.sujanix.truereadlink.utils.addCustomMetaData
import com.sujanix.truereadlink.utils.visible
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.math.BigDecimal
import java.math.RoundingMode
import java.net.URI
import java.text.SimpleDateFormat
import java.util.*
import javax.inject.Inject
import kotlin.toString


/**
 * A Fragment that displays a summary of meter readings, including KWH, MD, and PF readings.
 * It presents the summary in a horizontally scrollable view with slides representing different
 * types of readings and images.
 */
@AndroidEntryPoint
class SummaryFragment : Fragment(R.layout.fragment_second), SlideAdapter.OnItemClickListener {

    private var updateByFlag: String = ""
    private lateinit var binding: FragmentSecondBinding
    private val viewModel: MLExecutionViewModel by viewModels()

    // Declare readings as a global variable
    private var readings: List<String> = emptyList()

    @Inject
    lateinit var preferences: UserPreferences

    @Inject
    lateinit var repository: UserRepository
    private lateinit var intent: Intent
    private var boardCode: String? = ""
    private var name: String? = ""
    private var consumerNo: String? = ""
    private var mrid: String? = ""
    private var mrPhone: String? = ""
    private var agencyId: String? = ""
    private var meterNo: String? = ""
    private var status: String? = ""
    private var kwhImage: String? = ""
    private var kvahhhImage: String? = ""
    private var kwhReading: String? = ""
    private var kvahhReading: String? = ""
    private var zone: String? = ""
    private var circle: String? = ""
    private var division: String? = ""
    private var divisionCode: String? = ""
    private var subDiv: String? = ""
    private var subDivCode: String? = ""
    private var section: String? = ""
    private var agencyName: String? = ""
    private var agencyCode: String? = ""
    private var mrUnit: String? = ""
    private var areaCode: String? = ""
    private var tariffCategory: String? = ""
    private var meterPhase: String? = ""
    private var prevReadingDate: String? = ""
    private var kwhManualReading: String? = ""
    private var kvahhManualReading: String? = ""
    private var kwhException: String? = ""
    private var kvahException: String? = ""
    private var mdImage: String? = ""
    private var mdReading: String? = ""
    private var mdManualReading: String? = ""
    private var mdException: String? = ""
    private var pfReading: String? = ""
    private var pfManualReading: String? = ""
    private var pfImage: String? = ""
    private var pfException: String? = ""
    private var mrRemarks: String? = ""
    private var abnormality: String? = ""
    private var readingType: String = ""
    private var containsPF: Boolean = false
    private var latitude: String? = ""
    private var longitude: String? = ""
    private var kwhStatus: String? = ""
    private var kvahhStatus: String? = ""
    private var mdStatus: String? = ""
    private var pfStatus: String? = ""
    private var readingDate: String? = ""
    private var prevReading: String? = ""
    private var prevKvah: String? = ""
    private var prevMdReading: String? = ""
    private var prevPfReading: String? = ""
    private var prevEKwhReading: String? = ""
    private var prevEKvahReading: String? = ""
    private var reqReadingValue: String? = ""
    private var phone: String = Build.MANUFACTURER + Build.MODEL
    private val myAdapter = SlideAdapter(this)
    private var meterStatus: String? = ""
    private var mrSuccessRemark: String? = ""
    private var readingTypeException: String? = ""
    private var mdReadingTypeException: String? = ""
    private var pfReadingTypeException: String? = ""
    private var load: String? = ""
    private var isSpoof: Boolean = false
    private var eKwhMeterStatus: String? = ""
    private var eKwhMrSuccessRemark: String? = ""
    private var eKwhReading: String? = ""
    private var eKwhManualReading: String? = ""
    private var eKwhException: String? = ""
    private var eKwhStatus: String? = ""
    private var eKwhReadingTypeException: String? = ""
    private var eKwhImage: String? = ""
    private var calKVAH : Boolean = false
    private var calKva : Boolean = false
    private var kvaManual : String? = ""
    private var kvahManual : String? = ""
    private var kvahOcrStatus : String? = ""
    private var calculatedKva : String? = ""
    private var calculatedKvahh : String? = ""

    //    private var mdImage: String? = ""
    private var eKwhExceptionTemp: String? = ""
    private var eKwhupdateByFlag: String? = ""
    private var eKwhMrRemarks: String? = ""

    private var eKvahMeterStatus: String? = ""
    private var eKvahMrSuccessRemark: String? = ""
    private var eKvahReading: String? = ""
    private var eKvahManualReading: String? = ""
    private var eKvahException: String? = ""
    private var eKvahStatus: String? = ""
    private var eKvahReadingTypeException: String? = ""
    private var eKvahImage: String? = ""
    private var meterType : String? = ""

    //    private var mdImage: String? = ""
    private var eKvahExceptionTemp: String? = ""
    private var eKvahupdateByFlag: String? = ""
    private var eKvahMrRemarks: String? = ""

//    latitude = arguments!!.getString("LAT") ?: ""


//    meterStatus = EKwhList.last().meterStatus
//    mrSuccessRemark = EKwhList.last().remark
//    kwhReading = EKwhList.last().readingKwh
//    kwhManualReading = EKwhList.last().manual
//    kwhException = EKwhList.last().exceptions
//    isSpoof = EKwhList.last().isSpoof
//    kwhStatus = EKwhList.last().kwhStatus
//    Log.d("sdksiu" , kwhStatus.toString())
//    Log.d("mnskdk" , kwhManualReading.toString())
//    readingTypeException = EKwhList.last().evOk
//    kwhImage = EKwhList.last().imageKwhOrMd
//    kwhExceptionTemp = EKwhList.last().abnormalities
//    updateByFlag = EKwhList.last().readingType
//    mrRemarks = mrRemarks + " ,EKWH "+EKwhList.last().remark

    private var kwhExceptionTemp = ""

    private val File.size get() = if (!exists()) 0.0 else length().toDouble()
    private val File.sizeInKb get() = size / 1024
    private val File.sizeInMb get() = sizeInKb / 1024

    /**
     * Called when the fragment's view has been created. Initializes UI elements and listeners,
     * retrieves data from the intent, and sets up the RecyclerView and ViewModel observers.
     */
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding = FragmentSecondBinding.bind(view)
        val activity = activity as MainActivity
        intent = activity.intent
        val extras = intent.extras
        if (extras != null) {
            consumerNo = extras.getString("CONSUMER_NO") ?: ""
        }

        val prefs = requireContext().getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        meterType = prefs.getString("meter_type", "") ?: ""

        activity.checkDateTimeAutomatic()
//        val requiredValue = intent.extras?.getStringArray("REQ_READING_VALUES")?.contains("KWH")
        Log.d("FATAL EXCEPTION: main", "onViewCreated: ${intent.extras}")
        getPreviousReadingValues(intent)
        binding.apply {

            val snapHelper: SnapHelper = PagerSnapHelper()
            slideRecycler.apply {
                adapter = myAdapter
                layoutManager =
                    LinearLayoutManager(requireContext(), LinearLayoutManager.HORIZONTAL, false)
            }
            snapHelper.attachToRecyclerView(slideRecycler)
        }

        readings = intent.extras?.getStringArray("REQ_READING_VALUES")?.toList() ?: emptyList()
        boardCode = intent.extras?.getString("BOARD_CODE") ?: ""
        readingType = intent.extras?.getString("SCAN_TYPE") ?: "KWH"
//        containsPF = intent.extras?.getStringArray("REQ_READING_VALUES")?.contains("Power_Factor") == true || intent.extras?.getStringArray("REQ_READING_VALUES")?.contains("PF") == true
//        containsPF = intent.extras?.getString("CATEGORY") == "KJ" || intent.extras?.getString("CATEGORY") == "DS1D" || intent.extras?.getString("CATEGORY") == "DS2D"


        // tempraraily added to ensure the pf is there or not by ibshar
        if (readings.contains("PF")) {
            containsPF == false
        } else if (!readings.contains("PF")) {
            containsPF = true
        }

        latitude = arguments!!.getString("LAT") ?: ""
        longitude = arguments!!.getString("LONG") ?: ""

        prevReadingDate = intent.extras?.getString("PREV_READING_DATE") ?: ""
        subDivCode = intent.extras?.getString("SUB_DIVISION_CODE") ?: ""
        section = intent.extras?.getString("SECTION_CODE") ?: ""
        mrUnit = intent.extras?.getString("AREA_CODE") ?: ""
        areaCode = intent.extras?.getString("AREA_CODE") ?: ""
        mrid = intent.extras?.getString("METER_READER_ID") ?: ""
        tariffCategory = intent.extras?.getString("CATEGORY") ?: ""
        meterPhase = intent.extras?.getString("PHASE") ?: ""
        agencyId = intent.extras?.getString("AGENCY_ID") ?: ""
        load = intent.extras?.getString("CONTRACTED_LOAD") ?: ""
        reqReadingValue = Arrays.toString(intent.extras?.getStringArray("REQ_READING_VALUES")) ?: ""
//        getLocation()
        getSectionDetails()
        CoroutineScope(Dispatchers.IO).launch {
            preferences.accessUserData.collect {
                if (it != null) {
                    mrPhone = it.mrPhone
                }
            }
        }

        viewModel.tempGetMeter.observe(viewLifecycleOwner) { list ->
            val currentConsumerData = list.filter {
                Log.i("Consumer no ", "Cons: ${it.consumerNo}")
                Log.i("Cons", "Consumer No : $consumerNo")
                it.consumerNo == consumerNo
            }
            val kwhList = currentConsumerData.filter { it.isKwhOrMD == "KWH" }
            val mdList = currentConsumerData.filter { it.isKwhOrMD == "MD" }
            val statusList = currentConsumerData.filter { it.isKwhOrMD == "E" }
            val powerFactorList = currentConsumerData.filter { it.isKwhOrMD == "PF" }
            val kvahList = currentConsumerData.filter { it.isKwhOrMD == "KVAH" }
            val EKwhList = currentConsumerData.filter { it.isKwhOrMD == "EKWH" }
            val EKvahList = currentConsumerData.filter { it.isKwhOrMD == "EKVAH" }
            // for checking the list status
            Log.d("LISTTTKVAH", kvahList.toString())
            Log.d("LISTTKWH", kwhList.toString())
            Log.d("LISTTKWH", statusList.toString())


            if (statusList.isNotEmpty()) {

                Log.d("STATUS_LIST", "Status list is not empty")
                status = statusList.last().meterStatus
                abnormality = statusList.last().abnormalities

                mrRemarks = statusList.last().remark

                if (powerFactorList.isNotEmpty()) {
                    pfReading = powerFactorList.last().readingKwh
                    pfManualReading = powerFactorList.last().manual
                    pfException = powerFactorList.last().exceptions
                    pfStatus = powerFactorList.last().kwhStatus
                    pfReadingTypeException = powerFactorList.last().evOk
                    pfImage = powerFactorList.last().imageKwhOrMd
                }

                if (EKwhList.isNotEmpty()) {
                    Log.d("FATAL", "SUMMERYFRAGMENT: ${kwhList.last().meterStatus}")

                    eKwhMeterStatus = EKwhList.last().meterStatus
                    eKwhMrSuccessRemark = EKwhList.last().remark
                    eKwhReading = EKwhList.last().readingKwh
                    eKwhManualReading = EKwhList.last().manual
                    eKwhException = EKwhList.last().abnormalities
//                    isSpoof = EKwhList.last().isSpoof
                    eKwhStatus = EKwhList.last().kwhStatus
                    Log.d("sdksiu", kwhStatus.toString())
                    Log.d("mnskdk", kwhManualReading.toString())
                    eKwhReadingTypeException = EKwhList.last().evOk
                    eKwhImage = EKwhList.last().imageKwhOrMd
                    eKwhExceptionTemp = EKwhList.last().abnormalities
                    eKwhupdateByFlag = EKwhList.last().readingType
                    eKwhMrRemarks = mrRemarks + " ,KWH " + EKwhList.last().remark


                }

                if (EKvahList.isNotEmpty()) {
                    Log.d("FATAL", "SUMMERYFRAGMENT: ${kwhList.last().meterStatus}")

                    eKvahMeterStatus = EKvahList.last().meterStatus
                    eKvahMrSuccessRemark = EKvahList.last().remark
                    eKvahReading = EKvahList.last().readingKwh
                    eKvahManualReading = EKvahList.last().manual
                    eKvahException = EKvahList.last().exceptions
//                    isSpoof = EKwhList.last().isSpoof
                    eKvahStatus = EKvahList.last().kwhStatus
                    Log.d("sdksiu", kwhStatus.toString())
                    Log.d("mnskdk", kwhManualReading.toString())
                    eKvahReadingTypeException = EKvahList.last().evOk
                    eKvahImage = EKvahList.last().imageKwhOrMd
                    eKvahExceptionTemp = EKvahList.last().abnormalities
                    eKvahupdateByFlag = EKvahList.last().readingType
                    eKvahMrRemarks = mrRemarks + " ,KWH " + EKvahList.last().remark


                }

                if (kwhList.isNotEmpty()) {
                    Log.d("FATAL", "SUMMERYFRAGMENT: ${kwhList.last().meterStatus}")

                    meterStatus = kwhList.last().meterStatus
                    mrSuccessRemark = kwhList.last().remark
                    kwhReading = kwhList.last().readingKwh
                    kwhManualReading = kwhList.last().manual
                    kwhException = kwhList.last().exceptions
                    isSpoof = kwhList.last().isSpoof
                    kwhStatus = kwhList.last().kwhStatus
                    Log.d("sdksiu", kwhStatus.toString())
                    Log.d("mnskdk", kwhManualReading.toString())
                    readingTypeException = kwhList.last().evOk
                    kwhImage = kwhList.last().imageKwhOrMd
                    kwhExceptionTemp = kwhList.last().abnormalities
                    updateByFlag = kwhList.last().readingType
                    mrRemarks = mrRemarks + " ,KWH " + kwhList.last().remark


                } else {
                    kwhImage = statusList.last().imageKwhOrMd
                    Log.i("DoorLockedDefective", kwhImage.toString())
                }

                if (mdList.isNotEmpty()) {

                    val prefs = context?.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
                    val meterKvah: String? = prefs?.getString("meter_kva", null)
                    Log.i("METERKVAH", meterKvah.toString())


                    if (meterKvah != null && meterKvah == "KVANOT") {
                        // settting the values for the manual

                        if (pfManualReading != "") {

                            mdManualReading =
                                (mdList.last().manual.toFloat() / pfManualReading.toString()
                                    .toFloat()).toString()
                            kvaManual = mdList.last().manual.toFloat().toString()
                            mdManualReading = BigDecimal(mdManualReading)
                                .setScale(2, RoundingMode.DOWN)
                                .toPlainString()
                            calculatedKva  = mdManualReading
                            calKva = true
                            Log.i("MDMANUAL", "CAL")

                        } else {
                            Log.i("MDMANUAL", "NOT CAL")
                            calKva = true
                            kvaManual = mdList.last().manual.toFloat().toString()
                            mdManualReading = (mdList.last().manual.toFloat() / 0.9).toString()
                            calculatedKva  = mdManualReading
                        }

                        mdException = mdList.last().exceptions
                        mdStatus = mdList.last().kwhStatus
                        mdReadingTypeException = mdList.last().evOk
                        mdImage = mdList.last().imageKwhOrMd
                        mdReading = mdList.last().readingKwh

                    } else if (meterKvah == "KVA") {

                        mdReading = mdList.last().readingKwh
                        mdManualReading = mdList.last().manual
                        kvaManual = mdList.last().manual
                        mdException = mdList.last().exceptions
                        mdStatus = mdList.last().kwhStatus
                        mdReadingTypeException = mdList.last().evOk
                        mdImage = mdList.last().imageKwhOrMd
                        calKva = false

                    } else if (meterKvah == null) {
                        mdReading = mdList.last().readingKwh
                        mdManualReading = mdList.last().manual
                        kvaManual = mdList.last().manual
                        mdException = mdList.last().exceptions
                        mdStatus = mdList.last().kwhStatus
                        mdReadingTypeException = mdList.last().evOk
                        mdImage = mdList.last().imageKwhOrMd
                        calKva = false

                    }

//                    mdReading = mdList.last().readingKwh
//                    mdManualReading = mdList.last().manual
//                    mdException = mdList.last().exceptions
//                    mdStatus = mdList.last().kwhStatus
//                    mdReadingTypeException = mdList.last().evOk
//                    mdImage = mdList.last().imageKwhOrMd
                }


                if (kvahList.isNotEmpty()) {
                    val prefs = requireContext().getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
                    val meterKvah: String? = prefs?.getString("meter_kvah", null)
                    Log.d("Summary", "meter_kvah = $meterKvah")
                    Log.d("Summary", "prevReading = $prevReading")
                    if (meterKvah == "KVAHNOT") {
                        Log.d("FATAL", "SUMMERYFRAGMENT: ${kvahList.last().meterStatus}")
                        kvahhReading = kvahList.last().readingKwh
                        mrRemarks = mrRemarks + ",KVAH " + kvahList.last().remark
                        val current = kvahList.last().manual.toFloatOrNull() ?: 0f
                        kvahManual = current.toString()
                        val previous = prevReading?.toFloatOrNull() ?: 0f
                        val previousKvah = prevKvah?.toFloat()
                        kvahOcrStatus = kvahList.last().kwhStatus

// Clean PF value
                        val pfString = try {
                            when {
                                pfManualReading.isNullOrBlank() -> "1.00"

                                pfManualReading.toString().contains(".") -> {
                                    BigDecimal(pfManualReading.toString().trim())
                                        .setScale(2, RoundingMode.DOWN)
                                        .toPlainString()
                                }

                                else -> {
                                    pfManualReading.toString().trim().toLong().toString()
                                }
                            }
                        } catch (e: Exception) {
                            e.printStackTrace()
                            "1.00"
                        }

                        val pf = pfString.toFloatOrNull() ?: 1f

                        val calculatedKvah = current - previous
                        val kvahRecalculate = calculatedKvah / pf

                        kvahhManualReading = if (previousKvah != null) {
                            (kvahRecalculate + previousKvah).toInt().toString()
                        } else {
                            (kvahRecalculate + previous).toInt().toString()
                        }

                        Log.d("KVAHMANUALREading", kvahhManualReading.toString())
                        calculatedKvahh = kvahhManualReading
                        kvahhhImage = kvahList.last().imageKwhOrMd
                        calKVAH = true

                    } else {

                        Log.d("FATAL", "SUMMERYFRAGMENT: ${kvahList.last().meterStatus}")
                        kvahhReading = kvahList.last().readingKwh
                        mrRemarks = mrRemarks + ",KVAH " + kvahList.last().remark
                        kvahhManualReading = kvahList.last().manual
                        kvahManual = kvahList.last().manual
                        calculatedKvahh = kvahhManualReading
                        Log.d("KVAHMANUALREading", kvahhManualReading.toString())
                        kvahhhImage = kvahList.last().imageKwhOrMd
                        calKVAH = false
                        kvahOcrStatus = kvahList.last().kwhStatus
                    }

//                    kvahhReading = kvahList.last().readingKwh
//                    kvahhManualReading = kvahList.last().manual
//                    kvahhStatus = kvahList.last().kwhStatus
//                    kvahException = kvahList.last().exceptions
//                    kvahhhImage = kvahList.last().imageKwhOrMd
//                    mrRemarks  = "KVAH " + kvahList.last().remark

                }


//                if(kwhReading != null && kwhManualReading != null) {
//                    val status = ImageUtils.digitChecker(kwhReading!!, kwhManualReading!!)
//                    Log.d("FATAL", "DIGITMISSING: $status")
//                }


            } else {
                Log.d("STATUS_LIST", "Status list empty")
                val alertBuilder = AlertDialog.Builder(context)
                alertBuilder.setTitle("Alert")
                    .setMessage("Something went wrong.")
                    .setPositiveButton("OK") { box, id ->
                        activity.finish()
//                                box.dismiss()
                    }
                alertBuilder.show()
            }

            val listSlide = mutableListOf<SlideData>()
            listSlide.add(
                SlideData(
                    kwhImage!!,
                    kwhManualReading!!,
                    kwhStatus!!,
                    mdManualReading!!,
                    pfManualReading!!,
                    kwhException!!
                )
            )

            if (kvahhManualReading != "") {
                listSlide.add(
                    SlideData(
                        kvahhhImage!!,
                        kvahhManualReading!!,
                        kvahhStatus!!,
                        mdManualReading!!,
                        pfManualReading!!,
                        kvahException!!
                    )
                )
            }
            if (mdReading != "") {
                listSlide.add(
                    SlideData(
                        mdImage!!,
                        kwhManualReading!!,
                        mdStatus!!,
                        mdManualReading!!,
                        pfManualReading!!,
                        kwhException!!
                    )
                )
            }
            if (pfReading != "") {
                listSlide.add(
                    SlideData(
                        pfImage!!,
                        kwhManualReading!!,
                        pfStatus!!,
                        mdManualReading!!,
                        pfManualReading!!,
                        kwhException!!
                    )
                )
            }
            if (eKwhReading != "") {
                listSlide.add(
                    SlideData(
                        eKwhImage!!,
                        eKwhManualReading!!,
                        eKwhStatus!!,
                        mdManualReading!!,
                        pfManualReading!!,
                        kwhException!!
                    )
                )
            }
            if (eKvahReading != "") {
                listSlide.add(
                    SlideData(
                        eKvahImage!!,
                        eKvahManualReading!!,
                        eKvahStatus!!,
                        mdManualReading!!,
                        pfManualReading!!,
                        kwhException!!
                    )
                )
            }
            myAdapter.submitList(listSlide)
            updateUi()
        }
        binding.btnSubmit.setOnClickListener {
//            populateDB()
            sendDataBack(latitude!!, longitude!!)
            val prefs = requireContext().getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
            prefs.edit().clear().apply()
        }
    }

    /**
     * Gets the section details according to the section code.
     *
     */
    private fun getSectionDetails() {

        CoroutineScope(Dispatchers.IO).launch {
//            val list = gson.fromJson(jsonString, Array<SectionData>::class.java).asList()
            val list = repository.getSectionData()
//        val sectionList = mutableListOf<String>()
            Log.d("FATAL", "getSectionDetails: $list")

            val res = list.find { it.sectionCode == section }
            if (res != null) {
                zone = res.zone
                circle = res.circleName
                division = res.divisionName
                divisionCode = res.divisionCode
                subDiv = res.subDivOrTown
                agencyName = res.agencyName
                agencyCode = res.agencyCode
            }
        }
    }

    /**
     * Gets the previous reading values from the intent extras.
     *
     * @param intent The intent containing the previous reading values.
     */
    private fun getPreviousReadingValues(intent: Intent?) {
        val preReadingValues = intent?.extras?.getString("PREV_READING_VALUES")?.trimIndent()
        Log.d("FATAL EXCEPTION: main", "getPreviousReadingValuesjson: ${intent?.extras}")
        val gson = Gson()
        val preReadingData = gson.fromJson(preReadingValues, PreviousReadingData::class.java)

        Log.d("FATAL EXCEPTION: main", "getPreviousReadingValuesjson: $preReadingData")
        prevReading = preReadingData.KWH ?: preReadingData.KVAH
//        if (prevReading == null)
//            prevReading = preReadingData.KVAH
        prevKvah = preReadingData.KVAH
        prevMdReading = preReadingData.Max_Demand
        prevPfReading = preReadingData.PF
        prevEKwhReading = preReadingData.eKwh
        prevEKvahReading = preReadingData.eKvah

        Log.d(
            "FATAL EXCEPTION: main",
            "getPreviousReadingValues: $prevReading $prevMdReading $prevPfReading"
        )
    }

    /**
     * Updates the UI with the consumer data.
     *
     */

    private fun updateUi() {
        val extras = intent.extras

        if (extras != null) {
            name = extras.getString("CONSUMER_NAME") ?: ""

            meterNo = extras.getString("METER_NO") ?: ""
        }

        binding.apply {
            tvMrId.text = consumerNo
            tvCName.text = name
            tvMeterSrl.text = meterNo
            tvAbr.text = abnormality
            tvMtrStatus.text = status
        }
    }

    /**
     * sends the data back to the back to Billing app with the provided latitude and longitude.
     *
     * @param lat
     * @param long
     */
    private fun sendDataBack(lat: String, long: String) {

        binding.apply {
            btnSubmit.text = ""
            btnSubmit.isEnabled = false
            progressSubmit.visible(true)
        }

        kwhImage = resizeImageWithData(kwhImage!!)

        readingDate = Date().time.toString()

        /*
        --> ibshar added
        Commented the none assigning to fix the issue where passed readings were also going to the exceptions category in the category
         */

        val kwhOcrFlag: String
        /// the issue came out of this
        if (kwhReading == kwhManualReading) {
            //kwhManualReading = "none"
            kwhOcrFlag = "O"
        } else {
            kwhOcrFlag = "U"
        }

        val mdOcrFlag: String
        if (mdReading == mdManualReading) {
            //mdManualReading = "none"
            mdOcrFlag = "O"
        } else {
            mdOcrFlag = "U"
        }

        val pfOcrFlag: String
        if (pfReading == pfManualReading) {
            //pfManualReading = "none"
            pfOcrFlag = "O"
        } else {
            pfOcrFlag = "U"
        }

        val eKwhOcrFlag: String
        if (eKwhReading == eKwhManualReading) {
            //pfManualReading = "none"
            eKwhOcrFlag = "O"
        } else {
            eKwhOcrFlag = "U"
        }

//        val eKvahOcrFlag: String
//        if (eKwhReading == eKwhManualReading){
//            //pfManualReading = "none"
//            eKvahOcrFlag = "O"
//        }else{
//            eKvahOcrFlag = "U"
//        }

        val jsonBuilder = JsonBuilder()

        Log.d("StatusNew", status.toString())
        val intent = intent.also {
            it.type = "bsmrscan/meter"
            it.putExtra("ABNORMALITY", abnormality)
            it.putExtra("LAT", lat)
            it.putExtra("LON", long)
            it.putExtra("CONSUMER_NO", consumerNo)
            it.putExtra("METER_READING_STATUS", status)
            Log.d("Statusmeter", status.toString())
            it.putExtra("REMARK", mrRemarks)

            if (kvahhReading != "" && kvahhManualReading != "" && kwhReading != "") {
                if (containsPF) {
                    it.putExtra("KVAH_READING_VALUE", kvahhReading)
                    it.putExtra("KVAH_READING_MANUAL_VALUE", kvahhManualReading)
                    it.putExtra("KVAH_OCR_FLAG", kwhOcrFlag)

                    it.putExtra("Max_Demand_READING_VALUE", mdReading)
                    it.putExtra("Max_Demand_READING_MANUAL_VALUE", mdManualReading)
                    it.putExtra("Max_Demand_OCR_FLAG", mdOcrFlag)

                    it.putStringArrayListExtra(
                        "REQ_READING_VALUES",
                        arrayListOf(
                            "KVAH_READING_VALUE",
                            "KVAH_READING_MANUAL_VALUE",
                            "Max_Demand_READING_VALUE",
                            "Max_Demand_READING_MANUAL_VALUE",
                            "KVAH_OCR_FLAG",
                            "Max_Demand_OCR_FLAG",
                            "READINGS_MAP"
                        )
                    )

                    val typeKvah: String =
                        if(!calKVAH) {
                            if (kvahhManualReading == kvahhReading) "AUTO" else "MANUAL"
                        } else {
                            "CALCULATED"
                        }
                    //val kvahReadingForJson = if (kvahhManualReading == "none") kvahhReading else kvahhManualReading
                    val kvahReadingForJson =
                        if (kvahhManualReading == kvahhReading) kvahhReading else kvahhManualReading
                    Log.d("JSONVALUE", kvahReadingForJson.toString())
                    val statusKvah: Int = if (kvahhManualReading == kvahhReading) 0 else 1
                    val exValueKvah = if (kvahhReading == "Not Found") "" else kvahhReading
                    val prefs = requireContext()
                        .getSharedPreferences("app_prefs", Context.MODE_PRIVATE)

                    val meterMd = prefs.getString("meter_kva_cal" ,"")
                    val typeMd: String = if(!calKva && meterMd != "KVANOT") {
                        if (mdManualReading == mdReading) "AUTO" else "MANUAL"
                    }
                    else{
                        "CALCULATED"
                    }
                    val kwValue = if (mdManualReading == mdReading) mdReading else mdManualReading
                    val exValueKw = if (mdReading == "Not Found") "" else mdManualReading
                    val statusKw: Int = if (mdManualReading == mdReading) 0 else 1

//                    if (readings.contains("KW")) {
//                        jsonBuilder.addKVAH(
//                            value = kvahReadingForJson!!,
//                            exValue = exValueKvah!!,
//                            type = typeKvah,
//                            remark = kwhException ?: "",
//                            status = statusKvah
//                        ).addKW(
//                            value = kwValue!!,
//                            type = typeMd,
//                            exValue = exValueKw!!,
//                            remark = mdException ?: "",
//                            status = statusKw
//                        ).build()
//                        it.putExtra("READINGS_MAP", jsonBuilder.toString())
//                    }
//                    if (readings.contains("KVA")) {
//                        jsonBuilder.addKVAH(
//                            value = kvahReadingForJson!!,
//                            exValue = exValueKvah!!,
//                            type = typeKvah,
//                            remark = kwhException ?: "",
//                            status = statusKvah
//                        ).addKVA(
//                            value = kwValue!!,
//                            type = typeMd,
//                            exValue = exValueKw!!,
//                            remark = mdException ?: "",
//                            status = statusKw
//                        ).build()
//                    }

                    it.putExtra("KWH_READING_VALUE", kwhReading)
                    it.putExtra("KWH_READING_MANUAL_VALUE", kwhManualReading)
                    it.putExtra("KWH_OCR_FLAG", kwhOcrFlag)

                    it.putExtra("Max_Demand_READING_VALUE", mdReading)
                    it.putExtra("Max_Demand_READING_MANUAL_VALUE", mdManualReading)
                    it.putExtra("Max_Demand_OCR_FLAG", mdOcrFlag)

                    it.putStringArrayListExtra(
                        "REQ_READING_VALUES",
                        arrayListOf(
                            "KWH_READING_VALUE",
                            "KWH_READING_MANUAL_VALUE",
                            "Max_Demand_READING_VALUE",
                            "Max_Demand_READING_MANUAL_VALUE",
                            "KWH_OCR_FLAG",
                            "Max_Demand_OCR_FLAG",
                            "READINGS_MAP"
                        )
                    )

                    val typeKwh: String = if (kwhManualReading == kwhReading) "AUTO" else "MANUAL"
                    val kwhReadingForJson =
                        if (kwhManualReading == kwhReading) kwhReading else kwhManualReading
                    val statusKwh: Int = if (kwhManualReading == kwhReading) 0 else 1
                    val exValueKwh = if (kwhReading == "Not Found") "" else kwhReading

//                    val typeMd: String = if (mdManualReading == "none") "AUTO" else "MANUAL"
//                    val kwValue = if (mdManualReading == "none") mdReading else mdManualReading
//                    val exValueKw = if (mdManualReading == "Not Found") "" else kwhReading
//                    val statusKw: Int = if (mdManualReading == "none") 0 else 1

                    if (readings.contains("KW")) {

                        jsonBuilder.addEnergyData(
                            keyForEnergy = "KWH",
                            value = kwhReadingForJson!!,
                            exValue = exValueKwh!!,
                            type = typeKwh,
                            remark = abnormality ?: "",
                            status = statusKwh
                        ).addKW(
                            value = kwValue!!,
                            type = typeMd,
                            exValue = exValueKw!!,
                            remark = abnormality ?: "",
                            status = statusKw
                        ).addKVAH(
                            value = kvahReadingForJson!!,
                            exValue = exValueKvah!!,
                            type = typeKvah,
                            remark = kwhException ?: "",
                            status = statusKvah
                        )
                        Log.d("JSONDARA", jsonBuilder.toString())
//                        it.putExtra("READINGS_MAP", jsonBuilder.toString())
                    }

                    if (readings.contains("KVA")) {

                        jsonBuilder.addEnergyData(
                            keyForEnergy = "KWH",
                            value = kwhReadingForJson!!,
                            exValue = exValueKwh!!,
                            type = typeKwh,
                            remark = abnormality ?: "",
                            status = statusKwh
                        ).addKVA(
                            value = kwValue!!,
                            type = typeMd,
                            exValue = exValueKw!!,
                            remark = abnormality ?: "",
                            status = statusKw
                        ).addKVAH(
                            value = kvahReadingForJson!!,
                            exValue = exValueKvah!!,
                            type = typeKvah,
                            remark = kwhException ?: "",
                            status = statusKvah
                        )
                        Log.d("JSONDARA", jsonBuilder.toString())
//                        it.putExtra("READINGS_MAP", jsonBuilder.toString())

                    }


                }

//                if (containsPF){
//                    it.putExtra("KVAH_READING_VALUE", kvahhReading)
//                    it.putExtra("KVAH_READING_MANUAL_VALUE", kvahhManualReading)
//                    it.putExtra("KVAH_OCR_FLAG",kwhOcrFlag )
//
//                    it.putExtra("Max_Demand_READING_VALUE", mdReading)
//                    it.putExtra("Max_Demand_READING_MANUAL_VALUE", mdManualReading)
//                    it.putExtra("Max_Demand_OCR_FLAG", mdOcrFlag)
//
//                    it.putStringArrayListExtra("REQ_READING_VALUES",
//                        arrayListOf(
//                            "KVAH_READING_VALUE",
//                            "KVAH_READING_MANUAL_VALUE",
//                            "Max_Demand_READING_VALUE",
//                            "Max_Demand_READING_MANUAL_VALUE",
//                            "KVAH_OCR_FLAG",
//                            "Max_Demand_OCR_FLAG",
//                            "READINGS_MAP"
//                        )
//                    )
//
//                    val typeKvah: String = if (kvahhManualReading == kvahhReading) "AUTO" else "MANUAL"
//                    val kvahReadingForJson = if (kvahhManualReading == "none") kvahhReading else kvahhManualReading
//                    Log.d("JSONVALUE" , kvahReadingForJson.toString())
//                    val statusKvah: Int = if (kvahhManualReading == kvahhReading) 0 else 1
//                    val exValueKvah = if (kvahhReading == "Not Found") "" else kvahhReading
//
//                    val typeMd: String = if (mdManualReading == "none") "AUTO" else "MANUAL"
//                    val kwValue = if (mdManualReading == "none") mdReading else mdManualReading
//                    val exValueKw = if (mdReading == "Not Found") "" else mdReading
//                    val statusKw: Int = if (mdManualReading == "none") 0 else 1
//
//                    if(readings.contains("KW")){
//                        jsonBuilder.addKVAH(
//                            value = kvahReadingForJson!!,
//                            exValue = exValueKvah!!,
//                            type = typeKvah,
//                            remark = kwhException?:"",
//                            status = statusKvah
//                        ).addKW(
//                            value = kwValue!!,
//                            type = typeMd,
//                            exValue = exValueKw!!,
//                            remark = mdException?:"",
//                            status = statusKw
//                        ).build()
//                        it.putExtra("READINGS_MAP",jsonBuilder.toString())
//                    }
//                    if(readings.contains("KVA")){
//                        jsonBuilder.addKVAH(
//                            value = kvahReadingForJson!!,
//                            exValue = exValueKvah!!,
//                            type = typeKvah,
//                            remark = kwhException?:"",
//                            status = statusKvah
//                        ).addKVA(
//                            value = kwValue!!,
//                            type = typeMd,
//                            exValue = exValueKw!!,
//                            remark = mdException?:"",
//                            status = statusKw
//                        ).build()
//                        it.putExtra("READINGS_MAP",jsonBuilder.toString())
//                    }
//
//
//                }else{
//
//                    it.putExtra("KVAH_READING_VALUE", kvahhReading)
//                    it.putExtra("KVAH_READING_MANUAL_VALUE", kvahhManualReading)
//                    it.putExtra("KVAH_OCR_FLAG",kwhOcrFlag )
//
//                    it.putExtra("Max_Demand_READING_VALUE", mdReading)
//                    it.putExtra("Max_Demand_READING_MANUAL_VALUE", mdManualReading)
//                    it.putExtra("Max_Demand_OCR_FLAG", mdOcrFlag)
//
//                    it.putExtra("Power_Factor_READING_VALUE", pfReading)
//                    it.putExtra("Power_Factor_READING_MANUAL_VALUE", pfManualReading)
//                    it.putExtra("Power_Factor_OCR_FLAG", pfOcrFlag)
//
//
//                    it.putStringArrayListExtra("REQ_READING_VALUES",
//                        arrayListOf(
//                            "KVAH_READING_VALUE",
//                            "KVAH_READING_MANUAL_VALUE",
//                            "Max_Demand_READING_VALUE",
//                            "Max_Demand_READING_MANUAL_VALUE",
//                            "Power_Factor_READING_VALUE",
//                            "Power_Factor_READING_MANUAL_VALUE",
//                            "Max_Demand_OCR_FLAG",
//                            "Power_Factor_OCR_FLAG",
//                            "READINGS_MAP"
//                        )
//                    )
//
//                    val typeKwh: String = if (kvahhManualReading == kvahhReading ) "AUTO" else "MANUAL"
//                    val kvahReadingForJson = if (kvahhManualReading == "") kvahhReading else kvahhManualReading
//                    val statusKwh: Int = if (kvahhManualReading == "") 0 else 1
//                    val exValueKwh = if (kvahhReading == "Not Found") "" else kvahhReading
//                    Log.d("JSONVALUE" , kvahReadingForJson.toString())
//
//                    val typeMd: String = if (mdManualReading == "none") "AUTO" else "MANUAL"
//                    val kwValue = if (mdManualReading == "none") mdReading else mdManualReading
//                    val exValueKw = if (mdReading == "Not Found") "" else mdReading
//                    val statusKw: Int = if (mdManualReading == "none") 0 else 1
//
//                    val typePF: String = if (pfManualReading == "none") "AUTO" else "MANUAL"
//                    val pfValue = if (pfManualReading == "none") pfReading else pfManualReading
//                    val exValuePf = if (pfManualReading == "Not Found") "" else pfReading
//                    val statusPf: Int = if (pfManualReading == "none") 0 else 1
//
//
//                    if(readings.contains("KW")){
//                        jsonBuilder.addKVAH(
//                            value = kvahReadingForJson!!,
//                            exValue = exValueKwh!!,
//                            type = typeKwh,
//                            remark = kwhException?:"",
//                            status = statusKwh
//                        ).addKW(
//                            value = kwValue!!,
//                            type = typeMd,
//                            exValue = exValueKw!!,
//                            remark = mdException?:"",
//                            status = statusKw
//                        ).addPF(
//                            value = pfValue!!,
//                            type = typePF,
//                            exValue = exValuePf!!,
//                            remark = pfException?:"",
//                            status = statusPf
//                        ).build()
//                        it.putExtra("READINGS_MAP",jsonBuilder.toString())
//                    }
//
//                    if(readings.contains("KVA")){
//                        jsonBuilder.addKVAH(
//                            value = kvahReadingForJson!!,
//                            exValue = exValueKwh!!,
//                            type = typeKwh,
//                            remark = kwhException?:"",
//                            status = statusKwh
//                        ).addKVA(
//                            value = kwValue!!,
//                            type = typeMd,
//                            exValue = exValueKw!!,
//                            remark = mdException?:"",
//                            status = statusKw
//                        ).addPF(
//                            value = pfValue!!,
//                            type = typePF,
//                            exValue = exValuePf!!,
//                            remark = pfException?:"",
//                            status = statusPf
//                        ).build()
//                        it.putExtra("READINGS_MAP",jsonBuilder.toString())
//                    }
//
//
//                }


                else {

                    it.putExtra("KVAH_READING_VALUE", kvahhReading)
                    it.putExtra("KVAH_READING_MANUAL_VALUE", kvahhManualReading)
                    it.putExtra("KVAH_OCR_FLAG", kwhOcrFlag)

                    it.putExtra("Max_Demand_READING_VALUE", mdReading)
                    it.putExtra("Max_Demand_READING_MANUAL_VALUE", mdManualReading)
                    it.putExtra("Max_Demand_OCR_FLAG", mdOcrFlag)

                    it.putStringArrayListExtra(
                        "REQ_READING_VALUES",
                        arrayListOf(
                            "KVAH_READING_VALUE",
                            "KVAH_READING_MANUAL_VALUE",
                            "Max_Demand_READING_VALUE",
                            "Max_Demand_READING_MANUAL_VALUE",
                            "KVAH_OCR_FLAG",
                            "Max_Demand_OCR_FLAG",
                            "READINGS_MAP"
                        )
                    )

                    val typeKvah: String =
                        if(!calKVAH) {
                            if (kvahhManualReading == kvahhReading) "AUTO" else "MANUAL"
                        } else {
                            "CALCULATED"
                        }
                    val kvahReadingForJson =
                        if (kvahhManualReading == kvahhReading) kvahhReading else kvahhManualReading
                    Log.d("JSONVALUE", kvahReadingForJson.toString())
                    val statusKvah: Int = if (kvahhManualReading == kvahhReading) 0 else 1
                    val exValueKvah = if (kvahhReading == "Not Found") "" else kvahhReading

//                    val typeMd: String = if (mdManualReading == "none") "AUTO" else "MANUAL"
//                    val kwValue = if (mdManualReading == "none") mdReading else mdManualReading
//                    val exValueKw = if (mdReading == "Not Found") "" else mdReading
//                    val statusKw: Int = if (mdManualReading == "none") 0 else 1


                    it.putExtra("KWH_READING_VALUE", kwhReading)
                    it.putExtra("KWH_READING_MANUAL_VALUE", kwhManualReading)
                    it.putExtra("KWH_OCR_FLAG", kwhOcrFlag)


                    it.putExtra("Max_Demand_READING_VALUE", mdReading)
                    it.putExtra("Max_Demand_READING_MANUAL_VALUE", mdManualReading)
                    it.putExtra("Max_Demand_OCR_FLAG", mdOcrFlag)


                    it.putExtra("Power_Factor_READING_VALUE", pfReading)
                    it.putExtra("Power_Factor_READING_MANUAL_VALUE", pfManualReading)
                    it.putExtra("Power_Factor_OCR_FLAG", pfOcrFlag)


                    it.putStringArrayListExtra(
                        "REQ_READING_VALUES",
                        arrayListOf(
                            "KWH_READING_VALUE",
                            "KWH_READING_MANUAL_VALUE",
                            "Max_Demand_READING_VALUE",
                            "Max_Demand_READING_MANUAL_VALUE",
                            "Power_Factor_READING_VALUE",
                            "Power_Factor_READING_MANUAL_VALUE",
                            "KWH_OCR_FLAG",
                            "Max_Demand_OCR_FLAG",
                            "Power_Factor_OCR_FLAG",
                            "READINGS_MAP"
                        )
                    )
                    val prefs = requireContext()
                        .getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
                    val typeKwh: String = if (kwhManualReading == kwhReading) "AUTO" else "MANUAL"
                    val kwhReadingForJson =
                        if (kwhManualReading == kwhReading) kwhReading else kwhManualReading
                    val statusKwh: Int = if (kwhManualReading == kwhReading) 0 else 1
                    val exValueKwh = if (kwhReading == "Not Found") "" else kwhReading

                    val meterMd = prefs.getString("meter_kva_cal" ,"")
                    val typeMd: String = if(!calKva && meterMd != "KVANOT") {
                        if (mdManualReading == mdReading) "AUTO" else "MANUAL"
                    }
                    else{
                        "CALCULATED"
                    }
                    val kwValue = if (mdManualReading == mdReading) mdReading else mdManualReading
                    val exValueKw = if (mdManualReading == "Not Found") "" else mdReading
                    val statusKw: Int = if (mdManualReading == mdReading) 0 else 1

                    val meterPf = prefs.getString("meter_pf" ,"")
                    val typePF = if(meterPf == "PFNOT"){
                         "CALCULATED"
                    } else {
                        if (pfManualReading == pfReading) "AUTO" else "MANUAL"
                    }
//                    val typePF: String = if (pfManualReading == pfReading) "AUTO" else "MANUAL"
                    val pfValue = if (pfManualReading == pfReading) pfReading else pfManualReading
                    val exValuePf = if (pfManualReading == "Not Found") "" else pfReading
                    val statusPf: Int = if (pfManualReading == pfReading) 0 else 1

                    if (readings.contains("KW")) {

                        jsonBuilder.addEnergyData(
                            keyForEnergy = "KWH",
                            value = kwhReadingForJson!!,
                            exValue = exValueKwh!!,
                            type = typeKwh,
                            remark = kwhException ?: "",
                            status = statusKwh
                        ).addKW(
                            value = kwValue!!,
                            type = typeMd,
                            exValue = exValueKw!!,
                            remark = mdException ?: "",
                            status = statusKw
                        ).addPF(
                            value = pfValue!!,
                            type = typePF,
                            exValue = exValuePf!!,
                            remark = pfException ?: "",
                            status = statusPf
                        ).addKVAH(
                            value = kvahReadingForJson!!,
                            exValue = exValueKvah!!,
                            type = typeKvah,
                            remark = kwhException ?: "",
                            status = statusKvah
                        )
//                        it.putExtra("READINGS_MAP", jsonBuilder.toString())
                    }

                    if (readings.contains("KVA")) {
                        jsonBuilder.addEnergyData(
                            keyForEnergy = "KWH",
                            value = kwhReadingForJson!!,
                            exValue = exValueKwh!!,
                            type = typeKwh,
                            remark = kwhException ?: "",
                            status = statusKwh
                        ).addKVA(
                            value = kwValue!!,
                            type = typeMd,
                            exValue = exValueKw!!,
                            remark = mdException ?: "",
                            status = statusKw
                        ).addPF(
                            value = pfValue!!,
                            type = typePF,
                            exValue = exValuePf!!,
                            remark = pfException ?: "",
                            status = statusPf
                        ).addKVAH(
                            value = kvahReadingForJson!!,
                            exValue = exValueKvah!!,
                            type = typeKvah,
                            remark = kwhException ?: "",
                            status = statusKvah
                        )
//                        it.putExtra("READINGS_MAP", jsonBuilder.toString())
                    }

                }

            }

            if (readings.contains("KWH") && !readings.contains("KVAH")) {
                if (containsPF) {
                    it.putExtra("KWH_READING_VALUE", kwhReading)
                    it.putExtra("KWH_READING_MANUAL_VALUE", kwhManualReading)
                    it.putExtra("KWH_OCR_FLAG", kwhOcrFlag)

//                    if (eKwhReading!!.isNotEmpty()) {
//                        it.putExtra("EKWH_READING_VALUE", eKwhReading)
//                        it.putExtra("EKWH_READING_MANUAL_VALUE", eKwhManualReading)
////                        it.putExtra("EKWH_OCR_FLAG", eKwhOcrFlag)
//                    }

                    it.putExtra("Max_Demand_READING_VALUE", mdReading)
                    it.putExtra("Max_Demand_READING_MANUAL_VALUE", mdManualReading)
                    it.putExtra("Max_Demand_OCR_FLAG", mdOcrFlag)

                    it.putStringArrayListExtra(
                        "REQ_READING_VALUES",
                        arrayListOf(
                            "KWH_READING_VALUE",
                            "KWH_READING_MANUAL_VALUE",
//                            "EKWH_READING_VALUE",
//                            "EKWH_READING_MANUAL_VALUE",
                            "Max_Demand_READING_VALUE",
                            "Max_Demand_READING_MANUAL_VALUE",
                            "KWH_OCR_FLAG",
                            "Max_Demand_OCR_FLAG",
                            "READINGS_MAP"
                        )
                    )

                    val typeKwh: String = if (kwhManualReading == kwhReading) "AUTO" else "MANUAL"
                    val kwhReadingForJson =
                        if (kwhManualReading == kwhReading) kwhReading else kwhManualReading
                    val statusKwh: Int = if (kwhManualReading == kwhReading) 0 else 1
                    val exValueKwh = if (kwhReading == "Not Found") "" else kwhReading
//                    val typeEKwh =
//                        if (eKwhManualReading == eKwhReading) "AUTO"
//                        else "MANUAL"
//
//                    val ekwhReadingForJson =
//                        if (eKwhManualReading == eKwhReading)
//                            eKwhReading
//                        else
//                            eKwhManualReading
//
//                    val statusEKwh =
//                        if (eKwhManualReading == eKwhReading) 0
//                        else 1
//
//                    val exValueEKwh =
//                        if (eKwhReading == "Not Found") ""
//                        else eKwhReading

                    val prefs = requireContext()
                        .getSharedPreferences("app_prefs", Context.MODE_PRIVATE)


                    val meterMd = prefs.getString("meter_kva_cal" ,"")
                    val typeMd: String = if(!calKva && meterMd != "KVANOT") {
                        if (mdManualReading == mdReading) "AUTO" else "MANUAL"
                    }
                    else{
                        "CALCULATED"
                    }
                    val kwValue = if (mdManualReading == mdReading) mdReading else mdManualReading
                    val exValueKw = if (mdManualReading == "Not Found") "" else mdReading
                    val statusKw: Int = if (mdManualReading == mdReading) 0 else 1


                    if (readings.contains("KW")) {
                        jsonBuilder.addEnergyData(
                            keyForEnergy = "KWH",
                            value = kwhReadingForJson!!,
                            exValue = exValueKwh!!,
                            type = typeKwh,
                            remark = abnormality ?: "",
                            status = statusKwh
                        ).addKW(
                            value = kwValue!!,
                            type = typeMd,
                            exValue = exValueKw!!,
                            remark = abnormality ?: "",
                            status = statusKw
                        )
//                        it.putExtra("READINGS_MAP", jsonBuilder.toString())
                    }
                    if (readings.contains("KVA")) {
                        jsonBuilder.addEnergyData(
                            keyForEnergy = "KWH",
                            value = kwhReadingForJson!!,
                            exValue = exValueKwh!!,
                            type = typeKwh,
                            remark = abnormality ?: "",
                            status = statusKwh
                        )
                            .addKVA(
                                value = kwValue!!,
                                type = typeMd,
                                exValue = exValueKw!!,
                                remark = abnormality ?: "",
                                status = statusKw
                            )
//                        it.putExtra("READINGS_MAP", jsonBuilder.toString())
                    }

                    // Json response for the KJ category
                    if (!readings.contains("KVA") && !readings.contains("KW")) {
                        jsonBuilder.addEnergyData(
                            keyForEnergy = "KWH",
                            value = kwhReadingForJson!!,
                            exValue = exValueKwh!!,
                            type = typeKwh,
                            remark = abnormality ?: "",
                            status = statusKwh
                        )
//                        it.putExtra("READINGS_MAP", jsonBuilder.toString())
                    }


                } else {
                    it.putExtra("KWH_READING_VALUE", kwhReading)
                    it.putExtra("KWH_READING_MANUAL_VALUE", kwhManualReading)
                    it.putExtra("KWH_OCR_FLAG", kwhOcrFlag)


                    it.putExtra("Max_Demand_READING_VALUE", mdReading)
                    it.putExtra("Max_Demand_READING_MANUAL_VALUE", mdManualReading)
                    it.putExtra("Max_Demand_OCR_FLAG", mdOcrFlag)


                    it.putExtra("Power_Factor_READING_VALUE", pfReading)
                    it.putExtra("Power_Factor_READING_MANUAL_VALUE", pfManualReading)
                    it.putExtra("Power_Factor_OCR_FLAG", pfOcrFlag)

                    it.putStringArrayListExtra(
                        "REQ_READING_VALUES",
                        arrayListOf(
                            "KWH_READING_VALUE",
                            "KWH_READING_MANUAL_VALUE",
                            "Max_Demand_READING_VALUE",
                            "Max_Demand_READING_MANUAL_VALUE",
                            "Power_Factor_READING_VALUE",
                            "Power_Factor_READING_MANUAL_VALUE",
                            "KWH_OCR_FLAG",
                            "Max_Demand_OCR_FLAG",
                            "Power_Factor_OCR_FLAG",
                            "READINGS_MAP"
                        )
                    )
                    val prefs = requireContext()
                        .getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
                    val typeKwh: String = if (kwhManualReading == kwhReading) "AUTO" else "MANUAL"
                    val kwhReadingForJson =
                        if (kwhManualReading == kwhReading) kwhReading else kwhManualReading
                    val statusKwh: Int = if (kwhManualReading == kwhReading) 0 else 1
                    val exValueKwh = if (kwhReading == "Not Found") "" else kwhReading



                    val meterMd = prefs.getString("meter_kva_cal" ,"")
                    val typeMd: String = if(!calKva && meterMd != "KVANOT") {
                        if (mdManualReading == mdReading) "AUTO" else "MANUAL"
                    }
                    else{
                        "CALCULATED"
                    }
                    val kwValue = if (mdManualReading == mdReading) mdReading else mdManualReading
                    val exValueKw = if (mdManualReading == "Not Found") "" else mdReading
                    val statusKw: Int = if (mdManualReading == mdReading) 0 else 1

                    val meterPf = prefs.getString("meter_pf" ,"")
                    val typePF = if(meterPf == "PFNOT"){
                        "CALCULATED"
                    } else {
                        if (pfManualReading == pfReading) "AUTO" else "MANUAL"
                    }
                    val pfValue = if (pfManualReading == pfReading) pfReading else pfManualReading
                    val exValuePf = if (pfManualReading == "Not Found") "" else pfReading
                    val statusPf: Int = if (pfManualReading == pfReading) 0 else 1

                    if (readings.contains("KW")) {
                        jsonBuilder.addEnergyData(
                            keyForEnergy = "KWH",
                            value = kwhReadingForJson!!,
                            exValue = exValueKwh!!,
                            type = typeKwh,
                            remark = kwhException ?: "",
                            status = statusKwh
                        ).addKW(
                            value = kwValue!!,
                            type = typeMd,
                            exValue = exValueKw!!,
                            remark = mdException ?: "",
                            status = statusKw
                        ).addPF(
                            value = pfValue!!,
                            type = typePF,
                            exValue = exValuePf!!,
                            remark = pfException ?: "",
                            status = statusPf
                        )
//                        it.putExtra("READINGS_MAP", jsonBuilder.toString())
                    }

                    if (readings.contains("KVA")) {
                        jsonBuilder.addEnergyData(
                            keyForEnergy = "KWH",
                            value = kwhReadingForJson!!,
                            exValue = exValueKwh!!,
                            type = typeKwh,
                            remark = kwhException ?: "",
                            status = statusKwh
                        ).addKVA(
                            value = kwValue!!,
                            type = typeMd,
                            exValue = exValueKw!!,
                            remark = mdException ?: "",
                            status = statusKw
                        ).addPF(
                            value = pfValue!!,
                            type = typePF,
                            exValue = exValuePf!!,
                            remark = pfException ?: "",
                            status = statusPf
                        )
//                        it.putExtra("READINGS_MAP", jsonBuilder.toString())
                    }

                }
            }



            if (status == "Door Locked") {
                // schema with empty values
                jsonBuilder.addEnergyData(
                    keyForEnergy = "KWH",
                    value = "",
                    exValue = "",
                    type = "",
                    remark = "",
                    status = 0
                ).addKW(
                    value = "",
                    type = "",
                    exValue = "",
                    remark = "",
                    status = 0
                ).addPF(
                    value = "",
                    type = "",
                    exValue = "",
                    remark = "",
                    status = 0
                ).addKVAH(
                    value = "",
                    exValue = "",
                    type = "",
                    remark = "",
                    status = 0
                ).addKVA(
                    value = "",
                    type = "",
                    exValue = "",
                    remark = "",
                    status = 0
                )
//                it.putExtra("READINGS_MAP", jsonBuilder.toString())
            }

            if (status == "Meter Defective") {
                // schema with the empty values json
                jsonBuilder.addEnergyData(
                    keyForEnergy = "KWH",
                    value = "",
                    exValue = "",
                    type = "",
                    remark = "",
                    status = 0
                ).addKW(
                    value = "",
                    type = "",
                    exValue = "",
                    remark = "",
                    status = 0
                ).addPF(
                    value = "",
                    type = "",
                    exValue = "",
                    remark = "",
                    status = 0
                ).addKVAH(
                    value = "",
                    exValue = "",
                    type = "",
                    remark = "",
                    status = 0
                ).addKVA(
                    value = "",
                    type = "",
                    exValue = "",
                    remark = "",
                    status = 0
                )
//                it.putExtra("READINGS_MAP", jsonBuilder.toString())
            } else if (readings.contains("KVAH") && !readings.contains("KWH")) {
                if (containsPF) {
                    it.putExtra("KVAH_READING_VALUE", kwhReading)
                    it.putExtra("KVAH_READING_MANUAL_VALUE", kwhManualReading)
                    it.putExtra("KVAH_OCR_FLAG", kwhOcrFlag)

                    it.putExtra("Max_Demand_READING_VALUE", mdReading)
                    it.putExtra("Max_Demand_READING_MANUAL_VALUE", mdManualReading)
                    it.putExtra("Max_Demand_OCR_FLAG", mdOcrFlag)

                    it.putStringArrayListExtra(
                        "REQ_READING_VALUES",
                        arrayListOf(
                            "KVAH_READING_VALUE",
                            "KVAH_READING_MANUAL_VALUE",
                            "Max_Demand_READING_VALUE",
                            "Max_Demand_READING_MANUAL_VALUE",
                            "KVAH_OCR_FLAG",
                            "Max_Demand_OCR_FLAG",
                            "READINGS_MAP"
                        )
                    )

                    val typeKvah: String =
                        if(!calKVAH) {
                            if (kvahhManualReading == kvahhReading) "AUTO" else "MANUAL"
                        } else {
                            "CALCULATED"
                        }
                    val kvahReadingForJson =
                        if (kwhManualReading == kwhReading) kwhReading else kwhManualReading
                    val statusKvah: Int = if (kwhManualReading == kwhReading) 0 else 1
                    val exValueKvah = if (kwhReading == "Not Found") "" else kwhReading
                    val prefs = requireContext()
                        .getSharedPreferences("app_prefs", Context.MODE_PRIVATE)


                    val meterMd = prefs.getString("meter_kva_cal" ,"")
                    val typeMd: String = if(!calKva && meterMd != "KVANOT") {
                        if (mdManualReading == mdReading) "AUTO" else "MANUAL"
                    }
                    else{
                        "CALCULATED"
                    }
                    val kwValue = if (mdManualReading == mdReading) mdReading else mdManualReading
                    val exValueKw = if (mdReading == "Not Found") "" else mdManualReading
                    val statusKw: Int = if (mdManualReading == mdReading) 0 else 1


                    if (readings.contains("KW")) {
                        jsonBuilder.addEnergyData(
                            keyForEnergy = "KVAH",
                            value = kvahReadingForJson!!,
                            exValue = exValueKvah!!,
                            type = typeKvah,
                            remark = kwhException ?: "",
                            status = statusKvah
                        ).addKW(
                            value = kwValue!!,
                            type = typeMd,
                            exValue = exValueKw!!,
                            remark = mdException ?: "",
                            status = statusKw
                        )
//                        it.putExtra("READINGS_MAP", jsonBuilder.toString())
                    }

                    if (readings.contains("KVA")) {
                        jsonBuilder.addEnergyData(
                            keyForEnergy = "KVAH",
                            value = kvahReadingForJson!!,
                            exValue = exValueKvah!!,
                            type = typeKvah,
                            remark = kwhException ?: "",
                            status = statusKvah
                        ).addKVA(
                            value = kwValue!!,
                            type = typeMd,
                            exValue = exValueKw!!,
                            remark = mdException ?: "",
                            status = statusKw
                        )
//                        it.putExtra("READINGS_MAP", jsonBuilder.toString())
                    }

                } else {

                    it.putExtra("KVAH_READING_VALUE", kwhReading)
                    it.putExtra("KVAH_READING_MANUAL_VALUE", kwhManualReading)
                    it.putExtra("KVAH_OCR_FLAG", kwhOcrFlag)

                    it.putExtra("Max_Demand_READING_VALUE", mdReading)
                    it.putExtra("Max_Demand_READING_MANUAL_VALUE", mdManualReading)
                    it.putExtra("Max_Demand_OCR_FLAG", mdOcrFlag)

                    it.putExtra("Power_Factor_READING_VALUE", pfReading)
                    it.putExtra("Power_Factor_READING_MANUAL_VALUE", pfManualReading)
                    it.putExtra("Power_Factor_OCR_FLAG", pfOcrFlag)

                    it.putStringArrayListExtra(
                        "REQ_READING_VALUES",
                        arrayListOf(
                            "KVAH_READING_VALUE",
                            "KVAH_READING_MANUAL_VALUE",
                            "Max_Demand_READING_VALUE",
                            "Max_Demand_READING_MANUAL_VALUE",
                            "Power_Factor_READING_VALUE",
                            "Power_Factor_READING_MANUAL_VALUE",
                            "Max_Demand_OCR_FLAG",
                            "Power_Factor_OCR_FLAG",
                            "READINGS_MAP"
                        )
                    )
                    val prefs = requireContext()
                        .getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
                    val typeKwh: String = if (kwhManualReading == kwhReading) "AUTO" else "MANUAL"


                    val kwhReadingForJson =
                        if (kwhManualReading == kwhReading) kwhReading else kwhManualReading
                    val statusKwh: Int = if (kwhManualReading == kwhReading) 0 else 1
                    val exValueKwh = if (kwhReading == "Not Found") "" else kwhReading


                    val meterMd = prefs.getString("meter_kva_cal" ,"")
                    val typeMd: String = if(!calKva && meterMd != "KVANOT") {
                        if (mdManualReading == mdReading) "AUTO" else "MANUAL"
                    }
                    else{
                        "CALCULATED"
                    }
                    val kwValue = if (mdManualReading == mdReading) mdReading else mdManualReading
                    val exValueKw = if (mdReading == "Not Found") "" else mdManualReading
                    val statusKw: Int = if (mdManualReading == mdReading) 0 else 1

                    val meterPf = prefs.getString("meter_pf" ,"")
                    val typePF = if(meterPf == "PFNOT"){
                        "CALCULATED"
                    } else {
                        if (pfManualReading == pfReading) "AUTO" else "MANUAL"
                    }
                    val pfValue = if (pfManualReading == pfReading) pfReading else pfManualReading
                    val exValuePf = if (pfManualReading == "Not Found") "" else pfReading
                    val statusPf: Int = if (pfManualReading == pfReading) 0 else 1

                    if (readings.contains("KW")) {
                        jsonBuilder.addEnergyData(
                            keyForEnergy = "KVAH",
                            value = kwhReadingForJson!!,
                            exValue = exValueKwh!!,
                            type = typeKwh,
                            remark = kwhException ?: "",
                            status = statusKwh
                        ).addKW(
                            value = kwValue!!,
                            type = typeMd,
                            exValue = exValueKw!!,
                            remark = mdException ?: "",
                            status = statusKw
                        ).addPF(
                            value = pfValue!!,
                            type = typePF,
                            exValue = exValuePf!!,
                            remark = pfException ?: "",
                            status = statusPf
                        )
//                        it.putExtra("READINGS_MAP", jsonBuilder.toString())
                    }

                    if (readings.contains("KVA")) {
                        jsonBuilder.addEnergyData(
                            keyForEnergy = "KVAH",
                            value = kwhReadingForJson!!,
                            exValue = exValueKwh!!,
                            type = typeKwh,
                            remark = kwhException ?: "",
                            status = statusKwh
                        ).addKVA(
                            value = kwValue!!,
                            type = typeMd,
                            exValue = exValueKw!!,
                            remark = mdException ?: "",
                            status = statusKw
                        ).addPF(
                            value = pfValue!!,
                            type = typePF,
                            exValue = exValuePf!!,
                            remark = pfException ?: "",
                            status = statusPf
                        )
//                        it.putExtra("READINGS_MAP", jsonBuilder.toString())
                    }

                }

            }

            if (readings.size == 2 && readings.contains("KWH") && readings.contains("PF") && eKwhReading.isNullOrEmpty() &&
                eKvahReading.isNullOrEmpty()
            ) {

                it.putExtra("KWH_READING_VALUE", kwhReading)
                it.putExtra("KWH_READING_MANUAL_VALUE", kwhManualReading)
                it.putExtra("KWH_OCR_FLAG", kwhOcrFlag)




                it.putExtra("Power_Factor_READING_VALUE", pfReading)
                it.putExtra("Power_Factor_READING_MANUAL_VALUE", pfManualReading)
                it.putExtra("Power_Factor_OCR_FLAG", pfOcrFlag)

                it.putStringArrayListExtra(
                    "REQ_READING_VALUES",
                    arrayListOf(
                        "KWH_READING_VALUE",
                        "KWH_READING_MANUAL_VALUE",
                        "Max_Demand_READING_VALUE",
                        "Max_Demand_READING_MANUAL_VALUE",
                        "Power_Factor_READING_VALUE",
                        "Power_Factor_READING_MANUAL_VALUE",
                        "KWH_OCR_FLAG",
                        "Max_Demand_OCR_FLAG",
                        "Power_Factor_OCR_FLAG",
                        "READINGS_MAP"
                    )
                )


                val typeKwh: String = if (kwhManualReading == kwhReading) "AUTO" else "MANUAL"
                val kwhReadingForJson =
                    if (kwhManualReading == kwhReading) kwhReading else kwhManualReading
                val statusKwh: Int = if (kwhManualReading == kwhReading) 0 else 1
                val exValueKwh = if (kwhReading == "Not Found") "" else kwhReading

                val prefs = requireContext()
                    .getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
                val meterPf = prefs.getString("meter_pf" ,"")
                val typePF = if(meterPf == "PFNOT"){
                    "CALCULATED"
                } else {
                    if (pfManualReading == pfReading) "AUTO" else "MANUAL"
                }
                val pfValue = if (pfManualReading == pfReading) pfReading else pfManualReading
                val exValuePf = if (pfManualReading == "Not Found") "" else pfReading
                val statusPf: Int = if (pfManualReading == pfReading) 0 else 1

                jsonBuilder.addEnergyData(
                    keyForEnergy = "KWH",
                    value = kwhReadingForJson!!,
                    exValue = exValueKwh!!,
                    type = typeKwh,
                    remark = kwhException ?: "",
                    status = statusKwh
                ).addPF(
                    value = pfValue!!,
                    type = typePF,
                    exValue = exValuePf!!,
                    remark = pfException ?: "",
                    status = statusPf
                )
//                it.putExtra("READINGS_MAP", jsonBuilder.toString())


            }

            val dummyImageUri = copyAssetImageToCache()

            val originalFile = File(URI(kwhImage))

            val outputDirectory = (requireActivity() as MainActivity).getOutputDirectory()

            val safeFile = File(
                outputDirectory,
                "upload_kwh${
                    java.text.SimpleDateFormat(
                        "yyyy-MM-dd-HH-mm-ss-SSS",
                        Locale.getDefault()
                    ).format(Date())
                }.jpg"
            )
            originalFile.copyTo(safeFile, overwrite = true)

            kwhImage = if (safeFile.exists()) addLatLongToImageAtBottom(
                safeFile.toURI().toString(),
                latitude!!,
                longitude!!
            )
            else addLatLongToImageAtBottom(originalFile.toURI().toString(), latitude!!, longitude!!)

            Log.i("NEW_PATH", kwhImage.toString())

            val shareFile = File(
                outputDirectory,
                "share_kwh${
                    java.text.SimpleDateFormat(
                        "yyyy-MM-dd-HH-mm-ss-SSS",
                        Locale.getDefault()
                    ).format(Date())
                }.jpg"
            )
            safeFile.copyTo(shareFile, overwrite = true)

            val imageUri = FileProvider.getUriForFile(
                requireContext(),
                "com.sujanix.truereadlink.fileprovider",
                shareFile
            )
            val readings =
                intent.extras?.getStringArray("REQ_READING_VALUES")?.toList() ?: emptyList()

            // 1. KWH image index at 0.
            //val kwh = if (readingType =="KWH") imageUri else dummyImageUri
            Log.d("KWHHIMGG", kwhImage.toString())
            val kwh = if (kwhImage?.isNotEmpty() == true) imageUri else dummyImageUri!!


            val kwhUri = resizeAndStoreImage(requireContext(), kwh)
            val clipData =
                ClipData.newUri((activity as MainActivity).contentResolver, "null", kwhUri)

            // at index 1

            var kvahUri = if (kvahhhImage?.isNotEmpty() == true) {
                val kvahOriginal = File(URI(kvahhhImage))

                val kvahSafe = File(
                    outputDirectory,
                    "upload_kvah_${
                        java.text.SimpleDateFormat(
                            "yyyy-MM-dd-HH-mm-ss-SSS",
                            Locale.getDefault()
                        ).format(Date())
                    }.jpg"
                )
                kvahOriginal.copyTo(kvahSafe, overwrite = true)

                kvahhhImage =
                    if (kvahSafe.exists()) addLatLongToImageAtBottom(
                        kvahSafe.toURI().toString(),
                        latitude!!,
                        longitude!!
                    )  // ⭐ store safe path
                    else addLatLongToImageAtBottom(
                        kvahOriginal.toURI().toString(),
                        latitude!!,
                        longitude!!
                    )

                val kvahShare = File(
                    outputDirectory,
                    "share_kvah_${
                        java.text.SimpleDateFormat(
                            "yyyy-MM-dd-HH-mm-ss-SSS",
                            Locale.getDefault()
                        ).format(Date())
                    }.jpg"
                )
                kvahSafe.copyTo(kvahShare, overwrite = true)

                val imageUri2 = FileProvider.getUriForFile(
                    requireContext(),
                    "com.sujanix.truereadlink.fileprovider",
                    kvahShare
                )
                resizeAndStoreImage(requireContext(), imageUri2)


//                clipData.addItem(ClipData.Item(imageUri2))
            } else {
                Log.i("Check for Image", "$dummyImageUri")
//                resizeAndStoreImage(requireContext(), dummyImageUri)
//                clipData.addItem(ClipData.Item(dummyImageUri))
                null
            }
            if (kvahUri != null) {
                clipData.addItem(ClipData.Item(kvahUri))
            } else {
                clipData.addItem(ClipData.Item(null as Uri?))
            }


//            val kvahIm = readings.contains("KVAH")
//            val kvah = if (kvahIm) imageUri2 else dummyImageUri

            // at index 2
            ///// temporaray changes ibshar


            val mdImage = if (mdImage?.isNotEmpty() == true) {
                val mdOriginal = File(URI(mdImage))
                val safeMDFile = File(
                    outputDirectory,
                    "upload_md${
                        java.text.SimpleDateFormat(
                            "yyyy-MM-dd-HH-mm-ss-SSS",
                            Locale.getDefault()
                        ).format(Date())
                    }.jpg"
                )
                mdOriginal.copyTo(safeMDFile, overwrite = true)

                mdImage = if (safeMDFile.exists()) addLatLongToImageAtBottom(
                    safeMDFile.toURI().toString(), latitude!!, longitude!!
                )
                else addLatLongToImageAtBottom(
                    mdOriginal.toURI().toString(),
                    latitude!!,
                    longitude!!
                )
                Log.i("NEW_PATH", mdImage.toString())

                val shareMDFile = File(
                    outputDirectory,
                    "share_md${
                        java.text.SimpleDateFormat(
                            "yyyy-MM-dd-HH-mm-ss-SSS",
                            Locale.getDefault()
                        ).format(Date())
                    }.jpg"
                )
                safeMDFile.copyTo(shareMDFile, overwrite = true)
                val mdImage = FileProvider.getUriForFile(
                    requireContext(),
                    "com.sujanix.truereadlink.fileprovider",
                    shareMDFile
                )
                mdImage
//                resizeAndStoreImage(requireContext(),mdImage)
//                clipData.addItem(ClipData.Item(mdImage))
            } else {
//                resizeAndStoreImage(requireContext(),dummyImageUri)
//                clipData.addItem(ClipData.Item(dummyImageUri))
                null
            }

            if (mdImage != null) {
                clipData.addItem(ClipData.Item(mdImage))
            } else {
                clipData.addItem(ClipData.Item(null as Uri?))
            }


            // at index 3
            val pfImage = if (pfImage?.isNotEmpty() == true) {
                val pfOriginal = File(URI(pfImage))
                val safePFFile = File(
                    outputDirectory,
                    "upload_pf${
                        java.text.SimpleDateFormat(
                            "yyyy-MM-dd-HH-mm-ss-SSS",
                            Locale.getDefault()
                        ).format(Date())
                    }.jpg"
                )
                pfOriginal.copyTo(safePFFile, overwrite = true)

                pfImage = if (safePFFile.exists()) addLatLongToImageAtBottom(
                    safePFFile.toURI().toString(), latitude!!, longitude!!
                )
                else addLatLongToImageAtBottom(
                    pfOriginal.toURI().toString(),
                    latitude!!,
                    longitude!!
                )
                Log.i("NEW_PATH", pfImage.toString())

                val sharePFFile = File(
                    outputDirectory,
                    "share_pf${
                        java.text.SimpleDateFormat(
                            "yyyy-MM-dd-HH-mm-ss-SSS",
                            Locale.getDefault()
                        ).format(Date())
                    }.jpg"
                )
                safePFFile.copyTo(sharePFFile, overwrite = true)
                val pfImage = FileProvider.getUriForFile(
                    requireContext(),
                    "com.sujanix.truereadlink.fileprovider",
                    sharePFFile
                )
                pfImage
//                resizeAndStoreImage(requireContext(),pfImage)
//                clipData.addItem(ClipData.Item(pfImage))
            } else {
//                resizeAndStoreImage(requireContext(),dummyImageUri)
//                clipData.addItem(ClipData.Item(dummyImageUri))
                null
            }
            if (pfImage != null) {
                clipData.addItem(ClipData.Item(pfImage))
            } else {
                clipData.addItem(ClipData.Item(null as Uri?))
            }


            val ekwhImage = if (eKwhImage?.isNotEmpty() == true) {
                val ekwhOriginal = File(URI(eKwhImage))
                val safeEkwhFile = File(
                    outputDirectory,
                    "upload_eKwh${
                        java.text.SimpleDateFormat(
                            "yyyy-MM-dd-HH-mm-ss-SSS",
                            Locale.getDefault()
                        ).format(Date())
                    }.jpg"
                )
                ekwhOriginal.copyTo(safeEkwhFile, overwrite = true)

                eKwhImage = if (safeEkwhFile.exists()) safeEkwhFile.toURI().toString()
                else ekwhOriginal.toURI().toString()
                Log.i("NEW_PATH", pfImage.toString())

                val shareEkwhFile = File(
                    outputDirectory,
                    "share_eKwh${
                        java.text.SimpleDateFormat(
                            "yyyy-MM-dd-HH-mm-ss-SSS",
                            Locale.getDefault()
                        ).format(Date())
                    }.jpg"
                )
                safeEkwhFile.copyTo(shareEkwhFile, overwrite = true)
                val ekwhImg = FileProvider.getUriForFile(
                    requireContext(),
                    "com.sujanix.truereadlink.fileprovider",
                    shareEkwhFile
                )
                ekwhImg
//                resizeAndStoreImage(requireContext(),pfImage)
//                clipData.addItem(ClipData.Item(pfImage))
            } else {
//                resizeAndStoreImage(requireContext(),dummyImageUri)
//                clipData.addItem(ClipData.Item(dummyImageUri))
                null
            }
            if (ekwhImage != null) {
                clipData.addItem(ClipData.Item(ekwhImage))
            } else {
                clipData.addItem(ClipData.Item(null as Uri?))
            }

//            if (kvahhhImage?.isNotEmpty() == true){
//                val kvahImage = FileProvider.getUriForFile(
//                    requireContext(),
//                    "com.sujanix.truereadlink.fileprovider",
//                    File(Uri.parse(kvahhhImage).path!!)
//                )
//                clipData.addItem(ClipData.Item(kvahImage))
//            }else{
//                clipData.addItem(ClipData.Item(dummyImageUri))
//            }

            val ekvah_Image = if (eKvahImage?.isNotEmpty() == true) {
                val ekvahOriginal = File(URI(eKvahImage))
                val safeEkvahFile = File(
                    outputDirectory,
                    "upload_eKvah${
                        java.text.SimpleDateFormat(
                            "yyyy-MM-dd-HH-mm-ss-SSS",
                            Locale.getDefault()
                        ).format(Date())
                    }.jpg"
                )
                ekvahOriginal.copyTo(safeEkvahFile, overwrite = true)

                eKvahImage = if (safeEkvahFile.exists()) safeEkvahFile.toURI().toString()
                else ekvahOriginal.toURI().toString()

                Log.i("NEW_PATH", pfImage.toString())

                val shareEkvahFile = File(
                    outputDirectory,
                    "share_ekvah${
                        java.text.SimpleDateFormat(
                            "yyyy-MM-dd-HH-mm-ss-SSS",
                            Locale.getDefault()
                        ).format(Date())
                    }.jpg"
                )
                safeEkvahFile.copyTo(shareEkvahFile, overwrite = true)
                val ekVah_img = FileProvider.getUriForFile(
                    requireContext(),
                    "com.sujanix.truereadlink.fileprovider",
                    shareEkvahFile
                )
                ekVah_img
//                resizeAndStoreImage(requireContext(),pfImage)
//                clipData.addItem(ClipData.Item(pfImage))
            } else {
//                resizeAndStoreImage(requireContext(),dummyImageUri)
//                clipData.addItem(ClipData.Item(dummyImageUri))
                null
            }
            if (ekvah_Image != null) {
                clipData.addItem(ClipData.Item(ekvah_Image))
            } else {
                clipData.addItem(ClipData.Item(null as Uri?))
            }
            Log.d("TAG", "ASAS: $kwhImage")
            val url = copyAssetImageToCache()
            Log.d("TAG", "ASAS: $url")


            it.putExtra("METER_READING_STATUS", status)


            populateDB()
            CoroutineScope(Dispatchers.IO).launch {
                repository.syncBulkData()
//                repository.pushData(
//                    MeterData(
//                        descom = boardCode ?: "N/A",
//                        zone = zone ?: "",
//                        circle = circle ?: "",
//                        division = division ?: "",
//                        BA_Div = divisionCode ?: "",
//                        subDivision = subDiv ?: "",
//                        subDivisionCode = subDivCode ?: "none",
//                        section = section ?: "none",
//                        mrUnit = mrUnit ?: "none",
//                        areaCode = areaCode ?: "none",
//                        mrId = mrid ?: "none",
//                        consumerAcNo = consumerNo ?: "none",
//                        consumerName = name ?: "none",
//                        tariffCategory = tariffCategory ?: "none",
//                        meterNo = meterNo ?: "none",
//                        meterPhase = meterPhase ?: "none",
//                        preReading = prevReading ?: "none",
//                        preMdReading = updateByFlag ?: "none",
//                        prevPfReading = kwhExceptionTemp ?: "none",
//                        prevReadingDate = prevReadingDate ?: "none",
//                        longitude = longitude ?: "none",
//                        latitude = latitude ?: "none",
//                        presentMeterStatus = status ?: "none",
//                        abnormality = abnormality ?: "none",
//                        mrRemark = mrRemarks ?: "none",
//                        ocrKwhStatus = kwhStatus ?: "none",
//                        ocrKwhReading = kwhReading ?: "none",
//                        kwhManualReading = kwhManualReading ?: "none",
//                        kwhOcrException = kwhException ?: "none",
//                        kwhImage = kwhImage ?: "none",
//                        ocrMdStatus = mdStatus ?: "none",
//                        ocrMdReading = mdReading ?: "none",
//                        mdManualReading = mdManualReading ?: "none",
//                        mdOcrException = mdException ?: "none",
//                        mdImage = mdImage ?: "none",
//                        ocrPfStatus = pfStatus ?: "none",
//                        presentPf = pfReading ?: "none",
//                        pfManualReading = pfManualReading ?: "none",
//                        pfOcrException = pfException ?: "none",
//                        pfImage = pfImage ?: "none",
//                        modelVersion = BuildConfig.VERSION_NAME,
//                        phone_maker = phone,
//                        androidVersion = Build.VERSION.RELEASE.toString(),
//                        readingDate = readingDate ?: "none",
//                        cameraResolution = "3.1",
//                        qcRequired = "Yes",
//                        mrPhone = mrPhone ?: "",
//                        billingAgencyName = agencyName ?: "",
//                        billingAgencyType = agencyCode ?: "",
//                        preReadingUnit = readingType,
//                        dtc = meterStatus ?: "",             //is object meter
//                        feederName = mrSuccessRemark ?: "",  //MR success feedback
//                        consumerAddress = readingTypeException
//                            ?: "",   // KWH/KVAH reading type exception
//                        consumerPhone = mdReadingTypeException ?: "",   // md reading type exception
//                        villageName = pfReadingTypeException
//                            ?: "",      // pf reading type exception
//                        prevReadingStatus = load ?: ""
//                    )
//                )
            }
            //  clipData.addItem(ClipData.Item("BIG_IMAGE"))
            // ================= EKWH COMMON BLOCK =================

            if (!eKwhReading.isNullOrEmpty()) {

                // ================= INTENT EXTRAS =================

                it.putExtra("EKWH_READING_VALUE", eKwhReading)
                it.putExtra("EKWH_READING_MANUAL_VALUE", eKwhManualReading)
                it.putExtra("EKWH_OCR_FLAG", eKwhOcrFlag)

                // ================= REQ_READING_VALUES =================

                val currentList =
                    it.getStringArrayListExtra("REQ_READING_VALUES")
                        ?: arrayListOf()

                if (!currentList.contains("EKWH_READING_VALUE")) {
                    currentList.add("EKWH_READING_VALUE")
                }

                if (!currentList.contains("EKWH_READING_MANUAL_VALUE")) {
                    currentList.add("EKWH_READING_MANUAL_VALUE")
                }

                if (!currentList.contains("EKWH_OCR_FLAG")) {
                    currentList.add("EKWH_OCR_FLAG")
                }

                it.putStringArrayListExtra(
                    "REQ_READING_VALUES",
                    currentList
                )

                // ================= JSON =================

                val typeEKwh =
                    if (eKwhManualReading == eKwhReading)
                        "AUTO"
                    else
                        "MANUAL"

                val ekwhReadingForJson =
                    if (eKwhManualReading == eKwhReading)
                        eKwhReading
                    else
                        eKwhManualReading

                val statusEKwh =
                    if (eKwhManualReading == eKwhReading)
                        0
                    else
                        1

                val exValueEKwh =
                    if (eKwhReading == "Not Found")
                        ""
                    else
                        eKwhReading

                jsonBuilder.addEnergyData(
                    keyForEnergy = "EKWH",
                    value = ekwhReadingForJson ?: "",
                    exValue = exValueEKwh ?: "",
                    type = typeEKwh,
                    remark = eKwhException ?: "",
                    status = statusEKwh
                )

//                it.putExtra(
//                    "READINGS_MAP",
//                    jsonBuilder.toString()
//                )
            }

            if (!eKvahReading.isNullOrEmpty()) {

                // ================= INTENT EXTRAS =================

                it.putExtra("EKVAH_READING_VALUE", eKvahReading)
                it.putExtra("EKVAH_READING_MANUAL_VALUE", eKvahManualReading)
//                it.putExtra("EKWH_OCR_FLAG", eKwhOcrFlag)

                // ================= REQ_READING_VALUES =================

                val currentList =
                    it.getStringArrayListExtra("REQ_READING_VALUES")
                        ?: arrayListOf()

                if (!currentList.contains("EKVAH_READING_VALUE")) {
                    currentList.add("EKVAH_READING_VALUE")
                }

                if (!currentList.contains("EKVAH_READING_MANUAL_VALUE")) {
                    currentList.add("EKVAH_READING_MANUAL_VALUE")
                }

//                if (!currentList.contains("EKVAH_OCR_FLAG")) {
//                    currentList.add("EKVAH_OCR_FLAG")
//                }

                it.putStringArrayListExtra(
                    "REQ_READING_VALUES",
                    currentList
                )

                // ================= JSON =================

                val typeEKvah =
                    if (eKvahManualReading == eKvahReading)
                        "AUTO"
                    else
                        "MANUAL"

                val ekvahReadingForJson =
                    if (eKvahManualReading == eKvahReading)
                        eKvahReading
                    else
                        eKvahManualReading

                val statusEKvah =
                    if (eKvahManualReading == eKvahReading)
                        0
                    else
                        1

                val exValueEKvah =
                    if (eKvahReading == "Not Found")
                        ""
                    else
                        eKvahReading

                jsonBuilder.addEnergyData(
                    keyForEnergy = "EKVAH",
                    value = ekvahReadingForJson ?: "",
                    exValue = exValueEKvah ?: "",
                    type = typeEKvah,
                    remark = eKvahExceptionTemp ?: "",
                    status = statusEKvah
                )

//                it.putExtra(
//                    "READINGS_MAP",
//                    jsonBuilder.toString()
//                )
            }
            jsonBuilder.build()

            Log.d("FINAL_JSON", jsonBuilder.toString())

            it.putExtra(
                "READINGS_MAP",
                jsonBuilder.toString()
            )
            it.clipData = clipData
            it.flags =
                Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION
        }




        binding.apply {
            btnSubmit.isEnabled = true
            progressSubmit.visible(false)
            btnSubmit.text = "Submit"
        }
        (activity as MainActivity).apply {
            setResult(Activity.RESULT_OK, intent)
            finish()
            viewModel.tempDeleteAll(consumerNo!!)
        }
    }

    private fun copyAssetImageToCache(
        assetFileName: String = "img_not_available.png"
    ): Uri? {
        return try {

            val dir = (requireActivity() as MainActivity).getOutputDirectory()



            if (!dir.exists()) {
                dir.mkdirs()
            }

            val file = File(dir, assetFileName)

            requireActivity().assets.open(assetFileName).use { input ->
                FileOutputStream(file).use { output ->
                    input.copyTo(output)
                }
            }

            // ✅ Proper URI using FileProvider
            FileProvider.getUriForFile(
                requireContext(),
                "com.sujanix.truereadlink.fileprovider",
                file
            )

        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    /**
     *  Populates the database with the meter data.
     *
     */

    private fun populateDB() {
        val extras = intent.extras
        if (extras != null) {
            CoroutineScope(Dispatchers.IO).launch {
//                for(i in 0..20) {
                viewModel.insertConsumerData(
                    MeterData(
                        descom = boardCode ?: "N/A",
                        zone = zone ?: "",
                        circle = circle ?: "",
                        division = division ?: "",
                        BA_PreviousReadingStatus = kvahOcrStatus.toString(),
                        BA_Bill_DATE = meterType.toString(),
                        BA_Div = divisionCode ?: "",
                        BA_AgencyID = agencyId.toString(),
                        subDivision = subDiv ?: "",
                        subDivisionCode = subDivCode ?: "none",
                        section = section ?: "none",
                        mrUnit = mrUnit ?: "none",
                        areaCode = areaCode ?: "none",
                        mrId = mrid ?: "none",
                        consumerAcNo = consumerNo ?: "none",
//                            consumerAcNo = i.toString() ?: "none",
                        consumerName = name ?: "none",
                        tariffCategory = tariffCategory ?: "none",
                        meterNo = meterNo ?: "none",
                        meterPhase = meterPhase ?: "none",
                        preReading = prevReading ?: "none",
                        preMdReading = updateByFlag ?: "none",
                        prevPfReading = kwhExceptionTemp ?: "none",
                        prevReadingDate = prevReadingDate ?: "none",
                        longitude = longitude ?: "none",
                        latitude = latitude ?: "none",
                        presentMeterStatus = status ?: "none",
                        abnormality = abnormality ?: "none",
                        mrRemark = mrRemarks ?: "none",
                        ocrKwhStatus = kwhStatus ?: "none",
                        ocrKwhReading = kwhReading ?: "none",
                        kwhManualReading = kwhManualReading ?: "none",
                        kwhOcrException = kwhException ?: "none",
                        kwhImage = kwhImage ?: "none",
                        ocrMdStatus = mdStatus ?: "none",
                        ocrMdReading = mdReading ?: "none",
                        mdManualReading = kvaManual ?: "none",
                        mdOcrException = mdException ?: "none",
                        mdImage = mdImage ?: "none",
                        ocrPfStatus = pfStatus ?: "none",
                        presentPf = pfReading ?: "none",
                        pfManualReading = pfManualReading ?: "none",
                        pfOcrException = pfException ?: "none",
                        pfImage = pfImage ?: "none",
                        modelVersion = "7.2.13 SB",
                        phone_maker = phone,
                        androidVersion = Build.VERSION.RELEASE.toString(),
                        readingDate = readingDate ?: "none",
                        cameraResolution = "3.1",
                        qcRequired = "Yes",
                        mrPhone = mrPhone ?: "",
                        billingAgencyName = agencyName ?: "",
                        billingAgencyType = agencyCode ?: "",
                        preReadingUnit = readingType,
                        dtc = meterStatus ?: "",             //is object meter
                        feederName = mrSuccessRemark ?: "",  //MR success feedback
                        consumerAddress = readingTypeException
                            ?: "",   // KWH/KVAH reading type exception
                        consumerPhone = mdReadingTypeException ?: "",   // md reading type exception
                        villageName = pfReadingTypeException ?: "",     // pf reading type exception
                        Kvah_Reading = kvahhReading ?: "",
                        Kvah_Image = kvahhhImage ?: "",
                        isSpoof = isSpoof,
                        eKwh_Image = eKwhImage ?: "none",
                        ekwhManualReading = eKwhManualReading ?: "",
                        ocrEKwhReading = eKwhReading ?: "",
                        eKvah_Image = eKvahImage ?: "none",
                        eKvahManualReading = eKvahManualReading ?: "none",
                        ocrEKvahReading = eKvahReading ?: "",
                        manualKvah = kvahManual.toString(),
                        calculatedKva = calculatedKva.toString(),
                        calculatedKvah = calculatedKvahh.toString()


                    )
                )
//                }
            }
        }
    }

    private suspend fun isDataPresent(): Boolean {
        return withContext(Dispatchers.IO) {
            val list = viewModel.getMeterData().filter { it.consumerAcNo == consumerNo }
            if (list.isNotEmpty()) {
                return@withContext list.last().ocrKwhStatus == "Passed"
            } else {
                return@withContext false
            }
        }
    }

    /**
     * Gets the location of the device.
     *
     */

    private fun getLocation() {

        if ((activity as MainActivity).allPermissionsGranted()) {
            if ((activity as MainActivity).isLocationEnabledd()) {
                val fusedLocationClient =
                    LocationServices.getFusedLocationProviderClient(requireActivity())
                fusedLocationClient.lastLocation.addOnSuccessListener { location: Location? ->
                    if (location != null) {
                        latitude = location.latitude.toString()
                        longitude = location.longitude.toString()
                    }
                }
            } else {
                val intent = Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                startActivity(intent)
            }
        } else {
            ActivityCompat.requestPermissions(
                requireActivity(),
                MainActivity.REQUIRED_PERMISSIONS,
                MainActivity.REQUEST_CODE_PERMISSIONS
            )
        }
    }

    /**
     * resize and save the consumer data in the metadata of the image with the provided uri string and returns the resized image path.
     *
     * @param uriString image path
     * @return image path of the same image back
     */

    private fun resizeImageWithData(uriString: String): String {
        return try {

            val extras = intent.extras
            val uri = Uri.parse(uriString)
            val contentResolver = context?.contentResolver
            var photoFile = uri.toFile()
            val oldExif = ExifInterface(photoFile)
            val orientation = oldExif.getAttribute(ExifInterface.TAG_ORIENTATION)

            if (status != "Ok")
                photoFile = ImageUtils.saveBitmapToFile(photoFile)!!

//        Log.d("fileSize", "${photoFile!!.sizeInKb}")
            val meterData = MeterData(
                BA_AgencyID = agencyId.toString(),
                descom = boardCode ?: "",
                BA_PreviousReadingStatus = kvahOcrStatus.toString(),
                BA_Bill_DATE = meterType.toString(),
                subDivision = extras?.getString("SUB_DIVISION_CODE") ?: "",
                section = extras?.getString("SECTION_CODE") ?: "",
                mrUnit = extras?.getString("AREA_CODE") ?: "",
                areaCode = extras?.getString("AREA_CODE") ?: "",
                mrId = extras?.getString("METER_READER_ID") ?: "",
                consumerAcNo = consumerNo!!,
                consumerName = name!!,
                tariffCategory = extras?.getString("CATEGORY") ?: "",
                meterNo = extras?.getString("METER_NO") ?: "",
                meterPhase = extras?.getString("PHASE") ?: "",
                preReading = extras?.getString("PREV_READING_VALUES") ?: "",
                prevReadingDate = extras?.getString("PREV_READING_DATE") ?: "",
                longitude = longitude!!,
                latitude = latitude!!,
                presentMeterStatus = status!!,
                abnormality = abnormality!!,
                mrRemark = mrRemarks!!,
                ocrKwhStatus = kwhStatus!!,
                ocrKwhReading = kwhReading!!,
                kwhManualReading = kwhManualReading!!,
                kwhOcrException = kwhException!!,
                kwhImage = kwhImage!!,
                ocrMdStatus = mdStatus!!,
                ocrMdReading = mdReading!!,
                mdManualReading = kvaManual!!,
                mdOcrException = mdException!!,
                mdImage = mdImage!!,
                ocrPfStatus = pfStatus ?: "none",
                presentPf = pfReading ?: "none",
                pfManualReading = pfManualReading ?: "none",
                pfOcrException = pfException ?: "none",
                pfImage = pfImage ?: "none",
                modelVersion = "7.2.13 SB",
                phone_maker = phone,
                androidVersion = Build.VERSION.RELEASE.toString(),
                readingDate = readingDate!!,
                cameraResolution = "3.1",
                isSpoof = isSpoof,
                eKwh_Image = eKwhImage ?: "none",
                ekwhManualReading = eKwhManualReading ?: "",
                ocrEKwhReading = eKwhReading ?: "",
                eKvah_Image = eKvahImage ?: "none",
                eKvahManualReading = eKvahManualReading ?: "none",
                ocrEKvahReading = eKvahReading ?: "",
                manualKvah = kvahManual.toString(),
                calculatedKva = calculatedKva.toString(),
                calculatedKvah = calculatedKvahh.toString()
            )

            val json = Gson().toJson(meterData)
            photoFile.addCustomMetaData(json, orientation!!)

            uri.toString()
        } catch (e: Exception) {
            e.printStackTrace()
            viewModel.tempDeleteAll(consumerNo!!)
            ""
        }
    }

    override fun onItemClickListener(mySlideData: SlideData, position: Int) {}

    override fun onItemBackwardListener(mySlideData: SlideData, position: Int) {
        if (position != 0) {
            binding.slideRecycler.smoothScrollToPosition(position - 1)
        }
    }

    override fun onItemForwardListener(mySlideData: SlideData, position: Int) {
        binding.slideRecycler.smoothScrollToPosition(position + 1)

    }

    override fun onResume() {
        super.onResume()
        val activity = activity as MainActivity
        activity.apply {
            checkDateTimeAutomatic()
            checkInternetConnectivity()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
//        try {
//            viewModel.tempDeleteAll()
//        } catch (e: Exception) {
//            e.printStackTrace()
//        }
    }

    private fun resizeAndStoreImage(
        context: Context,
        srcUri: Uri,
        size: Int = 320
    ): Uri {

        val inputStream = context.contentResolver.openInputStream(srcUri)
            ?: throw IllegalArgumentException("Cannot open input stream")

        val original = BitmapFactory.decodeStream(inputStream)
        inputStream.close()

        val resized = Bitmap.createScaledBitmap(original, size, size, true)

        // ✅ INTERNAL STORAGE (filesDir)
        val dir = (requireActivity() as MainActivity).getOutputDirectory()

        val fileName = "resized_${System.currentTimeMillis()}.jpg"
        val outFile = File(dir, fileName)

        FileOutputStream(outFile).use { fos ->
            resized.compress(Bitmap.CompressFormat.JPEG, 90, fos)
        }

        // ✅ FileProvider with internal path
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile
        )

//        FileLogger.logFileState("RESIZED", outFile.toURI().toString())
    }

    private fun addLatLongToImageAtBottom(
        imagePath: String,
        lat: String,
        lng: String
    ): String {

        return try {
            val file = File(URI(imagePath))
            val original = BitmapFactory.decodeFile(file.absolutePath)

            val bitmap = original.copy(Bitmap.Config.ARGB_8888, true)
            val canvas = Canvas(bitmap)

            val sdf = SimpleDateFormat("dd-MM-yyyy HH:mm:ss", Locale.getDefault())
            val dateTime = sdf.format(Date())

            val text = "$dateTime|$lat|$lng|$consumerNo"

            val paintText = Paint().apply {
                color = Color.BLUE
                textSize = 12f
                typeface = Typeface.DEFAULT
                isAntiAlias = true
            }

            val paintBg = Paint().apply {
                color = Color.parseColor("#00FFFFFF")  // semi-transparent black
            }

            // Calculate text size & background height
            val padding = 20f
            val textWidth = paintText.measureText(text)
            val textHeight = paintText.fontMetrics.bottom - paintText.fontMetrics.top
            val bgTop = bitmap.height - textHeight - 2 * padding

            // Draw bottom bar
            canvas.drawRect(
                0f,
                bgTop,
                bitmap.width.toFloat(),
                bitmap.height.toFloat(),
                paintBg
            )

            // Draw text inside bar
            canvas.drawText(
                text,
                padding,
                bitmap.height - padding,
                paintText
            )
            val output = (activity as MainActivity).getOutputDirectory()
            val tempFile = File(output, file.name)

            FileOutputStream(tempFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 90, fos)
            }

            return tempFile.toURI().toString()

        } catch (e: Exception) {
            e.printStackTrace()
            imagePath
        }
    }
    // FLUENTGRID CODEBASE
}