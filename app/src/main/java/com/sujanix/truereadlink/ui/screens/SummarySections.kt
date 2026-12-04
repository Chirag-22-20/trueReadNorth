package com.sujanix.truereadlink.ui.screens

import com.sujanix.truereadlink.ui.i18n.tr

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.sujanix.truereadlink.data.local.entity.Meter
import com.sujanix.truereadlink.data.model.statusAbnormalities
import com.sujanix.truereadlink.ui.theme.Surface
import java.io.File

/* Summary screen sections. Moved out of SummaryScreen unchanged; they hold no state of their own
 * (everything they show or change comes from SummaryScreen through the parameters). */

@Composable
internal fun SummaryTopBar(consumerNo: String) {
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
                text = tr("Review & submit"),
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
}

@Composable
internal fun SummarySubmitBar(isSubmitting: Boolean, onSubmit: () -> Unit) {
    Surface(
        color = Color(0xFFF8F7F3),
        shadowElevation = 8.dp
    ) {

        Button(
            onClick = {
                onSubmit()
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
                text = if (isSubmitting) tr("Saving…") else tr("Submit"),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
internal fun SummaryStatusChips(isSpecialStatus: Boolean, meterStatus: String, images: List<String>) {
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
            text = if (images.size == 1) tr("1 photo") else tr("%1\$d photos", images.size),
            backgroundColor = Color(0xFFF4F1EB),
            contentColor = Color(0xFF555555)
        )
    }
}

/** Door locked / meter defective: the photo, the reason and "No readings". */
@Composable
internal fun ColumnScope.SummarySpecialStatusDetails(
    kwhImage: String,
    abnormality: String,
    onRetake: () -> Unit,
    onChangeReason: () -> Unit,
) {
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
                contentDescription = tr("Photo of the premises"),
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
                text = tr("✓  Photo added"),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                color = Color(0xFF14734A),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
        }

        OutlinedButton(
            onClick = { onRetake() },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(8.dp),
            shape = RoundedCornerShape(9.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Text(tr("↻  Retake"), fontSize = 12.sp)
        }
    }

    Spacer(modifier = Modifier.height(16.dp))
    Text(
        text = tr("Details"),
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
            .clickable { onChangeReason() },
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
                Text(tr(reasonTitle), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(tr("Reason · tap to change"), fontSize = 11.sp, color = Color(0xFF777777))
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
                Text(tr("No readings"), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(tr("Meter not accessible on this visit"), fontSize = 11.sp, color = Color(0xFF777777))
            }
        }
    }
}

/** Normal visit: photo strip, the reading cards and the photo-check note. */
@Composable
internal fun ColumnScope.SummaryReadingsDetails(
    images: List<String>,
    kwhMeter: Meter?, mdMeter: Meter?, pfMeter: Meter?, kvahMeter: Meter?,
    kwhReading: String, kwhManualReading: String,
    mdReading: String, mdManualReading: String,
    pfReading: String, pfManualReading: String,
    kvahReading: String, kvahManualReading: String,
    kvaIsCalculated: Boolean, pfIsCalculated: Boolean, kvahIsCalculated: Boolean,
    /** From the Submit calculation; blank when there is none. */
    calculatedKva: String = "", calculatedKvah: String = "",
    /** False for values filled for an analog meter: no pencil. */
    canEditMd: Boolean = true, canEditPf: Boolean = true, canEditKvah: Boolean = true,
    onEdit: (route: String) -> Unit,
) {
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
                    contentDescription = tr("Meter image"),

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
        text = tr("Readings"),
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
                onEdit(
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
        val showKva = kvaIsCalculated && calculatedKva.isNotBlank()

        SummaryReadingCard(
            icon = "◉",
            title = tr("Maximum demand"),
            value = if (showKva) calculatedKva else displayedReading(mdReading, mdManualReading),
            unit = if (showKva) "kVA" else "kW",
            isOcr = isOcrReading(mdReading, mdManualReading),
            sourceLabel = if (kvaIsCalculated) tr("Calculated") else null,
            calculatedFrom = if (showKva) displayedReading(mdReading, mdManualReading) + " kW" else null,
            canEdit = canEditMd,

            onEdit = {
                onEdit(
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
            title = tr("Power factor"),
            value = displayedReading(pfReading, pfManualReading),
            unit = "",

            isOcr = isOcrReading(pfReading, pfManualReading),
            sourceLabel = if (pfIsCalculated) tr("Calculated") else null,
            canEdit = canEditPf,

            onEdit = {
                onEdit(
                    "pf"
                )
            }
        )
    }
    Spacer(
        modifier = Modifier.height(12.dp)
    )

    if (kvahMeter != null) {
        val showKvah = kvahIsCalculated && calculatedKvah.isNotBlank()

        SummaryReadingCard(
            icon = "ƒx",
            title = "Kvah",
            value = if (showKvah) calculatedKvah else displayedReading(kvahReading, kvahManualReading),
            // Not on the meter and not calculated: the saved value is the kWh reading.
            unit = if (showKvah) "kVAh" else if (kvahIsCalculated) "kWh" else "",

            isOcr = isOcrReading(kvahReading, kvahManualReading),
            sourceLabel = if (kvahIsCalculated) tr("Calculated") else null,
            calculatedFrom = if (showKvah) displayedReading(kvahReading, kvahManualReading) + " kWh" else null,
            canEdit = canEditKvah,

            // Was "pf" (copy of the PF card), so the kVAh pencil opened the PF screen.
            onEdit = {
                onEdit(
                    "kvah"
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
            text = tr("Photos are checked for exceptions automatically"),
            fontSize = 10.sp,
            color = Color(0xFF707570)
        )
    }

    Spacer(
        modifier = Modifier.height(8.dp)
    )
}

@Composable
internal fun SummaryRemarksButton(remarks: String, onClick: () -> Unit) {
    OutlinedButton(
        onClick = {
            onClick()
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
}

@Composable
internal fun SummaryRemarksDialog(
    remarks: String,
    onRemarksChange: (String) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(

        onDismissRequest = {
            onDismiss()
        },

        title = {
            Text(
                text = tr("Add remarks")
            )
        },

        text = {

            OutlinedTextField(
                value = remarks,

                onValueChange = {
                    onRemarksChange(it)
                },

                modifier = Modifier.fillMaxWidth(),

                placeholder = {
                    Text(tr("Enter remarks"))
                },

                minLines = 3
            )
        },

        confirmButton = {

            TextButton(
                onClick = {
                    onSave()
                }
            ) {
                Text(tr("Save"))
            }
        },

        dismissButton = {

            TextButton(
                onClick = {
                    onDismiss()
                }
            ) {
                Text(tr("Cancel"))
            }
        }
    )
}

/** Reason list for a door-locked / defective visit; [onPick] gets the stored value. */
@Composable
internal fun SummaryReasonDialog(
    status: String,
    abnormality: String,
    onPick: (value: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val selectableReasons = buildList {
        if (status == "Door Locked") {
            add("Door locked" to "Door Locked")
        }
        statusAbnormalities.forEach { reason ->
            add(reason.name to reason.value)
        }
    }

    AlertDialog(
        onDismissRequest = { onDismiss() },
        title = { Text(tr("Change reason")) },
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
                                onPick(value)
                            }
                            .padding(vertical = 11.dp, horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = tr(title),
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
