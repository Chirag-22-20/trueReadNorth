package com.sujanix.trueread.engine.data.model

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

class ModelDownloadWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(
    appContext,
    workerParams
) {

    companion object {
        private const val TAG = "MODEL_WORKER"
    }

    override suspend fun doWork(): Result {

        Log.i(TAG, "MODEL_DOWNLOAD_STARTED attempt=$runAttemptCount")

        Log.d(
            TAG,
            "======================================"
        )

        Log.d(
            TAG,
            "ModelDownloadWorker started"
        )

        Log.d(
            TAG,
            "Attempt = $runAttemptCount"
        )

        Log.d(
            TAG,
            "======================================"
        )

        return try {

            val manager =
                ModelManager(
                    applicationContext,
                    FirebaseModelManifestProvider()

                )

            val success =
                manager.syncModels()

            if (success) {

                Log.d(TAG, "ONNX model synchronization SUCCESS")
                Log.i(TAG, "MODEL_DOWNLOAD_COMPLETED all required model files verified and activated")

                Result.success()

            } else {
                Log.e(TAG, "MODEL_DOWNLOAD_FAILED attempt=$runAttemptCount; retaining existing active models")
                Log.e(
                    TAG,
                    "ONNX model synchronization FAILED. " +
                            "Attempt=$runAttemptCount. Scheduling retry."
                )

                Result.retry()
            }

        } catch (e: Exception) {
            Log.e(TAG, "MODEL_DOWNLOAD_FAILED attempt=$runAttemptCount; retaining existing active models", e)
            Log.e(
                TAG,
                "Model synchronization exception. " +
                        "Attempt=$runAttemptCount",
                e
            )

            Result.retry()
        }
    }
}
