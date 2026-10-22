package com.sujanix.truereadlink.ui.navigations


import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.sujanix.truereadlink.ui.screens.KwhScreen
import com.sujanix.truereadlink.ui.viewmodel.KwhViewModel
import com.sujanix.truereadlink.ui.viewmodel.MLExecutionViewModel

@Composable
fun KwhRoute(
    navController: NavController,
    consumerNo: String,
    category: String,
    contractLoad: String,
    readings: List<String>,
    previousStatus: String = ""
) {
    val viewModel: KwhViewModel = hiltViewModel()
//    val mlViewModel: MLExecutionViewModel = hiltViewModel()

    KwhScreen(
        navController = navController,
        viewModel = viewModel,
        consumerNo = consumerNo,
        category = category,
        contractLoad = contractLoad,
        readings = readings,
        previousStatus = previousStatus
    )
}
