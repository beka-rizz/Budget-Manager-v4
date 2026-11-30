package com.example.pocketbudget.data.remote

import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import java.util.concurrent.TimeUnit

object ExchangeRateApiConfig {
    const val BASE_URL = "https://open.er-api.com/"
}

internal val exchangeRateJson = Json {
    ignoreUnknownKeys = true
}

object ExchangeRateClient {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .build()

    val api: ExchangeRateApi = Retrofit.Builder()
        .baseUrl(ExchangeRateApiConfig.BASE_URL)
        .client(httpClient)
        .addConverterFactory(
            exchangeRateJson.asConverterFactory("application/json".toMediaType()),
        )
        .build()
        .create(ExchangeRateApi::class.java)
}
