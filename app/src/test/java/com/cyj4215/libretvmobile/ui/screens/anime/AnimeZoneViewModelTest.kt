package com.cyj4215.libretvmobile.ui.screens.anime

import com.cyj4215.libretvmobile.data.api.AnimeCalendarDay
import com.cyj4215.libretvmobile.data.api.ApiResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.advanceUntilIdle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class AnimeZoneViewModelTest {
    private val today = LocalDate.of(2026, 12, 24) // 周四

    @Test
    fun init_defaultsToTodayAndShowsSeason() = animeTest {
        val repo = FakeAnimeRepository(calendarResult = ApiResult.Success(days()))
        val viewModel = AnimeZoneViewModel(repo) { today }
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals("2026 秋", state.seasonLabel)
        assertEquals(4, state.todayWeekday)
        assertEquals(AnimeCalendarSelection.Today, state.selection)
        assertEquals("今天更新 · 周四", state.sectionTitle)
        assertEquals(listOf("1", "2"), state.visibleItems.map { it.id })
        assertFalse(state.loading)
        assertFalse(state.refreshing)
        assertNull(state.error)
        assertFalse(state.stale)
        assertEquals(listOf(false), repo.calendarForces)
    }

    @Test
    fun selectWeekday_showsOnlyThatWeekdaysItems() = animeTest {
        val repo = FakeAnimeRepository(calendarResult = ApiResult.Success(days()))
        val viewModel = AnimeZoneViewModel(repo) { today }
        advanceUntilIdle()

        viewModel.select(AnimeCalendarSelection.Weekday(1))

        val state = viewModel.state.value
        assertEquals(AnimeCalendarSelection.Weekday(1), state.selection)
        assertEquals("周一放送", state.sectionTitle)
        assertEquals(listOf("3"), state.visibleItems.map { it.id })
    }

    @Test
    fun selectAll_sortsByScoreDescendingWithUnratedLastAndDedupes() = animeTest {
        val repo = FakeAnimeRepository(calendarResult = ApiResult.Success(days()))
        val viewModel = AnimeZoneViewModel(repo) { today }
        advanceUntilIdle()

        viewModel.select(AnimeCalendarSelection.All)

        val state = viewModel.state.value
        assertEquals("本季全部 · 按评分", state.sectionTitle)
        assertEquals(listOf("3", "1", "4", "2", "5"), state.visibleItems.map { it.id })
    }

    @Test
    fun refreshFailure_keepsExistingItemsAndMarksStale() = animeTest {
        val repo = FakeAnimeRepository(calendarResult = ApiResult.Success(days()))
        val viewModel = AnimeZoneViewModel(repo) { today }
        advanceUntilIdle()

        repo.calendarResult = ApiResult.NetworkFailure("网络请求失败")
        viewModel.refresh()
        advanceUntilIdle()

        var state = viewModel.state.value
        assertEquals(listOf("1", "2"), state.visibleItems.map { it.id })
        assertEquals("网络请求失败", state.error)
        assertTrue(state.stale)
        assertFalse(state.refreshing)
        assertFalse(state.loading)
        assertEquals(listOf(false, true), repo.calendarForces)

        repo.calendarResult = ApiResult.Success(
            listOf(AnimeCalendarDay(4, listOf(animeSummary(id = "9", nameCn = "新番", name = "新番", weekday = 4)))),
        )
        viewModel.retry()
        advanceUntilIdle()
        state = viewModel.state.value
        assertEquals(listOf("9"), state.visibleItems.map { it.id })
        assertNull(state.error)
        assertFalse(state.stale)
    }

    @Test
    fun initialFailure_showsErrorWithoutData() = animeTest {
        val repo = FakeAnimeRepository(calendarResult = ApiResult.NetworkFailure("网络请求失败"))
        val viewModel = AnimeZoneViewModel(repo) { today }
        advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.loading)
        assertEquals("网络请求失败", state.error)
        assertFalse(state.stale)
        assertTrue(state.days.isEmpty())
        assertTrue(state.visibleItems.isEmpty())
    }

    @Test
    fun retryAfterInitialFailure_loadsData() = animeTest {
        val repo = FakeAnimeRepository(calendarResult = ApiResult.NetworkFailure("网络请求失败"))
        val viewModel = AnimeZoneViewModel(repo) { today }
        advanceUntilIdle()

        repo.calendarResult = ApiResult.Success(days())
        viewModel.retry()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(listOf("1", "2"), state.visibleItems.map { it.id })
        assertNull(state.error)
        assertEquals(listOf(false, true), repo.calendarForces)
    }

    @Test
    fun emptyCalendar_finishesLoadingWithEmptyList() = animeTest {
        val repo = FakeAnimeRepository(calendarResult = ApiResult.Success(emptyList()))
        val viewModel = AnimeZoneViewModel(repo) { today }
        advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.loading)
        assertNull(state.error)
        assertTrue(state.visibleItems.isEmpty())
        assertEquals("今天更新 · 周四", state.sectionTitle)
    }

    @Test
    fun refresh_clearsOldErrorAndShowsRefreshingWhileKeepingItems() = animeTest {
        val repo = FakeAnimeRepository(calendarResult = ApiResult.Success(days()))
        val viewModel = AnimeZoneViewModel(repo) { today }
        advanceUntilIdle()
        repo.calendarResult = ApiResult.NetworkFailure("上次失败")
        viewModel.refresh()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.stale)

        val pending = CompletableDeferred<ApiResult<List<AnimeCalendarDay>>>()
        repo.calendarHandler = { pending.await() }
        viewModel.refresh()
        advanceUntilIdle()

        val refreshing = viewModel.state.value
        assertTrue(refreshing.refreshing)
        assertNull(refreshing.error)
        assertFalse(refreshing.stale)
        assertEquals(listOf("1", "2"), refreshing.visibleItems.map { it.id })

        pending.complete(ApiResult.Success(days()))
        advanceUntilIdle()
        assertFalse(viewModel.state.value.refreshing)
        assertEquals(listOf("1", "2"), viewModel.state.value.visibleItems.map { it.id })
    }

    private fun days(): List<AnimeCalendarDay> = listOf(
        AnimeCalendarDay(
            1,
            listOf(
                animeSummary(id = "3", nameCn = "周一高分", name = "周一高分", weekday = 1, score = "9.0", airDate = "2026-10-05"),
            ),
        ),
        AnimeCalendarDay(
            4,
            listOf(
                animeSummary(id = "1", nameCn = "周四番A", name = "原名A", weekday = 4, score = "8.0", airDate = "2026-10-01"),
                animeSummary(id = "2", nameCn = "周四番B", name = "原名B", weekday = 4, airDate = "2026-10-08"),
            ),
        ),
        AnimeCalendarDay(
            6,
            listOf(animeSummary(id = "4", nameCn = "周六番", name = "周六番", weekday = 6, score = "7.0")),
        ),
        AnimeCalendarDay(
            7,
            listOf(
                animeSummary(id = "4", nameCn = "周六番", name = "周六番", weekday = 7, score = "7.0"),
                animeSummary(id = "5", nameCn = "周日无评分", name = "周日无评分", weekday = 7),
            ),
        ),
    )
}
