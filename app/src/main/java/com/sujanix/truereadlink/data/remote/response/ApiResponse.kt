package com.sujanix.truereadlink.data.remote.response

/**
 * A generic wrapper class for API responses, providing a structured way to handle data, status, and messages.
 *
 * @param T The type of the data being wrapped. This allows for different types of responses while maintaining the same structure.
 * @property data The actual data returned by the API. This will be of type [T] and represents the core content of the response.
 * @property message A message associated with the API response. This may contain information about the result of the request, such as error descriptions or success messages.
 * @property status A boolean flag indicating the success or failure of the API request. Typically, `true` means the request was successful, while `false` indicates a failure.
 */
data class ApiResponse<out T>(
    val data: T,
    val message: String,
    val status: Boolean
)
