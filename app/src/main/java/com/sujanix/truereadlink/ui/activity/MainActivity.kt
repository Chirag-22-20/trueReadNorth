/* Copyright 2021 The TensorFlow Authors. All Rights Reserved.

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

    http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.
==============================================================================>>
*/

package com.sujanix.truereadlink.ui.activity

import android.Manifest
import com.sujanix.truereadlink.session.consumerSession
import android.app.Dialog
import android.content.ActivityNotFoundException
import android.content.Context
import androidx.core.location.LocationManagerCompat
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkRequest
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import com.sujanix.truereadlink.utils.AppLog as Log
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.FileOutputStream
import java.io.IOException
import java.util.zip.ZipInputStream
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.*
import androidx.camera.core.ImageCapture.*
import androidx.camera.view.PreviewView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.sujanix.truereadlink.BuildConfig
import com.google.firebase.crashlytics.internal.common.CrashlyticsCore
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.FirebaseRemoteConfigSettings
import com.google.gson.Gson
//import com.sujanix.truereadlink.OCRModelExecutor
import com.sujanix.truereadlink.R
import com.sujanix.truereadlink.data.local.entity.SectionData
import com.sujanix.truereadlink.data.model.MeterData
import com.sujanix.truereadlink.data.model.MrSubDivRequest
import com.sujanix.truereadlink.data.remote.Resource
import com.sujanix.truereadlink.data.remote.UserApi
import com.sujanix.truereadlink.data.remote.request.MrId
import com.sujanix.truereadlink.data.remote.response.AnalogMeterResponse
import com.sujanix.truereadlink.data.repository.MeterRepository
import com.sujanix.truereadlink.data.repository.UserRepository
import com.sujanix.truereadlink.service.ModelVersionStore
import com.sujanix.truereadlink.service.EngineConnectionManager
import com.sujanix.truereadlink.ui.navigations.MainNavigation
import com.sujanix.truereadlink.ui.theme.TrueReadLinkTheme
import com.sujanix.truereadlink.ui.viewmodel.MLExecutionViewModel
import com.sujanix.truereadlink.utils.ChangeLanguageHelper
import com.sujanix.truereadlink.utils.ConnectivityCallback
import com.sujanix.truereadlink.utils.Constants.NEW_APK_URL
import com.sujanix.truereadlink.utils.DownloadHelper
import com.sujanix.truereadlink.utils.UserPreferences
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.Response
import org.json.JSONObject
import retrofit2.Retrofit
import java.io.File
import java.io.InputStream
import java.lang.reflect.Method
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.Executors
import javax.inject.Inject


/**
 * MainActivity serves as the entry point of the application. It sets up the initial configuration,
 * handles navigation, and manages various app components and utilities.
 */


@AndroidEntryPoint
class MainActivity : AppCompatActivity() {



    private var isAppUpdateCheckRunning = false
    private var isForcedUpdateDialogShowing = false
    private var forcedUpdateDialog: AlertDialog? = null
    private var engineBackgroundNoticeShown = false
    private var engineReadyNoticeShown = false
    private var awaitingEngineInstallPermission = false
    private var pendingEngineApk: File? = null

    private var engineDownloadDialog: AlertDialog? = null
    private var engineDownloadProgress: ProgressBar? = null
    private var engineDownloadText: TextView? = null
    private val viewModel: MLExecutionViewModel by viewModels()

    private lateinit var engineConnectionManager: EngineConnectionManager

    @Inject
    lateinit var repository: UserRepository

    @Inject
    lateinit var userPref: UserPreferences
    private lateinit var meterRepository: MeterRepository
    private var subDiv : String = ""

//    private var ocrModel: OCRModelExecutor? = null
    private val inferenceThread = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private val mainScope = MainScope()
    private val mutex = Mutex()
    private lateinit var bitmap: Bitmap
    private var uri: Uri? = null
    private var photoFile: File? = null
    private var reading = ""
    private var pendingData : Int = 0
    var mrId: String? = ""
    private var list: List<MeterData> = mutableListOf()


    private var imageCapture: ImageCapture? = null
    private lateinit var outputDirectory: File

    //    private lateinit var cameraExecutor: ExecutorService
    lateinit var viewPreview: PreviewView
    lateinit var progressBar: ProgressBar
    private var mFirebaseRemoteConfig: FirebaseRemoteConfig? = null
    private lateinit var downloadHelper: DownloadHelper

    private val File.size get() = if (!exists()) 0.0 else length().toDouble()
    private val File.sizeInKb get() = size / 1024
    private val File.sizeInMb get() = sizeInKb / 1024

