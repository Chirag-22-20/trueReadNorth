package com.sujanix.truereadlink.ui.screens

import android.content.Context
import android.net.ConnectivityManager
import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.sujanix.truereadlink.ui.viewmodel.KwhViewModel
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import com.sujanix.truereadlink.R
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import com.sujanix.truereadlink.data.local.entity.Meter
import com.sujanix.truereadlink.data.remote.Resource
import com.sujanix.truereadlink.data.remote.request.PastStatusRequest
import com.sujanix.truereadlink.ui.activity.MainActivity
import com.sujanix.truereadlink.ui.kwh.KwhCaptureProcessor
import com.sujanix.truereadlink.ui.viewmodel.MLExecutionViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KwhScreen(
    navController: NavController,
    viewModel: KwhViewModel = hiltViewModel(),
    consumerNo: String,
    category : String,
    contractLoad : String,
    readings : List<String>

) {
    val context = LocalContext.current
    var captureGeneration by rememberSaveable { mutableStateOf(0) }
    val mlViewModel: MLExecutionViewModel = hiltViewModel()
    val tempMeterList by mlViewModel.tempGetMeter.observeAsState()
    val activity = context as MainActivity
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(uiState.meterType) {
        if (uiState.meterType.isNotBlank()) {
            context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
                .edit().putString("meter_type", uiState.meterType).apply()
        }
    }
    var isEditMode by rememberSaveable {
        mutableStateOf(false)
    }

    LaunchedEffect(tempMeterList, consumerNo) {

        val currentConsumerData = tempMeterList
            ?.filter { it.consumerNo == consumerNo }

        val kwhMeter = currentConsumerData
            ?.filter { it.isKwhOrMD == "KWH" }
            ?.lastOrNull()

        if (kwhMeter != null) {

            Log.d("KWH_TEMP", "Restoring KWH meter: $kwhMeter")

            viewModel.restoreTempKwh(kwhMeter)

            // A saved temporary reading is already the chosen result; do not OCR it again.
            viewModel.closeCamera()
        }
        else{
            Log.d(
                "KWH_TEMP",
                "No KWH temp data found - opening camera"
            )

            viewModel.openCamera()
        }
    }


    fun saveKwhReading() {

        val connectivityManager =
            context.getSystemService(Context.CONNECTIVITY_SERVICE)
                    as ConnectivityManager

        val isOffline =
            connectivityManager.activeNetwork == null ||
                    connectivityManager.getNetworkCapabilities(
                        connectivityManager.activeNetwork
                    ) == null

        viewModel.setOfflineMode(isOffline)

        val uiState = viewModel.uiState.value

        // Final reading:
        // If user entered manual reading, use that.
        // Otherwise use OCR reading.
        val finalReading = if(uiState.manualReading.isNotEmpty()){
            uiState.manualReading
        }
        else{
            uiState.reading
        }

        // Don't proceed if no valid reading
        if (uiState.reading.isBlank() || uiState.reading == "Not Found") {
            Toast.makeText(
                context,
                "Meter Not Found",
                Toast.LENGTH_LONG
            ).show()

            return
        }

        // Image is required
        val imageUri = uiState.imageUri

        if (imageUri == null) {
            Toast.makeText(
                context,
                context.getString(R.string.meter_image_to_proceed),
                Toast.LENGTH_LONG
            ).show()

            return
        }

        val kwhStatus = if (uiState.isOcrAccepted) {
            "Passed"
        } else {
            "Failed"
        }

        val jpegFile = File(uiState.imageFilePath)

        Log.d("KWH_IMAGE", "========== BEFORE DB INSERT ==========")
        Log.d("KWH_IMAGE", "Path: ${jpegFile.absolutePath}")
        Log.d("KWH_IMAGE", "Exists: ${jpegFile.exists()}")
        Log.d("KWH_IMAGE", "Size: ${jpegFile.length()}")

        val meter = Meter(
            meterStatus = uiState.meterStatus,
            imageKwhOrMd = uiState.imageFilePath,
            evOk = "",
            readingKwh = uiState.reading,
            kwhStatus = kwhStatus,
            exceptions = uiState.exception,
            manual = finalReading,
            isKwhOrMD = "KWH",
            remark = if (uiState.isApiReading) {
                "API Reading"
            } else if (uiState.isEngineReading) {
                "Local Reading"
            } else {
                ""
            },
            abnormalities = uiState.exception,
            isSpoof = uiState.spoofDetected,
            isOflineMode = uiState.isOfflineMode,
            consumerNo = consumerNo
        )

        // EXISTING DATABASE SAVE FUNCTION
        mlViewModel.tempMeterInsert(meter)

        val jpeg = File(uiState.imageFilePath)

        Log.d("KWH_IMAGE", "========== AFTER DB INSERT ==========")
        Log.d("KWH_IMAGE", "Path: ${jpeg.absolutePath}")
        Log.d("KWH_IMAGE", "Exists: ${jpeg.exists()}")
        Log.d("KWH_IMAGE", "Size: ${jpeg.length()}")

        Log.d(
            "KWH_SAVE",
            "KWH Meter inserted: $meter"
        )
    }
    val pastStatusResponse by mlViewModel.pastStatusResponse.observeAsState()
    LaunchedEffect(consumerNo) {
        mlViewModel.checkPastBillingStatus(
            PastStatusRequest(consumerNo)
        )
    }
    LaunchedEffect(pastStatusResponse) {

        when (val response = pastStatusResponse) {
            is Resource.Loading -> {
                // Past-reading lookup must not control the OCR progress indicator.
            }
            is Resource.Success -> {
                val previousStatus =
                    if (response.value.status == "Passed") {
                        "Passed"
                    } else {
                        "Failed"
                    }

                if (previousStatus == "Passed"){
                    viewModel.setOcrAccepted(true)
                }
                else{
                    viewModel.setOcrAccepted(false)
                }

                viewModel.setPreviousStatus(previousStatus)
            }
            is Resource.Failure-> {
                viewModel.setOcrAccepted(false)
            }

            else -> Unit
        }
    }

    fun handleAnalogMeter() {
        val prefs = context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        val kvahReading = if (uiState.manualReading.isNotEmpty()) {
            uiState.manualReading
        } else {
            uiState.reading
        }
        prefs.edit().putString("KWH_Reading", kvahReading).commit()

        if (uiState.meterType == "analog") {

            if (readings.contains("KVAH")) {

                context.getSharedPreferences(
                    "app_prefs",
                    Context.MODE_PRIVATE
                ).edit()
                    .putString("meter_kvah", "KVAHNOT")
                    .commit()

                val meter = Meter(
                    meterStatus = "",
                    imageKwhOrMd = "",
                    evOk = "",
                    readingKwh = kvahReading,
                    kwhStatus = "",
                    exceptions = "",
                    manual = kvahReading,
                    isKwhOrMD = "KVAH",
                    remark = "",
                    abnormalities = "",
                    isSpoof = uiState.spoofDetected,
                    isOflineMode = false,
                    consumerNo = consumerNo
                )

                mlViewModel.tempMeterInsert(meter)
            }

            if (readings.contains("KVA")) {

                context.getSharedPreferences(
                    "app_prefs",
                    Context.MODE_PRIVATE
                ).edit()
                    .putString("meter_kva_cal", "KVANOT")
                    .commit()

                val meter = Meter(
                    meterStatus = "",
                    imageKwhOrMd = "",
                    evOk = "",
                    readingKwh = contractLoad,
                    kwhStatus = "",
                    exceptions = "",
                    manual = contractLoad,
                    isKwhOrMD = "MD",
                    remark = "",
                    abnormalities = "",
                    isSpoof = uiState.spoofDetected,
                    isOflineMode = false,
                    consumerNo = consumerNo
                )

                mlViewModel.tempMeterInsert(meter)
            }

            if (readings.contains("KW")) {

                context.getSharedPreferences(
                    "app_prefs",
                    Context.MODE_PRIVATE
                ).edit()
                    .putString("meter_kva_cal", "KVANOT")
                    .commit()

                val meter = Meter(
                    meterStatus = "",
                    imageKwhOrMd = "",
                    evOk = "",
                    readingKwh = contractLoad,
                    kwhStatus = "",
                    exceptions = "",
                    manual = contractLoad,
                    isKwhOrMD = "MD",
                    remark = "",
                    abnormalities = "",
                    isSpoof = uiState.spoofDetected,
                    isOflineMode = false,
                    consumerNo = consumerNo
                )

                mlViewModel.tempMeterInsert(meter)
            }

            if (readings.contains("PF")) {

                context.getSharedPreferences(
                    "app_prefs",
                    Context.MODE_PRIVATE
                ).edit()
                    .putString("meter_pf", "PFNOT")
                    .commit()

                val meter = Meter(
                    meterStatus = "",
                    imageKwhOrMd = "",
                    evOk = "",
                    readingKwh = "0.9",
                    kwhStatus = "",
                    exceptions = "",
                    manual = "0.9",
                    isKwhOrMD = "PF",
                    remark = "",
                    abnormalities = "",
                    isSpoof = uiState.spoofDetected,
                    isOflineMode = false,
                    consumerNo = consumerNo
                )

                mlViewModel.tempMeterInsert(meter)
            }
        }
    }


    Scaffold(
        containerColor = Color(0xFFF8F7F3),
        bottomBar = {
            Surface(
                color = Color(0xFFF8F7F3),
                shadowElevation = 8.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = 16.dp,
                            end = 16.dp,
                            top = 10.dp,
                            bottom = 16.dp
                        ),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {

                    // EDIT
                    Button(
                        onClick = {
//                            viewModel.setOcrAccepted(false)
                            isEditMode = true
                        },
                        enabled =   uiState.attempts >= 3 &&
                                !uiState.isOcrAccepted &&
                                !uiState.isOfflineMode,
                        modifier = Modifier
                            .weight(0.4f)
                            .height(48.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFF8E6DD),
                            contentColor = Color(0xFFB85C2C)
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = "Edit",
                            modifier = Modifier.size(18.dp)
                        )

                        Spacer(modifier = Modifier.width(6.dp))

                        Text(
                            text = "Edit",
                            fontWeight = FontWeight.Medium
                        )
                    }

                    // CONFIRM & NEXT
                    Button(
                        onClick = {
                            saveKwhReading()
                            handleAnalogMeter()
                            navController.popBackStack()
                        },
                        enabled = uiState.isNextEnabled,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF62625F),
                            contentColor = Color.White,
                            disabledContainerColor = Color(0xFFBDBDBD),
                            disabledContentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = "Confirm",
                            modifier = Modifier.size(18.dp)
                        )

                        Spacer(modifier = Modifier.width(6.dp))

                        Text(
                            text = "Confirm & next",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    ) { innerPadding ->


        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
            ) {

                // ---------------------------------------------------------
                // TOP BAR
                // ---------------------------------------------------------

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                )
                {

                    IconButton(
                        onClick = {
                            navController.popBackStack()
                        },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Text(
                            text = "×",
                            fontSize = 26.sp,
                            color = Color(0xFF37474F)
                        )
                    }

                    Text(
                        text = "kWh",
                        modifier = Modifier.weight(1f),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF17212B)
                    )

                    Text(
                        text = "1 of 3",
                        fontSize = 11.sp,
                        color = Color(0xFF555555)
                    )
                }

                // ---------------------------------------------------------
                // PROGRESS
                // ---------------------------------------------------------

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = 2.dp,
                            end = 2.dp,
                            top = 2.dp,
                            bottom = 14.dp
                        )
                        .height(4.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xFFE4E1DC))
                )
                {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.33f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(0xFFC65C27))
                    )
                }

                // ---------------------------------------------------------
                // METER IMAGE
                // ---------------------------------------------------------

                if (uiState.imageUri != null) {

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .clip(RoundedCornerShape(14.dp))
                    ) {

                        AsyncImage(
                            model = uiState.imageUri,
                            contentDescription = "Meter image",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )

                        Button(
                            onClick = {
                                viewModel.openCamera()
                            },
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(8.dp)
                                .height(36.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFFFF3EC),
                                contentColor = Color(0xFFB85C2C)
                            ),
                            shape = RoundedCornerShape(9.dp),
                            contentPadding = PaddingValues(
                                horizontal = 12.dp
                            )
                        ) {

                            Text(
                                text = "↻",
                                fontSize = 17.sp
                            )

                            Spacer(modifier = Modifier.width(4.dp))

                            Text(
                                text = "Retake",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                } else {

                    // This normally won't be visible because camera opens
                    // automatically, but keep it as a fallback.

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(125.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFFE8E6E1))
                            .clickable {
                                viewModel.openCamera()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Capture meter image",
                            color = Color(0xFF777777)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // ---------------------------------------------------------
                // OCR CARD
                // ---------------------------------------------------------

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White,
                    border = BorderStroke(
                        1.dp,
                        Color(0xFFE4E1DC)
                    )
                )
                {

                    Column(
                        modifier = Modifier.padding(12.dp)
                    )
                    {

                        Text(
                            text = "OCR READING · ${uiState.paramValue}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 0.8.sp,
                            color = Color(0xFF555555)
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        if (uiState.reading.equals("Not Found", ignoreCase = true)) {

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(76.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFFFFF1F1))
                                    .border(
                                        width = 1.dp,
                                        color = Color(0xFFE5A5A5),
                                        shape = RoundedCornerShape(10.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Not Found",
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Color(0xFFC62828)
                                )
                            }

                        } else {

                            if (isEditMode) {

                                uiState.manualReading = uiState.reading
                                Column(
                                    modifier = Modifier.fillMaxWidth()
                                ) {

                                    Text(
                                        text = "EDIT READING · ${uiState.paramValue}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        letterSpacing = 0.8.sp,
                                        color = Color(0xFF555555)
                                    )

                                    Spacer(modifier = Modifier.height(10.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                                    ) {

                                        uiState.manualReading
                                            .filter { it.isDigit() }
                                            .forEachIndexed { index, digit ->

                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(76.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(Color(0xFFF0F8F4))
                                                        .border(
                                                            width = 1.dp,
                                                            color = Color(0xFFA9D8C1),
                                                            shape = RoundedCornerShape(10.dp)
                                                        ),
                                                    contentAlignment = Alignment.Center
                                                ) {

                                                    BasicTextField(
                                                        value = digit.toString(),

                                                        onValueChange = { newValue ->

                                                            val newDigit = newValue
                                                                .filter { it.isDigit() }
                                                                .takeLast(1)

                                                            if (newDigit.isNotEmpty()) {

                                                                val chars =
                                                                    uiState.manualReading
                                                                        .filter { it.isDigit() }
                                                                        .toCharArray()

                                                                chars[index] = newDigit[0]

                                                                viewModel.setManualReading(
                                                                    String(chars)
                                                                )
                                                            }
                                                        },

                                                        modifier = Modifier.fillMaxWidth(),

                                                        textStyle = LocalTextStyle.current.copy(
                                                            fontSize = 32.sp,
                                                            fontWeight = FontWeight.Medium,
                                                            color = Color(0xFF102331),
                                                            textAlign = TextAlign.Center
                                                        ),

                                                        keyboardOptions = KeyboardOptions(
                                                            keyboardType = KeyboardType.Number
                                                        ),

                                                        singleLine = true
                                                    )
                                                }
                                            }
                                    }

                                    Spacer(modifier = Modifier.height(12.dp))

                                    Text(
                                        text = "Edit the digits to match the meter display",
                                        fontSize = 11.sp,
                                        color = Color(0xFF707570)
                                    )
                                }

                            } else {

                                // ==============================
                                // NORMAL OCR MODE
                                // ==============================

                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {

                                    Text(
                                        text = "OCR READING",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        letterSpacing = 0.8.sp,
                                        color = Color(0xFF555555)
                                    )

                                    Spacer(modifier = Modifier.height(8.dp))

                                    if (uiState.reading.equals("Not Found", ignoreCase = true)) {

                                        Text(
                                            text = "Not Found",
                                            fontSize = 30.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = Color(0xFFC62828)
                                        )

                                        Spacer(modifier = Modifier.height(10.dp))

                                        Text(
                                            text = "Meter reading could not be detected",
                                            fontSize = 12.sp,
                                            color = Color(0xFF777777)
                                        )

                                    } else {

                                        Row(
                                            verticalAlignment = Alignment.Bottom,
                                            horizontalArrangement = Arrangement.Center
                                        ) {

                                            Text(
                                                text = uiState.reading,
                                                fontSize = 56.sp,
                                                fontWeight = FontWeight.Normal,
                                                color = Color(0xFF101418),
                                                lineHeight = 64.sp
                                            )

                                            Spacer(modifier = Modifier.width(8.dp))

                                            Text(
                                                text = uiState.paramValue,
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = Color(0xFF17212B),
                                                modifier = Modifier.padding(bottom = 8.dp)
                                            )
                                        }

                                        Spacer(modifier = Modifier.height(10.dp))

                                        Text(
                                            text = "Does this match the meter display?",
                                            fontSize = 12.sp,
                                            color = Color(0xFF777777)
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically
                        ) {

                            Text(
                                text = "◉",
                                color = Color(0xFF5E6863),
                                fontSize = 13.sp
                            )

                            Spacer(modifier = Modifier.width(6.dp))

                            Text(
                                text = "All digits read clearly",
                                fontSize = 11.sp,
                                color = Color(0xFF707570)
                            )
                        }
                    }
                }

                Spacer(
                    modifier = Modifier.weight(1f)
                )

                // ---------------------------------------------------------
                // MANUAL READING
                // ---------------------------------------------------------



                // ---------------------------------------------------------
                // EXCEPTION
                // ---------------------------------------------------------


                Spacer(modifier = Modifier.height(80.dp))

                //


                // Capture button
//        Button(
//            onClick = {
//                viewModel.openCamera()
//            },
//            modifier = Modifier.fillMaxWidth()
//        ) {
//            Text("Capture Image")
//        }


            }
            if (uiState.isLoading) {

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Color.Black.copy(alpha = 0.35f)
                        ),
                    contentAlignment = Alignment.Center
                ) {

                    Surface(
                        modifier = Modifier.padding(32.dp),
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White,
                        shadowElevation = 8.dp
                    ) {

                        Column(
                            modifier = Modifier.padding(
                                horizontal = 28.dp,
                                vertical = 24.dp
                            ),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {

                            CircularProgressIndicator(
                                modifier = Modifier.size(42.dp),
                                strokeWidth = 3.dp,
                                color = Color(0xFFC65C27)
                            )

                            Spacer(
                                modifier = Modifier.height(16.dp)
                            )

                            Text(
                                text = "Reading meter...",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF202020)
                            )

                            Spacer(
                                modifier = Modifier.height(5.dp)
                            )

                            Text(
                                text = "Processing image",
                                fontSize = 12.sp,
                                color = Color(0xFF777777)
                            )
                        }
                    }
                }
            }
        }

    }



    if (uiState.isCameraOpen) {
        KwhCameraBottomSheet(
            onImageCaptured = { photoFile ->

                val processor = KwhCaptureProcessor(
                    activity
                )

                processor.processCapturedPhoto(
                    photoFile
                ) { imageUri, jpegFile ->
                    viewModel.incrementAttempt()
                    viewModel.onImageCaptured(imageUri, jpegFile)
                    val generation = ++captureGeneration

                    activity.sendImageToEngine(
                        imageUri.toString(),
                        "kWh"
                    ) { result ->

                        Log.d(
                            "ENGINE_RESULT",
                            "ENGINE RETURNED: $result"
                        )

                        if (generation == captureGeneration) {
                            if (!viewModel.handleEngineResult(result, "kwh")) {
                                Log.i("API_FALLBACK_REASON", "parameter=kWh capture=${jpegFile.name} reason=local_unavailable_or_invalid")
                                viewModel.processApiReading(jpegFile)
                            }
                        } else {
                            Log.d("LOCAL_INFERENCE", "Ignoring stale response capture=${jpegFile.name}")
                        }
                    }
                }
            },
            onDismiss = {
                viewModel.closeCamera()
            },
            title = "kWh"
        )
    }


}
