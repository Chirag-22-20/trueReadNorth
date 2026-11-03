package com.sujanix.truereadlink.ui.capture

import android.net.Uri
import com.sujanix.truereadlink.utils.AppLog as Log
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.asFlow
import androidx.lifecycle.viewModelScope
import com.sujanix.truereadlink.data.local.entity.Meter
import com.sujanix.truereadlink.data.repository.MeterRepository
import com.sujanix.truereadlink.di.AppModule.ApplicationScope
import com.sujanix.truereadlink.session.ConsumerSession
import com.sujanix.truereadlink.service.EngineReadingResponse
import com.sujanix.truereadlink.service.EngineReply
import com.sujanix.truereadlink.service.MeterDirtyRule
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

/** Everything the reading screen shows. One immutable object, updated in one place. */
data class ReadingCaptureState(
    val imageUri: Uri? = null,
    val imageFilePath: String = "",
    val reading: String = "",
    val manualReading: String = "",
    val isLoading: Boolean = false,
    val isCameraOpen: Boolean = false,
    val isNextEnabled: Boolean = false,
    val attempts: Int = 0,
    val meterStatus: String = "",
    val meterType: String = "",
    val paramValue: String = "",
    val exception: String = "",
    val spoofDetected: Boolean = false,
    val ocrConfidence: Float? = null,
    val isEngineReading: Boolean = false,
    val isApiReading: Boolean = false,
    val isOcrAccepted: Boolean = true,
    val isOfflineMode: Boolean = false,
    val previousStatus: String = "",
    val showAvailabilityPrompt: Boolean = false,
    val availabilityChoice: Int = -1,
    /** kWh confirmed offline, screen opened online: read the saved photo again (see [ReadingCaptureViewModel.beginReread]). */
    val needsReread: Boolean = false,
) {
    val isNotFound: Boolean get() = reading.equals(NOT_FOUND, ignoreCase = true)

    companion object {
        const val NOT_FOUND = "Not Found"
    }
}

/** One-off things the screen must do (show a message, close itself). */
sealed interface ReadingCaptureEvent {
    data class Message(val text: String) : ReadingCaptureEvent
    object MessageImageRequired : ReadingCaptureEvent
    object Close : ReadingCaptureEvent
}

/**
 * Shared logic of the kWh / kVAh / MD / PF reading screens (it replaces four copies that had
 * drifted apart). Behaviour per parameter comes from [ReadingParameter].
 */
