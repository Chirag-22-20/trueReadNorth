package com.sujanix.truereadlink.ui.screens

import com.sujanix.truereadlink.ui.i18n.tr

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sujanix.truereadlink.data.model.StatusAbnormality
import com.sujanix.truereadlink.ui.screens.StatusAbnormalityDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import com.sujanix.truereadlink.data.local.entity.Meter
import com.sujanix.truereadlink.ui.theme.Background
import com.sujanix.truereadlink.ui.theme.Border
import com.sujanix.truereadlink.ui.theme.Manrope
import com.sujanix.truereadlink.ui.theme.Surface
import com.sujanix.truereadlink.ui.theme.TextPrimary
import com.sujanix.truereadlink.ui.theme.TextSecondary
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sujanix.truereadlink.ui.theme.AccentRust
import com.sujanix.truereadlink.ui.theme.AccentSoft
import com.sujanix.truereadlink.ui.theme.PrimaryCharcoal
import com.sujanix.truereadlink.ui.theme.Success
import com.sujanix.truereadlink.ui.theme.SuccessBackground

/* Status screen building blocks, moved out of StatusScreen.kt unchanged. */
@Composable
internal fun StatusInfoChip(
    text: String,
    icon: String,
    modifier: Modifier = Modifier,
    isError: Boolean = false
) {
    val errorColor = Color(0xFFD32F2F)
    val normalTextColor = Color(0xFF252525)
    val secondaryTextColor = Color(0xFF777777)
    val normalBackground = Color.White
    val errorBackground = Color(0xFFFFEBEE)
    val normalBorder = Color(0xFFE0E0E0)

    Surface(
        modifier = modifier.height(32.dp),
        shape = RoundedCornerShape(8.dp),
        color = if (isError) {
            errorBackground
        } else {
            normalBackground
        },
        border = BorderStroke(
            1.dp,
            if (isError) {
                errorColor.copy(alpha = 0.15f)
            } else {
                normalBorder
            }
        )
    ) {

        Row(
            modifier = Modifier.padding(horizontal = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {

            Text(
                text = icon,
                fontSize = 14.sp,
                color = if (isError) {
                    errorColor
                } else {
                    secondaryTextColor
                }
            )

            Spacer(modifier = Modifier.width(5.dp))

            Text(
                text = tr(text),
                fontFamily = Manrope,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (isError) {
                    errorColor
                } else {
                    normalTextColor
                },
                maxLines = 1
            )
        }
    }
}

@Composable
internal fun SecondaryTrueReadButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean
) {
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(13.dp),
        modifier = Modifier.height(50.dp),
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = AccentSoft,
            contentColor = AccentRust
        )
    ) {
        Text(
            text = tr(text),
            fontFamily = Manrope,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp
        )
    }
}

@Composable
internal fun StatusReadingCard(
    icon: String,
    title: String,
    subtitle: String,
    completed: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(60.dp)
            .clickable(
                enabled = enabled,
                onClick = onClick
            ),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = Surface
        ),
        border = BorderStroke(
            width = 1.5.dp,
            color = Border
        )
    ) {

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {

            Box(
                modifier = Modifier
                    .size(34.dp)
                    .background(
                        color = if (completed) {
                            SuccessBackground
                        } else {
                            Background
                        },
                        shape = RoundedCornerShape(9.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {

                Text(
                    text = if (completed) "✓" else icon,
                    color = if (completed) {
                        Success
                    } else {
                        TextSecondary
                    },
                    fontFamily = Manrope,
                    fontWeight = FontWeight.Medium,
                    fontSize = 18.sp
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(
                modifier = Modifier.weight(1f)
            ) {

                Text(
                    text = tr(title),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary
                )

                Text(
                    text = tr(subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }

            Icon(
                imageVector = Icons.Outlined.CameraAlt,
                contentDescription = "Capture $title",
                tint = TextSecondary,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
internal fun MeterStatusSelector(
    selectedStatus: String,
    enabled: Boolean,
    onStatusSelected: (String) -> Unit,
    /** Offline status lock: the other statuses are greyed out and tapping one calls [onLockedTap]. */
    lockedStatus: String? = null,
    onLockedTap: (lockedStatus: String) -> Unit = {},
) {
    val statuses = listOf(
        Triple("Ok", "✓", "OK"),
        Triple("Door Locked", "♧", "Door locked"),
        Triple("Meter Defective", "⌕", "Defective")
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .background(
                color = Color(0xFFEDEBE8),
                shape = RoundedCornerShape(12.dp)
            )
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {

        statuses.forEach { (value, icon, label) ->

            val selected = selectedStatus == value
            val blocked = lockedStatus != null && value != lockedStatus

            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .alpha(if (blocked) 0.38f else 1f)
                    .clip(RoundedCornerShape(9.dp))
                    .background(
                        if (selected) {
                            PrimaryCharcoal
                        } else {
                            Color.Transparent
                        }
                    )
                    .clickable(
                        enabled = enabled,
                        onClick = {
                            if (blocked) onLockedTap(lockedStatus!!) else onStatusSelected(value)
                        }
                    )
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {

                Text(
                    text = icon,
                    color = if (selected) {
                        Color.White
                    } else {
                        TextSecondary
                    },
                    fontSize = 17.sp
                )

                Spacer(modifier = Modifier.width(5.dp))

                Text(
                    text = tr(label),
                    fontFamily = Manrope,
                    fontWeight = if (selected) {
                        FontWeight.Bold
                    } else {
                        FontWeight.Normal
                    },
                    fontSize = 13.sp,
                    color = if (selected) {
                        Color.White
                    } else {
                        TextPrimary
                    }
                )
            }
        }
    }
}
@Composable
internal fun StatusAbnormalityDialog(
    abnormalities: List<StatusAbnormality>,
    selectedAbnormality: String,
    onDismiss: () -> Unit,
    onSelect: (StatusAbnormality) -> Unit
) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(tr("Select Abnormality"))
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {

                abnormalities.forEach { abnormality ->

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelect(abnormality)
                            }
                            .padding(
                                vertical = 12.dp,
                                horizontal = 8.dp
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {

                        Column(
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = tr(abnormality.title),
                                fontWeight = FontWeight.Medium
                            )

                            Text(
                                text = tr(abnormality.category),
                                fontSize = 12.sp
                            )
                        }

                        if (abnormality.postContent == selectedAbnormality) {
                            Text("✓")
                        }
                    }
                }
            }
        },
        confirmButton = {}
    )
}
