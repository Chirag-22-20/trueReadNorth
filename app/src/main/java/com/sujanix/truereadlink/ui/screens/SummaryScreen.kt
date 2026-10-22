package com.sujanix.truereadlink.ui.screens

import JsonBuilder
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.content.FileProvider
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import android.widget.Toast
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.sujanix.truereadlink.data.model.MeterData
import com.sujanix.truereadlink.data.model.SummarySlideData
import com.sujanix.truereadlink.data.model.statusAbnormalities
import com.sujanix.truereadlink.ui.activity.MainActivity
import com.sujanix.truereadlink.ui.theme.Surface
import com.sujanix.truereadlink.ui.viewmodel.MLExecutionViewModel
import java.io.File
import java.io.FileOutputStream
import java.math.BigDecimal
import java.math.RoundingMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.plus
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
    val submitScope = rememberCoroutineScope()
    val meterPrefs = context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
    val kvaIsCalculated = meterPrefs.getString("meter_kva", "") == "KVANOT"
    val kvahIsCalculated = meterPrefs.getString("meter_kvah", "") == "KVAHNOT"
    val pfIsCalculated = meterPrefs.getString("meter_pf", "") == "PFNOT"

    val tempMeters by viewModel.tempGetMeter.observeAsState(emptyList())

    val currentConsumerData = tempMeters.filter {
        it.consumerNo == consumerNo
    }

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

    var mdManualReading =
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

    var kvahManualReading =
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

    var kvaManual : String = ""

    var calculatedKva : String = ""

    var kvahManual : String = ""

    var calculatedKvahh : String = ""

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
    var isSubmitting by rememberSaveable {
        mutableStateOf(false)
    }

    fun resolveStoredImage(path: String): File? {
        if (path.isBlank()) return null
        val uri = Uri.parse(path)
        val file = when (uri.scheme) {
            "file" -> uri.path?.let(::File)
            null, "" -> File(path)
            else -> null
        }
        return file?.takeIf { it.isFile && it.length() > 0L }
    }

    fun addLatLongToImageAtBottom(
        imagePath: String,
        lat: String,
        lng: String
    ): String {

        return try {
            val file = File(URI(imagePath))
            val original = BitmapFactory.decodeFile(file.absolutePath)

            val bitmap = original.copy(Bitmap.Config.ARGB_8888, true)
            val canvas = Canvas(bitmap)

            val sdf = SimpleDateFormat("dd-MM-yyyy HH:mm:ss", Locale.getDefault())
            val dateTime = sdf.format(Date())

            val text = "$dateTime|$lat|$lng|$consumerNo"

            val paintText = Paint().apply {
                color = android.graphics.Color.BLUE
                textSize = 12f
                typeface = Typeface.DEFAULT
                isAntiAlias = true
            }

            val paintBg = Paint().apply {
                color = android.graphics.Color.parseColor("#00FFFFFF")  // semi-transparent black
            }

            // Calculate text size & background height
            val padding = 20f
            val textWidth = paintText.measureText(text)
            val textHeight = paintText.fontMetrics.bottom - paintText.fontMetrics.top
            val bgTop = bitmap.height - textHeight - 2 * padding

            // Draw bottom bar
            canvas.drawRect(
                0f,
                bgTop,
                bitmap.width.toFloat(),
                bitmap.height.toFloat(),
                paintBg
            )

            // Draw text inside bar
            canvas.drawText(
                text,
                padding,
                bitmap.height - padding,
                paintText
            )
            val output = (activity as MainActivity).getOutputDirectory()
            val tempFile = File(output, file.name)

            FileOutputStream(tempFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 90, fos)
            }

            return tempFile.toURI().toString()

        } catch (e: Exception) {
            e.printStackTrace()
            imagePath
        }
    }

    fun resizeAndStoreImage(
        context: Context,
        srcUri: Uri,
        size: Int = 320
    ): Uri {

        val inputStream = context.contentResolver.openInputStream(srcUri)
            ?: throw IllegalArgumentException("Cannot open input stream")

        val original = BitmapFactory.decodeStream(inputStream)
        inputStream.close()

        val resized = Bitmap.createScaledBitmap(original, size, size, true)

        // ✅ INTERNAL STORAGE (filesDir)
        val dir = (activity as MainActivity).getOutputDirectory()

        val fileName = "resized_${System.currentTimeMillis()}.jpg"
        val outFile = File(dir, fileName)

        FileOutputStream(outFile).use { fos ->
            resized.compress(Bitmap.CompressFormat.JPEG, 90, fos)
        }

        // ✅ FileProvider with internal path
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile
        )

