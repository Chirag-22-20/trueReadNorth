package com.sujanix.truereadlink.utils

import android.app.Dialog
import android.content.Context
import android.widget.FrameLayout
import android.widget.ProgressBar
import android.widget.TextView
import com.sujanix.truereadlink.R

class ProgressDialog(context: Context, layout: Int): Dialog(context){

    init {
        setContentView(layout)
        setCancelable(false)
        setCanceledOnTouchOutside(false)
    }

    fun setTitle(title: String) {
        val textViewTitle = findViewById<TextView>(R.id.textViewTitle)
        textViewTitle.text = title
    }

    fun setFileSize(size: String) {
        val textViewSize = findViewById<TextView>(R.id.textViewSize)
        textViewSize.text = size
    }

    fun setProgress(progress: Int) {
        val progressBar = findViewById<ProgressBar>(R.id.progressBar)
        progressBar.progress = progress
    }

    fun setSecondaryProgress(secondaryProgress: Int) {
        val progressBar = findViewById<ProgressBar>(R.id.progressBar)
        progressBar.secondaryProgress = secondaryProgress
    }

    fun setProgressText(progressText: String) {
        val textViewProgress = findViewById<TextView>(R.id.textViewProgress)
        textViewProgress.text = progressText
    }
}