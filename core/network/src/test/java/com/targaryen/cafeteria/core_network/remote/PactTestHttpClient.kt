package com.targaryen.cafeteria.core_network.remote

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor

internal fun createPactTestHttpClient(mockBaseUrl: String): HttpClient {
    val mockUrl = mockBaseUrl.toHttpUrl()
    val redirectInterceptor =
        Interceptor { chain ->
            val original = chain.request()
            val redirectedUrl =
                original.url
                    .newBuilder()
                    .scheme(mockUrl.scheme)
                    .host(mockUrl.host)
                    .port(mockUrl.port)
                    .build()
            chain.proceed(original.newBuilder().url(redirectedUrl).build())
        }

    return HttpClient(OkHttp) {
        engine {
            config {
                addInterceptor(redirectInterceptor)
            }
        }
        install(ContentNegotiation) {
            json(
                Json {
                    isLenient = true
                    ignoreUnknownKeys = true
                },
            )
        }
        defaultRequest {
            contentType(ContentType.Application.Json)
        }
    }
}
