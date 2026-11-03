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
 * `{"result":"<exactly what processReadingV3 returns>","dirty":{"verdict":"clean|dirty|unknown",
 * "clean_score":0.97,"dirty_score":0.03,"ms":85,"reason":""}}`
 * Built by hand (no reflection), so R8 cannot rename the field names.
 */
internal object ReadingV4 {
    fun json(result: String, dirty: DirtyCheck): String {
        val check = JsonObject().apply {
            addProperty("verdict", dirty.verdict)
            dirty.cleanScore?.takeIf { it.isFinite() }?.let { addProperty("clean_score", it) }
            dirty.dirtyScore?.takeIf { it.isFinite() }?.let { addProperty("dirty_score", it) }
            addProperty("ms", dirty.durationMs)
            addProperty("reason", dirty.reason)
        }
        return JsonObject().apply {
            addProperty("result", result)
            add("dirty", check)
        }.toString()
    }
}
