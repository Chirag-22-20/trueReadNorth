package com.sujanix.truereadlink.data.remote.response

/**
 * A data class representing the response from an API that provides past status information.
 *
 * @property status A string indicating the status of the request. This may provide details such as success, failure, or other status information.
 */
data class PastStatusResponse(
    val status: String
)