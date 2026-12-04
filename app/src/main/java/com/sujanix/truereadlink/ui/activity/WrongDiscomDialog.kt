package com.sujanix.truereadlink.ui.activity

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.window.DialogProperties
import com.sujanix.truereadlink.ui.i18n.tr

/**
 * Shown when the billing engine passes a consumer not for NBPDCL (North) in this build.
 */
@Composable
internal fun WrongDiscomDialog(onOk: () -> Unit) {
    AlertDialog(
        onDismissRequest = { /* must press OK */ },
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        title = { Text(tr("Wrong App"), fontWeight = FontWeight.Bold) },
        text = {
            Text(
                tr("This app is for NBPDCL (North). The received discom is not NBPDCL. Please use the correct app.")
            )
        },
        confirmButton = { TextButton(onClick = onOk) { Text(tr("OK")) } },
    )
}
