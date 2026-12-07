package com.cyj4215.libretvmobile.data.api

interface LibreTvApiClient {
    val baseUrl: String

    suspend fun status(): ApiResult<AppStatus>
    suspend fun login(password: String): ApiResult<AppStatus>
    suspend fun search(keyword: String, sources: List<SourceConfig>): ApiResult<SearchResult>
    suspend fun detail(vodId: String, source: SourceConfig): ApiResult<VideoDetail>
    suspend fun subscriptionSources(url: String): ApiResult<List<SourceConfig>>
    suspend fun subscriptionSourcePayload(url: String): ApiResult<SourceListPayload>
    suspend fun douban(type: String, tag: String, pageStart: Int, pageSize: Int): ApiResult<List<RecommendItem>>
    suspend fun bangumiCalendar(): ApiResult<List<BangumiCalendarDay>>
    suspend fun hotList(id: String): ApiResult<List<RecommendItem>>
    suspend fun livePlaylist(url: String, force: Boolean = false): ApiResult<LivePlaylist>
    suspend fun liveEpg(epgUrl: String, tvgId: String, force: Boolean = false): ApiResult<LiveEpg>
    fun proxyUrl(original: String): String
    fun clearSession()
}
