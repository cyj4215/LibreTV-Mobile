package com.cyj4215.libretvmobile.ui.screens.sources

import com.cyj4215.libretvmobile.data.api.ApiResult
import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.api.SourceOrigin
import com.cyj4215.libretvmobile.data.api.UrlNormalizer
import com.cyj4215.libretvmobile.data.local.SourceHealth
import com.cyj4215.libretvmobile.data.repository.SourcesRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SourcesViewModelTest {
    @Test
    fun refresh_keepsManualWhenServerRemovesDefaults() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val server = source("旧服务端源", "https://server.example.com/api.php/provide/vod")
            val manual = source(
                "手动源",
                "https://manual.example.com/api.php/provide/vod",
                setOf(SourceOrigin.MANUAL),
            )
            val repository = FakeSourcesRepository(
                initial = listOf(server, manual),
                refreshed = listOf(manual),
            )
            val viewModel = SourcesViewModel(repository)
            advanceUntilIdle()

            viewModel.refresh()
            advanceUntilIdle()

            val state = viewModel.state.value as SourcesUiState.Success
            assertEquals(listOf("手动源"), state.sources.map { it.name })
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun addManualSource_deduplicatesByCanonicalUrl() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val existing = source(
                "已有源",
                "https://manual.example.com/api.php/provide/vod",
                setOf(SourceOrigin.MANUAL),
            )
            val repository = FakeSourcesRepository(initial = listOf(existing))
            val viewModel = SourcesViewModel(repository)
            advanceUntilIdle()

            viewModel.addManual(
                name = "同名源",
                url = "https://MANUAL.example.com/api.php/provide/vod/",
                detail = "",
            )
            advanceUntilIdle()

            val sources = (viewModel.state.value as SourcesUiState.Success).sources
            assertEquals(1, sources.size)
            assertTrue(SourceOrigin.MANUAL in sources.single().origins)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun toggle_persistsEnableStateAndSortOrder() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val existing = source(
                "服务端源",
                "https://server.example.com/api.php/provide/vod",
            ).copy(sortOrder = 9)
            val repository = FakeSourcesRepository(initial = listOf(existing))
            val viewModel = SourcesViewModel(repository)
            advanceUntilIdle()

            viewModel.toggle(existing.id, enabled = false)
            advanceUntilIdle()

            val updated = (viewModel.state.value as SourcesUiState.Success).sources.single()
            assertFalse(updated.enabled)
            assertEquals(9, updated.sortOrder)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun testSource_marksTestingAndUpdatesHealth() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val existing = source(
                "服务端源",
                "https://server.example.com/api.php/provide/vod",
            )
            val health = SourceHealth(lastCheckedAt = 1_000L, lastSuccessAt = 1_000L)
            val repository = FakeSourcesRepository(initial = listOf(existing))
            repository.testResult = ApiResult.Success(health)
            val gate = CompletableDeferred<Unit>()
            repository.testGate = gate
            val viewModel = SourcesViewModel(repository)
            advanceUntilIdle()

            viewModel.test(existing.id)
            advanceUntilIdle()
            assertTrue((viewModel.state.value as SourcesUiState.Success).testingIds.contains(existing.id))

            gate.complete(Unit)
            advanceUntilIdle()

            val state = viewModel.state.value as SourcesUiState.Success
            assertFalse(state.testingIds.contains(existing.id))
            assertEquals(health, state.healthBySourceId[existing.id])
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun updateManualSource_reloadsList() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val manual = source(
                "手动源",
                "https://manual.example.com/api.php/provide/vod",
                setOf(SourceOrigin.MANUAL),
            )
            val repository = FakeSourcesRepository(initial = listOf(manual))
            val viewModel = SourcesViewModel(repository)
            advanceUntilIdle()

            viewModel.updateManual(
                id = manual.id,
                name = "改名后",
                url = "https://renamed.example.com/api.php/provide/vod",
                detail = "https://renamed.example.com",
            )
            advanceUntilIdle()

            val updated = (viewModel.state.value as SourcesUiState.Success).sources.single()
            assertEquals("改名后", updated.name)
            assertEquals("https://renamed.example.com/api.php/provide/vod", updated.url)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun deleteManualSource_reloadsList() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val manual = source(
                "手动源",
                "https://manual.example.com/api.php/provide/vod",
                setOf(SourceOrigin.MANUAL),
            )
            val repository = FakeSourcesRepository(initial = listOf(manual))
            val viewModel = SourcesViewModel(repository)
            advanceUntilIdle()

            viewModel.deleteManual(manual.id)
            advanceUntilIdle()

            assertTrue((viewModel.state.value as SourcesUiState.Success).sources.isEmpty())
        } finally {
            Dispatchers.resetMain()
        }
    }

    private fun source(
        name: String,
        url: String,
        origins: Set<SourceOrigin> = setOf(SourceOrigin.SERVER_DEFAULT),
    ): SourceConfig = SourceConfig(
        id = UrlNormalizer.sourceId(url),
        name = name,
        url = url,
        origins = origins,
    )

    private class FakeSourcesRepository(
        initial: List<SourceConfig>,
        private val refreshed: List<SourceConfig> = initial,
    ) : SourcesRepository {
        private var sources = initial
        private val healthState = MutableStateFlow<Map<String, SourceHealth>>(emptyMap())
        var testResult: ApiResult<SourceHealth> = ApiResult.NetworkFailure("unused")
        var testGate: CompletableDeferred<Unit>? = null

        override suspend fun currentSources(): List<SourceConfig> = sources

        override suspend fun health(): Map<String, SourceHealth> = healthState.value

        override suspend fun testSource(id: String): ApiResult<SourceHealth> {
            testGate?.await()
            val result = testResult
            if (result is ApiResult.Success) healthState.value += id to result.value
            return result
        }

        override suspend fun updateManualSource(id: String, name: String, url: String, detail: String) {
            sources = sources.map {
                if (it.id == id) it.copy(name = name, url = url, detail = detail) else it
            }
        }

        override suspend fun deleteManualSource(id: String) {
            sources = sources.filterNot { it.id == id }
        }

        override suspend fun refreshSourcesFromServer(): ApiResult<List<SourceConfig>> {
            sources = refreshed
            return ApiResult.Success(sources)
        }

        override suspend fun addManualSource(name: String, url: String, detail: String) {
            val canonical = UrlNormalizer.canonicalSourceUrl(url).getOrNull() ?: return
            val existing = sources.firstOrNull {
                UrlNormalizer.canonicalSourceUrl(it.url).getOrNull() == canonical
            }
            sources = if (existing == null) {
                sources + SourceConfig(
                    id = UrlNormalizer.sourceId(url),
                    name = name,
                    url = url,
                    detail = detail,
                    origins = setOf(SourceOrigin.MANUAL),
                )
            } else {
                sources.map {
                    if (it.id == existing.id) {
                        it.copy(
                            name = name.ifBlank { it.name },
                            url = url,
                            detail = detail,
                            origins = it.origins + SourceOrigin.MANUAL,
                        )
                    } else {
                        it
                    }
                }
            }
        }

        override suspend fun setSourceEnabled(id: String, enabled: Boolean) {
            sources = sources.map { if (it.id == id) it.copy(enabled = enabled) else it }
        }
    }
}
