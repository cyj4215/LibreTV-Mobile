package com.cyj4215.libretvmobile.data.repository

import com.cyj4215.libretvmobile.data.api.AnimeBrowsePage
import com.cyj4215.libretvmobile.data.api.AnimeCalendarDay
import com.cyj4215.libretvmobile.data.api.AnimeDetail
import com.cyj4215.libretvmobile.data.api.AnimeSummary
import com.cyj4215.libretvmobile.data.api.ApiResult
import com.cyj4215.libretvmobile.data.api.BangumiApiClient
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimeRepositoryImplTest {
    @Test
    fun calendar_cachesWithinTtlAndRefreshesOnForceOrExpiry() = runTest {
        var clock = 1_000L
        val api = FakeBangumiApi()
        api.calendarResult = ApiResult.Success(listOf(AnimeCalendarDay(1, listOf(AnimeSummary("1", nameCn = "第一版")))))
        val repository = AnimeRepositoryImpl(api) { clock }

        val first = repository.calendar()
        assertEquals("第一版", (first as ApiResult.Success).value.single().items.single().displayTitle)
        assertEquals(listOf("calendar"), api.calls)

        clock += 29 * 60 * 1000L
        api.calendarResult = ApiResult.Success(listOf(AnimeCalendarDay(2, listOf(AnimeSummary("2", nameCn = "第二版")))))
        val cached = repository.calendar()
        assertEquals("第一版", (cached as ApiResult.Success).value.single().items.single().displayTitle)
        assertEquals(1, api.calls.size)

        val forced = repository.calendar(force = true)
        assertEquals("第二版", (forced as ApiResult.Success).value.single().items.single().displayTitle)
        assertEquals(2, api.calls.size)

        clock += 31 * 60 * 1000L
        api.calendarResult = ApiResult.Success(listOf(AnimeCalendarDay(3, listOf(AnimeSummary("3", nameCn = "第三版")))))
        val expired = repository.calendar()
        assertEquals("第三版", (expired as ApiResult.Success).value.single().items.single().displayTitle)
        assertEquals(3, api.calls.size)
    }

    @Test
    fun calendar_failureIsNotCached() = runTest {
        val api = FakeBangumiApi()
        api.calendarResult = ApiResult.NetworkFailure("网络失败")
        val repository = AnimeRepositoryImpl(api) { 1_000L }

        val first = repository.calendar()
        val second = repository.calendar()

        assertTrue(first is ApiResult.NetworkFailure)
        assertTrue(second is ApiResult.NetworkFailure)
        assertEquals(listOf("calendar", "calendar"), api.calls)
    }

    @Test
    fun subject_cachesPerIdAndRejectsInvalidId() = runTest {
        var clock = 1_000L
        val api = FakeBangumiApi()
        api.subjectResult = ApiResult.Success(AnimeDetail(id = "418229", nameCn = "中文名"))
        val repository = AnimeRepositoryImpl(api) { clock }

        val first = repository.subject("418229")
        val cached = repository.subject(" 418229 ")
        assertTrue(first is ApiResult.Success)
        assertTrue(cached is ApiResult.Success)
        assertEquals(listOf("subject:418229"), api.calls)

        clock += 11 * 60 * 1000L
        api.subjectResult = ApiResult.Success(AnimeDetail(id = "418229", nameCn = "已更新"))
        val refreshed = repository.subject("418229")
        assertEquals("已更新", (refreshed as ApiResult.Success).value.displayTitle)
        assertEquals(listOf("subject:418229", "subject:418229"), api.calls)

        val invalid = repository.subject("abc")
        assertTrue(invalid is ApiResult.ParseFailure)
        assertEquals(2, api.calls.size)
    }

    @Test
    fun browse_cachesByTagOffsetAndClampsLimit() = runTest {
        var clock = 5_000L
        val api = FakeBangumiApi()
        val page = AnimeBrowsePage(listOf(AnimeSummary("1", nameCn = "热血番")), 2054)
        api.browseResult = ApiResult.Success(page)
        val repository = AnimeRepositoryImpl(api) { clock }

        val first = repository.browse(tag = "热血", offset = 0, limit = 20)
        val second = repository.browse(tag = " 热血 ", offset = 0, limit = 20)
        assertTrue(first is ApiResult.Success)
        assertTrue(second is ApiResult.Success)
        assertEquals(listOf("browse:热血:0:20"), api.calls)

        repository.browse(tag = "热血", offset = 20, limit = 20)
        repository.browse(tag = "奇幻", offset = 0, limit = 20)
        repository.browse(tag = null, offset = 0, limit = 200)
        repository.browse(tag = "热血", offset = 0, limit = 0)
        assertEquals(
            listOf(
                "browse:热血:0:20",
                "browse:热血:20:20",
                "browse:奇幻:0:20",
                "browse::0:50",
                "browse:热血:0:1",
            ),
            api.calls,
        )

        val invalid = repository.browse(tag = "热血", offset = -1, limit = 20)
        assertTrue(invalid is ApiResult.ParseFailure)
        assertEquals(5, api.calls.size)
    }

    @Test
    fun browse_cachedPageRefreshesAfterTtlOrForce() = runTest {
        var clock = 10_000L
        val api = FakeBangumiApi()
        api.browseResult = ApiResult.Success(AnimeBrowsePage(listOf(AnimeSummary("1", nameCn = "旧")), 1))
        val repository = AnimeRepositoryImpl(api) { clock }

        repository.browse(tag = "治愈", offset = 0, limit = 20)
        clock += 9 * 60 * 1000L
        api.browseResult = ApiResult.Success(AnimeBrowsePage(listOf(AnimeSummary("2", nameCn = "新")), 1))
        val cached = repository.browse(tag = "治愈", offset = 0, limit = 20)
        assertEquals("旧", (cached as ApiResult.Success).value.items.single().displayTitle)
        assertEquals(1, api.calls.size)

        val forced = repository.browse(tag = "治愈", offset = 0, limit = 20, force = true)
        assertEquals("新", (forced as ApiResult.Success).value.items.single().displayTitle)
        assertEquals(2, api.calls.size)

        clock += 11 * 60 * 1000L
        api.browseResult = ApiResult.Success(AnimeBrowsePage(listOf(AnimeSummary("3", nameCn = "更新")), 1))
        val expired = repository.browse(tag = "治愈", offset = 0, limit = 20)
        assertEquals("更新", (expired as ApiResult.Success).value.items.single().displayTitle)
        assertEquals(3, api.calls.size)
    }

    @Test
    fun browse_failureIsNotCached() = runTest {
        val api = FakeBangumiApi()
        api.browseResult = ApiResult.HttpFailure(503, "Bangumi 服务暂时不可用（503）")
        val repository = AnimeRepositoryImpl(api) { 10_000L }

        val first = repository.browse(tag = null, offset = 0, limit = 20)
        val second = repository.browse(tag = null, offset = 0, limit = 20)

        assertTrue(first is ApiResult.HttpFailure)
        assertTrue(second is ApiResult.HttpFailure)
        assertEquals(2, api.calls.size)
    }

    private class FakeBangumiApi : BangumiApiClient {
        var calendarResult: ApiResult<List<AnimeCalendarDay>> = ApiResult.Success(emptyList())
        var subjectResult: ApiResult<AnimeDetail> = ApiResult.NetworkFailure("unused")
        var browseResult: ApiResult<AnimeBrowsePage> = ApiResult.Success(AnimeBrowsePage(emptyList(), 0))
        val calls = mutableListOf<String>()

        override suspend fun calendar(): ApiResult<List<AnimeCalendarDay>> {
            calls += "calendar"
            return calendarResult
        }

        override suspend fun subject(id: String): ApiResult<AnimeDetail> {
            calls += "subject:$id"
            return subjectResult
        }

        override suspend fun searchSubjects(tag: String?, offset: Int, limit: Int): ApiResult<AnimeBrowsePage> {
            calls += "browse:${tag.orEmpty()}:$offset:$limit"
            return browseResult
        }
    }
}
