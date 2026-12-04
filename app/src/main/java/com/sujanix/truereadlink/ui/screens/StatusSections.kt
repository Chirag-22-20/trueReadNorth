package com.sujanix.truereadlink.ui.screens

import com.sujanix.truereadlink.ui.i18n.tr
import com.sujanix.truereadlink.session.PreviousStatusRules

import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material3.*
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import com.sujanix.truereadlink.data.model.StatusAbnormality
import com.sujanix.truereadlink.data.model.StatusUiState
import com.sujanix.truereadlink.ui.status.StatusRules
import com.sujanix.truereadlink.ui.theme.Manrope
import com.sujanix.truereadlink.ui.theme.PrimaryCharcoal
import com.sujanix.truereadlink.ui.theme.Surface
import com.sujanix.truereadlink.ui.theme.TextPrimary
import com.sujanix.truereadlink.ui.theme.TextSecondary

/* Status screen sections. Moved out of StatusScreen unchanged; they hold no state of their own
 * (everything they show or change comes from StatusScreen through the parameters). */

@Composable
internal fun StatusTopBar(mrId: String, consumerNo: String) {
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
                text = tr("ID %1\$s · Meter %2\$s", mrId, consumerNo),
                fontSize = 11.sp,
                color = Color(0xFF777777)
            )
        }
    }
}

@Composable
internal fun StatusInfoRow(category: String, contractLoad: String, previousStatus: String) {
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

        // No status yet / no API answer counts as Passed (only "Failed" is failed).
        val failed = PreviousStatusRules.resolve(previousStatus) == PreviousStatusRules.FAILED
        StatusInfoChip(
            text = if (!failed) {
                tr("Last visit passed")
            } else {
                tr("Last visit failed")
            },
            icon = "!",
            isError = failed,
            modifier = Modifier.weight(1.4f)
        )
    }
}

/** Door locked / meter defective: no readings, the saved photo and the reason. */
@Composable
internal fun StatusSpecialDetails(uiState: StatusUiState) {
    Text(
        text = tr("Readings"),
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
                    text = tr("No readings needed"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary
                )
                Text(
                    text = tr("Meter not accessible on this visit"),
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
                    text = tr("Reason"),
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
                Text(
                    text = tr(uiState.abnormalities),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary
                )
            }
        }
    }
}

/** One card per reading the consumer needs. */
@Composable
internal fun StatusReadingCards(
    uiState: StatusUiState,
    onKwhClick: () -> Unit,
    onMdClick: () -> Unit,
    onPfClick: () -> Unit,
    onKvahClick: () -> Unit,
    onEkwhClick: () -> Unit,
    onEkvahClick: () -> Unit,
    /** kW / kVA / MD from the required readings ([StatusRules.mdUnit]). */
    mdUnit: String = StatusRules.MD_UNIT_DEFAULT,
) {
        StatusReadingCard(
            icon = "ϟ",
            title = "kWh",
            subtitle = tr("Energy · required"),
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
            title = tr("Maximum demand"),
            subtitle = tr("%1\$s · required", mdUnit),
            completed = uiState.hasMd,
            enabled = uiState.showMd,
            onClick = onMdClick
        )
    }

    // ---------------------------------------------------------
    // PF
    // ---------------------------------------------------------

    if (uiState.showPf) {
        StatusReadingCard(
            icon = "ƒx",
            title = tr("Power factor"),
            subtitle = tr("Required"),
            completed = uiState.hasPf,
            enabled = uiState.showPf,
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
            subtitle = tr("Energy · required"),
            completed = uiState.hasKvah,
            enabled = uiState.showKvah,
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
            subtitle = tr("Energy · required"),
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
            subtitle = tr("Energy · required"),
            completed = uiState.hasEkvah,
            enabled = uiState.isClick,
            onClick = onEkvahClick
        )
    }
}

/** SAVE FOR LATER (offline only, decided by the view model) and NEXT. */
@Composable
internal fun StatusActions(uiState: StatusUiState, onSaveForLater: () -> Unit, onNext: () -> Unit) {
    if (uiState.showSaveForLater) {

        SecondaryTrueReadButton(
            text = tr("SAVE FOR LATER"),
            onClick = onSaveForLater,
            enabled = StatusRules.saveForLaterEnabled(uiState)
        )
    }

    if (!uiState.isOfflineMode) {

        if (!uiState.isSpecialStatus && uiState.kwhNeedsReverify) {
            Text(
                text = tr("kWh was read offline. Open kWh and press Confirm & next to verify it."),
                fontFamily = Manrope,
                fontSize = 12.sp,
                color = Color(0xFF8B5A00),
                modifier = Modifier.fillMaxWidth()
            )
        }

        Button(
            onClick = {
                onNext()
            },
            enabled = StatusRules.nextEnabled(uiState),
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
                text = tr("NEXT"),
                fontFamily = Manrope,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )
        }
    }
}

/** Reasons after the door-locked / defective photo; tapping one saves the visit. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StatusReasonSheet(
    shownReasons: List<StatusAbnormality>,
    onPick: (StatusAbnormality) -> Unit,
    onDismiss: () -> Unit,
) {
    // A reason must be picked: swipe down, tap outside and Back no longer close the sheet
    // (closing it left the visit with a photo but no reason, and NEXT stayed off).
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { it != SheetValue.Hidden }
    )
    ModalBottomSheet(
        onDismissRequest = { /* must pick a reason */ },
        sheetState = sheetState,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = false),
        containerColor = Color(0xFFFBFAF8)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // All 15 reasons are shown; scroll on small screens.
                .verticalScroll(androidx.compose.foundation.rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = tr("Why can’t you read the meter?"),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = tr("Tap one to continue"),
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )

            // One reason per row: the old short label, and below it the value that is sent
            // (e.g. "Bypass" sends "Meter Bypass"), so every reason can be found by either name.
            shownReasons.forEach { reason ->
                OutlinedButton(
                    onClick = { onPick(reason) },
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(tr(reason.title), fontWeight = FontWeight.SemiBold)
                        if (reason.postContent != reason.title) {
                            Text(
                                reason.postContent,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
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
                    text = tr("Photo saved. No readings are needed for this visit."),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
        }
    }
}
