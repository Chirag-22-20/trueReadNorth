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

import com.sujanix.truereadlink.ui.i18n.tr

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkRequest
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.google.gson.Gson
import com.sujanix.truereadlink.R
import com.sujanix.truereadlink.data.model.MeterData
import com.sujanix.truereadlink.data.remote.request.MrId
import com.sujanix.truereadlink.data.repository.UserRepository
import com.sujanix.truereadlink.service.EngineConnectionManager
import com.sujanix.truereadlink.session.consumerSession
import com.sujanix.truereadlink.ui.navigations.MainNavigation
import com.sujanix.truereadlink.ui.theme.TrueReadLinkTheme
import com.sujanix.truereadlink.ui.viewmodel.MLExecutionViewModel
import com.sujanix.truereadlink.utils.AppLog as Log
import com.sujanix.truereadlink.utils.ChangeLanguageHelper
import com.sujanix.truereadlink.utils.ConnectivityCallback
import com.sujanix.truereadlink.utils.UserPreferences
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File
import java.util.Calendar
import javax.inject.Inject

/**
 * The billing flow, opened by the billing app for one consumer (Status -> readings -> Summary).
 *
 * The parts that used to live here are in their own classes:
 *  - EngineInstaller: download / install / update of the TrueRead Engine APK
 *  - ForceUpdateChecker: forced app update from Remote Config
 *  - SectionDataSync: section / office list from Remote Config
 */
@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    private val viewModel: MLExecutionViewModel by viewModels()

    @Inject
    lateinit var repository: UserRepository

    @Inject
    lateinit var userPref: UserPreferences

    @Inject
    lateinit var connectivityCallback: ConnectivityCallback

    /** Reader ID sent by the billing app (METER_READER_ID). */
    var mrId: String? = ""

    var isServerActive: Boolean? = null

    private lateinit var connectivityManager: ConnectivityManager
    private lateinit var engineConnectionManager: EngineConnectionManager
    private var engineBackgroundNoticeShown = false
    private var engineReadyNoticeShown = false
    /** Readings waiting to sync when this screen opened; null until counted. */
    private val pendingAtOpen = androidx.compose.runtime.mutableStateOf<Int?>(null)

    private val engineInstaller by lazy {
        EngineInstaller(
            activity = this,
            isEngineReady = { engineConnectionManager.state == EngineConnectionManager.State.READY },
            connectEngine = { engineConnectionManager.connect() },
        )
    }

    /** Forced update from Remote Config; the other values it fetches are handled here as before. */
    private val forceUpdate by lazy {
        ForceUpdateChecker(
            this,
            // new_sb_fg_version -> subdivision -> engine_version_code: forced Engine update.
            onEngineVersion = { required -> engineInstaller.setRequiredVersion(required) },
        ) { remoteConfig ->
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
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setTheme(R.style.AppTheme_OCR)
        keepSplashBehindFirstScreen() // no white screen between the splash and Status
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
                            this@MainActivity.tr("Local models are preparing in the background. You can continue billing."),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                    Log.i("ENGINE", "Engine is connected and preparing; API fallback remains enabled")
                }
                EngineConnectionManager.State.READY -> {
                    Log.i("LOCAL_ENGINE_READY", "ONNX sessions initialized and health check passed")
                    if (!engineReadyNoticeShown) {
                        engineReadyNoticeShown = true
                        Toast.makeText(this@MainActivity, this@MainActivity.tr("Local models are ready."), Toast.LENGTH_SHORT).show()
                    }
                }
                EngineConnectionManager.State.DISCONNECTED -> Unit
            }
        }
        setContent {
            TrueReadLinkTheme {
                MainNavigation()
                // 20 or more readings waiting to sync: no billing; OK closes this screen.
                val pending = pendingAtOpen.value
                if (pending != null && PendingSyncRule.mustSyncFirst(pending)) {
                    PendingSyncDialog(pendingCount = pending, onOk = { finish() })
                }
            }
            ReleaseSplashAfterFirstFrame(this@MainActivity)
        }

        checkEngine()

        ChangeLanguageHelper(this).also { it.loadLocale() }
        mrId = intent.getStringExtra("METER_READER_ID").orEmpty()
        userPref = UserPreferences(applicationContext)

        // The billing merge is data work: it is not cancelled when this screen closes.
        val billingMerge = CoroutineScope(Dispatchers.IO).launch {
            repository.getBillingData()
        }
        // The login check only matters while this screen is open (it used to keep running
        // after the screen closed). Same order as before: after the billing merge.
        lifecycleScope.launch(Dispatchers.IO) {
            billingMerge.join()
            userPref.accessUserData.collect {
                Log.d("Data", it.toString())
                if (it == null && (isServerActive == true)) {
                    val i = Intent(this@MainActivity, StartActivity::class.java)
                    i.putExtra("METER_READER_ID", mrId)
                    startActivity(i)
                }
            }
        }

        viewModel.getMeterDataLive.observe(this) { list ->
            // Counted once, when the billing app opens this screen (the Dashboard's pending count).
            if (pendingAtOpen.value == null) {
                pendingAtOpen.value = list.count { !it.isPushed }
                Log.i("PENDING_SYNC", "pending=${pendingAtOpen.value} limit=${PendingSyncRule.LIMIT}")
            }
            if (list.isNotEmpty()) checkPending(list)
        }
        // Section / office list from Firebase Remote Config (was the getofficedatalist API).
        SectionDataSync.refresh(this, repository)

        if (!allPermissionsGranted()) {
            ActivityCompat.requestPermissions(this, REQUIRED_PERMISSIONS, REQUEST_CODE_PERMISSIONS)
        }

        connectivityManager = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
    }

    override fun onStart() {
        super.onStart()
        Log.d("MR_SUBDIV", "========== onStart ==========")
        Log.d("MR_SUBDIV", "mrId = [$mrId]")
        getSubdivisionFromRemoteConfig(mrId)
    }

    override fun onResume() {
        super.onResume()
        val networkRequest = NetworkRequest.Builder().build()
        connectivityManager.registerNetworkCallback(networkRequest, connectivityCallback)
        engineInstaller.onResume()
    }

    override fun onPause() {
        super.onPause()
        connectivityManager.unregisterNetworkCallback(connectivityCallback)
    }

    override fun onDestroy() {
        if (::engineConnectionManager.isInitialized) engineConnectionManager.close()
        super.onDestroy()
    }

    /** Makes sure the Engine is installed and up to date, then connects to it. */
    fun checkEngine() = engineInstaller.checkEngine()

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

    /** Reader -> subdivision -> forced-update check, all from Remote Config (see ForceUpdateChecker). */
    fun getSubdivisionFromRemoteConfig(mrId: String?) = forceUpdate.checkForReader(mrId)

    /** Checks if all necessary permissions are granted. */
    fun allPermissionsGranted() = REQUIRED_PERMISSIONS.all {
        ContextCompat.checkSelfPermission(baseContext, it) == PackageManager.PERMISSION_GRANTED
    }

    /** Where captured photos are kept (app storage, hidden from the gallery). */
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
     * Shows a reminder when a reading saved before today has still not reached the server.
     */
    private fun checkPending(meterData: List<MeterData>) {
        if (meterData.isEmpty()) return

        try {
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

    companion object {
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
}
