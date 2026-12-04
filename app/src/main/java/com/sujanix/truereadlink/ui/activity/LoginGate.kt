package com.sujanix.truereadlink.ui.activity

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.window.DialogProperties
import com.sujanix.truereadlink.ui.i18n.tr

/**
 * Billing needs a meter reader logged in to the TrueRead app (asked 2 Dec 2026). The billing app
 * opens MainActivity directly, so with nobody logged in only this popup is shown; OK closes the
 * app. The reader logs in from the TrueRead app icon (StartActivity), then bills again.
 */
internal object LoginRule {
    const val TITLE = "Login required"
    const val MESSAGE = "Please login to TrueRead app to continue billing"
}

/** Cannot be dismissed (Back, tap outside); OK closes the app. */
@Composable
internal fun NotLoggedInDialog(onOk: () -> Unit) {
    AlertDialog(
        onDismissRequest = { /* must press OK */ },
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        title = { Text(tr(LoginRule.TITLE), fontWeight = FontWeight.Bold) },
        text = { Text(tr(LoginRule.MESSAGE)) },
        confirmButton = { TextButton(onClick = onOk) { Text(tr("OK")) } },
    )
}
