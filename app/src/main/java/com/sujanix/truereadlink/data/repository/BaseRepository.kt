package com.sujanix.truereadlink.data.repository

import com.sujanix.truereadlink.utils.AppLog as Log
import com.sujanix.truereadlink.data.remote.Resource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import java.io.IOException

/**
 * A base repository class to handle API calls with safe execution and error handling.
 */
abstract class BaseRepository {

    /**
     * Executes a suspend function and wraps the result in a [Resource] type.
     *
     * @param apiCall The suspend function that makes the API call.
     * @return A [Resource] representing the result of the API call.
     */
    protected suspend fun <T> safeApiCall(
        apiCall: suspend () -> T
    ): Resource<T> {
        return withContext(Dispatchers.IO) {
            try {
                // Execute the API call and wrap the result in a Resource.Success
                Resource.Success(apiCall())
            } catch (throwable: CancellationException) {
                throw throwable
            } catch (throwable: Exception) {
                // Log the error message for debugging purposes
                Log.d("ApiCheck", throwable.message.toString())

                // Handle different types of exceptions and return a corresponding Resource.Failure
                when (throwable) {
                    is HttpException -> {
                        Resource.Failure(
                            isNetworkError = false,
                            errorCode = throwable.code(),
                            message = throwable.message(),
                            errorBody = throwable.response()?.errorBody()
                        )
                    }

                    is IOException -> {
                        Resource.Failure(
                            isNetworkError = true,
                            errorCode = null,
                            message = "No Internet, please check your internet connection and try again.",
                            errorBody = null
                        )
                    }

                    else -> {
                        Resource.Failure(
                            isNetworkError = true,
                            errorCode = null,
                            message = throwable.localizedMessage,
                            errorBody = null
                        )
                    }
                }
            }
        }
    }
}
