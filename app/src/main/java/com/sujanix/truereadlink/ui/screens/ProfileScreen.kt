package com.sujanix.truereadlink.ui.screens

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
import android.app.Activity
import android.content.Intent
import android.provider.Settings
import com.sujanix.truereadlink.utils.AppLog as Log
import androidx.activity.compose.BackHandler
import com.sujanix.truereadlink.utils.exportBillingCsv
import com.sujanix.truereadlink.utils.exportCsv
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.sujanix.truereadlink.R
import com.sujanix.truereadlink.data.model.BillingData
import com.sujanix.truereadlink.data.model.MeterData
import com.sujanix.truereadlink.data.remote.Resource
import com.sujanix.truereadlink.ui.viewmodel.MLExecutionViewModel
import com.sujanix.truereadlink.ui.viewmodel.ProfileViewModel
import com.sujanix.truereadlink.utils.UserPreferences
import com.sujanix.truereadlink.utils.exportDoorLockCsv
import com.sujanix.truereadlink.utils.toTimeStampExit
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.util.Date
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.TextButton
import androidx.compose.runtime.rememberCoroutineScope
import com.sujanix.truereadlink.utils.ChangeLanguageHelper
import kotlinx.coroutines.launch
import java.io.File

private val ProfileOrange = Color(0xFFD47C52)
private val NumberOrange = Color(0xFFB75F29)
private val LightGray = Color(0xFFF0F0F0)

