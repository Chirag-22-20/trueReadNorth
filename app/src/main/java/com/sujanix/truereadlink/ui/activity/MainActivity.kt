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
import android.util.Log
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
import com.google.firebase.abt.BuildConfig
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



    private val requiredModels = listOf(
        "display_detection.tflite",
        "model.tflite",
        "reading_detectionV2.tflite",
        "reading_ocrV3.tflite",
        "meter_dirty_model.tflite",
        "parameter_classification_float32.tflite"
        // add parameter_classification.tflite if that's its real filename
    )

    private var isAppUpdateCheckRunning = false
    private var isForcedUpdateDialogShowing = false
    private var forcedUpdateDialog: AlertDialog? = null
    private val modelsZipUrl = "https://true-read.com/trueread/models/zip/download"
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
        checkForModels()
        dump("android.bld.PrintManager")
        dump("android.bld.print.aidl.IPrinterBinder")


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
        mrId = intent.getStringExtra("METER_READER_ID") ?: "MRCTEST"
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

        // APK already downloaded → don't download again.
        // Just open the Android installer.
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

            val response = OkHttpClient()
                .newCall(request)
                .execute()

            if (!response.isSuccessful) {
                throw IOException("Download failed: ${response.code}")
            }

            val body = response.body
                ?: throw IOException("Empty response")

            val contentLength = body.contentLength()

            val apkFile = File(
                cacheDir,
                ENGINE_APK_NAME
            )

            var downloadedBytes = 0L

            body.byteStream().use { input ->

                FileOutputStream(apkFile).use { output ->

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

            apkFile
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

    private fun showDownloadPopup(remoteModelsVersion: Int?) {
        val progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = false
            max = 100
        }
        val label = TextView(this).apply { text = "Downloading required files…" }
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 32, 48, 32)
            addView(label)
            addView(progressBar)
        }

        val dialog = AlertDialog.Builder(this)
            .setTitle("Setup")
            .setView(layout)
            .setCancelable(false)
            .create()
        dialog.show()

        lifecycleScope.launch {
            try {
                downloadAndExtractModels { percent ->
                    runOnUiThread { progressBar.progress = percent }
                }
                if (remoteModelsVersion != null) {
                    ModelVersionStore.setLocalVersion(this@MainActivity, remoteModelsVersion)
                }
                Log.d("MainActivity", "Files in filesDir: ${filesDir.listFiles()?.map { it.name }}")
                dialog.dismiss()
                Log.d("MainActivity", "Models ready")
                // app continues normally — nothing else to do
            } catch (e: Exception) {
                Log.e("MainActivity", "Model download failed: ${e.message}")
                dialog.dismiss()
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("Download failed")
                    .setMessage("Could not download required files. Check your internet and try again.")
                    .setPositiveButton("Retry") { _, _ -> showDownloadPopup(remoteModelsVersion) }
                    .setCancelable(false)
                    .show()
            }
        }
    }

    private suspend fun downloadAndExtractModels(onProgress: (Int) -> Unit) = withContext(Dispatchers.IO) {
        val client = OkHttpClient()
        val zipFile = File(filesDir, "models.zip")

        // 1. download
        val request = Request.Builder().url(modelsZipUrl).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("Server error: ${response.code}")
            val body = response.body ?: throw IOException("Empty response")
            val total = body.contentLength()
            var downloaded = 0L

            body.byteStream().use { input ->
                FileOutputStream(zipFile).use { output ->
                    val buffer = ByteArray(8192)
                    var read: Int
                    while (input.read(buffer).also { read = it } != -1) {
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (total > 0) onProgress(((downloaded * 100) / total).toInt())
                    }
                }
            }
        }

        // 2. extract into filesDir
        ZipInputStream(zipFile.inputStream()).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val outFile = File(filesDir, entry.name)
                if (!entry.isDirectory) {
                    outFile.parentFile?.mkdirs()
                    FileOutputStream(outFile).use { output -> zis.copyTo(output) }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        zipFile.delete()
    }

    private fun checkForModels() {
        val modelsDir = filesDir
        val modelsPresent = requiredModels.all { modelName ->
            File(modelsDir, modelName).exists()
        }

        if (modelsPresent) {
            Log.d("MainActivity", "All required models present.")
            // proceed to normal app flow
        } else {
//            showDownloadPopup(null)
        }
    }

    private fun dump(className: String) {
        try {
            val clazz = Class.forName(className)

            Log.e("REFLECT", "===================================")
            Log.e("REFLECT", "CLASS : ${clazz.name}")

            Log.e("REFLECT", "------ Constructors ------")
            clazz.declaredConstructors.forEach {
                Log.e("REFLECT", it.toGenericString())
            }

            Log.e("REFLECT", "------ Methods ------")
            clazz.declaredMethods.forEach {
                Log.e("REFLECT", it.toGenericString())
            }

            Log.e("REFLECT", "------ Fields ------")
            clazz.declaredFields.forEach {
                Log.e("REFLECT", "${it.type.simpleName} ${it.name}")
            }

        } catch (e: Exception) {
            Log.e("REFLECT", "FAILED : $className", e)
        }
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
        val REQUIRED_PERMISSIONS = arrayOf(
            Manifest.permission.CAMERA,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.READ_EXTERNAL_STORAGE,
            Manifest.permission.WRITE_EXTERNAL_STORAGE
        )

        val listOfAnalogConsumer = listOf("1100","120100835369","11110008718","10150010870","1201027585","12510058844","12130018009","22610005714","22430022167","22430026868","12520037182","2271021426","2272039209","1201014933","10150010375","22610007470","12150091271","22630005408","12510058800","22630001244","23010018802","12130006355","133308059572","12130007954","10120033932","12520037181","12150008060","24020003908","24020003638","22430024409","1201019928","22430027753","12130026299","12130030494","10130007428","1201014954","22610002594","125203341291","12110007380","22620011575","2271021751","12510058798","12130020026","2271023204","12150052172","10120029773","12510048449","11130085227","1201027343","1201027418","12130026304","12150014647","12150049460","1201027344","24020005994","12130017166","10130000051","12110021388","22610002608","22630007251","12150091304","12110008742","22610007039","22610004245","22620012130","22620001471","131304342361","22630009359","12150067989","2271027832","22620016786","2271023850","22620001685","12150054551","1201050282","22620009311","11130085814","22630009983","24020003766","24020003473","24020005974","12520073267","22620000812","12150057027","24020003873","24020006006","2271021642","22610004251","2272039200","22610005488","22630010394","12150014382","21730001548","12150053087","12150023685","12520044602","10150010880","2271021834","22430024001","22620019094","24020003240","24020003578","10130012969","10120028325","2271029996","22610006872","2271030017","24020003317","22620016054","2272039206","22620012799","1201028290","22630006328","22620018799","22630009247","2271021450","24020005935","22630001289","22610006663","22630005654","22630007338","22620017224","22620014334","1201019939","22610011702","22630008315","22630007238","22610007221","22610006200","101605196762","22630008173","22610005770","22610008246","22610010577","22630007559","22630007675","22610006996","22620014304","22620011338","22630006578","22620016397","22610008355","22630006621","22610008176","1201014660","10150014232","1201014931","22630001638","12130018635","12520028023","22620011784","1201026367","1201019943","22630009105","22620001321","22630016396","22620018747","10150008801","22630007230","11120057629","22610004766","22620009580","22620022731","10150010007","10120029187","22630006570","22610008289","22620001320","12150016621","10120028674","22630007709","22370026754","10150010383","22630008491","10150014226","22620014522","22610006224","22610006109","10150012021","22620014860","12150007245","10150008687","12150007249","12150054527","12150054521","12130017817","22610006229","22610002555","22620020149","22620020713","12520044861","12510056500","22610006670","22610005334","12130022256","22610004806","10120029779","22630006130","11120018771","22610005325","22630010754","10120011124","1201000756","12150054529","10120033854","22610006822","22620015826","22620000926","22610005585","12130030492","12130022713","119301430481","10150010879","22620018162","12110003486","12130029089","12130018803","22610007908","10130016355","12150053084","12130020243","1201014638","1201014667","12130023155","10150009213","12110028876","12520087825","12130093243","22610005330","11130084081","22610005331","12130030495","10130015656","12150053664","12520087773","1121013745","1121013313","22430025526","22610005384","12130030493","133307890488","12520028025","12150056214","12150050157","12110021081","22620015273","21930017663","121703952505","22610009660","22610005332","22610006654","22630006567","12150060991","10130012228","22610007936","22620022662","22610007260","12150023884","12110000980","12150049316","22620020296","22630006720","22610004514","12130018601","22630001047","12130029090","12150021629","12520069390","12150058947","12130015038","12150053665","22430023427","22610006747","22630010323","12130018597","12130026305","13420022397","12150091289","22610005857","11130013259","12510055484","12150021466","12150053144","22610009357","12150067420","12150067419","22610002731","12130014840","12150054526","12150009390","22610005314","22610008526","22620013503","22630002191","22630001101","22610009482","22610005310","22610006491","22610003187","22630011037","22610004545","12130021116","12510059949","12130031798","22610005723","10150010867","22610005716","11120051825","12150067423","12520036979","12150049323","12150067322","22610007921","22610006496","12130017981","12130020021","12150021779","111305697662","12510012601","12510013571","121300066156","12130018321","22430022074","10120031359","11130010306","12150053233","12150042690","12130018638","12150007247","12150046199","12150054520","11120051309","12150054682","11120050932","12150007477","22620013480","12520048330","11130000468","22630001606","12110002045","11120024460","12150018723","11120051519","12510055485","10150018017","10120029229","10150017963","22430023449","125205142139","1121003463","12150053149","12150053590","12150053594","12150046815","12150042694","12150053586","11120060286","12150054525","11130000475","12150053965","12130019597","12150053661","12150033968","12150053591","12150067969","12150056740","12150057585","12150055794","10150018018","1261030249","10120031371","12510055468","1261030269","12130012901","12150042892","12150053668","12520037159","12150056828","11130084910","12130020030","11120060221","12130020029","12520069330","1072006007","1072008770","12130020236","11130004331","12510055426","12130030961","12130020024","1072011015","22370028045","11130010334","12520029747","11120063651","10130013447","12130016058","11120059245","10150009280","11120058920","1072011512","11130083620","12110003859","12130012184","11130083354","12150061017","12130015229","21950004615","133307021009","12150053517","12510058797","1121010676","12150053666","12510058578","12520099088","12510045846","12520080937","126101805456","12520029722","12110021455","12150065665","12150067618","10150008809","12150055739","12510045742","12130015640","12130015391","126101754243","12510066664","22370031354","12510060545","22370023790","136207297508","12150044129","12510055464","12150067620","12150050170","12510045755","12520043521","12130017748","12130030925","133102881400","12520048358","12150044132","12150039841","12150005564","12150023832","12130020201","12150067615","12520043390","12150067536","12520069749","12150044357","12520037206","133308070830","12510047745","12510058573","12150055690","12150056741","125101502501","22370032419","12150067404","12130014508","12130003557","133308070829","12520044832","12150043915","133307793556","12150050304","12150067326","12150056517","12150057031","12510047758","12150056518","1072011511","12150005565","1261030248","1261030252","1072000874","1072006756","12510055495","12130028594","12150056515","1072007534","1261030262","12510045740","12150053049","12150044363","12510058382","10150010008","12150044358","12150042249","12510047722","12150091282","12150007470","12520087867","12510058576","12510047749","12150094507","12150053581","12150005561","1072009174","12150012886","12520048021","12510055462","11930011095","12510045802","10150015857","12150023829","133307793479","1072006747","22370033934","12150067319","12510045832","1121003309","12520037163","12510059925","12130031759","125106276199","10130016341","1072011681","11130013296","10150012060","12130013082","12510058155","12150012996","12130029325","12510047739","12130028297","11120021644","12130026104","12150068366","1071042095","12130008478","12130026113","12130011380","12130031856","11120021663","11120015722","12130022450","12510057582","12210003678","1121013756","11930003222","12520069360","134201384884","1071042086","12110030460","22350042740","12110030421","12150023833","12510057674","12520047663","12150044355","12520047997","12130012929","1072003276","1072010899","12510058383","13420029525","12510019984","12150057862","12510057670","12510057673","11130038421","11130000376","12520047881","13420035793","1071044108","1071042104","12130031819","1071044102","12130030838","12130031848","12130022292","1121021850","12130021091","22430027093","10150011995","11110006967","12150060805","11110031829","11110007426","11110005425","11110008958","11110007474","11110011058","22370026747","11120015741","13420000981","12130031730","12130017651","1121012772","12130014821","22370033372","1121022021","11110007438","12510057587","11110008625","1121014180","1121022011","1121022002","11120015971","133308069605","12150060689","11120019506","10150010131","12150044137","12510057683","11120007931","1071005932","11110003806","13420004685","11110013057","11110007555","11110007564","12510058659","12510058628","12510058679","12510058620","12510058622","12150051088","12130018963","13420014543","1072012444","21950004300","12130003204","11110009075","12150060755","134207828891","12510057685","12210021394","12210008145","1261030567","12150065653","12210003589","10520031959","21950004731","22370033672","22370033650","12520047438","1121003504","12520047433","1121011881","1121003505","12520028551","12520047436","12520046540","11120023040","1121013780","1121003370","1121003369","1121013727","1121003393","12510057581","12510057579","12510057559","12150050169","12520045790","11110013962","12510058259","12510058254","10150015865","12510058238","12510010781","12510055777","21930018335","12150050603","10130001712","10130000026","10150015861","12130031029","11130084266","125201071920","13420038396","13420010377","12150045273","12150032169","12150032170","10130001706","10130000080","10130005424","12130029640","12150062876","12150032167","12130016390","12150055735","10150010251","10150018032","10150018034","10150010260","10150018044","111208273794","12150074600","12150045938","10150010267","10150018054","10150018035","10150018038","10150018045","10150018039","12130070527","12130014589","12150045494","12150043913","1071005304","1071003522","10150014492","10150014512","1071007554","13420013715","12510057691","1071008872","1071003610","1071004006","1071006262","12510044666","10130012224","12110010404","12150067409","10150046487","12110000319","10130012795","12110010403","12110010161","12110010281","11130085363","10130007468","12150056705","12130031960","10130005082","10130007435","10130007464","10130007465","10130007458","12520029686","12520029685","11120007925","12130015373","12130014594","12130013368","12130070521","12130016393","125106276212","12130015556","12130015553","12130015372","12130015371","12130070353","12130015709","12130015183","12510049431","22520018867","12130014591","12130014775","12130015700","12130014774","12150057858","12510057093","12130031395","1072009846","125106276218","125106276221","125106276182","1072010212","10120029251","1072009181","1071044743","1072005634","1072003296","1072011634","107204535724","1072007179","1072007424","1072009306","1072006882","1072004957","1072006855","1072013395","12510058962","12510058692","1072008837","1072008724","1072008941","1072007437","1072004646","1072003194","22430032196","1072014693","12150024664","1231003852","12510064202","1231003788","12150060763","10150014645","12150008655","12150031403","1161026260","134204325407","1161009438","13420035205","1161016667","10150014655","12520035041","10130012789","12130021552","12510057084","12150043087","10620005178","12510007718","134201384749","12150043907","12130031452","12150044362","131304174047","12510060207","12510060220","12510060229","12510060218","131304174196","131304161283","12510063992","10130004500","12510060233","12510048674","12510048677","12510060195","12510060194","12510060192","12510060216","12510060217","11130083648","11130085376","11130084286","11130083723","11130083147","11130083130","11130083209","11130084071","11130083437","12510060189","12510060225","12510060185","12510048678","12510063991","12510063990","12510063993","12510063988","12510048686","12510063989","12150055541","12150013166","12150013002","12150059025","12150012990","12150013163","12150055540","10150013527","12150013350","12150059024","12150013153","12150012823","12150012999","12150012987","12150012814","12150012816","12150053766","133307827674","10130006931","10130006928","10130007002","12150013154","11130083570","11130085547","11130083519","11130085424","11130086603","22620016621","12150044365","12520081905","12520081903","12150044367","12520081927","12150067787","11130084812","11130082781","11130085560","11130083182","11130085061","11130082095","11130085212","11130083037","11130084554","11130083436","11130083497","134201390715","12150042473","12510058112","12510058113","10720092544","10150010290","10150010291","11130013334","11130013309","12150043694","12150056699","12130031763","12150008400","12150040031","12150056698","11110028922","12150021781","12520021442","12150057953","12520042870","12150060821","12150061020","12130019819","1121007251","1121010697","12150024662","1072003261","12130019817","1072003349","1072009841","12130017751","12130017741","12520043755","1072010844","1072010108","1072066283","1072003283","12150056516","12130019820","1072009015","1072006126","12150042475","1072010112","1262031235","1072003311","1072006876","12510060951","134207805618","12150049785","12150046409","12150051082","12150057865","12150067064","12150067157","12150044360","12150049615","134207714131","12510055472","12510061016","12510045763","12150031338","12510047752","12150028456","12150028452","12510045798","12510057689","1071044478","1071042088","10520077541","12510055448","10150012075","10150011950","10150011945","10150012066","10150012033","10150012064","12130022448","10150017811","10150011996","10150012037","10150017855","12150024477","12150024474","10150017836","10150008850","12510066075","12510055423","12150007096","23010019101","23010024952","23010024852","23010020048","12150008648","23010024854","12130029324","12520089382","12520089408","23010019742","23010018795","12510055921","12520089398","12520031565","125206494400","12130013674","12130028238","12130028335","10150010294","12510060529","12510060539","12130009019","134207757919","134207829135","12130011842","134207805506","1071003923","12510058127","12510066070","12520038587","1261030566","12130019821","1231052637","11120021381","11120021377","12130008840","12520021232","12520021249","12520095801","12520031724","12210130307","125307816405","12150068463","12310072702","1231052659","10610010008","1231052647","1231052661","12150045724","12150008522","1071005350","1071003935","1071006859","1071003566","1071003918","1071003815","12150045509","1071007546","1071003475","1071003547","1071006742","1071007550","1261030522","1071003811","1071003446","12510045772","12520087761","12150091224","12150057588","12150008658","12130012953","12130012783","12130008684","12130011982","12130011984","21750032993","12130008689","12130015954","11120024411","11120024426","11120024444","11120021631","11120021562","11120021394","12130029121","12130029125","1072042010","1072007240","12130013123","1072071345","1072010878","107204601957","1072009911","1072012104","1072014011","12510058387","1072007428","1072001413","12150091307","12520047178","12150025130","12510045748","12520021402","12520047388","12520047377","12150006518","12130029122","10150008820","12510060870","10150010301","12510045809","12520087870","1261030570","12150057956","12510045810","12150025340","1261030546","12150013162","12110002613","12150037844","12130031017","12130020025","12130021054","12130019598","21930012322","11130084971","12510057672","12130008518","22620009102","12110002609","12110018366","12130020222","12130012514","1071045022","12150045721","12150045719","12150057768","12130014319","12130022114","12150008650","12150023736","12130021405","12150050602","12150007528","12130031773","12150056155","12150012620","12130031446","12151015069","12150025129","12150012624","11130083005","12150024865","12150036710","12130021093","12150013159","12150025125","12150045508","12150060685","12110002694","12150062885","12150045728","12150061046","12150014982","12150025297","12150111126","12150060834","12150007095","12150024666","12150046414","12150056979","12150091207","12150025345","12150053721","22370033896","12150091300","12150025124","12150057954","12150061047","10150010300","12510055424","12150060690","12150008521","12510045789","12510060548","10150010298","12510057678","12510052461","12510045758","12520029740","12150045723","12150056641","10150017802","22370033776","21930009455","12150012626","10150012078","12150026885","12150056569","10150012073","22370032416","12150032234","12150091278","12150005347","12150012439","22350042745","22370029859","12150053282","12150030490","10150011186","12150056614","133304372561","12150053376","133308858826","12150077965","22370032417","12150009234","12150057855","1072068646","12150024281","12130017644","12520026831","133102386542","11110012527","11110015928","22410000725","1201027345","22410000642","22520015815","22430025522","22430032193","22430032345","22430023417","22430027106","22410001673","22410023671","22520018526","1121010521","22430032670","22430026000","21740001874","22430023981","119301430893","21750037807","22430032517","21750036753","22430027092","22430021983","21750036838","22430024403","10120029328","10120029339","1121007252","1121015687","10120030414","10130011607","10120030155","1121011912","10120028315","10120028318","12520046152","10120031645","136206997797","12520081847","12110005157","12150029038","11130083616","1072010256","12110010084","12130016797","12150051182","11130085386","11130085171","11130083712","1261030255","1072013734","22610007170","22610005733","22610006806","22610007167","23010027077","12130029659","12150060049","22610003097","22610002770","2272040189","1261012687","12150008523","22630024707","12510058444","12130015389","12510058434","11110003624","22620032068","10130032190","10120030094","10130012948","12150053934","12150064127","12213979894","12510048951","12510058425","12130025224","22610016508","22620019158","12150032373","12110008092","21730003997","22610018837","12150053937","12130031898","1121023873","12130014542","22620031174","11130082440","12150064037","122107899033","21730014650","21730001279","21730016715","21730001292","22620013051","1072002510","1072005888","1072068223","11130085799","12150064101","1072067330","1072067318","12210006681","12210006660","12210006657","22620019472","11130082423","12130015393","12150053631","12110000134","12520081950","12510057091","12130020952","12130020946","12130017822","12210054817","12510047798","12130015041","12150032542","12130011754","12130011759","10150011941","1231054763","12510059498","12510057573","12130015190","22620022509","1072011927","12130070761","12130011769","12130029126","11130082779","134204299054","12520046582","12130015443","12150017832","12150055430","11340000569","12110017051","11130085423","12130031850","11120066423","12510058456","12150060197","11120034468","11130084106","12130029166","10120028313","12520029959","12130018270","22610018008","1262011534","10130015748","10130015718","12510058414","10120031657","12130026918","11130083979","12130014922","12510057835","12130021238","12130009856","11710018023","12150065044","11130084822","10620000939","1071002010","10130013483","12150054046","22620020223","12130023587","12130023156","12130070672","10120117687","10120117705","21730003976","1201062640","10120117703","11110025702","10150011675","12510049057","1121016663","22610016555","22620020677","12130029674","11120023037","1072000562","22620012198","1072001187","10120027911","22610018159","10120027898","12150094582","12510059489","22610018613","22610018148","22610017609","10130008556","10130008561","10130008564","12130022204","22620020313","12130021409","11130082304","12130022208","1072004966","1072006861","12110004982","12110000076","10620005699","12130011540","10620007426","12510001544","12130031721","12510058380","12130021430","12150060955","12130029751","12130022040","12510047110","12130031989","12130023370","12130070676","10610010002","12150012957","12510060994","10620000934","12130022092","131304181848","12130022277","12130017509","12510057596","12150012956","12150013115","12130031441","1231050514","12130010632","12510059204","22630001132","10150013865","12130016392","22630001503","12510049118","10630012975","12110019211","12150060683","12150060621","12110003229","11130083914","12510059473","11130084202","10620005443","11130084806","12150024828","10150013866","1071006754","12150057171","10150010072","11120021579","12510066458","1071044725","10620001020","12130026436","12510048939","1071003549","1072067301","12150024820","12150024632","12520081509","12130028780","12510048917","12150033171","22620019691","12510050413","10130016466","10130016465","12130008789","11120032767","10140008614","12520029794","1121012543","12510014358","12130030157","12510050383","12150008492","12130030163","12150067115","12130031653","12510001427","12520021441","12130029335","12150042691","12150028673","12150031159","12150031162","12150031356","1071007548","12150068549","12150065152","10620006123","12150031168","12150031167","12150089666","12150065063","11110003720","11110011180","11110013067","11110007752","12130018763","11110007294","11110007018","11110012810","12130031151","12130031119","11110007469","11110007423","12110002052","12130014254","12130017988","1072011796","13420009916","21950002347","1072009612","11120028019","12130013490","12110029589","12150067300","11130085604","12510058086","12150067238","12510057561","10130007887","10620001181","12130017507","12130015889","12520036010","10620001059","12510059003","1261042568","12130030703","10630009546","10140008607","10620026073","12150065003","12150056915","12130030369","12130016796","12130031184","12520062969","12520036020","12130010437","12210054763","12210054666","12210054741","12210054671","121301740577","12150057289","1072006888","1072010772","1072012018","1072005584","12130009874","13420043054","13420041805","13420039903","13420031428","134201388752","134201387538","22620015131","12520080156","12520080155","12520080153","12150062624","22620001401","12150062620","12130018824","1072009610","1072006779","1072006900","1072009693","1072007542","1072009416","1072005690","1072005681","1072007331","1072006357","1072006531","1072006780","1072006849","1072007543","1072004620","1072014026","1072004932","1072009249","1072006269","1072009262","1072004974","1072010303","1072007625","1072003411","1072010097","10150017958","1072006200","1072008675","1072006011","1072003455","1072008677","1072012619","1072003778","1072008674","1072009263","1072009094","1072006815","1072007427","11110012688","12510002287","11110012656","12130019221","11110008591","11110012478","11110009172","133108383665","12510002271","11110007233","11110012426","11110012373","12130010482","12150053715","12150007533","1121007351","12150053476","12150053626","12150002774","12150031344","12510001524","1071046011","12150028862","12150028858","12150028857","12150007206","12150007207","12150007346","133102478820","12520047569","12150071204","12150007532","1121010544","12150000675","12150003117","12130029397","1071001595","1071000714","12510002280","12510002267","12510002268","12520046111","12520043273","12510059477","12510059481","12510059483","12510059492","12510059490","12510059494","12510059216","1071009685","1072000730","12510059202","12510059206","12510059203","12510059464","12510059469","12510059496","1072006124","12510055503","21930020250","12520046156","12210054676","10130011510","10130012768","11120015401","12130008507","1121003438","11120010917","11130083454","11130085727","11130084656","11130086212","11130085578","11120010001","11130084046","12520083663","11130082595","11130085406","11130082744","22620017876","11130083516","11130083115","11130082231","11130083721","11130085130","11130083163","11130084147","11130084210","11130083253","11130082289","11130084085","11130084097","11130084014","11130085632","11130083145","11130082459","11130085269","11130084121","11130083867","10130011512","11130083204","11130084245","11130083858","11130082163","11130085514","11130085420","11130084561","11130083227","12510049070","11130082552","10130015852","11130085525","11130084933","11130083700","11130082122","11130085572","11130085323","11130083278","11130085591","11130082156","11130084166","11130084587","11130086937","22620013740","11130083041","22620009194","22620000571","22620001355","22620023399","22620001316","22620001317","22620013768","22620009116","22620001563","12150056808","22620014005","22620009746","10130016377","12620064876","125201071927","1121016897","22620014228","11130082985","11130083877","11130085057","1121007285","11130085806","12130030990","10130013204","10130009871","1071009034","12130022529","12130030981","12130030982","12130015100","10130012107","10130016396","10130013193","12510055511","11130084919","10130016373","12130019793","12130000747","1071044456","21930011530","11130000365","13420043185","11130043417","134201389302","13420030516","11130010279","12520047868","12520047870","1071042107","11110007160","11110007335","12510060313","12510060317","12510060291","12510060279","12150068134","10150017817","1072066181","12510049067","12150067139","12150062932","1071003458","12510060298","1121022040","12150062675","1121022030","12510059260","11120015700","1121014198","22370033353","22370026759","12520036579","12130008660","1121021997","1121022012","12130010468","12130020386","1121022008","12130017824","1121022044","1121022003","12130008686","11120016301","12130020394","11120015485","11130084984","12150053606","12150053435","12130006621","11110013479","12150053840","11120009379","11120009407","11120008009","13420041576","11120007910","12150056399","12520062838","12520064285","1072006909","12130019584","1071003600","11120008011","11120008041","12130030702","12150014482","12130020202","12130030837","12130018412","12130018616","12150014785","12150014485","12150062189","12210019766","12150057782","12210019601","1071006200","12150014477","1262000168","12510058592","133306634544","2271036655","12510058618","10520031954","12210003568","1071080809","22370033655","22370033681","22370033687","11120023065","22370033659","22370033678","1121015973","11120023342","12130019582","1121009581","11130082675","1121015972","11120023049","1121012777","1121013737","1121022768","11120031653","12520044111","22370033656","1121013197","11120023068","1121011951","1121011219","1121003285","1121003399","12520046524","1121012104","12520044434","1121003432","12520044122","1071003034","1121003354","1121003498","12150053429","12110026022","10130009983","12510057569","10130009814","12510057591","12510057590","10130009604","12510057593","12520044013","12510057597","1121003230","12510057583","12510057585","12510057584","12510057554","11120073030","12520043898","111208571502","12520043899","12510010730","12130019171","1121003131","12510058236","1121012775","1121003132","12510010029","12510008746","12150010405","1121003203","12510054854","12520036001","12520045803","12510016709","12150057526","12150045265","12150045271","12510057592","12150045717","12510057607","12510057603","10130002003","12150045710","12150045046","10150014624","10150010205","10150018053","10130007421","12510057558","12150055628","12150055531","12510049458","125105080117","12150063000","12520069715","12150068520","12150022513","12130019791","12150036883","12150068525","10130012020","1072009188","1072066249","107204767611","1072066250","1072066241","1072006110","1072066244","1072000613","1072000619","1121003675","12510044592","1072014088","1072009224","12150009003","12150045736","11110027982","12150008816","10130016351","10130016348","11110015832","12150057771","10130012796","10130012791","10130012757","12150062683","12150057396","10130012730","10130012767","12510059008","101402654759","12150089636","12150036882","12130021638","12520089401","12150060958","12150056713","12150036708","12130017646","12510048991","1072001348","12130031023","12510058697","12510058727","12510059032","12510058710","12510048998","1072010331","12510058993","1072008640","1072008644","1072006198","1072003190","22620011462","12510058732","12510058994","1072003205","22620012016","1072007439","1072007190","10150010104","1072067174","1072066274","1072022437","1072003199","1072010049","1072003218","10630001302","1072006769","1072003183","22620015859","1072005597","12510058389","12510058385","1072013381","1072066272","1072066277","1072003177","1072003241","22620015152","22620014560","107204555249","1231054278","1072008892","1072037979","1072006768","1072003236","1072010330","10150008981","12510064235","12130074692","126101786600","12510064209","12510064205","12510064194","12150066578","13420015014","12510064218","10150010109","1161011402","1161017872","12130020623","1161022363","1161024778","1161009717","12520029085","12510057079","12510057092","12510057096","1231003803","1231003826","1231003809","21950007672","12150020347","12150056563","131304174124","12510060201","12510060197","11130085045","12150012812","12150013157","11130083524","11130085277","22620017098","22620015491","22620019126","22620020010","22620012305","12150060481","22620016709","22620031873","22620012462","22620014579","22620016607","22620031987","12150062684","10120031533","10120031537","12150053770","12150036715","10130006992","10130006999","10130006966","12150036709","10130006993","10130006991","10130006976","10130006936","10130006934","10130006953","12130028849","12150053256","12150036879","12520081940","12520069353","12520069327","131304369590","10130016242","12130028839","10130011516","10130011519","10130015878","12150057769","12150061573","12150005903","12150016256","12150057647","12150016400","12150057522","12150016108","12150016250","12130008839","10620002135","12510058246","12510058227","12510057857","12130016564","10130016251","10130015870","12130016568","10130011498","12510049093","12510064005","12150053458","12150053638","12150053844","12130028922","13420038262","13420039981","12150057296","134201381157","133102386418","12150036877","12510060535","10620004648","11130013330","12150053220","11130013302","12150022514","11130085159","12510058353","12130012340","23010019093","23010018714","23010020003","23010019085","12130019818","1121015036","12510010209","12510001475","12510003645","12150068405","133306968355","12150059045","12130030817","12510058077","12130019596","12150049599","12510058108","1263069688","1072003257","11120006399","11120006365","10150008806","10150008802","10150011998","10150017978","10150017980","10150017981","10150011940","10150011938","10150012070","10150012046","10150012057","10150012063","10150011909","10150011959","10150011911","10150017848","10150017850","10150011963","10150019201","10150017954","10150017837","10150012055","10150012029","10150017982","10150019210","11120006361","10150011993","10150012000","10150011966","10150012052","10150012036","10150012035","10150012042","12130015749","12130015742","12130029267","10150017831","10150017829","12130013311","12510058137","1262037914","11120006099","1071082268","12130027758","12130006490","1262041048","10520031939","1071044415","12130027670","12510051191","12150093266","12150037066","10120029939","12150036713","10120031550","23010020042","23010018723","23010020047","23010020007","23010020004","23010019744","12150026348","12150026345","12130027705","1262037732","11130083226","23010020038","23010019113","23010020368","23010020044","12130028341","12130028437","12130029258","12510060647","12130029254","12510060531","12130028239","12520089385","12510060868","12510055927","12510055930","12130028298","12520089400","12520081610","12520081616","12130012956","12510060858","12130013279","12150050437","12130013280","134207795720","133303936699","12130029340","1071045004","12130013113","12130013112","12130013122","12130010638","134207733164","12150040537","12130013317","12130008665","12130013285","134207794942","12130008483","12130008481","12130008487","21930018175","12520081622","134207706178","12510055524","134207725490","12130011848","12150068464","12150041594","12130011637","12130008846","12130008654","12130008849","12510066086","12130012949","12510058123","10150014126","10150014459","12150049601","125307816318","12520038579","12210130345","125307816402","12510047115","10150014142","12520099263","10150014519","1231052632","10150014156","12130012780","12130013118","12130013115","12520031720","12130013117","12520036244","12520028250","1231052684","1231052704","11120028011","11120021621","111204898042","11120024762","11120024697","11120021365","11120021389","11120021366","12510045771","12520021250","12520021236","1071005330","1071005421","1071003526","1071008783","1071006701","1071008398","1071005333","12510045784","12510045774","12510045791","1071003951","1071004879","1071003410","1071006752","12520047371","12150068470","134201388557","11130086298","11130084633","11130082428","10130012886","10130012897","12150057263","12150057158","12150057161","12150057370","12150071421","11120081668","12150040963","12520088126","11120061377","12510049161","12150050227","12150050083","12150049809","12150050222","11130083824","11130084908","11130085435","11130083015","11130082083","11130083009","11130082379","11130083101","11130083373","11130084136","11130083379","11130084661","11130082632","11130082907","11130084143","11130085156","12130008555","12130019006","12130018219","12130018434","12130008554","12130112422","12130018212","12130017677","12110028902","12130008564","12110006414","12510049109","12130019188","12130007818","12130020231","1161010161","12150065242","12150065185","12150065245","12130017671","12150053184","12150053936","12510064004","12510063996","12510060153","12510060166","12510063973","12510060169","12510060164","12510060161","1162021817","10620005468","10620006366","10620001912","11120020949","11120020944","12520077796","12520077781","12110028743","10130005593","1261042584","12150030309","10630001549","13420030422","134201383908","134201389350","12130030297","12130030225","12130030160","12130014957","10130013117","12130022870","10620007959","12150068266","12150056404","12150068031","11120060291","10150013712","12150005741","12150006067","12150005735","12150005911","12150005554","12110002562","10150011213","12130023366","12130023586","12130026362","10130016460","10130016451","10130012231","10130012262","10130012256","12150057676","12130030857","12150008394","12150054094","12130020405","12130019966","12130031114","12130020397","12130020194","125109076412","12520045246","12150049326","12150067433","12150066090","12150041591","12150040533","12150053964","12510044041","12110007262","12110017355","12510044035","12510044020","12510044027","12510044038","12151007750","12150051261","12110004534","12150051260","12150054347","12150054344","12510044060","12130029378","12510003596","11130085029","11130083701","11130083124","11130085367","11110004457","11110004395","11110015820","11130085332","11130085001","11130086518","12510044034","12110011499","12150054338","12150050615","10130015654","10120029036","10120029027","12150054460","10130011533","10130011523","10130011549","12150054343","12130020433","12130020431","12130020442","12150054337","12150008493","12150054244","12150054245","12150054171","12150054449","12150054457","12150008498","12150008502","12150008371","12150008496","1121019534","131307198507","10130011743","1262023971","1262010085","12130018483","12130000243","11110014814","10130011747","10130012954","1072001404","1072014013","11130083335","11130085472","11130082981","11130084864","11130083305","11130085638","1072009890","11110011692","1072001459","1072013611","11130086308","11130084999","11130084215","11110003597","131307381279","10130011750","10130011733","12110003018","11130082113","11130083236","11130082965","11930006269","1072013599","12130017672","10120025281","12510058422","12150057402","12150057172","12150057173","12150050221","12130028952","12510066651","11130082652","12510058457","12510058460","12510058439","12510058442","12510058420","12510058417","12510058450","11130085265","11130084051","12130025858","12510058407","125104168354","12510058443","12510058445","12510058446","12510058431","12510058426","12510058410","12510058408","12510058433","119301430007","12150065251","11930011217","12150050606","12150050094","11130083398","11130084073","12510010184","12150050460","12130018284","12510048163","1072005313","11110069159","11110070330","11110070088","12150065149","12150017241","10630001461","10630008780","12130021637","12150050596","10630000755","12510050801","12150007242","10630015694","12130070247","12150050612","12110008917","12510050813","12510055502","12130017668","12150053062","12130070331","12130070338","12130070368","12130070371","12130029601","12130029606","12130031973","10130013492","12130019194","12130022546","12520036537","12130022251","1072007533","12510055527","12510055525","12110008915","12510058615","12510047780","1072006748","12150054546","12110007153","12150017435","12110005286","133108910594","12151006594","10630000776","10630010157","12150057981","12110003740","12130029620","12130029624","12130029598","12150017433","12150017640","12110007055","12150017831","12130070306","12130070239","12110007100","12130031450","12130031355","11130085661","12130031275","12130029617","12130028957","12110001324","12130014619","12130014810","12110004837","12130017346","12130013948","125108074963","12630108151","1072010965","11130086061","12510030500","10130012967","10130012949","1262011531","10130013453","10130015708","13420040475","10130012074","12510046214","12130070491","12510051988","1072013547","12520042941","10130012887","10130015744","1263013438","10130013471","11130084096","10130015749","10130015722","12510058413","12510058412","12130021235","12510048175","12130010507","12150055799","12510049065","12510049098","131308870226","12510044638","1072001082","12510048176","12130025431","12150058997","12150005906","1072071259","1072001178","10130015739","1072000592","1072006251","12130010272","12130020438","12150057283","12510052001","12510049063","12130026066","1072000533","12510050588","1072000479","12130026261","12130025857","12130025861","12130026061","12130022201","12130032052","10150013826","12110011487","1072000858","12110017903","1121001753","1261042642","11110026495","1072066168","131303814354","10130008562","12130095088","12130021406","12130022964","12130020888","12150040534","12130022205","12130032446","12130024095","1072001180","10150013829","10620001041","12130029848","12130021564","12510050590","12510002133","12130025633","12110026067","12110025842","11130083282","12130021264","11110036007","12130020897","12130015377","12510060995","12130022042","12110004838","12130029792","12130001000","12130022200","12130031722","12130031717","12130032059","12130021236","12130015374","12130023367","12130031409","12130031980","12130021927","12130022094","12510047125","12130021916","12130015437","12130015442","12130015611","12130012711","12110018913","12510047071","10620007910","12130015444","12130015448","121300046114","12130020630","10610009508","12130021924","10610009445","12510050940","12510050966","12510060973","10130008511","12110003429","12110025843","12110015582","12110003857","12110002790","12110003485","12110010532","134201380991","12130022534","12110012482","12110011921","12150005740","13420028302","12110003425","12130070223","13420037926","10620005654","10620005914","10620002775","10620002140","11730008038","10620001403","10620001099","10620005689","12510049338","10620005264","12510060980","12520081497","12130016095","13420040636","12130021592","12510060967","12130022403","12130021777","12110002778","12130012169","12510060981","10120030518","10120030122","12130021599","12130021918","12130012170","12110005101","12130012361","12130012362","12130031972","12130031979","12130031407","12130021783","12130021781","12130022396","12130070227","12130022087","12510049244","12510058342","12130020624","12130031476","12130031525","12130023027","12130031396","12130022543","12130022398","12130022537","12130020778","11110017744","11110023032","12150012773","12150012777","12150012955","12150012946","12150012958","12150013117","12150085354","12130022432","12130021437","10120032571","10150010108","12130013619","12130028687","12510066461","12130028688","12130021428","12130020941","11120048882","10130012652","1162020655","120101016161","12130070782","12150053544","12510066448","12150057169","12150057399","12110021793","12150008499","10620005467","12150008632","12130032128","12150008370","101606986076","11130010301","11130000415","11130010272","12150008491","12520081542","10150010200","12150055222","133308467894","12150068543","12150068550","12150067117","12150042895","11130037575","12150068554","11130009540","12150067116","12150067114","12150065065","12150067120","1201094235","12150089517","12520081899","10130015705","12150062994","12150068555","12150062926","12150056799","12130021276","12130031483","12150067346","10130032308","12150066457","10130008486","12130022536","12130023360","10620001415","12520042899","11130083109","12110020555","12150054458","12150054459","12150054451","12130032156","10620003837","12130028926","12130032055","11930003259","11930012696","119301427411","11130083586","101407724721","12130016432","12130070378","23010027764","10130012234","11130086677","12130070375","12130020619","12150062924","134201380514","12150026181","11130083121","12130018998","12110003378","12110016208","12130018994","11130083417","12110002569","12150065840","10630001279","12150068528","12130022527","12520073580","12150062921","12150062993","12130070272","12130021273","12130021274","11130084651","12130016270","12130070265","12130019038","11130085281","11130082110","11130082643","11130084635","12130016690","12151010348","1261007265","12520076728","12150014970","1072000444","12130023784","12130012522","12130026356","1072046101","12130018819","1072009141","12130020646","12130017057","12130016442","12130031116","12510050163","12130023777","1072013814","12150014974","1072006757","11130084212","11110008740","10150009043","10150013730","12130018006","11110007429","11110008466","12130016435","12150093315","12510058076","12520077798","12510058082","10630001323","12150057272","12150065719","12510049340","12130018800","1072013735","101407974698","12130092824","1072066163","12510055499","11130085520","10620003869","10620004580","12510049072","12510049069","12510049081","12510049079","12150056811","12130022080","12110016218","12150056803","12150056805","12150056807","12510055509","12510055508","12130017943","11110007311","12510049064","12520067499","12510055507","12150089663","1072000842","12150062768","12150056710","12150067142","12150067143","12150014977","12150062828","11120034382","1072001096","12150067144","1072001095","12150056319","12150089633","12150089638","12510049086","12150062776","1072012340","12150013779","12520037211","12520037241","12130015930","12520037229","12150089514","10620007909","12130016406","1261030309","11130085616","11130084035","12110004836","1261030311","12510048879","12150089648","11130084302","10150009030","11130084267","11130082182","11130083756","11130084577","11130085626","11130085573","12110012347","1261030337","12510049334","12510049227","1231050461","12510049228","10620001300","12150053831","12150053763","12130031077","12130030915","12130031018","12510046199","12130030918","12150014476","12150053843","12150014475","12150057760","12150057853","12150057854","12150014479","12150014635","12150014484","12150057964","12130019796","12130010071","12130019996","12150068437","12150068441","12150089640","12150089644","12150089649","12520077799","12150058238","12130016402","12150089637","10150013924","12130009851","12130010061","12130010069","12130010064","12130016771","11110012909","1261030324","12150057517","11130083261","11710018024","12150057856","12150014483","12150057963","12150057761","12150017432","11130085649","12150058224","12150056707","12150014638","12150014639","12510039660","133104771409","12150014634","12150014478","12110030278","12150057780","12150057668","10620001165","11110007436","11130085670","11130082618","11130083232","11110012241","12150057378","12150089495","12510058602","12110029511","12520036529","11130084917","12150057712","12150054603","1262039754","12520036516","12110003231","12110003230","12150089654","12150017643","12150017638","12150017633","12150017639","12150062999","11130084644","12150089508","12150026606","12150062943","12130013064","12150089489","11120015754","12150017642","12150043092","11120015742","12150057383","12150043097","12510002155","12520080079","12150089659","10130016393","1072001117","12130019164","12150009056","12150054734","12150054808","12150009233","12150054690","12130017939","12110010516","12150055313","12150055315","12130018970","12150062941","12150057525","12150055312","12150010408","12150057977","12150032793","12130019785","12130019787","12150026604","12510041089","12150033170","12150067104","12150068518","11130085801","10520013747","1261030340","1072001114","12150091281","12130017886","11130084652","12150049905","12130015745","10150010097","10150010099","11130085123","10150010098","1261030273","12150057772","10150008997","11130084783","1231054321","12150008500","10620002278","10630003854","11130085418","12130026332","12150068434","12150068353","12150068352","10150010107","10120005982","134201388527","12520048105","12130017845","12130018216","12520077790","12130019798","12130015194","12130021817","11130082365","10620001477","12130016097","12150067333","10150011281","1072011982","12150056315","1261030498","12150068206","134201381313","12130020776","12150089494","12130070319","12151005959","10130032213","12130010486","12150054954","12150068440","12130016562","12150089645","10630009396","12510056138","12110008921","10120006082","11130083597","10630001609","12510049076","11130083944","12150022523","12150089639","12150068527","12150089491","12130018977","12150062942","10150018075","12130025430","10150010105","11110010021","10120025531","12130025432","11130083909","12130029380","12150053069","12110000312","12150066580","12150066491","11130083367","12110022920","11120015425","12130023021","12110010775","11130084711","12520037165","10150010111","12150054532","10150008971","12520029097","10150008970","12520030040","12510055531","12520029731","12510055528","1072006362","11110004443","11130083725","12150066493","12150068299","12150068019","12130025639","11110006531","12150066613","10150008909","12150062713","12130031010","12130025635","12150062826","1072048113","10150008881","12110030315","11730008036","1072046299","10620002125","1072048110","1072013980","10150008848","12510055526","12510057156","10620004646","10610000543","1201014985","1261042536","12510049091","12130028925","12130028777","12130028920","12130028727","12130028781","12130028788","12130028778","12130029676","11110016239","10150008902","1261042493","12150053758","12130028924","12130028919","12130028240","12130016404","12130016407","12130016563","12130030054","12130016244","12510049095","12510049094","10610009490","12510049088","12150049755","1072000700","12150049767","12510063994","12150049603","12150049602","12150049305","12151008793","12151008792","12150049903","12150049597","12520030047","12510051261","11930002348","12130015286","12130030819","119301433607","11930004771","12130030818","12110023899","11930011109","11130048655","12110014617","12110023780","10120029720","12520043057","12520030058","12520030044","12110017385","12110014623","12110023776","12110014616","12130015288","12130030868","12130021641","12520030032","12510047124","12510049209","11930008774","12150053841","1161023407","12130021878","12130020000","12130019998","12130019999","12510066455","12510066449","12510046462","12510058085","12510058089","12510058087","12510058081","12510058080","12510058093","12510058091","1261008813","12510066462","12510066442","12150053490","12150007244","12150054368","12150008582","12510058106","12150053139","12150053138","12510058098","12510058094","12510058101","12150053489","12510058104","12510058090","12510058078","12150007102","12150007283","12130031003","10630002755","12150053221","12150054447","12130019575","12150049304","12150006739","12110022918","12130022230","12510013593","12130022235","1072000841","12510066444","12510066441","1072006755","12130031006","1072005097","12150024864","12510001832","12130022388","12510007476","12510009068","12510002202","12510005610","12130031057","12130022947","12510000493","12510000447","12510009079","12510001417","12510002184","12130030880","12510002180","12130030902","12510003591","12130030898","12510053821","12130021910","12510001527","12130021909","12130021912","12130022073","12130022078","12130022076","12130030944","12130030938","12130030909","12130030998","12130030999","12150024278","1071045035","12150011748","12150012979","1072000527","12150006741","12150006745","12150006747","1071011513","12150006746","12150053326","10120028046","12510051301","12150050031","1072013911","11130086281","11130083025","12150049900","11110011712","10620007962","12520042847","12150068021","11130086432","12150049446","12130023993","10620005776","11130082373","12130015759","1072001088","1072005345","10630012960","12150067902","12150059002","12130019694","12510063967","12510049218","12510059962","12130025640","12520081621","12510060160","1072001089","12150041399","1071044739","12520063658","1071044742","12130023371","133103457321","12510060171","12150053216","1072006810","12510055800","12510055907","12510060902","12510049159","125107921157","12150068270","13420027374","134201389576","134201381419","13420008898","11130085381","11130085339","12510049126","12510049106","12510048248","12510050655","11130082132","11130085656","11130083338","11130083358","11130082670","11130084295","11130083044","11130084224","11130085598","11130083243","12150050435","12130019812","11130083527","11130082640","11130083829","11130084687","11130084888","11130084161","11130082293","11130082209","12130012674","12130015757","12130012670","10130012896","10130012881","10130012900","10130012678","10130012873","131306913741","12130008888","12130011092","12130031250","12130020215","12130020214","12130008884","12130031296","131304081245","12150057160","12510049411","12510049223","12510049179","10120029935","12130017838","12130018215","121704300110","12130017832","12130019198","12130018435","12130019200","12150100947","133304026253","12150060059","12150060144","1121001839","12150049803","12150049953","12130018439","12130008559","12130018441","12130106521","12130017678","12130008726","12130018213","12130018430","12130018625","12110028908","12150065250","12150065197","12150065196","12150065470","12110000228","12510049177","11120020989","11120020764","11120020755","11120018872","11120020743","11120020744","11120032975","11120020963","11120020968","11120021036","11120018869","11120032982","12520046581","12520077797","10620001234","12130017535","12130017667","12130017675","12130019179","12130007922","12130017528","12130020005","12130020445","12130007585","12130020443","12130008233","12130019184","12520043510","12520044634","12150053189","12150053195","12150053941","11930010925","12130019691","1231052038","12130020213","12150057266","12150056312","12150056403","12150056400","12150056486","12150056401","12150056406","12150006740","11130083679","11130085402","11130083633","12150053071","10630001525","10630012984","10630000940","10630034640","10630002809","10630000870","10630034660","10630002992","10630024691","10630000860","10630010490","10630012970","10630002940","10630000801","10630000934","10630001318","12510055794","12510055598","11120020628","11120020624","11120020464","11120020459","11120018612","11120018605","11120020625","1162020768","12510063965","12510063963","12510063999","12510064007","12510063972","12510060151","12510060158","12510064009","12510063978","12510063961","13420027086","13420020966","134201379871","134201387275","134201389318","13420041604","134201390073","134201385251","134201390890","134201384266","12130030033","12130015151","12130014953","12130030161","12130014755","12130014523","12130015143","10620002302","10620007873","10620001534","10620001325","10620001433","10620007872","10150011137","10130013146","10130013135","10130013138","10130013119","10130013143","12510047835","12510047632","12510050425","12510047850","12510044872","12510047855","12510047657","10630021173","10630009786","12510058205","1231054711","1231054740","1231054732","12510058206","12150067606","12150030311","12150029923","12150067600","12150030108","1072022319","12150030109","12150036876","10530014379","10530014376","10530014378","12130022430","12130022429","12130022433","12130022435","12130022436","12130022567","12130022720","12150025278","12150025478","12150025479","10130008507","12510047344","12510047312","12510047702","12510047352","12130022308","12130022172","12130022270","12130022115","12130018395","12130020271","12130023576","12130023585","12130023994","12130023996","12130023361","12130094648","12130023362","12150059591","12150045414","10150011896","10130012202","10130016455","10130016449","12150056734","1261023748","12130020945","12130020944","12130020949","12130020951","12130021463","12130020786","12130021469","12510048034","12510047823","1072041269","10150008988","13420039448","12150057267","12150056829","125206493904","12150005899","12150061574","12150005742","12150006065","12150005739","12150061576","12150005909","12150055219","10150009290","12130018176","12130020400","12130031157","12130031189","12130031156","12130031159","12130020401","12130031188","10120029690","12510048188","12510050488","12510050527","12510050493","12520044061","12520044032","12150067553","12150067345","12150067436","12150067403","12150008525","12150008531","12150054100","12150054102","12150008524","12150054194","133108681228","1121011973","1121007353","12210028781","12150041597","12150041588","12150040528","12150041401","12150041994","12150041596","12130031720","11130086602","11130086825","12151005452","11120020971","10120030334","12150024468","12150024470","12150057252","12130015989","13420033070","131307198524","12520028968","10120025838","134201385460","13420007102","10150017603","11130082718","1072005096","131306908496","1231052828","10150017611","11130084672","1072066186","10630002371","10630008873","1262039602","12150066132","10130012957","12150068542","1072006274","12150008503","12130018437","13420022134","10150017602","12130015632","12110000309","12510060558","11110069160","11110069151","12130028863","12130014324","12520048075","11120049324","12130021404","1072001070","131306913745","131306914017","10620001430","12110002900","11130083007","10150017615","1072001335","10620007876","12150032968","12110021418","12130031303","10620001173","12520029744","12130028120","12130010703","12510048313","12510048321","12510060915","12130021553","12130012535","10130011740","11130082827","12210006658","13420016590","13420043496","11130086549","11130086217","11130083086","11130082107","11130085364","134201389867","134201381483","11130083334","11130082224","134201384333","11130082951","11130085208","11130085408","11130083040","11130085663","11130083272","12130018000","134201381174","1121001706","12510055829","1072053558","1072073404","1072000811","12130023992","12510050947","1072066167","1072006899","12130025545","10130011544","12130014979","12130009047","12130013575","12130013760","12130013953","1072007839","1072001508","12510050965","12520044537","1072005581","12130020216","10620006499","12130012363","12130023584","12520067751","12510047896","12130012928","11130084867","12130028856","12130012161","12130070498","12130008670","12520046577","12150067112","11120015702","11120015991","12520043511","12130013453","12150057759","10630001551","12520046557","1261030626","12130012925","1261030609","11120020461","12130070410","12130070405","12510058459","12130014976","11120015449","12150007521","12130028932","12130030615","12130012707","12130070440","10620007661","12520048093","12130012898","12130070748","12130012705","12150009583","12510044052","12520081494","12130023577","12130015436","12510055532","12520081573","12520081546","12520081536","12520081564","12210023643","12130020571","11130084694","10620002429","12150059007","10620001221","1072005645","1072010882","1072007489","1072009580","1072000817","12130020218","1072001136","1072001193","1072010928","1072006908","1072006807","1072006109","1072000549","11130082726","1072000893","1072000498","1072000470","1072000761","1072013792","1072004923","1072000540","1072013738","1072000475","1072006154","1072001138","1072000887","11130084874","12110003019","12150038750","12520047809","1072013896","1072004717","1072000649","1072009724","12520092658","12510013287","12150049802","12510044616","1072013533","12510059959","13420035566","1072001155","10630002829","10630000859","10630000723","10630009553","10630000855","10630001471","10630000812","10630016460","10630012207","10630000024","10630018018","10630001498","10630010768","10630000740","10630009842","10630001591","10130004898","12110003968","12110029314","12510051939","12510000053","12520044737","11130082148","11130084563","11130085040","11130086068","11130083443","11710018303","12110002053","1071010303","12110008177","12130028804","10130005633","12510072247","10130005985","10130005997","10130005656","10130005969","1261042572","12520043108","12520043087","1261042555","1261042648","10130011613","10130011606","10130005990","12520087836","12150022342","12520042936","12520048112","12150053838","1072001198","1072000897","1072006129","1072001146","1072005098","1072001129","1072001079","1072006811","1072000857","1072011680","1072008702","1072000532","1072008703","1072000812","1072000837","1072000844","1072001142","1072010807","1072001112","1072001068","1072066129","1072000822","1072010227","1072005577","1072013518","1072008647","1072000907","1072007537","1072000799","1072000898","1072000816","1072007064","1072006365","1072005903","1072005094","1072001104","1072006868","1072001073","1072001184","1072014090","1072007072","10720097759","1072000885","1072000796","1072011215","1072000488","1072006745","1072009161","1072007595","1072001086","1231052839","1262011547","1262011545","12110005283","120101015574","119303288686","120101008958","12150053702","12520081935","12520081937","12520048085","12110015521","12110010907","134201392577","134201386214","134201384124","12130028860","12130028868","10150013870","10150013888","10150011262","10150011268","10150011274","12510057229","12510057227","10130009964","12510072008","1121022942","12510051049","12510051019","12510051015","12510071979","10130009580","10150011279","10150013905","10150011438","12150064973","10120031676","10150011295","10150011284","12130030542","10120031671","10120031721","10120031688","12130019025","12130019222","12150048919","13420029301","13420011801","12510047816","13420011495","12510048152","13420019304","13420023956","13420042647","12510048178","12520043563","10150009039","134201390076","134201382398","134201379790","12510048958","12510050102","12510050101","12110010083","12110010079","12110007316","12110010082","12110017052","12110009780","12150024829","12150024825","12150024819","12150024824","12150024631","12150012994","12150024634","12210006622","1071008827","10150007946","12130017815","12130017980","12130004108","10120117701","10120117691","12150030314","12130020181","12130017821","12130020393","10150008933","12520087914","12520079924","12520091422","12520048106","12520042925","12520042903","12520042896","12520087832","22630008655","22630006846","22630006849","22630007501","22630008180","22630006128","22610018343","22630006124","22630001393","22610017296","22610018285","22630002372")

        /**
         * Checks if the given consumer number corresponds to an analog meter.
         *
         * This function verifies whether the provided consumer number (`consNo`)
         * exists in the list `listOfAnalogConsumer`, which contains consumer numbers
         * associated with analog meters.
         *
         * @param consNo The consumer number to check.
         * @return `true` if the consumer number is found in the list of analog meters,
         *         otherwise `false`.
         */
        fun isAnalogMeter(consNo: String): Boolean{
            return listOfAnalogConsumer.contains(consNo)
        }

        fun getAnalogReading(file: File, connDialog: Dialog, showReading: (reading: String) -> Unit){
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val MEDIA_TYPE_PNG: MediaType? = "multipart/form-data".toMediaTypeOrNull()
//                    val bOut = ByteArrayOutputStream()
//                    bitmap?.compress(Bitmap.CompressFormat.PNG, 100, bOut)
//                    val base64 = Base64.encodeToString(bOut.toByteArray(), Base64.DEFAULT)
//                    val analogObject = JSONObject()
//                    analogObject.put("image", base64)
//                    Log.d("FATAL", "checkSpoof: $analogObject")
//                    val req: RequestBody = RequestBody.create(MEDIA_TYPE_PNG, analogObject.toString())

                    val req: RequestBody = MultipartBody.Builder().setType(MultipartBody.FORM)
                        .addFormDataPart(
                            "file",
                            file.name,
                            RequestBody.create(MEDIA_TYPE_PNG, file)
                        ).build()

                    val request: Request = Request.Builder()
                        .url("http://122.166.123.2:8080/analog_reading/")
                        .post(req)
                        .build()

                    val client = OkHttpClient()
                    val response: Response = client.newCall(request).execute()

                    if (response.isSuccessful) {
                        val result = Gson().fromJson(response.body!!.string(), AnalogMeterResponse::class.java)

                        val reading = if (result.reading != "None") {
                            result.reading
                        } else {
                            "Not Found"
                        }

                        connDialog.dismiss()
                        Handler(Looper.getMainLooper()).post {
                            showReading(reading)
                            Log.d("FATAL", "getAnalogReading: $result")
                        }
                    }
                } catch (e: Exception) {
                    connDialog.dismiss()
                    Handler(Looper.getMainLooper()).post {
                        showReading("Not Found")
                    }
                    Log.d("FATAL", "getAnalogReadingCATCH: $e")
                }
            }
        }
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
            val sdf = SimpleDateFormat("dd MMMM yyyy", Locale.ENGLISH)
            pendingData = meterData.count{!it.isPushed}
            Log.d("pending112", pendingData.toString())
            if (meterData.any { !it.isPushed && sdf.format(it.readingDate.toLong()) < sdf.format(Date()) }) {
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
