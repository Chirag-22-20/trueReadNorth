package com.sujanix.truereadlink.ui.activity

import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import com.sujanix.truereadlink.utils.AppLog as Log
import android.view.View
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.navigation.compose.rememberNavController
import com.google.firebase.auth.*
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.FirebaseRemoteConfigSettings
import com.google.gson.Gson
import com.sujanix.truereadlink.R
import com.sujanix.truereadlink.data.local.entity.SectionData
import com.sujanix.truereadlink.data.remote.Resource
import com.sujanix.truereadlink.data.remote.request.MrId
import com.sujanix.truereadlink.data.repository.UserRepository
import com.sujanix.truereadlink.ui.TrueReadApp
import com.sujanix.truereadlink.ui.activity.MainActivity.Companion.TAG
import com.sujanix.truereadlink.ui.navigations.AuthNavigation
import com.sujanix.truereadlink.ui.theme.TrueReadLinkTheme
import com.sujanix.truereadlink.ui.viewmodel.MLExecutionViewModel
import com.sujanix.truereadlink.utils.ChangeLanguageHelper
import com.sujanix.truereadlink.utils.Constants.NEW_APK_URL
import com.sujanix.truereadlink.utils.DownloadHelper
import com.sujanix.truereadlink.utils.UserPreferences
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.util.*
import javax.inject.Inject
import kotlin.toString

/**
 * This activity is entry point if the user directly opens the app.
 * This activity contains the login screen.
 * registration screen and dashboard/profile screen.
 */
@AndroidEntryPoint
class StartActivity : AppCompatActivity() {
    private  val viewModel : MLExecutionViewModel by viewModels()
    @Inject
    lateinit var repository: UserRepository
    @Inject
    lateinit var preferences: UserPreferences

    private var mFirebaseRemoteConfig: FirebaseRemoteConfig? = null
    @Volatile private var mrId: String = "" // set on the IO thread, read in onStart
    private var isProfileFragmentVisible = false
    private var subDiv : String = ""

    var isServerActive: Boolean? = null

    /**
     * This function is called when the activity is created. It is used to check the runtime permissions of the app.
     * and also checks if the user is logged in or not.
     */
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setTheme(R.style.AppTheme_OCR)
        setContent {
            TrueReadLinkTheme {
                TrueReadApp()
            }
        }

        //viewModel.addConsumer()
        ChangeLanguageHelper(this).also { it.loadLocale() }

        CoroutineScope(Dispatchers.IO).launch {
//            repository.getBillingData()


            preferences.accessUserData.collect {

                if (it != null) {
                    subDiv = it.subdivision
                    val wasUnknown = mrId.isBlank()
                    mrId = intent.getStringExtra("METER_READER_ID") ?: it.mrId
                    // onStart ran before the reader ID was loaded: ask for the subdivision now.
                    if (wasUnknown && mrId.isNotBlank()) { val id = mrId; runOnUiThread { viewModel.getMrSubdiv(id) } }
                }
            }
        }
        observeSubdivision()
        viewModel.getSectionData()
        viewModel.sectionDataResponse.observe(this){
            CoroutineScope(Dispatchers.IO).launch {
                when (it) {
                    is Resource.Success -> {
                        try {
                            repository.deleteSectionData()
                            repository.insertSectionList(it.value)
                            Log.d("INSERT", "INSERT WORKING")
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                    }

                    is Resource.Failure -> {
                        try {
                            if (repository.getSectionData().isEmpty()) {
                                val inputStream: InputStream =
                                    application?.assets?.open("section.json") as InputStream
                                val size: Int = inputStream.available()
                                val buffer = ByteArray(size)
                                inputStream.read(buffer)
                                val jsonString = String(buffer)
                                val gson = Gson()

                                val list =
                                    gson.fromJson(jsonString, Array<SectionData>::class.java)
                                        .asList()
                                repository.insertSectionList(list)
                            }
                        } catch (e: Exception){
                            e.printStackTrace()
                        }
                    }

                    Resource.Loading -> {}
                }
            }
        }

    }

