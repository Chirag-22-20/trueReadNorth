package com.sujanix.truereadlink.ui.activity

import android.app.Activity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AlertDialog

/** The "Engine Update" progress dialog shown while the engine APK downloads (moved out of MainActivity unchanged). */
internal class EngineDownloadDialog(private val activity: Activity) {

    private var dialog: AlertDialog? = null
    private var progressBar: ProgressBar? = null
    private var text: TextView? = null

    fun show() {

        val layout = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(50, 30, 50, 10)
        }

        text = TextView(activity).apply {
            text = "Downloading Engine... 0%"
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
            .setTitle("Engine Update")
            .setView(layout)
            .setCancelable(false)
            .create()

        dialog?.show()
    }

    fun update(progress: Int) {
        activity.runOnUiThread {
            progressBar?.progress = progress
            text?.text = "Downloading Engine... $progress%"
        }
    }

    fun dismiss() {
        activity.runOnUiThread {
            dialog?.dismiss()
            dialog = null
            progressBar = null
            text = null
        }
    }
}
