package com.sujanix.truereadlink.ui.viewmodel

import android.net.Uri
import android.util.Log
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sujanix.truereadlink.data.local.entity.Meter
import com.sujanix.truereadlink.data.model.MdUiState
import com.sujanix.truereadlink.data.model.PfUiState
import com.sujanix.truereadlink.data.repository.KwhOcrRepository
import com.sujanix.truereadlink.service.EngineReadingResponse
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.Response
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject

@HiltViewModel
class PfViewModel @Inject constructor(
    private val kwhOcrRepository: KwhOcrRepository
) : ViewModel() {

    private var readingRequestId = 0L

    private val _uiState = MutableStateFlow(PfUiState())

    val uiState: StateFlow<PfUiState> = _uiState.asStateFlow()

    fun initialize(
        consumerNo: String,
        category: String,
        contractedLoad: String,
        reqReadingValues: List<String>
    ) {
        val kwValue =
            category == "DS-I (D)" ||
                    category == "DS-II (D)" ||
                    category == "DS-III (D)"

        val kvaValue =
            category == "LTIS-I (D)" ||
                    category == "NDS-I (D)" ||
                    category == "IAS-II (D)" ||
                    category == "NDS-II (D) (Upto 70 KW)" ||
                    category == "LTIS-II (D)" ||
                    category == "PWW (D)"

        val title = when {
            kwValue -> "Maximum Demand (KW)"
            kvaValue -> "Maximum Demand (KVA)"
            reqReadingValues.contains("KVA") -> "Maximum Demand (KVA)"
            reqReadingValues.contains("KW") -> "Maximum Demand (KW)"
            else -> "Maximum Demand"
        }

        _uiState.update {
            it.copy(
                consumerNo = consumerNo,
                category = category,
                contractedLoad = contractedLoad,
                kwValue = kwValue,
                kvaValue = kvaValue,
                title = title
            )
        }
    }

    fun restoreTempKwh(meter: Meter?) {
        _uiState.update {
            it.copy(
                imageUri = meter?.imageKwhOrMd?.toUri(),
                reading = meter?.readingKwh.orEmpty(),
                manualReading = meter?.manual.orEmpty(),
                exception = meter?.exceptions.orEmpty(),
                isOcrAccepted = meter?.kwhStatus == "Passed",
                meterStatus = meter?.meterStatus.orEmpty(),
                isLoading = false,
                isNextEnabled =
                    !meter?.imageKwhOrMd.isNullOrBlank() &&
                            meter?.readingKwh.orEmpty().isNotBlank() &&
                            meter?.readingKwh != "Not Found"
            )


        }
    }

    fun openCamera() {
        _uiState.update {
            it.copy(isCameraOpen = true)
        }
    }

    fun closeCamera() {
        _uiState.update {
            it.copy(isCameraOpen = false)
        }
    }

    fun setImage(
        uri: Uri,
        jpegFile: File
    ) {
        readingRequestId++
        _uiState.update {
            it.copy(
                imageUri = uri,
                imageFilePath = jpegFile.absolutePath,
                reading = "",
                manualReading = "",
                meterType = "",
                meterStatus = "",
                paramValue = "",
                parameter = "",
                ocrConfidence = null,
                spoofDetected = null,
                engineReading = null,
                engineResult = "",
                isApiReading = false,
                isEngineReading = false,
                exception = "",
                isCameraOpen = false,
                isLoading = true,
                isNextEnabled = false
            )
        }
    }

    fun incrementAttempt() {
        _uiState.update {
            it.copy(
                attempts = it.attempts + 1
            )
        }
    }

    fun processParam(imageFile: File) {

        viewModelScope.launch(Dispatchers.IO) {

            try {
                val paramClient = OkHttpClient.Builder()
                    .connectTimeout(60, TimeUnit.SECONDS)
                    .readTimeout(60, TimeUnit.SECONDS)
                    .writeTimeout(60, TimeUnit.SECONDS)
                    .build()

                val imageRequestBody =
                    imageFile.asRequestBody("image/png".toMediaTypeOrNull())

                val requestBody = MultipartBody.Builder()
                    .setType(MultipartBody.FORM)
                    .addFormDataPart(
                        "image",
                        imageFile.name,
                        imageRequestBody
                    )
                    .build()

                val request = Request.Builder()
                    .url("https://fw4iodaetdhrqin23avmy2tehe0bywip.lambda-url.us-east-1.on.aws/")
                    .post(requestBody)
                    .build()

                paramClient.newCall(request).enqueue(
                    object : Callback {

                        override fun onFailure(
                            call: Call,
                            e: IOException
                        ) {
                            _uiState.update {
                                it.copy(paramValue = "NF")
                            }
                        }

                        override fun onResponse(
                            call: Call,
                            response: Response
                        ) {
                            response.use {

                                val responseBody =
                                    it.body?.string()

                                if (it.isSuccessful && responseBody != null) {

                                    try {
                                        val jsonObject =
                                            JSONObject(responseBody)

                                        var value =
                                            jsonObject.getString("predicted_class")

                                        if (value == "md") {
                                            value = "kw"
                                        }

                                        _uiState.update {
                                            it.copy(
                                                paramValue = value
                                            )
                                        }

                                    } catch (e: Exception) {
                                        Log.e(
                                            "PARAM_API",
                                            "JSON parsing failed",
                                            e
                                        )

                                        _uiState.update {
                                            it.copy(paramValue = "NF")
                                        }
                                    }

                                } else {
                                    _uiState.update {
                                        it.copy(paramValue = "NF")
                                    }
                                }
                            }
                        }
                    }
                )

            } catch (e: Exception) {
                Log.e("PARAM_API", "Parameter API failed", e)

                _uiState.update {
                    it.copy(paramValue = "NF")
                }
            }
        }
    }

    fun setReading(
        reading: String,
        fromEngine: Boolean = false,
        fromApi: Boolean = false
    ) {
        val normalizedReading = reading.trim()
        if (
            normalizedReading.equals("Not Found", ignoreCase = true) ||
            normalizedReading.equals("no dial found", ignoreCase = true)
        ) {
            _uiState.update {
                it.copy(
                    reading = "Not Found",
                    isLoading = false,
                    isNextEnabled = false,
                    isEngineReading = fromEngine,
                    isApiReading = fromApi
                )
            }
            return
        }
        _uiState.update {
            it.copy(
                reading = reading,
                isLoading = false,
                isNextEnabled =
                    reading.isNotBlank() &&
                            !reading.equals("Not Found", ignoreCase = true),
                isEngineReading = fromEngine,
                isApiReading = fromApi
            )
        }
    }

    fun setManualReading(value: String) {
        _uiState.update { state ->
            val trimmedManual = value.trim()
            val exception =
                if (
                    state.reading.trim() != "Not Found" &&
                    value.trim() != state.reading.trim() &&
                    trimmedManual != state.reading.trim()

                ) {
                    "Incorrect Reading"
                } else {
                    ""
                }

            state.copy(
                manualReading = value,
                exception = exception,
                isNextEnabled =
                    state.imageUri != null &&
                            state.reading.isNotBlank() &&
                            state.reading != "Not Found" &&
                            trimmedManual.isNotEmpty()
            )
        }
    }

    fun showKVADialog() {
        _uiState.update {
            it.copy(
                showKVADialog = true,
                selectedKvaIndex = -1
            )
        }
    }

    fun closeKVADialog() {
        _uiState.update {
            it.copy(
                showKVADialog = false
            )
        }
    }
    fun setMeterKva(value: String) {
        _uiState.update {
            it.copy(
                meterKva = value
            )
        }
    }

    fun setSelectedKvaIndex(index: Int) {
        _uiState.update {
            it.copy(
                selectedKvaIndex = index
            )
        }
    }

    fun setPreviousStatus(status: String) {
        _uiState.update {
            it.copy(previousStatus = status)
        }
    }

    fun setException(value: String) {
        _uiState.update {
            it.copy(
                exception = value
            )
        }
    }

    fun setOcrAccepted(value: Boolean) {
        _uiState.update { state ->

            val enabled = if (value) {
                state.imageUri != null &&
                        state.reading.isNotBlank() &&
                        state.reading != "Not Found"
            } else {
                state.imageUri != null &&
                        state.manualReading.isNotBlank() &&
                        state.reading.isNotBlank() &&
                        state.reading != "Not Found"
            }

            state.copy(
                isOcrAccepted = value,
                isNextEnabled = enabled
            )
        }
    }

    fun setOfflineMode(value: Boolean) {
        _uiState.update {
            it.copy(
                isOfflineMode = value
            )
        }
    }

    fun setMeterStatus(value: String) {
        _uiState.update {
            it.copy(
                meterStatus = value
            )
        }
    }

    fun setParameter(value: String) {
        _uiState.update {
            it.copy(
                parameter = value,
                parameterLoading = false
            )
        }
    }

    fun setParameterLoading(value: Boolean) {
        _uiState.update {
            it.copy(
                parameterLoading = value
            )
        }
    }

    fun handleEngineResult(result: String): Boolean {
        val response = EngineReadingResponse.parse(result)
        if (response == null || !response.isUsable()) {
            Log.w("LOCAL_INFERENCE_INVALID_RESULT", "parameter=PF result=$result")
            _uiState.update {
                it.copy(
                    reading = "Not Found",
                    manualReading = "",
                    meterStatus = "NO",
                    parameterLoading = false,
                    isEngineProcessing = false,
                    isLoading = false,
                    isNextEnabled = false
                )
            }
            return false
        }
        val reading = response.reading
        _uiState.update { state ->
            state.copy(
                engineResult = result,
                engineReading = reading,
                meterStatus = "YES",
                meterType = response.meterType,
                spoofDetected = response.spoof,
                ocrConfidence = response.ocrConfidence,
                parameter = response.parameter,
                paramValue = response.parameter,
                parameterLoading = false,
                exception = if (response.spoof) "Image Spoofed" else state.exception,
                isEngineProcessing = false,
                isLoading = false
            )
        }
        setReading(reading, fromEngine = true)
        Log.i("BILLING_RESULT_SOURCE", "parameter=PF source=local")
        return true
    }

    fun processApiReading(imageFile: File) {
        val requestId = readingRequestId
        Log.i("API_FALLBACK_STARTED", "parameter=PF capture=${imageFile.name}")
        _uiState.update { it.copy(isLoading = true, isNextEnabled = false) }
        viewModelScope.launch {
            val result = kwhOcrRepository.uploadImage(imageFile)
            if (requestId != readingRequestId) {
                Log.d("PF_API", "Ignoring stale API response capture=${imageFile.name}")
                return@launch
            }
            val ocr = result.getOrNull()
            if (ocr == null || ocr.reading.isBlank() ||
                ocr.reading.equals("No dials found", true) || ocr.reading.equals("Not Found", true)
            ) {
                Log.e("API_FALLBACK_FAILED", "parameter=PF capture=${imageFile.name}", result.exceptionOrNull())
                _uiState.update { it.copy(isLoading = false, reading = "Not Found", isNextEnabled = false) }
                return@launch
            }
            _uiState.update {
                it.copy(
                    meterType = ocr.meterType,
                    meterStatus = "YES",
                    parameter = ocr.parameter,
                    paramValue = ocr.parameter,
                    spoofDetected = ocr.spoof,
                    exception = if (ocr.spoof) "Image Spoofed" else ""
                )
            }
            setReading(ocr.reading, fromApi = true)
            Log.i("API_FALLBACK_SUCCESS", "parameter=PF capture=${imageFile.name}")
            Log.i("BILLING_RESULT_SOURCE", "parameter=PF source=api")
        }
    }

    fun restoreTempMd(
        imagePath: String?,
        reading: String?,
        exception: String?,
        manual: String?,
        kwhStatus: String?,
        evOk: String?
    ) {
        val file = imagePath?.let { File(it) }

        _uiState.update {
            it.copy(
                imageUri = file?.takeIf { f -> f.exists() }?.let {
                    Uri.fromFile(it)
                },
                imageFilePath = file?.absolutePath ?: "",
                reading = reading.orEmpty(),
                manualReading = manual.orEmpty(),
                exception = exception.orEmpty(),
                isOcrAccepted = kwhStatus == "Passed",
                readingTypeException = evOk ?: "Parameters Unavailable",
                hasTempMd = true,
                isLoading = false,
                isNextEnabled =
                    file?.exists() == true &&
                            !reading.isNullOrBlank() &&
                            reading != "Not Found"
            )
        }
    }

    fun resetForRetake() {
        _uiState.update {
            it.copy(
                imageUri = null,
                imageFilePath = "",
                reading = "",
                manualReading = "",
                exception = "",
                meterStatus = "",
                isOcrAccepted = false,
                isApiReading = false,
                isEngineReading = false,
                engineReading = null,
                engineResult = "",
                isLoading = false,
                isNextEnabled = false
            )
        }
    }

}