@Composable
fun ProfileScreen(
    navController: NavHostController,
    viewModel: MLExecutionViewModel = hiltViewModel(),
    profileViewModel: ProfileViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    BackHandler {
        (context as? Activity)?.finish()
    }
    fun isInternetAvailable(): Boolean {
        val connectivityManager =
            context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

        val network = connectivityManager.activeNetwork ?: return false
        val capabilities =
            connectivityManager.getNetworkCapabilities(network) ?: return false

        return capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }
    val userData by profileViewModel.preferences.accessUserData
        .collectAsState(initial = null)
    val meterData = viewModel.getMeterDataLive.observeAsState(emptyList())
    var todayData by remember { mutableStateOf(0) }
    var monthlyData by remember { mutableStateOf(0) }
    var accuracy by remember { mutableStateOf("0") }
    var defective by remember { mutableStateOf(0) }
    var doorLock by remember { mutableStateOf(0) }
    var okMeter by remember { mutableStateOf(0) }
    var passed by remember { mutableStateOf(0) }
    var failed by remember { mutableStateOf(0) }
    var syncedData by remember { mutableStateOf(0) }
    var thisDayDoorLocked by remember {
        mutableStateOf(emptyList<MeterData>())
    }

    var showMenu by remember { mutableStateOf(false) }
    var showLogoutDialog by remember { mutableStateOf(false) }
    var pendingData by remember { mutableStateOf(0) }
    val syncResponse = viewModel.addBulkConsumerResponse.observeAsState()
    var isSyncing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(syncResponse.value) {

        when (syncResponse.value) {

            is Resource.Success -> {
                isSyncing = false
            }

            is Resource.Failure -> {
                isSyncing = false
            }

            is Resource.Loading -> {
                isSyncing = true
            }

            null -> Unit
        }
    }
    fun clearAppTempData(context: Context) {
        // Delete folder
        val imageDir = File(context.filesDir, "trueread_images")
        if (imageDir.exists()) imageDir.deleteRecursively()

        // Delete .tmp in files


        Log.d("CLEANUP", "All temp data cleared")
    }
    LaunchedEffect(meterData.value) {

        val list = meterData.value

        if (list.isNotEmpty()) {

            val currentTimestamp = Date().time
            val today = LocalDate.now()
            val firstOfThisMonth = today.withDayOfMonth(1)

            val distinctConsumer =
                list.groupBy { it.consumerAcNo }
                    .values
                    .map { it.last() }

            todayData = distinctConsumer.count {
                it.readingDate.toLong() in
                        today.toString().toTimeStampExit()!!..currentTimestamp
            }

            thisDayDoorLocked = distinctConsumer.filter {
                it.readingDate.toLong() in
                        today.toString().toTimeStampExit()!!..currentTimestamp
            }

            val thisMonthData = distinctConsumer.filter {
                it.readingDate.toLong() in
                        firstOfThisMonth.toString().toTimeStampExit()!!..currentTimestamp
            }

            if (thisMonthData.isNotEmpty()) {

                doorLock = thisMonthData.count {
                    it.presentMeterStatus == "Door Locked"
                }

                defective = thisMonthData.count {
                    it.presentMeterStatus == "Meter Defective"
                }

                okMeter = thisMonthData.count {
                    it.presentMeterStatus == "Ok"
                }

                passed = thisMonthData.count {
                    it.ocrKwhStatus == "Passed"
                }

                failed = thisMonthData.count {
                    it.ocrKwhStatus == "Failed"
                }

                syncedData = thisMonthData.count {
                    it.isPushed
                }

                pendingData = list.count {
                    !it.isPushed
                }

                if (pendingData < 1) {
                    clearAppTempData(context)
                }

                monthlyData = thisMonthData.size

                if (passed > 0 && okMeter > 0) {
                    accuracy =
                        (Math.round(
                            passed.toFloat() / okMeter.toFloat() * 10000.0
                        ) / 100.0).toString()
                }
            }
        }
    }




    fun getBillingData(): List<BillingData> {
        val billingList = mutableListOf<BillingData>()

        try {
            val uri = Uri.parse(
                "content://com.sujanix.truereadlink.provider/bill"
            )

            val cursor = context.contentResolver.query(
                uri,
                null,
                null,
                null,
                "_id"
            )

            if (cursor != null) {
                while (cursor.moveToNext()) {
                    billingList.add(
                        BillingData(
                            cursor.getString(1) ?: "",
                            cursor.getString(2) ?: "",
                            cursor.getString(3) ?: "",
                            cursor.getString(4) ?: "",
                            cursor.getString(5) ?: "",
                            cursor.getString(6) ?: "",
                            cursor.getString(7) ?: "",
                            cursor.getString(8) ?: "",
                            cursor.getString(9) ?: "",
                            cursor.getString(10) ?: "",
                            cursor.getString(11) ?: "",
                            cursor.getString(12) ?: "",
                            cursor.getString(13) ?: "",
                            cursor.getString(14) ?: "",
                            cursor.getString(15) ?: "",
                            cursor.getString(16) ?: "",
                            cursor.getString(17) ?: "",
                            cursor.getString(18) ?: "",
                            cursor.getString(19) ?: ""
                        )
                    )
                }
                cursor.close()
            } else {
                Toast.makeText(
                    context,
                    "Error: cursor is null",
                    Toast.LENGTH_LONG
                ).show()
            }

            billingList
        } catch (e: Exception) {
            Toast.makeText(
                context,
                "Error: ${e.message}",
                Toast.LENGTH_LONG
            ).show()


        }
        return emptyList()
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
            .verticalScroll(rememberScrollState())
    ) {

        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .background(ProfileOrange),
            verticalAlignment = Alignment.CenterVertically
        ) {

            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Dashboard",
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold
                )

                Text(
                    text = "7.2.13 (SB-FG)",
                    color = Color.White,
                    fontSize = 12.sp
                )
            }

            IconButton(
                onClick = {
                    val activity = context as? Activity

                    if (thisDayDoorLocked.isNotEmpty() && activity != null) {
                        activity.exportDoorLockCsv(thisDayDoorLocked)
                    } else {
                        Toast.makeText(
                            context,
                            "No Door Locked data present",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            ) {
                Icon(
                    imageVector = Icons.Default.Notifications,
                    contentDescription = "Notification",
                    tint = Color.White
                )
            }

            Box {
                IconButton(
                    onClick = {
                        showMenu = true
                    }
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "Menu",
                        tint = Color.White
                    )
                }

                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = {
                        showMenu = false
                    }
                ) {
                    DropdownMenuItem(
                        text = { Text("Notification") },
                        onClick = {
                            showMenu = false
                            // Notification later
                        }
                    )

                    DropdownMenuItem(
                        text = { Text("Logout") },
                        onClick = {
                            showMenu = false
                            showLogoutDialog = true
                        }
                    )

                    DropdownMenuItem(
                        text = { Text("Language") },
                        onClick = {
                            showMenu = false

                            val activity = context as? Activity

                            if (activity != null) {
                                ChangeLanguageHelper(activity).changeLanguage()
                            }
                        }
                    )

                    DropdownMenuItem(
                        text = { Text("Settings") },
                        onClick = {
                            showMenu = false

                            val intent = Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS
                            )

                            intent.data = Uri.fromParts(
                                "package",
                                context.packageName,
                                null
                            )

                            if (intent.resolveActivity(context.packageManager) != null) {
                                context.startActivity(intent)
                            }
                        }
                    )
                }
            }
            if (showLogoutDialog) {
                AlertDialog(
                    onDismissRequest = {
                        showLogoutDialog = false
                    },
                    title = {
                        Text("Logout!")
                    },
                    text = {
                        Text("Are you sure, you want to logout?")
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                showLogoutDialog = false
                                navController.popBackStack()
                                scope.launch {
                                    profileViewModel.preferences.clear()
                                }
                            }
                        ) {
                            Text("YES")
                        }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = {
                                showLogoutDialog = false
                            }
                        ) {
                            Text("NO")
                        }
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Profile card
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            shape = RoundedCornerShape(16.dp),
            elevation = CardDefaults.cardElevation(8.dp)
        ) {

            Column {

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {

                    // Temporary profile image
                    AsyncImage(
                        model = userData?.mrPhoto,
                        contentDescription = "Profile Photo",
                        modifier = Modifier
                            .size(70.dp)
                            .clip(RoundedCornerShape(35.dp)),
                        contentScale = ContentScale.Crop,
                        placeholder = painterResource(R.drawable.add_user),
                        error = painterResource(R.drawable.add_user)
                    )

                    Spacer(modifier = Modifier.width(13.dp))

                    Column {
                        Text(
                            text = userData?.mrName ?: "",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold
                        )

                        Text(
                            text = userData?.mrId ?: "",
                            fontSize = 16.sp
                        )
                    }
                }

                // This month / Accuracy
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(LightGray),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {

                    ProfileSummary(
                        title = "This Month",
                        value = monthlyData.toString()
                    )

                    ProfileSummary(
                        title = "Accuracy",
                        value = "$accuracy%"
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Statistics
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp)
        ) {

            ProfileStatCard(
                title = "Today Data",
                value = todayData.toString(),
                modifier = Modifier.weight(1f)
            )

            ProfileStatCard(
                title = "OK Meter",
                value = okMeter.toString(),
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp)
        ) {

            ProfileStatCard(
                title = "Door Lock",
                value = doorLock.toString(),
                modifier = Modifier.weight(1f)
            )

            ProfileStatCard(
                title = "Defective",
                value = defective.toString(),
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp)
        ) {

            ProfileStatCard(
                title = "Passed",
                value = passed.toString(),
                modifier = Modifier.weight(1f)
            )

            ProfileStatCard(
                title = "Failed",
                value = failed.toString(),
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp)
        ) {

            ProfileStatCard(
                title = "Synced Data",
                value = syncedData.toString(),
                modifier = Modifier.weight(1f)
            )

            ProfileStatCard(
                title = "Pending Data",
                value = pendingData.toString(),
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        Button(
            onClick = {
                if (!isSyncing) {
                    if (isInternetAvailable()) {
                        isSyncing = true
                        viewModel.uploadBulkConsumer()
                    } else {
                        Toast.makeText(
                            context,
                            "No internet available",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .height(56.dp),
            shape = RoundedCornerShape(16.dp),
            enabled = !isSyncing
        ) {
            if (isSyncing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp
                )
            } else {
                Text("Sync Data")
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = {
                val activity = context as? Activity

                if (activity != null) {
                    val list = meterData.value

                    if (list.isNotEmpty()) {
                        Toast.makeText(
                            context,
                            "Uploading CSV...",
                            Toast.LENGTH_SHORT
                        ).show()

                        activity.exportCsv(list)

                        val billingList = getBillingData()

                        if (billingList.isNotEmpty()) {
                            activity.exportBillingCsv(billingList)
                        }
                    } else {
                        Toast.makeText(
                            context,
                            "No data present",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .height(56.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            Text("Export Data")
        }
    }
}

@Composable
private fun ProfileSummary(
    title: String,
    value: String
) {
    Column(
        modifier = Modifier.padding(
            horizontal = 24.dp,
            vertical = 13.dp
        ),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {

        Text(
            text = title,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold
        )

        Spacer(modifier = Modifier.height(5.dp))

        Text(
            text = value,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = NumberOrange
        )
    }
}

@Composable
private fun ProfileStatCard(
    title: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.height(130.dp),
        shape = RoundedCornerShape(16.dp)
    ) {

        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {

            Text(
                text = value,
                modifier = Modifier.padding(top = 16.dp),
                fontSize = 24.sp,
                fontWeight = FontWeight.SemiBold,
                color = NumberOrange
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(LightGray)
                    .padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}