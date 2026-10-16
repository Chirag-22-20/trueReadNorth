package com.sujanix.truereadlink.data.remote.response

/**
 * A data class representing the response for a spoof detection check.
 *
 * @property fake Indicates whether the detected image is considered fake.
 * @property file The filename or path of the image that was checked.
 * @property real Indicates whether the detected image is considered real.
 */
data class SpoofResponse(
    val fake: Boolean,
    val `file`: String,
    val real: String
)
