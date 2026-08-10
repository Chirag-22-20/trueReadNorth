package com.sujanix.truereadlink.data.remote.response

/**
 * A data class representing the response from an analog meter reading API.
 *
 * @property reading The reading value from the analog meter. This is typically a string representing the measurement taken by the meter.
 * @property status The status of the meter reading. This string indicates the condition or result of the reading operation, such as "success" or "error".
 */
data class AnalogMeterResponse(
    val reading: String,
    val status: String
)
