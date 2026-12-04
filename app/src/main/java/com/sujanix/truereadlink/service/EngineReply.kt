package com.sujanix.truereadlink.service

import com.google.gson.JsonParser

/**
 * What the Engine sent back for one photo.
 *
 * Engine 5+ (processReadingV4) sends `{"result":"<the V3 reading result>","meter_dirty":true}`:
 * the reading exactly as before, plus the meter dirty model's answer for the same photo.
 * Older Engines and local errors send the reading result alone; then [meterDirty] is null.
 */
data class EngineReply(
    /** The V2 / V3 reading result, parsed by [EngineReadingResponse.parse] as before. */
    val result: String,
    /** true / false from Engine 5+, null when the Engine did not say (older Engine, error). */
    val meterDirty: Boolean?,
    /**
     * The model's confidence for each character of the reading (asked 7 Nov 2026), or null when
     * the Engine did not send it (older Engine, API without per-digit scores, no reading).
     */
    val digits: List<DigitConfidence>? = null
) {
    val isDirty: Boolean get() = meterDirty == true

    companion object {
        fun from(raw: String?): EngineReply {
            val text = raw.orEmpty()
            if (!text.trimStart().startsWith("{")) return EngineReply(text, null)
            return try {
                val json = JsonParser.parseString(text).asJsonObject
                val result = json.get("result")?.takeIf { it.isJsonPrimitive }?.asString
                    ?: return EngineReply(text, null)
                val dirty = json.get("meter_dirty")
                    ?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isBoolean }?.asBoolean
                EngineReply(result, dirty, digits(json.get("digits")))
            } catch (_: Exception) {
                EngineReply(text, null)
            }
        }

        /** `[{"char":"6","confidence":0.99},...]`; anything else (or one bad entry) -> null. */
        private fun digits(element: com.google.gson.JsonElement?): List<DigitConfidence>? {
            if (element == null || !element.isJsonArray) return null
            return try {
                element.asJsonArray.map { item ->
                    val o = item.asJsonObject
                    val char = o.get("char").asString
                    val raw = o.get("confidence")
                    // null: no score for this character (a decimal point the Engine added)
                    val confidence = if (raw == null || raw.isJsonNull) null else raw.asFloat
                    if (char.length != 1 || (confidence != null && !confidence.isFinite())) return null
                    DigitConfidence(char[0], confidence)
                }.takeIf { it.isNotEmpty() }
            } catch (_: Exception) {
                null
            }
        }
    }
}

/** One character of the reading and the model's confidence in it (0..1); null = no score. */
data class DigitConfidence(val char: Char, val confidence: Float?)

/** The old app's rule (OCR fragments): no reading found and the meter dirty model says dirty. */
object MeterDirtyRule {
    const val EXCEPTION = "Meter Dirty"
    const val INCORRECT_READING = "Incorrect Reading"

    fun exceptionWhenNotFound(reply: EngineReply): String = if (reply.isDirty) EXCEPTION else ""

    /**
     * Exception for a reading the reader changed (asked 3 Nov 2026): "Meter Dirty" stays
     * "Meter Dirty"; anything else becomes "Incorrect Reading" as before. Status is not affected.
     */
    fun exceptionWhenEdited(current: String): String =
        if (current == EXCEPTION) EXCEPTION else INCORRECT_READING

    /** A captured reading the reader did not edit, with no other exception (asked 3 Nov 2026). */
    const val NO_EXCEPTION_FOUND = "No Exception Found"

    /** Exception saved for a reading confirmed on a capture screen: empty becomes "No Exception Found". */
    fun savedException(screenException: String): String = screenException.ifBlank { NO_EXCEPTION_FOUND }

    /** The screen works with an empty exception; "No Exception Found" is only what gets saved. */
    fun screenException(savedException: String): String =
        if (savedException == NO_EXCEPTION_FOUND) "" else savedException

    /**
     * Exception sent for a reading whose OCR status is Passed: "No Exception Found" only for a
     * reading saved that way from a capture screen; anything else stays empty as before.
     */
    fun exceptionWhenPassed(savedException: String): String =
        if (savedException == NO_EXCEPTION_FOUND) NO_EXCEPTION_FOUND else ""

    /**
     * What the backend receives (asked 2 Dec 2026): "No Exception Found" is sent as an empty
     * string; every other exception as it is. On the phone the marker stays, the screens use it.
     */
    fun forBackend(exception: String?): String =
        if (exception?.trim().equals(NO_EXCEPTION_FOUND, ignoreCase = true)) "" else exception.orEmpty()
}
