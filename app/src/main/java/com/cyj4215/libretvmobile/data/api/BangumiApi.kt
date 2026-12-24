package com.cyj4215.libretvmobile.data.api

import com.cyj4215.libretvmobile.BuildConfig
import kotlinx.coroutines.CancellationException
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

/** 客户端直连 Bangumi 公开只读资料（日历、条目、类型浏览）；不携带站点 Cookie。 */
interface BangumiApiClient {
    suspend fun calendar(): ApiResult<List<AnimeCalendarDay>>

    suspend fun subject(id: String): ApiResult<AnimeDetail>

    suspend fun searchSubjects(tag: String?, offset: Int, limit: Int): ApiResult<AnimeBrowsePage>
}

class BangumiApi(
    private val client: OkHttpClient,
    baseUrl: String = DEFAULT_BASE_URL,
    private val userAgent: String = defaultUserAgent(),
) : BangumiApiClient {
    private val baseUrl: String = baseUrl.trimEnd('/')

    override suspend fun calendar(): ApiResult<List<AnimeCalendarDay>> = executeJson(
        request = requestBuilder("$baseUrl/calendar").get().build(),
        parser = BangumiJson::parseCalendar,
    )

    override suspend fun subject(id: String): ApiResult<AnimeDetail> {
        if (!BangumiEndpoints.isSubjectId(id)) return ApiResult.ParseFailure("番剧编号无效")
        return executeJson(
            request = requestBuilder("$baseUrl/v0/subjects/$id").get().build(),
            parser = { body -> BangumiJson.parseSubject(id, body) },
        )
    }

    override suspend fun searchSubjects(
        tag: String?,
        offset: Int,
        limit: Int,
    ): ApiResult<AnimeBrowsePage> {
        if (offset < 0) return ApiResult.ParseFailure("分页参数无效")
        val pageSize = limit.coerceIn(1, MAX_BROWSE_LIMIT)
        val url = "$baseUrl/v0/search/subjects".toHttpUrl().newBuilder()
            .addQueryParameter("limit", pageSize.toString())
            .addQueryParameter("offset", offset.toString())
            .build()
        val filter = JSONObject().apply {
            put("type", JSONArray().put(2))
            tag?.trim()?.takeIf { it.isNotEmpty() }?.let { put("tag", JSONArray().put(it)) }
        }
        val payload = JSONObject().apply {
            put("keyword", "")
            put("sort", "heat")
            put("filter", filter)
        }
        return executeJson(
            request = requestBuilder(url)
                .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build(),
            parser = BangumiJson::parseSearchSubjects,
        )
    }

    private fun requestBuilder(url: String): Request.Builder = requestBuilder(url.toHttpUrl())

    private fun requestBuilder(url: HttpUrl): Request.Builder =
        Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .header("Accept", "application/json")

    private suspend fun <T> executeJson(
        request: Request,
        parser: (String) -> T,
    ): ApiResult<T> = withContext(Dispatchers.IO) {
        try {
            client.newCall(request).execute().use { response ->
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
                    ApiResult.ParseFailure(error.message ?: "解析番剧资料失败")
                }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: IOException) {
            ApiResult.NetworkFailure("网络请求失败，请检查网络连接")
        } catch (error: Throwable) {
            ApiResult.NetworkFailure(error.message ?: "网络请求失败")
        }
    }

    private fun errorMessage(code: Int, body: String): String {
        val parsed = runCatching { JSONObject(body) }.getOrNull()
        val message = parsed?.optString("description")?.trim().orEmpty()
            .ifEmpty { parsed?.optString("title")?.trim().orEmpty() }
        if (message.isNotEmpty()) return message
        return when (code) {
            404 -> "番剧资料不存在或已下架"
            429 -> "请求过于频繁，请稍后再试"
            in 500..599 -> "Bangumi 服务暂时不可用（$code）"
            else -> "请求失败 ($code)"
        }
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://api.bgm.tv"
        const val MAX_BROWSE_LIMIT = 50

        fun defaultUserAgent(): String =
            "LibreTVMobile/${BuildConfig.VERSION_NAME} (Android; unofficial LibreTV client)"

        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
