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
import androidx.lifecycle.lifecycleScope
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

    /** Forced update from Remote Config, the same check MainActivity runs (see ForceUpdateChecker). */
    private val forceUpdate by lazy {
        ForceUpdateChecker(this) { remoteConfig ->
            isServerActive = remoteConfig.getBoolean("server_active")

            val batchSize = remoteConfig.getLong("data_batch_size")
            if (batchSize > 0) {
                viewModel.setDataUploadBatchSize(batchSize.toInt())
            }

            val mrNeedsUpdate = try {
                Gson().fromJson(
                    remoteConfig.getString("mr_ids"),
                    Array<MrId>::class.java
                )?.contains(MrId(mrId)) == true
            } catch (e: Exception) {
                Log.e("UPDATE", "Could not parse mr_ids", e)
                false
            }

            Log.d("UPDATE", "MR-specific update flag=$mrNeedsUpdate")
            Log.d("UPDATE", "server_active=$isServerActive")
        }
    }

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

        // Reader profile: only needed while this screen is open (it used to keep collecting after it closed).
        lifecycleScope.launch(Dispatchers.IO) {
            preferences.accessUserData.collect {

                if (it != null) {
                    subDiv = it.subdivision
                    val wasUnknown = mrId.isBlank()
                    mrId = intent.getStringExtra("METER_READER_ID") ?: it.mrId
                    // onStart ran before the reader ID was loaded: ask for the subdivision now.
                    if (wasUnknown && mrId.isNotBlank()) { val id = mrId; runOnUiThread { forceUpdate.checkForReader(id) } }
                }
            }
        }
        // Section / office list from Firebase Remote Config (was the getofficedatalist API).
        SectionDataSync.refresh(this, repository)

    }

    fun isServerRunning() = isServerActive

    /**
     * This function is called when the activity is started. It is used to check the version of the app.
     */
    override fun onStart() {
        super.onStart()
        // Same forced-update check as MainActivity: reader -> subdivision -> version policy, all
        // from Remote Config. Before the reader ID is loaded the ID collector starts it instead.
        if (mrId.isNotBlank()) forceUpdate.checkForReader(mrId)
        // A change published in Firebase is applied at once while this screen is open.
        forceUpdate.startListening { keys ->
            if (SectionDataSync.KEY in keys) SectionDataSync.applyChanged(this, repository)
        }
    }

    override fun onStop() {
        forceUpdate.stopListening()
        super.onStop()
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