    private lateinit var connectivityManager: ConnectivityManager

    private var engineInstallInProgress = false

    @Inject
    lateinit var connectivityCallback: ConnectivityCallback

    var isServerActive: Boolean? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setTheme(R.style.AppTheme_OCR)
        // Per-consumer choices (KVA/PF/kVAh available, meter type) must not carry over.
        consumerSession().begin(intent?.extras?.getString("CONSUMER_NO").orEmpty())
        engineConnectionManager = EngineConnectionManager(applicationContext) { state ->
            if (isFinishing || isDestroyed) return@EngineConnectionManager
            when (state) {
                EngineConnectionManager.State.CONNECTING,
                EngineConnectionManager.State.CONNECTED -> {
                    if (!engineBackgroundNoticeShown) {
                        engineBackgroundNoticeShown = true
                        Toast.makeText(
                            this@MainActivity,
                            "Local models are preparing in the background. You can continue billing.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                    Log.i("ENGINE", "Engine is connected and preparing; API fallback remains enabled")
                }
                EngineConnectionManager.State.READY -> {
                    Log.i("LOCAL_ENGINE_READY", "ONNX sessions initialized and health check passed")
                    if (!engineReadyNoticeShown) {
                        engineReadyNoticeShown = true
                        Toast.makeText(this@MainActivity, "Local models are ready.", Toast.LENGTH_SHORT).show()
                    }
                }
                EngineConnectionManager.State.DISCONNECTED -> Unit
            }
        }
        setContent {
            TrueReadLinkTheme {
                MainNavigation()
            }
        }


        checkEngine()

//        Log.d("TrueReadEngineClient", "bindService result = $bound")

//        val fileDownloader = FileDownloader(this)
//        fileDownloader.startDownload()

//        // After downloading the models, initialize OCRModelExecutor
//        CoroutineScope(Dispatchers.IO).launch {
//            try {
//                val ocrModelExecutor = OCRModelExecutor(this@MainActivity)
//                Log.d("OCRModel", "Models initialized successfully")
//            } catch (e: Exception) {
//                Log.e("OCRModel", "Error initializing models: ${e.message}")
//            }
//        }



//        executeMethodOnce(this)
        ChangeLanguageHelper(this).also { it.loadLocale() }
        mrId = intent.getStringExtra("METER_READER_ID").orEmpty()
        userPref = UserPreferences(applicationContext)
        checkAppVersion()
        CoroutineScope(Dispatchers.IO).launch {
            repository.getBillingData()
            userPref.accessUserData.collect {

                Log.d("Data", it.toString())
                Log.d("FATAL", "onCreate: triggered0 $isServerActive")
                if (it == null && (isServerActive == true)) {
                    val i = Intent(this@MainActivity, StartActivity::class.java)
                    i.putExtra("METER_READER_ID", mrId)
                    startActivity(i)
                } else {
                    subDiv = it?.subdivision.toString()
                    Log.d(TAG, "onCreate: triggered")
                }
            }
        }

        viewModel.getMeterDataLive.observe(this) { list ->
            CoroutineScope(Dispatchers.Main).launch {
                if (list.isNotEmpty()) {
                    checkPending(list)
                    Log.d("pending112", pendingData.toString())

                }
            }
        }
        viewModel.getSectionData()
        cacheSectionData()

//        viewModel.tempDeleteAll()
//        uninstallApp()

        if (!allPermissionsGranted()) {
            ActivityCompat.requestPermissions(this, REQUIRED_PERMISSIONS, REQUEST_CODE_PERMISSIONS)
        }

        connectivityManager = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
    }

    private fun showEngineDownloadDialog() {

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(50, 30, 50, 10)
        }

        engineDownloadText = TextView(this).apply {
            text = "Downloading Engine... 0%"
            textSize = 16f
        }

        engineDownloadProgress = ProgressBar(
            this,
            null,
            android.R.attr.progressBarStyleHorizontal
        ).apply {
            max = 100
            progress = 0
        }

        layout.addView(
            engineDownloadText,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        layout.addView(
            engineDownloadProgress,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = 20
            }
        )

        engineDownloadDialog = AlertDialog.Builder(this)
            .setTitle("Engine Update")
            .setView(layout)
            .setCancelable(false)
            .create()

        engineDownloadDialog?.show()
    }

    private fun updateEngineDownloadProgress(progress: Int) {

        runOnUiThread {

            engineDownloadProgress?.progress = progress

            engineDownloadText?.text =
                "Downloading Engine... $progress%"
        }
    }

