package com.sujanix.truereadlink.ui.navigations


import android.app.Activity
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sujanix.truereadlink.ui.screens.StatusScreen
import com.sujanix.truereadlink.ui.viewmodel.MLExecutionViewModel
import com.sujanix.truereadlink.ui.viewmodel.StatusViewModel

@Composable
fun StatusRoute(
    activity: Activity,
    onNext: () -> Unit = {},
    onSaveForLater: () -> Unit = {},
    onKwhClick: () -> Unit = {},
    onMdClick: () -> Unit = {},
    onPfClick: () -> Unit = {},
    onKvahClick: () -> Unit = {},
    onEkwhClick: () -> Unit = {},
    onEkvahClick: () -> Unit = {},
    onCaptureImage: () -> Unit = {}
) {
    val statusViewModel: StatusViewModel = hiltViewModel()
    val mlViewModel: MLExecutionViewModel = hiltViewModel()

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
            NetworkCapabilities.NET_CAPABILITY_INTERNET
        ) != true
    }

    LaunchedEffect(isOffline) {
        statusViewModel.setOfflineMode(isOffline)
        statusViewModel.setConsumerNo(consumerNo)
    }

    val meterType = remember {
        activity
            .getSharedPreferences("app_prefs", android.content.Context.MODE_PRIVATE)
            .getString("meter_type", "")
            ?: ""
    }

    LaunchedEffect(meterType) {
        statusViewModel.setClickable(meterType != "analog")
    }

    StatusScreen(
        viewModel = statusViewModel,
        mlViewModel = mlViewModel,
        consumerNo = consumerNo,
        mr_id = mr_id,
        readings = readings,
        category = category,
        onNext = onNext,
        onSaveForLater = onSaveForLater,
        onKwhClick = onKwhClick,
        onMdClick = onMdClick,
        onPfClick = onPfClick,
        onKvahClick = onKvahClick,
        onEkwhClick = onEkwhClick,
        onEkvahClick = onEkvahClick,
        onCaptureImage = onCaptureImage,
        contractLoad = contractLoad.toString()
    )
}