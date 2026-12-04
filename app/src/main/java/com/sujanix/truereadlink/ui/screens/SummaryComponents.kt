package com.sujanix.truereadlink.ui.screens

import com.sujanix.truereadlink.ui.i18n.tr

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sujanix.truereadlink.ui.theme.Surface

/* Summary screen building blocks, moved out of SummaryScreen.kt unchanged. */
@Composable
internal fun SummaryStatusChip(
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
                text = tr(text),
                fontSize = 11.sp,
                color = contentColor
            )
        }
    }
}

@Composable
internal fun displayedReading(ocrReading: String, manualReading: String): String =
    manualReading.takeIf { it.isNotBlank() && it != ocrReading } ?: ocrReading

internal fun isOcrReading(ocrReading: String, manualReading: String): Boolean =
    manualReading.isBlank() || manualReading == ocrReading

@Composable
internal fun SummaryReadingCard(
    icon: String,
    title: String,
    value: String,
    unit: String,
    isOcr: Boolean,
    sourceLabel: String? = null,
    /** The saved reading a calculated value comes from, e.g. "4.5 kW". */
    calculatedFrom: String? = null,
    canEdit: Boolean = true,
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
                    text = tr(title),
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
                            tr("Not Found")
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

                if (calculatedFrom != null) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = tr("Calculated from %1\$s", calculatedFrom),
                        fontSize = 11.sp,
                        color = Color(0xFF777777)
                    )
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
                        text = "✎ ${sourceLabel ?: tr("Manual")}",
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

            if (canEdit) IconButton(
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
