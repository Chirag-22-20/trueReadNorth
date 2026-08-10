package com.sujanix.truereadlink.data.remote.response

import org.json.JSONObject

/**
 * Represents the response received after attempting to add consumers.
 *
 * @property status Indicates the overall status of the add operation. Typically, it could be values like "success" or "failure".
 * @property message A message providing additional information about the status or any specific details related to the operation.
 * @property failed_consumers A list of consumers for whom the add operation failed, including details on each failure. This is an empty list if no failures occurred.
 * @property version The version of the API or service that produced this response.
 */
data class AddConsumerResponse(
    val status: String,
    val message: String,
    val failed_consumers: List<ErrorConsumer> = emptyList(),
    val version: String
)

/**
 * Represents details about a consumer that failed during the add operation.
 *
 * @property consumer_ac_no The account number of the consumer who failed to be added.
 * @property message A message describing the reason for the failure or error related to this consumer.
 */
data class ErrorConsumer(
    val consumer_ac_no: String,
    val message: String
)

data class LogsRequest(
    val mr_id : String,
    val logs : String
)

data class LogsResponse(
    val status : String
)


