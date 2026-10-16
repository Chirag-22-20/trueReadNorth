package com.sujanix.truereadlink.data.repository

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.google.firebase.crashlytics.FirebaseCrashlytics
import android.util.Log
import android.widget.Toast
import androidx.annotation.RequiresApi
import androidx.appcompat.app.AppCompatActivity
import androidx.core.net.toFile
import com.amazonaws.auth.AWSCredentialsProvider
import com.amazonaws.auth.BasicAWSCredentials
import com.amazonaws.internal.StaticCredentialsProvider
import com.amazonaws.mobile.config.AWSConfiguration
import com.amazonaws.mobileconnectors.s3.transferutility.TransferListener
import com.amazonaws.mobileconnectors.s3.transferutility.TransferState
import com.amazonaws.mobileconnectors.s3.transferutility.TransferUtility
import com.amazonaws.regions.Region
import com.amazonaws.regions.Regions
import com.amazonaws.services.s3.AmazonS3Client
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.sujanix.truereadlink.data.local.dao.MeterDao
import com.sujanix.truereadlink.data.local.entity.S3UploadResult
import com.sujanix.truereadlink.data.local.entity.SectionData
import com.sujanix.truereadlink.data.model.BillingData
import com.sujanix.truereadlink.data.model.LoginData
import com.sujanix.truereadlink.data.model.MeterData
import com.sujanix.truereadlink.data.model.MrSubDivRequest
import com.sujanix.truereadlink.data.model.MrSubdivResponse
import com.sujanix.truereadlink.data.model.toMeterDataRemote
import com.sujanix.truereadlink.data.model.toS3Record
import com.sujanix.truereadlink.data.remote.Resource
import com.sujanix.truereadlink.data.remote.UserApi
import com.sujanix.truereadlink.data.remote.request.MeterDataRemote
import com.sujanix.truereadlink.data.remote.request.MrId
import com.sujanix.truereadlink.data.remote.request.PastStatusRequest
import com.sujanix.truereadlink.data.remote.request.S3BatchPayload
import com.sujanix.truereadlink.data.remote.response.AddConsumerResponse
import com.sujanix.truereadlink.data.remote.response.LogsRequest
import com.sujanix.truereadlink.data.remote.response.PastStatusResponse
import com.sujanix.truereadlink.data.remote.response.RegisterData
import com.sujanix.truereadlink.data.remote.response.SpoofResponse
import com.sujanix.truereadlink.ui.activity.MainActivity
import com.sujanix.truereadlink.utils.Constants
import com.sujanix.truereadlink.utils.UserPreferences
import com.sujanix.truereadlink.utils.toDateExit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.nio.file.Files.exists
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Repository for managing user-related operations and interacting with AWS S3 and local databases.
 *
 * This class provides methods for user authentication, data synchronization, image upload, and database operations.
 * It also interacts with [UserApi] for API calls and [MeterDao] for local database interactions.
 * AWS S3 is used for handling image uploads.
 *
 * @property api The API interface for user-related operations.
 * @property meterDao The DAO interface for accessing meter data from the database.
 * @property context The application context.
 * @property preferences The user preferences for storing and retrieving user data.
 */

