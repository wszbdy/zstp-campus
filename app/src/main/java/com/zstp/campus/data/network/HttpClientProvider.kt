package com.zstp.campus.data.network

import okhttp3.CookieJar
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Single shared OkHttpClient for campus HTTP calls. Builders created from [base] reuse its
 * connection pool and dispatcher, so a single pool serves both JW and any future JSON endpoints.
 */
object HttpClientProvider {
    private val base: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .callTimeout(40, TimeUnit.SECONDS)
            .build()
    }

    fun forJw(cookieJar: CookieJar): OkHttpClient = base.newBuilder()
        .cookieJar(cookieJar)
        .followRedirects(true)
        .build()
}
