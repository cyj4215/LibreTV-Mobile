package com.cyj4215.libretvmobile.ui.screens.sources

import com.cyj4215.libretvmobile.data.api.ApiResult
import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.api.SourceOrigin
import com.cyj4215.libretvmobile.data.api.UrlNormalizer
import com.cyj4215.libretvmobile.data.direct.DirectImportSummary
import com.cyj4215.libretvmobile.data.direct.DirectSubscription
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
import org.junit.Assert.assertNull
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

    @Test
    fun testAll_testsSourcesSequentiallyAndUpdatesProgress() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val first = source("片源一", "https://one.example.com/api.php/provide/vod")
            val second = source("片源二", "https://two.example.com/api.php/provide/vod")
            val third = source("片源三", "https://three.example.com/api.php/provide/vod")
            val health = mapOf(
                first.id to SourceHealth(lastCheckedAt = 1_000L, lastSuccessAt = 1_000L),
                second.id to SourceHealth(lastCheckedAt = 2_000L, lastSuccessAt = 2_000L),
                third.id to SourceHealth(lastCheckedAt = 3_000L, lastSuccessAt = 3_000L),
            )
            val gateFirst = CompletableDeferred<Unit>()
            val gateSecond = CompletableDeferred<Unit>()
            val gateThird = CompletableDeferred<Unit>()
            val repository = FakeSourcesRepository(initial = listOf(first, second, third)).apply {
                testResults = mapOf(
                    first.id to ApiResult.Success(health.getValue(first.id)),
                    second.id to ApiResult.Success(health.getValue(second.id)),
                    third.id to ApiResult.Success(health.getValue(third.id)),
                )
                testGates = mapOf(
                    first.id to gateFirst,
                    second.id to gateSecond,
                    third.id to gateThird,
                )
            }
            val viewModel = SourcesViewModel(repository)
            advanceUntilIdle()

            viewModel.testAll()
            advanceUntilIdle()

            var state = viewModel.state.value as SourcesUiState.Success
            assertTrue(state.testingAll)
            assertEquals(setOf(first.id, second.id, third.id), state.testingIds)
            assertEquals(listOf(first.id), repository.testedIds)
            assertTrue(state.healthBySourceId.isEmpty())

            gateFirst.complete(Unit)
            advanceUntilIdle()
            state = viewModel.state.value as SourcesUiState.Success
            assertTrue(state.testingAll)
            assertEquals(setOf(second.id, third.id), state.testingIds)
            assertEquals(listOf(first.id, second.id), repository.testedIds)
            assertEquals(health.getValue(first.id), state.healthBySourceId[first.id])

            gateSecond.complete(Unit)
            advanceUntilIdle()
            state = viewModel.state.value as SourcesUiState.Success
            assertTrue(state.testingAll)
            assertEquals(setOf(third.id), state.testingIds)
            assertEquals(listOf(first.id, second.id, third.id), repository.testedIds)
            assertEquals(health.getValue(second.id), state.healthBySourceId[second.id])

            gateThird.complete(Unit)
            advanceUntilIdle()
            state = viewModel.state.value as SourcesUiState.Success
            assertFalse(state.testingAll)
            assertTrue(state.testingIds.isEmpty())
            assertEquals(listOf(first.id, second.id, third.id), repository.testedIds)
            assertEquals(health, state.healthBySourceId)
            assertNull(state.warning)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun testAll_failureDoesNotInterruptAndSummarizesWarning() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val first = source("片源A", "https://a.example.com/api.php/provide/vod")
            val second = source("片源B", "https://b.example.com/api.php/provide/vod")
            val third = source("片源C", "https://c.example.com/api.php/provide/vod")
            val secondHealth = SourceHealth(lastCheckedAt = 2_000L, lastSuccessAt = 2_000L)
            val repository = FakeSourcesRepository(initial = listOf(first, second, third)).apply {
                testResults = mapOf(
                    first.id to ApiResult.NetworkFailure("连接超时"),
                    second.id to ApiResult.Success(secondHealth),
                    third.id to ApiResult.HttpFailure(500, "服务器错误"),
                )
            }
            val viewModel = SourcesViewModel(repository)
            advanceUntilIdle()

            viewModel.testAll()
            advanceUntilIdle()

            val state = viewModel.state.value as SourcesUiState.Success
            assertEquals(listOf(first.id, second.id, third.id), repository.testedIds)
            assertFalse(state.testingAll)
            assertTrue(state.testingIds.isEmpty())
            assertEquals(mapOf(second.id to secondHealth), state.healthBySourceId)
            assertEquals(
                "2 个片源测试失败：片源A（连接超时）、片源C（服务器错误）",
                state.warning,
            )
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun testAll_emptySourcesIsNoOp() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeSourcesRepository(initial = emptyList())
            val viewModel = SourcesViewModel(repository)
            advanceUntilIdle()

            viewModel.testAll()
            advanceUntilIdle()

            val state = viewModel.state.value as SourcesUiState.Success
            assertTrue(state.sources.isEmpty())
            assertFalse(state.testingAll)
            assertTrue(state.testingIds.isEmpty())
            assertNull(state.warning)
            assertTrue(repository.testedIds.isEmpty())
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun testAll_ignoresDuplicateWhileRunningAndAllowsRerunAfterFinish() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val first = source("片源一", "https://one.example.com/api.php/provide/vod")
            val second = source("片源二", "https://two.example.com/api.php/provide/vod")
            val gateFirst = CompletableDeferred<Unit>()
            val repository = FakeSourcesRepository(initial = listOf(first, second)).apply {
                testResult = ApiResult.Success(SourceHealth(lastCheckedAt = 1_000L, lastSuccessAt = 1_000L))
                testGates = mapOf(first.id to gateFirst)
            }
            val viewModel = SourcesViewModel(repository)
            advanceUntilIdle()

            viewModel.testAll()
            advanceUntilIdle()
            assertEquals(listOf(first.id), repository.testedIds)

            viewModel.testAll()
            advanceUntilIdle()
            assertEquals(listOf(first.id), repository.testedIds)
            assertTrue((viewModel.state.value as SourcesUiState.Success).testingAll)

            gateFirst.complete(Unit)
            advanceUntilIdle()
            assertEquals(listOf(first.id, second.id), repository.testedIds)
            val finished = viewModel.state.value as SourcesUiState.Success
            assertFalse(finished.testingAll)
            assertTrue(finished.testingIds.isEmpty())

            viewModel.testAll()
            advanceUntilIdle()
            assertEquals(listOf(first.id, second.id, first.id, second.id), repository.testedIds)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun testAll_isIgnoredWhileSingleSourceTestIsRunning() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val first = source("片源一", "https://one.example.com/api.php/provide/vod")
            val second = source("片源二", "https://two.example.com/api.php/provide/vod")
            val gate = CompletableDeferred<Unit>()
            val repository = FakeSourcesRepository(initial = listOf(first, second)).apply {
                testResult = ApiResult.Success(SourceHealth(lastCheckedAt = 1_000L, lastSuccessAt = 1_000L))
                testGates = mapOf(first.id to gate)
            }
            val viewModel = SourcesViewModel(repository)
            advanceUntilIdle()

            viewModel.test(first.id)
            advanceUntilIdle()
            assertEquals(listOf(first.id), repository.testedIds)
            assertTrue((viewModel.state.value as SourcesUiState.Success).testingIds.contains(first.id))

            viewModel.testAll()
            advanceUntilIdle()
            assertEquals(listOf(first.id), repository.testedIds)
            assertFalse((viewModel.state.value as SourcesUiState.Success).testingAll)

            gate.complete(Unit)
            advanceUntilIdle()
            assertEquals(listOf(first.id), repository.testedIds)
            val state = viewModel.state.value as SourcesUiState.Success
            assertFalse(state.testingAll)
            assertTrue(state.testingIds.isEmpty())
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun testSource_isIgnoredDuringTestAll() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val first = source("片源一", "https://one.example.com/api.php/provide/vod")
            val second = source("片源二", "https://two.example.com/api.php/provide/vod")
            val gateFirst = CompletableDeferred<Unit>()
            val gateSecond = CompletableDeferred<Unit>()
            val repository = FakeSourcesRepository(initial = listOf(first, second)).apply {
                testResult = ApiResult.Success(SourceHealth(lastCheckedAt = 1_000L, lastSuccessAt = 1_000L))
                testGates = mapOf(first.id to gateFirst, second.id to gateSecond)
            }
            val viewModel = SourcesViewModel(repository)
            advanceUntilIdle()

            viewModel.testAll()
            advanceUntilIdle()
            assertEquals(listOf(first.id), repository.testedIds)

            viewModel.test(second.id)
            viewModel.test(first.id)
            advanceUntilIdle()
            assertEquals(listOf(first.id), repository.testedIds)

            gateFirst.complete(Unit)
            advanceUntilIdle()
            assertEquals(listOf(first.id, second.id), repository.testedIds)

            viewModel.test(second.id)
            advanceUntilIdle()
            assertEquals(listOf(first.id, second.id), repository.testedIds)

            gateSecond.complete(Unit)
            advanceUntilIdle()
            assertEquals(listOf(first.id, second.id), repository.testedIds)
            val state = viewModel.state.value as SourcesUiState.Success
            assertFalse(state.testingAll)
            assertTrue(state.testingIds.isEmpty())
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun testSource_ignoresDuplicateWhileRunning() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val only = source("片源一", "https://one.example.com/api.php/provide/vod")
            val gate = CompletableDeferred<Unit>()
            val repository = FakeSourcesRepository(initial = listOf(only)).apply {
                testResult = ApiResult.Success(SourceHealth(lastCheckedAt = 1_000L, lastSuccessAt = 1_000L))
                testGates = mapOf(only.id to gate)
            }
            val viewModel = SourcesViewModel(repository)
            advanceUntilIdle()

            viewModel.test(only.id)
            viewModel.test(only.id)
            advanceUntilIdle()
            assertEquals(listOf(only.id), repository.testedIds)

            gate.complete(Unit)
            advanceUntilIdle()
            assertEquals(listOf(only.id), repository.testedIds)
            assertTrue((viewModel.state.value as SourcesUiState.Success).testingIds.isEmpty())

            viewModel.test(only.id)
            advanceUntilIdle()
            assertEquals(listOf(only.id, only.id), repository.testedIds)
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
        var testResults: Map<String, ApiResult<SourceHealth>> = emptyMap()
        var testGate: CompletableDeferred<Unit>? = null
        var testGates: Map<String, CompletableDeferred<Unit>> = emptyMap()
        val testedIds = mutableListOf<String>()

        override suspend fun currentSources(): List<SourceConfig> = sources

        override suspend fun health(): Map<String, SourceHealth> = healthState.value

        override suspend fun testSource(id: String): ApiResult<SourceHealth> {
            testedIds += id
            testGates[id]?.await()
            testGate?.await()
            val result = testResults[id] ?: testResult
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

        override suspend fun importDirectSources(text: String): ApiResult<DirectImportSummary> =
            ApiResult.NetworkFailure("unused")

        override suspend fun addDirectSubscription(url: String): ApiResult<DirectImportSummary> =
            ApiResult.NetworkFailure("unused")

        override suspend fun refreshDirectSubscription(url: String): ApiResult<DirectImportSummary> =
            ApiResult.NetworkFailure("unused")

        override suspend fun deleteDirectSubscription(url: String) {
            val normalized = DirectSubscription.normalizeUrl(url)
            sources = sources.mapNotNull { source ->
                if (source.subscriptionUrl != normalized) {
                    source
                } else if (source.origins.size > 1) {
                    source.copy(origins = source.origins - SourceOrigin.DIRECT, subscriptionUrl = "")
                } else {
                    null
                }
            }
        }

        override suspend fun deleteDirectSource(id: String) {
            sources = sources.mapNotNull { source ->
                when {
                    source.id != id -> source
                    source.origins.size > 1 ->
                        source.copy(origins = source.origins - SourceOrigin.DIRECT, subscriptionUrl = "")
                    else -> null
                }
            }
        }

        override suspend fun currentDirectSubscriptions(): List<DirectSubscription> = emptyList()
    }
}
