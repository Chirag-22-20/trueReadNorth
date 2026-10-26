package com.sujanix.truereadlink.data.repository

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.sujanix.truereadlink.utils.AppLog as Log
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
import com.sujanix.truereadlink.data.local.dao.MeterDao
import com.sujanix.truereadlink.data.local.entity.SectionData
import com.sujanix.truereadlink.data.model.BillingData
import com.sujanix.truereadlink.data.model.LoginData
import com.sujanix.truereadlink.data.model.MeterData
import com.sujanix.truereadlink.data.model.MrSubDivRequest
import com.sujanix.truereadlink.data.model.MrSubdivResponse
import com.sujanix.truereadlink.data.remote.Resource
import com.sujanix.truereadlink.data.remote.UserApi
import com.sujanix.truereadlink.data.remote.request.MeterDataRemote
import com.sujanix.truereadlink.data.remote.request.MrId
import com.sujanix.truereadlink.data.remote.request.PastStatusRequest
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
import java.time.format.DateTimeFormatter
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.sujanix.truereadlink.data.remote.S3Uploader
import com.sujanix.truereadlink.data.remote.response.ErrorConsumer
import com.sujanix.truereadlink.data.intake.IntakeSync
import com.sujanix.truereadlink.data.local.dao.OutboxDao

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
    private val preferences: UserPreferences,
    private val s3Uploader: S3Uploader,
    private val intakeSync: IntakeSync,
    private val outboxDao: OutboxDao,
) : BaseRepository() {

    private val TAG: String = "UserRepository"

    private companion object {
        const val TWO_HOURS_MS = 2 * 60 * 60 * 1000L
        const val IMAGE_NOT_FOUND = "Image not found in phone"
    }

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

    /** Serialises sync runs: the worker, the summary screen and the billing observer can all trigger one. */
    private val syncMutex = Mutex()

    /**
     * Pushes un-synced readings in batches, now straight to DynamoDB (TrueReadIntakeSouth) instead
     * of consumers_bulk. Everything about WHEN and HOW MUCH is unchanged:
     *
     * Foreground rule (unchanged): a batch is only sent once at least `batchSize` readings are
     * pending or one is older than two hours. Background syncs always send.
     *
     * A reading is done (isPushed) once DynamoDB confirms it: written to TrueReadIntakeSouth, or,
     * when it breaks a contract rule, reported to TrueReadFailedSouth. Network, throttling and
     * key problems stop the run with everything not yet confirmed still pending, as before.
     *
     * What changed:
     *  - A reading is sent only after every one of its images is confirmed in S3; otherwise it
     *    stays pending for the next run (images were previously "uploaded" fire-and-forget).
     *  - Only consumers the server accepted are marked pushed. The old check
     *    `failed_consumers.any { it != data }` marked every record pushed as soon as the server
     *    reported two or more failures.
     *  - Each record is tried once per run, so a record the server keeps rejecting can no longer
     *    make the sync recurse forever.
     *  - The returned [Resource] reflects what happened (it used to always say "pushed"), and the
     *    data layer no longer shows Toasts (the background worker used to pop them too).
     */
    suspend fun syncBulkData(backGroundSync: Boolean = false): Resource<AddConsumerResponse> =
        syncMutex.withLock {
            val batchSize = getDataUploadBatchSize().coerceAtLeast(1)
            val attempted = HashSet<String>()
            val failed = mutableListOf<ErrorConsumer>()
            var pushed = 0
            var reported = 0

            while (true) {
                val pending = getMeterData().filter { !it.isPushed && it.consumerAcNo !in attempted }
                if (pending.isEmpty()) break
                if (!backGroundSync && pending.size < batchSize &&
                    pending.none { isOlderThan(it, TWO_HOURS_MS) }
                ) break

                val batch = pending.take(batchSize)
                attempted += batch.map { it.consumerAcNo }

                val prepared = prepareBatch(batch)
                val preparedIds = prepared.map { it.consumerAcNo }.toSet()
                batch.filter { it.consumerAcNo !in preparedIds }.forEach {
                    failed += ErrorConsumer(it.consumerAcNo, "Image upload failed; will retry")
                }
                // Each prepared reading is written to DynamoDB on its own (this replaces the one
                // consumers_bulk call per batch). IntakeSync builds the contract record, validates
                // it and picks the table.
                for (data in prepared) {
                    when (val outcome = intakeSync.send(data)) {
                        IntakeSync.Outcome.Sent -> {
                            meterDao.dataPushed(true, data.consumerAcNo); pushed++
                        }
                        is IntakeSync.Outcome.FailedReported -> {
                            // In TrueReadFailedSouth with its error code: done, nothing is lost.
                            meterDao.dataPushed(true, data.consumerAcNo); reported++
                        }
                        is IntakeSync.Outcome.NotReported ->
                            failed += ErrorConsumer(data.consumerAcNo, outcome.reason)
                        // Network / throttling / keys: stop here, everything not yet confirmed stays pending.
                        is IntakeSync.Outcome.Retry, is IntakeSync.Outcome.AuthProblem -> {
                            val reason = (outcome as? IntakeSync.Outcome.Retry)?.reason
                                ?: (outcome as IntakeSync.Outcome.AuthProblem).reason
                            Log.w(TAG, "DynamoDB upload stopped after pushing $pushed: $reason")
                            return@withLock Resource.Failure(
                                isNetworkError = outcome is IntakeSync.Outcome.Retry,
                                errorCode = null, message = reason, errorBody = null
                            )
                        }
                    }
                }
            }

            Log.i(TAG, "Sync finished: pushed=$pushed reportedToFailedTable=$reported failed=${failed.size}")
            Resource.Success(
                AddConsumerResponse(
                    status = if (failed.isEmpty()) "true" else "false",
                    message = "pushed=$pushed reported=$reported failed=${failed.size}",
                    failed_consumers = failed,
                    version = ""
                )
            )
        }

    /** Called at Submit, after the reading is saved: see [IntakeSync.captureAtSubmit]. */
    suspend fun saveSubmitSnapshot(meterData: MeterData) = intakeSync.captureAtSubmit(meterData)

    /** 60-day clean-up of outbox rows that reached TrueReadIntakeSouth. */
    suspend fun deleteSentOutboxOlderThan(cutoff: Long): Int = outboxDao.deleteSentOlderThan(cutoff)

    /** Number of readings saved on this device that have not reached the server yet. */
    suspend fun pendingCount(): Int = getMeterData().count { !it.isPushed }

    private fun isOlderThan(data: MeterData, ageMs: Long): Boolean {
        val readingDate = data.readingDate.toString().toLongOrNull() ?: return false
        return System.currentTimeMillis() - readingDate >= ageMs
    }

    /** Prepares each record (OCR status + images in S3). Records that cannot be prepared are skipped this run. */
    private suspend fun prepareBatch(batch: List<MeterData>): List<MeterData> = coroutineScope {
        batch.map { data ->
            async {
                runCatching { prepareRecord(data) }
                    .onFailure { Log.w(TAG, "Not sending ${data.consumerAcNo} this run", it) }
                    .getOrNull()
            }
        }.awaitAll().filterNotNull()
    }

    private suspend fun prepareRecord(data: MeterData): MeterData {
        val kwh = if (data.ocrKwhReading != "") {
            analyseReading(data.ocrKwhReading, data.kwhManualReading, data.kwhOcrException)
        } else "" to ""
        val md = if (data.ocrMdReading != "") {
            analyseReading(data.ocrMdReading, data.mdManualReading, data.mdOcrException)
        } else "" to ""
        // PF used to be analysed with the MD exception field.
        val pf = if (data.presentPf != "") {
            analyseReading(data.presentPf, data.pfManualReading, data.pfOcrException)
        } else "" to ""
        val abnormality = if (data.kwhManualReading != "") "Everything is Ok" else data.abnormality

        data.apply {
            ocrKwhStatus = kwh.first
            kwhOcrException = kwh.second
            ocrMdStatus = md.first
            mdOcrException = md.second
            ocrPfStatus = pf.first
            pfOcrException = pf.second
            this.abnormality = abnormality
            presentMeterStatus = if (abnormality == "Everything is Ok") "Ok" else presentMeterStatus
        }
        return uploadImages(data)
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

    /**
     * Uploads every image of [data] and returns a copy whose image fields hold the S3 URLs.
     * Throws if an existing image fails to upload, so the record is not sent with a dead link.
     * A file that no longer exists on the phone is reported as before ("Image not found in phone").
     */
    private suspend fun uploadImages(data: MeterData): MeterData = coroutineScope {
        val folder = "${S3Uploader.METER_IMAGE_BUCKET}/${S3Uploader.readingMonthFolder()}/${data.section}"

        suspend fun uploadImageIfExists(imagePath: String): String {
            if (imagePath.isBlank()) return ""
            var tempCopy: File? = null
            val file = when {
                imagePath.startsWith("file:") -> File(imagePath.removePrefix("file:"))
                imagePath.startsWith("content://") -> getSafeFile(imagePath).also { tempCopy = it }
                else -> File(imagePath)
            }
            if (file == null || !file.isFile) {
                Log.w(TAG, "Image missing on device for ${data.consumerAcNo}: $imagePath")
                return IMAGE_NOT_FOUND
            }
            return try {
                s3Uploader.upload(folder, file)
            } finally {
                tempCopy?.delete() // content:// images are copied to a temp file; don't leak it
            }
        }

        val newMdImage = async { uploadImageIfExists(data.mdImage) }
        val newPfImage = async { uploadImageIfExists(data.pfImage) }
        val newKwhImage = async { uploadImageIfExists(data.kwhImage) }
        val newKvahImage = async { uploadImageIfExists(data.Kvah_Image) }
        val newEKwhImage = async { uploadImageIfExists(data.eKwh_Image) }
        val newEKvahImage = async { uploadImageIfExists(data.eKvah_Image) }

        data.copy().apply {
            mdImage = newMdImage.await()
            pfImage = newPfImage.await()
            kwhImage = newKwhImage.await()
            Kvah_Image = newKvahImage.await()
            eKwh_Image = newEKwhImage.await()
            eKvah_Image = newEKvahImage.await()
        }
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

    /** Uploads the meter reader's profile photo; returns the URL format the server expects. */
    suspend fun uploadReaderPhoto(file: File): String {
        s3Uploader.upload(S3Uploader.READER_PHOTO_BUCKET, file)
        return "https://truereadlink-bucket.s3.us-east-1.amazonaws.com/meter-reader-images/${file.name}"
    }

    /** Uploads one meter image and returns its URL once S3 confirms it. Throws on failure. */
    suspend fun uploadImageToS3(file: File, section: String): String =
        s3Uploader.upload("${S3Uploader.METER_IMAGE_BUCKET}/${S3Uploader.readingMonthFolder()}/$section", file)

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
    suspend fun getBillingData() {
        val billingList = mutableListOf<BillingData>()
        try {
            val uri = Uri.parse("content://com.sujanix.truereadlink.provider/bill")
            context.contentResolver.query(uri, null, null, null, "_id")?.use { cursor ->
                while (cursor.moveToNext()) {
                    billingList.add(
                        BillingData(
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
            } ?: Log.w(TAG, "Billing provider returned no cursor")

            if (billingList.isEmpty()) return

            var updated = 0
            getMeterData().filter { it.BA_Bill_ID == "" }.forEach { meter ->
                val billData = billingList.lastOrNull { bill -> bill.baConsumerId == meter.consumerAcNo }
                    ?: return@forEach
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
                // Re-send this reading so the server receives the bill details too.
                meterDao.dataPushed(false, meter.consumerAcNo)
                updated++
            }
            // One sync for all updated readings (it used to run a full sync per consumer).
            if (updated > 0) syncBulkData(backGroundSync = true)
            context.contentResolver.delete(uri, null, null)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to merge billing data", e)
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

    suspend fun getOldPushedData(cutoffTimestamp: Long): List<MeterData> =
        meterDao.getOldPushedData(cutoffTimestamp)


}
