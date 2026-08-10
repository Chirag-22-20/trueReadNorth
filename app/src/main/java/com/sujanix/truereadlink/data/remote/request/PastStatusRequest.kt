package com.sujanix.truereadlink.data.remote.request

/**
 * Represents a request to fetch past status information for a consumer.
 *
 * @property cons_ac_no Consumer account number for which the past status is requested.
 * @property mrId Optional meter reader ID associated with the request. It may be used to filter or associate the request with a specific meter reader.
 */
data class PastStatusRequest(
    val cons_ac_no: String
)