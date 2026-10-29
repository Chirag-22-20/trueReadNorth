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
        if (id.isEmpty() || !isConfigured) return@withContext null
        try {
            val item = client.getItem(
                GetItemRequest()
                    .withTableName(TABLE)
                    .withKey(mapOf("discom" to AttributeValue().withS(discom), "consumer_id" to AttributeValue().withS(id)))
            ).item
            statusFrom(item).also { Log.i(TAG, "ConsumerOCRStatus ${if (it == null) "not found" else it}") }
        } catch (e: Exception) {
            Log.w(TAG, "ConsumerOCRStatus lookup failed: ${e.javaClass.simpleName}")
            null
        }
    }

    companion object {
        private const val TAG = "ConsumerOcrStatus"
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