//        FileLogger.logFileState("RESIZED", outFile.toURI().toString())
    }

    fun sendDataBack() {

        Log.d("SUMMARY_SUBMIT", "Starting sendDataBack()")

        val readingDate = Date().time.toString()

        // ---------------------------------------------------------
        // OCR FLAGS — SAME LOGIC AS OLD FUNCTION
        // ---------------------------------------------------------

        val kwhOcrFlag =
            if (kwhReading == kwhManualReading) "O" else "U"

        val mdOcrFlag =
            if (mdReading == mdManualReading) "O" else "U"

        val pfOcrFlag =
            if (pfReading == pfManualReading) "O" else "U"

        val eKwhOcrFlag =
            if (eKwhReading == eKwhManualReading) "O" else "U"

        // ---------------------------------------------------------
        // JSON BUILDER
        // ---------------------------------------------------------

        val jsonBuilder = JsonBuilder()

        // ---------------------------------------------------------
        // SHARED PREFS
        // SAME PREF KEYS AS OLD FUNCTION
        // ---------------------------------------------------------

        val prefs = context.getSharedPreferences(
            "app_prefs",
            Context.MODE_PRIVATE
        )

        val meterMd =
            prefs.getString("meter_kva", "")

        val meterPf =
            prefs.getString("meter_pf", "")

        val meterKvah =
            prefs.getString("meter_kvah", "")

        // ---------------------------------------------------------
        // KVAH
        // ---------------------------------------------------------

        val typeKvah =
            if (meterKvah == "KVAHNOT") {
                "CALCULATED"
            } else {
                if (kvahManualReading == kvahReading) {
                    "AUTO"
                } else {
                    "MANUAL"
                }
            }

        if (!isSpecialStatus && meterKvah == "KVAHNOT") {
//            Log.d("FATAL", "SUMMERYFRAGMENT: ${kvahList.last().meterStatus}")
//            mrRemarks = mrRemarks + ",KVAH " + kvahList.last().remark
            val current = kvahManualReading.toFloatOrNull()
            val previous = prevReading.toFloatOrNull() ?: 0f
            val previousKvah = prevKvah.toFloatOrNull()
//            kvahOcrStatus = kvahList.last().kwhStatus

// Clean PF value
            val pfString = try {
                when {
                    pfManualReading.isNullOrBlank() -> "1.00"

                    pfManualReading.toString().contains(".") -> {
                        BigDecimal(pfManualReading.toString().trim())
                            .setScale(2, RoundingMode.DOWN)
                            .toPlainString()
                    }

                    else -> {
                        pfManualReading.toString().trim().toLong().toString()
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
                "1.00"
            }

            val pf = pfString.toFloatOrNull() ?: 1f

            if (current != null && previousKvah != null) {
                kvahManual = current.toString()
                val calculatedKvah = current - previous
                val kvahRecalculate = calculatedKvah / pf
                kvahManualReading = (kvahRecalculate + previousKvah).toInt().toString()
                calculatedKvahh = kvahManualReading
            }

//            Log.d("KVAHMANUALREading", kvahhManualReading.toString())

        }

        val kvahReadingForJson =
            if (kvahManualReading == kvahReading) {
                kvahReading
            } else {
                kvahManualReading
            }

        val statusKvah =
            if (kvahManualReading == kvahReading) 0 else 1

        val exValueKvah =
            if (kvahReading == "Not Found") "" else kvahReading
        // ---------------------------------------------------------
        // PF
        // ---------------------------------------------------------

        val typePF =
            if (meterPf == "PFNOT") {
                "CALCULATED"
            } else {
                if (pfManualReading == pfReading) {
                    "AUTO"
                } else {
                    "MANUAL"
                }
            }

        val pfValue =
            if (pfManualReading == pfReading) {
                pfReading
            } else {
                pfManualReading
            }

        // ---------------------------------------------------------
        // KWH
        // ---------------------------------------------------------

        val typeKwh =
            if (kwhManualReading == kwhReading) {
                "AUTO"
            } else {
                "MANUAL"
            }

        val kwhReadingForJson =
            if (kwhManualReading == kwhReading) {
                kwhReading
            } else {
                kwhManualReading
            }

        val statusKwh =
            if (kwhManualReading == kwhReading) 0 else 1

        val exValueKwh =
            if (kwhReading == "Not Found") "" else kwhReading

        // ---------------------------------------------------------
        // MD
        // ---------------------------------------------------------

        val typeMd =
            if (meterMd != "KVANOT") {
                if (mdManualReading == mdReading) {
                    "AUTO"
                } else {
                    "MANUAL"
                }
            } else {
                "CALCULATED"
            }

        if (
            !isSpecialStatus &&
            meterMd != null &&
            typeMd == "CALCULATED" &&
            mdManualReading.toFloatOrNull() != null &&
            (pfManualReading.isBlank() || pfManualReading.toFloatOrNull() != null)
        ) {
            if(pfManualReading != ""){
                mdManualReading =
                    (mdManualReading.toFloat() / pfManualReading.toString()
                        .toFloat()).toString()
                kvaManual = mdManualReading.toFloat().toString()
                mdManualReading = BigDecimal(mdManualReading)
                    .setScale(2, RoundingMode.DOWN)
                    .toPlainString()
                calculatedKva  = mdManualReading
                Log.i("MDMANUAL", "CAL")
            }
            else{
                Log.i("MDMANUAL", "NOT CAL")
                kvaManual = mdManualReading.toFloat().toString()
                mdManualReading = (mdManualReading.toFloat() / 0.9).toString()
                calculatedKva  = mdManualReading
            }
        }
        val kwValue =
            if (mdManualReading == mdReading) {
                mdReading
            } else {
                mdManualReading
            }

        val exValueKw =
            if (mdReading == "Not Found") "" else mdReading

        val statusKw =
            if (mdManualReading == mdReading) 0 else 1



        val exValuePf =
            if (pfManualReading == "Not Found") "" else pfReading

        val statusPf =
            if (pfManualReading == pfReading) 0 else 1

        // ---------------------------------------------------------
        // BUILD SAME READINGS_MAP
        // ---------------------------------------------------------

        if (kvahReading != "" && kvahManualReading != "" && kwhReading != "") {
            // ============================================================
            // KW COMBINATION
            // KWH + KW + KVAH
            // ============================================================
            if(containsPF)
            {
                if (readings.contains("KW")) {

                    jsonBuilder
                        .addEnergyData(
                            keyForEnergy = "KWH",
                            value = kwhReadingForJson!!,
                            exValue = exValueKwh!!,
                            type = typeKwh,
                            remark = abnormality ?: "",
                            status = statusKwh
                        )
                        .addKW(
                            value = kwValue!!,
                            type = typeMd,
                            exValue = exValueKw!!,
                            remark = abnormality ?: "",
                            status = statusKw
                        )
                        .addKVAH(
                            value = kvahReadingForJson!!,
                            exValue = exValueKvah!!,
                            type = typeKvah,
                            remark = abnormality ?: "",
                            status = statusKvah
                        )
                        .addPF(
                            value = pfValue!!,
                            type = typePF,
                            exValue = exValuePf!!,
                            remark = abnormality ?: "",
                            status = statusPf
                        )

                    Log.d("JSONDARA", jsonBuilder.toString())
                }


                // ============================================================
                // KVA COMBINATION
                // KWH + KVA + KVAH
                // ============================================================

                if (readings.contains("KVA")) {

                    jsonBuilder
                        .addEnergyData(
                            keyForEnergy = "KWH",
                            value = kwhReadingForJson!!,
                            exValue = exValueKwh!!,
                            type = typeKwh,
                            remark = abnormality ?: "",
                            status = statusKwh
                        )
                        .addKVA(
                            value = kwValue!!,
                            type = typeMd,
                            exValue = exValueKw!!,
                            remark = abnormality ?: "",
                            status = statusKw
                        )
                        .addKVAH(
                            value = kvahReadingForJson!!,
                            exValue = exValueKvah!!,
                            type = typeKvah,
                            remark = abnormality ?: "",
                            status = statusKvah
                        )
                        .addPF(
                            value = pfValue!!,
                            type = typePF,
                            exValue = exValuePf!!,
                            remark = abnormality ?: "",
                            status = statusPf
                        )

                    Log.d("JSONDARA", jsonBuilder.toString())
                }
            }
            else{
                if (readings.contains("KW")) {

                    jsonBuilder
                        .addEnergyData(
                            keyForEnergy = "KWH",
                            value = kwhReadingForJson!!,
                            exValue = exValueKwh!!,
                            type = typeKwh,
                            remark = abnormality ?: "",
                            status = statusKwh
                        )
                        .addKW(
                            value = kwValue!!,
                            type = typeMd,
                            exValue = exValueKw!!,
                            remark = abnormality ?: "",
                            status = statusKw
                        )
                        .addPF(
                            value = pfValue!!,
                            type = typePF,
                            exValue = exValuePf!!,
                            remark = abnormality ?: "",
                            status = statusPf
                        )
                        .addKVAH(
                            value = kvahReadingForJson!!,
                            exValue = exValueKvah!!,
                            type = typeKvah,
                            remark = abnormality ?: "",
                            status = statusKvah
                        )
                }
                if (readings.contains("KVA")) {

                    jsonBuilder
                        .addEnergyData(
                            keyForEnergy = "KWH",
                            value = kwhReadingForJson!!,
                            exValue = exValueKwh!!,
                            type = typeKwh,
                            remark = abnormality ?: "",
                            status = statusKwh
                        )
                        .addKVA(
                            value = kwValue!!,
                            type = typeMd,
                            exValue = exValueKw!!,
                            remark = abnormality ?: "",
                            status = statusKw
                        )
                        .addPF(
                            value = pfValue!!,
                            type = typePF,
                            exValue = exValuePf!!,
                            remark = abnormality ?: "",
                            status = statusPf
                        )
                        .addKVAH(
                            value = kvahReadingForJson!!,
                            exValue = exValueKvah!!,
                            type = typeKvah,
                            remark = abnormality ?: "",
                            status = statusKvah
                        )
                }
            }
        }

        if (readings.contains("KWH") && !readings.contains("KVAH")) {

            if (containsPF) {

                if (readings.contains("KW")) {

                    jsonBuilder
                        .addEnergyData(
                            keyForEnergy = "KWH",
                            value = kwhReadingForJson!!,
                            exValue = exValueKwh!!,
                            type = typeKwh,
                            remark = abnormality ?: "",
                            status = statusKwh
                        )
                        .addKW(
                            value = kwValue!!,
                            type = typeMd,
                            exValue = exValueKw!!,
                            remark = abnormality ?: "",
                            status = statusKw
                        )
                        .addPF(
                            value = pfValue!!,
                            type = typePF,
                            exValue = exValuePf!!,
                            remark = abnormality ?: "",
                            status = statusPf
                        )
                }

                if (readings.contains("KVA")) {

                    jsonBuilder
                        .addEnergyData(
                            keyForEnergy = "KWH",
                            value = kwhReadingForJson!!,
                            exValue = exValueKwh!!,
                            type = typeKwh,
                            remark = abnormality ?: "",
                            status = statusKwh
                        )
                        .addKVA(
                            value = kwValue!!,
                            type = typeMd,
                            exValue = exValueKw!!,
                            remark = abnormality ?: "",
                            status = statusKw
                        )
                        .addPF(
                            value = pfValue!!,
                            type = typePF,
                            exValue = exValuePf!!,
                            remark = abnormality ?: "",
                            status = statusPf
                        )
                }

                if (!readings.contains("KVA") && !readings.contains("KW")) {

                    jsonBuilder.addEnergyData(
                        keyForEnergy = "KWH",
                        value = kwhReadingForJson!!,
                        exValue = exValueKwh!!,
                        type = typeKwh,
                        remark = abnormality ?: "",
                        status = statusKwh
                    )
                }
            }
            else{
                if (readings.contains("KW")) {

                    jsonBuilder
                        .addEnergyData(
                            keyForEnergy = "KWH",
                            value = kwhReadingForJson!!,
                            exValue = exValueKwh!!,
                            type = typeKwh,
                            remark = abnormality ?: "",
                            status = statusKwh
                        )
                        .addKW(
                            value = kwValue!!,
                            type = typeMd,
                            exValue = exValueKw!!,
                            remark = abnormality ?: "",
                            status = statusKw
                        )
                        .addPF(
                            value = pfValue!!,
                            type = typePF,
                            exValue = exValuePf!!,
                            remark = abnormality ?: "",
                            status = statusPf
                        )
                        .addKVAH(
                            value = kvahReadingForJson!!,
                            exValue = exValueKvah!!,
                            type = typeKvah,
                            remark = abnormality ?: "",
                            status = statusKvah
                        )
                }


                // ============================================================
                // KVA COMBINATION
                // KWH + KVA + PF
                // ============================================================

                if (readings.contains("KVA")) {

                    jsonBuilder
                        .addEnergyData(
                            keyForEnergy = "KWH",
                            value = kwhReadingForJson!!,
                            exValue = exValueKwh!!,
                            type = typeKwh,
                            remark = abnormality ?: "",
                            status = statusKwh
                        )
                        .addKVA(
                            value = kwValue!!,
                            type = typeMd,
                            exValue = exValueKw!!,
                            remark = abnormality ?: "",
                            status = statusKw
                        )
                        .addPF(
                            value = pfValue!!,
                            type = typePF,
                            exValue = exValuePf!!,
                            remark = abnormality ?: "",
                            status = statusPf
                        )
                        .addKVAH(
                            value = kvahReadingForJson!!,
                            exValue = exValueKvah!!,
                            type = typeKvah,
                            remark = abnormality ?: "",
                            status = statusKvah
                        )

                }
            }
        }

        if (status == "Door Locked") {

            jsonBuilder
                .addEnergyData(
                    keyForEnergy = "KWH",
                    value = "",
                    exValue = "",
                    type = "",
                    remark = abnormality,
                    status = 0
                )
                .addKW(
                    value = "",
                    type = "",
                    exValue = "",
                    remark = abnormality,
                    status = 0
                )
                .addPF(
                    value = "",
                    type = "",
                    exValue = "",
                    remark = abnormality,
                    status = 0
                )
                .addKVAH(
                    value = "",
                    exValue = "",
                    type = "",
                    remark = abnormality,
                    status = 0
                )
                .addKVA(
                    value = "",
                    type = "",
                    exValue = "",
                    remark = abnormality,
                    status = 0
                )
        }

        if (status == "Meter Defective") {

            jsonBuilder
                .addEnergyData(
                    keyForEnergy = "KWH",
                    value = "",
                    exValue = "",
                    type = "",
                    remark = abnormality,
                    status = 0
                )
                .addKW(
                    value = "",
                    type = "",
                    exValue = "",
                    remark = abnormality,
                    status = 0
                )
                .addPF(
                    value = "",
                    type = "",
                    exValue = "",
                    remark = abnormality,
                    status = 0
                )
                .addKVAH(
                    value = "",
                    exValue = "",
                    type = "",
                    remark = abnormality,
                    status = 0
                )
                .addKVA(
                    value = "",
                    type = "",
                    exValue = "",
                    remark = abnormality,
                    status = 0
                )
        }

        else if (readings.contains("KVAH") && !readings.contains("KWH")) {
            if (containsPF) {
                if (readings.contains("KW")) {
                    jsonBuilder
                        .addEnergyData(
                            keyForEnergy = "KVAH",
                            value = kvahReadingForJson!!,
                            exValue = exValueKvah!!,
                            type = typeKvah,
                            remark = abnormality ?: "",
                            status = statusKvah
                        )
                        .addKW(
                            value = kwValue!!,
                            type = typeMd,
                            exValue = exValueKw!!,
                            remark = abnormality ?: "",
                            status = statusKw
                        )
                }

                if (readings.contains("KVA")) {
                    jsonBuilder
                        .addEnergyData(
                            keyForEnergy = "KVAH",
                            value = kvahReadingForJson!!,
                            exValue = exValueKvah!!,
                            type = typeKvah,
                            remark = abnormality ?: "",
                            status = statusKvah
                        )
                        .addKVA(
                            value = kwValue!!,
                            type = typeMd,
                            exValue = exValueKw!!,
                            remark = abnormality ?: "",
                            status = statusKw
                        )
                }
            }
            else{

                if (readings.contains("KW")) {
                    jsonBuilder
                        .addEnergyData(
                            keyForEnergy = "KVAH",
                            value = kwhReadingForJson!!,
                            exValue = exValueKwh!!,
                            type = typeKwh,
                            remark = abnormality ?: "",
                            status = statusKwh
                        )
                        .addKW(
                            value = kwValue!!,
                            type = typeMd,
                            exValue = exValueKw!!,
                            remark = abnormality ?: "",
                            status = statusKw
                        )
                        .addPF(
                            value = pfValue!!,
                            type = typePF,
                            exValue = exValuePf!!,
                            remark = abnormality ?: "",
                            status = statusPf
                        )
                }

                if (readings.contains("KVA")) {
                    jsonBuilder
                        .addEnergyData(
                            keyForEnergy = "KVAH",
                            value = kwhReadingForJson!!,
                            exValue = exValueKwh!!,
                            type = typeKwh,
                            remark = abnormality ?: "",
                            status = statusKwh
                        )
                        .addKVA(
                            value = kwValue!!,
                            type = typeMd,
                            exValue = exValueKw!!,
                            remark = abnormality ?: "",
                            status = statusKw
                        )
                        .addPF(
                            value = pfValue!!,
                            type = typePF,
                            exValue = exValuePf!!,
                            remark = abnormality ?: "",
                            status = statusPf
                        )
                }
            }
        }

        if (
            readings.size == 2 &&
            readings.contains("KWH") &&
            readings.contains("PF") &&
            eKwhReading.isNullOrEmpty() &&
            eKvahReading.isNullOrEmpty()
        )
        {
            jsonBuilder
                .addEnergyData(
                    keyForEnergy = "KWH",
                    value = kwhReadingForJson!!,
                    exValue = exValueKwh!!,
                    type = typeKwh,
                    remark = abnormality ?: "",
                    status = statusKwh
                )
                .addPF(
                    value = pfValue!!,
                    type = typePF,
                    exValue = exValuePf!!,
                    remark = abnormality ?: "",
                    status = statusPf
                )
        }
        jsonBuilder.build()

        Log.d(
            "FINAL_JSON",
            jsonBuilder.toString()
        )

        // ---------------------------------------------------------
        // INTENT
        // SAME EXTRAS AS OLD FUNCTION
        // ---------------------------------------------------------

        val resultIntent = Intent().apply {

            type = "bsmrscan/meter"

            putExtra("ABNORMALITY", abnormality)
            putExtra("LAT", latitude)
            putExtra("LON", longitude)
            putExtra("CONSUMER_NO", consumerNo)
            putExtra("METER_READING_STATUS", status)
            putExtra("REMARK", remarks)

            // KWH
            putExtra(
                "KWH_READING_VALUE",
                kwhReading
            )

            putExtra(
                "KWH_READING_MANUAL_VALUE",
                kwhManualReading
            )

            putExtra(
                "KWH_OCR_FLAG",
                kwhOcrFlag
            )

            // MD
            putExtra(
                "Max_Demand_READING_VALUE",
                mdReading
            )

            putExtra(
                "Max_Demand_READING_MANUAL_VALUE",
                mdManualReading
            )

            putExtra(
                "Max_Demand_OCR_FLAG",
                mdOcrFlag
            )

            // PF
            putExtra(
                "Power_Factor_READING_VALUE",
                pfReading
            )

            putExtra(
                "Power_Factor_READING_MANUAL_VALUE",
                pfManualReading
            )

            putExtra(
                "Power_Factor_OCR_FLAG",
                pfOcrFlag
            )

            // KVAH
            putExtra(
                "KVAH_READING_VALUE",
                kvahReading
            )

            putExtra(
                "KVAH_READING_MANUAL_VALUE",
                kvahManualReading
            )

            putExtra(
                "KVAH_OCR_FLAG",
                kwhOcrFlag
            )

            // EKWH
            if (eKwhReading.isNotEmpty()) {
                putExtra(
                    "EKWH_READING_VALUE",
                    eKwhReading
                )

                putExtra(
                    "EKWH_READING_MANUAL_VALUE",
                    eKwhManualReading
                )

                putExtra(
                    "EKWH_OCR_FLAG",
                    eKwhOcrFlag
                )
            }

            // EKVAH
            if (eKvahReading.isNotEmpty()) {
                putExtra(
                    "EKVAH_READING_VALUE",
                    eKvahReading
                )

                putExtra(
                    "EKVAH_READING_MANUAL_VALUE",
                    eKvahManualReading
                )
            }

            // -----------------------------------------------------
            // REQ_READING_VALUES
            // -----------------------------------------------------

            putExtra(
                "REQ_READING_VALUES",
                arrayOf(
                    "KWH_READING_VALUE",
                    "KWH_READING_MANUAL_VALUE",

                    "Max_Demand_READING_VALUE",
                    "Max_Demand_READING_MANUAL_VALUE",

                    "Power_Factor_READING_VALUE",
                    "Power_Factor_READING_MANUAL_VALUE",

                    "KVA_READING_VALUE",
                    "KVA_READING_MANUAL_VALUE",
                    "KVA_OCR_FLAG",

                    "KWH_OCR_FLAG",
                    "Max_Demand_OCR_FLAG",
                    "Power_Factor_OCR_FLAG",

                    "READINGS_MAP"
                )
            )

            putExtra(
                "READINGS_MAP",
                jsonBuilder.toString()
            )



            // -----------------------------------------------------
            // FINAL JSON
            // -----------------------------------------------------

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

        val originalFile = resolveStoredImage(kwhImage)
        if (originalFile == null) {
            Log.e("SUMMARY_IMAGE", "KWH image missing or unreadable: $kwhImage")
            Toast.makeText(context, "KWH image not found. Please retake the image.", Toast.LENGTH_LONG).show()
            return
        }

        val outputDirectory = (activity as MainActivity).getOutputDirectory()

        val safeFile = File(
            outputDirectory,
            "upload_kwh${
                java.text.SimpleDateFormat(
                    "yyyy-MM-dd-HH-mm-ss-SSS",
                    Locale.getDefault()
                ).format(Date())
            }.jpg"
        )
        originalFile.copyTo(safeFile, overwrite = true)

        kwhImage = if (safeFile.exists()) addLatLongToImageAtBottom(
            safeFile.toURI().toString(),
            latitude!!,
            longitude!!
        )
        else addLatLongToImageAtBottom(originalFile.toURI().toString(), latitude!!, longitude!!)

        Log.i("NEW_PATH", kwhImage.toString())

        val shareFile = File(
            outputDirectory,
            "share_kwh${
                java.text.SimpleDateFormat(
                    "yyyy-MM-dd-HH-mm-ss-SSS",
                    Locale.getDefault()
                ).format(Date())
            }.jpg"
        )
        safeFile.copyTo(shareFile, overwrite = true)

        val imageUri = FileProvider.getUriForFile(
            context,
            "com.sujanix.truereadlink.fileprovider",
            shareFile
        )
        val readings = readings


        // 1. KWH image index at 0.
        //val kwh = if (readingType =="KWH") imageUri else dummyImageUri
        Log.d("KWHHIMGG", kwhImage.toString())
        val kwhUri = resizeAndStoreImage(context, imageUri)
        val clipData =
            ClipData.newUri((activity as MainActivity).contentResolver, "null", kwhUri)

        // at index 1

        var kvahUri = if (resolveStoredImage(kvahImage) != null) {
            val kvahOriginal = resolveStoredImage(kvahImage)!!

            val kvahSafe = File(
                outputDirectory,
                "upload_kvah_${
                    java.text.SimpleDateFormat(
                        "yyyy-MM-dd-HH-mm-ss-SSS",
                        Locale.getDefault()
                    ).format(Date())
                }.jpg"
            )
            kvahOriginal.copyTo(kvahSafe, overwrite = true)

            kvahImage =
                if (kvahSafe.exists()) addLatLongToImageAtBottom(
                    kvahSafe.toURI().toString(),
                    latitude!!,
                    longitude!!
                )  // ⭐ store safe path
                else addLatLongToImageAtBottom(
                    kvahOriginal.toURI().toString(),
                    latitude!!,
                    longitude!!
                )

            val kvahShare = File(
                outputDirectory,
                "share_kvah_${
                    java.text.SimpleDateFormat(
                        "yyyy-MM-dd-HH-mm-ss-SSS",
                        Locale.getDefault()
                    ).format(Date())
                }.jpg"
            )
            kvahSafe.copyTo(kvahShare, overwrite = true)

            val imageUri2 = FileProvider.getUriForFile(
                context,
                "com.sujanix.truereadlink.fileprovider",
                kvahShare
            )
            resizeAndStoreImage(context, imageUri2)


//                clipData.addItem(ClipData.Item(imageUri2))
        } else null
        if (kvahUri != null) {
            clipData.addItem(ClipData.Item(kvahUri))
        } else {
            clipData.addItem(ClipData.Item(null as Uri?))
        }


