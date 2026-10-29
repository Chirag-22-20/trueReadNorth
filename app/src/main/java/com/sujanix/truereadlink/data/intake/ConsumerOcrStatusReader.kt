package com.sujanix.truereadlink.data.intake

import com.amazonaws.ClientConfiguration
import com.amazonaws.auth.BasicAWSCredentials
import com.amazonaws.internal.StaticCredentialsProvider
import com.amazonaws.regions.Region
import com.amazonaws.regions.Regions
import com.amazonaws.services.dynamodbv2.AmazonDynamoDBClient
import com.amazonaws.services.dynamodbv2.model.AttributeValue
import com.amazonaws.services.dynamodbv2.model.GetItemRequest
import com.sujanix.truereadlink.BuildConfig
import com.sujanix.truereadlink.utils.AppLog as Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Fallback for the previous kWh status: one GetItem on the ConsumerOCRStatus table
 * (key discom + consumer_id), used only when this phone has no reading for the consumer.
 * Same keys as [DynamoWriter] (local.properties, never in git, never logged).
 */
@Singleton
open class ConsumerOcrStatusReader @Inject constructor() {

    private val isConfigured: Boolean
        get() = BuildConfig.AWS_DYNAMO_ACCESS_KEY.isNotBlank() && BuildConfig.AWS_DYNAMO_SECRET_KEY.isNotBlank()

    private val client by lazy {
        val region = runCatching { Regions.fromName(BuildConfig.AWS_DYNAMO_REGION) }.getOrDefault(Regions.US_EAST_1)
        AmazonDynamoDBClient(
            StaticCredentialsProvider(BasicAWSCredentials(BuildConfig.AWS_DYNAMO_ACCESS_KEY, BuildConfig.AWS_DYNAMO_SECRET_KEY)),
            ClientConfiguration().apply {
                // The Status screen waits for this, so fail fast; no answer = Failed.
                connectionTimeout = 5_000
                socketTimeout = 5_000
                maxErrorRetry = 0
            }
        ).apply { setRegion(Region.getRegion(region)) }
    }

    /** "Passed" / "Failed" from the table, or null when the consumer is not there or the call fails. */
    open suspend fun kwhStatus(consumerNo: String, discom: String = DISCOM_SOUTH): String? = withContext(Dispatchers.IO) {
        val id = consumerNo.trim()
        if (id.isEmpty()) {
            Log.i(PREV_TAG, "DynamoDB skipped: consumer number is empty")
            return@withContext null
        }
        if (!isConfigured) {
            Log.w(PREV_TAG, "DynamoDB skipped: AWS keys not set in this build")
            return@withContext null
        }
        try {
            Log.i(PREV_TAG, "DynamoDB GetItem $TABLE discom=$discom consumer_id=$id")
            val item = client.getItem(
                GetItemRequest()
                    .withTableName(TABLE)
                    .withKey(mapOf("discom" to AttributeValue().withS(discom), "consumer_id" to AttributeValue().withS(id)))
            ).item
            if (item.isNullOrEmpty()) {
                Log.i(PREV_TAG, "DynamoDB: no row for consumer_id=$id")
            } else {
                val raw = item["reading_ocr_status"]?.let { it.n ?: it.s }
                Log.i(PREV_TAG, "DynamoDB: row found, reading_ocr_status='${raw ?: "missing"}' (1 = Passed, 0 = Failed)")
            }
            statusFrom(item).also { Log.i(TAG, "ConsumerOCRStatus ${if (it == null) "not found" else it}") }
        } catch (e: Exception) {
            // Offline or timeout (5 s) ends up here.
            Log.w(TAG, "ConsumerOCRStatus lookup failed: ${e.javaClass.simpleName}")
            Log.w(PREV_TAG, "DynamoDB call failed (${e.javaClass.simpleName}), e.g. no internet or timeout")
            null
        }
    }

    companion object {
        private const val TAG = "ConsumerOcrStatus"
        /** Same tag as the previous-status lookup, so `adb logcat -s PREV_STATUS` shows the whole flow. */
        private const val PREV_TAG = "PREV_STATUS"
        const val TABLE = "ConsumerOCRStatus"
        const val DISCOM_SOUTH = "SBPDCL"

        /** reading_ocr_status: 1 = Passed, 0 = Failed (stored as a number or a string). No item = null. */
        fun statusFrom(item: Map<String, AttributeValue>?): String? {
            if (item.isNullOrEmpty()) return null
            val v = item["reading_ocr_status"] ?: return null
            return when ((v.n ?: v.s)?.trim()) {
                "1" -> "Passed"
                "0" -> "Failed"
                else -> null
            }
        }
    }
}
