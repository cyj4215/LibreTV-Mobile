package com.cyj4215.libretvmobile.player

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

enum class MediaKind {
    HLS,
    PROGRESSIVE,
}

data class MediaRoute(
    val uri: String,
    val kind: MediaKind,
    val mimeType: String? = null,
)

object MediaSourceRouter {
    private val progressiveMimeByExtension = mapOf(
        "mp4" to "video/mp4",
        "m4v" to "video/mp4",
        "mov" to "video/quicktime",
        "webm" to "video/webm",
        "ogv" to "video/ogg",
        "ogg" to "video/ogg",
        "ts" to "video/mp2t",
        "flv" to "video/x-flv",
    )

    fun route(url: String, contentType: String? = null): MediaRoute {
        val target = originalTarget(url)
        val extension = extensionOf(target)
        if (extension == "m3u8") {
            return MediaRoute(url, MediaKind.HLS, "application/vnd.apple.mpegurl")
        }
        progressiveMimeByExtension[extension]?.let { mime ->
            return MediaRoute(url, MediaKind.PROGRESSIVE, mime)
        }

        val type = contentType.orEmpty().lowercase()
        if ("mpegurl" in type) {
            return MediaRoute(url, MediaKind.HLS, "application/vnd.apple.mpegurl")
        }
        if (type.startsWith("video/") || "application/octet-stream" in type) {
            return MediaRoute(url, MediaKind.PROGRESSIVE, type.takeIf(String::isNotBlank))
        }
        return MediaRoute(url, MediaKind.PROGRESSIVE, type.takeIf(String::isNotBlank))
    }

    internal fun originalTarget(url: String): String {
        val parsed = url.toHttpUrlOrNull() ?: return url
        val isProxy = parsed.encodedPath.endsWith("/api/proxy") ||
            parsed.encodedPath.endsWith("/api/live/stream")
        if (!isProxy) return url
        return parsed.queryParameter("url") ?: url
    }

    private fun extensionOf(url: String): String {
        val path = url.substringBefore('?').substringBefore('#').lowercase()
        return path.substringAfterLast('/', "").substringAfterLast('.', "")
    }
}
