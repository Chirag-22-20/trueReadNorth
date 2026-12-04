package com.sujanix.truereadlink.ui.capture

import com.sujanix.truereadlink.ui.i18n.tr

import android.content.Context
import android.net.ConnectivityManager
import com.sujanix.truereadlink.utils.AppLog as Log
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.sujanix.truereadlink.R
import com.sujanix.truereadlink.ui.activity.MainActivity
import com.sujanix.truereadlink.ui.kwh.KwhCaptureProcessor
import com.sujanix.truereadlink.ui.screens.KwhCameraBottomSheet
import kotlinx.coroutines.launch
import java.io.File

private val Background = Color(0xFFF8F7F3)
private val Accent = Color(0xFFC65C27)
private val AccentDark = Color(0xFFB85C2C)
private val Border = Color(0xFFE4E1DC)
private val Muted = Color(0xFF555555)
private val Hint = Color(0xFF707570)
private val Subtle = Color(0xFF777777)
private val Ink = Color(0xFF17212B)
private val ErrorRed = Color(0xFFC62828)

/**
 * The reading screen for kWh, kVAh, MD and PF. Layout is the original kWh screen; texts and
 * rules come from [parameter].
 */
@Composable
fun ReadingCaptureScreen(
    navController: NavController,
    parameter: ReadingParameter,
    args: ReadingArgs,
    viewModel: ReadingCaptureViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val activity = context as MainActivity
    val scope = rememberCoroutineScope()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val event by viewModel.events.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.start(parameter, args, isOfflineNow = context.isOffline())
        activity.checkEngine() // make sure the Engine is installed before the first capture
    }

    // kWh confirmed offline, opened online: send the saved photo to the Engine again (re-verify).
    LaunchedEffect(state.needsReread) {
        if (!state.needsReread) return@LaunchedEffect
        // Null when the saved photo is missing: the view model then opens the camera instead.
        val id = viewModel.beginReread() ?: return@LaunchedEffect
        val saved = viewModel.state.value
        // The Engine cannot read a plain file path of this app: send the saved photo the same way
        // as a new capture (a content URI the Engine may read).
        val uri = runCatching {
            val path = saved.imageFilePath
            val file = if (path.startsWith("/")) File(path) else File(android.net.Uri.parse(path).path.orEmpty())
            KwhCaptureProcessor(activity).engineReadableUri(file)
        }.onFailure { Log.e("ReadingCapture", "KWH_REVERIFY: could not share the saved photo", it) }
            .getOrNull() ?: saved.imageUri ?: return@LaunchedEffect
        Log.i("ReadingCapture", "KWH_REVERIFY: sending the saved photo as $uri")
        activity.sendImageToEngine(uri.toString(), parameter.engineParameter) { result ->
            Log.d("ENGINE_RESULT", "ENGINE RETURNED (re-verify): $result")
            viewModel.onEngineResult(id, result)
        }
    }

    LaunchedEffect(event) {
        when (val e = event) {
            is ReadingCaptureEvent.Message -> Toast.makeText(context, context.tr(e.text), Toast.LENGTH_LONG).show()
            ReadingCaptureEvent.MessageImageRequired ->
                Toast.makeText(context, context.getString(R.string.meter_image_to_proceed), Toast.LENGTH_LONG).show()
            ReadingCaptureEvent.Close -> navController.popBackStack()
            null -> return@LaunchedEffect
        }
        viewModel.eventHandled()
    }

    // Changed to available and left without a photo: back to Status, never to Summary, because
    // this reading is no longer captured.
    val leave: () -> Unit = {
        if (!viewModel.state.value.awaitingPhoto || !navController.popBackStack("status", false)) navController.popBackStack()
    }
    BackHandler(enabled = state.awaitingPhoto) { leave() }

    val canEdit = viewModel.canEdit(state) && !state.isLocked
    var isEditMode by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(canEdit) { if (!canEdit) isEditMode = false }

    Scaffold(
        containerColor = Background,
        bottomBar = {
            if (state.isLocked) {
                LockedActions(state.lock, onChange = viewModel::askChange, onDone = { navController.popBackStack() })
            } else if (!state.isCameraOpen) {
                BottomActions(
                    canEdit = canEdit,
                    nextEnabled = state.isNextEnabled && !state.isLoading,
                    onEdit = {
                        // A second tap keeps what is being typed.
                        if (!isEditMode) viewModel.startEdit()
                        isEditMode = true
                    },
                    onConfirm = {
                        if (viewModel.confirm(isEditMode = isEditMode, isOffline = context.isOffline())) {
                            // Analog values were removed: they must be captured from Status.
                            if (!viewModel.removedAnalogReadings || !navController.popBackStack("status", false)) {
                                navController.popBackStack()
                            }
                        }
                    }
                )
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
                TopBar(parameter, onClose = leave)
                // Progress bar and "1 of 3" count removed from the header (29 Oct 2026).
                Spacer(modifier = Modifier.height(14.dp))
                if (state.isLocked) {
                    LockedCard(parameter, state)
                } else {
                    if (state.kvaNotice) {
                        KvaNotice(onChange = viewModel::askChange)
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                    MeterImage(state, onRetake = viewModel::openCamera)
                    Spacer(modifier = Modifier.height(14.dp))
                    ReadingCard(
                        parameter = parameter,
                        state = state,
                        editing = isEditMode && canEdit,
                        onManualChange = viewModel::setManualReading
                    )
                }
                Spacer(modifier = Modifier.height(80.dp))
            }

            if (state.isLoading) LoadingOverlay()
        }
    }

    if (state.showAvailabilityPrompt) {
        parameter.availability?.let { prompt ->
            AvailabilityDialog(
                prompt = prompt,
                selected = state.availabilityChoice,
                onSelect = viewModel::chooseAvailability,
                onConfirm = viewModel::confirmAvailability
            )
        }
    }

    if (state.showChangePrompt) {
        parameter.availability?.let { prompt ->
            ChangeToAvailableDialog(
                message = prompt.changeMessage,
                onYes = {
                    isEditMode = false
                    viewModel.confirmChange()
                },
                onNo = viewModel::cancelChange
            )
        }
    }

    // The camera waits until the availability question is answered.
    if (state.isCameraOpen && !state.isLocked && !state.showAvailabilityPrompt) {
        KwhCameraBottomSheet(
            onImageCaptured = { photoFile ->
                viewModel.onPhotoTaken()
                scope.launch {
                    val prepared = runCatching { KwhCaptureProcessor(activity).prepare(photoFile) }
                        .onFailure { Log.e("ReadingCapture", "Photo processing failed", it) }
                        .getOrNull()
                    if (prepared == null) {
                        viewModel.onPhotoFailed()
                        return@launch
                    }
                    val (uri, jpeg) = prepared
                    val id = viewModel.onImageReady(uri, jpeg)
                    activity.sendImageToEngine(uri.toString(), parameter.engineParameter) { result ->
                        Log.d("ENGINE_RESULT", "ENGINE RETURNED: $result")
                        viewModel.onEngineResult(id, result)
                    }
                }
            },
            onDismiss = viewModel::closeCamera,
            title = parameter.cameraTitle,
            instruction = parameter.cameraInstruction
        )
    }
}