//            val kvahIm = readings.contains("KVAH")
//            val kvah = if (kvahIm) imageUri2 else dummyImageUri

        // at index 2
        ///// temporaray changes ibshar


        val mdImages = if (resolveStoredImage(mdImage) != null) {
            val mdOriginal = resolveStoredImage(mdImage)!!
            val safeMDFile = File(
                outputDirectory,
                "upload_md${
                    java.text.SimpleDateFormat(
                        "yyyy-MM-dd-HH-mm-ss-SSS",
                        Locale.getDefault()
                    ).format(Date())
                }.jpg"
            )
            mdOriginal.copyTo(safeMDFile, overwrite = true)

            mdImage = if (safeMDFile.exists()) addLatLongToImageAtBottom(
                safeMDFile.toURI().toString(), latitude!!, longitude!!
            )
            else addLatLongToImageAtBottom(
                mdOriginal.toURI().toString(),
                latitude!!,
                longitude!!
            )
            Log.i("NEW_PATH", mdImage.toString())

            val shareMDFile = File(
                outputDirectory,
                "share_md${
                    java.text.SimpleDateFormat(
                        "yyyy-MM-dd-HH-mm-ss-SSS",
                        Locale.getDefault()
                    ).format(Date())
                }.jpg"
            )
            safeMDFile.copyTo(shareMDFile, overwrite = true)
            val mdImage = FileProvider.getUriForFile(
                context,
                "com.sujanix.truereadlink.fileprovider",
                shareMDFile
            )
            mdImage
