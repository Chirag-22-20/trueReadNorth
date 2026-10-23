package com.sujanix.truereadlink.data.remote

import com.google.gson.GsonBuilder
import com.sujanix.truereadlink.BuildConfig
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/**
 * Builds Retrofit APIs on one shared OkHttp client (one connection pool, one thread pool).
 *
 * - Request/response bodies are logged in debug builds only. Release builds used to log every
 *   body (reader IDs, consumer data, tokens) to logcat.
 * - Timeouts were 3 minutes each; a dead network now fails in ~20 s so the UI and the sync
 *   worker can react, while uploads still get 90 s to stream.
 */
class RemoteDataSource @Inject constructor() {

    fun <Api> buildApi(api: Class<Api>): Api = retrofit.create(api)

    companion object {
        private val client: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(90, TimeUnit.SECONDS)
                .writeTimeout(90, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .apply {
                    if (BuildConfig.DEBUG) {
                        addInterceptor(HttpLoggingInterceptor().setLevel(HttpLoggingInterceptor.Level.BODY))
                    }
                }
                .build()
        }

        private val retrofit: Retrofit by lazy {
            Retrofit.Builder()
                .baseUrl(BuildConfig.BASE_URL)
                .client(client)
                .addConverterFactory(
                    GsonConverterFactory.create(
                        GsonBuilder()
                            .setDateFormat("yyyy-MM-dd HH:mm:ss")
                            .serializeNulls()
                            .create()
                    )
                )
                .build()
        }
    }
}
