package com.sujanix.truereadlink.ui.screens

import com.sujanix.truereadlink.ui.i18n.tr

import com.sujanix.truereadlink.ui.summary.SummaryRecord
import JsonBuilder
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import com.sujanix.truereadlink.utils.AppLog as Log
import java.util.Date
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import android.widget.Toast
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.sujanix.truereadlink.ui.activity.MainActivity
import com.sujanix.truereadlink.session.ConsumerSession
import com.sujanix.truereadlink.ui.status.StatusRules
import com.sujanix.truereadlink.session.consumerSession
import com.sujanix.truereadlink.ui.summary.SummaryCalculator
import com.sujanix.truereadlink.ui.summary.SummaryImagePreparer
import com.sujanix.truereadlink.ui.summary.SummaryInputs
import com.sujanix.truereadlink.ui.summary.SummaryViewModel
import com.sujanix.truereadlink.ui.viewmodel.MLExecutionViewModel
import java.io.File
import kotlinx.coroutines.flow.first
import kotlin.toString

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SummaryScreen(
    navController: NavController,
    consumerNo: String,
    consumerName: String,
    meterNo: String,
    latitude: String,
    longitude: String,
    readings: List<String>,
    prevReading : String,
    prevKvah : String,
    viewModel: MLExecutionViewModel = hiltViewModel(),

//    onEditKwh: () -> Unit,
//    onEditMd: () -> Unit,
//    onEditPf: () -> Unit,
//    onAddRemarks: () -> Unit,
//    onSubmit: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as MainActivity
    // Forced-update check (Remote Config), as on the Status screen: once each time Summary opens.
    LaunchedEffect(Unit) {
        activity.getSubdivisionFromRemoteConfig(activity.mrId)
    }
    val session = context.consumerSession()
    val tempMeters by viewModel.tempGetMeter.observeAsState(emptyList())

    val summaryViewModel: SummaryViewModel = hiltViewModel()
    val isSubmitting by summaryViewModel.isSubmitting.collectAsStateWithLifecycle()

    val liveConsumerData = tempMeters.filter {
        it.consumerNo == consumerNo
    }

    // Submit deletes this consumer's temporary readings just before the app closes; the screen
    // used to redraw for that moment as "Meter OK, 0 photos, no readings". While submitting, the
    // screen keeps showing what was submitted. Display only: the saved record is built at the tap.
    var lastShownConsumerData by remember { mutableStateOf(liveConsumerData) }
    LaunchedEffect(liveConsumerData, isSubmitting) {
        if (!isSubmitting || liveConsumerData.isNotEmpty()) lastShownConsumerData = liveConsumerData
    }
    val currentConsumerData =
        if (isSubmitting && liveConsumerData.isEmpty()) lastShownConsumerData else liveConsumerData

    LaunchedEffect(currentConsumerData) {
        currentConsumerData.forEach { meter ->
            val storedPath = meter.imageKwhOrMd
            val imageFile = runCatching {
                val uri = Uri.parse(storedPath)
                if (uri.scheme == "file") File(uri.path.orEmpty()) else File(storedPath)
            }.getOrNull()
            Log.i(
                "METER_IMAGE_TRACE",
                "stage=summary_restore type=${meter.isKwhOrMD} " +
                    "path=$storedPath exists=${imageFile?.isFile == true} " +
                    "size=${imageFile?.length() ?: -1L} " +
                    "lastModified=${imageFile?.lastModified() ?: 0L}"
            )
        }
    }

    val kwhMeter = currentConsumerData
        .filter { it.isKwhOrMD == "KWH" }
        .lastOrNull()

    val mdMeter = currentConsumerData
        .filter { it.isKwhOrMD == "MD" }
        .lastOrNull()

    val pfMeter = currentConsumerData
        .filter { it.isKwhOrMD == "PF" }
        .lastOrNull()

    val kvahMeter = currentConsumerData
        .filter { it.isKwhOrMD == "KVAH" }
        .lastOrNull()

    val eKwhMeter = currentConsumerData
        .filter { it.isKwhOrMD == "EKWH" }
        .lastOrNull()

    val eKvahMeter = currentConsumerData
        .filter { it.isKwhOrMD == "EKVAH" }
        .lastOrNull()

    val statusMeter = currentConsumerData
        .filter { it.isKwhOrMD == "E" }
        .lastOrNull()

    // ---------------------------------------------------------
    // IMAGES
    // ---------------------------------------------------------

    val kwhReading =
        kwhMeter?.readingKwh ?: ""

    val kwhManualReading =
        kwhMeter?.manual ?: ""

    var kwhImage =
        if (statusMeter?.meterStatus == "Door Locked" || statusMeter?.meterStatus == "Meter Defective") {
            statusMeter?.imageKwhOrMd ?: ""
        } else {
            kwhMeter?.imageKwhOrMd ?: ""
        }
    if (kwhImage.startsWith("file:")) {
        kwhImage = Uri.parse(kwhImage).path ?: kwhImage
    }

    var mdReading =
        mdMeter?.readingKwh ?: ""

    val mdManualReading =
        mdMeter?.manual ?: ""

    var mdImage =
        mdMeter?.imageKwhOrMd ?: ""

    val pfReading =
        pfMeter?.readingKwh ?: ""

    val pfManualReading =
        pfMeter?.manual ?: ""

    var pfImage =
        pfMeter?.imageKwhOrMd ?: ""

    val kvahReading =
        kvahMeter?.readingKwh ?: ""

    val kvahManualReading =
        kvahMeter?.manual ?: ""

    var kvahImage =
        kvahMeter?.imageKwhOrMd ?: ""

    val eKwhReading =
        eKwhMeter?.readingKwh ?: ""

    val eKwhManualReading =
        eKwhMeter?.manual ?: ""

    val eKwhImage =
        eKwhMeter?.imageKwhOrMd ?: ""

    val eKvahReading =
        eKvahMeter?.readingKwh ?: ""

    val eKvahManualReading =
        eKvahMeter?.manual ?: ""

    val eKvahImage =
        eKvahMeter?.imageKwhOrMd ?: ""

    val status =
        statusMeter?.meterStatus ?: "OK"

    val mrRemarks =
        statusMeter?.remark ?: ""

    val containsPF =
        readings.contains("PF")

    val isSpecialStatus = status == "Door Locked" || status == "Meter Defective"
    val images = if (isSpecialStatus) {
        listOfNotNull(kwhImage.takeIf { it.isNotBlank() })
    } else {
        listOf(kwhImage, kvahImage, mdImage, pfImage).filter { it.isNotBlank() }
    }

    // ---------------------------------------------------------
    // CONSUMER
    // ---------------------------------------------------------

    // ---------------------------------------------------------
    // METER STATUS
    // ---------------------------------------------------------

    val meterStatus = statusMeter?.meterStatus
        ?.takeIf { it.isNotBlank() }
        ?: kwhMeter?.meterStatus?.takeIf { it.isNotBlank() }
        ?: "OK"

    val abnormality = statusMeter?.abnormalities ?: ""

    // ---------------------------------------------------------
    // REMARKS
    // ---------------------------------------------------------

    var showRemarksDialog by rememberSaveable {
        mutableStateOf(false)
    }

    var remarks by rememberSaveable {
        mutableStateOf(
            (if (isSpecialStatus) statusMeter?.remark else kwhMeter?.remark)
                ?.takeIf { it.isNotBlank() }
                ?: ""
        )
    }
    var showSpecialReasonDialog by rememberSaveable {
        mutableStateOf(false)
    }
    var showSpecialRetakeCamera by rememberSaveable {
        mutableStateOf(false)
    }
    // One set of inputs from the saved values, and one calculation: the cards show it and Submit
    // sends it. Frozen while submitting (Submit clears the answers just before the app closes).
    val currentInputs = SummaryInputs(
        readings = readings,
        status = status,
        abnormality = abnormality,
        kwhReading = kwhReading,
        kwhManualReading = kwhManualReading,
        mdReading = mdReading,
        mdManualReading = mdManualReading,
        pfReading = pfReading,
        pfManualReading = pfManualReading,
        kvahReading = kvahReading,
        kvahManualReading = kvahManualReading,
        eKwhReading = eKwhReading,
        eKwhManualReading = eKwhManualReading,
        eKvahReading = eKvahReading,
        eKvahManualReading = eKvahManualReading,
        meterKva = session.choice(ConsumerSession.KEY_KVA),
        meterPf = session.choice(ConsumerSession.KEY_PF),
        meterKvah = session.choice(ConsumerSession.KEY_KVAH),
        prevReading = prevReading,
        prevKvah = prevKvah
    )
    val frozen = remember { arrayOfNulls<Any>(2) }
    if (!isSubmitting || frozen[0] == null) {
        frozen[0] = currentInputs
        frozen[1] = session.analogFilled
    }
    val inputs = frozen[0] as SummaryInputs
    @Suppress("UNCHECKED_CAST")
    val analogFilled = frozen[1] as Set<String>
    // Null when it cannot be calculated (KVA not available with PF 0): Submit stops with a message.
    val computation = remember(inputs) { SummaryCalculator.computeOrNull(inputs) }
    val kvaIsCalculated = inputs.meterKva == ConsumerSession.KVA_NOT_AVAILABLE
    val pfIsCalculated = inputs.meterPf == ConsumerSession.PF_NOT_AVAILABLE
    val kvahIsCalculated = inputs.meterKvah == ConsumerSession.KVAH_NOT_AVAILABLE

    fun sendDataBack() {

        // A reading removed after Summary opened (changed to available, no photo) must be captured first.
        val required = StatusRules.required(activity.intent.extras?.getString("CATEGORY").orEmpty(), readings)
        if (!isSubmitting && !isSpecialStatus && !StatusRules.progress(liveConsumerData, required, isReadingPf = false).all) {
            Toast.makeText(context, context.tr("Please capture all required readings"), Toast.LENGTH_LONG).show()
            navController.popBackStack("status", false)
            return
        }
        if (computation == null) {
            Toast.makeText(context, context.tr("KVA cannot be calculated. Check the PF reading."), Toast.LENGTH_LONG).show()
            return
        }

        // One submit at a time: a second tap is ignored while the first is running.
        if (!summaryViewModel.tryStartSubmit()) return

        Log.d("SUMMARY_SUBMIT", "Starting sendDataBack()")

        val readingDate = Date().time.toString()

        // The same computation the cards show (from the saved values, never calculated twice).
        val kvaManual = computation.kvaManual
        val calculatedKva = computation.calculatedKva
        val kvahManual = computation.kvahManual
        val calculatedKvahh = computation.calculatedKvah

        val jsonBuilder = JsonBuilder()
        computation.readingsMap.forEach { (key, entry) ->
            jsonBuilder.addEnergyData(
                keyForEnergy = key,
                value = entry.value,
                exValue = entry.exValue,
                type = entry.type,
                remark = entry.remark,
                status = entry.status
            )
        }
        jsonBuilder.build()

        Log.d(
            "FINAL_JSON",
            jsonBuilder.toString()
        )

        val resultIntent = Intent().apply {
            type = "bsmrscan/meter"
            SummaryCalculator.resultExtras(
                computation = computation,
                latitude = latitude,
                longitude = longitude,
                consumerNo = consumerNo,
                status = status,
                remarks = remarks,
                readingsMapJson = jsonBuilder.toString()
            ).forEach { (key, value) ->
                @Suppress("UNCHECKED_CAST")
                when (value) {
                    is String -> putExtra(key, value)
                    is Array<*> -> putExtra(key, value as Array<String>)
                }
            }
        }

        // ---------------------------------------------------------
        // IMPORTANT:
        // IMAGE CLIPDATA IS SEPARATE
        // ---------------------------------------------------------

        /*
           Keep your existing image preparation code here.

           We should NOT remove this because the receiving app
           expects the images in ClipData in this order:

           0 = KWH
           1 = KVAH
           2 = MD
           3 = PF
           4 = EKWH
           5 = EKVAH
        */

        summaryViewModel.submit(
            preparer = SummaryImagePreparer(context, consumerNo) {
                (activity as MainActivity).getOutputDirectory()
            },
            kwhImage = kwhImage,
            kvahImage = kvahImage,
            mdImage = mdImage,
            pfImage = pfImage,
            latitude = latitude,
            longitude = longitude,
            onImageMissing = {
                Toast.makeText(context, context.tr("KWH image not found. Please retake the image."), Toast.LENGTH_LONG).show()
            },
            onImagesReady = { prepared ->
                // Stamped photo paths go into the upload record, as before.
                kwhImage = prepared.kwhImage
                kvahImage = prepared.kvahImage
                mdImage = prepared.mdImage
                pfImage = prepared.pfImage

                resultIntent.clipData = prepared.clipData

                resultIntent.flags =
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
            },
            buildAndSave = {
                val extras = activity.intent.extras
                val sectionCode = extras?.getString("SECTION_CODE").orEmpty()
                val section = viewModel.userRepository.getSectionData()
                    .firstOrNull { it.sectionCode == sectionCode }
                val mrPhone = activity.userPref.accessUserData.first()?.mrPhone.orEmpty()
                val meterType = session.meterType

                val meterData = SummaryRecord.meterData(
                    extra = { key -> extras?.getString(key) },
                    // Only the reader name is matched with spaces trimmed: the billing app sends
                    // "METER_READER_NAME " (trailing space). Every other extra is read as before.
                    readerName = SummaryRecord.extraByTrimmedKey(extras?.keySet().orEmpty(), "METER_READER_NAME") {
                        extras?.getString(it)
                    }.orEmpty(),
                    section = section,
                    sectionCode = sectionCode,
                    mrPhone = mrPhone,
                    meterType = meterType,
                    consumerNo = consumerNo,
                    consumerName = consumerName,
                    meterNo = meterNo,
                    prevReading = prevReading,
                    latitude = latitude,
                    longitude = longitude,
                    status = status,
                    abnormality = abnormality,
                    remarks = remarks,
                    kwhMeter = kwhMeter,
                    mdMeter = mdMeter,
                    pfMeter = pfMeter,
                    kvahMeter = kvahMeter,
                    kwhReading = kwhReading,
                    kwhManualReading = kwhManualReading,
                    kwhImage = kwhImage,
                    mdReading = mdReading,
                    kvaManual = kvaManual,
                    mdImage = mdImage,
                    pfReading = pfReading,
                    pfManualReading = pfManualReading,
                    pfImage = pfImage,
                    kvahReading = kvahReading,
                    kvahImage = kvahImage,
                    eKwhReading = eKwhReading,
                    eKwhManualReading = eKwhManualReading,
                    eKwhImage = eKwhImage,
                    eKvahReading = eKvahReading,
                    eKvahManualReading = eKvahManualReading,
                    eKvahImage = eKvahImage,
                    kvahManual = kvahManual,
                    calculatedKva = calculatedKva,
                    calculatedKvah = calculatedKvahh,
                    readingDate = readingDate,
                )

                viewModel.saveSummaryAndSync(meterData, consumerNo)
            },
            onDone = {
                activity.setResult(Activity.RESULT_OK, resultIntent)
                activity.finish()
            },
            onError = {
                Toast.makeText(context, context.tr("Could not submit. Please try again."), Toast.LENGTH_LONG).show()
            }
        )
    }

    Scaffold(

        containerColor = Color(0xFFF8F7F3),

        // =====================================================
        // TOP BAR
        // =====================================================

        topBar = {

            SummaryTopBar(consumerNo = consumerNo)
        },

        // =====================================================
        // BOTTOM SUBMIT
        // =====================================================

        bottomBar = {

            SummarySubmitBar(isSubmitting = isSubmitting, onSubmit = { sendDataBack() })
        }

    ) { innerPadding ->

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .verticalScroll(
                    rememberScrollState()
                )
        ) {

            // =================================================
            // STATUS CHIPS
            // =================================================

            SummaryStatusChips(isSpecialStatus = isSpecialStatus, meterStatus = meterStatus, images = images)

            if (isSpecialStatus) {
                SummarySpecialStatusDetails(
                    kwhImage = kwhImage,
                    abnormality = abnormality,
                    onRetake = { showSpecialRetakeCamera = true },
                    onChangeReason = { showSpecialReasonDialog = true },
                )
            } else {
                SummaryReadingsDetails(
                    images = images,
                    kwhMeter = kwhMeter, mdMeter = mdMeter, pfMeter = pfMeter, kvahMeter = kvahMeter,
                    kwhReading = kwhReading, kwhManualReading = kwhManualReading,
                    mdReading = mdReading, mdManualReading = mdManualReading,
                    pfReading = pfReading, pfManualReading = pfManualReading,
                    kvahReading = kvahReading, kvahManualReading = kvahManualReading,
                    kvaIsCalculated = kvaIsCalculated, pfIsCalculated = pfIsCalculated, kvahIsCalculated = kvahIsCalculated,
                    calculatedKva = computation?.calculatedKva.orEmpty(),
                    calculatedKvah = computation?.calculatedKvah.orEmpty(),
                    canEditMd = !("MD" in analogFilled && mdImage.isBlank()),
                    canEditPf = "PF" !in analogFilled,
                    canEditKvah = "KVAH" !in analogFilled,
                    onEdit = { route -> navController.navigate(route) },
                )
            }

            // =================================================
            // ADD REMARKS
            // =================================================

            SummaryRemarksButton(remarks = remarks, onClick = { showRemarksDialog = true })

            Spacer(
                modifier = Modifier.height(80.dp)
            )

            // =========================================================
            // REMARKS DIALOG
            // =========================================================

            if (showRemarksDialog) {

                SummaryRemarksDialog(
                    remarks = remarks,
                    onRemarksChange = { remarks = it },
                    onSave = {
                        if (isSpecialStatus) {
                            statusMeter?.let { meter ->
                                viewModel.tempMeterInsert(meter.copy(remark = remarks))
                            }
                        }
                        showRemarksDialog = false
                    },
                    onDismiss = { showRemarksDialog = false },
                )
            }


        }

    }

    if (showSpecialReasonDialog) {
        SummaryReasonDialog(
            status = status,
            abnormality = abnormality,
            onPick = { value ->
                statusMeter?.let { meter ->
                    viewModel.tempMeterInsert(
                        meter.copy(
                            abnormalities = value,
                            remark = remarks
                        )
                    )
                }
                showSpecialReasonDialog = false
            },
            onDismiss = { showSpecialReasonDialog = false },
        )
    }

    if (showSpecialRetakeCamera) {
        KwhCameraBottomSheet(
            onImageCaptured = { photoFile ->
                statusMeter?.let { meter ->
                    viewModel.tempMeterInsert(
                        meter.copy(
                            imageKwhOrMd = photoFile.absolutePath,
                            remark = remarks
                        )
                    )
                }
                showSpecialRetakeCamera = false
            },
            onDismiss = { showSpecialRetakeCamera = false },
            title = if (status == "Door Locked") "Door locked" else "Meter defective",
            subtitle = if (status == "Door Locked") "Photo of the premises" else "Photo of the meter",
            instruction = if (status == "Door Locked") {
                "Show the locked door or gate"
            } else {
                "Show the defective meter"
            },
            showReadingProgress = false,
            showAutoCaptureMessage = false
        )
    }
}