    private fun dismissEngineDownloadDialog() {

        runOnUiThread {
            engineDownloadDialog?.dismiss()
            engineDownloadDialog = null
            engineDownloadProgress = null
            engineDownloadText = null
        }
    }

    override fun onResume() {

        super.onResume()
        val networkRequest = NetworkRequest.Builder().build()
        connectivityManager.registerNetworkCallback(networkRequest, connectivityCallback)

        if (awaitingEngineInstallPermission) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || packageManager.canRequestPackageInstalls()) {
                awaitingEngineInstallPermission = false
                val apkFile = pendingEngineApk
                pendingEngineApk = null
                if (apkFile != null) installEngine(apkFile) else checkEngine()
            } else {
                Log.d("ENGINE", "Waiting for unknown-app install permission")
            }
        } else if (engineInstallInProgress) {

            Log.d(
                "ENGINE",
                "Returned to TrueReadLink after Engine installation"
            )

            if (isEngineInstalled()) {

                val installedVersion = getEngineVersion()

                Log.d(
                    "ENGINE",
                    "Engine installed version = $installedVersion"
                )

                engineInstallInProgress = false
                if (installedVersion >= REQUIRED_ENGINE_VERSION) {
                    Log.d("ENGINE", "Engine installation/update successful")
                    bindToEngine()
                } else {
                    Log.e("ENGINE", "Engine installation cancelled or version is still outdated")
                }
            } else {
                engineInstallInProgress = false
                Log.e("ENGINE", "Engine installation cancelled; package is still absent")
            }
        } else if (engineConnectionManager.state != EngineConnectionManager.State.READY) {
            checkEngine()
        }
    }

    fun checkEngine() {

        if (engineInstallInProgress) {
            Log.d("ENGINE", "Engine installation already in progress")
            return
        }
        if (awaitingEngineInstallPermission) {
            Log.d("ENGINE", "Waiting for Engine install permission")
            return
        }
        if (!isEngineInstalled()) {

            Log.d(
                "ENGINE",
                "Engine is NOT installed"
            )

            downloadEngine()

            return
        }

        val installedVersion = getEngineVersion()

        Log.d(
            "ENGINE",
            "Installed version = $installedVersion"
        )

        Log.d(
            "ENGINE",
            "Required version = $REQUIRED_ENGINE_VERSION"
        )

        if (installedVersion < REQUIRED_ENGINE_VERSION) {

            Log.d(
                "ENGINE",
                "Engine update required"
            )

            downloadEngine()

        } else {

            Log.d(
                "ENGINE",
                "Engine is up to date"
            )

            bindToEngine()
        }
    }

    private fun downloadEngine() {

        if (engineInstallInProgress) {
            return
        }

        val apkFile = File(
            cacheDir,
            ENGINE_APK_NAME
        )

        // APK already downloaded → don't download again, but only if it is a complete,
        // valid Engine build. A partial/corrupt file is discarded instead of being re-offered
        // to the installer on every launch.
        if (apkFile.exists() && !isValidEngineApk(apkFile)) {
            Log.w("ENGINE_FLOW", "Discarding invalid cached Engine APK")
            apkFile.delete()
        }
        if (apkFile.exists() && apkFile.length() > 0) {

            Log.d(
                "ENGINE_FLOW",
                "Engine APK already downloaded: ${apkFile.absolutePath}"
            )



            installEngine(apkFile)

            return
        }



        showEngineDownloadDialog()

        lifecycleScope.launch {

            try {

                Log.e("ENGINE_FLOW", "Starting Engine download")

                val apkFile = downloadEngineApk()

                Log.e(
                    "ENGINE_FLOW",
                    "Engine APK downloaded: ${apkFile.absolutePath}"
                )

                dismissEngineDownloadDialog()

                installEngine(apkFile)

            } catch (e: Exception) {

                Log.e(
                    "ENGINE_FLOW"
                    ,
                    "Engine download failed",
                    e
                )

                dismissEngineDownloadDialog()

                engineInstallInProgress = false

                Toast.makeText(
                    this@MainActivity,
                    "Engine download failed",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun installEngine(apkFile: File) {

        if (!apkFile.exists()) {
            engineInstallInProgress = false
            Log.e(
                "ENGINE",
                "APK file does not exist"
            )

            return
        }

        Log.d(
            "ENGINE",
            "Installing Engine APK"
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {

            if (!packageManager.canRequestPackageInstalls()) {

                Log.d(
                    "ENGINE",
                    "Unknown sources permission required"
                )
                val intent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:$packageName")
                )

                pendingEngineApk = apkFile
                awaitingEngineInstallPermission = true
                startActivity(intent)

                return
            }
        }

        val apkUri = FileProvider.getUriForFile(
            this,
            "$packageName.fileprovider",
            apkFile
        )

        val intent = Intent(
            Intent.ACTION_VIEW
        ).apply {

            setDataAndType(
                apkUri,
                "application/vnd.android.package-archive"
            )

            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )

        }

        engineInstallInProgress = true
        startActivity(intent)
    }

    private suspend fun downloadEngineApk(): File =
        withContext(Dispatchers.IO) {

            val request = Request.Builder()
                .url(ENGINE_APK_URL)
                .build()

            val apkFile = File(
                cacheDir,
                ENGINE_APK_NAME
            )
            // Download into a temp file; only a complete, verified APK is renamed into place.
            val partFile = File(cacheDir, "$ENGINE_APK_NAME.part").also { it.delete() }

            OkHttpClient().newCall(request).execute().use { response ->

            if (!response.isSuccessful) {
                throw IOException("Download failed: ${response.code}")
            }

            val body = response.body
                ?: throw IOException("Empty response")

            val contentLength = body.contentLength()

            var downloadedBytes = 0L

            body.byteStream().use { input ->

                FileOutputStream(partFile).use { output ->

                    val buffer = ByteArray(8 * 1024)

                    var bytesRead: Int

                    while (input.read(buffer).also {
                            bytesRead = it
                        } != -1) {

                        output.write(buffer, 0, bytesRead)

                        downloadedBytes += bytesRead

                        if (contentLength > 0) {

                            val progress =
                                (downloadedBytes * 100 / contentLength)
                                    .toInt()

                            updateEngineDownloadProgress(progress)
                        }
                    }
                }
            }

            if (contentLength > 0 && downloadedBytes != contentLength) {
                partFile.delete()
                throw IOException("Incomplete download: $downloadedBytes of $contentLength bytes")
            }
            }

            if (!isValidEngineApk(partFile)) {
                partFile.delete()
                throw IOException("Downloaded file is not a valid TrueRead Engine APK")
            }
            apkFile.delete()
            if (!partFile.renameTo(apkFile)) throw IOException("Unable to save Engine APK")
            apkFile
        }

    /** True only for a complete APK of the Engine package at the required version or newer. */
    @Suppress("DEPRECATION")
    private fun isValidEngineApk(file: File): Boolean {
        if (!file.isFile || file.length() == 0L) return false
        val info = packageManager.getPackageArchiveInfo(file.absolutePath, 0) ?: return false
        if (info.packageName != ENGINE_PACKAGE) return false
        val version = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else info.versionCode.toLong()
        return version >= REQUIRED_ENGINE_VERSION
    }

    private fun isEngineInstalled(): Boolean {

        return try {

            packageManager.getPackageInfo(
                ENGINE_PACKAGE,
                0
            )

            Log.d(
                "ENGINE",
                "Engine package found"
            )

            true

        } catch (e: PackageManager.NameNotFoundException) {

            Log.d(
                "ENGINE",
                "Engine package NOT found"
            )

            false
        }
    }

    private fun getEngineVersion(): Long {

        return try {

            val packageInfo = packageManager.getPackageInfo(
                ENGINE_PACKAGE,
                0
            )

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {

                packageInfo.longVersionCode

            } else {

                @Suppress("DEPRECATION")
                packageInfo.versionCode.toLong()
            }

        } catch (e: Exception) {

            Log.e(
                "ENGINE",
                "Unable to get Engine version",
                e
            )

            0L
        }
    }

    private fun bindToEngine() {
        if (engineConnectionManager.state == EngineConnectionManager.State.READY) {
            return
        }
        engineConnectionManager.connect()
    }

    fun sendImageToEngine(
        imageUri: String,
        parameter: String = "unknown",
        callback: (String) -> Unit
    ) {
        Log.i(
            "LOCAL_INFERENCE_STARTED",
            "parameter=$parameter capture=${imageUri.substringAfterLast('/')} sending image to Engine"
        )

        engineConnectionManager.processReading(imageUri, callback)
    }

    /**
     * Caches section data by observing the section data response from the ViewModel.
     * The data is then inserted into the local database or read from assets if needed.
     */


    private fun cacheSectionData() {
        viewModel.sectionDataResponse.observe(this) {
            CoroutineScope(Dispatchers.IO).launch {
                when (it) {
                    is Resource.Success -> {
                        try {
                            repository.deleteSectionData()
                            repository.insertSectionList(it.value)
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
                    Resource.Loading -> {
                    }

                    else -> {}
                }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        connectivityManager.unregisterNetworkCallback(connectivityCallback);
    }


    /**
     * Checks if all necessary permissions are granted.
     *
     * @return Boolean indicating whether all required permissions are granted.
     */
    fun allPermissionsGranted() = REQUIRED_PERMISSIONS.all {
        ContextCompat.checkSelfPermission(baseContext, it) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Retrieves the directory for saving output files.
     *
     * @return The output directory as a File object.
     */


    fun getOutputDirectory(): File {
        val dir = File(filesDir, "trueread_images").apply {
            if (!exists()) mkdirs()
        }

        val noMediaFile = File(dir, ".nomedia")
        if (!noMediaFile.exists()) {
            noMediaFile.createNewFile()
        }

        return dir
    }

    /**
     * Provides a list of meter abnormalities.
     *
     * @return List of Pair objects containing abnormality types and descriptions.
     */
    fun getAbnormalitiesList(): List<Pair<String, String>> {
        return listOf(
            Pair("Inside the Premises", "Meter Shifting to Doorbell Loc"),
            Pair("On Height", "Meter On Height "),
            Pair("Dirty", "Dirty Meter"),
            Pair("Broken", "Broken Meter /Seal"),
            Pair("Broken Seal", "Broken Meter /Seal"),
            Pair("No Meter", "No Meter"),
            Pair("Bypass", "Meter Bypass"),
            Pair("Electro-Mechanical", "Electro-Mechanical Meter"),
            Pair("Serial Mismatch", "Meter number Mismatch"),
            Pair("Theft", "Theft"),
            Pair("Faulty", "Suspected Faulty"),
            Pair("Refused Reading", "Reading Refused by Consumer"),
            Pair("Untraceable", "Consumer Not Traceable"),
            Pair("Category Mismatch", "Category Mismatch"),
        )
    }

    /**
     * Checks if automatic date and time setting is enabled.
     * Shows an alert dialog if it is not enabled.
     */
    fun checkDateTimeAutomatic() {
        if (Settings.Global.getInt(contentResolver, Settings.Global.AUTO_TIME, 0) != 1) {
            val alertDialog = AlertDialog.Builder(this)
                .setTitle("Date Error!")
                .setMessage("कृपया दिनांक समय सेटिंग को ऑटोमैटिक करें |")
                .setCancelable(false)
                .setPositiveButton("Ok") { box, id ->
                    box.dismiss()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        startActivity(Intent(Settings.ACTION_DATE_SETTINGS))
                    }
                }
            alertDialog.show()
        }
    }


    //
    /**
     * checkInternetConnectivity() is used to check the internet connectivity.
     * and show dialog if both mobile data and wifi is disabled.
     */
    fun checkInternetConnectivity() {
        var mobileDataEnabled = false // Assume disabled

        val cm: ConnectivityManager =
            this.getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
        val wifiManager = getSystemService(WIFI_SERVICE) as WifiManager
        try {
            val cmClass = Class.forName(cm.javaClass.name)
            val method: Method = cmClass.getDeclaredMethod("getMobileDataEnabled")
            method.isAccessible = true // Make the method callable
            // get the setting for "mobile data"
            mobileDataEnabled = method.invoke(cm) as Boolean
        } catch (e: java.lang.Exception) {
            e.printStackTrace()
        }

        if (!mobileDataEnabled && !(wifiManager.isWifiEnabled)) {
            val alertDialog = AlertDialog.Builder(this)
                .setTitle("Internet Required!")
                .setMessage("Please turn on your mobile data")
                .setCancelable(false)
                .setPositiveButton("Ok") { box, id ->
                    box.dismiss()
//                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
//                        startActivity(Intent(android.provider.Settings.Panel.ACTION_INTERNET_CONNECTIVITY))
//                    }
                }
            alertDialog.show()
        }
    }

    fun getCorrespondingAbnormalities(position: Int): String {
        val abnormalities = getAbnormalitiesList().map {
            it.second
        }
        return abnormalities[position]
    }

    fun isLocationEnabledd(): Boolean {
        val locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        return locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) or locationManager.isProviderEnabled(
            LocationManager.NETWORK_PROVIDER
        )
    }

    fun getExceptionList(): List<String> {
        return listOf(
            "Incorrect",
            "Unclear",
            "Unavailable",
            "Invalid",
            "Spoofed",
            "Stain on Decimal",
            "Mismatched Meter",
            "On Height",
            "Dirty",
            "Display Broken",
            "Daylight Reflection On Meter",
            "Backlight Reflection"
        )
    }

    /**
     * This function is used to check the version of the app.
     */
    // New SubDivision wise update
    private fun handleModelsVersionCheck(rootObject: JSONObject) {
        val remoteModelsVersion = rootObject.optInt("models_version", -1)
        val localModelsVersion = ModelVersionStore.getLocalVersion(this)

        Log.d("UPDATE", "models_version remote=$remoteModelsVersion local=$localModelsVersion")

        if (remoteModelsVersion > localModelsVersion) {
//            showDownloadPopup(remoteModelsVersion)
        }
    }


    private fun appUpdate(subDiv: String) {
        if (isAppUpdateCheckRunning || isFinishing || isDestroyed) return

        if (subDiv.isBlank() || subDiv.equals("null", ignoreCase = true)) {
            Log.e("UPDATE", "Subdivision is missing. Cannot check app version.")
            return
        }

        isAppUpdateCheckRunning = true

        val remoteConfig = FirebaseRemoteConfig.getInstance()
        mFirebaseRemoteConfig = remoteConfig

        val configSettings = FirebaseRemoteConfigSettings.Builder()
            .setMinimumFetchIntervalInSeconds(3600)
            .build()

        remoteConfig.setConfigSettingsAsync(configSettings)

        val defaults = mapOf(
            "new_sb_fg_version" to """{"subdivisions": []}"""
        )

        remoteConfig.setDefaultsAsync(defaults)
            .addOnCompleteListener(this) defaultsListener@{
                remoteConfig.fetchAndActivate()
                    .addOnCompleteListener(this) fetchListener@{ task ->

                        isAppUpdateCheckRunning = false

                        if (isFinishing || isDestroyed) return@fetchListener

                        if (!task.isSuccessful) {
                            Log.e(
                                "UPDATE",
                                "Remote Config fetch failed; checking available cached config",
                                task.exception
                            )
                        }

                        try {
                            val json = remoteConfig.getString("new_sb_fg_version")
                            val root = JSONObject(json)
                            val subdivisions = root.optJSONArray("subdivisions")

                            if (subdivisions == null) {
                                Log.e("UPDATE", "Missing subdivisions in Remote Config")
                                return@fetchListener
                            }

                            val currentVersion = getVersionCode()
                            var subdivisionFound = false

                            for (i in 0 until subdivisions.length()) {
                                val item = subdivisions.optJSONObject(i) ?: continue
                                val name = item.optString("name").trim()

                                if (!name.equals(subDiv.trim(), ignoreCase = true)) {
                                    continue
                                }

                                subdivisionFound = true

                                val latestVersion = item.optInt("version_code", -1)
                                val minimumVersion =
                                    item.optInt("min_supported_version_code", -1)

                                Log.d(
                                    "UPDATE",
                                    "Subdivision=$name, installed=$currentVersion, " +
                                            "minimum=$minimumVersion, latest=$latestVersion"
                                )

                                // Validate the configuration before acting on it.
                                if (
                                    latestVersion <= 0 ||
                                    minimumVersion <= 0 ||
                                    minimumVersion > latestVersion
                                ) {
                                    Log.e(
                                        "UPDATE",
                                        "Invalid version configuration for $name"
                                    )
                                    return@fetchListener
                                }

                                // Every release is mandatory:
                                // any installed version below latest must update.
                                if (currentVersion < latestVersion) {
                                    showForcedUpdateDialog(
                                        currentVersion,
                                        latestVersion
                                    )
                                } else {
                                    Log.d(
                                        "UPDATE",
                                        "App is up to date for $name"
                                    )
                                    forcedUpdateDialog?.dismiss()
                                    forcedUpdateDialog = null
                                    isForcedUpdateDialogShowing = false
                                }

                                // Keep existing model-version handling unchanged.
                                handleModelsVersionCheck(item)
                                break
                            }

                            if (!subdivisionFound) {
                                Log.e(
                                    "UPDATE",
                                    "No version policy found for subdivision=$subDiv"
                                )
                            }

                            // Preserve the existing Remote Config values.
                            val mrIdsJson = remoteConfig.getString("mr_ids")
                            isServerActive = remoteConfig.getBoolean("server_active")

                            val batchSize = remoteConfig.getLong("data_batch_size")
                            if (batchSize > 0) {
                                viewModel.setDataUploadBatchSize(batchSize.toInt())
                            }

                            val mrNeedsUpdate = try {
                                Gson().fromJson(
                                    mrIdsJson,
                                    Array<MrId>::class.java
                                )?.contains(MrId(mrId.orEmpty())) == true
                            } catch (e: Exception) {
                                Log.e("UPDATE", "Could not parse mr_ids", e)
                                false
                            }

                            Log.d("UPDATE", "MR-specific update flag=$mrNeedsUpdate")
                            Log.d("UPDATE", "server_active=$isServerActive")

                        } catch (e: Exception) {
                            Log.e("UPDATE", "App version check failed", e)
                        }
                    }
            }
    }




    private fun showForcedUpdateDialog(
        currentVersion: Int,
        latestVersion: Int
    ) {
        if (isFinishing || isDestroyed) return
        if (forcedUpdateDialog?.isShowing == true) return

        isForcedUpdateDialogShowing = true

        val dialog = AlertDialog.Builder(this)
            .setTitle("Update Required")
            .setMessage(
                "Your installed version is $currentVersion, but version " +
                        "$latestVersion is required for your subdivision.\n\n" +
                        "Please update TrueReadLink to continue."
            )
            .setCancelable(false)
            .setPositiveButton("UPDATE", null)
            .create()

        forcedUpdateDialog = dialog

        dialog.setCanceledOnTouchOutside(false)

        dialog.setOnDismissListener {
            isForcedUpdateDialogShowing = false
            if (forcedUpdateDialog === dialog) {
                forcedUpdateDialog = null
            }
        }

        dialog.show()

        // Do not allow the UPDATE button to dismiss the dialog automatically.
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            if (NEW_APK_URL.isBlank()) {
                Toast.makeText(
                    this,
                    "Update URL is not configured.",
                    Toast.LENGTH_LONG
                ).show()
                return@setOnClickListener
            }

            try {
                downloadHelper = DownloadHelper(this, NEW_APK_URL)
                downloadHelper.enqueueDownload()
            } catch (e: Exception) {
                Log.e("UPDATE", "Unable to start APK download", e)

                Toast.makeText(
                    this,
                    "Unable to start the update. Please try again.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }




    /**
     * This function shows a dialog to update the app.
     */

    private fun showEngineInstallDialog(apkFile: File) {

        AlertDialog.Builder(this)
            .setTitle("Engine Update Required")
            .setMessage(
                "A new Engine is ready to be installed. " +
                        "Please install it to continue."
            )
            .setCancelable(false)
            .setPositiveButton("INSTALL") { _, _ ->

                installEngine(apkFile)
            }
//            .setNegativeButton("CANCEL") { _, _ ->
//
//                // Keep APK so we don't download it again
//                engineInstallInProgress = false
//            }
            .show()
    }
    private fun checkAppVersion() {
        val sharedPreferences = getSharedPreferences("version", MODE_PRIVATE)
        val currVersion =
            sharedPreferences.getString("appVersion", BuildConfig.VERSION_CODE.toString())
                ?.toInt()!!
        val oldAppVersion = currVersion > BuildConfig.VERSION_CODE
        Log.d("FATAL", "checkAppVersion: $currVersion")
//        if(oldAppVersion) showTheDialog()
    }
    /**
     * This function shows a dialog to update the app.
     */
    private fun showTheDialog() {
        downloadHelper = DownloadHelper(this, NEW_APK_URL)
        val dialog = AlertDialog.Builder(this)
            .setTitle("Update")
            .setMessage("New update available. Please update to the latest version.")
            .setPositiveButton("UPDATE", null)
            .show()
        dialog.setCancelable(false)
        dialog.setCanceledOnTouchOutside(false)
        val positiveButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
        positiveButton.setOnClickListener { v: View? ->
            try {
                startActivity(
                    Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse(NEW_APK_URL)
                    )
                )
//                downloadHelper.enqueueDownload()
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
//    fun getVersionCode(): Int {
//        var pInfo: PackageInfo? = null
//        try {
//            pInfo = packageManager.getPackageInfo(packageName, 0)
//        } catch (e: PackageManager.NameNotFoundException) {
//            Log.i("MYLOG", "NameNotFoundException: " + e.message)
//        }
//        assert(pInfo != null)
//        return pInfo!!.versionCode
//    }


    private fun getVersionCode(): Int {
        return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            packageManager.getPackageInfo(packageName, 0).longVersionCode.toInt()
        } else {
            @Suppress("DEPRECATION")
            packageManager.getPackageInfo(packageName, 0).versionCode
        }
    }

    //VersionDialog

    override fun onStart() {
        super.onStart()
        Log.d("MR_SUBDIV", "========== onStart ==========")
        Log.d("MR_SUBDIV", "mrId = [$mrId]")
        getSubdivisionFromRemoteConfig(mrId)
//        appUpdate(subDiv)
    }


    fun getSubdivisionFromRemoteConfig(mrId: String?) {

        val remoteConfig = FirebaseRemoteConfig.getInstance()

        remoteConfig.fetchAndActivate()
            .addOnCompleteListener { task ->

                if (!task.isSuccessful) {
                    Log.e("MR_SUBDIV", "Remote Config fetch failed")
                    return@addOnCompleteListener
                }

                try {
                    val json = remoteConfig.getString("mr_id")

                    Log.d("MR_SUBDIV", "Remote Config JSON fetched")

                    val rootObject = JSONObject(json)

                    val dataArray = rootObject.getJSONArray("data")

                    for (i in 0 until dataArray.length()) {

                        val obj = dataArray.getJSONObject(i)

                        val firebaseMrId = obj.getLong("mr_id").toString()

                        if (firebaseMrId == mrId) {

                            val subDiv = obj.optString("ofc_subdivision")

                            Log.d("MR_SUBDIV", "MR ID = $mrId")
                            Log.d("MR_SUBDIV", "Subdivision = $subDiv")

                            if (subDiv.isNotBlank()) {
                                appUpdate(subDiv)
                            }

                            return@addOnCompleteListener
                        }
                    }

                    Log.e(
                        "MR_SUBDIV",
                        "MR ID not found in Remote Config: $mrId"
                    )

                } catch (e: Exception) {

                    Log.e(
                        "MR_SUBDIV",
                        "JSON parsing error",
                        e
                    )
                }
            }
    }

    companion object {
        private const val ENGINE_PACKAGE =
            "com.sujanix.trueread.engine"

        private const val ENGINE_SERVICE = "com.sujanix.trueread.engine.TrueReadEngineService"

        private const val REQUIRED_ENGINE_VERSION = 2

        private const val ENGINE_APK_URL =
            "https://true-read.com/trueread/engine/download"

        private const val ENGINE_APK_NAME =
            "TrueReadEngine.apk"

        const val TAG = "CameraXBasic"
        const val FILENAME_FORMAT = "yyyy-MM-dd-HH-mm-ss-SSS"
        const val REQUEST_CODE_PERMISSIONS = 10
        /**
         * Runtime permissions for this Android version. Storage permissions can never be granted
         * on Android 13+, which used to make allPermissionsGranted() false forever and re-prompt
         * on every launch.
         */
        val REQUIRED_PERMISSIONS: Array<String> = buildList {
            add(Manifest.permission.CAMERA)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.S_V2) add(Manifest.permission.READ_EXTERNAL_STORAGE)
            if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
        }.toTypedArray()

    }

    /**
     * Checks for pending meter data that has not been pushed to the server.
     *
     * This function examines a list of `MeterData` objects to determine if there
     * are any entries that have not been pushed (`isPushed` is false) and whose
     * `readingDate` is before the current date. If such entries are found, it
     * displays a toast message to inform the user about the pending data.
     *
     * @param meterData A list of `MeterData` objects representing meter readings.
     */
    private fun checkPending(meterData: List<MeterData>) {
        if (meterData.isEmpty()) return

        try {
            pendingData = meterData.count { !it.isPushed }
            val startOfToday = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            if (meterData.any { !it.isPushed && (it.readingDate.toString().toLongOrNull() ?: Long.MAX_VALUE) < startOfToday }) {
                Toast.makeText(
                    this@MainActivity,
                    getString(R.string.pending_data_message),
                    Toast.LENGTH_SHORT
                ).show()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    //    private fun executeMethodOnce(context: Context) {
//        val sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context)
//        val methodExecuted = sharedPreferences.getBoolean("methodExecuted", false)
//
//        if (!methodExecuted) {
//            // Your method logic here
//            CoroutineScope(Dispatchers.IO).launch {
//                repository.pushDataForOnce()
//            }
//            // Save the flag in SharedPreferences
//            val editor = sharedPreferences.edit()
//            editor.putBoolean("methodExecuted", true)
//            editor.apply()
//        }
//    }
    override fun onDestroy() {
        if (::engineConnectionManager.isInitialized) engineConnectionManager.close()
        try {
//            viewModel.tempDeleteAll()
        } catch (e: Exception) {
            e.printStackTrace()
        }

        super.onDestroy()
    }


}