@HiltViewModel
class ReadingCaptureViewModel @Inject constructor(
    private val meterRepository: MeterRepository,
    private val session: ConsumerSession,
    @ApplicationScope private val applicationScope: CoroutineScope,
) : ViewModel() {

    private val _state = MutableStateFlow(ReadingCaptureState())
    val state: StateFlow<ReadingCaptureState> = _state.asStateFlow()

    private val _events = MutableStateFlow<ReadingCaptureEvent?>(null)
    val events: StateFlow<ReadingCaptureEvent?> = _events.asStateFlow()

    private lateinit var parameter: ReadingParameter
    private lateinit var args: ReadingArgs
    private var started = false

    /** Id of the latest capture; engine replies for older captures are ignored. */
    private var captureId = 0L


    /**
     * Called once when the screen opens. Restores a reading saved earlier for this consumer,
     * otherwise opens the camera (and asks the availability question when it applies).
     * Survives rotation: a second call does nothing, so the camera never re-opens by itself.
     */
    fun start(parameter: ReadingParameter, args: ReadingArgs, isOfflineNow: Boolean = false) {
        if (started) return
        started = true
        this.parameter = parameter
        this.args = args
        val knownStatus = args.previousStatus.ifBlank { session.previousStatus(args.consumerNo) }
        _state.update { it.copy(previousStatus = knownStatus) }
        // The status check may still be running when this screen opens: take it when it arrives.
        viewModelScope.launch {
            session.observePreviousStatus(args.consumerNo).collect { status ->
                if (status != _state.value.previousStatus) {
                    Log.i(TAG, "${parameter.key}: previous status arrived: $status")
                    _state.update { it.copy(previousStatus = status) }
                }
            }
        }

        viewModelScope.launch {
            val saved = meterRepository.tempGetMeter.asFlow().first()
                .lastOrNull { it.consumerNo == args.consumerNo && it.isKwhOrMD == parameter.key }
            if (saved != null) {
                Log.d(TAG, "${parameter.key}: restoring saved reading")
                restore(saved)
                // Decided 27 Oct 2026: a kWh confirmed offline is verified again once online, by
                // reading its saved photo with the Engine again before Confirm.
                if (needsReread(parameter.key, saved.isOflineMode, isOfflineNow)) {
                    Log.i(TAG, "KWH_REVERIFY: confirmed offline, reading the saved photo again with the Engine")
                    _state.update { it.copy(needsReread = true) }
                }
            } else {
                val ask = parameter.availability?.shouldAsk?.invoke(args) == true
                _state.update { it.copy(isCameraOpen = true, showAvailabilityPrompt = ask, availabilityChoice = -1) }
            }
        }
    }

    private fun restore(meter: Meter) {
        val path = meter.imageKwhOrMd
        _state.update {
            it.copy(
                // The original screens restored only the preview URI, not the file path, so
                // confirming a restored reading saved it with an empty image path.
                imageUri = path.takeIf { p -> p.isNotBlank() }?.let(::toImageUri),
                imageFilePath = path,
                reading = meter.readingKwh,
                manualReading = meter.manual,
                exception = MeterDirtyRule.screenException(meter.exceptions),
                isOcrAccepted = meter.kwhStatus == "Passed",
                meterStatus = meter.meterStatus,
                isLoading = false,
                isCameraOpen = false,
                isNextEnabled = path.isNotBlank() && meter.readingKwh.isNotBlank() &&
                    meter.readingKwh != ReadingCaptureState.NOT_FOUND
            )
        }
    }

    private fun toImageUri(path: String): Uri =
        if (path.startsWith("/")) Uri.fromFile(File(path)) else path.toUri()

    fun openCamera() = _state.update { it.copy(isCameraOpen = true) }

    fun closeCamera() = _state.update { it.copy(isCameraOpen = false) }

    /** Photo taken: close the camera and show "Reading meter…" while it is prepared. */
    fun onPhotoTaken() = _state.update { it.copy(isCameraOpen = false, isLoading = true, isNextEnabled = false) }

    fun onPhotoFailed() {
        _state.update { it.copy(isLoading = false, isCameraOpen = true) }
        _events.value = ReadingCaptureEvent.Message("Could not process the photo. Please take it again.")
    }

    /** Prepared photo ready for the Engine. Returns the capture id to pass to [onEngineResult]. */
    fun onImageReady(uri: Uri, jpegFile: File): Long {
        val id = ++captureId
        _state.update {
            it.copy(
                attempts = it.attempts + 1,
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
                isApiReading = false,
                isEngineReading = false,
                isCameraOpen = false,
                isLoading = true,
                isNextEnabled = false
            )
        }
        return id
    }

    /**
     * Re-verify of a kWh confirmed offline: the saved photo goes to the Engine again, exactly like
     * a new capture, but it is not counted as another capture (the Edit rule counts captures).
     * Returns the id to pass to [onEngineResult], or null when the saved photo is missing, in
     * which case the camera opens for a new photo.
     */
    fun beginReread(): Long? {
        val s = _state.value
        if (!s.needsReread) return null
        val path = s.imageFilePath
        val fileExists = path.isNotBlank() && runCatching {
            val uri = toImageUri(path)
            File(if (uri.scheme == "file") uri.path.orEmpty() else path).isFile
        }.getOrDefault(false)
        if (s.imageUri == null || !fileExists) {
            Log.w(TAG, "KWH_REVERIFY: saved photo missing, asking for a new one")
            _state.update { it.copy(needsReread = false, isNextEnabled = false, isCameraOpen = true) }
            return null
        }
        val id = ++captureId
        _state.update {
            it.copy(
                needsReread = false,
                reading = "",
                manualReading = "",
                meterType = "",
                meterStatus = "",
                paramValue = "",
                ocrConfidence = null,
                spoofDetected = false,
                exception = "",
                isApiReading = false,
                isEngineReading = false,
                isLoading = true,
                isNextEnabled = false
            )
        }
        return id
    }

    fun onEngineResult(id: Long, result: String) {
        if (id != captureId) {
            Log.d(TAG, "Ignoring stale Engine response for capture $id")
            return
        }
        // Engine 5+ adds the meter dirty model's verdict; the reading result itself is unchanged.
        val reply = EngineReply.from(result)
        val response = EngineReadingResponse.parse(reply.result)
        val found = response != null && response.isUsable()
        logDirtyCheck(reply, found, response)
        if (response == null || !response.isUsable()) {
            Log.w("LOCAL_INFERENCE_INVALID_RESULT", "parameter=${parameter.key} result=${reply.result}")
            _state.update {
                it.copy(
                    reading = ReadingCaptureState.NOT_FOUND,
                    manualReading = "",
                    meterStatus = "NO",
                    // Old rule: no reading found and the dirty model says dirty -> "Meter Dirty".
                    exception = MeterDirtyRule.exceptionWhenNotFound(reply),
                    isLoading = false,
                    isNextEnabled = false,
                    isEngineReading = false,
                    isApiReading = false
                )
            }
            return
        }
        _state.update {
            it.copy(
                reading = response.reading,
                manualReading = response.reading,
                meterType = response.meterType,
                paramValue = response.parameter,
                ocrConfidence = response.ocrConfidence,
                spoofDetected = response.spoof,
                meterStatus = "YES",
                exception = if (response.spoof) "Image Spoofed" else "",
                isLoading = false,
                isNextEnabled = true,
                // Engine 4+ says which path read it; an older Engine is treated as before (local).
                isEngineReading = !response.isApiReading,
                isApiReading = response.isApiReading
            )
        }
        if (response.meterType.isNotBlank()) {
            session.saveMeterType(response.meterType)
        }
        Log.i("BILLING_RESULT_SOURCE", "parameter=${parameter.key} source=${response.source.ifBlank { "local (Engine < 4)" }}")
    }

    /** One line per photo: what the meter dirty model said, and whether it set an exception. */
    private fun logDirtyCheck(reply: EngineReply, found: Boolean, response: EngineReadingResponse?) {
        val exception = if (found) "" else MeterDirtyRule.exceptionWhenNotFound(reply)
        Log.i(
            DIRTY_TAG,
            "consumer=${args.consumerNo} parameter=${parameter.key} " +
                "reading=${if (found) "found" else "not_found"} path=${response?.source?.ifBlank { "?" } ?: "-"} " +
                "meter_dirty=${reply.meterDirty ?: "none (Engine older than 5)"} exception='$exception'"
        )
    }

    fun canEdit(state: ReadingCaptureState = _state.value): Boolean {
        if (!this::parameter.isInitialized) return false
        val history = when (parameter.editRule) {
            EditRule.AFTER_THREE_CAPTURES_IF_PREVIOUSLY_FAILED ->
                state.attempts >= 3 && state.previousStatus == "Failed"
            EditRule.AFTER_ONE_CAPTURE_WITH_HISTORY ->
                state.attempts >= 1 && state.previousStatus in setOf("Passed", "Failed")
        }
        val allowed = history && !state.isOfflineMode && !args.isEditRestricted
        val trace = "${parameter.key} editAllowed=$allowed attempts=${state.attempts} " +
            "previousStatus='${state.previousStatus}' offline=${state.isOfflineMode} " +
            "restricted=${args.isEditRestricted} category='${args.category}' load='${args.contractedLoad}'"
        if (trace != lastEditTrace) {
            lastEditTrace = trace
            Log.i(TAG, "EDIT_CHECK $trace")
        }
        return allowed
    }

    private var lastEditTrace: String? = null

    /** Edit pressed: start from the OCR value. */
    fun startEdit() {
        val reading = _state.value.reading
        setManualReading(
            if (parameter.input == ReadingInput.DIGIT_BOXES) reading.filter { it.isDigit() } else reading
        )
    }

    fun setManualReading(value: String) = _state.update { state ->
        val trimmed = value.trim()
        state.copy(
            manualReading = value,
            exception = when {
                // "Meter Dirty" is never replaced by "Incorrect Reading" (asked 3 Nov 2026).
                state.exception == MeterDirtyRule.EXCEPTION -> MeterDirtyRule.EXCEPTION
                !state.isNotFound && trimmed != state.reading.trim() -> MeterDirtyRule.exceptionWhenEdited(state.exception)
                else -> ""
            },
            isNextEnabled = state.imageUri != null && state.reading.isNotBlank() && !state.isNotFound && trimmed.isNotEmpty()
        )
    }

    /** Builds and stores the temporary row. Returns false (and emits a message) if not ready. */
    fun confirm(isEditMode: Boolean, isOffline: Boolean): Boolean {
        if (parameter.tracksOfflineOnSave) _state.update { it.copy(isOfflineMode = isOffline) }
        val s = _state.value

        if (s.reading.isBlank() || s.isNotFound) {
            _events.value = ReadingCaptureEvent.Message("Meter Not Found")
            return false
        }
        if (s.imageUri == null || s.imageFilePath.isBlank()) {
            _events.value = ReadingCaptureEvent.MessageImageRequired
            return false
        }

        val (finalReading, edited) = when (parameter.input) {
            ReadingInput.DIGIT_BOXES -> {
                val digits = s.manualReading.filter { it.isDigit() }
                digits.ifEmpty { s.reading } to
                    (isEditMode && digits.isNotEmpty() && digits != s.reading.filter { it.isDigit() })
            }
            ReadingInput.DECIMAL -> {
                val value = s.manualReading.trim()
                value.ifEmpty { s.reading } to (isEditMode && value.isNotEmpty() && value != s.reading.trim())
            }
        }

        val meter = Meter(
            meterStatus = s.meterStatus,
            imageKwhOrMd = s.imageFilePath,
            evOk = parameter.evOk,
            // Parameter the Engine (local model or API) returned for this photo: kwh / kvah / md / pf.
            readingType = s.paramValue,
            readingKwh = s.reading,
            kwhStatus = if (edited) "Failed" else "Passed",
            // Not edited and no other exception: "No Exception Found" (abnormalities stays as before).
            exceptions = MeterDirtyRule.savedException(s.exception),
            manual = finalReading,
            isKwhOrMD = parameter.key,
            remark = when {
                s.isApiReading -> "API Reading"
                s.isEngineReading -> "Local Reading"
                else -> ""
            },
            abnormalities = s.exception,
            isSpoof = s.spoofDetected,
            isOflineMode = s.isOfflineMode,
            consumerNo = args.consumerNo
        )
        val analogDefaults = if (parameter.writesAnalogDefaults) analogDefaults(s, finalReading) else emptyList()

        applicationScope.launch {
            runCatching {
                meterRepository.insertTempData(meter)
                analogDefaults.forEach { meterRepository.insertTempData(it) }
            }.onFailure { Log.e(TAG, "Failed to save ${parameter.key} reading for ${args.consumerNo}", it) }
        }
        Log.d(TAG, "${parameter.key} saved: status=${meter.kwhStatus} remark=${meter.remark}")
        return true
    }

    /**
     * kWh only (unchanged rules): remember the kWh reading, and on analog meters fill the other
     * required parameters with their defaults so they are not captured separately.
     */
    private fun analogDefaults(s: ReadingCaptureState, kwhReading: String): List<Meter> {
        session.saveKwhReading(kwhReading) // read synchronously by kVAh
        if (!s.meterType.equals("analog", ignoreCase = true)) return emptyList()

        val rows = mutableListOf<Meter>()
        fun row(key: String, value: String) = Meter(
            readingKwh = value, manual = value, isKwhOrMD = key,
            isSpoof = s.spoofDetected, isOflineMode = false, consumerNo = args.consumerNo
        )
        val readings = args.requiredReadings
        if ("KVAH" in readings) {
            session.markKvahNotAvailable()
            rows += row("KVAH", kwhReading)
        }
        if ("KVA" in readings || "KW" in readings) {
            session.markKvaNotAvailable()
            rows += row("MD", args.contractedLoad)
        }
        if ("PF" in readings) {
            session.markPfNotAvailable()
            rows += row("PF", "0.9")
        }
        return rows
    }

    fun chooseAvailability(index: Int) = _state.update { it.copy(availabilityChoice = index) }

    /** OK on the availability question. Index 0 = available, 1 = not available. */
    fun confirmAvailability() {
        val prompt = parameter.availability ?: return
        when (_state.value.availabilityChoice) {
            0 -> {
                session.saveChoice(prompt.prefKey, prompt.availableValue)
                _state.update { it.copy(showAvailabilityPrompt = false) }
            }
            1 -> {
                session.saveChoice(prompt.prefKey, prompt.notAvailableValue)
                _state.update { it.copy(showAvailabilityPrompt = false) }
                val value = prompt.notAvailableReading?.invoke(session) ?: return
                val meter = Meter(
                    readingKwh = value, manual = value, kwhStatus = "Passed",
                    isKwhOrMD = parameter.key, consumerNo = args.consumerNo
                )
                applicationScope.launch {
                    runCatching { meterRepository.insertTempData(meter) }
                        .onFailure { Log.e(TAG, "Failed to save ${parameter.key} not-available row", it) }
                }
                _events.value = ReadingCaptureEvent.Close
            }
            else -> Unit // nothing selected yet
        }
    }

    fun eventHandled() {
        _events.value = null
    }

    companion object {
        private const val TAG = "ReadingCapture"
        private const val DIRTY_TAG = "METER_DIRTY"

        /** Re-verify only kWh, only a reading confirmed offline, only when the screen opens online. */
        internal fun needsReread(key: String, savedOffline: Boolean, isOfflineNow: Boolean): Boolean =
            key == "KWH" && savedOffline && !isOfflineNow
    }
}
