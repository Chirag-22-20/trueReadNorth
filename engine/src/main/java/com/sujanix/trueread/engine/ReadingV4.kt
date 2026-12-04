package com.sujanix.trueread.engine

import com.google.gson.JsonArray
import com.google.gson.JsonObject

/**
 * The "re-shoot this photo" verdict for one reading. v5: computed from confidence — the edge
 * pipeline's own gate ([com.sujanix.trueread.engine.edge.MeterReading.dirty]) on the local path,
 * the server's "Dirty" field on the API path. The old TFLite dirty model is gone.
 */
internal data class DirtyCheck(
    /** "clean", "dirty" or "unknown" (no reading, or a server that does not send "Dirty"). */
    val verdict: String,
    val cleanScore: Float? = null,
    val dirtyScore: Float? = null,
    val durationMs: Long = 0L,
    /** Why the verdict is unknown; empty otherwise. */
    val reason: String = ""
) {
    companion object {
        const val CLEAN = "clean"
        const val DIRTY = "dirty"
        const val UNKNOWN = "unknown"

        /** The v5 confidence gate's verdict; [source] (local / api) is kept as the reason for the log. */
        fun gate(dirty: Boolean?, source: String) =
            if (dirty == null) unknown("no_gate_$source")
            else DirtyCheck(if (dirty) DIRTY else CLEAN, reason = source)

        fun unknown(reason: String, durationMs: Long = 0L) =
            DirtyCheck(UNKNOWN, durationMs = durationMs, reason = reason)
    }
}

/**
 * processReadingV4 contract (Engine versionCode 5), one JSON object:
 * `{"result":"<exactly what processReadingV3 returns>","meter_dirty":true}`
 * meter_dirty is true only when the v5 confidence gate says dirty; clean or unknown is false.
 * The verdict source goes to the METER_DIRTY log.
 * Built by hand (no reflection), so R8 cannot rename the field names.
 */
internal object ReadingV4 {
    /**
     * [digits] (asked 7 Nov 2026): the model's confidence for each character of the reading,
     * `"digits":[{"char":"6","confidence":0.9912},...]`, in reading order. Only added when known;
     * "result" and "meter_dirty" are unchanged, and an app that does not read "digits" ignores it.
     */
    fun json(result: String, dirty: DirtyCheck, digits: List<DigitScore> = emptyList()): String =
        JsonObject().apply {
            addProperty("result", result)
            addProperty("meter_dirty", dirty.verdict == DirtyCheck.DIRTY)
            if (digits.isNotEmpty()) {
                add("digits", JsonArray().apply {
                    digits.forEach { d ->
                        add(JsonObject().apply {
                            addProperty("char", d.char.toString())
                            // null for a decimal point the Engine added (MD / PF "056" -> "0.56")
                            addProperty("confidence", d.confidence?.let { Math.round(it * 10_000f) / 10_000.0 })
                        })
                    }
                })
            }
        }.toString()
}
