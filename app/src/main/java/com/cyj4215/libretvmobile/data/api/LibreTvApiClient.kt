package com.cyj4215.libretvmobile.data.api

interface LibreTvApiClient {
    val baseUrl: String

    suspend fun status(): ApiResult<AppStatus>
    suspend fun login(password: String): ApiResult<AppStatus>
    suspend fun search(keyword: String, sources: List<SourceConfig>): ApiResult<SearchResult>
    suspend fun detail(vodId: String, source: SourceConfig): ApiResult<VideoDetail>
    suspend fun subscriptionSources(url: String): ApiResult<List<SourceConfig>>
    fun proxyUrl(original: String): String
    fun clearSession()
}
