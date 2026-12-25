package com.cyj4215.libretvmobile.data.direct

import com.cyj4215.libretvmobile.data.api.ApiResult
import com.cyj4215.libretvmobile.data.api.SearchFailure
import com.cyj4215.libretvmobile.data.api.SearchItem
import com.cyj4215.libretvmobile.data.api.SearchResult
import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.api.VideoDetail
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

interface DirectCms {
    suspend fun search(keyword: String, sources: List<SourceConfig>): ApiResult<SearchResult>
    suspend fun detail(vodId: String, source: SourceConfig): ApiResult<VideoDetail>
    suspend fun test(source: SourceConfig): ApiResult<Unit>
    suspend fun fetchSourceList(url: String): ApiResult<DirectSourceList>
}

/**
 * Apple CMS 直连 HTTP 客户端。
 *
 * 调用方必须传入没有 CookieJar、也没有认证或注入 Cookie 拦截器的 [OkHttpClient]：本类请求只带
 * `User-Agent` 与 `Accept` 头，不发送 Cookie；若传入带 CookieJar 的客户端，OkHttp 会自动附带已存
 * Cookie，造成会话泄漏。当前 AppContainer 传入的客户端满足该要求。
 */
class DirectCmsClient(
    baseClient: OkHttpClient = OkHttpClient(),
    private val requestTimeoutMs: Long = 8_000L,
    private val sourceDeadlineMs: Long = 10_000L,
    maxPages: Int = DEFAULT_MAX_PAGES,
    private val maxConcurrentSources: Int = DEFAULT_MAX_CONCURRENT_SOURCES,
) : DirectCms {
    private val effectiveMaxPages: Int = maxPages.coerceAtLeast(1)

    private val client: OkHttpClient = baseClient.newBuilder()
        .connectTimeout(REQUEST_CONNECT_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .readTimeout(REQUEST_READ_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .build()

    override suspend fun search(keyword: String, sources: List<SourceConfig>): ApiResult<SearchResult> =
        withContext(Dispatchers.IO) {
            val targets = sources.filter { it.enabled }
            if (targets.isEmpty()) return@withContext ApiResult.Success(SearchResult(emptyList(), 0))
            val trimmedKeyword = keyword.trim()
            val semaphore = Semaphore(maxConcurrentSources)
            val outcomes = coroutineScope {
                targets.map { source ->
                    async { semaphore.withPermit { searchSource(trimmedKeyword, source) } }
                }.awaitAll()
            }
            val failures = outcomes.mapNotNull { it.failure }
            ApiResult.Success(
                SearchResult(
                    items = outcomes.flatMap { it.items },
                    failedSources = failures.size,
                    failures = failures,
                ),
            )
        }

    override suspend fun detail(vodId: String, source: SourceConfig): ApiResult<VideoDetail> =
        withContext(Dispatchers.IO) {
            if (!ID_PATTERN.matches(vodId)) return@withContext ApiResult.ParseFailure("无效的视频ID")
            val base = baseUrl(source.url) ?: return@withContext ApiResult.ParseFailure("无效的源地址")
            var firstFailure: ApiResult<VideoDetail> = ApiResult.ParseFailure("未找到播放资源")
            val detailResponse = fetchText(apiUrl(base, "ac" to "videolist", "ids" to vodId), DETAIL_TIMEOUT_MS)
            when (detailResponse) {
                is DirectResponse.Ok -> {
                    try {
                        val detail = CmsParser.parseDetail(CmsParser.parseJson(detailResponse.body), source)
                        if (detail.episodes.isNotEmpty()) return@withContext ApiResult.Success(detail)
                    } catch (error: Exception) {
                        firstFailure = ApiResult.ParseFailure(error.message ?: "获取到的详情内容无效")
                    }
                }
                is DirectResponse.HttpError -> firstFailure =
                    ApiResult.HttpFailure(detailResponse.code, "HTTP ${detailResponse.code}")
                is DirectResponse.NetworkError -> firstFailure = ApiResult.NetworkFailure(detailResponse.message)
                DirectResponse.Timeout -> firstFailure = ApiResult.NetworkFailure("请求超时")
            }
            val detailRoot = (source.detail.ifBlank { originOf(base) }).trimEnd('/')
            val detailPageUrl = "$detailRoot/index.php/vod/detail/id/$vodId.html".toHttpUrlOrNull()
            if (detailPageUrl != null) {
                when (val page = fetchText(detailPageUrl, DETAIL_TIMEOUT_MS, accept = "text/html,application/xhtml+xml")) {
                    is DirectResponse.Ok -> {
                        val detail = CmsParser.parseDetailPageHtml(page.body, source)
                        if (detail.episodes.isNotEmpty()) return@withContext ApiResult.Success(detail)
                    }
                    is DirectResponse.HttpError -> if (firstFailure is ApiResult.ParseFailure) {
                        firstFailure = ApiResult.HttpFailure(page.code, "HTTP ${page.code}")
                    }
                    is DirectResponse.NetworkError -> if (firstFailure is ApiResult.ParseFailure) {
                        firstFailure = ApiResult.NetworkFailure(page.message)
                    }
                    DirectResponse.Timeout -> if (firstFailure is ApiResult.ParseFailure) {
                        firstFailure = ApiResult.NetworkFailure("请求超时")
                    }
                }
            }
            if (firstFailure is ApiResult.ParseFailure) {
                ApiResult.ParseFailure("未找到播放资源")
            } else {
                firstFailure
            }
        }

    override suspend fun test(source: SourceConfig): ApiResult<Unit> = withContext(Dispatchers.IO) {
        val base = baseUrl(source.url) ?: return@withContext ApiResult.ParseFailure("无效的源地址")
        when (val response = fetchText(apiUrl(base, "ac" to "videolist", "wd" to "test"), TEST_TIMEOUT_MS)) {
            is DirectResponse.Ok -> try {
                CmsParser.parseSearchList(CmsParser.parseJson(response.body), source)
                ApiResult.Success(Unit)
            } catch (error: Exception) {
                ApiResult.ParseFailure(error.message ?: "API返回的数据格式无效")
            }
            is DirectResponse.HttpError -> ApiResult.HttpFailure(response.code, "HTTP ${response.code}")
            is DirectResponse.NetworkError -> ApiResult.NetworkFailure(response.message)
            DirectResponse.Timeout -> ApiResult.NetworkFailure("请求超时")
        }
    }

    override suspend fun fetchSourceList(url: String): ApiResult<DirectSourceList> = withContext(Dispatchers.IO) {
        val normalized = DirectSubscription.normalizeUrl(url)
        val target = normalized.toHttpUrlOrNull()?.takeIf { it.scheme == "http" || it.scheme == "https" }
            ?: return@withContext ApiResult.ParseFailure("无效的订阅地址")
        when (val response = fetchText(target, LIST_TIMEOUT_MS)) {
            is DirectResponse.Ok -> try {
                ApiResult.Success(DirectSourceListParser.parse(response.body))
            } catch (error: IllegalArgumentException) {
                ApiResult.ParseFailure(parserErrorMessage(error))
            } catch (error: Exception) {
                ApiResult.ParseFailure(error.message ?: "订阅内容格式不正确")
            }
            is DirectResponse.HttpError -> ApiResult.HttpFailure(response.code, "订阅地址返回 HTTP ${response.code}")
            is DirectResponse.NetworkError -> ApiResult.NetworkFailure(response.message)
            DirectResponse.Timeout -> ApiResult.NetworkFailure("请求超时")
        }
    }

    /** 不透传底层 JSONException 消息（可能含原始输入片段/token）。 */
    private fun parserErrorMessage(error: IllegalArgumentException): String {
        val message = error.message.orEmpty()
        if (message.startsWith(INVALID_JSON_PREFIX)) return "$INVALID_JSON_PREFIX（格式错误）"
        return message.ifBlank { "订阅内容格式不正确" }
    }

    private suspend fun searchSource(keyword: String, source: SourceConfig): SourceOutcome {
        try {
            val base = baseUrl(source.url) ?: return failureFor(source, "无效的源地址")
            return withTimeoutOrNull(sourceDeadlineMs) {
                runSearch(keyword, base, source)
            } ?: failureFor(source, "请求超时（>${sourceDeadlineMs / 1000}s）", timedOut = true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            return failureFor(source, e.message ?: "请求失败")
        }
    }

    private suspend fun runSearch(keyword: String, base: HttpUrl, source: SourceConfig): SourceOutcome {
        val first = fetchText(apiUrl(base, "ac" to "videolist", "wd" to keyword, "pg" to "1"), requestTimeoutMs)
        val firstResource = when (first) {
            is DirectResponse.Ok -> first
            is DirectResponse.HttpError -> return failureFor(source, "HTTP ${first.code}")
            is DirectResponse.NetworkError -> return failureFor(source, first.message)
            DirectResponse.Timeout -> return failureFor(source, "请求超时", timedOut = true)
        }
        val firstData = try {
            CmsParser.parseJson(firstResource.body)
        } catch (error: Exception) {
            return failureFor(source, error.message ?: "API返回的数据格式无效")
        }
        val firstItems = try {
            CmsParser.parseSearchList(firstData, source)
        } catch (error: Exception) {
            return failureFor(source, error.message ?: "API返回的数据格式无效")
        }
        val pages = CmsParser.pageCount(firstData).coerceIn(1, effectiveMaxPages)
        val items = firstItems.toMutableList()
        if (pages > 1) {
            val extra = coroutineScope {
                (2..pages).map { page ->
                    async {
                        val response = fetchText(
                            apiUrl(base, "ac" to "videolist", "wd" to keyword, "pg" to page.toString()),
                            requestTimeoutMs,
                        )
                        val body = (response as? DirectResponse.Ok)?.body ?: return@async emptyList()
                        runCatching {
                            CmsParser.parseSearchList(CmsParser.parseJson(body), source)
                        }.getOrDefault(emptyList())
                    }
                }.awaitAll()
            }
            extra.forEach { items += it }
        }
        return SourceOutcome(items = CmsParser.filterRelevantResults(items, keyword))
    }

    private suspend fun fetchText(
        url: HttpUrl,
        timeoutMs: Long,
        accept: String = "application/json",
    ): DirectResponse {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", CMS_USER_AGENT)
            .header("Accept", accept)
            .get()
            .build()
        val raw = withTimeoutOrNull(timeoutMs) { awaitCall(request) } ?: return DirectResponse.Timeout
        return when (raw) {
            is RawResponse.Success -> if (raw.code in 200..299) {
                DirectResponse.Ok(raw.body)
            } else {
                DirectResponse.HttpError(raw.code)
            }
            is RawResponse.Failure -> DirectResponse.NetworkError(raw.error.message ?: "网络请求失败")
        }
    }

    private suspend fun awaitCall(request: Request): RawResponse = suspendCancellableCoroutine { continuation ->
        val call = client.newCall(request)
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (continuation.isActive) continuation.resume(RawResponse.Failure(e))
            }

            override fun onResponse(call: Call, response: Response) {
                val raw = try {
                    response.use { res ->
                        RawResponse.Success(res.code, res.body.string())
                    }
                } catch (error: IOException) {
                    RawResponse.Failure(error)
                }
                if (continuation.isActive) continuation.resume(raw)
            }
        })
    }

    private fun failureFor(source: SourceConfig, message: String, timedOut: Boolean = false): SourceOutcome =
        SourceOutcome(
            failure = SearchFailure(
                sourceKey = source.key.ifBlank { source.id },
                sourceName = source.name,
                message = message,
                timedOut = timedOut,
            ),
        )

    private fun baseUrl(raw: String): HttpUrl? {
        val trimmed = raw.trim().trimEnd('/')
        if (!trimmed.startsWith("http://", ignoreCase = true) &&
            !trimmed.startsWith("https://", ignoreCase = true)
        ) return null
        return trimmed.toHttpUrlOrNull()
    }

    private fun apiUrl(base: HttpUrl, vararg params: Pair<String, String>): HttpUrl =
        base.newBuilder().apply {
            params.forEach { (name, value) -> addQueryParameter(name, value) }
        }.build()

    private fun originOf(base: HttpUrl): String {
        val defaultPort = if (base.scheme == "https") 443 else 80
        return buildString {
            append(base.scheme).append("://").append(base.host)
            if (base.port != defaultPort) append(':').append(base.port)
        }
    }

    private data class SourceOutcome(
        val items: List<SearchItem> = emptyList(),
        val failure: SearchFailure? = null,
    )

    private sealed interface DirectResponse {
        data class Ok(val body: String) : DirectResponse
        data class HttpError(val code: Int) : DirectResponse
        data class NetworkError(val message: String) : DirectResponse
        data object Timeout : DirectResponse
    }

    private sealed interface RawResponse {
        data class Success(val code: Int, val body: String) : RawResponse
        data class Failure(val error: IOException) : RawResponse
    }

    companion object {
        const val CMS_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36"
        private const val DEFAULT_MAX_PAGES = 5
        private const val DEFAULT_MAX_CONCURRENT_SOURCES = 4
        private const val DETAIL_TIMEOUT_MS = 10_000L
        private const val TEST_TIMEOUT_MS = 6_000L
        private const val LIST_TIMEOUT_MS = 8_000L
        private const val REQUEST_CONNECT_TIMEOUT_MS = 10_000L
        private const val REQUEST_READ_TIMEOUT_MS = 10_000L
        private const val INVALID_JSON_PREFIX = "配置不是有效的 JSON"
        private val ID_PATTERN = Regex("^[\\w-]+$")
    }
}