    /**
     * This function is used to check the version of the app.
     */
    private fun appUpdate(subDiv:String) {
        val defaultsRate = HashMap<String, Any>()
        defaultsRate["new_sb_fg_version"] = getVersionCode().toString()
        mFirebaseRemoteConfig = FirebaseRemoteConfig.getInstance()
        val configSettings: FirebaseRemoteConfigSettings = FirebaseRemoteConfigSettings.Builder()
            .setMinimumFetchIntervalInSeconds(10) // change to 3600 on published app
            .build()
        mFirebaseRemoteConfig!!.setConfigSettingsAsync(configSettings)
        mFirebaseRemoteConfig!!.setDefaultsAsync(defaultsRate)
        mFirebaseRemoteConfig!!.fetchAndActivate().addOnCompleteListener(this) { task ->
            if (task.isSuccessful) {
//                val json = mFirebaseRemoteConfig!!.getString("new_sb_fg_version")
                val json = mFirebaseRemoteConfig!!.getString("new_sb_fg_version")

                Log.d("UPDATE", "json = $json")

                val rootObject = JSONObject(json)
                val subdivisions = rootObject.getJSONArray("subdivisions")

                for(i in 0 until subdivisions.length()){
                    val subdivision = subdivisions.getJSONObject(i)
                    if (subdivision == null) {
                        Log.e("UPDATE", "Null subdivision at index $i")
                        continue
                    }
                    val name = subdivision.getString("name")
                    val versionCode = subdivision.getInt("version_code")

                    if(name.equals(subDiv, ignoreCase = true)){
                        Log.d(
                            "UPDATE",
                            "Matched $name Remote=$versionCode Current=${getVersionCode()}"
                        )

                        Log.d("FATAL", "appUpdate: $versionCode")
                        if (versionCode.toInt() > getVersionCode()) showTheDialog()
                    }
                }
                val data: String = mFirebaseRemoteConfig!!.getString("mr_ids")

                isServerActive = mFirebaseRemoteConfig?.getBoolean("server_active")
                val batchSize = mFirebaseRemoteConfig?.getLong("data_batch_size")
                if (batchSize != null) {
                    viewModel.setDataUploadBatchSize(batchSize.toInt())
                }

                val gson = Gson()
                val mrNeedsUpdate = gson.fromJson(data, Array<MrId>::class.java).contains(MrId(mrId))
//                val mrUpdate = gson.fromJson(data, MrUpdate::class.java)
//                val mrNeedsUpdate = mrUpdate.mr_id.contains(MrId(mrId)) && mrUpdate.version.toInt() > getVersionCode()
                Log.d("FATAL", "appUpdate_data2: $mrNeedsUpdate")
                if(mrNeedsUpdate) showTheDialog()

//                Log.d("FATAL", "appUpdate: $new_version_code ${getVersionCode()}")
//                if (new_version_code.toInt() > getVersionCode()) showTheDialog()

            } else Log.e(
                "MYLOG",
                "mFirebaseRemoteConfig.fetchAndActivate() NOT Successful"
            )
        }
    }

    fun isServerRunning() = isServerActive

    /**
     * This function shows a dialog to update the app.
     */
    private fun showTheDialog() {
        val downloadHelper = DownloadHelper(this, NEW_APK_URL)
        val dialog = AlertDialog.Builder(this)
            .setTitle("Update")
            .setMessage("New update available. Please update to the latest version.")
            .setPositiveButton("UPDATE", null)
            .show()
        dialog.setCancelable(false)
        val positiveButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
        positiveButton.setOnClickListener { v: View? ->
            try {
//                downloadHelper.enqueueDownload()
                dialog.dismiss()
                startActivity(
                    Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse(NEW_APK_URL)
                    )
                )
            } catch (anfe: ActivityNotFoundException) {
                startActivity(
                    Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse(NEW_APK_URL)
                    )
                )
            }
        }
    }

    /**
     * This function gets the version code of the app.
     */
    private fun getVersionCode(): Int {
        var pInfo: PackageInfo? = null
        try {
            pInfo = packageManager.getPackageInfo(packageName, 0)
        } catch (e: PackageManager.NameNotFoundException) {
            Log.i("MYLOG", "NameNotFoundException: " + e.message)
        }
        assert(pInfo != null)
        return pInfo!!.versionCode
    }
    //VersionDialog

    /**
     * This function is called when the activity is started. It is used to check the version of the app.
     */
    override fun onStart() {
        super.onStart()
        // Before the reader ID is loaded the server can only answer 400; the ID collector asks then.
        if (mrId.isNotBlank()) viewModel.getMrSubdiv(mrId)
    }

    /** Registered once (it used to be added again on every onStart, so each answer was handled several times). */
    private fun observeSubdivision() {
        viewModel.subdivision.observe(this) { result ->

            when (result) {

                is Resource.Loading -> {
                    // loading
                }

                is Resource.Success -> {

                    if (result.value.success) {

                        val subDiv = result.value.ofc_subdivision

                        Log.d("MR_SUBDIV", "Sub Division = $subDiv")

                        if (!subDiv.isNullOrBlank()) {
                            appUpdate(subDiv)
                        }
                    }
                }

                is Resource.Failure -> {

                    Log.e(
                        "MR_SUBDIV",
                        "Error = ${result.message}"
                    )
                }
            }
        }
    }
    fun allPermissionsGranted() = MainActivity.REQUIRED_PERMISSIONS.all {
        ContextCompat.checkSelfPermission(baseContext, it) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * This function gets the output directory of the app where the images are stored.
     */
    fun getOutputDirectory(): File {
        val mediaDir = externalMediaDirs.firstOrNull()?.let {
            File(it, resources.getString(R.string.tfe_ocr_app_name)).apply {
                mkdirs()
            }
        }
        return if (mediaDir != null && mediaDir.exists()) {
            mediaDir
        } else filesDir
    }

    override fun onBackPressed() {
        if(isProfileFragmentVisible){
            finish()
        } else {
            super.onBackPressed()
        }
    }

    fun setProfileFragmentVisible(isVisible: Boolean) {
//        isProfileFragmentVisible = isVisible
    }
}
