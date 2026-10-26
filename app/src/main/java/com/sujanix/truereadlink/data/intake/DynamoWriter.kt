package com.sujanix.truereadlink.data.intake

import com.sujanix.truereadlink.utils.AppLog as Log
import com.amazonaws.AmazonClientException
import com.amazonaws.AmazonServiceException
import com.amazonaws.ClientConfiguration
import com.amazonaws.auth.BasicAWSCredentials
import com.amazonaws.internal.StaticCredentialsProvider
import com.amazonaws.regions.Region
import com.amazonaws.regions.Regions
import com.amazonaws.services.dynamodbv2.AmazonDynamoDBClient
import com.amazonaws.services.dynamodbv2.model.AttributeValue
import com.amazonaws.services.dynamodbv2.model.PutItemRequest
import com.sujanix.truereadlink.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The only place that writes to DynamoDB. PutItem replaces an item with the same record_id, so a
 * resend updates the reading instead of adding a second one.
 *
 * Keys come from BuildConfig (local.properties, never in git) and are never logged.
 */
@Singleton
/* open: unit tests replace put() with a fake (IntakeSyncTest). */
open class DynamoWriter @Inject constructor() {

    sealed class Result {
        object Ok : Result()
        /** No network, timeout, throttling, AWS 5xx: try again later; the reading stays waiting. */
        data class Retry(val reason: String) : Result()
        /** Keys refused: keep the reading and retry later; the failed table would be refused too. */
        data class AuthProblem(val reason: String) : Result()
        /** Over the 400 KB item limit. */
        data class TooLarge(val reason: String) : Result()
        /** ValidationException, ResourceNotFound and other errors a retry cannot fix. */
        data class Rejected(val reason: String) : Result()
    }

    val isConfigured: Boolean
        get() = BuildConfig.AWS_DYNAMO_ACCESS_KEY.isNotBlank() && BuildConfig.AWS_DYNAMO_SECRET_KEY.isNotBlank()

    private val client by lazy {
        val region = runCatching { Regions.fromName(BuildConfig.AWS_DYNAMO_REGION) }.getOrDefault(Regions.US_EAST_1)
        Log.i(TAG, "DynamoDB region ${region.getName()}")
        AmazonDynamoDBClient(
            StaticCredentialsProvider(BasicAWSCredentials(BuildConfig.AWS_DYNAMO_ACCESS_KEY, BuildConfig.AWS_DYNAMO_SECRET_KEY)),
            ClientConfiguration().apply {
                connectionTimeout = 15_000
                socketTimeout = 30_000
                maxErrorRetry = 2 // the SDK's own quick retries; longer waits are WorkManager's backoff
            }
        ).apply { setRegion(Region.getRegion(region)) }
    }

    open suspend fun put(table: String, item: Map<String, AttributeValue>): Result = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext Result.AuthProblem("DynamoDB keys are not configured in this build")
        try {
            client.putItem(PutItemRequest().withTableName(table).withItem(item))
            Result.Ok
        } catch (e: AmazonServiceException) {
            classify(e.errorCode, e.statusCode, e.errorMessage ?: e.message.orEmpty())
        } catch (e: AmazonClientException) {
            Result.Retry("client: ${e.message}")
        } catch (e: IOException) {
            Result.Retry("io: ${e.message}")
        }
    }

    companion object {
        private const val TAG = "DynamoWriter"
        const val INTAKE_TABLE_SOUTH = "TrueReadIntakeSouth"
        const val FAILED_TABLE_SOUTH = "TrueReadFailedSouth"

        private val RETRY_CODES = setOf(
            "ProvisionedThroughputExceededException", "ThrottlingException", "RequestLimitExceeded",
            "InternalServerError", "ServiceUnavailable", "TransactionInProgressException",
        )
        private val AUTH_CODES = setOf(
            "AccessDeniedException", "UnrecognizedClientException", "InvalidSignatureException",
            "MissingAuthenticationTokenException", "ExpiredTokenException", "IncompleteSignature",
            "InvalidClientTokenId", "SignatureDoesNotMatch",
        )

        /** Fixed action per AWS error (plan: "Result of a write"). */
        fun classify(errorCode: String?, statusCode: Int, message: String): Result {
            val reason = "$errorCode ($statusCode): $message"
            return when {
                errorCode in RETRY_CODES || statusCode >= 500 -> Result.Retry(reason)
                errorCode in AUTH_CODES || statusCode == 403 -> Result.AuthProblem(reason)
                errorCode == "ValidationException" && message.contains("size", ignoreCase = true) -> Result.TooLarge(reason)
                else -> Result.Rejected(reason)
            }
        }
    }
}
