package com.cyj4215.libretvmobile.player

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

class HttpMediaProbe(
    private val client: OkHttpClient,
) {
    suspend fun probe(url: String, fallbackKind: MediaKind): MediaRoute = withContext(Dispatchers.IO) {
        try {
            val response = client.newCall(
                Request.Builder()
                    .url(url)
                    .header("Range", "bytes=0-1023")
                    .build(),
            ).execute()
            response.use {
                if (!it.isSuccessful) {
                    return@withContext MediaRoute(url, fallbackKind)
                }
                val prefix = it.peekBody(PROBE_BYTES).string()
                if (prefix.startsWith("#EXTM3U")) {
                    return@withContext MediaRoute(url, MediaKind.HLS, "application/vnd.apple.mpegurl")
                }
                val type = it.header("Content-Type")
                if (isUsefulType(type)) {
                    MediaSourceRouter.route(url, type)
                } else {
                    MediaRoute(url, fallbackKind)
                }
            }
        } catch (_: Throwable) {
            MediaRoute(url, fallbackKind)
        }
    }

    private fun isUsefulType(type: String?): Boolean {
        if (type.isNullOrBlank()) return false
        val lower = type.lowercase()
        return !lower.startsWith("text/html") &&
            !lower.startsWith("application/json") &&
            !lower.startsWith("application/xhtml")
    }

    private companion object {
        const val PROBE_BYTES = 1024L
    }
}
