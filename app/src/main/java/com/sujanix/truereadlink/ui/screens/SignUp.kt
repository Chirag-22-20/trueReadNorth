package com.sujanix.truereadlink.ui.screen

import com.sujanix.truereadlink.ui.i18n.tr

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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextButton
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.width
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.sujanix.truereadlink.ui.theme.AccentRust
import com.sujanix.truereadlink.ui.theme.AccentSoft
import com.sujanix.truereadlink.ui.theme.Background
import com.sujanix.truereadlink.ui.theme.Border
import com.sujanix.truereadlink.ui.theme.Surface
import com.sujanix.truereadlink.ui.theme.TextPrimary
import com.sujanix.truereadlink.ui.theme.TextSecondary
import com.sujanix.truereadlink.ui.signup.SectionSearch
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import com.sujanix.truereadlink.data.remote.response.RegisterData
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
import com.sujanix.truereadlink.R
import com.sujanix.truereadlink.data.local.entity.SectionData
import com.sujanix.truereadlink.data.remote.Resource
import com.sujanix.truereadlink.ui.viewmodel.SignUpViewModel
import java.io.File
import java.io.FileOutputStream

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SignUpScreen(
    navController: NavController,
    viewModel: SignUpViewModel = hiltViewModel()
) {
    var mrId by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }

    var selectedSection by remember { mutableStateOf("") }
    var selectedSectionData by remember { mutableStateOf<SectionData?>(null) }
    var sectionExpanded by remember { mutableStateOf(false) }

    var isImageCaptured by remember { mutableStateOf(false) }
    var photoFile by remember { mutableStateOf<File?>(null) }
    val context = LocalContext.current
    var isLoading by remember { mutableStateOf(false) }
    val signUpResponse by viewModel.signUpResponse.observeAsState()
    val sectionData by viewModel.sectionData.observeAsState(emptyList())
    var capturedBitmap by remember { mutableStateOf<Bitmap?>(null) }

    // Section list comes from the section_data table (filled from Remote Config / section.json).
    LaunchedEffect(Unit) { viewModel.getSectionData() }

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
                    context.tr(response.message ?: "Request failed"),
                    Toast.LENGTH_LONG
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
                context.tr("Camera permission is required"),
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

    /** Uploads the reader photo, then registers. Network work lives in the ViewModel, not the UI. */
    fun submit(file: File) {
        val section = selectedSectionData
        if (section == null) {
            isLoading = false
            Toast.makeText(context, context.tr("Please select section"), Toast.LENGTH_SHORT).show()
            return
        }
        viewModel.registerWithPhoto(file) { photoUrl ->
            RegisterData(
                mrId = mrId,
                mrName = name,
                mrPhone = phone,
                mrPhoto = photoUrl,
                androidToken = "Not yet generated",
                discom = section.discom,
                zone = section.zone,
                circle = section.circleName,
                division = section.divisionName,
                subdivision = section.subDivOrTown,
                section = section.sectionName,
                sectioncode = section.sectionCode
            )
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = TextPrimary,
        unfocusedBorderColor = Color(0xFFCFCBC1),
        focusedContainerColor = Surface,
        unfocusedContainerColor = Surface,
        focusedLabelColor = TextPrimary,
        cursorColor = AccentRust
    )
    val fieldShape = RoundedCornerShape(12.dp)

    /** Validation and submit are the same checks, in the same order, as before. */
    fun onRegister() {
        when {
            !isImageCaptured ->
                Toast.makeText(context, context.tr("Please upload photo"), Toast.LENGTH_SHORT).show()
            mrId.isBlank() ->
                Toast.makeText(context, context.tr("Please enter MR ID"), Toast.LENGTH_SHORT).show()
            name.isBlank() ->
                Toast.makeText(context, context.tr("Please enter name"), Toast.LENGTH_SHORT).show()
            phone.isBlank() ->
                Toast.makeText(context, context.tr("Please enter phone number"), Toast.LENGTH_SHORT).show()
            phone.length != 10 ->
                Toast.makeText(context, context.tr("Please enter a valid phone number"), Toast.LENGTH_SHORT).show()
            selectedSectionData == null ->
                Toast.makeText(context, context.tr("Please select section"), Toast.LENGTH_SHORT).show()
            else -> {
                isLoading = true
                photoFile?.let { file -> submit(file) } ?: run { isLoading = false }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
    ) {

        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { navController.popBackStack() }) {
                Icon(
                    imageVector = Icons.Default.ArrowBack,
                    contentDescription = tr("Back"),
                    tint = TextPrimary
                )
            }
            Text(
                text = tr("Create account"),
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Photo card
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Surface, RoundedCornerShape(16.dp))
                .border(1.dp, Border, RoundedCornerShape(16.dp))
                .clickable { openCamera() }
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.size(76.dp)) {
                val bitmap = capturedBitmap
                if (isImageCaptured && bitmap != null) {
                    androidx.compose.foundation.Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = tr("Captured photo"),
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape),
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .background(AccentSoft, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.add_photo),
                            contentDescription = null,
                            tint = AccentRust,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(30.dp)
                        .background(Surface, CircleShape)
                        .padding(3.dp)
                        .background(AccentRust, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = if (isImageCaptured) tr("Retake photo") else tr("Take photo"),
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column {
                Text(
                    text = if (isImageCaptured) tr("Photo added") else tr("Your photo"),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = if (isImageCaptured) tr("Tap to retake") else tr("Tap to take a photo. Face clearly visible."),
                    fontSize = 13.sp,
                    color = TextSecondary
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // MR ID
        OutlinedTextField(
            value = mrId,
            onValueChange = { mrId = it.uppercase() },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text(tr("Meter Reader ID")) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
            shape = fieldShape,
            colors = fieldColors
        )

        Spacer(modifier = Modifier.height(14.dp))

        // Name
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text(tr("Full name")) },
            shape = fieldShape,
            colors = fieldColors
        )

        Spacer(modifier = Modifier.height(14.dp))

        // Section: same as the old fragment, type to search "<name> <code>", pick one from the list.
        val matches = SectionSearch.filter(sections, selectedSection)
        val sectionNotPicked = selectedSection.isNotBlank() && selectedSectionData == null && !sectionExpanded
        ExposedDropdownMenuBox(
            expanded = sectionExpanded,
            onExpandedChange = { open ->
                sectionExpanded = open
                // The list may still be filling on first launch; read it again when opened empty.
                if (open && sections.isEmpty()) viewModel.getSectionData()
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedTextField(
                value = selectedSection,
                onValueChange = { typed ->
                    selectedSection = typed.uppercase()
                    selectedSectionData = null
                    sectionExpanded = true
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .menuAnchor(MenuAnchorType.PrimaryEditable, true),
                singleLine = true,
                label = { Text(tr("Section")) },
                placeholder = { Text(tr("Type to search")) },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = sectionExpanded) },
                isError = sectionNotPicked,
                supportingText = if (sectionNotPicked) {
                    { Text(tr("Pick your section from the list")) }
                } else null,
                shape = fieldShape,
                colors = fieldColors
            )

            ExposedDropdownMenu(
                expanded = sectionExpanded && matches.isNotEmpty(),
                onDismissRequest = { sectionExpanded = false }
            ) {
                matches.forEach { section ->
                    DropdownMenuItem(
                        text = { Text(SectionSearch.label(section)) },
                        onClick = {
                            selectedSection = SectionSearch.label(section)
                            selectedSectionData = section
                            sectionExpanded = false
                        },
                        contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Phone
        OutlinedTextField(
            value = phone,
            onValueChange = {
                if (it.length <= 10) {
                    phone = it.filter { char -> char.isDigit() }
                }
            },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text(tr("Phone number")) },
            prefix = { Text("+91 ") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            shape = fieldShape,
            colors = fieldColors
        )

        Spacer(modifier = Modifier.height(28.dp))

        // Register
        Button(
            onClick = { onRegister() },
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            shape = RoundedCornerShape(14.dp),
            enabled = !isLoading,
            colors = ButtonDefaults.buttonColors(
                containerColor = AccentRust,
                contentColor = Color.White
            )
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = Color.White,
                    strokeWidth = 2.dp
                )
            } else {
                Text(text = tr("Register"), fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
        }

        // Login
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = tr("Already registered?"), fontSize = 14.sp, color = TextSecondary)
            TextButton(onClick = { navController.popBackStack() }) {
                Text(text = tr("Login"), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = AccentRust)
            }
        }
        Spacer(modifier = Modifier.height(24.dp))

        // Version
        Text(
            text = "v${com.sujanix.truereadlink.BuildConfig.VERSION_NAME} (SB-FG)",
            fontSize = 12.sp,
            color = TextSecondary,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(bottom = 24.dp)
        )
    }
}
