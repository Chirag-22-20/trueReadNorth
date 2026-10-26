package com.sujanix.truereadlink

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.sujanix.truereadlink.worker.CleanupWorker
import com.sujanix.truereadlink.worker.MeterDataWorker
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

/**
 * Application entry point: Hilt + WorkManager configuration and background job scheduling.
 *
 * Scheduling is idempotent (unique work with KEEP), so it simply runs on every start; the old
 * "isWorkerRunning" preference could get out of sync with WorkManager and stop daily sync for good.
 * The one-off 2024 "mark everything un-pushed" migration was removed: it only ever ran once per
 * install and would re-upload every reading if its flag was ever reset.
 */
@HiltAndroidApp
class MyApplication : Application(), Configuration.Provider {

    @Inject lateinit var workerFactory: HiltWorkerFactory

    override fun onCreate() {
        super.onCreate()
        MeterDataWorker.schedulePeriodic(this)
        // Push anything captured offline as soon as there is network, instead of waiting for 9 PM.
        MeterDataWorker.requestSyncNow(this, source = "app_start")
        CleanupWorker.scheduleCleanupWorker(this)
    }

    // WorkManager 2.9: a property instead of getWorkManagerConfiguration(); same configuration.
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()
}
