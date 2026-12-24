package com.cyj4215.libretvmobile.ui.screens.anime

import com.cyj4215.libretvmobile.data.api.AnimeCalendarDay
import com.cyj4215.libretvmobile.data.api.AnimeBrowsePage
import com.cyj4215.libretvmobile.data.api.AnimeDetail
import com.cyj4215.libretvmobile.data.api.AnimeSummary
import com.cyj4215.libretvmobile.data.api.ApiResult
import com.cyj4215.libretvmobile.data.api.SearchItem
import com.cyj4215.libretvmobile.data.api.SearchResult
import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.repository.AnimeRepository
import com.cyj4215.libretvmobile.data.repository.SearchRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
internal fun animeTest(block: suspend TestScope.() -> Unit) = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    Dispatchers.setMain(dispatcher)
    try {
        block()
    } finally {
        Dispatchers.resetMain()
    }
}

internal class FakeAnimeRepository(
    var calendarResult: ApiResult<List<AnimeCalendarDay>> = ApiResult.Success(emptyList()),
    var subjectResult: ApiResult<AnimeDetail> = ApiResult.NetworkFailure("unused"),
    var browseResult: ApiResult<AnimeBrowsePage> = ApiResult.Success(AnimeBrowsePage(emptyList(), 0)),
) : AnimeRepository {
    val calendarForces = mutableListOf<Boolean>()
    val subjectRequests = mutableListOf<Pair<String, Boolean>>()
    val browseCalls = mutableListOf<BrowseCall>()
    var calendarHandler: (suspend (Boolean) -> ApiResult<List<AnimeCalendarDay>>)? = null
    var subjectHandler: (suspend (String, Boolean) -> ApiResult<AnimeDetail>)? = null
    var browseHandler: (suspend (BrowseCall) -> ApiResult<AnimeBrowsePage>)? = null

    override suspend fun calendar(force: Boolean): ApiResult<List<AnimeCalendarDay>> {
        calendarForces += force
        return calendarHandler?.invoke(force) ?: calendarResult
    }

    override suspend fun subject(id: String, force: Boolean): ApiResult<AnimeDetail> {
        subjectRequests += id to force
        return subjectHandler?.invoke(id, force) ?: subjectResult
    }

    override suspend fun browse(
        tag: String?,
        offset: Int,
        limit: Int,
        force: Boolean,
    ): ApiResult<AnimeBrowsePage> {
        val call = BrowseCall(tag = tag, offset = offset, limit = limit, force = force)
        browseCalls += call
        return browseHandler?.invoke(call) ?: browseResult
    }

    data class BrowseCall(
        val tag: String?,
        val offset: Int,
        val limit: Int,
        val force: Boolean,
    )
}

internal class FakeAnimeSearchRepository(
    var hasSources: Boolean = true,
    var sources: List<SourceConfig> = listOf(animeSource("源A", "source_a"), animeSource("源B", "source_b")),
) : SearchRepository {
    val calls = mutableListOf<Pair<String, List<SourceConfig>?>>()
    var handler: (suspend (String, List<SourceConfig>?) -> ApiResult<SearchResult>)? = null
    val results = mutableMapOf<String, ApiResult<SearchResult>>()
    var defaultResult: ApiResult<SearchResult> = ApiResult.Success(SearchResult(emptyList(), 0))

    override suspend fun hasEnabledSources(): Boolean = hasSources

    override suspend fun enabledSources(): List<SourceConfig> = sources

    override suspend fun search(keyword: String, sources: List<SourceConfig>?): ApiResult<SearchResult> {
        calls += keyword to sources
        return handler?.invoke(keyword, sources) ?: results[keyword] ?: defaultResult
    }

    fun queries(): List<String> = calls.map { it.first }
}

internal fun animeSource(name: String, key: String = name): SourceConfig = SourceConfig(
    id = "source_$key",
    key = key,
    name = name,
    url = "https://$key.example.com/api.php/provide/vod",
)

internal fun animeItem(
    title: String,
    source: SourceConfig,
    vodId: String,
    year: String = "2026",
): SearchItem = SearchItem(
    sourceKey = source.key,
    sourceName = source.name,
    sourceUrl = source.url,
    vodId = vodId,
    name = title,
    pic = "",
    typeName = "动画",
    year = year,
    area = "",
    remarks = "",
)

internal fun animeSummary(
    id: String = "1",
    nameCn: String = "中文名",
    name: String = "原名",
    weekday: Int? = null,
    score: String? = null,
    airDate: String = "",
    genres: List<String> = emptyList(),
): AnimeSummary = AnimeSummary(
    id = id,
    nameCn = nameCn,
    name = name,
    weekday = weekday,
    score = score,
    airDate = airDate,
    genres = genres,
)

internal fun animeDetail(
    id: String = "1",
    nameCn: String = "中文名",
    name: String = "原名",
    aliases: List<String> = emptyList(),
): AnimeDetail = AnimeDetail(id = id, nameCn = nameCn, name = name, aliases = aliases)
