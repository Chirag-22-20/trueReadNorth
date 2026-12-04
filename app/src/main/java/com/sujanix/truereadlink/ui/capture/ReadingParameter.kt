package com.sujanix.truereadlink.ui.capture

import com.sujanix.truereadlink.session.ConsumerSession
import com.sujanix.truereadlink.session.PreviousStatusRules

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
    /**
     * The reading is corrected in one field, decimal point included and saved; the model's % per
     * digit is logged (see [DigitEditRule]). kWh, kVAh, MD, PF.
     */
    val perDigitEdit: Boolean = false,
    /** PF: the value saved at Confirm may not be larger than this; null = no limit. */
    val maxEditedValue: java.math.BigDecimal? = null,
) {
    /** Digits before the decimal point the intake API accepts: numeric(12,2), MD numeric(10,3). */
    val maxWholeDigits: Int get() = if (input == ReadingInput.DIGIT_BOXES) 10 else 7
}

/** How the reader corrects the OCR value. */
enum class ReadingInput {
    /** One box per digit, digits only (kWh, kVAh). */
    DIGIT_BOXES,
    /** One field, digits and a single decimal point (MD, PF). */
    DECIMAL,
}

/** When the Edit button unlocks (offline always keeps it locked, see ReadingCaptureViewModel.canEdit). */
enum class EditRule {
    /**
     * kWh, kVAh (asked 2 Dec 2026): previous status Passed -> always locked; Failed -> from the
     * 2nd capture onward (attempts >= 2). No status yet / no API answer counts as Passed.
     */
    PREVIOUS_FAILED_AFTER_TWO_CAPTURES,
    /** MD, PF: from the 1st capture onward (attempts >= 1), regardless of previous status. */
    AFTER_ONE_CAPTURE;

    fun allows(attempts: Int, previousStatus: String): Boolean = when (this) {
        PREVIOUS_FAILED_AFTER_TWO_CAPTURES ->
            PreviousStatusRules.resolve(previousStatus) == PreviousStatusRules.FAILED && attempts >= 2
        AFTER_ONE_CAPTURE -> attempts >= 1
    }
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
    val isEditRestricted: Boolean get() = false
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
    /** Text of the "Change to available?" question. */
    val changeMessage: String = "",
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
        editRule = EditRule.PREVIOUS_FAILED_AFTER_TWO_CAPTURES,
        evOk = "",
        tracksOfflineOnSave = true,
        writesAnalogDefaults = true,
        perDigitEdit = true,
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
        editRule = EditRule.PREVIOUS_FAILED_AFTER_TWO_CAPTURES,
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
            changeMessage = "kVAh will be read from a meter photo instead of the kWh reading.",
        ),
        perDigitEdit = true,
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
        editRule = EditRule.AFTER_ONE_CAPTURE,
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
            changeMessage = "MD will be read again from a meter photo as kVA.",
        ),
        perDigitEdit = true,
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
        editRule = EditRule.AFTER_ONE_CAPTURE,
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
            changeMessage = "PF will be read from a meter photo instead of the standard 0.9.",
        ),
        perDigitEdit = true,
        maxEditedValue = java.math.BigDecimal.ONE, // PF is never above 1
    )
}
