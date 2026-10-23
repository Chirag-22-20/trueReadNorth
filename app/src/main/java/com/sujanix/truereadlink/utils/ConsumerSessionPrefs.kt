package com.sujanix.truereadlink.utils

import android.content.Context
import android.util.Log

/**
 * The reading screens and the summary share per-consumer choices through "app_prefs":
 * meter_kva / meter_kva_cal (KVA or KVANOT), meter_pf (PF or PFNOT), meter_kvah (KVAH or
 * KVAHNOT), meter_type and KWH_Reading.
 *
 * They must belong to one consumer. The old Fragment screens cleared them after every submit
 * and when MD/PF opened; the Compose screens lost that, so a "not available" / analog choice
 * (e.g. KVANOT) stayed on and the next consumers' readings were treated as CALCULATED (KW was
 * divided by PF) even on digital meters with nothing chosen.
 */
object ConsumerSessionPrefs {
    private const val PREFS = "app_prefs"
    private const val KEY_CONSUMER = "session_consumer_no"
    private val CONSUMER_KEYS = listOf(
        "meter_kva", "meter_kva_cal", "meter_pf", "meter_kvah", "meter_type", "KWH_Reading"
    )

    /**
     * Called when the billing app opens a consumer. A different consumer starts clean; the same
     * consumer (reopened before submitting) keeps its choices.
     */
    fun begin(context: Context, consumerNo: String) {
        if (consumerNo.isBlank()) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val previous = prefs.getString(KEY_CONSUMER, null)
        if (previous == consumerNo) return
        clearChoices(context, reason = "new consumer (previous=$previous)")
        prefs.edit().putString(KEY_CONSUMER, consumerNo).apply()
    }

    /** Called after the consumer's summary is saved. */
    fun finish(context: Context, consumerNo: String) {
        clearChoices(context, reason = "summary saved for $consumerNo")
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_CONSUMER).apply()
    }

    private fun clearChoices(context: Context, reason: String) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val editor = prefs.edit()
        CONSUMER_KEYS.forEach { editor.remove(it) }
        editor.commit() // read synchronously by the screens that open next
        Log.i("ConsumerSession", "Cleared per-consumer choices: $reason")
    }
}
