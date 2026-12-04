package com.sujanix.truereadlink.data.intake

import com.google.gson.JsonParser
import com.sujanix.truereadlink.BuildConfig
import com.sujanix.truereadlink.utils.AppLog as Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Sends readings to the backend's intake API (8 Nov 2026), which puts them on its queue; the
 * backend writes DynamoDB / Aurora. The phone no longer writes readings to DynamoDB itself.
 *
 *   POST https://north-intake.true-read.com/sync   good readings
 *   POST https://north-failed.true-read.com/sync   readings the app's own validator refuses
 *   Content-Type: application/json, X-API-KEY: <key>, body {"records":[...]}
 *   success: 2xx with {"SendMessageResponse":{...,"SendMessageResult":{"MessageId":"..."}}}
 *   failure: {"message":"Internal Server Error"}
 *
 * The key comes from BuildConfig (local.properties, never in git) and is never logged.
 */
@Singleton
/* open: unit tests replace post() with a fake (IntakeSyncTest). */
open class IntakeApi @Inject constructor() {

    sealed class Result {
        /** Accepted: the backend queued it. [messageId] is the queue's id for this request. */
        data class Ok(val messageId: String) : Result()
        /** No network, timeout, HTTP 5xx / 429 / 408: try again later; the reading stays waiting. */
        data class Retry(val reason: String) : Result()
        /** Key refused (401 / 403) or not configured: stop; the failed URL would refuse it too. */
        data class AuthProblem(val reason: String) : Result()
        /** Another 4xx: the API refused this body; a retry cannot fix it. */
        data class Rejected(val reason: String) : Result()
    }

    val isConfigured: Boolean get() = BuildConfig.INTAKE_API_KEY.isNotBlank()

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .callTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    open suspend fun post(url: String, body: String): Result = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext Result.AuthProblem("API key is not configured in this build")
        val request = Request.Builder()
            .url(url)
            .header("Content-Type", JSON_TYPE)
            .header("X-API-KEY", BuildConfig.INTAKE_API_KEY)
            .post(body.toRequestBody(JSON_TYPE.toMediaType()))
            .build()
        try {
            client.newCall(request).execute().use { response ->
                classify(response.code, response.body?.string().orEmpty())
            }
        } catch (e: IOException) {
            Result.Retry("io: ${e.javaClass.simpleName}: ${e.message}")
        } catch (e: Exception) {
            Log.w(TAG, "Unexpected error posting to $url", e)
            Result.Retry("${e.javaClass.simpleName}: ${e.message}")
        }
    }

    companion object {
        private const val TAG = "IntakeApi"
        const val INTAKE_URL = "https://north-intake.true-read.com/sync"
        const val FAILED_URL = "https://north-failed.true-read.com/sync"
        private const val JSON_TYPE = "application/json"

        /** Fixed action per HTTP answer. A 2xx without the queue's answer is not trusted as sent. */
        fun classify(code: Int, body: String): Result {
            val shortBody = body.take(300)
            return when {
                code in 200..299 -> messageId(body)?.let { Result.Ok(it) }
                    ?: Result.Retry("HTTP $code without SendMessageResponse: $shortBody")
                code == 401 || code == 403 -> Result.AuthProblem("HTTP $code: $shortBody")
                code == 408 || code == 429 || code >= 500 -> Result.Retry("HTTP $code: $shortBody")
                else -> Result.Rejected("HTTP $code: $shortBody")
            }
        }

        /**
         * SendMessageResponse.SendMessageResult.MessageId, or null when the body is not that.
         * The API answers in the queue's XML (seen 8 Nov 2026:
         * `<SendMessageResponse ...><SendMessageResult><MessageId>8c33…</MessageId>...`); the JSON
         * form the backend described is accepted too.
         */
        fun messageId(body: String): String? {
            if (!body.contains("SendMessageResponse")) return null
            val fromJson = runCatching {
                JsonParser.parseString(body).asJsonObject
                    .getAsJsonObject("SendMessageResponse")
                    .getAsJsonObject("SendMessageResult")
                    .get("MessageId").asString
            }.getOrNull()
            val id = fromJson ?: XML_MESSAGE_ID.find(body)?.groupValues?.get(1)
            return id?.trim()?.takeIf { it.isNotBlank() }
        }

        private val XML_MESSAGE_ID = Regex("""<SendMessageResult>.*?<MessageId>([^<]+)</MessageId>""", RegexOption.DOT_MATCHES_ALL)
    }
}
