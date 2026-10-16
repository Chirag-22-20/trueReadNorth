package com.sujanix.truereadlink.ui.fragment

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.widget.PopupMenu
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.google.android.material.transition.MaterialSharedAxis
import com.sujanix.truereadlink.R
import com.sujanix.truereadlink.data.model.BillingData
import com.sujanix.truereadlink.data.model.MeterData
import com.sujanix.truereadlink.data.remote.Resource
import com.sujanix.truereadlink.data.repository.UserRepository
import com.sujanix.truereadlink.databinding.FragmentProfileBinding
import com.sujanix.truereadlink.ui.activity.MainActivity
import com.sujanix.truereadlink.ui.activity.StartActivity
import com.sujanix.truereadlink.ui.viewmodel.MLExecutionViewModel
import com.sujanix.truereadlink.utils.ChangeLanguageHelper
import com.sujanix.truereadlink.utils.UserPreferences
import com.sujanix.truereadlink.utils.exportBillingCsv
import com.sujanix.truereadlink.utils.exportCsv
import com.sujanix.truereadlink.utils.exportDoorLockCsv
import com.sujanix.truereadlink.utils.toTimeStampExit
import com.sujanix.truereadlink.utils.visible
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate
import java.util.Date
import javax.inject.Inject

/**
 * A Fragment that displays and manages user profile information.
 *
 * This fragment handles user profile data, synchronizes data with the repository,
 * manages user settings, and provides functionality for exporting data and logging out.
 */
@AndroidEntryPoint
class ProfileFragment : Fragment(R.layout.fragment_profile) {

    private val TAG: String = "ProfileFragment"

    /**
     * List of meter data for doors locked today.
     */
    private var thisDayDoorLocked: List<MeterData> = emptyList()

    @Inject
    lateinit var preferences: UserPreferences

    /**
     * View binding for the fragment's layout.
     */
    private var _binding: FragmentProfileBinding? = null
    private val binding get() = _binding!!

    /**
     * ViewModel for handling the data related to machine learning execution.
     */
    private val viewModel: MLExecutionViewModel by viewModels()

    /**
     * List of meter data.
     */
    var list: List<MeterData> = emptyList()

    /**
     * List of meter data for doors locked.
     */
    var doorLockedList: List<MeterData> = emptyList()

    @Inject
    lateinit var repository: UserRepository


    /**
     * Called when the fragment's view has been created. Initializes view bindings,
     * sets up listeners, and configures UI elements.
     *
     * @param view The view returned by `Fragment.onCreateView()`.
     * @param savedInstanceState If non-null, this fragment is being re-constructed from a previous saved state.
     */
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        enterTransition = MaterialSharedAxis(MaterialSharedAxis.Z, /* forward= */ false)
        reenterTransition = MaterialSharedAxis(MaterialSharedAxis.Z, /* forward= */ false)
        exitTransition = MaterialSharedAxis(MaterialSharedAxis.X, /* forward= */ true)


        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner,
            object : OnBackPressedCallback(true) { // Enable callback initially
                override fun handleOnBackPressed() {
                    requireActivity().finish()
                }
            }
        )
        _binding = FragmentProfileBinding.bind(view)
        val activity = (activity as StartActivity)
        binding.apply {
            btnSync.setOnClickListener {
                if(isInternetAvailable()) {
                    btnSync.text = ""
                    progressSync.visible(true)
                    it.isEnabled = false
                    viewModel.uploadBulkConsumer()
                } else {
                    Toast.makeText(requireContext(), "No internet available", Toast.LENGTH_LONG).show()
                }
            }
            btnLogOut.setOnClickListener {
                val profileMenu = PopupMenu(requireContext(), btnLogOut)
                val changeLanguageHelper = ChangeLanguageHelper(requireActivity())
                profileMenu.menuInflater.inflate(R.menu.profile_menu, profileMenu.menu)
                handleOnMenuItemClick(profileMenu, changeLanguageHelper)
            }

            CoroutineScope(Dispatchers.Main).launch {

                list = repository.getMeterData()

                viewModel.getMeterDataLive.observe(viewLifecycleOwner) { list ->
                    if (list.isNotEmpty()) {

//                    val time = Calendar.getInstance().time
                        fetchDate(list.distinct())
                    }
                }

                ivNotif.setOnClickListener {
                    if(doorLockedList.isNotEmpty())
                        activity.exportDoorLockCsv(thisDayDoorLocked)
//                        activity.exportDoorLockCsv(doorLockedList)
                    else
                        Toast.makeText(
                            requireContext(),
                            "No Door Locked data present",
                            Toast.LENGTH_SHORT
                        ).show()
                }

                preferences.accessUserData.collect {
                    if (it != null) {
                        tvName.text = it.mrName
                        tvMrId.text = it.mrId

                        try {
                            Glide.with(requireContext())
                                .load(it.mrPhoto)
                                .diskCacheStrategy(DiskCacheStrategy.ALL)
                                .into(ivMrcImage)
                        }catch (e: Exception) {
                            Log.d("FATAL", "observerLogin: $e")
                                ivMrcImage.setImageDrawable(resources.getDrawable(R.drawable.add_user))
                        }
                    }
                }
            }
            ivExport.setOnClickListener {
                Toast.makeText(requireContext(), "Uploading CSV...", Toast.LENGTH_SHORT).show()
                if(list.isNotEmpty())
                    activity.exportCsv(list)

                if(getBillingData().isNotEmpty()){
                    activity.exportBillingCsv(getBillingData())
                }
            }
        }
