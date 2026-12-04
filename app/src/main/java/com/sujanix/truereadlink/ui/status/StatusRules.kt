package com.sujanix.truereadlink.ui.status

import com.sujanix.truereadlink.data.local.entity.Meter
import com.sujanix.truereadlink.data.model.StatusAbnormality
import com.sujanix.truereadlink.data.model.StatusUiState

/**
 * The Status screen's rules, moved out of StatusScreen unchanged so they are locked by
 * StatusRulesTest: which readings a consumer needs, when NEXT and SAVE FOR LATER are enabled,
 * and which reasons the door-locked / defective sheet offers.
 */
internal object StatusRules {

    /** Tariff categories that always need a PF reading. */
    fun isReadingPf(category: String): Boolean =
        category == "NDS-II (D) (Upto 70 KW)" ||
            category == "IAS-I" ||
            category == "NDS-I (D)" ||
            category == "SS-I (D)"

    /** Tariff categories that always need an MD reading. */
    fun isReadingMd(category: String): Boolean =
        category == "DS-I (D)" ||
            category == "LTIS-I (D)" ||
            category == "LTIS-II (D)" ||
            category == "DS-II (D)" ||
            category == "DS-III (D)" ||
            category == "IAS-II (D)" ||
            category == "PWW (D)"

    data class Required(
        val showMd: Boolean,
        val showPf: Boolean,
        val showEkwh: Boolean,
        val showEkvah: Boolean,
        val showKvah: Boolean,
        /** Unit shown under "Maximum demand": see [mdUnit]. */
        val mdUnit: String = MD_UNIT_DEFAULT,
    )

    const val MD_UNIT_DEFAULT = "MD"

    /**
     * Unit under "Maximum demand" on the status screen (asked 6 Nov 2026; was always "kW"):
     * "kW" when the billing app asks for KW, "kVA" when it asks for KVA, otherwise "MD".
     */
    fun mdUnit(readings: List<String>): String = when {
        readings.contains("KW") -> "kW"
        readings.contains("KVA") -> "kVA"
        else -> MD_UNIT_DEFAULT
    }

    /** [readings] are the parameters the billing app asked for (KW, KVA, PF, KVAH, EKWH, EKVAH). */
    fun required(category: String, readings: List<String>) = Required(
        mdUnit = mdUnit(readings),
        showMd = readings.contains("KW") || readings.contains("KVA") || isReadingMd(category),
        showPf = readings.contains("PF") || isReadingPf(category),
        showEkwh = readings.contains("EKWH"),
        showEkvah = readings.contains("EKVAH"),
        showKvah = readings.contains("KVAH"),
    )

    data class Progress(
        val kwh: Boolean,
        val md: Boolean,
        val pf: Boolean,
        val kvah: Boolean,
        val ekwh: Boolean,
        val ekvah: Boolean,
        /** NEXT may be pressed: every required reading is captured. */
        val all: Boolean,
        val dataPresent: Boolean,
    )

    /** [consumerMeters] are this consumer's saved temp rows. A reading not required counts as done. */
    fun progress(consumerMeters: List<Meter>, required: Required, isReadingPf: Boolean): Progress {
        fun has(type: String) = consumerMeters.any { it.isKwhOrMD == type }
        val kwh = has("KWH")
        val md = !required.showMd || has("MD")
        val pf = !required.showPf || has("PF")
        val kvah = !required.showKvah || has("KVAH")
        val ekwh = !required.showEkwh || has("EKWH")
        val ekvah = !required.showEkvah || has("EKVAH")
        return Progress(
            kwh = kwh, md = md, pf = pf, kvah = kvah, ekwh = ekwh, ekvah = ekvah,
            all = kwh && md && pf && kvah && ekwh && ekvah,
            dataPresent = has("KWH") || has("MD") || if (!isReadingPf) has("PF") else false,
        )
    }