@Singleton
class UserRepository @Inject constructor(
    private val api: UserApi,
    private val meterDao: MeterDao,
    @ApplicationContext private val context: Context,
    private val preferences: UserPreferences
) : BaseRepository() {

    private val TAG: String = "UserRepository"

    /**
     * Region of the AWS S3 bucket.
     */
    private val region = Region.getRegion(Regions.US_EAST_1)

    /**
     * AWS credentials provider for the S3 client.
     */
    private val credentials = BasicAWSCredentials(
        Constants.ACCESS_KEY,
        Constants.SECRET_KEY
    )

    /**
     * AWS credentials provider for the S3 client.
     */
    private val provider = StaticCredentialsProvider(credentials)

    /**
     * Amazon S3 client for handling image uploads.
     */
    private val s3Client = AmazonS3Client(provider, region)

    val calendar = Calendar.getInstance()
    val sdf = SimpleDateFormat("MMMM-yyyy")
    val readingMonth = sdf.format(calendar.time)
    var meterData: MeterData? = null

    /**
     * Saves user registration data to preferences.
     *
     * @param registerData The registration data to be saved.
     */
    suspend fun saveUserData(registerData: RegisterData) {
        preferences.saveUserData(registerData)
    }

    /**
     * Inserts meter data into the local database.
     *
     * @param meterData The meter data to be inserted.
     */
    suspend fun insert(meterData: MeterData) {
        meterDao.insertMeterData(meterData)
    }

    /**
     * Retrieves consumer ID from the local database using consumer number.
     *
     * @param consumerNo The consumer number to search for.
     * @return The consumer ID if found.
     */
    fun getConsumerId(consumerNo: String) = meterDao.getConsumerIdByAcNo(consumerNo)

    /**
     * Updates existing meter data in the local database.
     *
     * @param meterData The meter data to be updated.
     */
    suspend fun updateMeterData(meterData: MeterData) {
        meterDao.updateMeterData(meterData)
    }

    /**
     * Retrieves all meter data from the local database.
     *
     * @return A list of meter data.
     */
    suspend fun getMeterData() = meterDao.getMeterData()

    /**
     * Deletes a specific meter data entry from the local database.
     *
     * @param meterData The meter data to be deleted.
     */
    suspend fun delete(meterData: MeterData) {
        meterDao.deleteMeterData(meterData)
    }

    /**
     * Deletes all meter data from the local database.
     */
    suspend fun deleteAll() = meterDao.deleteAll()

    /**
     * Synchronizes meter data with the server and handles data upload in bulk.
     *
     * @param backGroundSync Boolean indicating if the sync is running in the background.
     * @return A [Resource] representing the result of the sync operation.
     */
    @SuppressLint("SimpleDateFormat")
    suspend fun syncBulkData(backGroundSync: Boolean = false): Resource<AddConsumerResponse> {
        Log.d("Repo", "background function")
//        val billingList = getBillingData()
        retryFailedS3Uploads()
        val listALl = getMeterData().filter { !it.isPushed }
        if (listALl.isEmpty() && !backGroundSync) {
            return Resource.Success(
                AddConsumerResponse(
                    status = "true",
                    message = "pushed",
                    version = ""
                )
            )
        }

        val batchSize = getDataUploadBatchSize()
        val twoHours = 2 * 60 * 60 * 1000L
        val oneMint =  60 * 1000L
        val currentTime = System.currentTimeMillis()
        val hasRecordOlderThanTwoHours = listALl.any { data ->

            val readingDate = data.readingDate
                .toString()
                .toLongOrNull()

            readingDate != null &&
                    currentTime - readingDate >= twoHours
        }
        if (listALl.size < batchSize && !hasRecordOlderThanTwoHours) {

            if (!backGroundSync) {
                return Resource.Success(
                    AddConsumerResponse(
                        status = "true",
                        message = "pushed",
                        version = ""
                    )
                )
            }
        }
        val listAllRemote = listALl.take(batchSize)
        val response = uploadBulkConsumer(listAllRemote)
        when (response) {
            is Resource.Success -> {
                if (response.value.status == "true") {
                    listAllRemote.forEach {
                        meterDao.dataPushed(true, it.consumerAcNo)
                    }
                } else {
                    Handler(Looper.getMainLooper()).post {
                        // write your code here
                        Toast.makeText(
                            context,
                            "Failed to push data", Toast.LENGTH_SHORT
                        ).show()
                    }
                    try {
                        listAllRemote.forEach { data ->
                            if (response.value.failed_consumers.any { it.consumer_ac_no != data.consumerAcNo }) {
                                meterDao.dataPushed(true, data.consumerAcNo)
                            }
                        }
                    } catch (e: Exception) {
                        Log.d("FATAL", "syncBulkData: $e")
                    }
                }
                syncBulkData()
            }

            is Resource.Failure -> {
                Handler(Looper.getMainLooper()).post {
                    // write your code here
                    Toast.makeText(
                        context,
                        "Failed to push data",
                        Toast.LENGTH_SHORT
                    ).show()
                    Toast.makeText(
                        context,
                        "Please check your internet connection",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }

            Resource.Loading -> {
                Handler(Looper.getMainLooper()).post {
                    // write your code here
                    Toast.makeText(
                        context,
                        "pushing data to server...",
                        Toast.LENGTH_SHORT
                    )
                        .show()
                }
            }
        }
        return Resource.Success(
            AddConsumerResponse(
                status = "true",
                message = "pushed",
                version = ""
            )
        )
    }

    /**
     * Uploads a list of meter data to the server.
     *
     * @param allConsumerData The list of meter data to be uploaded.
     * @return A [Resource] representing the result of the upload operation.
     */

    private suspend fun uploadBulkConsumer(allConsumerData: List<MeterData>): Resource<AddConsumerResponse> {

        val listAllRemote = allConsumerData.map { data ->
            val path = "Image not found in phone"
            Log.d("RMMFF" , data.ocrKwhReading+" " + data.kwhManualReading)
            val ocrReadingDetails = if (data.ocrKwhReading != "") {

                analyseReading(
                    data.ocrKwhReading,
                    data.kwhManualReading,
                    data.kwhOcrException
                )

            } else {
                Pair("", "")
            }

            val ocrMdDetails = if (data.ocrMdReading != "") {
                analyseReading(
                    data.ocrMdReading,
                    data.mdManualReading,
                    data.mdOcrException
                )
            } else {
                Pair("", "")
            }
            val ocrPfDetails = if (data.presentPf != "") {
                analyseReading(data.presentPf, data.pfManualReading, data.mdOcrException)
            } else {
                Pair("", "")
            }

            val abnormality =
                if (data.kwhManualReading != "") "Everything is Ok" else data.abnormality

            //TODO: check reading date in database after pushing data
            data.apply {
                ocrKwhStatus = ocrReadingDetails.first
                kwhOcrException = ocrReadingDetails.second

                ocrMdStatus = ocrMdDetails.first
                mdOcrException = ocrMdDetails.second

                ocrPfStatus = ocrPfDetails.first
                pfOcrException = ocrPfDetails.second

                this.abnormality = abnormality

                presentMeterStatus =
                    if (abnormality == "Everything is Ok") "Ok"
                    else presentMeterStatus
            }
        }

        val finalData: List<MeterData>  = processData(listAllRemote)
        val remoteData = finalData.map { data ->
            data.toMeterDataRemote()
        }

//       uploadS3Only(finalData)


        return safeApiCall {
            api.uploadBulkConsumer(remoteData)
        }

    }

    /**
     * Processes a batch of meter data, including image uploads.
     *
     * @param batch The list of meter data to be processed.
     * @return A list of [MeterDataRemote] representing the processed data.
     */

    fun generateDeviceId(): String {
        val prefix = "MRC"
        val number = (10..99).random()
        val random = UUID.randomUUID().toString()
            .replace("-", "")
            .take(4)

        return "$prefix$number-$random"
    }

    fun generateBatchId(): String {
        return UUID.randomUUID()
            .toString()
            .replace("-", "")
            .take(8)
    }

    private suspend fun uploadS3Only(
        allConsumerData: List<MeterData>
    ) {
        val gson = GsonBuilder()
            .serializeNulls()
            .create()

        val s3Records = allConsumerData.map { data ->
            data.toS3Record()
        }

        val uploadedAt = OffsetDateTime.now(ZoneId.of("Asia/Kolkata"))
            .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)

        val syncId = generateBatchId()

        val s3Payload = S3BatchPayload(
            batch_id = syncId,
            device_id = generateDeviceId(),
            app_version = "7.2.13",
            uploaded_at = uploadedAt,
            record_count = s3Records.size,
            records = s3Records
        )

        val json = gson.toJson(s3Payload)

        val batch = OffsetDateTime.now()
            .format(DateTimeFormatter.ofPattern("yyyy-MM-dd-HH-mm"))

        val file = createJsonFile(
            context,
            "${batch}_${syncId}.json",
            json
        )

        val mrId = meterDao.getMrID()
        val section = meterDao.getSection()

        val isS3Uploaded = uploadBatchFileToS3(
            file = file,
            discom = "SBPDCL",
            month = readingMonth,
            section = section,
            mrId = mrId
        )


        Log.e(
            "S3_TEST",
            "3. After forcing failure: success=${isS3Uploaded.success}, reason=${isS3Uploaded.reason}"
        )

        // Update ONLY S3 flag
        allConsumerData.forEach {
            meterDao.dataS3Uploaded(
                isS3Uploaded.success,
                it.consumerAcNo
            )
        }

        Log.e(
            "S3_TEST",
            "5. Before IF: success=${isS3Uploaded.success}"
        )

        if(!isS3Uploaded.success){
            val crashlytics = FirebaseCrashlytics.getInstance()

            val reason = isS3Uploaded.reason ?: "Unknown"

            crashlytics.log(
                "S3 JSON UPLOAD FAILED | " +
                        "reason=$reason | " +
                        "file=${file.name} | " +
                        "records=${s3Records.size} | " +
                        "section=$section | " +
                        "mrId=$mrId | " +
                        "month=$readingMonth"
            )

            crashlytics.setCustomKey("s3_failure_reason", reason)
            crashlytics.setCustomKey("s3_failure_type", "JSON_BATCH_UPLOAD")
            crashlytics.setCustomKey("s3_discom", "SBPDCL")
            crashlytics.setCustomKey("s3_section", section)
            crashlytics.setCustomKey("s3_mr_id", mrId)
            crashlytics.setCustomKey("s3_month", readingMonth)
            crashlytics.setCustomKey("s3_file_name", file.name)
            crashlytics.setCustomKey("s3_record_count", s3Records.size)

            crashlytics.recordException(
                Exception("S3 JSON batch upload failed")
            )
        }
    }

    private suspend fun retryFailedS3Uploads() {

        var pendingS3 = getMeterData()
            .filter { !it.isS3Pushed }

        if (pendingS3.isEmpty()) {
            return
        }

        val batchSize = getDataUploadBatchSize()

        var consecutiveFailures = 0
        val maxConsecutiveFailures = 10 // stop if network is clearly down, don't loop forever

        while (pendingS3.isNotEmpty() && consecutiveFailures < maxConsecutiveFailures) {

            val batch = pendingS3.take(batchSize)
            val finalData = processData(batch)

            val successCountBefore = getMeterData().count { it.isS3Pushed }

            uploadS3Only(finalData)

            val successCountAfter = getMeterData().count { it.isS3Pushed }

            if (successCountAfter > successCountBefore) {
                consecutiveFailures = 0 // progress was made, reset the failure counter
            } else {
                consecutiveFailures++
            }

            // re-fetch remaining pending records — don't just .drop(batchSize) on the
            // stale list, since some records in `batch` may have failed and are still pending
            pendingS3 = getMeterData().filter { !it.isS3Pushed }
        }

        if (consecutiveFailures >= maxConsecutiveFailures) {
            Log.w("S3_RETRY", "Stopping retry loop after $maxConsecutiveFailures consecutive failed batches — likely no network")
        }
    }

//    private suspend fun processDataBatch(batch: List<MeterData>): List<MeterDataRemote> = coroutineScope {
//        batch.map { data ->
//            async {
//                val updatedData = uploadImages(data)
////                meterDao.updateMdImagePath(updatedData.mdImage, updatedData.consumerAcNo)
////                meterDao.updatePfImagePath(updatedData.pfImage, updatedData.consumerAcNo)
////                meterDao.updateKwhImagePath(updatedData.kwhImage, updatedData.consumerAcNo)
//                updatedData.toMeterDataRemote()
//            }
//        }.awaitAll()
//    }

    private suspend fun processData(
        batch: List<MeterData>
    ): List<MeterData> = coroutineScope {
        batch.map { data ->
            async {
                uploadImages(data)
            }
        }.awaitAll()
    }

    suspend fun getMrSubdiv(
        mrId: String
    ): Resource<MrSubdivResponse> {

        return safeApiCall {
            api.getMrSubdiv(
                MrSubDivRequest(
                    mr_id = mrId
                )
            ).body() ?: throw Exception("Empty response")
        }
    }

//    private suspend fun processDataForS3(
//        batch: List<MeterData>
//    ): List<MeterData> = coroutineScope {
//
//        batch.map { data ->
//            async {
//                uploadImages(data)
//            }
//        }.awaitAll()
//    }

    suspend fun uploadBatchFileToS3(
        file: File,
        discom: String,
        month: String,
        section: String,
        mrId: String,
        onUpload: (suspend (url: String) -> Unit)? = null
    ): S3UploadResult = suspendCancellableCoroutine { continuation ->

        val transferUtility = TransferUtility.builder()
            .context(context)
            .s3Client(AmazonS3Client(provider, region))
            .awsConfiguration(AWSConfiguration(context))
            .build()

        val folderPath = "$discom/incoming/t2/$month/$section/$mrId"

        val listener = object : TransferListener {

            override fun onProgressChanged(id: Int, curr: Long, tot: Long) {}

            override fun onStateChanged(id: Int, state: TransferState?) {

                when (state) {

                    TransferState.COMPLETED -> {

                        Log.d("BATCH", "Batch uploaded successfully")

                        CoroutineScope(Dispatchers.IO).launch {

                            onUpload?.invoke(
                                s3Client.getResourceUrl(
                                    "trueread-t2-flow/$folderPath",
                                    file.name
                                )
                            )

                            if (continuation.isActive) {
                                continuation.resume(S3UploadResult(
                                    success = true
                                )) { cause ->
                                    Log.d(
                                        "BATCH",
                                        "Continuation cancelled: ${cause.message}"
                                    )
                                }
                            }
                        }
                    }

                    TransferState.FAILED -> {
                        val reason = "TransferState.FAILED"

                        Log.e("BATCH", "Batch upload failed")

                        if (continuation.isActive) {
                            continuation.resume(S3UploadResult(
                                success = false,
                                reason = reason
                            )) { cause ->
                                Log.d(
                                    "BATCH",
                                    "Continuation cancelled: ${cause.message}"
                                )
                            }
                        }
                    }

                    else -> {
                        Log.d("BATCH", "State: $state")
                    }
                }
            }

            override fun onError(id: Int, ex: Exception?) {

                val reason = if (ex != null) {
                    "${ex.javaClass.simpleName}: ${ex.message}"
                } else {
                    "Unknown S3 error"
                }
                Log.e(
                    "BATCH",
                    ex?.message ?: "Unknown Error"
                )

                if (continuation.isActive) {
                    continuation.resume( S3UploadResult(
                        success = false,
                        reason = reason
                    )) { cause ->
                        Log.d(
                            "BATCH",
                            "Continuation cancelled: ${cause.message}"
                        )
                    }
                }
            }
        }

        transferUtility.upload(
            "trueread-t2-flow/$folderPath",
            file.name,
            file
        ).setTransferListener(listener)
    }

    /**
     * Uploads images associated with the meter data to AWS S3.
     *
     * @param data The meter data containing image paths.
     * @return The updated meter data with image URLs.
     */

    private fun createJsonFile(
        context: Context,
        fileName: String,
        json: String
    ): File {

        val pendingDir = File(context.filesDir, "s3_pending").apply {
            if (!exists()) {
                mkdirs()
            }
        }

        val file = File(pendingDir, fileName)

        file.writeText(json)

        Log.d(
            "S3_JSON",
            "JSON file created: name=${file.name}, path=${file.absolutePath}, size=${file.length()} bytes"
        )

        return file
    }
    private suspend fun uploadImages(data: MeterData): MeterData = coroutineScope {
        val path = "Image not found in phone"

        suspend fun uploadImageIfExists(
            imagePath: String,
            section: String
        ): String {

//            FileLogger.logFileState("UPLOAD_ORIGINAL", imagePath)

            if (imagePath.isBlank()) {
                return ""
            }

            return try {

                val actualPath = when {
                    imagePath.startsWith("file:") -> {
                        imagePath.removePrefix("file:")
                    }

                    imagePath.startsWith("content://") -> {
                        val safeFile = getSafeFile(imagePath)
                        safeFile?.absolutePath ?: ""
                    }

                    else -> imagePath
                }

                val originalFile = File(actualPath)

                Log.d(
                    "UPLOAD_CHECK", """
            imagePath = $imagePath
            actualPath = $actualPath
            exists = ${originalFile.exists()}
        """.trimIndent()
                )
                val mrId = meterDao.getMrID()

//                uploadLogsToServer(
//                    "7.2.13_SBFG ${
//                        SimpleDateFormat(
//                            "yyyy-MM-dd-HH-mm-ss",
//                            Locale.getDefault()
//                        ).format(Date())
//                    } : $imagePath, $actualPath, ${originalFile.exists()},  LAST_MODIFIED: ${
//                        Date(
//                            File(imagePath.removePrefix("file:")).lastModified()
//                        )
//                    }\n" +
//                            "        DIR_CONTENTS: ${
//                                File(imagePath.removePrefix("file:")).parentFile?.listFiles()
//                                    ?.map { it.name }
//                            }", mrId)
                if (originalFile.exists()) {

                    uploadImageToS3(originalFile, section, null)

                } else {
                    "Image not found in phone"
                }

            } catch (e: Exception) {

                Log.e("UPLOAD_ERROR", e.stackTraceToString())

                "Image not found in phone"
            }
        }

        val newMdImage = async { uploadImageIfExists(data.mdImage, data.section) }
        val newPfImage = async { uploadImageIfExists(data.pfImage, data.section) }
        val newKwhImage = async { uploadImageIfExists(data.kwhImage, data.section) }
        val newKvahImage = async { uploadImageIfExists(data.Kvah_Image, data.section) }
        val newEKwhImage = async { uploadImageIfExists(data.eKwh_Image, data.section) }
        val newEKvahImage = async { uploadImageIfExists(data.eKvah_Image, data.section)}

        val newMeterData = data.copy().apply {
            mdImage = newMdImage.await()
            pfImage = newPfImage.await()
            kwhImage = newKwhImage.await()
            Kvah_Image = newKvahImage.await()
            eKwh_Image = newEKwhImage.await()
            eKvah_Image = newEKvahImage.await()

        }
        newMeterData
    }


    fun getOutputDirectory(context: Context): File {
        val dir = File(context.filesDir, "trueread_images").apply {
            if (!exists()) mkdirs()
        }

        val noMediaFile = File(dir, ".nomedia")
        if (!noMediaFile.exists()) {
            noMediaFile.createNewFile()
        }

        return dir
    }

    suspend fun uploadLogsToServer(log: String, mr_id: String) {

//        val logsList = FileLogger.getLogs()


//        val body = logsList.toRequestBody("text/plain".toMediaTypeOrNull())
        val request = listOf(
            LogsRequest(
                mr_id = mr_id,
                logs = log
            )
        )

        try {
            val response = api.uploadLogs(request)

            // if success → clear logs
//            FileLogger.clearLogs()
            Log.e("LOG_UPLOAD", "$response")

        } catch (e: Exception) {
            Log.e("LOG_UPLOAD", "Failed: ${e.message}")
        }
    }

    private fun getSafeFile(imagePath: String): File? {
        return try {
            val uri = Uri.parse(imagePath)
            val outputDirectory = context.filesDir

            val fileName = "upload_${System.currentTimeMillis()}.jpg"
            val tempFile = File(outputDirectory, fileName)

            when (uri.scheme) {

                "file", null -> {
                    val originalFile = if (uri.scheme == "file") {
                        File(uri.path!!)
                    } else {
                        File(imagePath)
                    }

                    if (originalFile.exists()) {
                        originalFile.copyTo(tempFile, overwrite = true)
                        tempFile
                    } else null
                }

                "content" -> {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        tempFile.outputStream().use { output ->
                            input.copyTo(output)
                        }
                    }
                    tempFile
                }

                else -> null
            }

        } catch (e: Exception) {
            Log.e("FILE_FIX", "Error: ${e.message}")
            null
        }
    }
    /**
     * Analyzes OCR reading against manual reading to determine status and exceptions.
     *
     * @param ocrReading The OCR reading.
     * @param manualReading The manual reading.
     * @param kwhOcrException The exception message for OCR reading.
     * @return A pair containing the status and exception message.
     */
    private fun analyseReading(
        ocrReading: String,
        manualReading: String,
        kwhOcrException: String,
    ): Pair<String, String> {
        var ocrReadingStatus = ""
        var ocrReadingException = ""
        if (ocrReading != "") {
            if (ocrReading != "Not Found") {
                try {
                    if (ocrReading.toFloat() != manualReading.toFloat()) {
                        ocrReadingStatus = "Failed"
                        ocrReadingException = "Incorrect Reading"

                    } else {
                        ocrReadingStatus = "Passed"

                    }

                } catch (e: Exception) {
                    Log.d("FATAL", "analyseReading: $e")
                    ocrReadingStatus = "Failed"
                    ocrReadingException = kwhOcrException
                }
            } else {
                ocrReadingStatus = "Failed"
                ocrReadingException = kwhOcrException
            }
        }
        return Pair(ocrReadingStatus, ocrReadingException)
    }

    /**
     * Checks if the given date is the last day of the month.
     *
     * @param date The date to be checked.
     * @return True if the date is the last day of the month, false otherwise.
     */
    @RequiresApi(Build.VERSION_CODES.O)
    private fun deleteData(date: String): Boolean {
        Log.d("FATAL", "deleteData: $date")
        val givenDate = LocalDate.parse(date, DateTimeFormatter.ofPattern("yyyy-MM-dd"))
        val lastDayOfMonthDateGivenDate = givenDate.withDayOfMonth(
            givenDate.month.length(givenDate.isLeapYear)
        )
        val sdf = SimpleDateFormat("yyyy-MM-dd")
        val today = sdf.format(Date())
        Log.d("FATAL", "onViewCreated: ${today == lastDayOfMonthDateGivenDate.toString()}")
        return today == lastDayOfMonthDateGivenDate.toString()
    }

    /**
     * Uploads an image file to AWS S3.
     *
     * @param file The image file to be uploaded.
     * @param section The section name to be used in the S3 path.
     * @param onUpload Callback to be invoked upon successful upload.
     * @return The URL of the uploaded image.
     */
    suspend fun uploadImageToS3(
        file: File,
        section: String,
        onUpload: (suspend (imgUrl: String) -> Unit)?
    ): String {

        val transferUtility = TransferUtility.builder()
            .context(context)
            .s3Client(AmazonS3Client(provider, region))
            .awsConfiguration(AWSConfiguration(context))
            .build()

        val listener = object : TransferListener {
            override fun onProgressChanged(id: Int, curr: Long, tot: Long) {}
            override fun onStateChanged(id: Int, state: TransferState?) {
                when (state) {
                    TransferState.COMPLETED -> {
                        Log.i("Demo", "Upload succeeded.")

                        CoroutineScope(Dispatchers.IO).launch {
                            if (onUpload != null) {
                                onUpload(
                                    s3Client.getResourceUrl(
                                        "sujanix/meter-images/$readingMonth/$section",
                        //                                    "truereadlink-bucket/meter-images",
                                        file.name
                                    )
                                )
                            }
                        }
                    }
                    TransferState.FAILED -> { /* handle err */
                        Log.d("FATAL", "onStateChanged: FAILED")
//                        throw Exception("Unable to upload image")
                    }
                    else -> { /* handle cases... */
                        Log.d("FATAL", "onStateChanged: Unknown error occurred! $state")
//                        throw Exception("Unknown error occurred!")
                    }
                }
            }

            override fun onError(id: Int, ex: Exception?) { /* handle err */
                Log.d("FATAL", "onError: ${ex?.message}")
            }
        }

        transferUtility.upload(
            "sujanix/meter-images/$readingMonth/$section",
            file.name,
            file
        )
            .setTransferListener(listener)

        return s3Client.getResourceUrl(
            "sujanix/meter-images/$readingMonth/$section",
            file.name
        )
    }
    /**
     * Updates the push status of the meter data in the local database.
     *
     * @param isPushed Boolean indicating if the data has been pushed.
     * @param consumerId The consumer ID of the meter data to be updated.
     */
    suspend fun isDataPushed(isPushed: Boolean, consumerId: String){
        meterDao.dataPushed(isPushed, consumerId)
    }

    /**
     * Registers a new user using the provided registration data.
     *
     * @param registerData The registration data.
     * @return A [Resource] representing the result of the registration operation.
     */
    suspend fun registerUser(
        registerData: RegisterData,
    ) = safeApiCall {
        api.registerUser(registerData)
    }

    /**
     * Logs in a user using the provided login data.
     *
     * @param loginData The login data.
     * @return A [Resource] representing the result of the login operation.
     */
    suspend fun loginUser(
        loginData: LoginData,
    ) = safeApiCall {
        api.loginUser(loginData)
    }

    /**
     * Updates billing data in the local database.
     *
     * @param baConsumerId The consumer ID.
     * @param baAccId The account ID.
     * @param baPresentReadingStatus The present reading status.
     * @param baMrc The meter reading code.
     * @param baMru The meter reading unit.
     * @param baSubDiv The subdivision.
     * @param baDiv The division.
     * @param baLat The latitude.
     * @param baLong The longitude.
     * @param baAgencyId The agency ID.
     * @param baBillId The bill ID.
     * @param baBillDate The bill date.
     * @param bdPrevReadingStatus The previous reading status.
     */
    suspend fun updateBillingData(
        baConsumerId: String,
        baAccId: String,
        baPresentReadingStatus: String,
        baMrc: String, baMru: String,
        baSubDiv: String, baDiv: String,
        baLat: String, baLong: String,
        baAgencyId: String, baBillId: String,
        baBillDate: String,
        bdPrevReadingStatus: String,
    ) {
        meterDao.updateBillingData(
            baConsumerId,
            baAccId,
            baPresentReadingStatus,
            baMrc,
            baMru,
            baSubDiv,
            baDiv,
            baLat,
            baLong,
            baAgencyId,
            baBillId,
            baBillDate,
            bdPrevReadingStatus
        )
    }

    /**
     * Retrieves billing data from a content provider and updates the local database.
     */
    suspend fun getBillingData(){
//        val uri = Uri.parse("content://com.sujanix.truereadlink.contentProvider.BillingIMEIProvider/e_imei")
        val billingList = mutableListOf<BillingData>()
        try {
            val uri = Uri.parse("content://com.sujanix.truereadlink.provider/bill")
            val cursor = context.contentResolver.query(uri, null, null, null, "_id")

            if (cursor != null) {
                while (cursor.moveToNext()) {
                    billingList.add(
                        BillingData(
//                        cursor.getString(0) ?: "",
                            cursor.getString(1) ?: "",
                            cursor.getString(2) ?: "",
                            cursor.getString(3) ?: "",
                            cursor.getString(4) ?: "",
                            cursor.getString(5) ?: "",
                            cursor.getString(6) ?: "",
                            cursor.getString(7) ?: "",
                            cursor.getString(8) ?: "",
                            cursor.getString(9) ?: "",
                            cursor.getString(10) ?: "",
                            cursor.getString(11) ?: "",
                            cursor.getString(12) ?: "",
                            cursor.getString(13) ?: "",
                            cursor.getString(14) ?: "",
                            cursor.getString(15) ?: "",
                            cursor.getString(16) ?: "",
                            cursor.getString(17) ?: "",
                            cursor.getString(18) ?: "",
                            cursor.getString(19) ?: ""
                        )
                    )
                }
            } else {
                Handler(Looper.getMainLooper()).post {
                    Toast.makeText(
                        context,
                        "Error: cursor is null",
                        Toast.LENGTH_LONG
                    )
                        .show()
                }
            }
            cursor?.close()
            val listALl = getMeterData()
            val list = listALl.filter { it.BA_Bill_ID == "" }
            if (list.isNotEmpty()) {
                list.forEach {
                    if (billingList.isNotEmpty()) {
                        val consumerBill = billingList.filter { bill ->
                            bill.baConsumerId == it.consumerAcNo
                        }
                        if (consumerBill.isNotEmpty()) {
                            val billData = consumerBill.last()

                            updateBillingData(
                                baConsumerId = billData.baConsumerId,
                                baAccId = billData.baAccId,
                                baPresentReadingStatus = billData.baPresentReadingStatus,
                                baMrc = billData.baMrc,
                                baMru = billData.baMru,
                                baSubDiv = billData.baSubDiv,
                                baDiv = billData.baDiv,
                                baLat = billData.baLat,
                                baLong = billData.baLong,
                                baAgencyId = billData.baAgencyId,
                                baBillId = billData.baBillId,
                                baBillDate = billData.baBillDate,
                                bdPrevReadingStatus = billData.bdPrevReadingStatus
                            )
                            meterDao.dataPushed(false, it.consumerAcNo)
                            syncBulkData(backGroundSync = true)
                        }
                    }
                }
            }
            context.contentResolver.delete(Uri.parse("content://com.sujanix.truereadlink.provider/bill"), null, null)
        } catch (e: Exception) {
            Handler(Looper.getMainLooper()).post {
                Toast.makeText(
                    context,
                    "Error: ${e.message}",
                    Toast.LENGTH_LONG
                )
                    .show()
            }
        }
    }


    /**
     * Converts a file to a MultipartBody.Part for multipart upload.
     *
     * @param file The file to be converted.
     * @param name The name of the part.
     * @return The MultipartBody.Part object.
     */


    private fun fileToMultipartBodyPart(file: File?, name: String): MultipartBody.Part {
        return if (file != null) {
            val requiredFile = file.asRequestBody("multipart/form-data".toMediaTypeOrNull())
            MultipartBody.Part.createFormData(name, file.name, requiredFile)
        } else {
            val requiredFile = "".makeRequestBody()
            MultipartBody.Part.createFormData(name, "", requiredFile)
        }
    }
    /**
     * Retrieves live meter data from the database.
     *
     * @return A LiveData object containing the meter data.
     */
    fun getMeterDataLive() = meterDao.getMeterDataLive()

    /**
     * Converts a string to a RequestBody for multipart upload.
     *
     * @return The RequestBody object.
     */
    private fun String.makeRequestBody(): RequestBody =
        this.toRequestBody("multipart/form-data".toMediaTypeOrNull())

    /**
     * Converts a list of MeterData objects to a RequestBody for multipart upload.
     *
     * @return The RequestBody object.
     */
    private fun List<MeterData>.makeRequestBody(): RequestBody =
        this.toString().toRequestBody("multipart/form-data".toMediaTypeOrNull())

    /**
     * Logs information about a file.
     *
     * @param file The file to be logged.
     */
    private fun getFileInfo(file: File) {
        val fileName = file.name
        val dir = file.parent
        Log.d("FileInfo", "$file + $fileName, $dir")
        val path = file.path
        Log.d("file", path)
    }

    /**
     * Inserts a list of SectionData objects into the local database.
     *
     * @param sectionList The list of SectionData objects to be inserted.
     */

    suspend fun insertSectionList(sectionList: List<SectionData>) {
        meterDao.insertSectionData(sectionList)
    }
    /**
     * Deletes all SectionData objects from the local database.
     */
    suspend fun deleteSectionData(){
        meterDao.sectionDataDeleteAll()
    }

    /**
     * Retrieves all SectionData objects from the local database.
     *
     * @return A list of SectionData objects.
     */

    suspend fun getSectionData() = meterDao.getSectionData()

    /**
     * Retrieves SectionData from the API.
     *
     * @return A [Resource] representing the result of the API call.
     */
    suspend fun getSectionDataApi() = safeApiCall{ api.getSectionData() }
    /**
     * Checks if an image is a spoofed image using the API.
     *
     * @param file The image file to be checked.
     * @return A [Resource] representing the result of the API call.
     */
    suspend fun isImageSpoof(file: File?): Resource<SpoofResponse>{
        Log.d("Fatal", "spoofResponse: ${file!!.absolutePath}")
        val fileToSend: MultipartBody.Part = fileToMultipartBodyPart(file,"file")
        return safeApiCall {
            api.isImageSpoof(fileToSend)
        }
    }

    /**
     * Checks the past status of a consumer using the API.
     *
     * @param consumerNo The consumer number.
     * @return A [Resource] representing the result of the API call.
     */
    suspend fun checkPastStatus(consumerNo: PastStatusRequest): Resource<PastStatusResponse>{
        return safeApiCall {
            api.checkPastStatus(consumerNo)
        }
    }



    /**
     * Triggers a spoof check using the API.
     *
     * @return A [Resource] representing the result of the API call.
     */
    suspend fun spoofTrigger() = safeApiCall { api.spoofTrigger() }
    /**
     * Triggers an original image check using the API.
     *
     * @param mrID The meter reading ID.
     * @return A [Resource] representing the result of the API call.
     */
    suspend fun originalImageTrigger(mrID: MrId) = safeApiCall { api.originalImageTrigger(mrID) }

    suspend fun setDataUploadBatchSize(batchSize: Int){
        preferences.setDataUploadBatchSize(batchSize)
    }
    private fun getDataUploadBatchSize() = preferences.getDataUploadBatchSize()

    suspend fun getOldData(cutoffTimestamp: Long): List<MeterData> {
        return meterDao.getOldData(cutoffTimestamp)
    }


}