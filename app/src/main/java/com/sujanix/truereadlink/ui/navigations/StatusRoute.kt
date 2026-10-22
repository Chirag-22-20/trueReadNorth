package com.sujanix.truereadlink.ui.navigations


import android.app.Activity
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.net.Uri
import android.widget.Toast
import com.sujanix.truereadlink.data.local.entity.Meter
import com.sujanix.truereadlink.ui.screens.StatusScreen
import com.sujanix.truereadlink.ui.viewmodel.MLExecutionViewModel
import com.sujanix.truereadlink.ui.viewmodel.StatusViewModel
import com.sujanix.truereadlink.utils.SavedMeterImage
import kotlinx.coroutines.launch

@Composable
fun StatusRoute(
    activity: Activity,
    onNext: () -> Unit = {},
    onKwhClick: (String) -> Unit = {},
    onMdClick: (String) -> Unit = {},
    onPfClick: (String) -> Unit = {},
    onKvahClick: (String) -> Unit = {},
    onEkwhClick: () -> Unit = {},
    onEkvahClick: () -> Unit = {},
    onCaptureImage: () -> Unit = {}
) {
    val statusViewModel: StatusViewModel = hiltViewModel()
    val mlViewModel: MLExecutionViewModel = hiltViewModel()
    val uiState by statusViewModel.uiState.collectAsStateWithLifecycle()
    val coroutineScope = rememberCoroutineScope()

    val intent = activity.intent

    val consumerNo = remember {
        intent.extras?.getString("CONSUMER_NO") ?: ""
    }

    val mr_id = remember {
        intent.extras?.getString("METER_READER_ID") ?: ""
    }

    val category = remember {
        intent.extras?.getString("CATEGORY") ?: ""
    }

    val contractLoad = remember {
        intent.extras?.getDouble("CONTRACTED_LOAD") ?: ""
    }

    val readings = remember {
        intent.extras
            ?.getStringArray("REQ_READING_VALUES")
            ?.toList()
            ?: emptyList()
    }

    Log.d("STATUS_READINGS", "REQ_READING_VALUES = $readings")

    val isOffline = remember {
        val connectivityManager =
            activity.getSystemService(Context.CONNECTIVITY_SERVICE)
                    as ConnectivityManager

        val network = connectivityManager.activeNetwork
        val capabilities =
            connectivityManager.getNetworkCapabilities(network)

        capabilities?.hasCapability(
            NetworkCapabilities.NET_CAPABILITY_VALIDATED
        ) != true
    }

    LaunchedEffect(isOffline) {
        statusViewModel.setOfflineMode(isOffline)
        statusViewModel.setConsumerNo(consumerNo)
    }

    fun saveForLater() {
        if (!isOffline) {
            Toast.makeText(activity, "Save for Later is available offline", Toast.LENGTH_SHORT).show()
            return
        }

        val isSpecialStatus = uiState.status == "Door Locked" || uiState.status == "Meter Defective"
        if (!isSpecialStatus) {
            activity.finishAffinity()
            return
        }

        val imageUri = uiState.imageUri
        if (consumerNo.isBlank()) {
            Toast.makeText(activity, "Consumer number is missing", Toast.LENGTH_SHORT).show()
            return
        }
        if (uiState.abnormalities.isBlank()) {
            Toast.makeText(activity, "Please select a reason", Toast.LENGTH_SHORT).show()
            return
        }
        if (imageUri == null || SavedMeterImage.resolve(activity, imageUri.toString()) == null) {
            Toast.makeText(activity, "Capture a valid premises photo before saving", Toast.LENGTH_SHORT).show()
            return
        }

        val pending = Meter(
            meterStatus = uiState.status,
            abnormalities = uiState.abnormalities,
            remark = uiState.remark,
            imageKwhOrMd = imageUri.toString(),
            consumerNo = consumerNo,
            isKwhOrMD = "E",
            isOflineMode = true
        )

        coroutineScope.launch {
            runCatching {
                mlViewModel.saveTempMeter(pending)
            }.onSuccess {
                Toast.makeText(activity, "Saved for later", Toast.LENGTH_SHORT).show()
                activity.finishAffinity()
            }.onFailure { error ->
                Log.e("StatusRoute", "Failed saving offline status", error)
                Toast.makeText(activity, "Could not save locally. Please try again", Toast.LENGTH_LONG).show()
            }
        }
    }

    val meterType = remember {
        activity
            .getSharedPreferences("app_prefs", android.content.Context.MODE_PRIVATE)
            .getString("meter_type", "")
            ?: ""
    }

    LaunchedEffect(meterType) {
        statusViewModel.setClickable(!meterType.equals("analog", ignoreCase = true))
    }

    StatusScreen(
        viewModel = statusViewModel,
        mlViewModel = mlViewModel,
        consumerNo = consumerNo,
        mr_id = mr_id,
        readings = readings,
        category = category,
        onNext = {
            if (isOffline && uiState.isSpecialStatus) saveForLater() else onNext()
        },
        onSaveForLater = ::saveForLater,
        onKwhClick = { onKwhClick(uiState.previousStatus) },
        onMdClick = { onMdClick(uiState.previousStatus) },
        onPfClick = { onPfClick(uiState.previousStatus) },
        onKvahClick = { onKvahClick(uiState.previousStatus) },
        onEkwhClick = onEkwhClick,
        onEkvahClick = onEkvahClick,
        onCaptureImage = onCaptureImage,
        contractLoad = contractLoad.toString()
    )
}
