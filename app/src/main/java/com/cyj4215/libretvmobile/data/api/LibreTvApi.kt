package com.cyj4215.libretvmobile.data.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder

class LibreTvApi(
    override val baseUrl: String,
    client: OkHttpClient,
    private val sessionCookieProvider: () -> String?,
    private val sessionCookieWriter: (String?) -> Unit,
) : LibreTvApiClient {
    internal val redirectSafeClient: OkHttpClient = client.newBuilder()
        .addNetworkInterceptor(OriginScopedCookieInterceptor(baseUrl, sessionCookieProvider))
        .followSslRedirects(false)
        .build()
    override suspend fun status(): ApiResult<AppStatus> = executeJson(
        request = requestBuilder("/api/status").get().build(),
        parser = LibreTvJson::parseStatus,
    )

    override suspend fun login(password: String): ApiResult<AppStatus> {
        val body = JSONObject().put("password", password).toString()
        val loginResult = executeJson(
            request = requestBuilder("/api/auth")
                .post(body.toRequestBody(JSON_MEDIA_TYPE))
                .build(),
            parser = { raw ->
                val success = JSONObject(raw).optBoolean("success", false)
                if (!success) throw LibreTvParseException("登录失败")
                raw
            },
        )
        return when (loginResult) {
            is ApiResult.Success -> status()
            is ApiResult.HttpFailure -> loginResult
            is ApiResult.NetworkFailure -> loginResult
            is ApiResult.ParseFailure -> loginResult
        }
    }

    override suspend fun search(
        keyword: String,
        sources: List<SourceConfig>,
    ): ApiResult<SearchResult> {
        val enabledSources = sources.filter(SourceConfig::enabled)
        val payload = JSONObject().apply {
            put("wd", keyword)
            put(
                "sources",
                JSONArray().apply {
                    enabledSources.forEach { put(it.toSearchRequestJson()) }
                },
            )
            put("filterAdult", false)
        }
        return executeJson(
            request = requestBuilder("/api/search")
                .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build(),
            parser = { body -> enrichFailures(LibreTvJson.parseSearch(body), enabledSources) },
        )
    }

    override suspend fun detail(
        vodId: String,
        source: SourceConfig,
    ): ApiResult<VideoDetail> {
        val url = ApiUrl.detail(baseUrl, vodId, source.toRequestJson().toString())
        return executeJson(
            request = requestBuilder(url).get().build(),
            parser = LibreTvJson::parseDetail,
        )
    }

    override suspend fun subscriptionSourcePayload(url: String): ApiResult<SourceListPayload> {
        val requestUrl = ApiUrl.subscriptionSources(baseUrl, url)
        return executeJson(
            request = requestBuilder(requestUrl).get().build(),
            parser = { body ->
                LibreTvJson.parseSourceListPayload(body, SourceOrigin.SERVER_SUBSCRIPTION)
            },
        )
    }

    override suspend fun douban(
        type: String,
        tag: String,
        pageStart: Int,
        pageSize: Int,
    ): ApiResult<List<RecommendItem>> = executeJson(
        request = requestBuilder(ApiUrl.douban(baseUrl, type, tag, pageStart, pageSize)).get().build(),
        parser = DiscoverJson::parseItems,
    )

    override suspend fun hotList(id: String): ApiResult<List<RecommendItem>> = executeJson(
        request = requestBuilder(ApiUrl.hotList(baseUrl, id)).get().build(),
        parser = DiscoverJson::parseItems,
    )

    override suspend fun livePlaylist(url: String, force: Boolean): ApiResult<LivePlaylist> = executeJson(
        request = requestBuilder(ApiUrl.livePlaylist(baseUrl, url, force)).get().build(),
        parser = LiveJson::parsePlaylist,
    )

    override suspend fun liveEpg(
        epgUrl: String,
        tvgId: String,
        force: Boolean,
    ): ApiResult<LiveEpg> = executeJson(
        request = requestBuilder(ApiUrl.liveEpg(baseUrl, epgUrl, tvgId, force)).get().build(),
        parser = LiveJson::parseEpg,
    )

    override fun proxyUrl(original: String): String =
        "$baseUrl/api/proxy?url=${URLEncoder.encode(original, Charsets.UTF_8.name())}"

    override fun clearSession() {
        sessionCookieWriter(null)
    }

    private fun requestBuilder(path: String): Request.Builder =
        requestBuilder(UrlNormalizer.apiUrl(baseUrl, path).toHttpUrl())

    private fun requestBuilder(url: HttpUrl): Request.Builder {
        val builder = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
        sessionCookieProvider()?.takeIf { it.isNotBlank() }?.let {
            builder.header("Cookie", it)
        }
        return builder
    }

    private fun SourceConfig.toRequestJson(): JSONObject = JSONObject().apply {
        if (key.isNotBlank()) put("key", key)
        put("name", name)
        put("url", url)
        if (detail.isNotBlank()) put("detail", detail)
        put("isAdult", isAdult)
    }

    /**
     * 搜索请求：订阅源/手动源可能没有 key；补一个稳定的本地 key，服务端的失败项才能被识别并映射回来源名。
     * key 取规范化 URL 的稳定 id，保证同一源在不同次搜索里得到同一个键。
     */
    private fun SourceConfig.toSearchRequestJson(): JSONObject = toRequestJson().apply {
        put("key", searchKey())
    }

    private fun SourceConfig.searchKey(): String =
        key.ifBlank { id.ifBlank { UrlNormalizer.sourceId(url) } }

    private fun enrichFailures(result: SearchResult, requested: List<SourceConfig>): SearchResult {
        if (result.failures.isEmpty()) return result
        val byRequestKey = requested.associateBy { it.searchKey() }
        val failures = result.failures.map { failure ->
            val source = byRequestKey[failure.sourceKey] ?: return@map failure
            failure.copy(
                sourceKey = source.key,
                sourceName = source.name.ifBlank { failure.sourceName },
            )
        }
        return result.copy(failures = failures, failedSources = failures.size)
    }

    private suspend fun <T> executeJson(
        request: Request,
        parser: (String) -> T,
    ): ApiResult<T> = withContext(Dispatchers.IO) {
        try {
            redirectSafeClient.newCall(request).execute().use { response ->
                captureSessionCookie(response.headers("Set-Cookie"))
                val body = response.body.string()
                if (!response.isSuccessful) {
                    return@withContext ApiResult.HttpFailure(
                        code = response.code,
                        message = errorMessage(response.code, body),
                    )
                }
                try {
                    ApiResult.Success(parser(body))
                } catch (error: Throwable) {
                    ApiResult.ParseFailure(error.message ?: "解析服务端数据失败")
                }
            }
        } catch (error: IOException) {
            ApiResult.NetworkFailure("网络请求失败，请检查服务器地址和网络连接")
        } catch (error: Throwable) {
            ApiResult.NetworkFailure(error.message ?: "网络请求失败")
        }
    }

    private fun captureSessionCookie(headers: List<String>) {
        headers.asSequence()
            .flatMap { it.split(';').asSequence() }
            .map(String::trim)
            .firstOrNull { it.startsWith("ltv_session=", ignoreCase = true) }
            ?.let(sessionCookieWriter)
    }

    private fun errorMessage(code: Int, body: String): String {
        val serverMessage = runCatching {
            JSONObject(body).optString("error").trim()
        }.getOrDefault("")
        if (serverMessage.isNotEmpty()) return serverMessage
        return when (code) {
            401 -> "需要登录"
            429 -> "尝试次数过多，请稍后再试"
            503 -> "服务器未配置访问密码"
            else -> "请求失败 ($code)"
        }
    }

    private object ApiUrl {
        fun detail(baseUrl: String, vodId: String, sourceJson: String): HttpUrl =
            UrlNormalizer.apiUrl(baseUrl, "/api/detail")
                .toHttpUrl()
                .newBuilder()
                .addQueryParameter("id", vodId)
                .addQueryParameter("source", sourceJson)
                .build()

        fun subscriptionSources(baseUrl: String, remoteUrl: String): HttpUrl =
            UrlNormalizer.apiUrl(baseUrl, "/api/source-list")
                .toHttpUrl()
                .newBuilder()
                .addQueryParameter("url", remoteUrl)
                .build()

        fun douban(
            baseUrl: String,
            type: String,
            tag: String,
            pageStart: Int,
            pageSize: Int,
        ): HttpUrl = UrlNormalizer.apiUrl(baseUrl, "/api/douban")
            .toHttpUrl()
            .newBuilder()
            .addQueryParameter("type", type)
            .addQueryParameter("tag", tag)
            .addQueryParameter("pageStart", pageStart.toString())
            .addQueryParameter("pageSize", pageSize.toString())
            .build()

        fun hotList(baseUrl: String, id: String): HttpUrl =
            UrlNormalizer.apiUrl(baseUrl, "/api/hot-list")
                .toHttpUrl()
                .newBuilder()
                .addQueryParameter("id", id)
                .build()

        fun livePlaylist(baseUrl: String, remoteUrl: String, force: Boolean): HttpUrl =
            UrlNormalizer.apiUrl(baseUrl, "/api/live/playlist")
                .toHttpUrl()
                .newBuilder()
                .addQueryParameter("url", remoteUrl)
                .addQueryParameter("force", if (force) "1" else "0")
                .build()

        fun liveEpg(
            baseUrl: String,
            epgUrl: String,
            tvgId: String,
            force: Boolean,
        ): HttpUrl = UrlNormalizer.apiUrl(baseUrl, "/api/live/epg")
            .toHttpUrl()
            .newBuilder()
            .addQueryParameter("url", epgUrl)
            .addQueryParameter("channel", tvgId)
            .addQueryParameter("force", if (force) "1" else "0")
            .build()
    }

    private companion object {
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