private fun Context.isOffline(): Boolean {
    val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    val network = cm.activeNetwork ?: return true
    return cm.getNetworkCapabilities(network) == null
}

/** Not available / analog: the value, read-only. */
@Composable
internal fun LockedCard(parameter: ReadingParameter, state: ReadingCaptureState) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = Color.White,
        border = BorderStroke(1.dp, Border)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            if (state.lock == ReadingLock.READER) {
                SectionLabel(tr(parameter.availability?.notAvailableLabel.orEmpty()))
                Spacer(modifier = Modifier.height(8.dp))
            }
            Text(text = state.reading, fontSize = 40.sp, color = Color(0xFF101418))
            if (state.lock == ReadingLock.ANALOG) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(text = tr("To change it, capture the kWh reading again."), fontSize = 12.sp, color = Subtle)
            }
        }
    }
}

@Composable
internal fun LockedActions(lock: ReadingLock, onChange: () -> Unit, onDone: () -> Unit) {
    Surface(color = Background, shadowElevation = 8.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (lock == ReadingLock.READER) {
                Button(
                    onClick = onChange,
                    modifier = Modifier.weight(1.4f).height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF8E6DD), contentColor = AccentDark),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) { Text(text = tr("Change to available"), fontSize = 13.sp, fontWeight = FontWeight.Medium) }
            }
            Button(
                onClick = onDone,
                modifier = Modifier.weight(1f).height(48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF62625F), contentColor = Color.White),
                shape = RoundedCornerShape(12.dp)
            ) { Text(text = tr("Done"), fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
internal fun KvaNotice(onChange: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFFFFF8F0),
        border = BorderStroke(1.dp, Color(0xFFE8A27A))
    ) {
        Row(modifier = Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = tr("KVA is not available: MD is read in kW"),
                modifier = Modifier.weight(1f),
                fontSize = 12.sp,
                color = Ink
            )
            TextButton(onClick = onChange) { Text(tr("Change")) }
        }
    }
}