//                resizeAndStoreImage(requireContext(),mdImage)
//                clipData.addItem(ClipData.Item(mdImage))
        } else null

        if (mdImages != null) {
            clipData.addItem(ClipData.Item(mdImages))
        } else {
            clipData.addItem(ClipData.Item(null as Uri?))
        }


        // at index 3
        val pfImages = if (resolveStoredImage(pfImage) != null) {
            val pfOriginal = resolveStoredImage(pfImage)!!
            val safePFFile = File(
                outputDirectory,
                "upload_pf${
                    java.text.SimpleDateFormat(
                        "yyyy-MM-dd-HH-mm-ss-SSS",
                        Locale.getDefault()
                    ).format(Date())
                }.jpg"
            )
            pfOriginal.copyTo(safePFFile, overwrite = true)

            pfImage = if (safePFFile.exists()) addLatLongToImageAtBottom(
                safePFFile.toURI().toString(), latitude!!, longitude!!
            )
            else addLatLongToImageAtBottom(
                pfOriginal.toURI().toString(),
                latitude!!,
                longitude!!
            )
            Log.i("NEW_PATH", pfImage.toString())

            val sharePFFile = File(
                outputDirectory,
                "share_pf${
                    java.text.SimpleDateFormat(
                        "yyyy-MM-dd-HH-mm-ss-SSS",
                        Locale.getDefault()
                    ).format(Date())
                }.jpg"
            )
            safePFFile.copyTo(sharePFFile, overwrite = true)
            val pfImage = FileProvider.getUriForFile(
                context,
                "com.sujanix.truereadlink.fileprovider",
                sharePFFile
            )
            pfImage
