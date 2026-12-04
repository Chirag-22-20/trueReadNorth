package com.sujanix.truereadlink.ui.activity

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.window.DialogProperties
import com.sujanix.truereadlink.ui.i18n.tr

/**
 * This is the North (NBPDCL) app. If the billing app opens it with BOARD_CODE not NBPDCL (e.g. SBPDCL),
 * show a popup and close on OK.
 */
internal object WrongDiscomRule {
    const val EXTRA = "BOARD_CODE"
    const val EXPECTED = "NBPDCL"

    fun isWrongDiscom(boardCode: String?): Boolean =
        boardCode?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }?.let { it != EXPECTED } ?: false

    const val TITLE = "Wrong app"
    const val MESSAGE = "This app is for NBPDCL (North). The received discom is not NBPDCL. Please use the correct app. The app will close when you press OK."
}


