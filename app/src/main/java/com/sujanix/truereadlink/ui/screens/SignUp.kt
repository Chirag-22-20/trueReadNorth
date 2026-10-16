package com.sujanix.truereadlink.ui.screen

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.ui.res.painterResource
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import android.util.Log
import com.amazonaws.auth.BasicAWSCredentials
import com.amazonaws.mobileconnectors.s3.transferutility.TransferListener
import com.amazonaws.mobileconnectors.s3.transferutility.TransferState
import com.amazonaws.mobileconnectors.s3.transferutility.TransferUtility
import com.amazonaws.services.s3.AmazonS3Client
import com.amazonaws.regions.Region
import com.amazonaws.regions.Regions
import com.amazonaws.mobile.client.AWSMobileClient
import com.sujanix.truereadlink.data.remote.response.RegisterData
import com.sujanix.truereadlink.utils.Constants
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.amazonaws.internal.StaticCredentialsProvider
import com.amazonaws.mobile.config.AWSConfiguration
import com.sujanix.truereadlink.R
import com.sujanix.truereadlink.data.local.entity.SectionData
import com.sujanix.truereadlink.data.remote.Resource
import com.sujanix.truereadlink.ui.theme.TrueReadLinkTheme
import com.sujanix.truereadlink.ui.viewmodel.SignUpViewModel
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar

