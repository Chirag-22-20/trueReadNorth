package com.sujanix.truereadlink.ui.screens

import com.sujanix.truereadlink.ui.i18n.tr

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.sujanix.truereadlink.data.model.StatusUiState

/**
 * Door locked / meter defective without internet. There is no Summary screen in this case, so
 * the reader checks the visit here before SAVE FOR LATER: the photo (with Retake), the reason
 * (tap to change) and "No readings". The remarks button follows below it.
 */
@Composable
internal fun StatusOfflineSpecialReview(
    uiState: StatusUiState,
    onRetake: () -> Unit,
    onChangeReason: () -> Unit,
) {
    val isDoorLocked = uiState.status == "Door Locked"

    Text(
        text = if (isDoorLocked) tr("Photo of the premises") else tr("Photo of the meter"),
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        color = Color(0xFF17212B)
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(180.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF202427))
    ) {
        val image = uiState.imageUri
        if (image != null) {
            AsyncImage(
                model = image,
                contentDescription = if (isDoorLocked) tr("Photo of the premises") else tr("Photo of the meter"),
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        }

        Surface(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp),
            shape = RoundedCornerShape(18.dp),
            color = if (image != null) Color(0xFFE1F1E8) else Color(0xFFFFF1D8)
        ) {
            Text(
                text = if (image != null) tr("✓  Photo added") else tr("No photo yet"),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                color = if (image != null) Color(0xFF14734A) else Color(0xFF8B5A00),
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
            Text(if (image != null) tr("↻  Retake") else tr("Take photo"), fontSize = 12.sp, color = Color.White)
        }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onChangeReason() },
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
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
                Text(
                    text = tr(uiState.abnormalities.ifBlank { "Reason not selected" }),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = if (uiState.abnormalities.isBlank()) tr("Reason · tap to choose") else tr("Reason · tap to change"),
                    fontSize = 11.sp,
                    color = Color(0xFF777777)
                )
            }
            Text("›", fontSize = 22.sp, color = Color(0xFF6A6A68))
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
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
                Text(tr("Meter not accessible on this visit · saved for later"), fontSize = 11.sp, color = Color(0xFF777777))
            }
        }
    }
}
