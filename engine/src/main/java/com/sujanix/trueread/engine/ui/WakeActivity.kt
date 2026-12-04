package com.sujanix.trueread.engine.ui

import android.app.Activity
import android.os.Bundle
import com.sujanix.trueread.engine.utils.AppLog as Log

/**
 * Invisible screen that only wakes the Engine (added 19 Nov 2026, Engine version 3).
 *
 * The Engine has no screen, so when the phone has stopped it (restart, cleaner, battery saver,
 * MIUI / Oppo / Vivo "Autostart" off) Android may refuse to start it for TrueReadLink's
 * bindService. A screen opened from the app in front is allowed to start, which starts the
 * Engine's process ([TrueReadEngineApplication]); TrueReadLink then binds again.
 *
 * Nothing is shown: Theme.NoDisplay, finished in onCreate, no animation, not in recents.
 * It does nothing but start the process, so it needs no caller check (every Engine call is
 * still verified by TrueReadEngineService).
 */
class WakeActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Log.w(TAG, "ENGINE_WAKE Engine started by TrueReadLink")
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    companion object {
        private const val TAG = "ENGINE_WAKE"
    }
}
