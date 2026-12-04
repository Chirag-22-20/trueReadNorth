package com.sujanix.truereadlink.ui.screens

import com.sujanix.truereadlink.ui.i18n.tr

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
import coil.compose.AsyncImage
import com.sujanix.truereadlink.R
import com.sujanix.truereadlink.data.model.BillingData
import com.sujanix.truereadlink.data.model.MeterData
import com.sujanix.truereadlink.data.remote.Resource
import com.sujanix.truereadlink.ui.viewmodel.MLExecutionViewModel
import com.sujanix.truereadlink.ui.viewmodel.ProfileViewModel
import com.sujanix.truereadlink.utils.exportDoorLockCsv
import com.sujanix.truereadlink.utils.toTimeStampExit
import java.time.LocalDate
import java.util.Date
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.TextButton
import androidx.compose.runtime.rememberCoroutineScope
import com.sujanix.truereadlink.utils.ChangeLanguageHelper
import kotlinx.coroutines.launch
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import com.sujanix.truereadlink.ui.theme.AccentRust
import com.sujanix.truereadlink.ui.theme.AccentSoft
import com.sujanix.truereadlink.ui.theme.Background
import com.sujanix.truereadlink.ui.theme.Border
import com.sujanix.truereadlink.ui.theme.Error
import com.sujanix.truereadlink.ui.theme.Success
import com.sujanix.truereadlink.ui.theme.Surface
import com.sujanix.truereadlink.ui.theme.TextPrimary
import com.sujanix.truereadlink.ui.theme.TextSecondary
import java.io.File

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
    fun clearAppTempData(context: Context, pushedImagePaths: List<String>) {
        // Delete only the local image files of readings that have reached the server. Never wipe the
        // whole trueread_images folder: a capture that is staged or still waiting to upload must survive.
        fun deleteLocalImage(path: String) {
            if (path.isBlank() || path.startsWith("http")) return
            val file = if (path.startsWith("file:")) Uri.parse(path).path?.let(::File) else File(path)
            if (file?.isFile == true) file.delete()
        }
        pushedImagePaths.forEach(::deleteLocalImage)
        Log.d("CLEANUP", "Cleared ${pushedImagePaths.size} local images for synced readings")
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
                    val pushedImagePaths = list.filter { it.isPushed }.flatMap {
                        listOf(it.kwhImage, it.mdImage, it.pfImage, it.Kvah_Image, it.eKwh_Image, it.eKvah_Image)
                    }
                    clearAppTempData(context, pushedImagePaths)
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
            .background(Background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
    ) {

        // Header: title + version, then the same two buttons and menu as before.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tr("Dashboard"),
                    color = TextPrimary,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "v${com.sujanix.truereadlink.BuildConfig.VERSION_NAME} (NB-FG)",
                    color = TextSecondary,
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
                            context.tr("No Door Locked data present"),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            ) {
                Icon(
                    imageVector = Icons.Default.Notifications,
                    contentDescription = tr("Notification"),
                    tint = TextPrimary
                )
            }

            Box {
                IconButton(onClick = { showMenu = true }) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = tr("Menu"),
                        tint = TextPrimary
                    )
                }

                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text(tr("Notification")) },
                        onClick = {
                            showMenu = false
                            // Notification later
                        }
                    )

                    DropdownMenuItem(
                        text = { Text(tr("Logout")) },
                        onClick = {
                            showMenu = false
                            showLogoutDialog = true
                        }
                    )

                    DropdownMenuItem(
                        text = { Text(tr("Language")) },
                        onClick = {
                            showMenu = false
                            val activity = context as? Activity
                            if (activity != null) {
                                ChangeLanguageHelper(activity).changeLanguage()
                            }
                        }
                    )

                    DropdownMenuItem(
                        text = { Text(tr("Settings")) },
                        onClick = {
                            showMenu = false
                            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                            intent.data = Uri.fromParts("package", context.packageName, null)
                            if (intent.resolveActivity(context.packageManager) != null) {
                                context.startActivity(intent)
                            }
                        }
                    )
                }
            }
        }

        if (showLogoutDialog) {
            AlertDialog(
                onDismissRequest = { showLogoutDialog = false },
                title = { Text(tr("Logout!")) },
                text = { Text(tr("Are you sure, you want to logout?")) },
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
                        Text(tr("YES"))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showLogoutDialog = false }) {
                        Text(tr("NO"))
                    }
                }
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Reader card: photo, name, MR ID, section; today / this month / accuracy.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(TextPrimary, RoundedCornerShape(20.dp))
                .padding(18.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(
                    model = userData?.mrPhoto,
                    contentDescription = tr("Profile Photo"),
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(AccentSoft, CircleShape),
                    contentScale = ContentScale.Crop,
                    placeholder = painterResource(R.drawable.add_user),
                    error = painterResource(R.drawable.add_user)
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column {
                    Text(
                        text = userData?.mrName.orEmpty(),
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    val section = userData?.section.orEmpty()
                    Text(
                        text = if (section.isBlank()) "MR ${userData?.mrId.orEmpty()}"
                        else "MR ${userData?.mrId.orEmpty()} · $section",
                        color = OnDarkMuted,
                        fontSize = 13.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            Row(modifier = Modifier.fillMaxWidth()) {
                HeroNumber(tr("Today"), todayData.toString(), Color.White, Modifier.weight(1f))
                HeroNumber(tr("This month"), monthlyData.toString(), Color.White, Modifier.weight(1f))
                HeroNumber(tr("Accuracy"), "$accuracy%", AccentOnDark, Modifier.weight(1f))
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Sync card: same Sync action as before.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Surface, RoundedCornerShape(16.dp))
                .border(1.5.dp, if (pendingData > 0) AccentBorder else Border, RoundedCornerShape(16.dp))
                .padding(14.dp)
        ) {
            Text(
                text = if (pendingData > 0) tr("%1\$d readings waiting to sync", pendingData) else tr("All readings synced"),
                color = TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = if (pendingData > 0) tr("Sync when you have internet") else tr("Nothing pending on this phone"),
                color = TextSecondary,
                fontSize = 13.sp
            )
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = {
                    if (!isSyncing) {
                        if (isInternetAvailable()) {
                            isSyncing = true
                            viewModel.uploadBulkConsumer()
                        } else {
                            Toast.makeText(
                                context,
                                context.tr("No internet available"),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(12.dp),
                enabled = !isSyncing,
                colors = ButtonDefaults.buttonColors(
                    containerColor = AccentRust,
                    contentColor = Color.White
                )
            ) {
                if (isSyncing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = Color.White,
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(tr("Sync Data"), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        SectionLabel(tr("THIS MONTH · METER STATUS"))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatusTile(tr("OK Meter"), okMeter.toString(), Success, Modifier.weight(1f))
            StatusTile(tr("Door Lock"), doorLock.toString(), AccentRust, Modifier.weight(1f))
            StatusTile(tr("Defective"), defective.toString(), Error, Modifier.weight(1f))
        }

        SectionLabel(tr("THIS MONTH · kWh PHOTO CHECK"))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Surface, RoundedCornerShape(14.dp))
                .border(1.dp, Border, RoundedCornerShape(14.dp))
                .padding(14.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "$passed",
                    color = TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "  " + tr("Passed"),
                    color = TextSecondary,
                    fontSize = 14.sp,
                    modifier = Modifier
                        .weight(1f)
                        .align(Alignment.CenterVertically)
                )
                Text(
                    text = "$failed",
                    color = TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "  " + tr("Failed"),
                    color = TextSecondary,
                    fontSize = 14.sp,
                    modifier = Modifier.align(Alignment.CenterVertically)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(Border)
            ) {
                if (passed + failed > 0) {
                    if (passed > 0) {
                        Box(
                            modifier = Modifier
                                .weight(passed.toFloat())
                                .fillMaxHeight()
                                .background(Success)
                        )
                    }
                    if (passed > 0 && failed > 0) {
                        Spacer(modifier = Modifier.width(2.dp))
                    }
                    if (failed > 0) {
                        Box(
                            modifier = Modifier
                                .weight(failed.toFloat())
                                .fillMaxHeight()
                                .background(Error)
                        )
                    }
                }
            }
        }

        SectionLabel(tr("DATA ON THIS PHONE"))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatusTile(tr("Synced Data"), syncedData.toString(), Success, Modifier.weight(1f))
            StatusTile(tr("Pending Data"), pendingData.toString(), AccentRust, Modifier.weight(1f))
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Export: same action as before.
        OutlinedButton(
            onClick = {
                val activity = context as? Activity

                if (activity != null) {
                    val list = meterData.value

                    if (list.isNotEmpty()) {
                        Toast.makeText(
                            context,
                            context.tr("Uploading CSV..."),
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
                            context.tr("No data present"),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.5.dp, TextPrimary),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary)
        ) {
            Text(tr("Export Data"), fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

private val OnDarkMuted = Color(0xFFCFCBC1)
private val AccentOnDark = Color(0xFFF2A878)
private val AccentBorder = Color(0xFFE7B999)

@Composable
private fun HeroNumber(label: String, value: String, valueColor: Color, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(text = value, color = valueColor, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text(text = label, color = OnDarkMuted, fontSize = 12.sp)
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        color = TextSecondary,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.8.sp,
        modifier = Modifier.padding(top = 20.dp, bottom = 10.dp)
    )
}

@Composable
private fun StatusTile(label: String, value: String, dot: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .background(Surface, RoundedCornerShape(14.dp))
            .border(1.dp, Border, RoundedCornerShape(14.dp))
            .padding(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .background(dot, CircleShape)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(text = value, color = TextPrimary, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text(text = label, color = TextSecondary, fontSize = 13.sp)
    }
}
