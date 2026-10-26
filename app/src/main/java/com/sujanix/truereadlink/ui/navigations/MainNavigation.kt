package com.sujanix.truereadlink.ui.navigations

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import com.sujanix.truereadlink.session.consumerSession
import com.sujanix.truereadlink.utils.AppLog as Log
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

            ReadingCaptureScreen(
                navController = navController,
                parameter = ReadingParameters.MD,
                args = activity.readingArgs(backStackEntry.arguments?.getString("previousStatus").orEmpty())
            )
        }

        composable("pf?previousStatus={previousStatus}") { backStackEntry ->

            ReadingCaptureScreen(
                navController = navController,
                parameter = ReadingParameters.PF,
                args = activity.readingArgs(backStackEntry.arguments?.getString("previousStatus").orEmpty())
            )
        }

        composable("kvah?previousStatus={previousStatus}") { backStackEntry ->

            ReadingCaptureScreen(
                navController = navController,
                parameter = ReadingParameters.KVAH,
                args = activity.readingArgs(backStackEntry.arguments?.getString("previousStatus").orEmpty())
            )
        }

        composable("summary") { backStackEntry ->
            val summaryConsumerNo = activity.intent.extras?.getString("CONSUMER_NO") ?: ""
            // The billing app's LAT / LONG when it sends them, otherwise the GPS fix the Status
            // screen required before billing.
            val session = activity.consumerSession()
            val gpsFix by remember(summaryConsumerNo) { session.observeLocation(summaryConsumerNo) }
                .collectAsState(initial = session.location(summaryConsumerNo))

            SummaryScreen(
                navController = navController,
                consumerNo = activity.intent.extras?.getString("CONSUMER_NO") ?: "",
                consumerName = activity.intent.extras?.getString("CONSUMER_NAME") ?: "",
                meterNo = activity.intent.extras?.getString("METER_NO") ?: "",
                latitude = activity.intent.extras?.getString("LAT").orEmpty().ifBlank { gpsFix?.first.orEmpty() },
                longitude = activity.intent.extras?.getString("LONG").orEmpty().ifBlank { gpsFix?.second.orEmpty() },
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
