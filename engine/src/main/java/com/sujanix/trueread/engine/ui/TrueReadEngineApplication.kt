package com.sujanix.trueread.engine.ui


import android.app.Application
import com.sujanix.trueread.engine.utils.AppLog as Log
import com.sujanix.trueread.engine.ProcessingConfigRepository
import com.sujanix.trueread.engine.ProcessingConfigUpdateScheduler
import com.sujanix.trueread.engine.data.model.ModelUpdateScheduler
import com.sujanix.trueread.engine.security.ModelSecurityTest
import java.io.File

class TrueReadEngineApplication : Application() {
    companion object {
        private const val TAG = "MODEL_APPLICATION"
    }
    override fun onCreate() {
        super.onCreate()

        ProcessingConfigRepository.getInstance(this).start()
        ProcessingConfigUpdateScheduler.schedule(this)


            Log.d(
                TAG,
                "=========================================="
            )

            Log.d(
                TAG,
                "TrueReadEngineApplication.onCreate()"
            )

            Log.d(
                TAG,
                "Application started"
            )

            Log.d(
                TAG,
                "Calling ModelUpdateScheduler.schedule()"
            )

            try {

                ModelUpdateScheduler.schedule(this)

                Log.d(
                    TAG,
                    "ModelUpdateScheduler.schedule() completed"
                )

            } catch (e: Exception) {

                Log.e(
                    TAG,
                    "ModelUpdateScheduler.schedule() FAILED",
                    e
                )
            }

            Log.d(
                TAG,
                "=========================================="
            )

        }

}