//                resizeAndStoreImage(requireContext(),pfImage)
//                clipData.addItem(ClipData.Item(pfImage))
        } else null
        if (pfImages != null) {
            clipData.addItem(ClipData.Item(pfImages))
        } else {
            clipData.addItem(ClipData.Item(null as Uri?))
        }


        resultIntent.clipData = clipData

        resultIntent.flags =
            Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_READ_URI_PERMISSION

        // ---------------------------------------------------------
        // RETURN TO CALLING APPLICATION
        // ---------------------------------------------------------

        if (isSubmitting) return
        isSubmitting = true

        submitScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val extras = activity.intent.extras
                    val sectionCode = extras?.getString("SECTION_CODE").orEmpty()
                    val section = viewModel.userRepository.getSectionData()
                        .firstOrNull { it.sectionCode == sectionCode }
                    val mrPhone = activity.userPref.accessUserData.first()?.mrPhone.orEmpty()
                    val meterType = context.getSharedPreferences(
                        "app_prefs",
                        Context.MODE_PRIVATE
                    ).getString("meter_type", "").orEmpty()

                    val meterData = MeterData(
                        descom = extras?.getString("BOARD_CODE") ?: "N/A",
                        zone = section?.zone.orEmpty(),
                        circle = section?.circleName.orEmpty(),
                        division = section?.divisionName.orEmpty(),
                        BA_PreviousReadingStatus = kvahMeter?.kwhStatus.orEmpty(),
                        BA_Bill_DATE = meterType,
                        BA_Div = section?.divisionCode.orEmpty(),
                        BA_AgencyID = extras?.getString("AGENCY_ID").orEmpty(),
                        subDivision = section?.subDivOrTown.orEmpty(),
                        subDivisionCode = extras?.getString("SUB_DIVISION_CODE").orEmpty(),
                        section = sectionCode,
                        mrUnit = extras?.getString("AREA_CODE").orEmpty(),
                        areaCode = extras?.getString("AREA_CODE").orEmpty(),
                        billingAgencyName = section?.agencyName.orEmpty(),
                        billingAgencyType = section?.agencyCode.orEmpty(),
                        mrId = extras?.getString("METER_READER_ID").orEmpty(),
                        mrPhone = mrPhone,
                        consumerAcNo = consumerNo,
                        consumerName = consumerName,
                        tariffCategory = extras?.getString("CATEGORY").orEmpty(),
                        meterNo = meterNo,
                        meterPhase = extras?.getString("PHASE").orEmpty(),
                        preReading = prevReading,
                        preMdReading = "",
                        prevPfReading = kwhMeter?.abnormalities.orEmpty(),
                        prevReadingDate = extras?.getString("PREV_READING_DATE").orEmpty(),
                        latitude = latitude,
                        longitude = longitude,
                        presentMeterStatus = status,
                        abnormality = abnormality,
                        mrRemark = remarks,
                        ocrKwhStatus = kwhMeter?.kwhStatus.orEmpty(),
                        ocrKwhReading = kwhReading,
                        kwhManualReading = kwhManualReading,
                        kwhOcrException = kwhMeter?.exceptions.orEmpty(),
                        kwhImage = kwhImage,
                        ocrMdStatus = mdMeter?.kwhStatus.orEmpty(),
                        ocrMdReading = mdReading,
                        mdManualReading = kvaManual,
                        mdOcrException = mdMeter?.exceptions.orEmpty(),
                        mdImage = mdImage,
                        ocrPfStatus = pfMeter?.kwhStatus.orEmpty(),
                        presentPf = pfReading,
                        pfManualReading = pfManualReading,
                        pfOcrException = pfMeter?.exceptions.orEmpty(),
                        pfImage = pfImage,
                        modelVersion = "7.2.13 SB",
                        phone_maker = Build.MANUFACTURER + Build.MODEL,
                        androidVersion = Build.VERSION.RELEASE.orEmpty(),
                        readingDate = readingDate,
                        cameraResolution = "3.1",
                        qcRequired = "Yes",
                        preReadingUnit = extras?.getString("SCAN_TYPE") ?: "KWH",
                        dtc = kwhMeter?.meterStatus.orEmpty(),
                        feederName = kwhMeter?.remark.orEmpty(),
                        consumerAddress = kwhMeter?.evOk.orEmpty(),
                        consumerPhone = mdMeter?.evOk.orEmpty(),
                        villageName = pfMeter?.evOk.orEmpty(),
                        Kvah_Reading = kvahReading,
                        Kvah_Image = kvahImage,
                        isSpoof = kwhMeter?.isSpoof ?: false,
                        eKwh_Image = eKwhImage,
                        ekwhManualReading = eKwhManualReading,
                        ocrEKwhReading = eKwhReading,
                        eKvah_Image = eKvahImage,
                        eKvahManualReading = eKvahManualReading,
                        ocrEKvahReading = eKvahReading,
                        manualKvah = kvahManual,
                        calculatedKva = calculatedKva,
                        calculatedKvah = calculatedKvahh
                    )

                    viewModel.saveSummaryAndSync(meterData, consumerNo)
                }

                activity.setResult(Activity.RESULT_OK, resultIntent)
                activity.finish()
            } catch (e: Exception) {
                Log.e("SUMMARY_SUBMIT", "Failed to save or sync summary", e)
                isSubmitting = false
            }
        }
    }

    Scaffold(

        containerColor = Color(0xFFF8F7F3),

        // =====================================================
        // TOP BAR
        // =====================================================

        topBar = {

            Surface(
                color = Color(0xFFF8F7F3)
            ) {

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = 16.dp,
                            end = 16.dp,
                            top = 9.dp,
                            bottom = 9.dp
                        )
                ) {

                    Text(
                        text = "Review & submit",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF17212B)
                    )

                    Spacer(
                        modifier = Modifier.height(2.dp)
                    )

                    Text(
                        text = "TestSujanix · $consumerNo",
                        fontSize = 11.sp,
                        color = Color(0xFF777777)
                    )
                }
            }
        },

        // =====================================================
        // BOTTOM SUBMIT
        // =====================================================

        bottomBar = {

            Surface(
                color = Color(0xFFF8F7F3),
                shadowElevation = 8.dp
            ) {

                Button(
                    onClick = {
                        sendDataBack()
                    },
                    enabled = !isSubmitting,

                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = 2.dp,
                            vertical = 7.dp
                        )
                        .height(43.dp),

                    shape = RoundedCornerShape(10.dp),

                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF62625F),
                        contentColor = Color.White
                    )
                ) {

                    Icon(
                        imageVector = Icons.Outlined.Send,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )

                    Spacer(
                        modifier = Modifier.width(7.dp)
                    )

                    Text(
                        text = if (isSubmitting) "Saving…" else "Submit",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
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

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = 2.dp,
                        vertical = 4.dp
                    ),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SummaryStatusChip(
                    icon = if (isSpecialStatus) "▣" else "✓",
                    text = if (
                        meterStatus.equals(
                            "YES",
                            ignoreCase = true
                        ) ||
                        meterStatus.equals(
                            "OK",
                            ignoreCase = true
                        ) ||
                        meterStatus.equals(
                            "Meter OK",
                            ignoreCase = true
                        )
                    ) {
                        "Meter OK"
                    } else {
                        meterStatus
                    },
                    backgroundColor = if (isSpecialStatus) Color(0xFFFFF1D8) else Color(0xFFE1F1E8),
                    contentColor = if (isSpecialStatus) Color(0xFF8B5A00) else Color(0xFF14734A)
                )

                SummaryStatusChip(
                    icon = "▣",
                    text = if (images.size == 1) "1 photo" else "${images.size} photos",
                    backgroundColor = Color(0xFFF4F1EB),
                    contentColor = Color(0xFF555555)
                )
            }

            if (isSpecialStatus) {
                Spacer(modifier = Modifier.height(8.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(142.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF202427))
                ) {
                    if (kwhImage.isNotBlank()) {
                        AsyncImage(
                            model = Uri.fromFile(File(kwhImage)),
                            contentDescription = "Photo of the premises",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    }

                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp),
                        shape = RoundedCornerShape(18.dp),
                        color = Color(0xFFE1F1E8)
                    ) {
                        Text(
                            text = "✓  Photo added",
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            color = Color(0xFF14734A),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    OutlinedButton(
                        onClick = { showSpecialRetakeCamera = true },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp),
                        shape = RoundedCornerShape(9.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text("↻  Retake", fontSize = 12.sp)
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Details",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF17212B)
                )
                Spacer(modifier = Modifier.height(7.dp))

                val reasonTitle = when {
                    abnormality.equals("Door Locked", ignoreCase = true) -> "Door locked"
                    else -> statusAbnormalities.firstOrNull {
                        it.value.equals(abnormality, ignoreCase = true)
                    }?.name ?: abnormality.ifBlank { "Reason not selected" }
                }

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showSpecialReasonDialog = true },
                    shape = RoundedCornerShape(12.dp),
                    colors = androidx.compose.material3.CardDefaults.cardColors(
                        containerColor = Color.White
                    ),
                    border = BorderStroke(1.dp, Color(0xFFE8E5DF))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("ⓘ", color = Color(0xFF8B5A00), fontSize = 18.sp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(reasonTitle, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text("Reason · tap to change", fontSize = 11.sp, color = Color(0xFF777777))
                        }
                        Text("›", fontSize = 22.sp, color = Color(0xFF6A6A68))
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = androidx.compose.material3.CardDefaults.cardColors(
                        containerColor = Color.White
                    ),
                    border = BorderStroke(1.dp, Color(0xFFE8E5DF))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("⊘", color = Color(0xFF777777), fontSize = 18.sp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("No readings", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text("Meter not accessible on this visit", fontSize = 11.sp, color = Color(0xFF777777))
                        }
                    }
                }
            } else {
            // =================================================
            // PHOTO STRIP
            // =================================================
            Spacer(
                modifier = Modifier.height(13.dp)
            )
            if (images.isNotEmpty()) {

                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(125.dp),

                    horizontalArrangement =
                        Arrangement.spacedBy(8.dp),

                    contentPadding = PaddingValues(
                        start = 2.dp,
                        end = 2.dp
                    )
                ) {

                    items(
                        items = images
                    ) { imagePath ->

                        AsyncImage(
                            model = Uri.parse(imagePath).let { imageUri ->
                                when (imageUri.scheme) {
                                    "file", "content" -> imageUri
                                    else -> File(imagePath)
                                }
                            },
                            contentDescription = "Meter image",

                            modifier = Modifier
                                .width(180.dp)
                                .fillMaxHeight()
                                .clip(
                                    RoundedCornerShape(12.dp)
                                ),

                            contentScale = ContentScale.Crop
                        )
                    }
                }
            }

            Spacer(
                modifier = Modifier.height(13.dp)
            )

            // =================================================
            // READINGS
            // =================================================

            Text(
                text = "Readings",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF17212B),
                modifier = Modifier.padding(
                    horizontal = 2.dp
                )
            )

            Spacer(
                modifier = Modifier.height(7.dp)
            )

            // =================================================
            // KWH
            // =================================================

            if (kwhMeter != null) {

                SummaryReadingCard(
                    icon = "ϟ",
                    title = "kWh",
                    value = displayedReading(kwhReading, kwhManualReading),
                    unit = "kWh",
                    isOcr = isOcrReading(kwhReading, kwhManualReading),

                    onEdit = {
                        navController.navigate(
                            "kwh"
                        )
                    }
                )

                Spacer(
                    modifier = Modifier.height(8.dp)
                )
            }

            // =================================================
            // MD
            // =================================================

            if (mdMeter != null) {

                SummaryReadingCard(
                    icon = "◉",
                    title = "Maximum demand",
                    value = displayedReading(mdReading, mdManualReading),
                    unit = "kW",
                    isOcr = isOcrReading(mdReading, mdManualReading),
                    sourceLabel = if (kvaIsCalculated) "Calculated" else null,

                    onEdit = {
                        navController.navigate(
                            "md"
                        )
                    }
                )

                Spacer(
                    modifier = Modifier.height(8.dp)
                )
            }

            // =================================================
            // PF
            // =================================================

            if (pfMeter != null) {

                SummaryReadingCard(
                    icon = "ƒx",
                    title = "Power factor",
                    value = displayedReading(pfReading, pfManualReading),
                    unit = "",

                    isOcr = isOcrReading(pfReading, pfManualReading),
                    sourceLabel = if (pfIsCalculated) "Calculated" else null,

                    onEdit = {
                        navController.navigate(
                            "pf"
                        )
                    }
                )
            }
            Spacer(
                modifier = Modifier.height(12.dp)
            )

            if (kvahMeter != null) {

                SummaryReadingCard(
                    icon = "ƒx",
                    title = "Kvah",
                    value = displayedReading(kvahReading, kvahManualReading),
                    unit = "",

                    isOcr = isOcrReading(kvahReading, kvahManualReading),
                    sourceLabel = if (kvahIsCalculated) "Calculated" else null,

                    onEdit = {
                        navController.navigate(
                            "pf"
                        )
                    }
                )
            }
            Spacer(
                modifier = Modifier.height(12.dp)
            )


            // =================================================
            // AUTOMATIC PHOTO CHECK
            // =================================================

            Row(
                modifier = Modifier.padding(
                    horizontal = 5.dp
                ),
                verticalAlignment =
                    Alignment.CenterVertically
            ) {

                Text(
                    text = "✧",
                    fontSize = 16.sp,
                    color = Color(0xFF59615E)
                )

                Spacer(
                    modifier = Modifier.width(5.dp)
                )

                Text(
                    text = "Photos are checked for exceptions automatically",
                    fontSize = 10.sp,
                    color = Color(0xFF707570)
                )
            }

            Spacer(
                modifier = Modifier.height(8.dp)
            )
            }

            // =================================================
            // ADD REMARKS
            // =================================================

            OutlinedButton(
                onClick = {
                    showRemarksDialog = true
                },

                modifier = Modifier
                    .height(34.dp)
                    .padding(start = 2.dp),

                shape = RoundedCornerShape(8.dp),

                border = BorderStroke(
                    1.dp,
                    Color(0xFFD7D3CC)
                ),

                contentPadding = PaddingValues(
                    horizontal = 10.dp
                )
            ) {

                Icon(
                    imageVector =
                        Icons.Outlined.EditNote,

                    contentDescription = null,

                    modifier = Modifier.size(15.dp)
                )

                Spacer(
                    modifier = Modifier.width(5.dp)
                )

                Text(
                    text = if (remarks.isBlank()) {
                        "Add remarks"
                    } else {
                        "Edit remarks"
                    },
                    fontSize = 11.sp
                )
            }

            Spacer(
                modifier = Modifier.height(80.dp)
            )

            // =========================================================
            // REMARKS DIALOG
            // =========================================================

            if (showRemarksDialog) {

                AlertDialog(

                    onDismissRequest = {
                        showRemarksDialog = false
                    },

                    title = {
                        Text(
                            text = "Add remarks"
                        )
                    },

                    text = {

                        OutlinedTextField(
                            value = remarks,

                            onValueChange = {
                                remarks = it
                            },

                            modifier = Modifier.fillMaxWidth(),

                            placeholder = {
                                Text("Enter remarks")
                            },

                            minLines = 3
                        )
                    },

                    confirmButton = {

                        TextButton(
                            onClick = {
                                if (isSpecialStatus) {
                                    statusMeter?.let { meter ->
                                        viewModel.tempMeterInsert(meter.copy(remark = remarks))
                                    }
                                }
                                showRemarksDialog = false
                            }
                        ) {
                            Text("Save")
                        }
                    },

                    dismissButton = {

                        TextButton(
                            onClick = {
                                showRemarksDialog = false
                            }
                        ) {
                            Text("Cancel")
                        }
                    }
                )
            }


        }

    }

    if (showSpecialReasonDialog) {
        val selectableReasons = buildList {
            if (status == "Door Locked") {
                add("Door locked" to "Door Locked")
            }
            statusAbnormalities.forEach { reason ->
                add(reason.name to reason.value)
            }
        }

        AlertDialog(
            onDismissRequest = { showSpecialReasonDialog = false },
            title = { Text("Change reason") },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    selectableReasons.forEach { (title, value) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    statusMeter?.let { meter ->
                                        viewModel.tempMeterInsert(
                                            meter.copy(
                                                abnormalities = value,
                                                remark = remarks
                                            )
                                        )
                                    }
                                    showSpecialReasonDialog = false
                                }
                                .padding(vertical = 11.dp, horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = title,
                                modifier = Modifier.weight(1f),
                                fontSize = 14.sp
                            )
                            if (value.equals(abnormality, ignoreCase = true)) {
                                Text("✓", color = Color(0xFF14734A))
                            }
                        }
                    }
                }
            },
            confirmButton = {}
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

