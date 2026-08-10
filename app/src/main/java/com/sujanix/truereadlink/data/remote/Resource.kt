package com.sujanix.truereadlink.data.remote


import okhttp3.ResponseBody

/**
 * A sealed class representing the state of a network operation or asynchronous task.
 *
 * @param T The type of the data being handled.
 */
sealed class Resource<out T> {

    /**
     * Represents a successful operation with data.
     *
     * @param value The result of the successful operation.
     */
    data class Success<out T>(val value: T) : Resource<T>()

    /**
     * Represents a failed operation with error details.
     *
     * @param isNetworkError Indicates if the error is related to network issues.
     * @param errorCode The HTTP status code or error code, if available.
     * @param message A message describing the error, if available.
     * @param errorBody The body of the error response, if available.
     */
    data class Failure(
        val isNetworkError: Boolean,
        val errorCode: Int?,
        val message: String?,
        val errorBody: ResponseBody?
    ) : Resource<Nothing>()

    /**
     * Represents an ongoing operation.
     */
    object Loading : Resource<Nothing>()
}