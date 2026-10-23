package com.sujanix.truereadlink.ui.navigations

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.sujanix.truereadlink.data.model.parsePreviousReadingData
import com.sujanix.truereadlink.ui.activity.MainActivity
import com.sujanix.truereadlink.ui.capture.ReadingArgs
import com.sujanix.truereadlink.ui.capture.ReadingCaptureScreen
import com.sujanix.truereadlink.ui.capture.ReadingParameters
import com.sujanix.truereadlink.ui.screens.KvahScreen
import com.sujanix.truereadlink.ui.screens.MdScreen
import com.sujanix.truereadlink.ui.screens.PfScreen
import com.sujanix.truereadlink.ui.screens.SummaryScreen

/** Consumer details for the reading screens, from the billing app's intent (same values as before). */
private fun MainActivity.readingArgs(previousStatus: String): ReadingArgs {
    val extras = intent?.extras
    return ReadingArgs(
        consumerNo = extras?.getString("CONSUMER_NO") ?: "",
        category = extras?.getString("CATEGORY") ?: "",
        contractedLoad = extras?.getDouble("CONTRACTED_LOAD").toString(),
        requiredReadings = extras?.getStringArray("REQ_READING_VALUES")?.toList() ?: emptyList(),
        previousStatus = previousStatus
    )
}

@Composable
fun MainNavigation() {

    val navController = rememberNavController()
    val activity = LocalContext.current as MainActivity
    val preReadingValues = activity.intent?.extras?.getString("PREV_READING_VALUES")?.trimIndent()
    Log.d("FATAL EXCEPTION: main", "getPreviousReadingValuesjson: ${activity.intent?.extras}")
    val preReadingData = parsePreviousReadingData(preReadingValues)
    NavHost(
        navController = navController,
        startDestination = "status"
    ) {

        composable("status") {
            StatusRoute(
                activity = activity,

                onKwhClick = { previousStatus ->
                    navController.navigate("kwh?previousStatus=$previousStatus")
                },

                onMdClick = { previousStatus ->
                    navController.navigate("md?previousStatus=$previousStatus")
                },

                onPfClick = { previousStatus ->
                    navController.navigate("pf?previousStatus=$previousStatus")
                },

                onKvahClick = { previousStatus ->
                    navController.navigate("kvah?previousStatus=$previousStatus")
                },

                onNext = {
                    navController.navigate("summary")
                },

                onCaptureImage = {
                    // later
                }
            )
        }

        composable("kwh?previousStatus={previousStatus}") { backStackEntry ->
            ReadingCaptureScreen(
                navController = navController,
                parameter = ReadingParameters.KWH,
                args = activity.readingArgs(backStackEntry.arguments?.getString("previousStatus").orEmpty())
            )
        }

        composable("md?previousStatus={previousStatus}") { backStackEntry ->

            MdScreen(
                navController = navController,
                consumerNo = activity.intent.extras?.getString("CONSUMER_NO") ?: "",
                category = activity.intent.extras?.getString("CATEGORY") ?: "",
                contractedLoad = activity.intent.extras?.getDouble("CONTRACTED_LOAD").toString() ?: "0",
                reqReadingValues = activity.intent.extras?.getStringArray("REQ_READING_VALUES")?.toList() ?: emptyList(),
                previousStatus = backStackEntry.arguments?.getString("previousStatus").orEmpty()
            )
        }

        composable("pf?previousStatus={previousStatus}") { backStackEntry ->

            PfScreen(
                navController = navController,
                consumerNo = activity.intent.extras?.getString("CONSUMER_NO") ?: "",
                category = activity.intent.extras?.getString("CATEGORY") ?: "",
                contractedLoad = activity.intent.extras?.getDouble("CONTRACTED_LOAD").toString() ?: "0",
                reqReadingValues = activity.intent.extras?.getStringArray("REQ_READING_VALUES")?.toList() ?: emptyList(),
                previousStatus = backStackEntry.arguments?.getString("previousStatus").orEmpty()
            )
        }

        composable("kvah?previousStatus={previousStatus}") { backStackEntry ->

            KvahScreen(
                navController = navController,
                consumerNo = activity.intent.extras?.getString("CONSUMER_NO") ?: "",
                category = activity.intent.extras?.getString("CATEGORY") ?: "",
                contractedLoad = activity.intent.extras?.getDouble("CONTRACTED_LOAD").toString() ?: "0",
                readings = activity.intent.extras?.getStringArray("REQ_READING_VALUES")?.toList() ?: emptyList(),
                previousStatus = backStackEntry.arguments?.getString("previousStatus").orEmpty()

            )
        }

        composable("summary") { backStackEntry ->

            SummaryScreen(
                navController = navController,
                consumerNo = activity.intent.extras?.getString("CONSUMER_NO") ?: "",
                consumerName = activity.intent.extras?.getString("CONSUMER_NAME") ?: "",
                meterNo = activity.intent.extras?.getString("METER_NO") ?: "",
                latitude = activity.intent.extras?.getString("LAT") ?: "",
                longitude = activity.intent.extras?.getString("LONG") ?: "",
                readings = activity.intent.extras?.getStringArray("REQ_READING_VALUES")?.toList() ?: emptyList(),
                prevReading = preReadingData.KWH,
                prevKvah = preReadingData.KVAH

            )
        }

        // KWH later
        // MD later
        // PF later
        // KVAH later
        // SUMMARY later
    }
}
