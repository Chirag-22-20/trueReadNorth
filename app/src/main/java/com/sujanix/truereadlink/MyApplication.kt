package com.sujanix.truereadlink

import android.app.Application
import android.content.SharedPreferences
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.*
import com.sujanix.truereadlink.data.repository.UserRepository
import com.sujanix.truereadlink.worker.CleanupWorker
import com.sujanix.truereadlink.worker.MeterDataWorker
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/**
 * Custom Application class for initializing and configuring application-wide components.
 * This class is responsible for setting up Hilt dependency injection, managing workers,
 * and synchronizing previous data.
 */
@HiltAndroidApp
class MyApplication : Application(), Configuration.Provider {

    @Inject lateinit var workerFactory: HiltWorkerFactory
    @Inject lateinit var repository: UserRepository
    lateinit var prefs: SharedPreferences

    /**
     * Called when the application is starting, before any other application objects have been created.
     * Initializes SharedPreferences, sets up workers, and syncs previous data if necessary.
     */
    override fun onCreate() {
        super.onCreate()
        prefs = getSharedPreferences("com.sujanix.truereadlink", MODE_PRIVATE)
        val isWorkerRunning = prefs.getBoolean("isWorkerRunning", false)
        val syncPreviousData = prefs.getBoolean("syncPreviousData", false)
        if (!isWorkerRunning) {
            setUpWorker()
        }
        if (!syncPreviousData) {
            syncPreviousData()
        }
        CleanupWorker.scheduleCleanupWorker(this)
    }

    /**
     * Provides the WorkManager configuration using Hilt's WorkerFactory.
     *
     * @return The WorkManager configuration with a custom WorkerFactory.
     */
    override fun getWorkManagerConfiguration() = Configuration.Builder()
        .setWorkerFactory(workerFactory)
        .build()

    /**
     * Sets up a periodic worker for syncing meter data with specified constraints.
     */
    private fun setUpWorker() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val workRequest = PeriodicWorkRequest.Builder(MeterDataWorker::class.java, 24, TimeUnit.HOURS)
            .setInitialDelay(MeterDataWorker.getInitialDelay(), TimeUnit.MILLISECONDS)
            .setConstraints(constraints)
            .build()

        WorkManager.getInstance(this)
            .enqueueUniquePeriodicWork(
                "MeterDataWorker",
                ExistingPeriodicWorkPolicy.KEEP,
                workRequest
            )
        prefs.edit().putBoolean("isWorkerRunning", true).apply()
    }

    /**
     * Synchronizes previously saved data that might not have been pushed to the server.
     */
    private fun syncPreviousData() {
        try {
            CoroutineScope(Dispatchers.IO).launch {
                val allConsumerData = repository.getMeterData()

                allConsumerData.forEach {
                    if (it.readingDate.toLong() > 1717200000000) {
                        repository.isDataPushed(false, it.consumerAcNo)
                    }
                }

                prefs.edit().putBoolean("syncPreviousData", true).apply()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}

