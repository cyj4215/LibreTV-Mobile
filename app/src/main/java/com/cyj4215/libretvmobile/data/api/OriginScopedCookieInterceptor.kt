package com.cyj4215.libretvmobile.data.api

import okhttp3.Interceptor
import okhttp3.Response

/**
 * Runs as an OkHttp network interceptor so it sees every redirect hop.
 * The session cookie is applied only when the actual request URL is the
 * configured LibreTV origin; cross-origin redirect copies are stripped.
 */
class OriginScopedCookieInterceptor(
    private val serverOrigin: String,
    private val cookieProvider: () -> String?,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val builder = request.newBuilder()
        if (UrlNormalizer.isSameOrigin(request.url.toString(), serverOrigin)) {
            val cookie = cookieProvider()?.takeIf(String::isNotBlank)
            if (cookie == null) builder.removeHeader("Cookie") else builder.header("Cookie", cookie)
        } else {
            builder.removeHeader("Cookie")
        }
        return chain.proceed(builder.build())
    }
}
