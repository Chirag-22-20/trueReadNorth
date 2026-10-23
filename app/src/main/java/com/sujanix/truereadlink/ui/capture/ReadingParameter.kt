package com.sujanix.truereadlink.ui.capture

import com.sujanix.truereadlink.session.ConsumerSession

/**
 * Everything that differs between the kWh, kVAh, MD and PF reading screens. The capture flow,
 * engine call, confirm/edit steps and layout are shared ([ReadingCaptureScreen]); a parameter
 * only describes its labels and business rules here.
 *
 * The rules below are carried over unchanged from the four original screens.
 */
data class ReadingParameter(
    /** `isKwhOrMD` key of the temporary row (temp_meter_table). */
    val key: String,
    val title: String,
    val step: String,
    val progress: Float,
    /** Parameter name sent to the Engine with the photo. */
    val engineParameter: String,
    val cameraTitle: String,
    val cameraInstruction: String,
    val input: ReadingInput,
    val editRule: EditRule,
    /** Stored in `evOk` of the temporary row. */
    val evOk: String,
    /** kWh and kVAh record whether the device was offline when the reading was confirmed. */
    val tracksOfflineOnSave: Boolean,
    val availability: AvailabilityPrompt? = null,
    /** kWh only: on analog meters, fill kVAh / MD / PF with their defaults. */
    val writesAnalogDefaults: Boolean = false,
)

/** How the reader corrects the OCR value. */
enum class ReadingInput {
    /** One box per digit, digits only (kWh, kVAh). */
    DIGIT_BOXES,
    /** One field, digits and a single decimal point (MD, PF). */
    DECIMAL,
}

/** When the Edit button unlocks. */
enum class EditRule {
    /** kWh, kVAh: from the 3rd capture, and only if the previous reading status was "Failed". */
    AFTER_THREE_CAPTURES_IF_PREVIOUSLY_FAILED,
    /** MD, PF: from the 1st capture, if the previous status was "Passed" or "Failed". */
    AFTER_ONE_CAPTURE_WITH_HISTORY,
}

/** Consumer details the screen works with (from the billing app's intent). */
data class ReadingArgs(
    val consumerNo: String,
    val category: String,
    val contractedLoad: String,
    val requiredReadings: List<String>,
    val previousStatus: String,
) {
    val load: Double? get() = contractedLoad.toDoubleOrNull()

    /** Categories / loads where the reader may never edit the OCR value. */
    val isEditRestricted: Boolean
        get() = category.trim().equals("LTIS-I (D)", ignoreCase = true) ||
            category.trim().equals("LTIS-II (D)", ignoreCase = true) ||
            (load?.let { it > 7.0 } == true)
}

/** The "is this parameter on the meter?" question asked before the first capture. */
data class AvailabilityPrompt(
    val availableLabel: String,
    val notAvailableLabel: String,
    /** ConsumerSession key that records the answer for later screens. */
    val prefKey: String,
    val availableValue: String,
    val notAvailableValue: String,
    /** Whether to ask for this consumer. */
    val shouldAsk: (ReadingArgs) -> Boolean,
    /**
     * Value saved as the reading when the parameter is not available (then the screen closes),
     * or null to keep capturing.
     */
    val notAvailableReading: ((ConsumerSession) -> String)? = null,
)

object ReadingParameters {

    private val KVA_CATEGORIES = setOf(
        "LTIS-I (D)", "NDS-I (D)", "IAS-II (D)", "NDS-II (D) (Upto 70 KW)", "LTIS-II (D)", "PWW (D)"
    )

    val KWH = ReadingParameter(
        key = "KWH",
        title = "kWh",
        step = "1 of 3",
        progress = 0.33f,
        engineParameter = "kWh",
        cameraTitle = "kWh",
        cameraInstruction = "Fit the kWh value inside the frame",
        input = ReadingInput.DIGIT_BOXES,
        editRule = EditRule.AFTER_THREE_CAPTURES_IF_PREVIOUSLY_FAILED,
        evOk = "",
        tracksOfflineOnSave = true,
        writesAnalogDefaults = true,
    )

    val KVAH = ReadingParameter(
        key = "KVAH",
        title = "KVAH",
        step = "3 of 3",
        progress = 1f,
        engineParameter = "KVAH",
        cameraTitle = "kVAh",
        cameraInstruction = "Fit the kVAh value inside the frame",
        input = ReadingInput.DIGIT_BOXES,
        editRule = EditRule.AFTER_THREE_CAPTURES_IF_PREVIOUSLY_FAILED,
        evOk = "",
        tracksOfflineOnSave = true,
        availability = AvailabilityPrompt(
            availableLabel = "KVAH is Available",
            notAvailableLabel = "KVAH is not Available",
            prefKey = ConsumerSession.KEY_KVAH,
            availableValue = "KVAH",
            notAvailableValue = "KVAHNOT",
            shouldAsk = { args -> args.requiredReadings.contains("KVAH") && (args.load?.let { it < 7.0 } == true) },
            // Not available: the kVAh reading equals the kWh reading confirmed earlier.
            notAvailableReading = { session -> session.kwhReading },
        ),
    )

    val MD = ReadingParameter(
        key = "MD",
        title = "MD",
        step = "2 of 3",
        progress = 0.66f,
        engineParameter = "MD",
        cameraTitle = "Maximum demand",
        cameraInstruction = "Fit the maximum demand value inside the frame",
        input = ReadingInput.DECIMAL,
        editRule = EditRule.AFTER_ONE_CAPTURE_WITH_HISTORY,
        evOk = "Parameters Unavailable",
        tracksOfflineOnSave = false,
        availability = AvailabilityPrompt(
            availableLabel = "KVA is Available",
            notAvailableLabel = "KVA is not Available",
            prefKey = ConsumerSession.KEY_KVA,
            availableValue = "KVA",
            notAvailableValue = "KVANOT",
            shouldAsk = { args -> args.category in KVA_CATEGORIES && (args.load?.let { it < 7.0 } == true) },
            notAvailableReading = null, // MD is still captured (as kW)
        ),
    )

    val PF = ReadingParameter(
        key = "PF",
        title = "PF",
        step = "2 of 3",
        progress = 0.66f,
        engineParameter = "PF",
        cameraTitle = "Power factor",
        cameraInstruction = "Fit the power factor value inside the frame",
        input = ReadingInput.DECIMAL,
        editRule = EditRule.AFTER_ONE_CAPTURE_WITH_HISTORY,
        evOk = "Parameters Unavailable",
        tracksOfflineOnSave = false,
        availability = AvailabilityPrompt(
            availableLabel = "PF is Available",
            notAvailableLabel = "PF is not Available",
            prefKey = ConsumerSession.KEY_PF,
            availableValue = "PF",
            notAvailableValue = "PFNOT",
            shouldAsk = { args -> args.load?.let { it < 7.0 } == true },
            notAvailableReading = { "0.9" }, // standard PF when the meter has none
        ),
    )
}
