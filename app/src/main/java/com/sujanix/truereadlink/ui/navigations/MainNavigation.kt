package com.sujanix.truereadlink.ui.navigations

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.sujanix.truereadlink.data.model.parsePreviousReadingData
import com.sujanix.truereadlink.ui.activity.MainActivity
import com.sujanix.truereadlink.ui.screens.KvahScreen
import com.sujanix.truereadlink.ui.screens.MdScreen
import com.sujanix.truereadlink.ui.screens.PfScreen
import com.sujanix.truereadlink.ui.screens.SummaryScreen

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

                onKwhClick = {
                    navController.navigate("kwh")
                },

                onMdClick = {
                    navController.navigate("md")
                },

                onPfClick = {
                    navController.navigate("pf")
                },

                onKvahClick = {
                    navController.navigate("kvah")
                },

                onNext = {
                    navController.navigate("summary")
                },

                onSaveForLater = {
                    // later
                },

                onCaptureImage = {
                    // later
                }
            )
        }

        composable("kwh") {
            KwhRoute(
                navController = navController,
                consumerNo = activity.intent.extras?.getString("CONSUMER_NO") ?: "",
                category = activity.intent.extras?.getString("CATEGORY") ?: "",
                contractLoad = activity.intent.extras?.getDouble("CONTRACTED_LOAD").toString() ?: "0",
                readings = activity.intent.extras?.getStringArray("REQ_READING_VALUES")?.toList() ?: emptyList()

            )
        }

        composable("md") { backStackEntry ->

            MdScreen(
                navController = navController,
                consumerNo = activity.intent.extras?.getString("CONSUMER_NO") ?: "",
                category = activity.intent.extras?.getString("CATEGORY") ?: "",
                contractedLoad = activity.intent.extras?.getDouble("CONTRACTED_LOAD").toString() ?: "0",
                reqReadingValues = activity.intent.extras?.getStringArray("REQ_READING_VALUES")?.toList() ?: emptyList()
            )
        }

        composable("pf") { backStackEntry ->

            PfScreen(
                navController = navController,
                consumerNo = activity.intent.extras?.getString("CONSUMER_NO") ?: "",
                category = activity.intent.extras?.getString("CATEGORY") ?: "",
                contractedLoad = activity.intent.extras?.getDouble("CONTRACTED_LOAD").toString() ?: "0",
                reqReadingValues = activity.intent.extras?.getStringArray("REQ_READING_VALUES")?.toList() ?: emptyList()
            )
        }

        composable("kvah") { backStackEntry ->

            KvahScreen(
                navController = navController,
                consumerNo = activity.intent.extras?.getString("CONSUMER_NO") ?: "",
                category = activity.intent.extras?.getString("CATEGORY") ?: "",
                contractedLoad = activity.intent.extras?.getDouble("CONTRACTED_LOAD").toString() ?: "0",
                readings = activity.intent.extras?.getStringArray("REQ_READING_VALUES")?.toList() ?: emptyList()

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