@Composable
private fun SummaryStatusChip(
    icon: String,
    text: String,
    backgroundColor: Color,
    contentColor: Color
) {

    Surface(
        shape = RoundedCornerShape(7.dp),
        color = backgroundColor
    ) {

        Row(
            modifier = Modifier.padding(
                horizontal = 9.dp,
                vertical = 5.dp
            ),
            verticalAlignment =
                Alignment.CenterVertically
        ) {

            Text(
                text = icon,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = contentColor
            )

            Spacer(
                modifier = Modifier.width(5.dp)
            )

            Text(
                text = text,
                fontSize = 11.sp,
                color = contentColor
            )
        }
    }
}

@Composable
private fun displayedReading(ocrReading: String, manualReading: String): String =
    manualReading.takeIf { it.isNotBlank() && it != ocrReading } ?: ocrReading

private fun isOcrReading(ocrReading: String, manualReading: String): Boolean =
    manualReading.isBlank() || manualReading == ocrReading

@Composable
private fun SummaryReadingCard(
    icon: String,
    title: String,
    value: String,
    unit: String,
    isOcr: Boolean,
    sourceLabel: String? = null,
    onEdit: () -> Unit
) {

    Surface(
        modifier = Modifier.fillMaxWidth(),

        shape = RoundedCornerShape(12.dp),

        color = Color.White,

        border = BorderStroke(
            1.dp,
            Color(0xFFE5E2DC)
        )
    ) {

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = 10.dp,
                    end = 7.dp,
                    top = 10.dp,
                    bottom = 10.dp
                ),

            verticalAlignment =
                Alignment.CenterVertically
        ) {

            // ---------------------------------------------
            // ICON
            // ---------------------------------------------

            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(
                        RoundedCornerShape(9.dp)
                    )
                    .background(
                        Color(0xFFF8F6F1)
                    ),

                contentAlignment =
                    Alignment.Center
            ) {

                Text(
                    text = icon,
                    fontSize = 14.sp,
                    color = Color(0xFF555555)
                )
            }

            Spacer(
                modifier = Modifier.width(11.dp)
            )

            // ---------------------------------------------
            // READING
            // ---------------------------------------------

            Column(
                modifier = Modifier.weight(1f)
            ) {

                Text(
                    text = title,
                    fontSize = 11.sp,
                    color = Color(0xFF777777)
                )

                Spacer(
                    modifier = Modifier.height(2.dp)
                )

                Row(
                    verticalAlignment =
                        Alignment.Bottom
                ) {

                    Text(
                        text = value.ifBlank {
                            "Not Found"
                        },

                        fontSize = 16.sp,

                        fontWeight =
                            FontWeight.Medium,

                        color =
                            if (value.isBlank()) {
                                Color(0xFFC62828)
                            } else {
                                Color(0xFF17212B)
                            }
                    )

                    if (
                        unit.isNotBlank() &&
                        value.isNotBlank()
                    ) {

                        Spacer(
                            modifier = Modifier.width(5.dp)
                        )

                        Text(
                            text = unit,
                            fontSize = 12.sp,
                            color = Color(0xFF555555),
                            modifier = Modifier.padding(
                                bottom = 1.dp
                            )
                        )
                    }
                }
            }

            // ---------------------------------------------
            // Reading source badge
            // ---------------------------------------------

            if (isOcr && sourceLabel == null) {

                Surface(
                    shape = RoundedCornerShape(5.dp),
                    color = Color(0xFFE0F1E7)
                ) {

                    Text(
                        text = "✓ OCR",

                        fontSize = 9.sp,

                        color =
                            Color(0xFF14734A),

                        modifier = Modifier.padding(
                            horizontal = 7.dp,
                            vertical = 4.dp
                        )
                    )
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(5.dp),
                    color = Color(0xFFFCE3E3)
                ) {
                    Text(
                        text = "✎ ${sourceLabel ?: "Manual"}",
                        fontSize = 9.sp,
                        color = Color(0xFFC62828),
                        modifier = Modifier.padding(
                            horizontal = 7.dp,
                            vertical = 4.dp
                        )
                    )
                }

                Spacer(
                    modifier = Modifier.width(8.dp)
                )
            }

            if (isOcr) {
                Spacer(modifier = Modifier.width(8.dp))
            }

            // ---------------------------------------------
            // EDIT
            // ---------------------------------------------

            IconButton(
                onClick = onEdit,

                modifier = Modifier.size(30.dp)
            ) {

                Icon(
                    imageVector =
                        Icons.Outlined.Edit,

                    contentDescription =
                        "Edit $title",

                    tint =
                        Color(0xFF17212B),

                    modifier =
                        Modifier.size(17.dp)
                )
            }
        }
    }
}
