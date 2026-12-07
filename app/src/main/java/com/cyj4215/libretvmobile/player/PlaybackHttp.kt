package com.cyj4215.libretvmobile.player

import androidx.media3.datasource.DataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import com.cyj4215.libretvmobile.data.api.OriginScopedCookieInterceptor
import okhttp3.OkHttpClient
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

object PlaybackHttp {
    fun createClient(
        serverOrigin: String,
        cookieProvider: () -> String?,
    ): OkHttpClient = OkHttpClient.Builder()
        .addNetworkInterceptor(OriginScopedCookieInterceptor(serverOrigin, cookieProvider))
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(false)
        .build()

    fun createLiveClient(
        serverOrigin: String,
        cookieProvider: () -> String?,
    ): OkHttpClient = OkHttpClient.Builder()
        .addNetworkInterceptor(OriginScopedCookieInterceptor(serverOrigin, cookieProvider))
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(false)
        .build()

    fun dataSourceFactory(client: OkHttpClient): DataSource.Factory =
        OkHttpDataSource.Factory(client)
            .setUserAgent("LibreTV-Mobile/0.1")

    fun liveDataSourceFactory(client: OkHttpClient): DataSource.Factory =
        OkHttpDataSource.Factory(client)
            .setUserAgent("LibreTV-Mobile/0.1-live")

    fun proxyUrl(serverBaseUrl: String, originalUrl: String): String {
        val encoded = URLEncoder.encode(originalUrl, Charsets.UTF_8.name())
        return "${serverBaseUrl.trimEnd('/')}/api/proxy?url=$encoded"
    }

    fun liveProxyUrl(serverBaseUrl: String, originalUrl: String): String {
        val encoded = URLEncoder.encode(originalUrl, Charsets.UTF_8.name())
        return "${serverBaseUrl.trimEnd('/')}/api/live/stream?url=$encoded"
    }
}