//        if(list.isNotEmpty())
//            exportCsv(list)

        val mi = ActivityManager.MemoryInfo()
        val activityManager = activity?.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager?
        activityManager!!.getMemoryInfo(mi)
        val availableMegs = mi.availMem / 0x100000L

        Log.d("FATAL", "onViewCreated: ${availableMegs / 1024}GB")

//Percentage can be calculated for API 16+

//Percentage can be calculated for API 16+
        val percentAvail = (mi.availMem / mi.totalMem) * 100.0
//        Log.d("FATAL", "percentAvail: ${mi.availMem} ${mi.totalMem}")
        Log.d("FATAL", "Low memory? : ${mi.lowMemory}")
        observeBulkConsumer()
    }

    private fun observeBulkConsumer(){
        binding.apply {
            viewModel.addBulkConsumerResponse.observe(viewLifecycleOwner) { response ->
                Log.d(TAG, "observeBulkConsumer: $response")
                when(response){
                    is Resource.Success -> {
                        Handler(Looper.getMainLooper()).post {
                            btnSync.text = getString(R.string.sync_data)
                            progressSync.visible(false)
                            btnSync.isEnabled = true
                        }
                    }
                    is Resource.Failure -> {
                        Log.d("FATAL", "onViewCreated: ${response.errorBody}")
                        Handler(Looper.getMainLooper()).post {
                            btnSync.text = getString(R.string.sync_data)
                            progressSync.visible(false)
                            btnSync.isEnabled = true
                        }
                    }
                    else -> {}
                }
            }
        }
    }

    /**
     * Handles menu item clicks in the profile menu.
     *
     * @param profileMenu The `PopupMenu` instance for profile options.
     * @param changeLanguageHelper Helper for changing language settings.
     */
    private fun handleOnMenuItemClick(profileMenu: PopupMenu, changeLanguageHelper: ChangeLanguageHelper) {
        profileMenu.setOnMenuItemClickListener {
            when(it.itemId){
                R.id.notification -> {
                    findNavController().navigate(R.id.action_profileFragment_to_notificationFragment)
                }
                R.id.logout -> {
                    logOut()
                }
                R.id.language -> {
                    changeLanguageHelper.changeLanguage()
                }
                R.id.settings -> {
                    openAppSetting()
                }
            }
            true
        }
        profileMenu.show()
    }

    /**
     * Opens the app settings page.
     */
    private fun openAppSetting() {
        val intent = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        Log.d("packageName", "openAppSetting: ${requireContext().packageName}")
        intent.data = Uri.fromParts("package",  requireContext().packageName, null)
        if(intent.resolveActivity(requireActivity().packageManager) != null)
            startActivity(intent)
    }

    /**
     * Fetches and processes meter data to update UI elements.
     *
     * @param list The list of `MeterData` to process.
     */
    private fun fetchDate(list: List<MeterData>) {
        val currentTimestamp = Date().time
        val today = LocalDate.now() //yyyy-mm-dd
        val firstOfThisMonth = today.withDayOfMonth(1)//yyyy-mm-dd

        val distinctConsumer = list.groupBy { it.consumerAcNo }.values.map { it.last() }

        val thisDayCount = distinctConsumer.count {
            it.readingDate.toLong() in today.toString().toTimeStampExit()!!..currentTimestamp
        }

        thisDayDoorLocked = distinctConsumer.filter {
            it.readingDate.toLong() in today.toString().toTimeStampExit()!!..currentTimestamp
        }

        val thisMonthData = distinctConsumer.filter {
//            it.readingDate.toLong() in firstOfThisMonth.toString().toTimeStampExit()!!..today.toString().toTimeStampExit()!!
            it.readingDate.toLong() in firstOfThisMonth.toString().toTimeStampExit()!!..currentTimestamp
        }

        if (thisMonthData.isNotEmpty()) {
            doorLockedList = thisMonthData.filter { it.presentMeterStatus == "Door Locked" }
            val doorLockCount = doorLockedList.count()
            val defectiveCount = thisMonthData.count { it.presentMeterStatus == "Meter Defective" }
            val okCount = thisMonthData.count { it.presentMeterStatus == "Ok" }
            val passedCount = thisMonthData.count { it.ocrKwhStatus == "Passed"}
            val failedCount = thisMonthData.count { it.ocrKwhStatus == "Failed"}
            val syncedData = thisMonthData.count { it.isPushed }
            val pendingData = list.count { !it.isPushed }

            if(passedCount > 0) {
                val accuracy = Math.round(passedCount.toFloat() / okCount.toFloat() * 10000.0) / 100.0
                binding.tvAccuracy.text = "$accuracy%"
            }
            binding.apply {
                tvTodayData.text = thisDayCount.toString()
                tvMonthlyData.text = thisMonthData.size.toString()
                tvDefective.text = defectiveCount.toString()
                tvDoorLock.text = doorLockCount.toString()
                tvOkMeter.text = okCount.toString()
                tvPassed.text = passedCount.toString()
                tvFailed.text = failedCount.toString()
                tvSyncData.text = syncedData.toString()
                tvPendingData.text = pendingData.toString()
            }
            if(pendingData<1){
                //files/trueread_images /data/data/com.sujanix.truereadlink/files/trueread_images
                //files .tmp
                //cache .tmp
                Log.i("TEMP DATA CLEAR HIT", "HIT WORKING")
                clearAppTempData(requireContext())
            }
        }
    }

    /**
     * Retrieves billing data from the content provider.
     *
     * @return A list of `BillingData` items.
     */

    fun clearAppTempData(context: Context) {
        // Delete folder
        val imageDir = File(context.filesDir, "trueread_images")
        if (imageDir.exists()) imageDir.deleteRecursively()

        // Delete .tmp in files


        Log.d("CLEANUP", "All temp data cleared")
    }
    private fun getBillingData(): List<BillingData> {
        val billingList = mutableListOf<BillingData>()
        try {
            val uri = Uri.parse("content://com.sujanix.truereadlink.provider/bill")
            val cursor = context?.contentResolver?.query(uri, null, null, null, "_id")

            Log.d("FATAL EXCEPTION: main", "Cursor: $cursor")
            if (cursor != null) {
                Log.d("FATAL EXCEPTION: main", "getBillingData: cursor is not null")
                while (cursor.moveToNext()) {
                    Log.d("FATAL", "getBillingData: ${cursor.getString(1)} ${cursor.getString(2)}")
                    billingList.add(
                        BillingData(
//                        cursor.getString(0) ?: "",
                            cursor.getString(1) ?: "",
                            cursor.getString(2) ?: "",
                            cursor.getString(3) ?: "",
                            cursor.getString(4) ?: "",
                            cursor.getString(5) ?: "",
                            cursor.getString(6) ?: "",
                            cursor.getString(7) ?: "",
                            cursor.getString(8) ?: "",
                            cursor.getString(9) ?: "",
                            cursor.getString(10) ?: "",
                            cursor.getString(11) ?: "",
                            cursor.getString(12) ?: "",
                            cursor.getString(13) ?: "",
                            cursor.getString(14) ?: "",
                            cursor.getString(15) ?: "",
                            cursor.getString(16) ?: "",
                            cursor.getString(17) ?: "",
                            cursor.getString(18) ?: "",
                            cursor.getString(19) ?: ""
                        )
                    )
                }
            } else {
                Log.d("FATAL EXCEPTION: main", "getBillingData: cursor is null")
                Handler(Looper.getMainLooper()).post {
                    Toast.makeText(
                        context,
                        "Error: cursor is null",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
            cursor?.close()
            return billingList
        } catch (e: Exception){
            Handler(Looper.getMainLooper()).post {
                Toast.makeText(
                    context,
                    "Error: ${e.message}",
                    Toast.LENGTH_LONG
                )
                    .show()
            }
            return emptyList()
        }
    }

    /**
     * Checks whether the device is connected to the internet.
     *
     * @return `true` if the device is connected to the internet, `false` otherwise.
     */
    private fun isInternetAvailable(): Boolean{
        var isConnected = false
        val connectivityManager = activity?.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val activeNetwork = connectivityManager.activeNetwork ?: return false
        val networkCapabilities = connectivityManager.getNetworkCapabilities(activeNetwork) ?: return false
        isConnected = when {
            networkCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> true
            networkCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> true
            networkCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> true
            else -> false
        }
        return isConnected
    }

    /**
     * Shows a logout confirmation dialog and logs the user out if confirmed.
     */
    private fun logOut(){
        val dialog = AlertDialog.Builder(requireContext())
            .setTitle("Logout!")
            .setMessage("Are you sure, you want to logout?")
            .setPositiveButton("Logout"){ box, _ ->
                box.dismiss()
                findNavController().popBackStack()
                CoroutineScope(Dispatchers.IO).launch {
                    preferences.clear()
                }
            }
            .setNegativeButton("No"){ box, _ ->
                box.dismiss()
            }
        dialog.show()
    }

    override fun onResume() {
        super.onResume()
        (activity as StartActivity).setProfileFragmentVisible(true)
    }

    override fun onPause() {
        super.onPause()
        (activity as StartActivity).setProfileFragmentVisible(false)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }


}