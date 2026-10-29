package com.sujanix.truereadlink.data.remote

import android.content.Context
import com.sujanix.truereadlink.utils.AppLog as Log
import com.amazonaws.auth.BasicAWSCredentials
import com.amazonaws.internal.StaticCredentialsProvider
import com.amazonaws.mobile.config.AWSConfiguration
import com.amazonaws.mobileconnectors.s3.transferutility.TransferListener
import com.amazonaws.mobileconnectors.s3.transferutility.TransferNetworkLossHandler
import com.amazonaws.mobileconnectors.s3.transferutility.TransferState
import com.amazonaws.mobileconnectors.s3.transferutility.TransferUtility
import com.amazonaws.regions.Region
import com.amazonaws.regions.Regions
import com.amazonaws.services.s3.AmazonS3Client
import com.sujanix.truereadlink.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Single place that talks to S3.
 *
 * [upload] suspends until S3 confirms the object is stored and throws otherwise. The old code
 * returned the URL as soon as the transfer was *queued*, so a failed upload still produced a
 * "successful" reading pointing at an image that never existed.
 *
 * Credentials come from BuildConfig (local.properties / CI env), never from source.
 * TODO(security): replace static credentials with backend-issued pre-signed URLs.
 */
@Singleton
class S3Uploader @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val s3Client by lazy {
        AmazonS3Client(
            StaticCredentialsProvider(
                BasicAWSCredentials(BuildConfig.AWS_ACCESS_KEY, BuildConfig.AWS_SECRET_KEY)
            ),
            Region.getRegion(Regions.US_EAST_1)
        )
    }

    private val transferUtility by lazy {
        // Required before any transfer (the removed aws-mobile-client used to create it as a side effect).
        TransferNetworkLossHandler.getInstance(context.applicationContext)
        TransferUtility.builder()
            .context(context)
            .s3Client(s3Client)
            .awsConfiguration(AWSConfiguration(context))
            .build()
    }

    val isConfigured: Boolean
        get() = BuildConfig.AWS_ACCESS_KEY.isNotBlank() && BuildConfig.AWS_SECRET_KEY.isNotBlank()

    /** Uploads [file] to `bucketPath/key` and returns its public URL once S3 has it. */
    suspend fun upload(bucketPath: String, file: File, key: String = file.name): String {
        if (!isConfigured) throw IOException("S3 credentials are not configured in this build")
        if (!file.isFile || file.length() == 0L) throw IOException("Image file missing or empty: ${file.name}")

        withTimeout(UPLOAD_TIMEOUT_MS) {
            suspendCancellableCoroutine { cont ->
                val observer = transferUtility.upload(bucketPath, key, file)
                observer.setTransferListener(object : TransferListener {
                    override fun onStateChanged(id: Int, state: TransferState?) {
                        when (state) {
                            TransferState.COMPLETED -> if (cont.isActive) cont.resume(Unit)
                            TransferState.FAILED, TransferState.CANCELED ->
                                if (cont.isActive) cont.resumeWithException(IOException("S3 upload $state for $key"))
                            else -> Unit // IN_PROGRESS / WAITING_FOR_NETWORK are bounded by the timeout
                        }
                    }

                    override fun onProgressChanged(id: Int, bytesCurrent: Long, bytesTotal: Long) = Unit

                    override fun onError(id: Int, ex: Exception?) {
                        if (cont.isActive) cont.resumeWithException(ex ?: IOException("S3 upload error for $key"))
                    }
                })
                cont.invokeOnCancellation {
                    Log.w(TAG, "Cancelling S3 transfer ${observer.id} for $key")
                    transferUtility.cancel(observer.id)
                }
            }
        }
        return s3Client.getResourceUrl(bucketPath, key)
    }

    companion object {
        private const val TAG = "S3Uploader"
        private const val UPLOAD_TIMEOUT_MS = 120_000L
        const val METER_IMAGE_BUCKET = "sujanix/meter-images"
        const val READER_PHOTO_BUCKET = "truereadlink-bucket/meter-reader-images"

        /** English month name so every device writes to the same folder (Hindi locale used to differ). */
        fun readingMonthFolder(now: Date = Date()): String =
            SimpleDateFormat("MMMM-yyyy", Locale.ENGLISH).format(now)
    }
}
