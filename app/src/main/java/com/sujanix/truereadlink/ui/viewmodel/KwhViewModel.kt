package com.sujanix.truereadlink.ui.viewmodel

import android.net.Uri
import android.util.Log
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sujanix.truereadlink.data.local.entity.Meter
import com.sujanix.truereadlink.data.model.kwhUiState
import com.sujanix.truereadlink.data.remote.Resource
import com.sujanix.truereadlink.data.remote.request.PastStatusRequest
import com.sujanix.truereadlink.data.repository.KwhOcrRepository
import com.sujanix.truereadlink.service.EngineReadingResponse
import com.sujanix.truereadlink.utils.UserPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import okhttp3.Call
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
import okhttp3.Callback

@HiltViewModel
class KwhViewModel @Inject constructor(
    private val userPreferences: UserPreferences,
    private val kwhOcrRepository: KwhOcrRepository
) : ViewModel() {


    private var apiJob: Job? = null
    private var readingRequestId = 0L
    private var engineReading: String? = null
    private var apiResponseReceived = false
    private var isTimeOut = false

    private var timeoutJob: Job? = null
    private val _uiState = MutableStateFlow(kwhUiState())
    val uiState: StateFlow<kwhUiState> = _uiState.asStateFlow()

    fun setImage(uri: Uri?) {
        _uiState.update {
            it.copy(
                imageUri = uri,
                isCameraOpen = false,
                isLoading = true,
                isNextEnabled = false
            )
        }
    }

    fun setLoading(value: Boolean) {
        _uiState.update {
            it.copy(isLoading = value)
        }
    }

    fun setReading(
        reading: String,
        fromApi: Boolean = false,
        fromEngine: Boolean = false
    ) {
        _uiState.update {
            it.copy(
                reading = reading,
                manualReading = reading,
                isLoading = false,
                isNextEnabled = reading.isNotBlank() && reading != "Not Found",
                isApiReading = fromApi,
                isEngineReading = fromEngine
            )
        }
    }

    fun restoreTempKwh(meter: Meter) {
        _uiState.update {
            it.copy(
                imageUri = meter.imageKwhOrMd?.toUri(),
                reading = meter.readingKwh.orEmpty(),
                manualReading = meter.manual.orEmpty(),
                exception = meter.exceptions.orEmpty(),
                isOcrAccepted = meter.kwhStatus == "Passed",
                meterStatus = meter.meterStatus.orEmpty(),
                isLoading = false,
                isNextEnabled =
                    !meter.imageKwhOrMd.isNullOrBlank() &&
                            meter.readingKwh.orEmpty().isNotBlank() &&
                            meter.readingKwh != "Not Found"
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

    fun setMeterStatus(
        found: Boolean,
        status: String
    ) {
        _uiState.update {
            it.copy(
                isMeterFound = found,
                meterStatus = status
            )
        }
    }

    fun setExceptionTemp(value: String) {
        _uiState.update {
            it.copy(exceptionTemp = value)
        }
    }

    fun setReadingTypeException(value: String) {
        _uiState.update {
            it.copy(readingTypeException = value)
        }
    }

    fun setMrRemark(value: String) {
        _uiState.update {
            it.copy(mrRemark = value)
        }
    }

    fun setOfflineMode(value: Boolean) {
        _uiState.update {
            it.copy(isOfflineMode = value)
        }
    }

    fun setUpdatedBy(value: String) {
        _uiState.update {
            it.copy(updatedBy = value)
        }
    }

    fun incrementAttempt() {
        _uiState.update {
            it.copy(
                attempts = it.attempts + 1
            )
        }
    }

    fun setException(exception: String) {
        _uiState.update {
            it.copy(exception = exception)
        }
    }

    fun setContractedLoad(load: String) {
        _uiState.update {
            it.copy(contractedLoad = load)
        }
    }

    fun setPastReadingStatus(status: Boolean?) {
        _uiState.update {
            it.copy(pastReadingStatus = status)
        }
    }

    fun setSpoofDetected(value: Boolean) {
        _uiState.update {
            it.copy(spoofDetected = value)
        }
    }

    fun incrementAttempts() {
        _uiState.update {
            it.copy(attempts = it.attempts + 1)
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

    fun resetForRetake() {
        _uiState.value = _uiState.value.copy(
            imageUri = null,
            reading = "",
            manualReading = "",
            isLoading = false,
            isMeterFound = null,
            meterStatus = "",
            exception = "",
            isNextEnabled = false,
            isCameraOpen = false,
            isApiReading = false,
            isEngineReading = false,
            spoofDetected = false
        )
    }

    fun onImageCaptured(uri: Uri, jpegFile: File) {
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
                ocrConfidence = null,
                spoofDetected = false,
                exception = "",
                isMeterFound = null,
                isApiReading = false,
                isEngineReading = false,
                isCameraOpen = false,
                isLoading = true,
                isNextEnabled = false
            )
        }
    }

    fun handleEngineResult(result: String, expectedParameter: String = "kwh"): Boolean {
        Log.d("ENGINE_RESULT", "ENGINE RETURNED: $result")
        val response = EngineReadingResponse.parse(result)
        if (response == null || !response.isUsable()) {
            Log.w("LOCAL_INFERENCE_INVALID_RESULT", "parameter=$expectedParameter result=$result")
            _uiState.update {
                it.copy(
                    reading = "Not Found",
                    manualReading = "",
                    meterStatus = "NO",
                    isMeterFound = false,
                    isLoading = false,
                    isNextEnabled = false,
                    isEngineReading = false,
                    isApiReading = false
                )
            }
            return false
        }

        timeoutJob?.cancel()
        apiJob?.cancel()
        apiResponseReceived = true
        isTimeOut = false
        val reading = if (response.hasReading) response.reading else "Not Found"
        engineReading = reading
        _uiState.update { state ->
            state.copy(
                reading = reading,
                manualReading = reading,
                meterType = response.meterType,
                paramValue = response.parameter,
                ocrConfidence = response.ocrConfidence,
                spoofDetected = response.spoof,
                isMeterFound = response.hasReading,
                meterStatus = if (response.hasReading) "YES" else "NO",
                exception = if (response.spoof) "Image Spoofed" else "",
                isLoading = false,
                isNextEnabled = response.hasReading,
                isEngineReading = response.hasReading,
                isApiReading = false
            )
        }
        Log.i("BILLING_RESULT_SOURCE", "parameter=$expectedParameter source=local")
        return true
    }

    fun removeDecimalFromReading(readng: String): String {
        return if (readng.contains('.', true)) {
            readng.split(".").toTypedArray()[0]
        } else readng
    }

    fun processApiReading(
        imageFile: File,
    ) {
        val requestId = readingRequestId
        Log.i("API_FALLBACK_STARTED", "parameter=kWh capture=${imageFile.name}")
        apiJob?.cancel()
        timeoutJob?.cancel()
        engineReading = null

        apiResponseReceived = false
        isTimeOut = false

        _uiState.update {
            it.copy(
                isLoading = true,
                isNextEnabled = false
            )
        }

        apiJob = viewModelScope.launch {

            // API call
            val apiResult = kwhOcrRepository.uploadImage(imageFile)
            if (requestId != readingRequestId) {
                Log.d("KWH_API", "Ignoring stale API response capture=${imageFile.name}")
                return@launch
            }

            if (apiResult.isSuccess) {
                apiResponseReceived = true
                timeoutJob?.cancel()
                val ocrResult = apiResult.getOrNull()

                if (ocrResult != null) {
                    val reading = ocrResult.reading
                    val meterType = ocrResult.meterType
                    val parameter = ocrResult.parameter
                    val hasReading = reading.isNotBlank() &&
                            !reading.equals("No dials found", ignoreCase = true) &&
                            !reading.equals("Not Found", ignoreCase = true)
                    val displayedReading = if (hasReading) removeDecimalFromReading(reading) else "Not Found"

                    _uiState.update {
                        it.copy(
                            reading = displayedReading,
                            manualReading = if (hasReading) displayedReading else "",
                            meterType = meterType,
                            paramValue = parameter,
                            spoofDetected = ocrResult.spoof,
                            exception = if (ocrResult.spoof) "Image Spoofed" else "",
                            isMeterFound = hasReading,
                            meterStatus = if (hasReading) "YES" else "NO",
                            isLoading = false,
                            isNextEnabled = hasReading,
                            isApiReading = true,
                            isEngineReading = false
                        )
                    }
                    if (hasReading) {
                        Log.i("API_FALLBACK_SUCCESS", "parameter=kWh capture=${imageFile.name}")
                        Log.i("BILLING_RESULT_SOURCE", "parameter=kWh source=api")
                    } else {
                        Log.e("API_FALLBACK_FAILED", "parameter=kWh capture=${imageFile.name} reason=no_reading")
                    }
                } else {
                    _uiState.update { it.copy(reading = "Not Found", isLoading = false, isNextEnabled = false) }
                    Log.e("API_FALLBACK_FAILED", "parameter=kWh capture=${imageFile.name} reason=empty_response")
                }

            } else {
                apiResponseReceived = true
                timeoutJob?.cancel()

                Log.e(
                    "KWH_API",
                    "API failed",
                    apiResult.exceptionOrNull()
                )
                Log.e("API_FALLBACK_FAILED", "parameter=kWh capture=${imageFile.name}", apiResult.exceptionOrNull())
                _uiState.update { it.copy(reading = "Not Found", isLoading = false, isNextEnabled = false) }
            }
        }

        // Existing 8-second timeout behavior
        viewModelScope.launch {

            delay(8_000)

            if (!apiResponseReceived) {

                isTimeOut = true
                apiResponseReceived = true
                apiJob?.cancel()
                _uiState.update {
                    it.copy(reading = "Not Found", isLoading = false, isNextEnabled = false)
                }

                Log.e("API_FALLBACK_FAILED", "parameter=kWh capture=${imageFile.name} reason=timeout")

                val engineResult = engineReading
                if (!engineResult.isNullOrBlank()) useEngineReading(engineResult)
            }
        }
    }

    private fun useEngineReading(
        reading: String
    ) {
        _uiState.update {
            it.copy(
                reading = reading,
                isLoading = false,
                isNextEnabled = true,
                isEngineReading = true,
                isApiReading = false
            )
        }
    }

    fun setOcrAccepted(value: Boolean) {
        _uiState.update { state ->
            state.copy(
                isOcrAccepted = value,
                isNextEnabled = if (value) {
                    state.imageUri != null &&
                            state.reading.isNotBlank() &&
                            state.reading != "Not Found"
                } else {
                    state.manualReading.isNotBlank() &&
                            state.imageUri != null &&
                            state.reading.isNotBlank() &&
                            state.reading != "Not Found"
                }
            )
        }
    }

    fun setPreviousStatus(status: String) {
        _uiState.update {
            it.copy(previousStatus = status)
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




}
