package com.cyj4215.libretvmobile.ui.screens.home

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.cyj4215.libretvmobile.data.api.ApiResult
import com.cyj4215.libretvmobile.data.api.DiscoverCatalog
import com.cyj4215.libretvmobile.data.api.ImageMode
import com.cyj4215.libretvmobile.data.api.RecommendItem
import com.cyj4215.libretvmobile.data.api.RecommendPreference
import com.cyj4215.libretvmobile.data.api.RecommendSource
import com.cyj4215.libretvmobile.data.local.AppPreferences
import com.cyj4215.libretvmobile.data.local.ServerDiscoveryDefaults
import com.cyj4215.libretvmobile.data.repository.DiscoverRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {
    @Test
    fun home_loadsRecommendationsAndServerDefaults() = homeTest {
        val preferences = preferences()
        preferences.setServerUrl("https://tv.example.com")
        preferences.setServerDiscoveryDefaults(ServerDiscoveryDefaults(imageMode = ImageMode.PROXY))
        val repo = FakeDiscoverRepository().apply {
            pageResults[0] = ApiResult.Success(listOf(item("繁花")))
        }

        val viewModel = HomeViewModel(repo, preferences)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals("繁花", state.items.single().title)
        assertEquals(ImageMode.PROXY, state.imageMode)
        assertEquals("https://tv.example.com", state.serverBaseUrl)
        assertTrue(state.hasMore)
        assertFalse(state.endReached)
    }

    @Test
    fun home_recommendationFailure_keepsServerContext() = homeTest {
        val preferences = preferences()
        preferences.setServerUrl("https://tv.example.com")
        val repo = FakeDiscoverRepository().apply {
            pageResults[0] = ApiResult.NetworkFailure("网络失败")
        }

        val viewModel = HomeViewModel(repo, preferences)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertNotNull(state.error)
        assertEquals("https://tv.example.com", state.serverBaseUrl)
        assertFalse(state.hasMore)
    }

    @Test
    fun selectPreference_reloadsFeed() = homeTest {
        val repo = FakeDiscoverRepository()
        val preferences = preferences()
        preferences.setServerUrl("https://tv.example.com")
        val viewModel = HomeViewModel(repo, preferences)
        advanceUntilIdle()

        viewModel.selectPreference(
            RecommendPreference(
                source = RecommendSource.DOUBAN,
                doubanType = "tv",
                doubanTag = "国产剧",
            ),
        )
        advanceUntilIdle()

        assertEquals(listOf(0, 0), repo.requestedPageStarts)
        assertEquals("tv", repo.lastPreference?.doubanType)
        assertEquals("国产剧", repo.lastPreference?.doubanTag)
    }

    @Test
    fun nestedSelectionsUpdatePreferenceAndReload() = homeTest {
        val repo = FakeDiscoverRepository()
        val preferences = preferences()
        preferences.setServerUrl("https://tv.example.com")
        val viewModel = HomeViewModel(repo, preferences)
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
        assertEquals("douban_movie_weekly", repo.lastPreference?.hotListId)
    }

    @Test
    fun firstPage_reportsHasMoreForNonEmptyDoubanPage() = homeTest {
        val repo = FakeDiscoverRepository().apply {
            pageResults[0] = ApiResult.Success(listOf(item("A")))
        }
        val viewModel = HomeViewModel(repo, preferences().apply {
            setServerUrl("https://tv.example.com")
        })
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state.hasMore)
        assertFalse(state.endReached)
        assertEquals(listOf(0), repo.requestedPageStarts)
    }

    @Test
    fun firstPage_deduplicatesRepeatedItems() = homeTest {
        val repo = FakeDiscoverRepository().apply {
            pageResults[0] = ApiResult.Success(listOf(item("A"), item("A")))
        }
        val viewModel = HomeViewModel(repo, preferences().apply {
            setServerUrl("https://tv.example.com")
        })
        advanceUntilIdle()

        assertEquals(listOf("A"), viewModel.state.value.items.map { it.title })
    }

    @Test
    fun loadMore_appendsUniqueItemsAndRequestsNextFifty() = homeTest {
        val repo = FakeDiscoverRepository().apply {
            pageResults[0] = ApiResult.Success(listOf(item("A"), item("B")))
            pageResults[DiscoverCatalog.DOUBAN_PAGE_SIZE] = ApiResult.Success(listOf(item("B"), item("C")))
        }
        val viewModel = HomeViewModel(repo, preferences().apply {
            setServerUrl("https://tv.example.com")
        })
        advanceUntilIdle()

        viewModel.loadMore()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(listOf(0, 50), repo.requestedPageStarts)
        assertEquals(listOf("A", "B", "C"), state.items.map { it.title })
        assertTrue(state.hasMore)
    }

    @Test
    fun shortPage_advancesByConfiguredPageSize() = homeTest {
        val repo = FakeDiscoverRepository().apply {
            pageResults[0] = ApiResult.Success(listOf(item("A")))
            pageResults[50] = ApiResult.Success(listOf(item("B")))
            pageResults[100] = ApiResult.Success(emptyList())
        }
        val viewModel = HomeViewModel(repo, preferences().apply {
            setServerUrl("https://tv.example.com")
        })
        advanceUntilIdle()

        viewModel.loadMore()
        advanceUntilIdle()
        viewModel.loadMore()
        advanceUntilIdle()

        assertEquals(listOf(0, 50, 100), repo.requestedPageStarts)
        assertEquals(listOf("A", "B"), viewModel.state.value.items.map { it.title })
    }

    @Test
    fun emptyPage_finishesPagination() = homeTest {
        val repo = FakeDiscoverRepository().apply {
            pageResults[0] = ApiResult.Success(listOf(item("A")))
            pageResults[50] = ApiResult.Success(emptyList())
        }
        val viewModel = HomeViewModel(repo, preferences().apply {
            setServerUrl("https://tv.example.com")
        })
        advanceUntilIdle()

        viewModel.loadMore()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(listOf("A"), state.items.map { it.title })
        assertFalse(state.hasMore)
        assertTrue(state.endReached)
    }

    @Test
    fun repeatedPage_finishesPagination() = homeTest {
        val repo = FakeDiscoverRepository().apply {
            pageResults[0] = ApiResult.Success(listOf(item("A")))
            pageResults[50] = ApiResult.Success(listOf(item("A")))
        }
        val viewModel = HomeViewModel(repo, preferences().apply {
            setServerUrl("https://tv.example.com")
        })
        advanceUntilIdle()

        viewModel.loadMore()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(listOf("A"), state.items.map { it.title })
        assertFalse(state.hasMore)
        assertTrue(state.endReached)
    }

    @Test
    fun loadMoreFailure_keepsItemsAndRetriesSameOffset() = homeTest {
        val repo = FakeDiscoverRepository().apply {
            pageResults[0] = ApiResult.Success(listOf(item("A")))
            pageResults[50] = ApiResult.NetworkFailure("网络失败")
        }
        val viewModel = HomeViewModel(repo, preferences().apply {
            setServerUrl("https://tv.example.com")
        })
        advanceUntilIdle()

        viewModel.loadMore()
        advanceUntilIdle()

        var state = viewModel.state.value
        assertEquals(listOf("A"), state.items.map { it.title })
        assertEquals("网络失败", state.loadMoreError)
        assertTrue(state.hasMore)

        repo.pageResults[50] = ApiResult.Success(listOf(item("B")))
        viewModel.retryLoadMore()
        advanceUntilIdle()

        state = viewModel.state.value
        assertEquals(listOf(0, 50, 50), repo.requestedPageStarts)
        assertEquals(listOf("A", "B"), state.items.map { it.title })
        assertEquals(null, state.loadMoreError)
    }

    @Test
    fun switchFilter_resetsPagination() = homeTest {
        val repo = FakeDiscoverRepository().apply {
            pageResults[0] = ApiResult.Success(listOf(item("A")))
        }
        val viewModel = HomeViewModel(repo, preferences().apply {
            setServerUrl("https://tv.example.com")
        })
        advanceUntilIdle()

        viewModel.setDoubanType("tv")
        advanceUntilIdle()

        assertEquals(listOf(0, 0), repo.requestedPageStarts)
        assertEquals("tv", repo.lastPreference?.doubanType)
        assertEquals("热门", repo.lastPreference?.doubanTag)
    }

    @Test
    fun setDoubanType_resetsInvalidTagToHot() = homeTest {
        val repo = FakeDiscoverRepository(
            preference = RecommendPreference(
                source = RecommendSource.DOUBAN,
                doubanType = "movie",
                doubanTag = "欧美",
            ),
        )
        val viewModel = HomeViewModel(repo, preferences().apply {
            setServerUrl("https://tv.example.com")
        })
        advanceUntilIdle()

        viewModel.setDoubanType("tv")
        advanceUntilIdle()

        assertEquals("热门", repo.lastPreference?.doubanTag)
    }

    @Test
    fun setHotListId_normalizesLegacyBaidu() = homeTest {
        val repo = FakeDiscoverRepository()
        val viewModel = HomeViewModel(repo, preferences().apply {
            setServerUrl("https://tv.example.com")
        })
        advanceUntilIdle()

        viewModel.setHotListId("baidu_teleplay")
        advanceUntilIdle()

        assertEquals(RecommendSource.HOT_LIST, repo.lastPreference?.source)
        assertEquals("douban_movie_weekly", repo.lastPreference?.hotListId)
    }

    @Test
    fun staleLoadResult_isIgnoredAfterPreferenceSwitch() = homeTest {
        val oldRequest = CompletableDeferred<ApiResult<List<RecommendItem>>>()
        val repo = FakeDiscoverRepository().apply {
            loadHandler = { preference, pageStart ->
                if (preference.doubanType == "movie" && pageStart == 0) {
                    oldRequest.await()
                } else {
                    ApiResult.Success(listOf(item("新剧")))
                }
            }
        }
        val viewModel = HomeViewModel(repo, preferences().apply {
            setServerUrl("https://tv.example.com")
        })
        runCurrent()

        viewModel.setDoubanType("tv")
        advanceUntilIdle()
        oldRequest.complete(ApiResult.Success(listOf(item("旧电影"))))
        advanceUntilIdle()

        assertEquals(listOf("新剧"), viewModel.state.value.items.map { it.title })
    }

    @Test
    fun dataChanged_reloadsImportedPreferenceServerContextAndItems() = homeTest {
        val preferences = preferences()
        preferences.setServerUrl("https://old.example.com")
        preferences.setServerDiscoveryDefaults(ServerDiscoveryDefaults(imageMode = ImageMode.DIRECT))
        val repo = FakeDiscoverRepository().apply {
            pageResults[0] = ApiResult.Success(listOf(item("旧推荐")))
        }
        val dataChanged = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        val viewModel = HomeViewModel(repo, preferences, dataChanged)
        advanceUntilIdle()
        assertEquals(listOf("旧推荐"), viewModel.state.value.items.map { it.title })

        // Simulate the preferences refreshed after an imported data snapshot.
        preferences.setServerUrl("https://new.example.com")
        preferences.setServerDiscoveryDefaults(ServerDiscoveryDefaults(imageMode = ImageMode.PROXY))
        repo.preference = RecommendPreference(
            source = RecommendSource.HOT_LIST,
            hotListId = "douban_tv_chinese",
        )
        repo.pageResults[0] = ApiResult.Success(listOf(item("导入推荐")))
        dataChanged.tryEmit(Unit)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals("https://new.example.com", state.serverBaseUrl)
        assertEquals(ImageMode.PROXY, state.imageMode)
        assertEquals(RecommendSource.HOT_LIST, state.preference.source)
        assertEquals("douban_tv_chinese", state.preference.hotListId)
        assertEquals(listOf("导入推荐"), state.items.map { it.title })
        assertEquals(listOf(0, 0), repo.requestedPageStarts)

        // Repeated change events reload again with the newest preference.
        repo.preference = RecommendPreference(
            source = RecommendSource.DOUBAN,
            doubanType = "tv",
            doubanTag = "国产剧",
        )
        repo.pageResults[0] = ApiResult.Success(listOf(item("再次导入")))
        dataChanged.tryEmit(Unit)
        advanceUntilIdle()

        val latest = viewModel.state.value
        assertEquals(RecommendSource.DOUBAN, latest.preference.source)
        assertEquals("tv", latest.preference.doubanType)
        assertEquals("国产剧", latest.preference.doubanTag)
        assertEquals(listOf("再次导入"), latest.items.map { it.title })
        assertEquals(listOf(0, 0, 0), repo.requestedPageStarts)
    }

    private fun homeTest(block: suspend TestScope.() -> Unit) = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            block()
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

    private fun item(title: String): RecommendItem = RecommendItem(
        id = title,
        title = title,
        cover = "",
        rating = "8.7",
        isTv = false,
    )

    private class FakeDiscoverRepository(
        var preference: RecommendPreference = RecommendPreference(RecommendSource.DOUBAN),
    ) : DiscoverRepository {
        val pageResults = mutableMapOf<Int, ApiResult<List<RecommendItem>>>()
        val requestedPageStarts = mutableListOf<Int>()
        var lastPreference: RecommendPreference? = null
        var loadHandler: (suspend (RecommendPreference, Int) -> ApiResult<List<RecommendItem>>)? = null

        override suspend fun currentPreference(): RecommendPreference = preference

        override suspend fun setPreference(preference: RecommendPreference) {
            this.preference = preference
        }

        override suspend fun load(
            preference: RecommendPreference,
            pageStart: Int,
        ): ApiResult<List<RecommendItem>> {
            requestedPageStarts += pageStart
            lastPreference = preference
            return loadHandler?.invoke(preference, pageStart)
                ?: pageResults[pageStart]
                ?: ApiResult.Success(emptyList())
        }
    }
}
