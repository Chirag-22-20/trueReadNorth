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
    val meterDirty: Boolean?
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
                EngineReply(result, dirty)
            } catch (_: Exception) {
                EngineReply(text, null)
            }
        }
    }
}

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
}
