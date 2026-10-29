package com.sujanix.truereadlink.ui.activity

import com.sujanix.truereadlink.ui.i18n.tr

import android.app.Activity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AlertDialog

/**
 * The "Engine Update" dialog. It shows the download progress (unchanged), and, when the Engine is
 * missing or older than required, a message with buttons instead (download failed, install
 * cancelled, permission not given). It cannot be dismissed: billing waits until the Engine is ready.
 */
internal class EngineDownloadDialog(private val activity: Activity) {

    private var dialog: AlertDialog? = null
    private var progressBar: ProgressBar? = null
    private var text: TextView? = null

    /** True while the dialog is on screen in any state. */
    val isShowing: Boolean get() = dialog?.isShowing == true

    fun show() {
        if (activity.isFinishing || activity.isDestroyed) return
        dismissNow()

        val layout = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(50, 30, 50, 10)
        }

        text = TextView(activity).apply {
            text = activity.tr("Downloading Engine... %1\$d%%", 0)
            textSize = 16f
        }

        progressBar = ProgressBar(
            activity,
            null,
            android.R.attr.progressBarStyleHorizontal
        ).apply {
            max = 100
            progress = 0
        }

        layout.addView(
            text,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        layout.addView(
            progressBar,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = 20
            }
        )

        dialog = AlertDialog.Builder(activity)
            .setTitle(activity.tr("Engine Update"))
            .setView(layout)
            .setCancelable(false)
            .create()

        dialog?.show()
    }

    /**
     * Billing is blocked until the Engine is ready: [message] with [actionLabel] (Retry, Install,
     * Open settings) and "Back to billing app". Not dismissible; each button closes this state and
     * runs its action (which shows the dialog again if the Engine is still not ready).
     */
    fun showBlocked(message: String, actionLabel: String, onAction: () -> Unit, onExit: () -> Unit) {
        activity.runOnUiThread {
            if (activity.isFinishing || activity.isDestroyed) return@runOnUiThread
            dismissNow()
            dialog = AlertDialog.Builder(activity)
                .setTitle(activity.tr("Engine Update"))
                .setMessage(message)
                .setCancelable(false)
                .setPositiveButton(actionLabel) { _, _ -> onAction() }
                .setNegativeButton(activity.tr("Back to billing app")) { _, _ -> onExit() }
                .create()
            dialog?.show()
        }
    }

    fun update(progress: Int) {
        activity.runOnUiThread {
            progressBar?.progress = progress
            text?.text = activity.tr("Downloading Engine... %1\$d%%", progress)
        }
    }

    fun dismiss() {
        activity.runOnUiThread { dismissNow() }
    }

    private fun dismissNow() {
        dialog?.dismiss()
        dialog = null
        progressBar = null
        text = null
    }
}
