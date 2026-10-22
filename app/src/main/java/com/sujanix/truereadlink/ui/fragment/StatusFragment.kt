package com.sujanix.truereadlink.ui.fragment

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.location.Location
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.util.Size
import android.view.Gravity
import android.view.Surface
import android.view.View
import android.view.Window
import android.widget.ArrayAdapter
import android.widget.ImageView
import android.widget.SeekBar
import android.widget.Toast
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.gms.common.api.ResolvableApiException
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.LocationSettingsRequest
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.transition.MaterialSharedAxis
import com.google.gson.Gson
import com.sujanix.truereadlink.R
import com.sujanix.truereadlink.data.adapter.AbnormalitiesAdapter
import com.sujanix.truereadlink.data.local.MeterDatabase
import com.sujanix.truereadlink.data.local.entity.Meter
import com.sujanix.truereadlink.data.model.AbnormalitiesData
import com.sujanix.truereadlink.data.model.PreviousReadingData
import com.sujanix.truereadlink.data.repository.MeterRepository
import com.sujanix.truereadlink.data.repository.UserRepository
import com.sujanix.truereadlink.databinding.CameraBottomSheetBinding
import com.sujanix.truereadlink.databinding.DialogMenusLayoutBinding
import com.sujanix.truereadlink.databinding.FragmentStatusBinding
import com.sujanix.truereadlink.ui.activity.MainActivity
import com.sujanix.truereadlink.ui.activity.StartActivity
import com.sujanix.truereadlink.ui.viewmodel.MLExecutionViewModel
import com.sujanix.truereadlink.utils.*
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.*
import javax.inject.Inject


/**
 * A Fragment that handles the status of a meter reading, including camera functionality
 * and the ability to select abnormalities. This Fragment allows for capturing photos
 * and updating meter status based on the captured image and selected abnormalities.
 */
@AndroidEntryPoint
class StatusFragment : Fragment(R.layout.fragment_status),
    AbnormalitiesAdapter.OnItemClickListener {

    private var isDataPresent: Boolean = false
    private var isReadingPf: Boolean = false
    private var isReadingMd : Boolean = false
    private var showMd: Boolean = false

    private var showEKWH: Boolean = false
    private var showEKVAH: Boolean = false
    private var showKVAH: Boolean = false
    private var showPf: Boolean = false
    private var _binding: FragmentStatusBinding? = null
    private val binding get() = _binding!!
    private val viewModel: MLExecutionViewModel by viewModels()
    private var status: String = "Ok"
    private var camera: Camera? = null
    private var preview: PreviewView? = null
    private var imageCapture: ImageCapture? = null
    private lateinit var bitmap: Bitmap
    private var uri: Uri? = null
    private var photoFile: File? = null
    private lateinit var outputDirectory: File
    private var abnormalities = ""
    private var mrRemarks = ""
    private val File.size get() = if (!exists()) 0.0 else length().toDouble()
    private val File.sizeInKb get() = size / 1024
    private val File.sizeInMb get() = sizeInKb / 1024

    private val myAdapter = AbnormalitiesAdapter(this)
    private lateinit var dialog: BottomSheetDialog
    private var list = mutableListOf<AbnormalitiesData>()

    private var hasShownKvahDialog = false


    private var zone: String? = ""
    private var circle: String? = ""
    private var division: String? = ""
    private var divisionCode: String? = ""
    private var subDiv: String? = ""
    private var subDivCode: String? = ""
    private var section: String? = ""
    private var agencyName: String? = ""
    private var agencyCode: String? = ""
    private var prevReading: String? = ""
    private var prevMdReading: String? = ""
    private var prevPfReading: String? = ""
    private var reqReadingValue: String? = ""
    private var mrPhone: String? = ""
    private var latitude: String? = ""
    private var longitude: String? = ""
    private var consumerNo: String? = ""
    private var isLocationFetched : Boolean? = false
    lateinit var repo: MeterRepository
    private var isOfline : Boolean = false
    private var isClickable : Boolean = true
    private var isClick : Boolean = true
    private var isOflineMode : Boolean = false
    private val isOfflineWorkflow: Boolean
        get() = isOflineMode || isOfline

    @Inject
    lateinit var preferences: UserPreferences

    private val gpsResolutionLauncher =
        registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                // User turned ON location
                checkLocationSettings()
            } else {
                // User pressed NO THANKS → Exit app
                requireActivity().finishAffinity()
            }
        }

    @Inject
    lateinit var repository: UserRepository
    private var isNBPDCL: Boolean = false

    /**
     * Called when the fragment is attached to its activity. Initializes section details
     * and syncs bulk data.
     */
    override fun onAttach(context: Context) {
        super.onAttach(context)
        val extra = (activity as MainActivity).intent.extras
        section = extra?.getString("SECTION_CODE") ?: ""
//        agencyName = extra?.getString("AGENCY_ID") ?: ""
        CoroutineScope(Dispatchers.IO).launch {
            repository.syncBulkData()
        }
        getSectionDetails()
//        getPreviousReadingValues((activity as MainActivity).intent)
    }

    /**
     * Called when the fragment's view has been created. Sets up UI elements and listeners.
     */
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

//        getLocation()
        isOflineMode = !isInternetAvailable(requireContext())

        Log.d("POS_INFO", "Manufacturer: ${Build.MANUFACTURER}")
        Log.d("POS_INFO", "Brand: ${Build.BRAND}")
        Log.d("POS_INFO", "Model: ${Build.MODEL}")
        Log.d("POS_INFO", "Device: ${Build.DEVICE}")
        Log.d("POS_INFO", "Product: ${Build.PRODUCT}")
        Log.d("POS_INFO", "Hardware: ${Build.HARDWARE}")