@Composable
fun SignUpScreen(
    navController: NavController,
    viewModel: SignUpViewModel = hiltViewModel()
) {
    var mrId by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var otp by remember { mutableStateOf("") }

    var selectedSection by remember { mutableStateOf("") }
    var selectedSectionData by remember { mutableStateOf<SectionData?>(null) }
    var sectionExpanded by remember { mutableStateOf(false) }

    var isImageCaptured by remember { mutableStateOf(false) }
    var photoFile by remember { mutableStateOf<File?>(null) }
    val context = LocalContext.current
    var showOtp by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    val signUpResponse by viewModel.signUpResponse.observeAsState()
    val sectionData by viewModel.sectionData.observeAsState(emptyList())
    var capturedBitmap by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(signUpResponse) {

        when (val response = signUpResponse) {

            is Resource.Loading -> {
                isLoading = true
            }

            is Resource.Success -> {
                isLoading = false

                if (response.value.status) {

                    Toast.makeText(
                        context,
                        response.value.message,
                        Toast.LENGTH_SHORT
                    ).show()

                    navController.popBackStack()

                } else {

                    Toast.makeText(
                        context,
                        response.value.message,
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }

            is Resource.Failure -> {
                isLoading = false

                Toast.makeText(
                    context,
                    "Request failed",
                    Toast.LENGTH_SHORT
                ).show()
            }

            null -> Unit
        }
    }

    val sections = sectionData

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->

        if (result.resultCode == android.app.Activity.RESULT_OK) {

            val bitmap = result.data
                ?.extras
                ?.get("data") as? Bitmap

            if (bitmap != null) {
                capturedBitmap = bitmap
                val outputDirectory = File(
                    context.filesDir,
                    "trueread_images"
                )

                if (!outputDirectory.exists()) {
                    outputDirectory.mkdirs()
                }

                File(
                    outputDirectory,
                    ".nomedia"
                ).createNewFile()

                val file = File(
                    outputDirectory,
                    "MR_${System.currentTimeMillis()}.jpg"
                )

                FileOutputStream(file).use { outputStream ->
                    bitmap.compress(
                        Bitmap.CompressFormat.JPEG,
                        100,
                        outputStream
                    )
                }

                photoFile = file
                isImageCaptured = true
            }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->

        if (granted) {
            val intent = android.content.Intent(MediaStore.ACTION_IMAGE_CAPTURE)
            cameraLauncher.launch(intent)
        } else {
            Toast.makeText(
                context,
                "Camera permission is required",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    fun openCamera() {

        if (
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            val intent = android.content.Intent(
                MediaStore.ACTION_IMAGE_CAPTURE
            )

            cameraLauncher.launch(intent)
        } else {
            cameraPermissionLauncher.launch(
                Manifest.permission.CAMERA
            )
        }
    }

    fun uploadImageToS3(file: File) {

        val calendar = Calendar.getInstance()
        val sdf = SimpleDateFormat("MMMM-yyyy")
        val readingMonth = sdf.format(calendar.time)

        val region = Region.getRegion(Regions.US_EAST_1)

        val credentials = BasicAWSCredentials(
            Constants.ACCESS_KEY,
            Constants.SECRET_KEY
        )

        val provider = StaticCredentialsProvider(credentials)

        val transferUtility = TransferUtility.builder()
            .context(context)
            .s3Client(AmazonS3Client(provider, region))
            .awsConfiguration(AWSConfiguration(context))
            .build()

        val listener = object : TransferListener {

            override fun onProgressChanged(
                id: Int,
                curr: Long,
                tot: Long
            ) {
            }

            override fun onStateChanged(
                id: Int,
                state: TransferState?
            ) {
                when (state) {

                    TransferState.COMPLETED -> {

                        Log.i("Demo", "Upload succeeded.")

                        val section = selectedSectionData

                        if (section == null) {
                            isLoading = false
                            Toast.makeText(
                                context,
                                "Please select section",
                                Toast.LENGTH_SHORT
                            ).show()
                            return
                        }

                        viewModel.signUp(
                            RegisterData(
                                mrId = mrId,
                                mrName = name,
                                mrPhone = phone,
                                mrPhoto =
                                    "https://truereadlink-bucket.s3.us-east-1.amazonaws.com/meter-reader-images/${file.name}",
                                androidToken = "Not yet generated",
                                discom = section.discom,
                                zone = section.zone,
                                circle = section.circleName,
                                division = section.divisionName,
                                subdivision = section.subDivOrTown,
                                section = section.sectionName,
                                sectioncode = section.sectionCode
                            )
                        )
                    }

                    TransferState.FAILED -> {

                        isLoading = false

                        Toast.makeText(
                            context,
                            "Request failed",
                            Toast.LENGTH_SHORT
                        ).show()
                    }

                    else -> {
                        // No action
                    }
                }
            }

            override fun onError(
                id: Int,
                ex: Exception?
            ) {
                isLoading = false

                Toast.makeText(
                    context,
                    "Request failed",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        transferUtility
            .upload(
                "truereadlink-bucket/meter-reader-images",
                file.name,
                file
            )
            .setTransferListener(listener)
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
    ) {

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {

                IconButton(
                    onClick = {
                        navController.popBackStack()
                    }
                ) {
                    Icon(
                        imageVector = Icons.Default.ArrowBack,
                        contentDescription = "Back"
                    )
                }

                Text(
                    text = "Create new account",
                    modifier = Modifier.padding(start = 4.dp)
                )
            }

            // Photo
            Spacer(modifier = Modifier.height(34.dp))

            if (!isImageCaptured) {

                Card(
                    modifier = Modifier
                        .size(100.dp)
                        .clip(CircleShape)
                        .clickable {
                            openCamera()
                        },
                    shape = CircleShape
                ) {

                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {

                        Icon(
                            painter = painterResource(id = R.drawable.add_photo),
                            contentDescription = "Upload photo",
                            modifier = Modifier.size(32.dp)
                        )

                        Text(
                            text = "Upload photo"
                        )
                    }
                }

            } else {

                Box(
                    modifier = Modifier.size(110.dp)
                ) {

                    capturedBitmap?.let { bitmap ->

                        androidx.compose.foundation.Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = "Captured photo",
                            modifier = Modifier
                                .size(110.dp)
                                .clip(RoundedCornerShape(12.dp)),
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop
                        )
                    }

                    IconButton(
                        onClick = {
                            openCamera()
                        },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(30.dp)
                            .background(
                                Color(0xFFB75F29),
                                CircleShape
                            )
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Edit photo",
                            tint = Color.White
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // MR ID
            OutlinedTextField(
                value = mrId,
                onValueChange = {
                    mrId = it.uppercase()
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = {
                    Text("MR ID")
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Text
                )
            )

            Spacer(modifier = Modifier.height(24.dp))

            // Name
            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = {
                    Text("Name")
                }
            )

            Spacer(modifier = Modifier.height(24.dp))

            // Section
            Box(
                modifier = Modifier.fillMaxWidth()
            ) {

                OutlinedTextField(
                    value = selectedSection,
                    onValueChange = {},
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            sectionExpanded = true
                        },
                    readOnly = true,
                    singleLine = true,
                    label = {
                        Text("Section")
                    }
                )

                DropdownMenu(
                    expanded = sectionExpanded,
                    onDismissRequest = {
                        sectionExpanded = false
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {

                    sections.forEach { section ->

                        DropdownMenuItem(
                            text = {
                                Text("${section.sectionName} ${section.sectionCode}")
                            },
                            onClick = {
                                selectedSection = "${section.sectionName} ${section.sectionCode}"
                                selectedSectionData = section
                                sectionExpanded = false
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Phone
            if (!showOtp) {

                OutlinedTextField(
                    value = phone,
                    onValueChange = {
                        if (it.length <= 10) {
                            phone = it.filter { char -> char.isDigit() }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = {
                        Text("Phone number")
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Phone
                    )
                )

                Spacer(modifier = Modifier.height(24.dp))

            } else {

                // OTP
                OutlinedTextField(
                    value = otp,
                    onValueChange = {
                        if (it.length <= 6) {
                            otp = it.filter { char -> char.isDigit() }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = {
                        Text("OTP")
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number
                    )
                )

                Spacer(modifier = Modifier.height(24.dp))
            }

            // Register / Verify OTP
            Box(
                modifier = Modifier.fillMaxWidth()
            ) {

                Button(
                    onClick = {
                        when {
                            !isImageCaptured -> {
                                Toast.makeText(
                                    context,
                                    "Please upload photo",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }

                            mrId.isBlank() -> {
                                Toast.makeText(
                                    context,
                                    "Please enter MR ID",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }

                            name.isBlank() -> {
                                Toast.makeText(
                                    context,
                                    "Please enter name",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }

                            phone.isBlank() -> {
                                Toast.makeText(
                                    context,
                                    "Please enter phone number",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }

                            phone.length != 10 -> {
                                Toast.makeText(
                                    context,
                                    "Please enter a valid phone number",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }

                            selectedSectionData == null -> {
                                Toast.makeText(
                                    context,
                                    "Please select section",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }

                            else -> {
                                isLoading = true
                                photoFile?.let { file ->
                                    uploadImageToS3(file)
                                }
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(10.dp),
                    enabled = !isLoading
                ) {

                    if (isLoading) {

                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = Color.White,
                            strokeWidth = 2.dp
                        )

                    } else {

                        Text(
                            text = if (showOtp) {
                                "Verify OTP"
                            } else {
                                "Register"
                            }
                        )
                    }
                }
            }

            // Login
            Row(
                modifier = Modifier
                    .padding(top = 20.dp)
                    .clickable {
                        navController.popBackStack()
                    },
                verticalAlignment = Alignment.CenterVertically
            ) {

                Text(
                    text = "Already a user? "
                )

                Text(
                    text = "Login",
                    color = Color(0xFFDA422D)
                )
            }

            Spacer(
                modifier = Modifier.height(40.dp)
            )
        }

        // Version
        Text(
            text = "7.2.13 (SB-FG)",
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 24.dp)
        )
    }
}