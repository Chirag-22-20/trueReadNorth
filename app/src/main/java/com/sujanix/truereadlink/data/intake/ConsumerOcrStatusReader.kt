package com.sujanix.truereadlink.data.intake

import com.google.gson.JsonParser
import com.google.gson.JsonPrimitive
import com.sujanix.truereadlink.utils.AppLog as Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.math.BigDecimal
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The only source of the previous kWh status (no local lookup since 2 Dec 2026):
 * GET consumer-ocr-status?discom=..&consumer_id=.. on the backend's API (it reads the
 * ConsumerOCRStatus table for us; the app does not call DynamoDB for this).
 *
 * Answer: {"success": true, "found": true|false, "discom": .., "consumer_id": .., "reading_ocr_status": 0|1}
 * reading_ocr_status 1 = Passed, 0 = Failed, read even when found is false. No status, no
 * internet, a late answer (timeout) or any error = null, which the caller turns into Passed.
 */
@Singleton
/* open: unit tests replace kwhStatus() / get() with fakes. */
open class ConsumerOcrStatusReader @Inject constructor() {

    /** HTTP code and body of one call. */
    data class Reply(val code: Int, val body: String)

    private val client by lazy {
        OkHttpClient.Builder()
            // The Status screen waits for this, so fail fast (same limits as the DynamoDB call had).
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .callTimeout(10, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }

    /** "Passed" / "Failed" from the API, or null when the consumer is not there or the call fails. */
    open suspend fun kwhStatus(consumerNo: String, discom: String = DISCOM_NORTH): String? = withContext(Dispatchers.IO) {
        val id = consumerNo.trim()
        if (id.isEmpty()) {
            Log.i(PREV_TAG, "API skipped: consumer number is empty")
            return@withContext null
        }
        Log.i(PREV_TAG, "API GET consumer-ocr-status discom=$discom consumer_id=$id")
        val reply = try {
            get(url(discom, id))
        } catch (e: Exception) {
            // Offline or timeout ends up here.
            Log.w(TAG, "ConsumerOCRStatus lookup failed: ${e.javaClass.simpleName}")
            Log.w(PREV_TAG, "API call failed (${e.javaClass.simpleName}), e.g. no internet or timeout")
            return@withContext null
        }
        if (reply.code !in 200..299) {
            Log.w(PREV_TAG, "API answered HTTP ${reply.code}: ${reply.body.take(200)}")
            return@withContext null
        }
        val answer = parse(reply.body)
        Log.i(
            PREV_TAG,
            "API HTTP ${reply.code}: success=${answer.success} found=${answer.found} " +
                "reading_ocr_status='${answer.rawStatus ?: "missing"}' (1 = Passed, 0 = Failed)"
        )
        answer.status.also { Log.i(TAG, "ConsumerOCRStatus ${it ?: "not found"}") }
    }

    /** One GET; open so tests can answer without a network. */
    open suspend fun get(url: String): Reply =
        client.newCall(Request.Builder().url(url).get().header("Accept", "application/json").build()).execute().use { r ->
            Reply(r.code, r.body?.string().orEmpty())
        }

    data class Answer(val success: Boolean?, val found: Boolean?, val rawStatus: String?) {
        /**
         * Passed / Failed from reading_ocr_status (1 / 0), also when found is false (asked
         * 2 Dec 2026: the status in the answer is still checked). Null when it is not 1 or 0.
         */
        val status: String?
            get() = statusOf(rawStatus)
    }

    companion object {
        private const val TAG = "ConsumerOcrStatus"
        /** Same tag as the previous-status lookup, so `adb logcat -s PREV_STATUS` shows the whole flow. */
        private const val PREV_TAG = "PREV_STATUS"
        const val TABLE = "ConsumerOCRStatus"
        const val DISCOM_NORTH = "NBPDCL"
        const val STATUS_URL = "https://consumer-prev-status.true-read.com/consumer-ocr-status"

        /** The consumer number is sent exactly as typed (a leading zero is kept), URL-encoded. */
        fun url(discom: String, consumerId: String): String =
            STATUS_URL.toHttpUrl().newBuilder()
                .addQueryParameter("discom", discom)
                .addQueryParameter("consumer_id", consumerId)
                .build().toString()

        /** 1 -> Passed, 0 -> Failed (number or text); anything else -> null. */
        fun statusOf(raw: String?): String? {
            val n = raw?.trim()?.toBigDecimalOrNull() ?: return null
            return when {
                n.compareTo(BigDecimal.ONE) == 0 -> "Passed"
                n.compareTo(BigDecimal.ZERO) == 0 -> "Failed"
                else -> null
            }
        }

        private fun bool(p: JsonPrimitive?): Boolean? =
            p?.let { if (it.isBoolean) it.asBoolean else it.asString.trim().lowercase().toBooleanStrictOrNull() }

        /** Reads the answer; if a value is ever left out (e.g. "discom": ,) the fields we need are still read. */
        fun parse(body: String?): Answer {
            if (body.isNullOrBlank()) return Answer(null, null, null)
            val strict = runCatching {
                val o = JsonParser.parseString(body).asJsonObject
                fun prim(name: String) = o.get(name)?.takeIf { it.isJsonPrimitive }?.asJsonPrimitive
                Answer(bool(prim("success")), bool(prim("found")), prim("reading_ocr_status")?.asString)
            }.getOrNull()
            if (strict != null) return strict
            fun flag(name: String) =
                Regex("\"$name\"\\s*:\\s*\"?(true|false)\"?", RegexOption.IGNORE_CASE).find(body)?.groupValues?.get(1)?.lowercase()?.toBoolean()
            val raw = Regex("\"reading_ocr_status\"\\s*:\\s*\"?(-?[0-9.]+)\"?").find(body)?.groupValues?.get(1)
            return Answer(flag("success"), flag("found"), raw)
        }
    }
}
