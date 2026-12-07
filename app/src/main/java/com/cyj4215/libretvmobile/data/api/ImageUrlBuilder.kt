package com.cyj4215.libretvmobile.data.api

import okhttp3.HttpUrl.Companion.toHttpUrl

object ImageUrlBuilder {
    fun candidates(
        baseUrl: String,
        rawUrl: String,
        mode: ImageMode,
    ): List<String> {
        val raw = rawUrl.trim()
        if (raw.isEmpty()) return emptyList()
        val proxy = runCatching {
            UrlNormalizer.apiUrl(baseUrl, "/api/proxy")
                .toHttpUrl()
                .newBuilder()
                .addQueryParameter("url", raw)
                .build()
                .toString()
        }.getOrNull()
        val ordered = when (mode) {
            ImageMode.DIRECT -> listOfNotNull(raw, proxy)
            ImageMode.PROXY -> listOfNotNull(proxy, raw)
        }
        return ordered.distinct()
    }
}
