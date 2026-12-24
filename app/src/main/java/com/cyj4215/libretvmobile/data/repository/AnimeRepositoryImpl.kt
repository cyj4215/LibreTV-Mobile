package com.cyj4215.libretvmobile.data.repository

import com.cyj4215.libretvmobile.data.api.AnimeBrowsePage
import com.cyj4215.libretvmobile.data.api.AnimeCalendarDay
import com.cyj4215.libretvmobile.data.api.AnimeDetail
import com.cyj4215.libretvmobile.data.api.ApiResult
import com.cyj4215.libretvmobile.data.api.BangumiApiClient
import com.cyj4215.libretvmobile.data.api.BangumiEndpoints

/**
 * 番剧资料仓储：内存缓存（更新频繁的日历 30 分钟、条目与列表 10 分钟），不落盘、不涉及站点会话。
 */
class AnimeRepositoryImpl(
    private val api: BangumiApiClient,
    private val now: () -> Long = { System.currentTimeMillis() },
) : AnimeRepository {
    private val lock = Any()
    private var calendarCache: TimedValue<List<AnimeCalendarDay>>? = null
    private val subjectCache = mutableMapOf<String, TimedValue<AnimeDetail>>()
    private val browseCache = mutableMapOf<String, TimedValue<AnimeBrowsePage>>()

    override suspend fun calendar(force: Boolean): ApiResult<List<AnimeCalendarDay>> {
        val timestamp = now()
        if (!force) {
            synchronized(lock) {
                calendarCache
                    ?.takeIf { timestamp - it.savedAt <= CALENDAR_TTL_MS }
                    ?.let { return ApiResult.Success(it.value) }
            }
        }
        val result = api.calendar()
        if (result is ApiResult.Success) {
            synchronized(lock) { calendarCache = TimedValue(result.value, timestamp) }
        }
        return result
    }

    override suspend fun subject(id: String, force: Boolean): ApiResult<AnimeDetail> {
        val subjectId = id.trim()
        if (!BangumiEndpoints.isSubjectId(subjectId)) return ApiResult.ParseFailure("番剧编号无效")
        val timestamp = now()
        if (!force) {
            synchronized(lock) {
                subjectCache[subjectId]
                    ?.takeIf { timestamp - it.savedAt <= SUBJECT_TTL_MS }
                    ?.let { return ApiResult.Success(it.value) }
            }
        }
        val result = api.subject(subjectId)
        if (result is ApiResult.Success) {
            synchronized(lock) { subjectCache[subjectId] = TimedValue(result.value, timestamp) }
        }
        return result
    }

    override suspend fun browse(
        tag: String?,
        offset: Int,
        limit: Int,
        force: Boolean,
    ): ApiResult<AnimeBrowsePage> {
        if (offset < 0) return ApiResult.ParseFailure("分页参数无效")
        val pageSize = limit.coerceIn(1, AnimeRepository.MAX_PAGE_SIZE)
        val normalizedTag = tag?.trim()?.takeIf { it.isNotEmpty() }
        val key = "${normalizedTag.orEmpty()}|$offset|$pageSize"
        val timestamp = now()
        if (!force) {
            synchronized(lock) {
                browseCache[key]
                    ?.takeIf { timestamp - it.savedAt <= BROWSE_TTL_MS }
                    ?.let { return ApiResult.Success(it.value) }
            }
        }
        val result = api.searchSubjects(normalizedTag, offset, pageSize)
        if (result is ApiResult.Success) {
            synchronized(lock) {
                if (browseCache.size >= MAX_BROWSE_CACHE_ENTRIES) browseCache.clear()
                browseCache[key] = TimedValue(result.value, timestamp)
            }
        }
        return result
    }

    private data class TimedValue<T>(val value: T, val savedAt: Long)

    private companion object {
        const val CALENDAR_TTL_MS = 30 * 60 * 1000L
        const val SUBJECT_TTL_MS = 10 * 60 * 1000L
        const val BROWSE_TTL_MS = 10 * 60 * 1000L
        const val MAX_BROWSE_CACHE_ENTRIES = 100
    }
}
