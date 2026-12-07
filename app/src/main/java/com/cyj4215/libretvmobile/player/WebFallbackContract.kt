package com.cyj4215.libretvmobile.player

import com.cyj4215.libretvmobile.data.api.UrlNormalizer
import okhttp3.HttpUrl.Companion.toHttpUrl

object WebFallbackContract {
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
    ): String {
        require(request.initialIndex in request.channels.indices) { "直播频道索引无效" }
        val channel = request.channels[request.initialIndex]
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
