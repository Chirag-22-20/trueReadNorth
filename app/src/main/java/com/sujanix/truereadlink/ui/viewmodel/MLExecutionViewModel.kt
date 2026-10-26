package com.sujanix.truereadlink.ui.viewmodel

import android.content.Context
import com.sujanix.truereadlink.session.consumerSession
import android.graphics.Bitmap
import com.sujanix.truereadlink.utils.AppLog as Log
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.qualifiers.ApplicationContext
import com.sujanix.truereadlink.worker.MeterDataWorker
import com.sujanix.truereadlink.data.model.ModelExecutionResult
//import com.sujanix.truereadlink.OCRModelExecutor
import com.sujanix.truereadlink.data.local.entity.Meter
import com.sujanix.truereadlink.data.local.entity.SectionData
import com.sujanix.truereadlink.data.model.MeterData
import com.sujanix.truereadlink.data.model.MrSubdivResponse
import com.sujanix.truereadlink.data.remote.Resource
import com.sujanix.truereadlink.data.remote.request.MrId
import com.sujanix.truereadlink.data.remote.request.PastStatusRequest
import com.sujanix.truereadlink.data.remote.response.AddConsumerResponse
import com.sujanix.truereadlink.data.remote.response.PastStatusResponse
import com.sujanix.truereadlink.data.remote.response.SpoofResponse
import com.sujanix.truereadlink.data.remote.response.TriggerResponse
import com.sujanix.truereadlink.data.repository.MeterRepository
import com.sujanix.truereadlink.data.repository.UserRepository
import com.sujanix.truereadlink.di.AppModule.ApplicationScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

private const val TAG = "MLExecutionViewModel"

/**
 * ViewModel for managing machine learning model execution and data operations related to meters.
 * Handles applying OCR models and managing meter data.
 *
 * @property repository The repository used for meter data operations.
 * @property userRepository The repository used for user data operations.
 */
