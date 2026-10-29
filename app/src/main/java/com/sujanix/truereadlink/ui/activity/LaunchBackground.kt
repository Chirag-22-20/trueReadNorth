package com.sujanix.truereadlink.ui.activity

import android.app.Activity
import android.graphics.drawable.ColorDrawable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.toArgb
import com.sujanix.truereadlink.R
import com.sujanix.truereadlink.ui.theme.Background

/**
 * Opening TrueRead Link from the billing app showed a plain white screen between the launch
 * splash and the first screen: setTheme(AppTheme.OCR) replaces the splash window background
 * with the theme's white one before Compose has drawn anything.
 *
 * Call [keepSplashBehindFirstScreen] right after setTheme(): the splash picture stays behind
 * the screen while it is built. [ReleaseSplashAfterFirstFrame] then swaps it for the app
 * background once the first screen has been drawn, so nothing later can show the splash.
 */
internal fun Activity.keepSplashBehindFirstScreen() {
    window.setBackgroundDrawableResource(R.drawable.splashimage)
}

@Composable
internal fun ReleaseSplashAfterFirstFrame(activity: Activity) {
    LaunchedEffect(Unit) {
        withFrameNanos { } // first frame of the screen
        withFrameNanos { } // and the one after, so it is on screen before the swap
        activity.window.setBackgroundDrawable(ColorDrawable(Background.toArgb()))
    }
}
