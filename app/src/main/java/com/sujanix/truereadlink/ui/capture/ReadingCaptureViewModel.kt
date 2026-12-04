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
import com.sujanix.truereadlink.session.PreviousStatusRules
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
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
    /** % per character of [reading] from the Engine (null = not known); see [DigitEditRule]. */
    val digitPercents: List<Int?> = emptyList(),
    /** An API reading that came without any %: every box counts as 0 % (editable). */
    val unknownDigitsEditable: Boolean = false,
    val isEngineReading: Boolean = false,
    val isApiReading: Boolean = false,
    val isOcrAccepted: Boolean = true,
    val isOfflineMode: Boolean = false,
    val previousStatus: String = "",
    val showAvailabilityPrompt: Boolean = false,
    val availabilityChoice: Int = -1,
    /** kWh confirmed offline, screen opened online: read the saved photo again (see [ReadingCaptureViewModel.beginReread]). */
    val needsReread: Boolean = false,
    /** "Not available" (PF, kVAh) or filled for an analog meter: shown read-only, no camera. */
    val lock: ReadingLock = ReadingLock.NONE,
    /** KVA not available: MD is captured as kW, and the reader may change the answer. */
    val kvaNotice: Boolean = false,
    val showChangePrompt: Boolean = false,
    /** Changed to available, new photo not confirmed yet: this reading is not captured. */
    val awaitingPhoto: Boolean = false,
) {
    val isLocked: Boolean get() = lock != ReadingLock.NONE

    val isNotFound: Boolean get() = reading.equals(NOT_FOUND, ignoreCase = true)

    /** One entry per character of [reading]; null where the % is not known. */
    val percents: List<Int?> get() = DigitEditRule.percentsFor(reading, digitPercents)

    /** Per character, for the log (all true since the 85 % lock was removed, see [DigitEditRule]). */
    val editableDigits: List<Boolean> get() = DigitEditRule.editable(percents, unknownDigitsEditable)

    companion object {
        const val NOT_FOUND = "Not Found"
    }
}

enum class ReadingLock {
    NONE,
    /** The reader's own "not available" answer; may be changed to available. */
    READER,
    /** Filled because the meter is analog; only a new kWh photo changes it. */
    ANALOG,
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

    /** "Available" was answered; saved only when the photo is confirmed. */
    private var pendingAvailable = false

