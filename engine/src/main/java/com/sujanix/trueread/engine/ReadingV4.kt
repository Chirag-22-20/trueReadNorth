package com.sujanix.trueread.engine

import com.google.gson.JsonObject

/** Result of the meter dirty model for one photo (see [MeterDirtyClassifier]). */
internal data class DirtyCheck(
    /** "clean", "dirty" or "unknown" (model missing, not loaded, failed or too slow). */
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

        fun of(result: MeterDirtyClassifier.Result, durationMs: Long) = DirtyCheck(
            verdict = if (result.dirty) DIRTY else CLEAN,
            cleanScore = result.cleanScore,
            dirtyScore = result.dirtyScore,
            durationMs = durationMs
        )

        fun unknown(reason: String, durationMs: Long = 0L) =
            DirtyCheck(UNKNOWN, durationMs = durationMs, reason = reason)
    }
}

/**
 * processReadingV4 contract (Engine versionCode 5), one JSON object:
 * `{"result":"<exactly what processReadingV3 returns>","meter_dirty":true}`
 * meter_dirty is true only when the dirty model says dirty; clean, or no answer from the model
 * (missing, failed, too slow), is false. Scores, time and reason go to the METER_DIRTY log.
 * Built by hand (no reflection), so R8 cannot rename the field names.
 */
internal object ReadingV4 {
    fun json(result: String, dirty: DirtyCheck): String =
        JsonObject().apply {
            addProperty("result", result)
            addProperty("meter_dirty", dirty.verdict == DirtyCheck.DIRTY)
        }.toString()
}
