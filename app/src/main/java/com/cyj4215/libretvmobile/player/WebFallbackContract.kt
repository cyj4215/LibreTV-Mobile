package com.cyj4215.libretvmobile.player

import com.cyj4215.libretvmobile.data.api.UrlNormalizer
import okhttp3.HttpUrl.Companion.toHttpUrl

object WebFallbackContract {
    internal const val EXTRA_URL = "web_fallback.url"
    internal const val EXTRA_ORIGIN = "web_fallback.origin"

    fun fallbackUrl(
        serverBaseUrl: String,
        request: PlaybackRequest,
        index: Int,
    ): String = when (request) {
        is PlaybackRequest.Vod -> watchUrl(serverBaseUrl, request, index)
        is PlaybackRequest.Live -> liveUrl(serverBaseUrl, request, index)
    }

    fun serverOrigin(serverBaseUrl: String): String {
        val normalized = UrlNormalizer.normalizeBaseUrl(serverBaseUrl).getOrThrow()
        val url = normalized.toHttpUrl()
        return url.newBuilder()
            .encodedPath("/")
            .query(null)
            .fragment(null)
            .build()
            .toString()
            .trimEnd('/')
    }

    fun isAllowedTarget(serverBaseUrl: String, targetUrl: String): Boolean =
        UrlNormalizer.isSameOrigin(serverBaseUrl, targetUrl)

    fun isSupportedTarget(serverBaseUrl: String, targetUrl: String): Boolean {
        if (!isAllowedTarget(serverBaseUrl, targetUrl)) return false
        val base = UrlNormalizer.normalizeBaseUrl(serverBaseUrl).getOrNull()
            ?.toHttpUrl()
            ?: return false
        val target = runCatching { targetUrl.toHttpUrl() }.getOrNull() ?: return false
        val basePath = base.encodedPath.trimEnd('/')
        return target.encodedPath == "$basePath/watch" || target.encodedPath == "$basePath/live"
    }

    fun watchUrl(
        serverBaseUrl: String,
        request: PlaybackRequest.Vod,
        episodeIndex: Int,
    ): String {
        require(episodeIndex in request.episodes.indices) { "剧集索引无效" }
        return UrlNormalizer.apiUrl(serverBaseUrl, "/watch")
            .toHttpUrl()
            .newBuilder()
            .addQueryParameter("source", request.source.key.ifBlank { request.source.id })
            .addQueryParameter("sourceUrl", request.source.url)
            .addQueryParameter("detail", request.source.detail)
            .addQueryParameter("id", request.vodId)
            .addQueryParameter("index", episodeIndex.toString())
            .addQueryParameter("title", request.title)
            .build()
            .toString()
    }

    fun liveUrl(
        serverBaseUrl: String,
        request: PlaybackRequest.Live,
        channelIndex: Int = request.initialIndex,
    ): String {
        require(channelIndex in request.channels.indices) { "直播频道索引无效" }
        val channel = request.channels[channelIndex]
        return UrlNormalizer.apiUrl(serverBaseUrl, "/live")
            .toHttpUrl()
            .newBuilder()
            .addQueryParameter("url", channel.url)
            .addQueryParameter("name", channel.name)
            .addQueryParameter("group", channel.group)
            .addQueryParameter("tvgId", channel.tvgId)
            .apply {
                channel.epg?.takeIf(String::isNotBlank)?.let {
                    addQueryParameter("epg", it)
                }
            }
            .build()
            .toString()
    }
}
