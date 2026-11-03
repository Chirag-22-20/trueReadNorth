package com.sujanix.truereadlink.service

import com.google.gson.JsonObject
import com.google.gson.JsonParser

/**
 * What the Engine sent back for one photo.
 *
 * Engine 5+ (processReadingV4) sends JSON: the reading result exactly as processReadingV3 gives it,
 * plus the meter dirty model's verdict for the same photo. Older Engines and local errors send the
 * reading result alone; then [dirty] is null.
 */
data class EngineReply(
    /** The V2 / V3 reading result, parsed by [EngineReadingResponse.parse] as before. */
    val result: String,
    val dirty: DirtyVerdict?
) {
    data class DirtyVerdict(
        /** "clean", "dirty" or "unknown" (model missing, not loaded, failed or too slow). */
        val verdict: String,
        val dirtyScore: Float?,
        val cleanScore: Float?,
        val durationMs: Long?,
        val reason: String
    ) {
        val isDirty: Boolean get() = verdict == DIRTY
    }

    val isDirty: Boolean get() = dirty?.isDirty == true

    companion object {
        const val DIRTY = "dirty"
        const val UNKNOWN = "unknown"

        fun from(raw: String?): EngineReply {
            val text = raw.orEmpty()
            if (!text.trimStart().startsWith("{")) return EngineReply(text, null)
            return try {
                val json = JsonParser.parseString(text).asJsonObject
                val result = json.get("result")?.takeIf { it.isJsonPrimitive }?.asString
                    ?: return EngineReply(text, null)
                val check = json.get("dirty")?.takeIf { it.isJsonObject }?.asJsonObject
                EngineReply(result, check?.let(::verdict))
            } catch (_: Exception) {
                EngineReply(text, null)
            }
        }

        private fun verdict(o: JsonObject) = DirtyVerdict(
            verdict = o.text("verdict").lowercase().ifBlank { UNKNOWN },
            dirtyScore = o.number("dirty_score")?.toFloat(),
            cleanScore = o.number("clean_score")?.toFloat(),
            durationMs = o.number("ms")?.toLong(),
            reason = o.text("reason")
        )

        private fun JsonObject.text(key: String): String =
            get(key)?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()

        private fun JsonObject.number(key: String): Double? =
            get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asDouble
    }
}

/** The old app's rule (OCR fragments): no reading found and the meter dirty model says dirty. */
object MeterDirtyRule {
    const val EXCEPTION = "Meter Dirty"

    fun exceptionWhenNotFound(reply: EngineReply): String = if (reply.isDirty) EXCEPTION else ""
}