@Composable
internal fun ChangeToAvailableDialog(message: String, onYes: () -> Unit, onNo: () -> Unit) {
    AlertDialog(
        onDismissRequest = onNo,
        title = { Text(tr("Change to available?")) },
        text = { Text(tr(message)) },
        confirmButton = { TextButton(onClick = onYes) { Text(tr("Yes, take photo")) } },
        dismissButton = { TextButton(onClick = onNo) { Text(tr("No")) } }
    )
}

@Composable
private fun BottomActions(
    canEdit: Boolean,
    nextEnabled: Boolean,
    onEdit: () -> Unit,
    onConfirm: () -> Unit,
) {
    Surface(color = Background, shadowElevation = 8.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onEdit,
                enabled = canEdit,
                modifier = Modifier
                    .weight(0.4f)
                    .height(48.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFF8E6DD),
                    contentColor = AccentDark
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Outlined.Edit, contentDescription = tr("Edit"), modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = tr("Edit"), fontWeight = FontWeight.Medium)
            }

            Button(
                onClick = onConfirm,
                enabled = nextEnabled,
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
                Icon(Icons.Outlined.Check, contentDescription = tr("Confirm"), modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = tr("Confirm & next"), fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun TopBar(parameter: ReadingParameter, onClose: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onClose, modifier = Modifier.size(40.dp)) {
            Text(text = "×", fontSize = 26.sp, color = Color(0xFF37474F))
        }
        Text(
            text = tr(parameter.title),
            modifier = Modifier.weight(1f),
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            color = Ink
        )
    }
}

@Composable
private fun MeterImage(state: ReadingCaptureState, onRetake: () -> Unit) {
    if (state.imageUri != null) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
                .clip(RoundedCornerShape(14.dp))
        ) {
            AsyncImage(
                model = state.imageUri,
                contentDescription = tr("Meter image"),
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
            Button(
                onClick = onRetake,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .height(36.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFFFF3EC),
                    contentColor = AccentDark
                ),
                shape = RoundedCornerShape(9.dp),
                contentPadding = PaddingValues(horizontal = 12.dp)
            ) {
                Text(text = "↻", fontSize = 17.sp)
                Spacer(modifier = Modifier.width(4.dp))
                Text(text = tr("Retake"), fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
        }
    } else {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(125.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFFE8E6E1))
                .clickable(onClick = onRetake),
            contentAlignment = Alignment.Center
        ) {
            Text(text = tr("Capture meter image"), color = Subtle)
        }
    }
}