@HiltViewModel
class MLExecutionViewModel @Inject constructor(
    val repository: MeterRepository,
    val userRepository: UserRepository,
    @ApplicationScope private val applicationScope: CoroutineScope,
    @ApplicationContext private val appContext: Context,
) : ViewModel() {

//    private val _resultingBitmap = MutableLiveData<ModelExecutionResult?>()
//
//    val resultingBitmap: MutableLiveData<ModelExecutionResult?>
//        get() = _resultingBitmap

    /**
     * A [MutableSharedFlow] that emits [ModelExecutionResult] objects.
     * It emits the result of the OCR model execution or null if an error occurs.
     */

    private val _resultingBitmap = MutableSharedFlow<ModelExecutionResult?>()
    val resultingBitmap = _resultingBitmap.asSharedFlow()


    /**
     * Applies the given OCR model to the provided bitmap and emits the result.
     * Runs on the specified [inferenceThread] dispatcher.
     *
     * @param context The context from which the method is called.
     * @param fileName The bitmap image to be processed by the OCR model.
     * @param ocrModel The OCR model to be applied.
     * @param inferenceThread The dispatcher to run the inference on.
     */
//    fun onApplyModel(
//        context: Context,
//        fileName: Bitmap,
//        ocrModel: OCRModelExecutor?,
//        inferenceThread: ExecutorCoroutineDispatcher,
//    ) {
//        viewModelScope.launch(inferenceThread) {
//
//            try {
//                val result = ocrModel?.execute(fileName)
//                _resultingBitmap.emit(result!!)
//                Log.d("ViewmodelOCR", result.toString())
//            } catch (e: Exception) {
//                Log.e(TAG, "Fail to execute OCRModelExecutor: ${e.message}")
//                _resultingBitmap.emit(null)
//            }
//        }
//    }

    /**
     * Inserts the provided [MeterData] into the repository.
     *
     * @param meterData The meter data to be inserted into the repository.
     */
    fun insertConsumerData(meterData: MeterData) = applicationScope.launch {
        repository.insert(meterData)
    }

    suspend fun saveSummaryAndSync(meterData: MeterData, consumerNo: String) {
        fun fileState(path: String): String {
            if (path.isBlank()) return "blank"
            val file = runCatching {
                val uri = android.net.Uri.parse(path)
                if (uri.scheme == "file") File(uri.path.orEmpty()) else File(path)
            }.getOrNull() ?: return "invalid_path"
            return "path=$path exists=${file.isFile} size=${file.length()} lastModified=${file.lastModified()}"
        }

        Log.i(
            "METER_IMAGE_TRACE",
            "stage=summary_save_start consumer=$consumerNo " +
                "kwh{${fileState(meterData.kwhImage)}} " +
                "md{${fileState(meterData.mdImage)}} " +
                "pf{${fileState(meterData.pfImage)}} " +
                "kvah{${fileState(meterData.Kvah_Image)}} " +
                "ekwh{${fileState(meterData.eKwh_Image)}} " +
                "ekvah{${fileState(meterData.eKvah_Image)}}"
        )
        repository.insert(meterData)
        // Keeps meter type / kVAh status and the save time for the DynamoDB record (the billing
        // merge overwrites those meter_table columns before the reading is sent).
        userRepository.saveSubmitSnapshot(meterData)
        Log.i("METER_IMAGE_TRACE", "stage=summary_save_complete consumer=$consumerNo")
        val synced = try {
            val syncResult = userRepository.syncBulkData()
            Log.d(TAG, "Summary record saved; DynamoDB sync result: $syncResult")
            syncResult is Resource.Success && syncResult.value.status == "true"
        } catch (e: Exception) {
            Log.e(TAG, "Summary record saved, but DynamoDB sync failed", e)
            false
        }
        // The reading is safe on the device either way; make sure it goes up once there is network.
        if (!synced) MeterDataWorker.requestSyncNow(appContext, source = "summary")
        repository.tempDeleteAll(consumerNo)
        appContext.consumerSession().finish(consumerNo)
    }

    /**
     * Retrieves meter data from the repository.
     * This method is suspended and should be called from a coroutine or another suspending function.
     *
     * @return A list of [MeterData] objects.
     */
    suspend fun getMeterData() = repository.getMeterData()


    fun updateBillingData(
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
        viewModelScope.launch {
//            repository.updateBillingData(baConsumerId, baAccId, baPresentReadingStatus, baMrc, baMru, baSubDiv, baDiv, baLat, baLong, baAgencyId, baBillId, baBillDate, bdPrevReadingStatus)
        }
    }

    fun tempMeterInsert(meter: Meter) = applicationScope.launch {
        try {
            repository.insertTempData(meter)
        } catch (error: Exception) {
            Log.e(TAG, "Failed to persist temporary meter row for ${meter.consumerNo}/${meter.isKwhOrMD}", error)
        }

    }

    suspend fun saveTempMeter(meter: Meter) {
        repository.insertTempData(meter)
    }

    fun tempDeleteAll(cons:String) = applicationScope.launch {
        Log.d(TAG, "tempDeleteAll: DELETED")
        repository.tempDeleteAll(cons)
    }

    private val _subdivision =
        MutableLiveData<Resource<MrSubdivResponse>>()

    val subdivision: LiveData<Resource<MrSubdivResponse>> =
        _subdivision

    fun getMrSubdiv(mrId: String) {

        viewModelScope.launch {

            _subdivision.postValue(Resource.Loading)

            try {
                val response =
                    userRepository.getMrSubdiv(mrId)
                _subdivision.postValue(response)

            } catch (e: Exception) {

                _subdivision.postValue(
                    Resource.Failure(
                        isNetworkError = false,
                        errorCode = null,
                        message = e.message,
                        errorBody = null
                    )
                )
            }
        }
    }

    fun getConsumerId(consumerNo: String) = userRepository.getConsumerId(consumerNo)
    fun updateMeterData(meterData: MeterData){
        applicationScope.launch {
            userRepository.updateMeterData(meterData)
        }
    }

    val tempGetMeter: LiveData<List<Meter>> = repository.tempGetMeter

    val getMeterDataLive: LiveData<List<MeterData>> = userRepository.getMeterDataLive()

    private val _spoofResponse: MutableLiveData<Resource<SpoofResponse>> = MutableLiveData()
    val spoofResponse: LiveData<Resource<SpoofResponse>>
        get() = _spoofResponse


    fun checkSpoof(file: File?){
        viewModelScope.launch {
            _spoofResponse.postValue(Resource.Loading)
            _spoofResponse.postValue(userRepository.isImageSpoof(file))
        }
    }

    private val _pastStatusResponse: MutableLiveData<Resource<PastStatusResponse>> =
        MutableLiveData()
    val pastStatusResponse: LiveData<Resource<PastStatusResponse>>
        get() = _pastStatusResponse

    fun checkPastBillingStatus(consumerNo: PastStatusRequest){
        viewModelScope.launch {
            _pastStatusResponse.postValue(Resource.Loading)
            _pastStatusResponse.postValue(userRepository.checkPastStatus(consumerNo))
        }
    }

    private val _spoofTriggeredResponse: MutableLiveData<Resource<TriggerResponse>> =
        MutableLiveData()
    val spoofTriggeredResponse: LiveData<Resource<TriggerResponse>>
        get() = _spoofTriggeredResponse

    fun spoofTriggered(){
        viewModelScope.launch {
            _spoofTriggeredResponse.postValue(Resource.Loading)
            _spoofTriggeredResponse.postValue(userRepository.spoofTrigger())
        }
    }

    private val _sectionDataResponse: MutableLiveData<Resource<List<SectionData>>> =
        MutableLiveData()
    val sectionDataResponse: LiveData<Resource<List<SectionData>>>
        get() = _sectionDataResponse

    fun getSectionData(){
        viewModelScope.launch {
            _sectionDataResponse.postValue(Resource.Loading)
            _sectionDataResponse.postValue(userRepository.getSectionDataApi())

        }
    }

    fun insertMeterStatus(
        consumerNo: String,
        meterStatus: String,
        abnormalities: String,
        remark: String,
        image: String
    ){
        applicationScope.launch {
            repository.insertMeterStatus(
                consumerNo, meterStatus, abnormalities, remark, image
            )
        }
    }

    fun insertReadingData(
        consumerNo: String,
        ocrKwhStatus: String,
        kwhImage: String,
        ocrKwhReading: String,
        kwhManualReading: String,
        ocrKwhException: String,
        parameterException: String,
        isObjectMeter: String,
        mrSuccessRemark: String
    ){
        applicationScope.launch {
            repository.insertReadingData(
                consumerNo,
                ocrKwhStatus,
                kwhImage,
                ocrKwhReading,
                kwhManualReading,
                ocrKwhException,
                parameterException,
                isObjectMeter,
                mrSuccessRemark
            )
        }
    }

    fun insertMdData(
        consumerNo: String,
        ocrMdStatus: String,
        mdImage: String,
        ocrMdReading: String,
        mdManualReading: String,
        ocrMdException: String,
        parameterException: String
    ){
        applicationScope.launch {
            repository.insertMdData(
                consumerNo,
                ocrMdStatus,
                mdImage,
                ocrMdReading,
                mdManualReading,
                ocrMdException,
                parameterException
            )
        }
    }

    fun insertPfData(
        consumerNo: String,
        ocrPfStatus: String,
        pfImage: String,
        ocrPfReading: String,
        pfManualReading: String,
        ocrPfException: String,
        parameterException: String
    ){
        applicationScope.launch {
            repository.insertPfData(
                consumerNo,
                ocrPfStatus,
                pfImage,
                ocrPfReading,
                pfManualReading,
                ocrPfException,
                parameterException
            )
        }
    }

    private val _originalImageTriggerResponse: MutableLiveData<Resource<TriggerResponse>> =
        MutableLiveData()
    val originalImageTriggerResponse: LiveData<Resource<TriggerResponse>>
        get() = _originalImageTriggerResponse

    fun originalImageTrigger(mrId: MrId){
        viewModelScope.launch {
            _originalImageTriggerResponse.postValue(Resource.Loading)
            _originalImageTriggerResponse.postValue(userRepository.originalImageTrigger(mrId))
        }
    }

    fun setDataUploadBatchSize(batchSize: Int){
        applicationScope.launch {
            userRepository.setDataUploadBatchSize(batchSize)
        }
    }

    private val _addBulkConsumerResponse: MutableLiveData< Resource<AddConsumerResponse>> =
        MutableLiveData()
    val addBulkConsumerResponse: LiveData<Resource<AddConsumerResponse>>
        get() = _addBulkConsumerResponse

    fun uploadBulkConsumer(){
        viewModelScope.launch {
            _addBulkConsumerResponse.postValue(Resource.Loading)
            _addBulkConsumerResponse.postValue(userRepository.syncBulkData(true))
        }
    }
}