    /** The last kWh confirm removed values filled for an analog meter: they must be captured now. */
    var removedAnalogReadings = false
        private set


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
        // Before anything is loaded: the camera must never open while locked.
        val lock = lockFor(row = null)
        _state.update { it.copy(lock = lock, kvaNotice = kvaNotice(lock)) }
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
            val rowLock = lockFor(saved)
            _state.update { it.copy(lock = rowLock, kvaNotice = kvaNotice(rowLock)) }
            if (rowLock != ReadingLock.NONE) {
                showLocked(saved)
            } else if (saved != null && (parameter.availability == null || saved.imageKwhOrMd.isNotBlank())) {
                Log.d(TAG, "${parameter.key}: restoring saved reading")
                restore(saved)
                // Decided 27 Oct 2026: a kWh confirmed offline is verified again once online, by
                // reading its saved photo with the Engine again before Confirm.
                if (needsReread(parameter.key, saved.isOflineMode, isOfflineNow)) {
                    Log.i(TAG, "KWH_REVERIFY: confirmed offline, reading the saved photo again with the Engine")
                    _state.update { it.copy(needsReread = true) }
                }
            } else {
                // No row, or a filled row (no photo) whose "not available" answer is gone: not captured.
                // "KVA not available" is already answered and can be changed on the screen.
                val ask = parameter.availability?.shouldAsk?.invoke(args) == true && !_state.value.kvaNotice
                _state.update { it.copy(isCameraOpen = true, showAvailabilityPrompt = ask, availabilityChoice = -1) }
            }
        }
    }

    private val isNotAvailable: Boolean
        get() = parameter.availability?.let { session.choice(it.prefKey) == it.notAvailableValue } == true

    private val isAnalogFilled: Boolean get() = parameter.key in session.analogFilled

    /** From the saved answer every time the screen opens, so it survives rotation and a restart. */
    private fun lockFor(row: Meter?): ReadingLock = when {
        !isNotAvailable -> ReadingLock.NONE
        // MD stays open for a photo, unless it was filled for an analog meter and has no photo.
        parameter.availability?.notAvailableReading == null ->
            if (isAnalogFilled && row?.imageKwhOrMd.isNullOrBlank()) ReadingLock.ANALOG else ReadingLock.NONE
        isAnalogFilled -> ReadingLock.ANALOG
        else -> ReadingLock.READER
    }

    private fun kvaNotice(lock: ReadingLock): Boolean =
        lock == ReadingLock.NONE && isNotAvailable && !isAnalogFilled

    private fun filledValue(): String =
        parameter.availability?.notAvailableReading?.invoke(session) ?: args.contractedLoad

    /** The row saved for a reading that is not on the meter (no photo). */
    private fun filledRow(key: String, value: String, analog: Boolean, spoof: Boolean = false) = Meter(
        readingKwh = value, manual = value, kwhStatus = if (analog) "" else "Passed",
        isKwhOrMD = key, isSpoof = spoof, consumerNo = args.consumerNo
    )

    /** Shows the filled value; writes its row again when it is missing or no longer the filled value. */
    private suspend fun showLocked(saved: Meter?) {
        val value = filledValue()
        val ok = saved != null && saved.imageKwhOrMd.isBlank() && saved.manual == value
        if (!ok && value.isNotBlank()) {
            Log.w(TAG, "${parameter.key}: not available, writing the filled row again")
            runCatching {
                applicationScope.async {
                    rowWrites.withLock {
                        // The answer may have been taken back while this was waiting.
                        if (isNotAvailable) {
                            meterRepository.insertTempData(filledRow(parameter.key, value, isAnalogFilled))
                        }
                    }
                }.await()
            }.onFailure { Log.e(TAG, "Failed to save the filled ${parameter.key} row", it) }
        }
        _state.update {
            it.copy(
                reading = value.ifBlank { saved?.manual.orEmpty() }, manualReading = value,
                isCameraOpen = false, isLoading = false, isNextEnabled = false, showAvailabilityPrompt = false
            )
        }
    }

    /** "Change to available" / "Change": the reader's own answer only. */
    fun askChange() {
        if (canChange()) _state.update { it.copy(showChangePrompt = true) }
    }

    fun cancelChange() = _state.update { it.copy(showChangePrompt = false) }

    private fun canChange(): Boolean = _state.value.lock == ReadingLock.READER || _state.value.kvaNotice

    /**
     * "Yes, take photo": the answer and the saved row go, then the camera opens. "Available" is
     * saved only with the new photo; left without one, the reading is not captured.
     */
    fun confirmChange() {
        val prompt = parameter.availability ?: return
        if (!canChange() || !_state.value.showChangePrompt) return
        session.clearChoice(prompt.prefKey)
        captureId++ // an Engine reply still on its way is ignored
        pendingAvailable = true
        _state.update { ReadingCaptureState(previousStatus = it.previousStatus, isLoading = true, awaitingPhoto = true) }
        val delete = applicationScope.async {
            runCatching { rowWrites.withLock { meterRepository.tempDelete(args.consumerNo, parameter.key) } }
                .onFailure { Log.e(TAG, "Failed to delete the ${parameter.key} row", it) }
        }
        viewModelScope.launch {
            delete.await()
            _state.update { it.copy(isLoading = false, isCameraOpen = true) }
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

    fun openCamera() = _state.update { if (it.isLocked) it else it.copy(isCameraOpen = true) }

    fun closeCamera() = _state.update { it.copy(isCameraOpen = false) }

    /** Photo taken: close the camera and show "Reading meter…" while it is prepared. */
    fun onPhotoTaken() = _state.update { it.copy(isCameraOpen = false, isLoading = true, isNextEnabled = false) }

    fun onPhotoFailed() {
        _state.update { it.copy(isLoading = false, isCameraOpen = !it.isLocked) }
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
                digitPercents = emptyList(),
                unknownDigitsEditable = false,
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
                digitPercents = emptyList(),
                unknownDigitsEditable = false,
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
        if (id != captureId || _state.value.isLocked) {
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
                    digitPercents = emptyList(),
                unknownDigitsEditable = false,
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
                digitPercents = DigitEditRule.percents(response.reading, reply.digits),
                unknownDigitsEditable = DigitEditRule.unknownIsEditable(
                    response.isApiReading, DigitEditRule.percents(response.reading, reply.digits)
                ),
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
        if (parameter.perDigitEdit) {
            val s = _state.value
            Log.i(TAG, "DIGITS ${parameter.key} ${DigitEditRule.trace(response.reading, s.percents, s.editableDigits)}" +
                when {
                    s.unknownDigitsEditable -> " (no % from the API: counted as 0 %)"
                    reply.digits == null -> " (no % from ${response.source.ifBlank { "Engine" }}: locked)"
                    else -> ""
                })
        }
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
        val history = parameter.editRule.allows(state.attempts, state.previousStatus)
        val allowed = history && !state.isOfflineMode
        val trace = "${parameter.key} editAllowed=$allowed attempts=${state.attempts} " +
            "previousStatus='${state.previousStatus}'(as ${PreviousStatusRules.resolve(state.previousStatus)}) " +
            "rule=${parameter.editRule} offline=${state.isOfflineMode}" +
            if (parameter.perDigitEdit && !state.isNotFound) " digits=${DigitEditRule.trace(state.reading, state.percents, state.editableDigits)}" else ""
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
            when {
                parameter.perDigitEdit -> reading // with its decimal point
                parameter.input == ReadingInput.DIGIT_BOXES -> reading.filter { it.isDigit() }
                else -> reading
            }
        )
    }

    /** A change in the edit field. False when it is refused (the field keeps its text). */
    fun setManualReading(input: String): Boolean {
        val current = _state.value
        val value = if (parameter.perDigitEdit && !current.isNotFound && current.reading.isNotBlank()) {
            DigitEditRule.typed(input, parameter.maxWholeDigits) ?: return false
        } else input
        applyManualReading(value)
        return true
    }

    private fun applyManualReading(value: String) = _state.update { state ->
        val trimmed = value.trim()
        state.copy(
            manualReading = value,
            exception = when {
                // "Meter Dirty" is never replaced by "Incorrect Reading" (asked 3 Nov 2026).
                state.exception == MeterDirtyRule.EXCEPTION -> MeterDirtyRule.EXCEPTION
                // "6350." is saved as "6350": not a change.
                !state.isNotFound && trimmed != state.reading.trim() &&
                    !(parameter.perDigitEdit && DigitEditRule.savedValue(trimmed) == state.reading) -> MeterDirtyRule.exceptionWhenEdited(state.exception)
                else -> ""
            },
            isNextEnabled = state.imageUri != null && state.reading.isNotBlank() && !state.isNotFound &&
                // A lone "." is not a reading: Confirm would save the OCR value instead.
                (if (parameter.perDigitEdit) DigitEditRule.savedValue(trimmed).isNotEmpty() else trimmed.isNotEmpty())
        )
    }

    /** Builds and stores the temporary row. Returns false (and emits a message) if not ready. */
    fun confirm(isEditMode: Boolean, isOffline: Boolean): Boolean {
        if (_state.value.isLocked) return false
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

        val (finalReading, edited) = when {
            parameter.perDigitEdit -> {
                // Digits and the decimal point (asked 7 Nov 2026: save the decimal).
                val value = DigitEditRule.savedValue(s.manualReading)
                value.ifEmpty { s.reading } to (isEditMode && value.isNotEmpty() && value != s.reading)
            }
            parameter.input == ReadingInput.DIGIT_BOXES -> {
                val digits = s.manualReading.filter { it.isDigit() }
                digits.ifEmpty { s.reading } to
                    (isEditMode && digits.isNotEmpty() && digits != s.reading.filter { it.isDigit() })
            }
            else -> {
                val value = s.manualReading.trim()
                value.ifEmpty { s.reading } to (isEditMode && value.isNotEmpty() && value != s.reading.trim())
            }
        }

        // PF: typing is free, the value that would be saved is checked here.
        if (DigitEditRule.exceedsMax(finalReading, parameter.maxEditedValue)) {
            Log.i(TAG, "${parameter.key} not saved: '$finalReading' is above ${parameter.maxEditedValue}")
            _events.value = ReadingCaptureEvent.Message(if (finalReading != s.reading) PF_ABOVE_ONE else PF_ABOVE_ONE_RETAKE)
            return false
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
        val dependent = if (parameter.writesAnalogDefaults) dependentRows(s, finalReading) else DependentRows()
        if (pendingAvailable) {
            parameter.availability?.let { session.saveChoice(it.prefKey, it.availableValue) }
            pendingAvailable = false
        }
        _state.update { it.copy(awaitingPhoto = false) }
        removedAnalogReadings = dependent.removed.isNotEmpty()

        applicationScope.launch {
            runCatching {
                rowWrites.withLock {
                    meterRepository.insertTempData(meter)
                    dependent.removed.forEach { meterRepository.tempDelete(args.consumerNo, it) }
                    dependent.written.forEach { meterRepository.insertTempData(it) }
                }
            }.onFailure { Log.e(TAG, "Failed to save ${parameter.key} reading for ${args.consumerNo}", it) }
        }
        Log.d(TAG, "${parameter.key} saved: status=${meter.kwhStatus} remark=${meter.remark}")
        return true
    }

    private class DependentRows(val written: List<Meter> = emptyList(), val removed: Set<String> = emptySet())

    /**
     * kWh only. Analog meter: the other required readings are filled. Digital after analog: what
     * was filled goes away again ("unknown" keeps it). A kVAh that is not available follows kWh.
     */
    private fun dependentRows(s: ReadingCaptureState, kwhReading: String): DependentRows {
        val filledBefore = session.analogFilled
        val written = analogDefaults(s, kwhReading)
        if (written.isNotEmpty()) {
            session.saveAnalogFilled(filledBefore + written.map { it.isKwhOrMD })
            return DependentRows(written = written)
        }
        if (s.meterType.equals("digital", ignoreCase = true) && filledBefore.isNotEmpty()) {
            Log.i(TAG, "kWh read as digital: removing values filled for an analog meter: $filledBefore")
            listOf(ReadingParameters.KVAH, ReadingParameters.MD, ReadingParameters.PF)
                .filter { it.key in filledBefore }
                .forEach { p -> p.availability?.let { session.clearChoice(it.prefKey) } }
            session.saveAnalogFilled(emptySet())
            val kvah = if (session.isKvahCalculated) listOf(filledRow("KVAH", kwhReading, analog = false)) else emptyList()
            return DependentRows(written = kvah, removed = filledBefore)
        }
        if (!session.isKvahCalculated) return DependentRows()
        return DependentRows(written = listOf(filledRow("KVAH", kwhReading, analog = "KVAH" in filledBefore, spoof = s.spoofDetected && "KVAH" in filledBefore)))
    }

    /**
     * Remember the kWh reading, and on analog meters fill the other required parameters with
     * their defaults so they are not captured separately.
     */
    private fun analogDefaults(s: ReadingCaptureState, kwhReading: String): List<Meter> {
        session.saveKwhReading(kwhReading) // read synchronously by kVAh
        if (!s.meterType.equals("analog", ignoreCase = true)) return emptyList()

        val rows = mutableListOf<Meter>()
        fun row(key: String, value: String) = filledRow(key, value, analog = true, spoof = s.spoofDetected)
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
                // Saved with the confirmed photo; left without one, the question is asked again.
                pendingAvailable = true
                _state.update { it.copy(showAvailabilityPrompt = false) }
            }
            1 -> {
                session.saveChoice(prompt.prefKey, prompt.notAvailableValue)
                pendingAvailable = false
                val lock = lockFor(row = null)
                _state.update {
                    it.copy(
                        showAvailabilityPrompt = false, lock = lock, kvaNotice = kvaNotice(lock),
                        isCameraOpen = it.isCameraOpen && lock == ReadingLock.NONE,
                        awaitingPhoto = it.awaitingPhoto && lock == ReadingLock.NONE
                    )
                }
                val value = prompt.notAvailableReading?.invoke(session) ?: return
                _state.update { it.copy(reading = value, manualReading = value) }
                val meter = filledRow(parameter.key, value, analog = false)
                applicationScope.launch {
                    runCatching { rowWrites.withLock { meterRepository.insertTempData(meter) } }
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
        const val PF_ABOVE_ONE = "PF cannot be more than 1"
        const val PF_ABOVE_ONE_RETAKE = "PF cannot be more than 1. Retake the photo."

        /** Temporary rows are written one change at a time (fill, confirm, change to available). */
        private val rowWrites = Mutex()

        /** Re-verify only kWh, only a reading confirmed offline, only when the screen opens online. */
        internal fun needsReread(key: String, savedOffline: Boolean, isOfflineNow: Boolean): Boolean =
            key == "KWH" && savedOffline && !isOfflineNow
    }
}
