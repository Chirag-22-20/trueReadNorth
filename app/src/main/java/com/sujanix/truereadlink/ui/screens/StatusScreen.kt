package com.sujanix.truereadlink.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Camera
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.font.FontWeight
import android.Manifest
import android.app.Activity
import android.content.Context
import android.provider.Settings
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityCompat
import com.google.android.gms.location.LocationServices
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.sujanix.truereadlink.data.model.StatusAbnormality
import com.sujanix.truereadlink.ui.screens.StatusAbnormalityDialog
import com.sujanix.truereadlink.ui.viewmodel.MLExecutionViewModel
import com.sujanix.truereadlink.ui.viewmodel.StatusViewModel
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PaintingStyle.Companion.Stroke
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationSettingsRequest
import com.google.android.gms.location.SettingsClient
import com.sujanix.truereadlink.data.local.entity.Meter
import com.sujanix.truereadlink.data.model.statusAbnormalities
import com.sujanix.truereadlink.ui.activity.MainActivity
import com.sujanix.truereadlink.ui.kwh.KwhCaptureProcessor
import com.sujanix.truereadlink.ui.theme.Background
import com.sujanix.truereadlink.ui.theme.Border
import com.sujanix.truereadlink.ui.theme.ErrorBackground
import com.sujanix.truereadlink.ui.theme.Manrope
import com.sujanix.truereadlink.ui.theme.Surface
import com.sujanix.truereadlink.ui.theme.TextPrimary
import com.sujanix.truereadlink.ui.theme.TextSecondary
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sujanix.truereadlink.data.remote.Resource
import com.sujanix.truereadlink.data.remote.request.PastStatusRequest
import com.sujanix.truereadlink.ui.theme.AccentRust
import com.sujanix.truereadlink.ui.theme.AccentSoft
import com.sujanix.truereadlink.ui.theme.PrimaryCharcoal
import com.sujanix.truereadlink.ui.theme.Success
import com.sujanix.truereadlink.ui.theme.SuccessBackground
import com.sujanix.truereadlink.utils.SavedMeterImage
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatusScreen(

    viewModel: StatusViewModel,
    mlViewModel: MLExecutionViewModel,
    consumerNo: String,
    mr_id : String,
    onNext: () -> Unit = {},
    readings: List<String>,
    category: String,
    onSaveForLater: () -> Unit = {},
    onKwhClick: () -> Unit = {},
    onMdClick: () -> Unit = {},
    onPfClick: () -> Unit = {},
    onKvahClick: () -> Unit = {},
    onEkwhClick: () -> Unit = {},
    onEkvahClick: () -> Unit = {},
    onCaptureImage: () -> Unit = {},
    contractLoad : String,
) {

    val context = LocalContext.current
    val activity = context as MainActivity
    val fusedLocationClient = remember {
        LocationServices.getFusedLocationProviderClient(context)
    }
    activity.getSubdivisionFromRemoteConfig(mr_id)
    val settingsClient = remember {
        LocationServices.getSettingsClient(context)
    }
    var showRemarkField by rememberSaveable { mutableStateOf(false) }
    val locationSettingsLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) {
            fetchCurrentLocation(
                context = context,
                fusedLocationClient = fusedLocationClient,
                viewModel = viewModel
            )
        }
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {

        val observer = LifecycleEventObserver { _, event ->

            if (event == Lifecycle.Event.ON_RESUME) {

                val fineGranted =
                    ActivityCompat.checkSelfPermission(
                        context,
                        Manifest.permission.ACCESS_FINE_LOCATION
                    ) == PackageManager.PERMISSION_GRANTED

                val coarseGranted =
                    ActivityCompat.checkSelfPermission(
                        context,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    ) == PackageManager.PERMISSION_GRANTED

                if (fineGranted || coarseGranted) {

                    checkLocationSettings(
                        context = context,
                        settingsClient = settingsClient,
                        onSettingsDisabled = {
                            // Don't repeatedly launch settings automatically here.
                            Log.d(
                                "STATUS_LOCATION",
                                "Location settings disabled"
                            )
                        },
                        onSettingsEnabled = {
                            fetchCurrentLocation(
                                context = context,
                                fusedLocationClient = fusedLocationClient,
                                viewModel = viewModel
                            )
                        }
                    )
                }
            }
        }

        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
    val locationPermissionLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) { permissions ->

            val granted =
                permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                        permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true

            if (granted) {
                fusedLocationClient.lastLocation
                    .addOnSuccessListener { location ->

                        if (location != null) {
                            viewModel.setLocation(
                                location.latitude.toString(),
                                location.longitude.toString()
                            )

                            viewModel.setLocationFetched(true)
                        }
                    }
            }
        }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    var showAbnormalityDialog by remember {
        mutableStateOf(false)
    }
    var showSpecialReasonSheet by remember {
        mutableStateOf(false)
    }
    var showAllSpecialReasons by remember {
        mutableStateOf(false)
    }

    val isReadingPf =
        category == "NDS-II (D) (Upto 70 KW)" ||
                category == "IAS-I" ||
                category == "NDS-I (D)" ||
                category == "SS-I (D)"

    val isReadingMd =
        category == "DS-I (D)" ||
                category == "LTIS-I (D)" ||
                category == "LTIS-II (D)" ||
                category == "DS-II (D)" ||
                category == "DS-III (D)" ||
                category == "IAS-II (D)" ||
                category == "PWW (D)"

    val showMd =
        readings.contains("KW") ||
                readings.contains("KVA") ||
                isReadingMd

    val showPf =
        readings.contains("PF") ||
                isReadingPf

    val showEKWH =
        readings.contains("EKWH")

    val showEKVAH =
        readings.contains("EKVAH")

    val showKVAH =
        readings.contains("KVAH")
    val tempMeters by mlViewModel.tempGetMeter.observeAsState(emptyList())
    val savedSpecialStatuses = tempMeters.filter { meter ->
        meter.consumerNo == consumerNo &&
                meter.isKwhOrMD == "E" &&
                (meter.meterStatus == "Door Locked" || meter.meterStatus == "Meter Defective")
    }

    LaunchedEffect(tempMeters, consumerNo) {

        val currentConsumerData = tempMeters.filter {
            it.consumerNo == consumerNo
        }

        val kwhList = currentConsumerData.filter {
            it.isKwhOrMD == "KWH"
        }

        val kvahList = currentConsumerData.filter {
            it.isKwhOrMD == "KVAH"
        }

        val mdList = currentConsumerData.filter {
            it.isKwhOrMD == "MD"
        }

        val eKwhList = currentConsumerData.filter {
            it.isKwhOrMD == "EKWH"
        }

        val eKvahList = currentConsumerData.filter {
            it.isKwhOrMD == "EKVAH"
        }

        val pfList = currentConsumerData.filter {
            it.isKwhOrMD == "PF"
        }

        // The temporary Room row is the source of truth when this consumer is reopened.
        // Restore the special status and its saved photo/reason without launching the camera.
        val savedSpecialStatus = currentConsumerData.lastOrNull {
            it.isKwhOrMD == "E" &&
                    (it.meterStatus == "Door Locked" || it.meterStatus == "Meter Defective")
        }
        if (savedSpecialStatus != null) {
            viewModel.setEverythingOk(false)
            viewModel.setStatus(savedSpecialStatus.meterStatus)
            viewModel.setImageUri(
                SavedMeterImage.resolve(context, savedSpecialStatus.imageKwhOrMd)
            )
            viewModel.setAbnormalities(savedSpecialStatus.abnormalities)
            viewModel.setRemark(savedSpecialStatus.remark)
            viewModel.setCameraOpen(false)
        }

        val kwhCompleted = kwhList.isNotEmpty()

        // Other parameters are required only when requested
        val mdCompleted =
            !showMd || mdList.isNotEmpty()

        val pfCompleted =
            !showPf || pfList.isNotEmpty()

        val kvahCompleted =
            !showKVAH || kvahList.isNotEmpty()

        val eKwhCompleted =
            !showEKWH || eKwhList.isNotEmpty()

        val eKvahCompleted =
            !showEKVAH || eKvahList.isNotEmpty()

        // NEXT is enabled only when ALL required parameters are captured
        val allParametersCompleted =
            kwhCompleted &&
                    mdCompleted &&
                    pfCompleted &&
                    kvahCompleted &&
                    eKwhCompleted &&
                    eKvahCompleted

        viewModel.setHasKwh(kwhCompleted)
        viewModel.setHasMd(mdCompleted)
        viewModel.setHasPf(pfCompleted)
        viewModel.setHasKvah(kvahCompleted)
        viewModel.setHasEkwh(eKwhCompleted)
        viewModel.setHasEkvah(eKvahCompleted)

        viewModel.setClick(allParametersCompleted)

        viewModel.setDataPresent(
            kwhList.isNotEmpty() ||
                    mdList.isNotEmpty() ||
                    if (!isReadingPf) pfList.isNotEmpty() else false
        )


    }

    LaunchedEffect(Unit) {

        val fineGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        val coarseGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (fineGranted || coarseGranted) {

            fusedLocationClient.lastLocation
                .addOnSuccessListener { location ->

                    if (location != null) {
                        viewModel.setLocation(
                            location.latitude.toString(),
                            location.longitude.toString()
                        )

                        viewModel.setLocationFetched(true)
                    }
                }

        } else {

            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    LaunchedEffect(Unit) {

        val fineGranted =
            ActivityCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED

        val coarseGranted =
            ActivityCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED

        if (fineGranted || coarseGranted) {

            checkLocationSettings(
                context = context,
                settingsClient = settingsClient,

                onSettingsDisabled = {
                    locationSettingsLauncher.launch(
                        Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                    )
                },

                onSettingsEnabled = {
                    fetchCurrentLocation(
                        context = context,
                        fusedLocationClient = fusedLocationClient,
                        viewModel = viewModel
                    )
                }
            )

        } else {

            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    LaunchedEffect(
        showMd,
        showPf,
        showEKWH,
        showEKVAH,
        showKVAH
    ) {
        viewModel.setShowMd(showMd)
        viewModel.setShowPf(showPf)
        viewModel.setShowEkwh(showEKWH)
        viewModel.setShowEkvah(showEKVAH)
        viewModel.setShowKvah(showKVAH)
    }

    val pastStatusResponse by mlViewModel.pastStatusResponse.observeAsState()
    LaunchedEffect(consumerNo) {
        mlViewModel.checkPastBillingStatus(
            PastStatusRequest(consumerNo)
        )
    }
    LaunchedEffect(pastStatusResponse) {

        when (val response = pastStatusResponse) {


            is Resource.Success -> {
                val previousStatus =
                    if (response.value.status == "Passed") {
                        "Passed"
                    } else {
                        "Failed"
                    }

                viewModel.setPreviousStatus(consumerNo, previousStatus)
            }

            else -> Unit
        }
    }

    fun saveStatusReading(selectedReason: String? = null) {

        val currentState = if (selectedReason == null) {
            uiState
        } else {
            uiState.copy(abnormalities = selectedReason)
        }

        if (currentState.status != "Ok") {

            if (currentState.imageUri == null) {
                Toast.makeText(
                    context,
                    "Please capture meter image",
                    Toast.LENGTH_SHORT
                ).show()
                return
            }

            if (currentState.abnormalities.isBlank()) {
                Toast.makeText(
                    context,
                    "Please select abnormality",
                    Toast.LENGTH_SHORT
                ).show()
                return
            }
        }

        val meter = Meter(
            meterStatus = currentState.status,
            abnormalities = currentState.abnormalities,
            remark = currentState.remark,
            imageKwhOrMd = currentState.imageUri.toString(),
            consumerNo = consumerNo,
            isKwhOrMD = "E"
        )

        // Offline special statuses are written by StatusRoute's awaited Save For Later
        // action so an un-awaited competing insert cannot replace that durable row.
        if (!(currentState.isSpecialStatus && currentState.isOfflineMode)) {
            mlViewModel.tempMeterInsert(meter)
        }

        onNext()
    }
    Scaffold(
        topBar = {
            Surface(
                color = Color(0xFFF8F7F3),
                shadowElevation = 2.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = 16.dp,
                            end = 16.dp,
                            top = 10.dp,
                            bottom = 10.dp
                        )
                ) {

                    Text(
                        text = "Sujanix",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF17212B)
                    )

                    Spacer(modifier = Modifier.height(2.dp))

                    Text(
                        text = "ID $mr_id · Meter $consumerNo",
                        fontSize = 11.sp,
                        color = Color(0xFF777777)
                    )
                }
            }
        }
    ) { innerPadding ->

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Background)
                .verticalScroll(rememberScrollState())
                .padding(innerPadding)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {

            Text(
                text = "Meter Status:",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(4.dp))

            /*
         * Reading rows
         */
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            )
            {

                StatusInfoChip(
                    text = category,
                    icon = "⌂",
                    modifier = Modifier.weight(1f)
                )

                StatusInfoChip(
                    text = "$contractLoad kW",
                    icon = "ϟ",
                    modifier = Modifier.weight(1f)
                )

                StatusInfoChip(
                    text = if (uiState.previousStatus == "Passed") {
                        "Last visit passed"
                    } else {
                        "Last visit failed"
                    },
                    icon = "!",
                    isError = uiState.previousStatus != "Passed",
                    modifier = Modifier.weight(1.4f)
                )
            }

            //
//            Meter Status
//
            Text(
                text = "Meter status",
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary,
                modifier = Modifier.padding(top = 4.dp)
            )

            MeterStatusSelector(
                selectedStatus = uiState.status,
                enabled = true,
                onStatusSelected = { selected ->

                    when (selected) {
                        "Ok" -> {
                            viewModel.setCameraOpen(false)
                            showSpecialReasonSheet = false
                            viewModel.setImageUri(null)
                            viewModel.setEverythingOk(true)
                        }

                        "Door Locked" -> {
                            viewModel.setEverythingOk(false)
                            viewModel.setStatus("Door Locked")
                            val saved = savedSpecialStatuses.lastOrNull {
                                it.meterStatus == "Door Locked"
                            }
                            val savedImage = saved?.let {
                                SavedMeterImage.resolve(context, it.imageKwhOrMd)
                            }
                            if (saved != null && savedImage != null && saved.abnormalities.isNotBlank()) {
                                viewModel.setImageUri(savedImage)
                                viewModel.setAbnormalities(saved.abnormalities)
                                viewModel.setRemark(saved.remark)
                                viewModel.setCameraOpen(false)
                                showSpecialReasonSheet = false
                            } else {
                                viewModel.setImageUri(null)
                                viewModel.setAbnormalities(saved?.abnormalities.orEmpty())
                                viewModel.setRemark(saved?.remark.orEmpty())
                                showAllSpecialReasons = false
                                showSpecialReasonSheet = false
                                viewModel.setCameraOpen(true)
                            }
                        }

                        "Meter Defective" -> {
                            viewModel.setEverythingOk(false)
                            viewModel.setStatus("Meter Defective")
                            val saved = savedSpecialStatuses.lastOrNull {
                                it.meterStatus == "Meter Defective"
                            }
                            val savedImage = saved?.let {
                                SavedMeterImage.resolve(context, it.imageKwhOrMd)
                            }
                            if (saved != null && savedImage != null && saved.abnormalities.isNotBlank()) {
                                viewModel.setImageUri(savedImage)
                                viewModel.setAbnormalities(saved.abnormalities)
                                viewModel.setRemark(saved.remark)
                                viewModel.setCameraOpen(false)
                                showSpecialReasonSheet = false
                            } else {
                                viewModel.setImageUri(null)
                                viewModel.setAbnormalities(saved?.abnormalities.orEmpty())
                                viewModel.setRemark(saved?.remark.orEmpty())
                                showAllSpecialReasons = false
                                showSpecialReasonSheet = false
                                viewModel.setCameraOpen(true)
                            }
                        }
                    }
                }
            )


            val captureCount = listOf(
                uiState.showMd,
                uiState.showPf,
                uiState.showKvah,
                uiState.showEkwh,
                uiState.showEkvah
            ).count { it }

            if (uiState.isSpecialStatus) {
                Text(
                    text = "Readings",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary,
                    modifier = Modifier.padding(top = 4.dp)
                )

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = Color(0xFFF0EFEC)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .background(
                                    color = Color(0xFFF8F8F7),
                                    shape = RoundedCornerShape(8.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "⊘",
                                color = TextSecondary,
                                fontSize = 17.sp
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column {
                            Text(
                                text = "No readings needed",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = "Meter not accessible on this visit",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }

                uiState.imageUri?.let { savedImage ->
                    AsyncImage(
                        model = savedImage,
                        contentDescription = "Saved ${uiState.status.lowercase()} photo",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .clip(RoundedCornerShape(12.dp)),
                        contentScale = ContentScale.Crop
                    )
                }

                if (uiState.abnormalities.isNotBlank()) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFF8F7F3))
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = "Reason",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary
                            )
                            Text(
                                text = uiState.abnormalities,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary
                            )
                        }
                    }
                }
            } else {
                // ---------------------------------------------------------
                // READING CARDS
                // ---------------------------------------------------------

                StatusReadingCard(
                    icon = "ϟ",
                    title = "kWh",
                    subtitle = "Energy · required",
                    completed = uiState.hasKwh,
                    enabled = true,
                    onClick = onKwhClick
                )


            // ---------------------------------------------------------
            // MD
            // ---------------------------------------------------------

            if (uiState.showMd) {
                StatusReadingCard(
                    icon = "◴",
                    title = "Maximum demand",
                    subtitle = "kW · required",
                    completed = uiState.hasMd,
                    enabled = uiState.showMd && uiState.isClickable,
                    onClick = onMdClick
                )
            }

            // ---------------------------------------------------------
            // PF
            // ---------------------------------------------------------

            if (uiState.showPf) {
                StatusReadingCard(
                    icon = "ƒx",
                    title = "Power factor",
                    subtitle = "Required",
                    completed = uiState.hasPf,
                    enabled = uiState.showPf && uiState.isClickable,
                    onClick = onPfClick
                )
            }

            // ---------------------------------------------------------
            // KVAH
            // ---------------------------------------------------------

            if (uiState.showKvah) {
                StatusReadingCard(
                    icon = "ϟ",
                    title = "kVAh",
                    subtitle = "Energy · required",
                    completed = uiState.hasKvah,
                    enabled = uiState.showKvah && uiState.isClickable,
                    onClick = onKvahClick
                )
            }

            // ---------------------------------------------------------
            // E-KWH
            // ---------------------------------------------------------

            if (uiState.showEkwh) {
                StatusReadingCard(
                    icon = "ϟ",
                    title = "E-kWh",
                    subtitle = "Energy · required",
                    completed = uiState.hasEkwh,
                    enabled = uiState.isClick,
                    onClick = onEkwhClick
                )
            }

            // ---------------------------------------------------------
            // E-KVAH
            // ---------------------------------------------------------

            if (uiState.showEkvah) {
                StatusReadingCard(
                    icon = "ϟ",
                    title = "E-kVAh",
                    subtitle = "Energy · required",
                    completed = uiState.hasEkvah,
                    enabled = uiState.isClick,
                    onClick = onEkvahClick
                )
            }
            }

            // ---------------------------------------------------------
            // ABNORMALITY
            // ---------------------------------------------------------

            if (uiState.showAbnormalities && !uiState.isSpecialStatus) {

                OutlinedButton(
                    onClick = {
                        showAbnormalityDialog = true
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Warning,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    Text(
                        text = if (uiState.abnormalities.isBlank()) {
                            "Add abnormality"
                        } else {
                            uiState.abnormalities
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            // ---------------------------------------------------------
            // REMARK
            // ---------------------------------------------------------

//            if (!showRemarkField) {
//
//                OutlinedButton(
//                    onClick = {
//                        showRemarkField = true
//                    },
//                    modifier = Modifier.wrapContentWidth(),
//                    shape = RoundedCornerShape(8.dp)
//                ) {
//                    Icon(
//                        imageVector = Icons.Outlined.Edit,
//                        contentDescription = null,
//                        modifier = Modifier.size(20.dp)
//                    )
//
//                    Spacer(modifier = Modifier.width(6.dp))
//
//                    Text(
//                        text = "Add remarks",
//                        style = MaterialTheme.typography.bodyMedium
//                    )
//                }
//
//            } else {
//
//                OutlinedTextField(
//                    value = uiState.remark,
//                    onValueChange = {
//                        viewModel.setRemark(it)
//                    },
//                    modifier = Modifier.fillMaxWidth(),
//                    placeholder = {
//                        Text("Enter remarks")
//                    },
//                    singleLine = false,
//                    minLines = 2,
//                    maxLines = 4,
//                    shape = RoundedCornerShape(10.dp)
//                )
//            }

            if (uiState.showSaveForLater) {

                SecondaryTrueReadButton(
                    text = "SAVE FOR LATER",
                    onClick = onSaveForLater,
                    enabled = if (uiState.isSpecialStatus) {
                        uiState.imageUri != null && uiState.abnormalities.isNotBlank()
                    } else {
                        uiState.hasKwh &&
                                uiState.hasMd &&
                                uiState.hasPf &&
                                uiState.hasEkwh &&
                                uiState.hasEkvah &&
                                uiState.hasKvah
                    }
                )
            }

            if (!uiState.isOfflineMode) {

                Button(
                    onClick = {
                        saveStatusReading()
                    },
                    enabled = if (uiState.isSpecialStatus) {
                        uiState.imageUri != null && uiState.abnormalities.isNotBlank()
                    } else {
                        uiState.isClick
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(13.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PrimaryCharcoal,
                        contentColor = Color.White
                    )
                ) {
                    Text(
                        text = "NEXT",
                        fontFamily = Manrope,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

        }}

    if (uiState.isCameraOpen) {
        KwhCameraBottomSheet(
            onImageCaptured = { photoFile ->
                viewModel.setImageUri(Uri.fromFile(photoFile))
                viewModel.setCameraOpen(false)
                showSpecialReasonSheet = true
            },
            onDismiss = {
                viewModel.setCameraOpen(false)
            },
            title = if (uiState.status == "Door Locked") "Door locked" else "Meter defective",
            subtitle = if (uiState.status == "Door Locked") {
                "Photo of the premises"
            } else {
                "Photo of the meter"
            },
            instruction = if (uiState.status == "Door Locked") {
                "Show the locked door or gate"
            } else {
                "Show the defective meter"
            },
            showReadingProgress = false,
            showAutoCaptureMessage = false
        )
    }

    if (showSpecialReasonSheet) {
        val allReasons = remember(viewModel) { viewModel.getAbnormalities() }
        val quickReasonNames = if (uiState.status == "Door Locked") {
            listOf("Inside the Premises", "On Height", "Refused Reading", "Untraceable")
        } else {
            listOf("Dirty", "Broken", "Broken Seal", "Faulty")
        }
        val quickReasons = allReasons.filter { it.title in quickReasonNames }
        val doorLockedReason = StatusAbnormality(
            category = "Consumer",
            title = "Door locked",
            postContent = "Door Locked",
            id = -1
        )
        val shownReasons = if (showAllSpecialReasons) {
            if (uiState.status == "Door Locked") listOf(doorLockedReason) + allReasons else allReasons
        } else {
            if (uiState.status == "Door Locked") listOf(doorLockedReason) + quickReasons else quickReasons
        }

        ModalBottomSheet(
            onDismissRequest = { showSpecialReasonSheet = false },
            containerColor = Color(0xFFFBFAF8)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Why can’t you read the meter?",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Tap one to continue",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )

                shownReasons.chunked(2).forEach { rowReasons ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowReasons.forEach { reason ->
                            OutlinedButton(
                                onClick = {
                                    viewModel.selectAbnormality(reason.id, reason.postContent)
                                    showSpecialReasonSheet = false
                                    saveStatusReading(reason.postContent)
                                },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 8.dp)
                            ) {
                                Text(reason.title, maxLines = 1)
                            }
                        }
                        if (rowReasons.size == 1) Spacer(modifier = Modifier.weight(1f))
                    }
                }

                TextButton(
                    onClick = { showAllSpecialReasons = !showAllSpecialReasons }
                ) {
                    Text(if (showAllSpecialReasons) "⌄ Show fewer reasons" else "⌄ All 15 reasons")
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.CameraAlt,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = TextSecondary
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Photo saved. No readings are needed for this visit.",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
            }
        }
    }
}



private fun checkLocationSettings(
    context: Context,
    settingsClient: SettingsClient,
    onSettingsDisabled: () -> Unit,
    onSettingsEnabled: () -> Unit
) {

    val locationRequest = LocationRequest.Builder(
        com.google.android.gms.location.Priority.PRIORITY_HIGH_ACCURACY,
        10000L
    ).build()

    val locationSettingsRequest =
        LocationSettingsRequest.Builder()
            .addLocationRequest(locationRequest)
            .setAlwaysShow(true)
            .build()

    settingsClient
        .checkLocationSettings(locationSettingsRequest)
        .addOnSuccessListener {
            onSettingsEnabled()
        }
        .addOnFailureListener {
            onSettingsDisabled()
        }
}

private fun fetchCurrentLocation(
    context: Context,
    fusedLocationClient: com.google.android.gms.location.FusedLocationProviderClient,
    viewModel: StatusViewModel
) {

    val fineGranted =
        ActivityCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

    val coarseGranted =
        ActivityCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

    if (!fineGranted && !coarseGranted) {
        return
    }

    fusedLocationClient.lastLocation
        .addOnSuccessListener { location ->

            if (location != null) {

                viewModel.setLocation(
                    location.latitude.toString(),
                    location.longitude.toString()
                )

                viewModel.setLocationFetched(true)

                Log.d(
                    "STATUS_LOCATION",
                    "Location: ${location.latitude}, ${location.longitude}"
                )

            } else {

                viewModel.setLocationFetched(false)

                Log.d(
                    "STATUS_LOCATION",
                    "Last location is null"
                )
            }
        }
        .addOnFailureListener { exception ->

            viewModel.setLocationFetched(false)

            Log.e(
                "STATUS_LOCATION",
                "Failed to get location",
                exception
            )
        }
}

@Composable
fun StatusOption(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxHeight()
            .background(
                color = if (selected) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    Color.Transparent
                }
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            fontSize = 11.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun StatusReadingRow(
    title: String,
    completed: Boolean,
    onClick: () -> Unit,
    enabled: Boolean
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {

                val strokeWidth = 1.dp.toPx()

                drawRoundRect(
                    color = Color(0xFFFF7043),
                    style = Stroke(
                        width = strokeWidth,
                        pathEffect = PathEffect.dashPathEffect(
                            floatArrayOf(6.dp.toPx(), 4.dp.toPx()),
                            0f
                        )
                    ),
                    cornerRadius = CornerRadius(4.dp.toPx())
                )
            }
            .clickable(enabled = enabled) {
                onClick()
            },
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (completed) {
                Color(0xFFE8F5E9)
            } else {
                Color.White
            }
        )

    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {

            Text(
                text = title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium
            )

            Text(
                text = if (completed) "Completed" else "Pending",
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }

}

@Composable
private fun StatusInfoChip(
    text: String,
    icon: String,
    modifier: Modifier = Modifier,
    isError: Boolean = false
) {
    val errorColor = Color(0xFFD32F2F)
    val normalTextColor = Color(0xFF252525)
    val secondaryTextColor = Color(0xFF777777)
    val normalBackground = Color.White
    val errorBackground = Color(0xFFFFEBEE)
    val normalBorder = Color(0xFFE0E0E0)

    Surface(
        modifier = modifier.height(32.dp),
        shape = RoundedCornerShape(8.dp),
        color = if (isError) {
            errorBackground
        } else {
            normalBackground
        },
        border = BorderStroke(
            1.dp,
            if (isError) {
                errorColor.copy(alpha = 0.15f)
            } else {
                normalBorder
            }
        )
    ) {

        Row(
            modifier = Modifier.padding(horizontal = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {

            Text(
                text = icon,
                fontSize = 14.sp,
                color = if (isError) {
                    errorColor
                } else {
                    secondaryTextColor
                }
            )

            Spacer(modifier = Modifier.width(5.dp))

            Text(
                text = text,
                fontFamily = Manrope,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (isError) {
                    errorColor
                } else {
                    normalTextColor
                },
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SecondaryTrueReadButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean
) {
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(13.dp),
        modifier = Modifier.height(50.dp),
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = AccentSoft,
            contentColor = AccentRust
        )
    ) {
        Text(
            text = text,
            fontFamily = Manrope,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp
        )
    }
}

@Composable
private fun StatusReadingCard(
    icon: String,
    title: String,
    subtitle: String,
    completed: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(60.dp)
            .clickable(
                enabled = enabled,
                onClick = onClick
            ),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = Surface
        ),
        border = BorderStroke(
            width = 1.5.dp,
            color = Border
        )
    ) {

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {

            Box(
                modifier = Modifier
                    .size(34.dp)
                    .background(
                        color = if (completed) {
                            SuccessBackground
                        } else {
                            Background
                        },
                        shape = RoundedCornerShape(9.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {

                Text(
                    text = if (completed) "✓" else icon,
                    color = if (completed) {
                        Success
                    } else {
                        TextSecondary
                    },
                    fontFamily = Manrope,
                    fontWeight = FontWeight.Medium,
                    fontSize = 18.sp
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(
                modifier = Modifier.weight(1f)
            ) {

                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary
                )

                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }

            Icon(
                imageVector = Icons.Outlined.CameraAlt,
                contentDescription = "Capture $title",
                tint = TextSecondary,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun MeterStatusSelector(
    selectedStatus: String,
    enabled: Boolean,
    onStatusSelected: (String) -> Unit
) {
    val statuses = listOf(
        Triple("Ok", "✓", "OK"),
        Triple("Door Locked", "♧", "Door locked"),
        Triple("Meter Defective", "⌕", "Defective")
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .background(
                color = Color(0xFFEDEBE8),
                shape = RoundedCornerShape(12.dp)
            )
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {

        statuses.forEach { (value, icon, label) ->

            val selected = selectedStatus == value

            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .clip(RoundedCornerShape(9.dp))
                    .background(
                        if (selected) {
                            PrimaryCharcoal
                        } else {
                            Color.Transparent
                        }
                    )
                    .clickable(
                        enabled = enabled,
                        onClick = {
                            onStatusSelected(value)
                        }
                    )
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {

                Text(
                    text = icon,
                    color = if (selected) {
                        Color.White
                    } else {
                        TextSecondary
                    },
                    fontSize = 17.sp
                )

                Spacer(modifier = Modifier.width(5.dp))

                Text(
                    text = label,
                    fontFamily = Manrope,
                    fontWeight = if (selected) {
                        FontWeight.Bold
                    } else {
                        FontWeight.Normal
                    },
                    fontSize = 13.sp,
                    color = if (selected) {
                        Color.White
                    } else {
                        TextPrimary
                    }
                )
            }
        }
    }
}
@Composable
private fun StatusAbnormalityDialog(
    abnormalities: List<StatusAbnormality>,
    selectedAbnormality: String,
    onDismiss: () -> Unit,
    onSelect: (StatusAbnormality) -> Unit
) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Select Abnormality")
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {

                abnormalities.forEach { abnormality ->

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelect(abnormality)
                            }
                            .padding(
                                vertical = 12.dp,
                                horizontal = 8.dp
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {

                        Column(
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = abnormality.title,
                                fontWeight = FontWeight.Medium
                            )

                            Text(
                                text = abnormality.category,
                                fontSize = 12.sp
                            )
                        }

                        if (abnormality.postContent == selectedAbnormality) {
                            Text("✓")
                        }
                    }
                }
            }
        },
        confirmButton = {}
    )
}