//        testPrint()


        enterTransition = MaterialSharedAxis(MaterialSharedAxis.Z, /* forward= */ false)
        reenterTransition = MaterialSharedAxis(MaterialSharedAxis.Z, /* forward= */ false)
        exitTransition = MaterialSharedAxis(MaterialSharedAxis.X, /* forward= */ true)

        _binding = FragmentStatusBinding.bind(view)
        list = dataList()
        val activity = activity as MainActivity
        val intent = activity.intent
        CoroutineScope(Dispatchers.IO).launch {
            preferences.accessUserData.collectLatest {
                Log.d("FATAL", "onViewCreated: $it")
                if (it == null && activity.isServerActive == true) {
                    activity.finish()
                    activity.startActivity(Intent(activity, StartActivity::class.java))
                } else mrPhone = it?.mrPhone
            }
        }

        val boardCode = intent.extras?.getString("BOARD_CODE") ?: ""
        val readingType = intent.extras?.getString("SCAN_TYPE") ?: "KWH"
//        containsPF = intent.extras?.getStringArray("REQ_READING_VALUES")?.contains("Power_Factor") == true || intent.extras?.getStringArray("REQ_READING_VALUES")?.contains("PF") == true
//        val containsPF = intent.extras?.getString("CATEGORY") == "KJ" || intent.extras?.getString("CATEGORY") == "DS1D" || intent.extras?.getString("CATEGORY") == "DS2D"
        val prevReadingDate = intent.extras?.getString("PREV_READING_DATE") ?: ""
        subDivCode = intent.extras?.getString("SUB_DIVISION_CODE") ?: ""
        val mrUnit = intent.extras?.getString("AREA_CODE") ?: ""
        val areaCode = intent.extras?.getString("AREA_CODE") ?: ""
        val mrid = intent.extras?.getString("METER_READER_ID") ?: ""
        val tariffCategory = intent.extras?.getString("CATEGORY") ?: ""
        val meterPhase = intent.extras?.getString("PHASE") ?: ""
        val load = intent.extras?.getString("CONTRACTED_LOAD") ?: "0"
        val reqReadingValue = Arrays.toString(intent.extras?.getStringArray("REQ_READING_VALUES"))
            ?: ""
        val name = intent.extras?.getString("CONSUMER_NAME") ?: ""
         consumerNo = intent.extras?.getString("CONSUMER_NO") ?: ""
        val meterNo = intent.extras?.getString("METER_NO") ?: ""
        isReadingPf = intent.extras?.getString("CATEGORY") == "NDS-II (D) (Upto 70 KW)" ||
                intent.extras?.getString("CATEGORY") == "IAS-I" || intent.extras?.getString("CATEGORY") == "NDS-I (D)" || intent.extras?.getString("CATEGORY") == "SS-I (D)"

        isReadingMd = intent.extras?.getString("CATEGORY") == "DS-I (D)" || intent.extras?.getString("CATEGORY") == "LTIS-I (D)" ||
                 intent.extras?.getString("CATEGORY") == "LTIS-II (D)" || intent.extras?.getString("CATEGORY") == "DS-II (D)" ||
                intent.extras?.getString("CATEGORY") == "DS-III (D)" || intent.extras?.getString("CATEGORY") == "IAS-II (D)" || intent.extras?.getString("CATEGORY") == "PWW (D)"


        val meterType = intent.extras?.getString("METER_CONSUMPTION_TYPE") ?: ""


        val readings = intent.extras?.getStringArray("REQ_READING_VALUES")?.toList() ?: emptyList()

        val dsd =
            intent.extras?.getString("CATEGORY") == "NDS-I (D)" || intent.extras?.getString("CATEGORY") == "NDS-II (D) (Upto 70 KW)" ||
                    intent.extras?.getString("CATEGORY") == "LTIS-I (D)"
        Log.d("categ112", "$dsd")
        isNBPDCL = boardCode == "NBPDCL"

        if (isNBPDCL) {
            requireActivity().finishAffinity()
            Toast.makeText(requireContext(), "Please Use South Bihar Apk", Toast.LENGTH_SHORT)
                .show()
        }

        Log.d("ritdnfei", readings.toString())

        showMd = readings.contains("KW") || readings.contains("KVA") || isReadingMd
        showPf = readings.contains(("PF")) || isReadingPf
        showEKWH = readings.contains(("EKWH"))
        showEKVAH = readings.contains(("EKVAH"))
        showKVAH = readings.contains(("KVAH"))

        val isReadingKwhAndKvah = readings.contains("KWH") && readings.contains("KVAH")

        val abnormalitiesList = activity.getAbnormalitiesList().map {
            it.first
        }
        val adapter = ArrayAdapter(requireContext(), R.layout.drop_down_item, abnormalitiesList)

        val prefs = requireContext()
            .getSharedPreferences("app_prefs", Context.MODE_PRIVATE)