    /** A saved door-locked / defective visit for this consumer, restored when it is reopened. */
    fun savedSpecialStatus(consumerMeters: List<Meter>): Meter? = consumerMeters.lastOrNull {
        it.isKwhOrMD == "E" && (it.meterStatus == "Door Locked" || it.meterStatus == "Meter Defective")
    }

    private val READING_TYPES = setOf("KWH", "MD", "PF", "KVAH", "EKWH", "EKVAH")

    /** At least one reading (kWh, MD, PF, kVAh, E-kWh, E-kVAh) is saved for this consumer. */
    fun hasCapturedReading(consumerMeters: List<Meter>): Boolean =
        consumerMeters.any { it.isKwhOrMD in READING_TYPES }

    /**
     * Offline status lock: the status this visit is locked to, or null. Never locks online.
     * - Door Locked / Meter Defective with its photo taken: locked to that status.
     * - Otherwise, any reading captured: locked to "Ok".
     * The caller keeps the lock for the rest of the visit (also if the internet comes back).
     */
    fun statusLock(
        isOffline: Boolean,
        status: String,
        hasCapturedReading: Boolean,
        specialPhotoTaken: Boolean,
    ): String? = when {
        !isOffline -> null
        status == "Door Locked" || status == "Meter Defective" -> if (specialPhotoTaken) status else null
        hasCapturedReading -> "Ok"
        else -> null
    }

    /**
     * Why a PF / kVAh card does not open, or null: only "not available" with its value saved (the
     * answer is changed through the Summary pencil). "Available" never blocks a card.
     */
    fun notAvailableMessage(isNotAvailable: Boolean, captured: Boolean, message: String): String? =
        message.takeIf { isNotAvailable && captured }

    const val PF_CAPTURED_MESSAGE = "PF reading is already captured"
    const val KVAH_CAPTURED_MESSAGE = "KVAH reading is already captured"

    /** kVAh opens only after kWh is captured (asked 29 Oct 2026); otherwise [KWH_FIRST_MESSAGE]. */
    fun canOpenKvah(hasKwh: Boolean): Boolean = hasKwh

    const val KWH_FIRST_MESSAGE = "Please capture kWh first"

    /** Shown when the reader taps a status the lock does not allow. */
    fun lockMessage(lockedStatus: String): String = when (lockedStatus) {
        "Door Locked" -> "Door locked photo already taken. Status can't be changed."
        "Meter Defective" -> "Meter defective photo already taken. Status can't be changed."
        else -> "Readings already captured for OK. Status can't be changed."
    }

    /**
     * Online, a kWh reading confirmed while offline must be confirmed again (open kWh, Confirm)
     * before NEXT: the internet coming back used to enable NEXT with the offline reading as it was.
     * The latest kWh row is the one that counts (Summary uses the latest one too).
     */
    fun kwhNeedsReverify(consumerMeters: List<Meter>, isOffline: Boolean): Boolean =
        !isOffline && consumerMeters.lastOrNull { it.isKwhOrMD == "KWH" }?.isOflineMode == true

    fun nextEnabled(state: StatusUiState): Boolean =
        state.isLocationFetched && if (state.isSpecialStatus) {
            state.imageUri != null && state.abnormalities.isNotBlank()
        } else {
            state.isClick && !state.kwhNeedsReverify
        }

    /** Enabled state only; whether the button is shown at all is the view model's offline rule. */
    fun saveForLaterEnabled(state: StatusUiState): Boolean =
        if (state.isSpecialStatus) {
            state.imageUri != null && state.abnormalities.isNotBlank()
        } else {
            state.hasKwh && state.hasMd && state.hasPf && state.hasEkwh && state.hasEkvah && state.hasKvah
        }

    /**
     * The reasons offered after the door-locked / defective photo: the old app's 15 reasons, in
     * its order, the same for Door Locked and Meter Defective (restored 2 Nov 2026). The Compose
     * screens had shown a 4-reason short list first and added an extra "Door locked" reason that
     * sent abnormality "Door Locked", a value the old app never sent.
     */
    fun specialReasons(allReasons: List<StatusAbnormality>): List<StatusAbnormality> = allReasons
}
