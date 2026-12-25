package com.cyj4215.libretvmobile.data.api

enum class SourceOrigin {
    SERVER_DEFAULT,
    SERVER_SUBSCRIPTION,
    MANUAL,
    DIRECT,
}

data class SubscriptionConfig(
    val url: String,
    val name: String = "",
)

data class SourceConfig(
    val id: String,
    val key: String = "",
    val name: String,
    val url: String,
    val detail: String = "",
    val isAdult: Boolean = false,
    val enabled: Boolean = true,
    val origins: Set<SourceOrigin> = setOf(SourceOrigin.MANUAL),
    val sortOrder: Int = 0,
    val subscriptionUrl: String = "",
)

data class AppStatus(
    val passwordRequired: Boolean,
    val verified: Boolean,
    val version: String,
    val defaultSources: List<SourceConfig>,
    val defaultSubscriptions: List<SubscriptionConfig>,
    val defaultLiveSources: List<LiveSourceConfig> = emptyList(),
    val defaultRecommendSource: RecommendSource? = null,
    val defaultImageMode: ImageMode? = null,
)

data class SearchItem(
    val sourceKey: String,
    val sourceName: String,
    val sourceUrl: String,
    val vodId: String,
    val name: String,
    val pic: String,
    val typeName: String,
    val year: String,
    val area: String,
    val remarks: String,
)

data class VideoInfo(
    val title: String,
    val cover: String,
    val description: String,
    val remarks: String,
    val year: String,
    val area: String,
    val actor: String,
)

data class VideoDetail(
    val episodes: List<String>,
    val info: VideoInfo,
)

data class SearchFailure(
    val sourceKey: String = "",
    val sourceName: String,
    val message: String = "",
    val timedOut: Boolean = false,
)

data class SearchResult(
    val items: List<SearchItem>,
    val failedSources: Int,
    val failures: List<SearchFailure> = emptyList(),
)
