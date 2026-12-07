package com.cyj4215.libretvmobile.player

import androidx.media3.datasource.DataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class SessionCookieInterceptor(
    serverOrigin: String,
    private val cookieProvider: () -> String?,
) : Interceptor {
    private val origin: HttpUrl = serverOrigin.toHttpUrl()

    override fun intercept(chain: Interceptor.Chain): Response {
        val cookie = cookieProvider()?.takeIf(String::isNotBlank)
        val request = if (cookie != null && isSameOrigin(chain.request().url, origin)) {
            chain.request().newBuilder()
                .header("Cookie", cookie)
                .build()
        } else {
            chain.request()
        }
        return chain.proceed(request)
    }

    private fun isSameOrigin(url: HttpUrl, origin: HttpUrl): Boolean =
        url.scheme == origin.scheme &&
            url.host.equals(origin.host, ignoreCase = true) &&
            url.port == origin.port
}

object PlaybackHttp {
    fun createClient(
        serverOrigin: String,
        cookieProvider: () -> String?,
    ): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(SessionCookieInterceptor(serverOrigin, cookieProvider))
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .callTimeout(45, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    fun dataSourceFactory(client: OkHttpClient): DataSource.Factory =
        OkHttpDataSource.Factory(client)
            .setUserAgent("LibreTV-Mobile/0.1")

    fun proxyUrl(serverBaseUrl: String, originalUrl: String): String {
        val encoded = URLEncoder.encode(originalUrl, Charsets.UTF_8.name())
        return "${serverBaseUrl.trimEnd('/')}/api/proxy?url=$encoded"
    }
}
