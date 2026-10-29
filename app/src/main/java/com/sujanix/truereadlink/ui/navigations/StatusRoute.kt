package com.sujanix.truereadlink.ui.navigations

import com.sujanix.truereadlink.ui.i18n.tr


import android.app.Activity
import com.sujanix.truereadlink.session.consumerSession
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.sujanix.truereadlink.utils.AppLog as Log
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
import android.net.Network
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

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

    // Same "no working internet" test as before, but followed live: it used to be checked once when
    // the screen opened, so SAVE FOR LATER stayed even after the internet came back.
    val isOffline by rememberIsOffline(activity)

    LaunchedEffect(isOffline) {
        statusViewModel.setOfflineMode(isOffline)
        statusViewModel.setConsumerNo(consumerNo)
    }

    fun saveForLater() {
        if (!isOffline) {
            Toast.makeText(activity, activity.tr("Save for Later is available offline"), Toast.LENGTH_SHORT).show()
            return
        }

        val isSpecialStatus = uiState.status == "Door Locked" || uiState.status == "Meter Defective"
        if (!isSpecialStatus) {
            activity.finishAffinity()
            return
        }

        val imageUri = uiState.imageUri
        if (consumerNo.isBlank()) {
            Toast.makeText(activity, activity.tr("Consumer number is missing"), Toast.LENGTH_SHORT).show()
            return
        }
        if (uiState.abnormalities.isBlank()) {
            Toast.makeText(activity, activity.tr("Please select a reason"), Toast.LENGTH_SHORT).show()
            return
        }
        if (imageUri == null || SavedMeterImage.resolve(activity, imageUri.toString()) == null) {
            Toast.makeText(activity, activity.tr("Capture a valid premises photo before saving"), Toast.LENGTH_SHORT).show()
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
                Toast.makeText(activity, activity.tr("Saved for later"), Toast.LENGTH_SHORT).show()
                activity.finishAffinity()
            }.onFailure { error ->
                Log.e("StatusRoute", "Failed saving offline status", error)
                Toast.makeText(activity, activity.tr("Could not save locally. Please try again"), Toast.LENGTH_LONG).show()
            }
        }
    }

    val meterType = remember {
        activity.consumerSession().meterType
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

/** No validated internet on the active network (the test the Status screen always used). */
private fun isOfflineNow(context: Context): Boolean {
    val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    val capabilities = connectivityManager.getNetworkCapabilities(connectivityManager.activeNetwork)
    return capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) != true
}

/** [isOfflineNow], updated whenever the phone's default network changes (Android 8+ API). */
@Composable
private fun rememberIsOffline(context: Context): State<Boolean> {
    val updates = remember(context) {
        callbackFlow {
            val connectivityManager =
                context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) { trySend(isOfflineNow(context)) }
                override fun onLost(network: Network) { trySend(isOfflineNow(context)) }
                override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                    trySend(isOfflineNow(context))
                }
            }
            trySend(isOfflineNow(context))
            connectivityManager.registerDefaultNetworkCallback(callback)
            awaitClose { connectivityManager.unregisterNetworkCallback(callback) }
        }.distinctUntilChanged()
    }
    return updates.collectAsState(initial = isOfflineNow(context))
}
