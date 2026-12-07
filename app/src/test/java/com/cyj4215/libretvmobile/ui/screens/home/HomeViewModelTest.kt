package com.cyj4215.libretvmobile.ui.screens.home

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.cyj4215.libretvmobile.data.api.ApiResult
import com.cyj4215.libretvmobile.data.api.ImageMode
import com.cyj4215.libretvmobile.data.api.RecommendItem
import com.cyj4215.libretvmobile.data.api.RecommendPreference
import com.cyj4215.libretvmobile.data.api.RecommendSource
import com.cyj4215.libretvmobile.data.local.AppPreferences
import com.cyj4215.libretvmobile.data.local.HistoryActions
import com.cyj4215.libretvmobile.data.local.HistoryEntry
import com.cyj4215.libretvmobile.data.local.ServerDiscoveryDefaults
import com.cyj4215.libretvmobile.data.repository.DiscoverRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {
    @Test
    fun home_loadsRecommendationsAndRecentHistory() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val preferences = preferences()
            preferences.setServerUrl("https://tv.example.com")
            preferences.setServerDiscoveryDefaults(ServerDiscoveryDefaults(imageMode = ImageMode.PROXY))
            val history = history(entry())
            val repo = FakeDiscoverRepository(
                result = ApiResult.Success(listOf(item("繁花"))),
            )

            val viewModel = HomeViewModel(repo, history, preferences)
            advanceUntilIdle()

            val state = viewModel.state.value
            assertEquals("繁花", state.items.single().title)
            assertEquals(1, state.recentHistory.size)
            assertEquals(ImageMode.PROXY, state.imageMode)
            assertEquals("https://tv.example.com", state.serverBaseUrl)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun home_recommendationFailure_keepsHistoryAndSearchState() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val preferences = preferences()
            preferences.setServerUrl("https://tv.example.com")
            val history = history(entry())
            val repo = FakeDiscoverRepository(result = ApiResult.NetworkFailure("网络失败"))

            val viewModel = HomeViewModel(repo, history, preferences)
            advanceUntilIdle()

            val state = viewModel.state.value
            assertNotNull(state.error)
            assertEquals(1, state.recentHistory.size)
            assertEquals("https://tv.example.com", state.serverBaseUrl)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun selectPreference_reloadsFeed() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repo = FakeDiscoverRepository(result = ApiResult.Success(emptyList()))
            val preferences = preferences()
            preferences.setServerUrl("https://tv.example.com")
            val viewModel = HomeViewModel(repo, history(), preferences)
            advanceUntilIdle()

            viewModel.selectPreference(
                RecommendPreference(
                    source = RecommendSource.DOUBAN,
                    doubanType = "tv",
                    doubanTag = "国产剧",
                ),
            )
            advanceUntilIdle()

            assertEquals(2, repo.loadCalls)
            assertEquals("tv", repo.lastPreference?.doubanType)
            assertEquals("国产剧", repo.lastPreference?.doubanTag)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun nestedSelectionsUpdatePreferenceAndReload() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repo = FakeDiscoverRepository(result = ApiResult.Success(emptyList()))
            val preferences = preferences()
            preferences.setServerUrl("https://tv.example.com")
            val viewModel = HomeViewModel(repo, history(), preferences)
            advanceUntilIdle()

            viewModel.setDoubanType("tv")
            advanceUntilIdle()
            viewModel.setDoubanTag("国产剧")
            advanceUntilIdle()
            viewModel.setBangumiWeekday(3)
            advanceUntilIdle()
            viewModel.setHotListId("baidu_teleplay")
            advanceUntilIdle()

            assertEquals("tv", repo.lastPreference?.doubanType)
            assertEquals("国产剧", repo.lastPreference?.doubanTag)
            assertEquals(3, repo.lastPreference?.bangumiWeekday)
            assertEquals("baidu_teleplay", repo.lastPreference?.hotListId)
        } finally {
            Dispatchers.resetMain()
        }
    }

    private fun TestScope.preferences(): AppPreferences {
        val file = File.createTempFile("home-preferences", ".preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { file },
        )
        return AppPreferences(dataStore)
    }

    private fun history(vararg entries: HistoryEntry): HistoryActions =
        FakeHistoryActions(entries.toList())

    private fun entry(): HistoryEntry = HistoryEntry(
        title = "最近观看",
        cover = "",
        source = com.cyj4215.libretvmobile.data.api.SourceConfig(
            id = "source",
            name = "测试源",
            url = "https://source.example.com/api.php/provide/vod",
        ),
        vodId = "vod-1",
        episodes = listOf("https://cdn.example.com/1.m3u8"),
        episodeIndex = 0,
        positionMs = 10_000,
        durationMs = 100_000,
        updatedAt = 1,
    )

    private fun item(title: String): RecommendItem = RecommendItem(
        id = title,
        title = title,
        cover = "",
        rating = "8.7",
        isTv = true,
    )

    private class FakeDiscoverRepository(
        var result: ApiResult<List<RecommendItem>>,
    ) : DiscoverRepository {
        var preference = RecommendPreference(RecommendSource.HOT_LIST)
        var loadCalls = 0
        var lastPreference: RecommendPreference? = null

        override suspend fun currentPreference(): RecommendPreference = preference

        override suspend fun setPreference(preference: RecommendPreference) {
            this.preference = preference
        }

        override suspend fun load(
            preference: RecommendPreference,
            pageStart: Int,
        ): ApiResult<List<RecommendItem>> {
            loadCalls++
            lastPreference = preference
            return result
        }
    }

    private class FakeHistoryActions(initial: List<HistoryEntry>) : HistoryActions {
        private val state = MutableStateFlow(initial)
        override val history: Flow<List<HistoryEntry>> = state

        override suspend fun clearHistory() {
            state.value = emptyList()
        }
    }
}
