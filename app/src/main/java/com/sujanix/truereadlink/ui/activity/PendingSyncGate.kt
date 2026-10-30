package com.sujanix.truereadlink.ui.activity

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.window.DialogProperties
import com.sujanix.truereadlink.ui.i18n.tr

/**
 * Billing is blocked when too many readings are still waiting to sync (asked 30 Oct 2026).
 * "Pending" = readings on this phone not yet sent (isPushed = false), the Dashboard's count.
 */
internal object PendingSyncRule {
    const val LIMIT = 20

    fun mustSyncFirst(pendingCount: Int): Boolean = pendingCount >= LIMIT

    const val TITLE = "Sync pending data"
    const val MESSAGE = "%1\$d readings are waiting to sync. Please sync your data from the TrueRead dashboard before billing."
}

/** Cannot be dismissed (Back, tap outside); OK closes the billing screen. */
@Composable
internal fun PendingSyncDialog(pendingCount: Int, onOk: () -> Unit) {
    AlertDialog(
        onDismissRequest = { /* must press OK */ },
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        title = { Text(tr(PendingSyncRule.TITLE), fontWeight = FontWeight.Bold) },
        text = { Text(tr(PendingSyncRule.MESSAGE, pendingCount)) },
        confirmButton = { TextButton(onClick = onOk) { Text(tr("OK")) } },
    )
}