@Composable
private fun ReadingCard(
    parameter: ReadingParameter,
    state: ReadingCaptureState,
    editing: Boolean,
    onManualChange: (String) -> Boolean,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = Color.White,
        border = BorderStroke(1.dp, Border)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            SectionLabel(tr("OCR READING · %1\$s", state.paramValue))
            Spacer(modifier = Modifier.height(10.dp))

            when {
                state.isNotFound -> NotFoundBox()
                editing -> CorrectReadingField(
                    reading = state.reading,
                    value = state.manualReading,
                    parameterLabel = DigitEditRule.parameterLabel(state.paramValue.ifBlank { parameter.key }),
                    onChange = onManualChange
                )
                else -> OcrValue(state, DigitEditRule.parameterLabel(state.paramValue))
            }

            Spacer(modifier = Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = "◉", color = Color(0xFF5E6863), fontSize = 13.sp)
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = when {
                        state.isNotFound -> tr("Reading could not be detected")
                        state.exception == "Incorrect Reading" -> tr("Review reading")
                        else -> tr("All digits read clearly")
                    },
                    fontSize = 11.sp,
                    color = Hint
                )
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text = text, fontSize = 11.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.8.sp, color = Muted)
}

@Composable
private fun NotFoundBox() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(76.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFFFFF1F1))
            .border(1.dp, Color(0xFFE5A5A5), RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center
    ) {
        Text(text = tr("Not Found"), fontSize = 22.sp, fontWeight = FontWeight.Medium, color = ErrorRed)
    }
}

/**
 * Edit (23 Nov 2026): one outlined field with the whole reading; the detected parameter is shown
 * at the end. [onChange] returns false to refuse a change.
 */
@Composable
internal fun CorrectReadingField(
    reading: String,
    value: String,
    parameterLabel: String,
    onChange: (String) -> Boolean,
) {
    // Text and cursor are kept here so the cursor never jumps; the view model has the value.
    var field by remember(reading) { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    OutlinedTextField(
        value = field,
        onValueChange = { typed ->
            val next = typed.copy(text = typed.text.replace(',', '.')) // same length: the cursor stays
            if (next.text == field.text || onChange(next.text)) field = next
        },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(tr("Correct reading")) },
        suffix = { Text(text = parameterLabel, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Ink) },
        textStyle = LocalTextStyle.current.copy(fontSize = 24.sp, color = Color(0xFF102331)),
        // Decimal keyboard so the reader can add or remove the decimal point.
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true
    )
}

@Composable
private fun OcrValue(state: ReadingCaptureState, parameterLabel: String) {
    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        SectionLabel(tr("OCR READING"))
        Spacer(modifier = Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.Center) {
            Text(
                text = state.reading,
                // Smaller for a long reading, so it stays on one line.
                fontSize = if (state.reading.length > 7) 40.sp else 56.sp,
                fontWeight = FontWeight.Normal,
                color = Color(0xFF101418),
                lineHeight = 64.sp
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = parameterLabel,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = Ink,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(text = tr("Does this match the meter display?"), fontSize = 12.sp, color = Subtle)
    }
}

@Composable
private fun LoadingOverlay() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.35f))
            // swallow taps so nothing underneath is pressed while the Engine works
            .clickable(enabled = true, onClick = {}),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.padding(32.dp),
            shape = RoundedCornerShape(16.dp),
            color = Color.White,
            shadowElevation = 8.dp
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularProgressIndicator(modifier = Modifier.size(42.dp), strokeWidth = 3.dp, color = Accent)
                Spacer(modifier = Modifier.height(16.dp))
                Text(text = tr("Reading meter..."), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color(0xFF202020))
                Spacer(modifier = Modifier.height(5.dp))
                Text(text = tr("Processing image"), fontSize = 12.sp, color = Subtle)
            }
        }
    }
}

@Composable
private fun AvailabilityDialog(
    prompt: AvailabilityPrompt,
    selected: Int,
    onSelect: (Int) -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = { /* must answer, as before */ },
        title = { Text(tr("Select Meter Type")) },
        text = {
            Column {
                listOf(prompt.availableLabel, prompt.notAvailableLabel).forEachIndexed { index, item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(index) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = selected == index, onClick = { onSelect(index) })
                        Text(text = tr(item), modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text(tr("OK")) } }
    )
}
