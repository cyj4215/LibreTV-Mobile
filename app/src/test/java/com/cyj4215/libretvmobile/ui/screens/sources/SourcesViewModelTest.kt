package com.cyj4215.libretvmobile.ui.screens.sources

import com.cyj4215.libretvmobile.data.api.ApiResult
import com.cyj4215.libretvmobile.data.api.LiveChannel
import com.cyj4215.libretvmobile.data.api.LiveEpg
import com.cyj4215.libretvmobile.data.api.LiveSourceConfig
import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.api.SourceOrigin
import com.cyj4215.libretvmobile.data.api.UrlNormalizer
import com.cyj4215.libretvmobile.data.direct.DirectImportSummary
import com.cyj4215.libretvmobile.data.direct.DirectSubscription
import com.cyj4215.libretvmobile.data.local.SourceHealth
import com.cyj4215.libretvmobile.data.repository.LiveCatalog
import com.cyj4215.libretvmobile.data.repository.LiveRepository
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

    @Test
    fun importDirectJson_success_setsSummaryAndClearsBusy() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeSourcesRepository()
            repository.importResult = ApiResult.Success(
                DirectImportSummary(imported = 2, importedLive = 1, duplicates = 1),
            )
            val viewModel = SourcesViewModel(repository)
            advanceUntilIdle()

            var result: String? = "not-called"
            viewModel.importDirectJson("""{"sources":[]}""") { result = it }
            advanceUntilIdle()

            assertNull(result)
            val state = viewModel.state.value as SourcesUiState.Success
            assertEquals(
                "已导入 2 个点播源、已导入 1 个直播源，跳过 1 个重复源。",
                state.directSummary,
            )
            assertFalse(state.directBusy)
            assertNull(state.warning)
            assertEquals(listOf("""{"sources":[]}"""), repository.importInputs)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun importDirectJson_failure_reportsInlineErrorAndKeepsSources() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val existing = source("已有源", "https://server.example.com/api.php/provide/vod")
            val repository = FakeSourcesRepository(initial = listOf(existing))
            repository.importResult = ApiResult.ParseFailure("订阅内容格式不正确（缺少 sources 数组）")
            val viewModel = SourcesViewModel(repository)
            advanceUntilIdle()

            var result: String? = null
            viewModel.importDirectJson("{}") { result = it }
            advanceUntilIdle()

            assertEquals("订阅内容格式不正确（缺少 sources 数组）", result)
            val state = viewModel.state.value as SourcesUiState.Success
            assertFalse(state.directBusy)
            assertNull(state.directSummary)
            assertEquals("订阅内容格式不正确（缺少 sources 数组）", state.warning)
            assertEquals(listOf("已有源"), state.sources.map { it.name })
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun importDirectJson_blankInput_reportsInlineErrorWithoutCallingRepository() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeSourcesRepository()
            val viewModel = SourcesViewModel(repository)
            advanceUntilIdle()

            var result: String? = null
            viewModel.importDirectJson("   ") { result = it }
            advanceUntilIdle()

            assertEquals("请粘贴 LibreTV 源配置 JSON", result)
            assertTrue(repository.importInputs.isEmpty())
            val state = viewModel.state.value as SourcesUiState.Success
            assertFalse(state.directBusy)
            assertNull(state.warning)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun importDirectJson_beforeInitialLoad_reportsStateChangedWithoutCallingRepository() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeSourcesRepository()
            val viewModel = SourcesViewModel(repository)
            // The init load is still queued, so the ViewModel is in Loading (not Success).
            assertTrue(viewModel.state.value is SourcesUiState.Loading)

            var result: String? = null
            viewModel.importDirectJson("""{"sources":[]}""") { result = it }
            advanceUntilIdle()

            assertEquals("页面状态已变化，请重试", result)
            assertTrue(repository.importInputs.isEmpty())
            assertTrue(viewModel.state.value is SourcesUiState.Success)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun importDirectJson_whileBusy_reportsInProgressAndIgnoresSecondCall() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeSourcesRepository()
            repository.importResult = ApiResult.Success(DirectImportSummary(imported = 1))
            val gate = CompletableDeferred<Unit>()
            repository.directGate = gate
            val viewModel = SourcesViewModel(repository)
            advanceUntilIdle()

            var firstResult: String? = "not-called"
            viewModel.importDirectJson("""{"sources":[]}""") { firstResult = it }
            advanceUntilIdle()
            assertTrue((viewModel.state.value as SourcesUiState.Success).directBusy)

            var secondResult: String? = null
            viewModel.importDirectJson("""{"sources":[]}""") { secondResult = it }
            advanceUntilIdle()

            assertEquals("正在处理中，请稍候", secondResult)
            assertEquals(1, repository.importInputs.size)

            gate.complete(Unit)
            advanceUntilIdle()

            assertNull(firstResult)
            val state = viewModel.state.value as SourcesUiState.Success
            assertFalse(state.directBusy)
            assertEquals("已导入 1 个点播源。", state.directSummary)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun addDirectSubscription_blankUrl_reportsInlineErrorWithoutCallingRepository() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeSourcesRepository()
            val viewModel = SourcesViewModel(repository)
            advanceUntilIdle()

            var result: String? = null
            viewModel.addDirectSubscription(" ") { result = it }
            advanceUntilIdle()

            assertEquals("请输入订阅链接", result)
            assertTrue(repository.addedSubscriptionUrls.isEmpty())
            assertFalse((viewModel.state.value as SourcesUiState.Success).directBusy)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun addDirectSubscription_success_listsSubscriptionAndPrefixesName() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val url = "https://subs.example.com/list.json"
            val subscription = DirectSubscription(url, "测试订阅", 42L)
            val subscriptionSource = source(
                "订阅源",
                "https://direct.example.com/api.php/provide/vod",
                setOf(SourceOrigin.DIRECT),
            ).copy(subscriptionUrl = url)
            val repository = FakeSourcesRepository()
            repository.addDirectSubscriptionResult = ApiResult.Success(
                DirectImportSummary(
                    subscriptionName = "测试订阅",
                    imported = 1,
                    duplicates = 0,
                    subscriptionUrl = url,
                ),
            )
            repository.subscriptionToRecord = subscription
            repository.directSourcesForSubscription = listOf(subscriptionSource)
            val viewModel = SourcesViewModel(repository)
            advanceUntilIdle()

            var result: String? = "not-called"
            viewModel.addDirectSubscription(url) { result = it }
            advanceUntilIdle()

            assertNull(result)
            val state = viewModel.state.value as SourcesUiState.Success
            assertEquals(listOf(url), repository.addedSubscriptionUrls)
            assertEquals(listOf(subscription), state.directSubscriptions)
            assertEquals(listOf("订阅源"), state.sources.map { it.name })
            assertEquals("订阅「测试订阅」：已导入 1 个点播源。", state.directSummary)
            assertFalse(state.directBusy)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun addDirectSubscription_networkFailure_showsWarningAndKeepsExistingSources() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val existing = source("已有源", "https://server.example.com/api.php/provide/vod")
            val repository = FakeSourcesRepository(initial = listOf(existing))
            repository.addDirectSubscriptionResult = ApiResult.NetworkFailure("连接超时")
            val viewModel = SourcesViewModel(repository)
            advanceUntilIdle()

            var result: String? = null
            viewModel.addDirectSubscription("https://subs.example.com/list.json") { result = it }
            advanceUntilIdle()

            assertEquals("连接超时", result)
            val state = viewModel.state.value as SourcesUiState.Success
            assertEquals("连接超时", state.warning)
            assertNull(state.directSummary)
            assertFalse(state.directBusy)
            assertEquals(listOf("已有源"), state.sources.map { it.name })
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun refreshDirectSubscription_failure_keepsOldSourcesAndShowsWarning() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val url = "https://subs.example.com/list.json"
            val subscription = DirectSubscription(url, "测试订阅", 42L)
            val subscriptionSource = source(
                "订阅源",
                "https://direct.example.com/api.php/provide/vod",
                setOf(SourceOrigin.DIRECT),
            ).copy(subscriptionUrl = url)
            val repository = FakeSourcesRepository(initial = listOf(subscriptionSource)).apply {
                directSubscriptions = listOf(subscription)
                refreshDirectSubscriptionResult = ApiResult.HttpFailure(500, "服务器错误")
            }
            val viewModel = SourcesViewModel(repository)
            advanceUntilIdle()

            viewModel.refreshDirectSubscription(url)
            advanceUntilIdle()

            assertEquals(listOf(url), repository.refreshedSubscriptionUrls)
            val state = viewModel.state.value as SourcesUiState.Success
            assertEquals("服务器错误", state.warning)
            assertNull(state.directSummary)
            assertFalse(state.directBusy)
            assertEquals(listOf("订阅源"), state.sources.map { it.name })
            assertEquals(listOf(subscription), state.directSubscriptions)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun deleteDirectSubscription_marksBusyAndReloadsSubscriptionsAndSources() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val url = "https://subs.example.com/list.json"
            val subscription = DirectSubscription(url, "测试订阅", 42L)
            val subscriptionSource = source(
                "订阅源",
                "https://direct.example.com/api.php/provide/vod",
                setOf(SourceOrigin.DIRECT),
            ).copy(subscriptionUrl = url)
            val repository = FakeSourcesRepository(initial = listOf(subscriptionSource)).apply {
                directSubscriptions = listOf(subscription)
                directGate = CompletableDeferred()
            }
            val viewModel = SourcesViewModel(repository)
            advanceUntilIdle()

            viewModel.deleteDirectSubscription(url)
            advanceUntilIdle()
            assertTrue((viewModel.state.value as SourcesUiState.Success).directBusy)

            repository.directGate?.complete(Unit)
            advanceUntilIdle()

            val state = viewModel.state.value as SourcesUiState.Success
            assertEquals(listOf(url), repository.deletedSubscriptionUrls)
            assertTrue(state.directSubscriptions.isEmpty())
            assertTrue(state.sources.isEmpty())
            assertFalse(state.directBusy)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun deleteDirectSubscription_whileBusy_isIgnored() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val url = "https://subs.example.com/list.json"
            val repository = FakeSourcesRepository().apply {
                importResult = ApiResult.Success(DirectImportSummary(imported = 1))
                directGate = CompletableDeferred()
            }
            val viewModel = SourcesViewModel(repository)
            advanceUntilIdle()

            viewModel.importDirectJson("""{"sources":[]}""")
            advanceUntilIdle()

            viewModel.deleteDirectSubscription(url)
            advanceUntilIdle()

            assertTrue(repository.deletedSubscriptionUrls.isEmpty())
            assertTrue((viewModel.state.value as SourcesUiState.Success).directBusy)

            repository.directGate?.complete(Unit)
            advanceUntilIdle()
            assertFalse((viewModel.state.value as SourcesUiState.Success).directBusy)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun deleteDirectSource_removesSourceAndReloads() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val server = source("服务端源", "https://server.example.com/api.php/provide/vod")
            val direct = source(
                "直连源",
                "https://direct.example.com/api.php/provide/vod",
                setOf(SourceOrigin.DIRECT),
            )
            val repository = FakeSourcesRepository(initial = listOf(server, direct))
            val viewModel = SourcesViewModel(repository)
            advanceUntilIdle()

            viewModel.deleteDirectSource(direct.id)
            advanceUntilIdle()

            assertEquals(listOf(direct.id), repository.deletedDirectSourceIds)
            val state = viewModel.state.value as SourcesUiState.Success
            assertEquals(listOf("服务端源"), state.sources.map { it.name })
            assertFalse(state.directBusy)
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

    @Test
    fun successState_carriesLiveSourcesFromLiveRepository() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val subscriptionUrl = "https://subs.example.com/list.json"
            val live = LiveSourceConfig(
                id = "live-1",
                name = "订阅直播",
                url = "https://live.example.com/1.m3u",
                origins = setOf(SourceOrigin.DIRECT),
                subscriptionUrl = subscriptionUrl,
            )
            val repository = FakeSourcesRepository()
            val liveRepository = FakeLiveRepository(current = listOf(live))
            val viewModel = SourcesViewModel(repository, liveRepository)
            advanceUntilIdle()

            val state = viewModel.state.value as SourcesUiState.Success
            assertEquals(listOf(live), state.liveSources)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun successState_withoutLiveRepository_hasEmptyLiveSources() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeSourcesRepository()
            val viewModel = SourcesViewModel(repository)
            advanceUntilIdle()

            val state = viewModel.state.value as SourcesUiState.Success
            assertTrue(state.liveSources.isEmpty())
        } finally {
            Dispatchers.resetMain()
        }
    }

    private class FakeLiveRepository(
        private val current: List<LiveSourceConfig>,
    ) : LiveRepository {
        override suspend fun currentSources(): List<LiveSourceConfig> = current
        override suspend fun refreshSourcesFromServer(): ApiResult<List<LiveSourceConfig>> =
            ApiResult.Success(current)
        override suspend fun addManualSource(name: String, url: String, epg: String?) = Unit
        override suspend fun updateManualSource(id: String, name: String, url: String, epg: String?) = Unit
        override suspend fun deleteManualSource(id: String) = Unit
        override suspend fun deleteDirectSource(id: String) = Unit
        override suspend fun setSourceEnabled(id: String, enabled: Boolean) = Unit
        override suspend fun loadCatalog(force: Boolean): ApiResult<LiveCatalog> =
            ApiResult.Success(LiveCatalog(emptyList(), emptyList(), 0))
        override suspend fun loadEpg(
            source: LiveSourceConfig,
            channel: LiveChannel,
        ): ApiResult<LiveEpg> = ApiResult.NetworkFailure("unused")
        override suspend fun favorites(): Set<String> = emptySet()
        override suspend fun setFavorite(channelUrl: String, favorite: Boolean) = Unit
        override suspend fun lastChannel(): LiveChannel? = null
        override suspend fun rememberChannel(channel: LiveChannel) = Unit
    }

    private class FakeSourcesRepository(
        initial: List<SourceConfig> = emptyList(),
        private val refreshed: List<SourceConfig> = initial,
    ) : SourcesRepository {
        private var sources = initial
        private val healthState = MutableStateFlow<Map<String, SourceHealth>>(emptyMap())
        var testResult: ApiResult<SourceHealth> = ApiResult.NetworkFailure("unused")
        var testResults: Map<String, ApiResult<SourceHealth>> = emptyMap()
        var testGate: CompletableDeferred<Unit>? = null
        var testGates: Map<String, CompletableDeferred<Unit>> = emptyMap()
        val testedIds = mutableListOf<String>()
        var importResult: ApiResult<DirectImportSummary> = ApiResult.Success(DirectImportSummary())
        var addDirectSubscriptionResult: ApiResult<DirectImportSummary> =
            ApiResult.Success(DirectImportSummary())
        var refreshDirectSubscriptionResult: ApiResult<DirectImportSummary> =
            ApiResult.Success(DirectImportSummary())
        var directGate: CompletableDeferred<Unit>? = null
        var directSubscriptions: List<DirectSubscription> = emptyList()
        var subscriptionToRecord: DirectSubscription? = null
        var directSourcesForSubscription: List<SourceConfig> = emptyList()
        val importInputs = mutableListOf<String>()
        val addedSubscriptionUrls = mutableListOf<String>()
        val refreshedSubscriptionUrls = mutableListOf<String>()
        val deletedSubscriptionUrls = mutableListOf<String>()
        val deletedDirectSourceIds = mutableListOf<String>()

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

        override suspend fun importDirectSources(text: String): ApiResult<DirectImportSummary> {
            importInputs += text
            directGate?.await()
            return importResult
        }

        override suspend fun addDirectSubscription(url: String): ApiResult<DirectImportSummary> {
            addedSubscriptionUrls += url
            directGate?.await()
            return recordSubscriptionOnSuccess(addDirectSubscriptionResult)
        }

        override suspend fun refreshDirectSubscription(url: String): ApiResult<DirectImportSummary> {
            refreshedSubscriptionUrls += url
            directGate?.await()
            return recordSubscriptionOnSuccess(refreshDirectSubscriptionResult)
        }

        private fun recordSubscriptionOnSuccess(
            result: ApiResult<DirectImportSummary>,
        ): ApiResult<DirectImportSummary> {
            if (result !is ApiResult.Success) return result
            val subscription = subscriptionToRecord ?: return result
            directSubscriptions = directSubscriptions.filterNot { it.url == subscription.url } + subscription
            val fresh = directSourcesForSubscription.map { it.copy(subscriptionUrl = subscription.url) }
            val remaining = sources.filterNot {
                SourceOrigin.DIRECT in it.origins && it.subscriptionUrl == subscription.url
            }
            sources = remaining.filterNot { existing -> fresh.any { it.id == existing.id } } + fresh
            return result
        }

        override suspend fun deleteDirectSubscription(url: String) {
            deletedSubscriptionUrls += url
            directGate?.await()
            val normalized = DirectSubscription.normalizeUrl(url)
            directSubscriptions = directSubscriptions.filterNot { it.url == normalized }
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
            deletedDirectSourceIds += id
            sources = sources.mapNotNull { source ->
                when {
                    source.id != id -> source
                    source.origins.size > 1 ->
                        source.copy(origins = source.origins - SourceOrigin.DIRECT, subscriptionUrl = "")
                    else -> null
                }
            }
        }

        override suspend fun currentDirectSubscriptions(): List<DirectSubscription> = directSubscriptions
    }
}
