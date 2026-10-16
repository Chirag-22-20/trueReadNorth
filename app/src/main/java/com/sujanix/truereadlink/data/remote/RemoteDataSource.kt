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
 * RemoteDataSource is responsible for providing the base URL for network requests.
 * This class uses dependency injection to manage its lifecycle and dependencies.
 *
 * @constructor Injects dependencies for this class.
 */
class RemoteDataSource @Inject constructor() {

    companion object {
        /**
         * The base URL for the production server.
         */
        private const val BASE_URL = "https://main.true-read.com/" //  Live One
//        private const val BASE_URL = "http://192.168.0.76:8000/" //  Local Test

//        private const val BASE_URL = "https://prod.true-read.com/" //  Older Server IP

//        private const val BASE_URL = "https://trueread.xyz/" //  Server IP
//        private const val BASE_URL = "https://m3k5rtcrd9.execute-api.us-east-1.amazonaws.com/prod/" //  Server IP
//        private const val BASE_URL = "http://192.168.0.167:8000/" //  TEST URL
//        private const val BASE_URL = "https://payzark.com/"
    }

    fun<Api> buildApi(
        api: Class<Api>
    ): Api{
        return Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(
                OkHttpClient.Builder().also { client->
                    val logging = HttpLoggingInterceptor()
                        .setLevel(HttpLoggingInterceptor.Level.BODY)
                    client.addInterceptor(logging)
                    client.connectTimeout(3, TimeUnit.MINUTES)
                    client.writeTimeout(3, TimeUnit.MINUTES)
                    client.readTimeout(3, TimeUnit.MINUTES)
                }.build()
            )
            .addConverterFactory(GsonConverterFactory.create(
                GsonBuilder()
                    .setDateFormat("yyyy-MM-dd HH:mm:ss")
                    .serializeNulls()
                    .create()
        ))
            .build()
            .create(api)
    }
}