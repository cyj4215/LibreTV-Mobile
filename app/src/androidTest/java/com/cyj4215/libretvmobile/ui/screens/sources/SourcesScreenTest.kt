package com.cyj4215.libretvmobile.ui.screens.sources

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.cyj4215.libretvmobile.data.api.LiveSourceConfig
import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.api.SourceOrigin
import com.cyj4215.libretvmobile.data.direct.DirectSubscription
import com.cyj4215.libretvmobile.data.direct.RecommendedDirectSubscriptions
import com.cyj4215.libretvmobile.data.local.SourceHealth
import com.cyj4215.libretvmobile.ui.LibreTvMobileTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SourcesScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun sourceRow_showsHealthLabel() {
        val source = source("手动源", origins = setOf(SourceOrigin.MANUAL))
        composeRule.setContent {
            LibreTvMobileTheme {
                SourcesScreen(
                    state = SourcesUiState.Success(
                        sources = listOf(source),
                        healthBySourceId = mapOf(
                            source.id to SourceHealth(
                                lastCheckedAt = 2_000L,
                                lastSuccessAt = 2_000L,
                            ),
                        ),
                    ),
                )
            }
        }

        composeRule.onNodeWithText("可用").assertIsDisplayed()
    }

    @Test
    fun manualSource_showsEditAndDelete() {
        val source = source("手动源", origins = setOf(SourceOrigin.MANUAL))
        composeRule.setContent {
            LibreTvMobileTheme {
                SourcesScreen(state = SourcesUiState.Success(sources = listOf(source)))
            }
        }

        composeRule.onNodeWithText("编辑").assertIsDisplayed()
        composeRule.onNodeWithText("删除").assertIsDisplayed()
    }

    @Test
    fun serverSource_hidesDelete() {
        val source = source("服务端源", origins = setOf(SourceOrigin.SERVER_DEFAULT))
        composeRule.setContent {
            LibreTvMobileTheme {
                SourcesScreen(state = SourcesUiState.Success(sources = listOf(source)))
            }
        }

        composeRule.onNodeWithText("删除").assertDoesNotExist()
    }

    @Test
    fun testAll_buttonInvokesCallback() {
        val source = source("服务端源", origins = setOf(SourceOrigin.SERVER_DEFAULT))
        var clicks = 0
        composeRule.setContent {
            LibreTvMobileTheme {
                SourcesScreen(
                    state = SourcesUiState.Success(sources = listOf(source)),
                    onTestAll = { clicks += 1 },
                )
            }
        }

        composeRule.onNodeWithText("测试全部").assertIsDisplayed().performClick()
        assertEquals(1, clicks)
    }

    @Test
    fun testAll_inProgress_showsTestingLabelAndDisablesButtons() {
        val pending = source("待测源", origins = setOf(SourceOrigin.SERVER_DEFAULT))
        val finished = source("已测源", origins = setOf(SourceOrigin.SERVER_DEFAULT))
        var testAllClicks = 0
        var singleTestClicks = 0
        composeRule.setContent {
            LibreTvMobileTheme {
                SourcesScreen(
                    state = SourcesUiState.Success(
                        sources = listOf(pending, finished),
                        testingIds = setOf(pending.id),
                        testingAll = true,
                    ),
                    onTest = { singleTestClicks += 1 },
                    onTestAll = { testAllClicks += 1 },
                )
            }
        }

        composeRule.onNodeWithText("正在测试…").assertIsDisplayed().assertIsNotEnabled()
        composeRule.onNodeWithText("测试中…").assertIsNotEnabled()
        composeRule.onNodeWithText("测试").assertIsNotEnabled()
        assertEquals(0, testAllClicks)
        assertEquals(0, singleTestClicks)
    }

    @Test
    fun singleTestInProgress_disablesTestAll() {
        val testing = source("测试中的源", origins = setOf(SourceOrigin.SERVER_DEFAULT))
        composeRule.setContent {
            LibreTvMobileTheme {
                SourcesScreen(
                    state = SourcesUiState.Success(
                        sources = listOf(testing),
                        testingIds = setOf(testing.id),
                    ),
                )
            }
        }

        composeRule.onNodeWithText("测试全部").assertIsNotEnabled()
        composeRule.onNodeWithText("测试中…").assertIsNotEnabled()
    }

    @Test
    fun emptySources_disablesTestAll() {
        composeRule.setContent {
            LibreTvMobileTheme {
                SourcesScreen(state = SourcesUiState.Success(sources = emptyList()))
            }
        }

        composeRule.onNodeWithText("测试全部").assertIsNotEnabled()
    }

    @Test
    fun emptySources_showsUserFriendlyEmptyCopyWithoutInternalConfig() {
        composeRule.setContent {
            LibreTvMobileTheme {
                SourcesScreen(state = SourcesUiState.Success(sources = emptyList()))
            }
        }

        composeRule.onNodeWithText("还没有可用的点播片源").assertIsDisplayed()
        composeRule.onNodeWithText(
            "可以在上方导入直连片源，点击右上角“添加”手动填写 CMS API 地址，或在服务端配置默认片源后刷新。",
        ).assertIsDisplayed()
    }

    @Test
    fun directSection_empty_showsImportGuideAndButton() {
        composeRule.setContent {
            LibreTvMobileTheme {
                SourcesScreen(state = SourcesUiState.Success(sources = emptyList()))
            }
        }
        composeRule.onNodeWithText("直连片源").assertIsDisplayed()
        composeRule.onNodeWithText("还没有直连片源。粘贴 LibreTV / TVBOX / 接口目录 JSON，或添加订阅链接导入。").assertIsDisplayed()
        composeRule.onNodeWithText("导入配置").assertIsDisplayed()
    }

    @Test
    fun directSource_showsDirectBadgeHttpWarningAndDeletes() {
        val direct = SourceConfig(
            id = "direct-1",
            key = "direct-1",
            name = "直连源",
            url = "http://direct.example.com/api.php/provide/vod",
            origins = setOf(SourceOrigin.DIRECT),
        )
        var deletedId: String? = null
        composeRule.setContent {
            LibreTvMobileTheme {
                SourcesScreen(
                    state = SourcesUiState.Success(sources = listOf(direct)),
                    onDeleteDirectSource = { deletedId = it },
                )
            }
        }
        composeRule.onNodeWithText("直连").assertIsDisplayed()
        composeRule.onNodeWithText("兼容 LibreTV 源配置、TVBOX 与接口目录；搜索时由手机直连苹果CMS接口，不经过服务端；导入的直播源会进入直播源列表。").assertIsDisplayed()
        composeRule.onNodeWithText("HTTP 地址不加密").assertIsDisplayed()
        composeRule.onAllNodesWithText("删除")[0].performClick()
        composeRule.onNodeWithText("删除片源").assertIsDisplayed()
        composeRule.onAllNodesWithText("删除")
            .fetchSemanticsNodes()
            .lastIndex
            .let { last -> composeRule.onAllNodesWithText("删除")[last].performClick() }
        assertEquals("direct-1", deletedId)
    }

    @Test
    fun importDialog_validatesAndShowsInlineError() {
        var capturedText: String? = null
        composeRule.setContent {
            LibreTvMobileTheme {
                SourcesScreen(
                    state = SourcesUiState.Success(sources = emptyList()),
                    onImportDirectJson = { text, onResult ->
                        capturedText = text
                        onResult("订阅内容格式不正确（缺少 sources 数组）")
                    },
                )
            }
        }
        composeRule.onNodeWithText("导入配置").performClick()
        composeRule.onNodeWithText("导入直连片源").assertIsDisplayed()
        composeRule.onNodeWithText("源配置 JSON（LibreTV / TVBOX / 接口目录）").assertIsDisplayed()
        composeRule.onNodeWithText("导入").performClick()
        composeRule.onNodeWithText("请粘贴源配置 JSON").assertIsDisplayed()
        composeRule.onNodeWithTag("direct-json-input").performTextInput("{\"sources\":[]}")
        composeRule.onNodeWithText("导入").performClick()
        composeRule.onNodeWithText("订阅内容格式不正确（缺少 sources 数组）").assertIsDisplayed()
        assertEquals("{\"sources\":[]}", capturedText)
    }

    @Test
    fun mergedManualDirectSource_hidesEditAndExplainsSharedDelete() {
        val merged = SourceConfig(
            id = "merged-1",
            key = "merged-1",
            name = "合并源",
            url = "https://merged.example.com/api.php/provide/vod",
            origins = setOf(SourceOrigin.MANUAL, SourceOrigin.DIRECT),
        )
        composeRule.setContent {
            LibreTvMobileTheme {
                SourcesScreen(state = SourcesUiState.Success(sources = listOf(merged)))
            }
        }
        assertEquals(0, composeRule.onAllNodesWithText("编辑").fetchSemanticsNodes().size)
        composeRule.onNodeWithText("删除").performClick()
        composeRule.onNodeWithText("将移除「合并源」的直连来源，不影响其他来源与服务端片源。").assertIsDisplayed()
    }

    @Test
    fun subscriptionHeader_showsMetaInvokesRefreshAndDelete() {
        val url = "https://subs.example.com/list.json"
        val subscription = DirectSubscription(url = url, name = "演示订阅", lastSyncedAt = 0L)
        val direct = SourceConfig(
            id = "direct-sub",
            key = "direct-sub",
            name = "订阅源",
            url = "https://cms.example.com/api.php/provide/vod",
            origins = setOf(SourceOrigin.DIRECT),
            subscriptionUrl = url,
        )
        var refreshed: String? = null
        var deletedSubscription: String? = null
        composeRule.setContent {
            LibreTvMobileTheme {
                SourcesScreen(
                    state = SourcesUiState.Success(
                        sources = listOf(direct),
                        directSubscriptions = listOf(subscription),
                        liveSources = listOf(
                            LiveSourceConfig(
                                id = "live-sub",
                                name = "订阅直播",
                                url = "https://live.example.com/sub.m3u",
                                origins = setOf(SourceOrigin.DIRECT),
                                subscriptionUrl = url,
                            ),
                            LiveSourceConfig(
                                id = "live-other",
                                name = "其他直播",
                                url = "https://live.example.com/other.m3u",
                                origins = setOf(SourceOrigin.DIRECT),
                                subscriptionUrl = "https://subs.example.com/other.json",
                            ),
                        ),
                    ),
                    onRefreshDirectSubscription = { refreshed = it },
                    onDeleteDirectSubscription = { deletedSubscription = it },
                )
            }
        }
        composeRule.onNodeWithText("演示订阅").assertIsDisplayed()
        composeRule.onNodeWithText("直连 · 订阅").assertIsDisplayed()
        composeRule.onNodeWithText("subs.example.com · 点播 1 个 · 直播 1 个 · 尚未同步").assertIsDisplayed()
        composeRule.onAllNodesWithText("刷新")
            .fetchSemanticsNodes()
            .lastIndex
            .let { last -> composeRule.onAllNodesWithText("刷新")[last].performClick() }
        assertEquals(url, refreshed)
        composeRule.onAllNodesWithText("删除")[0].performClick()
        composeRule.onNodeWithText("删除直连订阅").assertIsDisplayed()
        composeRule.onAllNodesWithText("删除")
            .fetchSemanticsNodes()
            .lastIndex
            .let { last -> composeRule.onAllNodesWithText("删除")[last].performClick() }
        assertEquals(url, deletedSubscription)
    }

    @Test
    fun subscriptionHeader_omitsLiveCountWhenNoLiveSources() {
        val url = "https://subs.example.com/list.json"
        val subscription = DirectSubscription(url = url, name = "无直播订阅", lastSyncedAt = 0L)
        val direct = SourceConfig(
            id = "direct-sub",
            key = "direct-sub",
            name = "订阅源",
            url = "https://cms.example.com/api.php/provide/vod",
            origins = setOf(SourceOrigin.DIRECT),
            subscriptionUrl = url,
        )
        composeRule.setContent {
            LibreTvMobileTheme {
                SourcesScreen(
                    state = SourcesUiState.Success(
                        sources = listOf(direct),
                        directSubscriptions = listOf(subscription),
                        liveSources = listOf(
                            LiveSourceConfig(
                                id = "live-other",
                                name = "其他直播",
                                url = "https://live.example.com/other.m3u",
                                origins = setOf(SourceOrigin.DIRECT),
                                subscriptionUrl = "https://subs.example.com/other.json",
                            ),
                        ),
                    ),
                )
            }
        }
        composeRule.onNodeWithText("subs.example.com · 点播 1 个 · 尚未同步").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("直播 0 个", substring = true).fetchSemanticsNodes().size)
    }

    @Test
    fun importDialog_subscriptionModeValidatesAndSubmitsUrl() {
        var capturedUrl: String? = null
        composeRule.setContent {
            LibreTvMobileTheme {
                SourcesScreen(
                    state = SourcesUiState.Success(sources = emptyList()),
                    onAddDirectSubscription = { url, onResult ->
                        capturedUrl = url
                        onResult(null)
                    },
                )
            }
        }
        composeRule.onNodeWithText("导入配置").performClick()
        composeRule.onNodeWithText("订阅链接").performClick()
        composeRule.onAllNodesWithText("添加")
            .fetchSemanticsNodes()
            .lastIndex
            .let { last -> composeRule.onAllNodesWithText("添加")[last].performClick() }
        composeRule.onNodeWithText("请输入订阅链接").assertIsDisplayed()
        composeRule.onNodeWithTag("direct-url-input")
            .performTextInput("https://subs.example.com/list.json")
        composeRule.onAllNodesWithText("添加")
            .fetchSemanticsNodes()
            .lastIndex
            .let { last -> composeRule.onAllNodesWithText("添加")[last].performClick() }
        assertEquals("https://subs.example.com/list.json", capturedUrl)
    }

    @Test
    fun recommendedSection_showsHeaderDisclaimerAndTwoEntries() {
        composeRule.setContent {
            LibreTvMobileTheme {
                SourcesScreen(state = SourcesUiState.Success(sources = emptyList()))
            }
        }
        composeRule.onAllNodesWithText("推荐订阅").fetchSemanticsNodes().let { nodes ->
            assertEquals(1, nodes.size)
        }
        composeRule.onNodeWithText("推荐订阅").assertIsDisplayed()
        composeRule.onNodeWithText("由第三方社区维护，与 LibreTV Mobile 无关；可用性随时间变化。").assertIsDisplayed()
        assertEquals(2, RecommendedDirectSubscriptions.entries.size)
        RecommendedDirectSubscriptions.entries.forEach { entry ->
            composeRule.onNodeWithText(entry.name).assertIsDisplayed()
            composeRule.onNodeWithText(entry.note).assertIsDisplayed()
        }
        assertEquals(
            2,
            composeRule.onAllNodesWithText("添加订阅").fetchSemanticsNodes().size,
        )
    }

    @Test
    fun recommendedSection_clickAddInvokesCallbackWithEntryUrl() {
        var addedUrl: String? = null
        composeRule.setContent {
            LibreTvMobileTheme {
                SourcesScreen(
                    state = SourcesUiState.Success(sources = emptyList()),
                    onAddRecommendedSubscription = { addedUrl = it },
                )
            }
        }
        val entry = RecommendedDirectSubscriptions.entries.last()
        composeRule.onNodeWithText(entry.name).assertIsDisplayed()
        assertEquals(null, addedUrl)
        val addButtons = composeRule.onAllNodesWithText("添加订阅")
        assertEquals(2, addButtons.fetchSemanticsNodes().size)
        addButtons[1].performClick()
        assertEquals(entry.url, addedUrl)
    }

    @Test
    fun recommendedSection_alreadyAdded_showsAddedDisabled() {
        val existing = RecommendedDirectSubscriptions.entries.first()
        val subscription = DirectSubscription(url = existing.url + "/", name = "已添加订阅")
        composeRule.setContent {
            LibreTvMobileTheme {
                SourcesScreen(
                    state = SourcesUiState.Success(
                        sources = emptyList(),
                        directSubscriptions = listOf(subscription),
                    ),
                )
            }
        }
        composeRule.onNodeWithText("已添加").assertIsDisplayed().assertIsNotEnabled()
        assertEquals(
            1,
            composeRule.onAllNodesWithText("添加订阅").fetchSemanticsNodes().size,
        )
    }

    @Test
    fun recommendedSection_busy_disablesAndShowsProcessing() {
        val subscription = DirectSubscription(
            url = "https://subs.example.com/list.json",
            name = "演示订阅",
        )
        composeRule.setContent {
            LibreTvMobileTheme {
                SourcesScreen(
                    state = SourcesUiState.Success(
                        sources = emptyList(),
                        directSubscriptions = listOf(subscription),
                        directBusy = true,
                    ),
                )
            }
        }
        val processing = composeRule.onAllNodesWithText("处理中…")
        val count = processing.fetchSemanticsNodes().size
        // 导入配置 + 2 条推荐订阅（订阅行按钮为「刷新」，不显示「处理中…」）。
        assertEquals(3, count)
        for (i in 0 until count) {
            processing[i].assertIsNotEnabled()
        }
        composeRule.onNodeWithText("已添加").assertDoesNotExist()
        composeRule.onNodeWithText("添加订阅").assertDoesNotExist()
    }

    @Test
    fun importDialog_showsClipboardPasteButton() {
        composeRule.setContent {
            LibreTvMobileTheme {
                SourcesScreen(state = SourcesUiState.Success(sources = emptyList()))
            }
        }
        composeRule.onNodeWithText("导入配置").performClick()
        composeRule.onNodeWithText("导入直连片源").assertIsDisplayed()
        composeRule.onNodeWithText("从剪贴板粘贴").assertIsDisplayed()
    }

    private fun source(
        name: String,
        origins: Set<SourceOrigin>,
    ): SourceConfig = SourceConfig(
        id = "source-$name",
        key = "source-$name",
        name = name,
        url = "https://source.example.com/api.php/provide/vod",
        origins = origins,
    )
}
