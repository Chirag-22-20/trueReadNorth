package com.sujanix.truereadlink.ui.screens

import com.sujanix.truereadlink.ui.i18n.tr

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sujanix.truereadlink.ui.viewmodel.MLExecutionViewModel
import com.sujanix.truereadlink.ui.viewmodel.StatusViewModel
import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.ui.platform.LocalContext
import com.sujanix.truereadlink.data.local.entity.Meter
import com.sujanix.truereadlink.ui.activity.MainActivity
import com.sujanix.truereadlink.ui.theme.Background
import com.sujanix.truereadlink.ui.theme.TextPrimary
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sujanix.truereadlink.utils.SavedMeterImage
import com.sujanix.truereadlink.ui.location.LocationGate
import com.sujanix.truereadlink.session.consumerSession
import com.sujanix.truereadlink.ui.status.StatusRules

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
    // Forced-update check (Remote Config): once each time this consumer's Status screen opens.
    // It used to run on every redraw (5-8 times per consumer).
    LaunchedEffect(consumerNo, mr_id) {
        activity.getSubdivisionFromRemoteConfig(mr_id)
    }
    var showRemarkField by rememberSaveable { mutableStateOf(false) }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    // Location must be ON to bill: checked every time this screen is shown and every time the app
    // comes back. The GPS fix itself is looked for in the background (it can take long without
    // internet), so reading the meter does not wait for it; Submit uses it when found.
    LocationGate(
        consumerNo = consumerNo,
        onReady = { viewModel.setLocationFetched(true) },
        onBlocked = { viewModel.setLocationFetched(false) },
        onExit = { activity.finish() },
    )

    var showAbnormalityDialog by remember {
        mutableStateOf(false)
    }
    var showSpecialReasonSheet by remember {
        mutableStateOf(false)
    }
    var showRemarksDialog by remember {
        mutableStateOf(false)
    }

    val isReadingPf = StatusRules.isReadingPf(category)
    val required = StatusRules.required(category, readings)
    val showMd = required.showMd
    val showPf = required.showPf
    val showEKWH = required.showEkwh
    val showEKVAH = required.showEkvah
    val showKVAH = required.showKvah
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

        // The temporary Room row is the source of truth when this consumer is reopened.
        // Restore the special status and its saved photo/reason without launching the camera.
        val savedSpecialStatus = StatusRules.savedSpecialStatus(currentConsumerData)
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

        // Readings not required count as done; NEXT is enabled only when all are captured.
        val progress = StatusRules.progress(currentConsumerData, required, isReadingPf)

        viewModel.setHasKwh(progress.kwh)
        viewModel.setHasMd(progress.md)
        viewModel.setHasPf(progress.pf)
        viewModel.setHasKvah(progress.kvah)
        viewModel.setHasEkwh(progress.ekwh)
        viewModel.setHasEkvah(progress.ekvah)

        viewModel.setClick(progress.all)

        viewModel.setDataPresent(progress.dataPresent)


    }

    // Offline status lock: once readings are captured (OK) or the door locked / defective photo is
    // taken, the other statuses cannot be chosen. Kept for the visit if the internet comes back.
    val hasCapturedReading = StatusRules.hasCapturedReading(
        tempMeters.filter { it.consumerNo == consumerNo }
    )
    LaunchedEffect(uiState.isOfflineMode, uiState.status, uiState.imageUri, hasCapturedReading) {
        StatusRules.statusLock(
            isOffline = uiState.isOfflineMode,
            status = uiState.status,
            hasCapturedReading = hasCapturedReading,
            specialPhotoTaken = uiState.imageUri != null,
        )?.let { viewModel.lockStatus(it) }
    }

    // Online, a kWh confirmed offline must be confirmed again before NEXT (open kWh, Confirm).
    LaunchedEffect(tempMeters, consumerNo, uiState.isOfflineMode) {
        viewModel.setKwhNeedsReverify(
            StatusRules.kwhNeedsReverify(
                tempMeters.filter { it.consumerNo == consumerNo },
                isOffline = uiState.isOfflineMode,
            )
        )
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

    // Previous kWh status now comes from this phone's meter_table (cons_prev_status_check removed).
    LaunchedEffect(consumerNo) {
        viewModel.loadPreviousStatus(consumerNo)
    }

    fun saveStatusReading(selectedReason: String? = null) {

        val currentState = if (selectedReason == null) {
            uiState
        } else {
            uiState.copy(abnormalities = selectedReason)
        }

        if (!currentState.isLocationFetched) {
            Toast.makeText(context, context.tr("Please turn ON location to continue"), Toast.LENGTH_SHORT).show()
            return
        }

        if (currentState.status != "Ok") {

            if (currentState.imageUri == null) {
                Toast.makeText(
                    context,
                    context.tr("Please capture meter image"),
                    Toast.LENGTH_SHORT
                ).show()
                return
            }

            if (currentState.abnormalities.isBlank()) {
                Toast.makeText(
                    context,
                    context.tr("Please select abnormality"),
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
            StatusTopBar(mrId = mr_id, consumerNo = consumerNo)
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
                text = tr("Meter Status:"),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(4.dp))

            /*
         * Reading rows
         */
            StatusInfoRow(category = category, contractLoad = contractLoad, previousStatus = uiState.previousStatus)

            //
//            Meter Status
//
            Text(
                text = tr("Meter status"),
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary,
                modifier = Modifier.padding(top = 4.dp)
            )

            MeterStatusSelector(
                selectedStatus = uiState.status,
                enabled = true,
                lockedStatus = uiState.lockedStatus,
                onLockedTap = { locked ->
                    Toast.makeText(context, context.tr(StatusRules.lockMessage(locked)), Toast.LENGTH_SHORT).show()
                },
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
                if (uiState.isOfflineMode) {
                    // Offline door locked / defective: checked here and saved with SAVE FOR LATER
                    // (there is no Summary screen in this case): photo, reason, then remarks.
                    StatusOfflineSpecialReview(
                        uiState = uiState,
                        onRetake = { viewModel.setCameraOpen(true) },
                        onChangeReason = {
                            showSpecialReasonSheet = true
                        },
                    )
                    SummaryRemarksButton(remarks = uiState.remark, onClick = { showRemarksDialog = true })
                } else {
                    StatusSpecialDetails(uiState = uiState)
                }
            } else {
                // ---------------------------------------------------------
                // READING CARDS
                // ---------------------------------------------------------

                StatusReadingCards(
                    uiState = uiState,
                    mdUnit = required.mdUnit,
                    onKwhClick = onKwhClick,
                    onMdClick = onMdClick,
                    onPfClick = {
                        val blocked = StatusRules.notAvailableMessage(
                            context.consumerSession().isPfCalculated, uiState.hasPf, StatusRules.PF_CAPTURED_MESSAGE
                        )
                        if (blocked == null) onPfClick()
                        else Toast.makeText(context, context.tr(blocked), Toast.LENGTH_SHORT).show()
                    },
                    onKvahClick = {
                        val blocked = StatusRules.notAvailableMessage(
                            context.consumerSession().isKvahCalculated, uiState.hasKvah, StatusRules.KVAH_CAPTURED_MESSAGE
                        )
                        if (blocked != null) {
                            Toast.makeText(context, context.tr(blocked), Toast.LENGTH_SHORT).show()
                        } else if (StatusRules.canOpenKvah(uiState.hasKwh)) {
                            onKvahClick()
                        } else {
                            Toast.makeText(context, context.tr(StatusRules.KWH_FIRST_MESSAGE), Toast.LENGTH_SHORT).show()
                        }
                    },
                    onEkwhClick = onEkwhClick,
                    onEkvahClick = onEkvahClick,
                )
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
                            tr("Add abnormality")
                        } else {
                            tr(uiState.abnormalities)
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

            StatusActions(uiState = uiState, onSaveForLater = onSaveForLater, onNext = { saveStatusReading() })

            Spacer(modifier = Modifier.height(24.dp))

        }}

    if (uiState.isCameraOpen) {
        KwhCameraBottomSheet(
            onImageCaptured = { photoFile ->
                viewModel.setImageUri(Uri.fromFile(photoFile))
                viewModel.setCameraOpen(false)
                // A retake offline keeps the reason already chosen; otherwise the reason comes next.
                showSpecialReasonSheet = !(uiState.isOfflineMode && uiState.abnormalities.isNotBlank())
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
        val shownReasons = StatusRules.specialReasons(allReasons)

        StatusReasonSheet(
            shownReasons = shownReasons,
            onPick = { reason ->
                viewModel.selectAbnormality(reason.id, reason.postContent)
                showSpecialReasonSheet = false
                // Online: continue to Summary as before. Offline: stay here to check the photo,
                // reason and remarks, then SAVE FOR LATER (it used to save and close at once).
                if (!uiState.isOfflineMode) saveStatusReading(reason.postContent)
            },
            onDismiss = { showSpecialReasonSheet = false },
        )
    }

    if (showRemarksDialog) {
        var draft by remember { mutableStateOf(uiState.remark) }
        SummaryRemarksDialog(
            remarks = draft,
            onRemarksChange = { draft = it },
            onSave = {
                viewModel.setRemark(draft)
                showRemarksDialog = false
            },
            onDismiss = { showRemarksDialog = false },
        )
    }
}
