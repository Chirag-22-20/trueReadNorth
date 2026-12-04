package com.sujanix.truereadlink.ui.capture

import com.sujanix.truereadlink.service.DigitConfidence
import java.math.BigDecimal

/**
 * Per-digit edit on the kWh, kVAh, MD and PF screens (asked 7 Nov 2026).
 *
 * The Engine sends the model's confidence for each character of the reading (the decimal point
 * included); it is logged, not shown (23 Nov 2026). Where Edit is allowed at all (each
 * screen's own rule, unchanged), the whole reading is typed in one "Correct reading" field
 * (23 Nov 2026, was one box per character; the 85 % lock was removed before that).
 */
object DigitEditRule {
    /**
     * % per character of [reading] (0..100, rounded down; null where the Engine has none), or
     * null for every character when the Engine sent no scores or they do not match the reading.
     */
    fun percents(reading: String, digits: List<DigitConfidence>?): List<Int?> {
        if (digits == null || digits.size != reading.length ||
            digits.indices.any { digits[it].char != reading[it] }
        ) return List(reading.length) { null }
        return digits.map { d -> d.confidence?.let { (it.coerceIn(0f, 1f) * 100f).toInt() } }
    }

    /** [percents] for this reading, or "unknown" for every character if they belong to another one. */
    fun percentsFor(reading: String, saved: List<Int?>): List<Int?> =
        if (saved.size == reading.length) saved else List(reading.length) { null }

    /** "0 %" only for an API reading without any % (asked 7 Nov 2026). */
    fun unknownIsEditable(isApiReading: Boolean, percents: List<Int?>): Boolean =
        isApiReading && percents.all { it == null }

    /** Which boxes may be changed: below 85 %; a box with no % only when [unknownEditable]. */
    fun editable(percents: List<Int?>, unknownEditable: Boolean): List<Boolean> =
        percents.map { true }

    fun anyEditable(editable: List<Boolean>): Boolean = editable.any { it }

    /**
     * What the edit field holds after the reader typed [input], or null when the change is not
     * accepted. The whole reading may be retyped, longer or shorter than the OCR value: digits,
     * one decimal point (a comma becomes a point), at most [maxWhole] digits before it (more is
     * rejected by the intake API).
     */
    fun typed(input: String, maxWhole: Int): String? = input.replace(',', '.').takeIf {
        it.all { c -> c in '0'..'9' || c == '.' } && it.count { c -> c == '.' } <= 1 &&
            it.substringBefore('.').length <= maxWhole && it.substringAfter('.', "").length <= MAX_DECIMALS
    }

    /** Most decimals the intake API stores (MD / PF 3, kWh / kVAh 2). */
    private const val MAX_DECIMALS = 3

    /** Name shown at the end of the edit field: the parameter the Engine detected. */
    fun parameterLabel(detected: String): String = when (detected.lowercase()) {
        "kwh" -> "kWh"
        "kvah" -> "kVAh"
        else -> detected.uppercase()
    }

    /**
     * Value saved from the edit field: the digits and the decimal point.
     * A point at the start gets a 0 (".25" -> "0.25"); a point at the end is dropped ("25." -> "25").
     */
    fun savedValue(boxes: String): String {
        val value = boxes.filter { it.isDigit() || it == '.' }.removeSuffix(".")
        return if (value.startsWith(".")) "0$value" else value
    }

    /** PF: the value that would be saved is larger than [max] (checked at Confirm, not while typing). */
    fun exceedsMax(boxes: String, max: BigDecimal?): Boolean {
        if (max == null) return false
        val value = savedValue(boxes).toBigDecimalOrNull() ?: return false
        return value > max
    }

    /** One line for the log, e.g. "6:99 3:71* .:-" (* = editable, ? = no %, editable, - = no %, locked). */
    fun trace(reading: String, percents: List<Int?>, editable: List<Boolean>): String =
        reading.mapIndexed { i, c ->
            val p = percents.getOrNull(i)
            val e = editable.getOrElse(i) { false }
            when {
                p != null -> "$c:$p${if (e) "*" else ""}"
                e -> "$c:?*"
                else -> "$c:-"
            }
        }.joinToString(" ")
}