// if it’s not a dsd‐meter, remove any existing choice so it stays null

        Log.e("hasShowKvahDialog", hasShownKvahDialog.toString())
        if (dsd && !hasShownKvahDialog) {

//            showKVAHDialog()
//            hasShownKvahDialog = true
        } else {

        }

        val dao = MeterDatabase.getDatabase(requireContext()).meterDao()
        repo = MeterRepository(dao)



        binding.apply {



            btnSaveForLater.setOnClickListener {
                if (status == "Door Locked" || status == "Meter Defective") {
                    saveSpecialStatusForLater()
                } else {
                    Toast.makeText(requireContext(), "Data Saved !!", Toast.LENGTH_LONG).show()
                    requireActivity().finishAffinity()
                }
            }


            val prefs = requireContext()
                .getSharedPreferences("app_prefs", Context.MODE_PRIVATE)

            val meterType = prefs.getString("meter_type", "") ?: ""

            Log.d("StatusScreen11", "Meter Type: $meterType")
            if (meterType == "analog"){
//                showPf = false
                isClickable = false
            }
            else{
                isClickable = true
            }




//            repo.getOfflineData(consumerNo!!)
//                .observe(viewLifecycleOwner) {isOffline->
//                    btnNext.isEnabled = false
//                    btnNext.isClickable = false
//                    Log.d("Offline", "$isOffline")
//                }



            if (switchOk.isChecked) {
                tilAbnormalities.visible(false)
            }
            switchOk.changeColor(requireContext())
            switchOk.setOnCheckedChangeListener { _, isChecked ->
                switchOk.changeColor(requireContext())
                ACTAbnormalities.text.clear()
                if (!isChecked) {
                    tilAbnormalities.visible(true)
                } else {
                    tilAbnormalities.visible(false)

                    val selected = list.filter { it.isSelected }
                    if (selected.isNotEmpty())
                        selected.first().isSelected = false
                }
            }




            btnNext.setOnClickListener {

                // Keep the offline special-status action on this screen even if this
                // click listener was reached before the observer updated button visibility.
                if (isOfflineWorkflow && (status == "Door Locked" || status == "Meter Defective")) {
                    saveSpecialStatusForLater()
                    return@setOnClickListener
                }



                val evOk = if (switchOk.isChecked) "Everything is Ok" else "No"
                val meter = Meter(
                    meterStatus = status,
                    abnormalities = if (evOk == "Everything is Ok") evOk else abnormalities,
                    remark = etremark.text.toString().trim(),
                    imageKwhOrMd = uri.toString(),
                    consumerNo = consumerNo!!,
                    isKwhOrMD = "E"
                )
                if (status == "Ok") {
                    viewModel.tempMeterInsert(meter)
                    val bundle = Bundle().apply {
                        putString("LAT" , latitude)
                        putString("LONG" , longitude)
                    }
                    findNavController().navigate(R.id.summaryFragment, bundle)
                } else {
                    if (uri != null) {
                        if (abnormalities != "") {
//                            viewModel.insertMeterStatus(
//                                consumerNo,
//                                status,
//                                if(evOk == "Everything is Ok") evOk else abnormalities,
//                                etremark.text.toString().trim(),
//                                uri.toString()
//                            )
                            viewModel.tempMeterInsert(meter)
                            val bundle = Bundle().apply {
                                putString("LAT" , latitude)
                                putString("LONG" , longitude)
                            }
                            findNavController().navigate(R.id.summaryFragment, bundle)
                        } else {
//                            showDialog(message = "Please select abnormality to proceed.", context = requireContext())
                            switchOk.isChecked = false
                            clCamera.visibility = View.VISIBLE
                            tilAbnormalities.error = getString(R.string.select_abnormality)
                        }
                    } else showDialog(
                        message = getString(R.string.capture_image),
                        context = requireContext()
                    )
                }
            }

            etremark.setOnFocusChangeListener { view, focus ->
                if (!focus) {
                    view.hideKeyboard()
                    persistSpecialStatusDraftIfReady()
                }
            }
            tilAbnormalities.setEndIconOnClickListener {
                showAbBtmDialog()
            }
            ACTAbnormalities.setOnClickListener { showAbBtmDialog() }

            outputDirectory = (activity as MainActivity).getOutputDirectory()

            rbOk.setOnClickListener {
                if (!isClick) {
                    binding.radioGroup.check(
                        if (status == "Door Locked") R.id.rbLocked else R.id.rbDefective
                    )
                    Toast.makeText(requireContext(), "Saved meter status cannot be changed", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                status = "Ok"
                uri = null
                switchOk.isChecked = true
                clCamera.visibility = View.GONE
                llReading.visible(true)

            }
            rbLocked.setOnClickListener {
                clearStatusUI()
                status = "Door Locked"
                if (isDataPresent) {
                    showDataLostWarning()
                }
//                viewModel.tempDeleteAll()
                btnNext.isEnabled = true
                switchOk.isChecked = false
                switchOk.isClickable = false
                clCamera.visibility = View.VISIBLE
                llReading.visible(false)
                if(status == "Door Locked" || status == "Meter Defective"){
                    if(isOfflineWorkflow){
                        btnSaveForLater.visibility = View.VISIBLE
                        btnSaveForLater.isEnabled = true
                        btnNext.visibility = View.GONE
                    }
                    else{
                        btnSaveForLater.visibility = View.GONE
                        btnSaveForLater.isEnabled = false
                        btnNext.visibility = View.VISIBLE
                    }
                }
            }
            rbDefective.setOnClickListener {
                clearStatusUI()
                status = "Meter Defective"
                if (isDataPresent) {
                    showDataLostWarning()
                }
//                viewModel.tempDeleteAll()
                switchOk.isClickable = false
                btnNext.isEnabled = true
                switchOk.isChecked = false
                clCamera.visibility = View.VISIBLE
                llReading.visible(false)
                if(status == "Door Locked" || status == "Meter Defective"){
                    if(isOfflineWorkflow){
                        btnSaveForLater.visibility = View.VISIBLE
                        btnSaveForLater.isEnabled = true
                        btnNext.visibility = View.GONE
                    }
                    else{
                        btnSaveForLater.visibility = View.GONE
                        btnSaveForLater.isEnabled = false
                        btnNext.visibility = View.VISIBLE
                    }
                }
            }

            ivImage.setOnClickListener {
                if (uri == null) showBottomSheet()
                btnRecapture.visibility = View.VISIBLE
            }
            btnRecapture.setOnClickListener {
                try {
                    photoFile!!.delete()
                } catch (e: Exception) {
                    e.printStackTrace()
                }
                showBottomSheet()
            }

            Log.i("ISCLICK", isClick.toString())
                llKwhReading.setOnClickListener {
                    if (!isClick) {
                        Toast.makeText(requireContext(), "Editing is not allowed", Toast.LENGTH_SHORT).show()
                        return@setOnClickListener
                    }
                    findNavController().navigate(
                        StatusFragmentDirections.actionStatusFragmentToKwhFragment()
                    )
                }
                if (isClickable) {
                    llMdReading.setOnClickListener {
                        if (!isClick) {
                            Toast.makeText(requireContext(), "Editing is not allowed", Toast.LENGTH_SHORT).show()
                            return@setOnClickListener
                        }
                        findNavController().navigate(
                            StatusFragmentDirections.actionStatusFragmentToMdFragment()
                        )
                    }
                    llPfReading.setOnClickListener {
                        if (!isClick) {
                            Toast.makeText(requireContext(), "Editing is not allowed", Toast.LENGTH_SHORT).show()
                            return@setOnClickListener
                        }
                        findNavController().navigate(StatusFragmentDirections.actionStatusFragmentToPowerFactorFragment())
                    }
                    val prefs = requireContext()
                        .getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
                    val edit = prefs.getBoolean("Edit", false)
                    if (!edit) {
                        llKvahReading.setOnClickListener {
                            if (!isClick) {
                                Toast.makeText(requireContext(), "Editing is not allowed", Toast.LENGTH_SHORT).show()
                                return@setOnClickListener
                            }
                            findNavController().navigate(
                                StatusFragmentDirections.actionStatusFragmentToKvah()
                            )
                        }
                    }
                }
                llEKwhReading.setOnClickListener {    if (!isClick) {
                    Toast.makeText(requireContext(), "Editing is not allowed", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }

                    findNavController().navigate(
                        StatusFragmentDirections.actionStatusFragmentToEKwhFragment()
                    )
                }
                llEKvahReading.setOnClickListener {
                    if (!isClick) {
                        Toast.makeText(requireContext(), "Editing is not allowed", Toast.LENGTH_SHORT).show()
                        return@setOnClickListener
                    }
                    findNavController().navigate(
                        StatusFragmentDirections.actionStatusFragmentToEKvahFragment()
                    )
                }

        }

        observeTempData()
    }

    /**
     * Observes temporary meter data from the ViewModel and updates UI accordingly.
     */


    private fun observeTempData() {
        viewModel.tempGetMeter.observe(viewLifecycleOwner) { data ->
            val currentConsumerData = data.filter {
                it.consumerNo == consumerNo
            }
            val kwhList = currentConsumerData.filter { it.isKwhOrMD == "KWH" }
            val kvahList = currentConsumerData.filter { it.isKwhOrMD == "KVAH" }
            val mdList = currentConsumerData.filter { it.isKwhOrMD == "MD" }
            val eKwhList = currentConsumerData.filter { it.isKwhOrMD == "EKWH" }
            val eKvahList = currentConsumerData.filter { it.isKwhOrMD == "EKVAH" }
            val powerFactorList = currentConsumerData.filter { it.isKwhOrMD == "PF" }
            val specialStatus = currentConsumerData.lastOrNull {
                it.isKwhOrMD == "E" &&
                    (it.meterStatus == "Meter Defective" || it.meterStatus == "Door Locked") &&
                    it.abnormalities.isNotBlank()
            }
            val md = currentConsumerData.filter {
                it.isKwhOrMD == "E" && it.meterStatus == "Meter Defective"
            }
            val dl = currentConsumerData.filter {
                it.isKwhOrMD == "E" && it.meterStatus == "Door Locked"
            }
            isOfline = data.any {
                it.consumerNo == consumerNo && it.isOflineMode
            }

            Log.d(
                "FATAL",
                "observeTempData: kwh=${kwhList.isNotEmpty()} md=${mdList.isNotEmpty()} pfPresent=$isReadingPf pf=${powerFactorList.isNotEmpty()}"
            )

            isDataPresent = kwhList.isNotEmpty() || mdList.isNotEmpty() ||
                    if (!isReadingPf) powerFactorList.isNotEmpty() else false

            Log.d("FATAL", "observeTempData: $isDataPresent")

            binding.apply {

//                if(kwhList.isNotEmpty() && mdList.isNotEmpty() && status=="Ok"){
//                    btnNext.isEnabled = !(!isReadingPf && powerFactorList.isEmpty())
//                } else {
//                    btnNext.isEnabled = false
//                }

                Log.i("STATU112", status)
                isClick = specialStatus == null
                rbOk.isEnabled = isClick
                switchOk.isEnabled = isClick

                val isSpecialStatusSelected =
                    specialStatus != null || status == "Door Locked" || status == "Meter Defective"
                if (specialStatus != null) {
                    status = specialStatus.meterStatus
                    abnormalities = specialStatus.abnormalities
                    mrRemarks = specialStatus.remark
                    etremark.setText(specialStatus.remark)
                    radioGroup.check(
                        if (status == "Door Locked") R.id.rbLocked else R.id.rbDefective
                    )
                    switchOk.isChecked = false
                    clCamera.visibility = View.VISIBLE
                    llReading.visible(false)
                    btnNext.visibility = if (isOfflineWorkflow) View.GONE else View.VISIBLE
                    btnSaveForLater.visibility = if (isOfflineWorkflow) View.VISIBLE else View.GONE
                    btnSaveForLater.isEnabled = isOfflineWorkflow
                }

                if (status == "Meter Defective") {
                    if (md.isNotEmpty()) {
                        uri = SavedMeterImage.resolve(requireContext(), md.last().imageKwhOrMd)
                        if (uri != null) ivImage.setImageURI(uri) else ivImage.setImageResource(R.drawable.addimage)
                        val abnormality = md.last().abnormalities
                        Log.i("abnormality", abnormality)
                        ACTAbnormalities.post {
                            ACTAbnormalities.setText(abnormality)
                        }
                        list.forEach { item ->
                            item.isSelected = item.postContent == abnormality || item.content == abnormality
                        }

                        myAdapter.submitList(list)
                    }
                }
                else if(status == "Door Locked"){
                    if (dl.isNotEmpty()) {
                        uri = SavedMeterImage.resolve(requireContext(), dl.last().imageKwhOrMd)
                        if (uri != null) ivImage.setImageURI(uri) else ivImage.setImageResource(R.drawable.addimage)
                        val abnormality = dl.last().abnormalities
                        Log.i("abnormality", abnormality)
                        ACTAbnormalities.post {
                            ACTAbnormalities.setText(abnormality)
                        }
                        list.forEach { item ->
                            item.isSelected = item.postContent == abnormality || item.content == abnormality
                        }

                        myAdapter.submitList(list)
                    }
                }


                val hasKwh = kwhList.any(::hasValidSavedReading)
                val hasMd = !showMd || mdList.any(::hasValidSavedReading)
                val hasPf = !showPf || powerFactorList.any(::hasValidSavedReading)
                val hasEKwh = !showEKWH || eKwhList.any(::hasValidSavedReading)
                val hasEKvah = !showEKVAH || eKvahList.any(::hasValidSavedReading)
                val hasKvah = !showKVAH || kvahList.any(::hasValidSavedReading)

                // only enable Next when status==Ok *and* every visible row is done
                if (isSpecialStatusSelected) {
                    btnNext.isEnabled = !isOfflineWorkflow
                    btnNext.visibility = if (isOfflineWorkflow) View.GONE else View.VISIBLE
                    btnSaveForLater.visibility = if (isOfflineWorkflow) View.VISIBLE else View.GONE
                    btnSaveForLater.isEnabled = isOfflineWorkflow
                } else if (isOfflineWorkflow) {

                    btnNext.isEnabled = false
                    btnNext.visibility = View.GONE
                    btnSaveForLater.visibility = View.VISIBLE
                    btnSaveForLater.isEnabled = kwhList.isNotEmpty()
                            && (!showMd || mdList.isNotEmpty())
                            && (!showPf || powerFactorList.isNotEmpty())
                            && (!showEKWH || eKwhList.isNotEmpty())
                            && (!showEKVAH || eKvahList.isNotEmpty())
                            && (!showKVAH || kvahList.isNotEmpty())




//                    if(btnSaveForLater.isEnabled){
//                        Toast.makeText(requireContext(), "No Internet Connection Please Save Data !!",
//                            Toast.LENGTH_LONG).show()
//                    }

                }
                else {
                    btnSaveForLater.visibility = View.GONE
                    btnSaveForLater.isEnabled = false
                    btnNext.visibility = View.VISIBLE
                    btnNext.isEnabled = (status == "Ok")
                            && hasKwh
                            && hasMd
                            && hasPf
                            && hasEKwh
                            && hasEKvah
                            && hasKvah
                }



                if (kwhList.isNotEmpty()) {
                    llKwhReading.background =
                        resources.getDrawable(R.drawable.card_background_decorate_green)
                } else {
                    llKwhReading.background = resources.getDrawable(R.drawable.ripple)
                }

                if (showMd) {
                    if (mdList.isNotEmpty()) {
                        llMdReading.background =
                            resources.getDrawable(R.drawable.card_background_decorate_green)
                    } else {
                        llMdReading.background = resources.getDrawable(R.drawable.ripple)
                    }
                } else {
                    llMdReading.visibility = View.GONE
                }

                if(showKVAH){
                    if(kvahList.isNotEmpty()){
                        llKvahReading.background =
                            resources.getDrawable(R.drawable.card_background_decorate_green)
                    } else {
                        llKvahReading.background = resources.getDrawable(R.drawable.ripple)
                    }
                }
                else {
                    llKvahReading.visibility = View.GONE
                }

                if (showEKWH) {
                    if (eKwhList.isNotEmpty()) {
                        llEKwhReading.background =
                            resources.getDrawable(R.drawable.card_background_decorate_green)
                    } else {
                        llEKwhReading.background = resources.getDrawable(R.drawable.ripple)
                    }
                } else {
                    llEKwhReading.visibility = View.GONE
                }

                if (showEKVAH) {
                    if (eKvahList.isNotEmpty()) {
                        llEKvahReading.background =
                            resources.getDrawable(R.drawable.card_background_decorate_green)
                    } else {
                        llEKvahReading.background = resources.getDrawable(R.drawable.ripple)
                    }
                } else {
                    llEKvahReading.visibility = View.GONE
                }

                if (showPf) {
                    if (powerFactorList.isNotEmpty()) {
                        llPfReading.background =
                            resources.getDrawable(R.drawable.card_background_decorate_green)
                    } else {
                        llPfReading.background = resources.getDrawable(R.drawable.ripple)
                    }

                } else {
                    llPfReading.visible(false)
                }
            }
        }
    }

    /**
     * Shows a bottom sheet dialog for selecting abnormalities.
     */

    private fun showDataLostWarning() {
        val dataLostDialog = AlertDialog.Builder(requireContext())
            .setTitle(getString(R.string.warning))
            .setMessage(getString(R.string.warning_message))
            .setPositiveButton("Ok") { box, _ ->
                viewModel.tempDeleteAll(consumerNo!!)
                box.dismiss()
            }
            .setNegativeButton("cancel") { box, _ ->
                Log.d("FATAL", "showDataLostWarning: ")
                binding.rbOk.performClick()
                box.dismiss()
            }
        dataLostDialog.show()
    }

    private fun saveSpecialStatusForLater() {
        if (!isOfflineWorkflow) {
            Toast.makeText(requireContext(), "Save for Later is available offline", Toast.LENGTH_SHORT).show()
            return
        }
        val consumer = consumerNo?.trim().orEmpty()
        val selectedReason = binding.ACTAbnormalities.text.toString().trim()
        val imageUri = uri
        if (consumer.isEmpty()) {
            Toast.makeText(requireContext(), "Consumer number is missing", Toast.LENGTH_SHORT).show()
            return
        }
        if (status != "Door Locked" && status != "Meter Defective") {
            Toast.makeText(requireContext(), "Select Door Locked or Meter Defective", Toast.LENGTH_SHORT).show()
            return
        }
        if (selectedReason.isEmpty()) {
            binding.tilAbnormalities.error = getString(R.string.select_abnormality)
            return
        }
        if (imageUri == null || SavedMeterImage.resolve(requireContext(), imageUri.toString()) == null) {
            Toast.makeText(requireContext(), "Capture a valid premises photo before saving", Toast.LENGTH_SHORT).show()
            return
        }

        val pending = createSpecialStatusRecord(selectedReason, imageUri)
        binding.btnSaveForLater.isEnabled = false
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                viewModel.saveTempMeter(pending)
                Toast.makeText(requireContext(), "Saved for later", Toast.LENGTH_SHORT).show()
                requireActivity().finish()
            } catch (error: Exception) {
                if (_binding != null) binding.btnSaveForLater.isEnabled = true
                Log.e("StatusFragment", "Unable to save special status locally", error)
                context?.let {
                    Toast.makeText(it, "Could not save locally. Please try again", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun persistSpecialStatusDraftIfReady() {
        if (!isOfflineWorkflow || (status != "Door Locked" && status != "Meter Defective")) return
        if (consumerNo.isNullOrBlank()) return
        val reason = binding.ACTAbnormalities.text.toString().trim()
        val imageUri = uri ?: return
        if (reason.isEmpty() || SavedMeterImage.resolve(requireContext(), imageUri.toString()) == null) return
        viewModel.tempMeterInsert(createSpecialStatusRecord(reason, imageUri))
    }

    private fun createSpecialStatusRecord(reason: String, imageUri: Uri) = Meter(
        meterStatus = status,
        abnormalities = reason,
        remark = binding.etremark.text.toString().trim(),
        imageKwhOrMd = imageUri.toString(),
        consumerNo = consumerNo?.trim().orEmpty(),
        isKwhOrMD = "E",
        isOflineMode = true
    )

    private fun hasValidSavedReading(meter: Meter): Boolean {
        val hasValue = meter.readingKwh.isNotBlank() || meter.manual.isNotBlank()
        return hasValue && SavedMeterImage.hasReadableFile(requireContext(), meter.imageKwhOrMd)
    }

    // what are the resons that we
    /**
     * Starts the camera and sets up use cases for preview, image capture, and analysis.
     */
    @SuppressLint("UnsafeOptInUsageError")
    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(requireContext())

        cameraProviderFuture.addListener(kotlinx.coroutines.Runnable {
            val cameraProvider: ProcessCameraProvider = cameraProviderFuture.get()
            val preview = Preview.Builder()
                .build()
                .also { it.setSurfaceProvider(preview?.surfaceProvider) }
            imageCapture = ImageCapture.Builder()
                .setTargetResolution(Size(320, 320))
                .setTargetRotation(Surface.ROTATION_0)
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

            } catch (exc: Exception) {
                Log.e("CAMERAX", "Use case binding failed", exc)
            }
        }, ContextCompat.getMainExecutor(requireContext()))
    }

    /**
     * Takes a photo using the cameraX and saves it to a file.
     */

    private fun takePhoto() {
        val imageCapture = imageCapture ?: return
        photoFile = File(
            outputDirectory,
            SimpleDateFormat(
                MainActivity.FILENAME_FORMAT,
                Locale.US
            ).format(System.currentTimeMillis()) + ".png"
        )

        val outputOptions = ImageCapture.OutputFileOptions.Builder(photoFile!!).build()
        imageCapture.takePicture(
            outputOptions, ContextCompat.getMainExecutor(requireContext()),
            object : ImageCapture.OnImageSavedCallback {
                override fun onError(exception: ImageCaptureException) {
//                    Log.e(MainActivity.TAG, "Photo capture failed: ${exception.message}", exception)
                    Toast.makeText(requireContext(), "${exception.message}", Toast.LENGTH_SHORT)
                        .show()
                }

                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    val savedUri = Uri.fromFile(photoFile)
                    val msg = "Photo captured succeeded: $savedUri"
                    Log.d("fileSize", "${photoFile!!.sizeInMb}")
                    uri = savedUri

                    // Toast.makeText(baseContext, fileName,Toast.LENGTH_SHORT).show()

                    //TODO: resize this bitmap and put it in a file, save this file uri to db.
//                    bitmap = BitmapFactory.decodeFile(photoFile!!.absolutePath)
//                    Log.d("ModelImage", bitmap.toString())
//                    val matrix = Matrix()
//                    matrix.postRotate(90F)
//
//                    val scaledBitmap =
//                        Bitmap.createScaledBitmap(bitmap, 320, 320, true)
//                    bitmap = Bitmap.createBitmap(
//                        scaledBitmap,
//                        0,
//                        0,
//                        scaledBitmap.width,
//                        scaledBitmap.height,
//                        matrix,
//                        true
//                    )
                    updateUi()
                    persistSpecialStatusDraftIfReady()
                }
            })
    }

    /**
     * Shows a bottom sheet dialog for capturing or selecting an image.
     */


    private fun showBottomSheet() {

        val bottomSheetBinding = CameraBottomSheetBinding.inflate(layoutInflater)
        preview = bottomSheetBinding.viewPreview
        if (status == "Door Locked") {
            bottomSheetBinding.apply {
                view7.visible(false)
                view8.visible(false)
                view9.visible(false)
                view10.visible(false)
                materialCardView.setBackgroundColor(
                    ContextCompat.getColor(
                        requireContext(),
                        R.color.transparent
                    )
                )
            }

        }

        val dialog = BottomSheetDialog(requireContext(), R.style.BottomSheetDialogTheme)
        dialog.behavior.maxHeight = 3000
        dialog.behavior.peekHeight = 3000
        dialog.behavior.isDraggable = false
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setCancelable(true)
        val window = dialog.window
        window!!.setBackgroundDrawable(
            ColorDrawable(
                ContextCompat.getColor(
                    requireContext(),
                    R.color.GRAYCOLOR
                )
            )
        )
        window.attributes.windowAnimations = R.style.DialogAnimation
        window.setGravity(Gravity.BOTTOM)
        dialog.setContentView(bottomSheetBinding.root)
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
        bottomSheetBinding.apply {
//            clMask.visible(false)

            sbZoom.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(p0: SeekBar?, p1: Int, p2: Boolean) {
                    camera?.cameraControl?.setLinearZoom(p1 / 100.toFloat())
                }

                override fun onStartTrackingTouch(p0: SeekBar?) {}
                override fun onStopTrackingTouch(p0: SeekBar?) {}
            })
            ivCamera.setOnClickListener {
                takePhoto()
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun updateUi() {
        binding.apply {
            ivImage.scaleType = ImageView.ScaleType.CENTER_CROP
            ivImage.setImageURI(uri)
        }
    }


    /**
     * Shows a bottom sheet dialog for selecting abnormalities.
     */
    private fun showAbBtmDialog() {
        dialog = BottomSheetDialog(requireActivity(), R.style.BottomSheetDialogTheme)

        val sheetView = layoutInflater.inflate(R.layout.dialog_menus_layout, null)
        val sheetBinding = DialogMenusLayoutBinding.bind(sheetView)

        sheetBinding.dialogRecyclerView.apply {
            adapter = myAdapter
            layoutManager = LinearLayoutManager(requireContext())
        }
        dialog.behavior.maxHeight = 1600
        dialog.behavior.peekHeight = 1600


        myAdapter.submitList(list)
        dialog.setCancelable(true)
        dialog.setContentView(sheetView)
        dialog.show()
    }

    private fun clearStatusUI() {
        binding.ivImage.setImageResource(R.drawable.addimage)
//        binding.ivImage.setImageDrawable(null)
        uri = null
        binding.ACTAbnormalities.setText("", false)

        val updatedList = list.map {
            it.copy(isSelected = false)
        }

        myAdapter.submitList(updatedList)
    }

    override fun onItemClickListener(myAbnormalitiesData: AbnormalitiesData, position: Int) {
        list.clear()
        list.addAll(dataList())
        list[position].isSelected = true
        myAdapter.notifyDataSetChanged()
        abnormalities = myAbnormalitiesData.postContent
//        Toast.makeText(requireContext(), myAbnormalitiesData.content, Toast.LENGTH_SHORT).show()
        binding.ACTAbnormalities.setText(myAbnormalitiesData.postContent)
        dialog.dismiss()
        persistSpecialStatusDraftIfReady()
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

    private fun dataList(): MutableList<AbnormalitiesData> {
        val list = mutableListOf<AbnormalitiesData>()
        list.add(
            AbnormalitiesData(
                "Meter",
                "Inside the Premises",
                "Meter Shifting to Doorbell Loc",
                2
            )
        )

        list.add(AbnormalitiesData("Meter", "On Height", "Meter On Height", 3))
        list.add(AbnormalitiesData("Meter", "Dirty", "Dirty Meter", 4))
        list.add(AbnormalitiesData("Meter", "Broken", "Meter Broken/Seal", 5))
        list.add(AbnormalitiesData("Meter", "Broken Seal", "Meter Broken/Seal", 6))
        list.add(AbnormalitiesData("Meter", "No Meter", "No Meter", 7))
        list.add(AbnormalitiesData("Meter", "Bypass", "Meter Bypass", 8))
        list.add(AbnormalitiesData("Meter", "Electro-Mechanical", "Electro-Mechanical Meter", 8))
        list.add(AbnormalitiesData("Meter", "Serial Mismatch", "Meter Number Mismatch", 9))
        list.add(AbnormalitiesData("Meter", "Digits Mismatch", "Mtr. Digit Mismatch", 10))

        list.add(AbnormalitiesData("Suspected", "Theft", "Theft", 11))
        list.add(AbnormalitiesData("Suspected", "Faulty", "Suspected Faulty", 12))

        list.add(
            AbnormalitiesData(
                "Consumer",
                "Refused Reading",
                "Reading Refused by Consumer",
                13
            )
        )
        list.add(AbnormalitiesData("Consumer", "Untraceable", "Consumer Not Traceable", 14))
        list.add(AbnormalitiesData("Consumer", "Category Mismatch", "Category Mismatch", 15))
        return list
    }

    private fun getSectionDetails() {

        CoroutineScope(Dispatchers.IO).launch {
//            val list = gson.fromJson(jsonString, Array<SectionData>::class.java).asList()
            val list = repository.getSectionData()
//        val sectionList = mutableListOf<String>()

            list.forEach {
                if (it.sectionCode == section) {
                    zone = it.zone
                    circle = it.circleName
                    division = it.divisionName
                    divisionCode = it.divisionCode
                    subDiv = it.subDivOrTown
                    agencyName = it.agencyName
                    agencyCode = it.agencyCode
                }
            }
        }
    }

    private fun getPreviousReadingValues(intent: Intent?) {
        val preReadingValues = intent?.extras?.getString("PREV_READING_VALUES")?.trimIndent()

        val gson = Gson()
        val preReadingData = gson.fromJson(preReadingValues, PreviousReadingData::class.java)

        Log.d("FATAL EXCEPTION: main", "getPreviousReadingValuesjson: $preReadingData")
        prevReading = preReadingData.KWH ?: preReadingData.KVAH
//        if (prevReading == null)
//            prevReading = preReadingData.KVAH
        prevMdReading = preReadingData.Max_Demand
        prevPfReading = preReadingData.PF

        Log.d(
            "FATAL EXCEPTION: main",
            "getPreviousReadingValues: $prevReading $prevMdReading $prevPfReading"
        )
    }

    /**
     * Gets the current location of the device.
     */

    private fun checkLocationSettings() {

        val locationRequest = LocationRequest.Builder(
            Priority.PRIORITY_HIGH_ACCURACY,
            1000
        ).build()

        val builder = LocationSettingsRequest.Builder()
            .addLocationRequest(locationRequest)
            .setAlwaysShow(true)

        val client = LocationServices.getSettingsClient(requireContext())
        val task = client.checkLocationSettings(builder.build())

        task.addOnSuccessListener {
            getLocation()
        }

        task.addOnFailureListener { exception ->
            if (exception is ResolvableApiException) {
                try {
                    val intentSenderRequest =
                        IntentSenderRequest.Builder(exception.resolution).build()
                    gpsResolutionLauncher.launch(intentSenderRequest)
                } catch (_: Exception) { }
            } else {
                showLocationRequiredDialog()
            }
        }
    }

    private fun showLocationRequiredDialog() {
        androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setTitle("Location Required")
            .setMessage("Please turn ON your location to continue.")
            .setCancelable(false)
            .setPositiveButton("Open Settings") { _, _ ->
                startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            }
            .setNegativeButton("Exit App") { _, _ ->
                findNavController().popBackStack()
            }
            .show()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 2001) {
            // Always re-check when returning from Google's dialog
            if(resultCode == Activity.RESULT_OK){
                checkLocationSettings()

            }else{
                requireActivity().finishAffinity()
            }
        }
    }


    @SuppressLint("MissingPermission")
    private fun getLocation() {

        val fused =
            LocationServices.getFusedLocationProviderClient(requireActivity())

        fused.getCurrentLocation(
            Priority.PRIORITY_HIGH_ACCURACY,
            CancellationTokenSource().token
        ).addOnSuccessListener { location ->

            if (location != null) {

                latitude = location.latitude.toString()
                longitude = location.longitude.toString()

                Log.d("LATLNG", "Current: $latitude, $longitude")

            } else {

                Log.d("LATLNG", "Current location NULL → trying lastLocation")

                fused.lastLocation
                    .addOnSuccessListener { lastLoc ->

                        if (lastLoc != null) {

                            latitude = lastLoc.latitude.toString()
                            longitude = lastLoc.longitude.toString()

                            Log.d(
                                "LATLNG",
                                "LastLocation: $latitude, $longitude"
                            )

                        } else {

                            Log.d("LATLNG", "LastLocation also NULL")
                        }
                    }
            }
        }
    }



    override fun onResume() {
        super.onResume()
        val activity = activity as MainActivity
//        getLocation()
        activity.apply {
            checkDateTimeAutomatic()
            checkInternetConnectivity()
        }

        val fine = Manifest.permission.ACCESS_FINE_LOCATION
        val coarse = Manifest.permission.ACCESS_COARSE_LOCATION

// Check only LOCATION permissions
        if (
            ActivityCompat.checkSelfPermission(requireContext(), fine) != PackageManager.PERMISSION_GRANTED &&
            ActivityCompat.checkSelfPermission(requireContext(), coarse) != PackageManager.PERMISSION_GRANTED
        ) {

            // Request only LOCATION permissions
            ActivityCompat.requestPermissions(
                requireActivity(),
                arrayOf(fine, coarse),
                2002
            )

            return
        }

        checkLocationSettings()
    }


    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}

