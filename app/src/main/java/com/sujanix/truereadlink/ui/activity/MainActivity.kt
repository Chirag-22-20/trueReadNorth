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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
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
    /** Opened for a North (NBPDCL) consumer: only the wrong-app popup runs (see WrongDiscomGate). */
    private var wrongDiscom = false
    /** No meter reader logged in to TrueRead: only the login popup runs (see LoginGate). */
    private var notLoggedIn = false
    /** One of the blocking popups is all this screen shows; billing never starts. */
    private val popupOnly: Boolean get() = wrongDiscom || notLoggedIn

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
        // Wrong discom for this North app: popup only, nothing else starts; OK closes the app.
        val boardCode = intent?.extras?.getString(WrongDiscomRule.EXTRA)
        wrongDiscom = WrongDiscomRule.isWrongDiscom(boardCode)
        if (wrongDiscom) {
            Log.w("WRONG_DISCOM", "BOARD_CODE='$boardCode' is not NBPDCL; this is the North app -> popup, then close")
            setContent {
                TrueReadLinkTheme { WrongDiscomDialog(onOk = { finishAffinity() }) }
                ReleaseSplashAfterFirstFrame(this@MainActivity)
            }
            return
        }
        // No meter reader logged in to TrueRead: popup only, nothing else starts; OK closes the app.
        notLoggedIn = !isReaderLoggedIn()
        if (notLoggedIn) {
            Log.w("LOGIN_GATE", "No meter reader logged in to TrueRead -> login popup, then close")
            setContent {
                TrueReadLinkTheme { NotLoggedInDialog(onOk = { finishAffinity() }) }
                ReleaseSplashAfterFirstFrame(this@MainActivity)
            }
            return
        }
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
        // (The login check that ran after it is now the login gate at the top of onCreate.)
        CoroutineScope(Dispatchers.IO).launch {
            repository.getBillingData()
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

    /**
     * True when a meter reader is logged in to TrueRead (the saved login in UserPreferences).
     * Read once when the billing app opens this screen, behind the splash: a small local file,
     * so the wait is short; capped at [LOGIN_READ_TIMEOUT_MS]. A read that does not finish in
     * time lets billing go on (a slow phone must not block billing); a saved login that cannot be
     * read counts as logged out (logging in again rewrites it).
     */
    private fun isReaderLoggedIn(): Boolean {
        // true / false = logged in or not; null = not read in time.
        val loggedIn: Boolean? = runCatching {
            runBlocking(Dispatchers.IO) {
                withTimeoutOrNull(LOGIN_READ_TIMEOUT_MS) { userPref.accessUserData.first() != null }
            }
        }.getOrElse { error ->
            Log.e("LOGIN_GATE", "Saved login could not be read; treated as not logged in", error)
            false
        }
        if (loggedIn == null) {
            Log.w("LOGIN_GATE", "Saved login not read within $LOGIN_READ_TIMEOUT_MS ms; billing continues")
            return true
        }
        return loggedIn
    }

    override fun onStart() {
        super.onStart()
        if (popupOnly) return
        Log.d("MR_SUBDIV", "========== onStart ==========")
        Log.d("MR_SUBDIV", "mrId = [$mrId]")
        getSubdivisionFromRemoteConfig(mrId)
        // A change published in Firebase is applied at once while this screen is open.
        forceUpdate.startListening { keys ->
            if (SectionDataSync.KEY in keys) SectionDataSync.applyChanged(this, repository)
        }
    }

    override fun onStop() {
        if (!popupOnly) forceUpdate.stopListening()
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        if (popupOnly) return
        val networkRequest = NetworkRequest.Builder().build()
        connectivityManager.registerNetworkCallback(networkRequest, connectivityCallback)
        engineInstaller.onResume()
    }

    override fun onPause() {
        super.onPause()
        if (popupOnly) return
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
        /** Longest wait for the saved login when the billing app opens this screen. */
        private const val LOGIN_READ_TIMEOUT_MS = 2_000L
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
