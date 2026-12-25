package com.cyj4215.libretvmobile.ui.screens.live

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.cyj4215.libretvmobile.data.api.LiveSourceConfig
import com.cyj4215.libretvmobile.data.api.SourceOrigin
import com.cyj4215.libretvmobile.ui.LibreTvMobileTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class LiveSourcesScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun emptyLiveSources_showAddEntryAndDialog() {
        composeRule.setContent {
            LibreTvMobileTheme {
                LiveSourcesScreen(
                    state = LiveSourcesUiState.Success(emptyList()),
                )
            }
        }

        composeRule.onNodeWithText("还没有直播源").assertIsDisplayed()
        composeRule.onNodeWithText(
            "可以点击下方“添加直播源”手动填写 M3U 订阅地址，或在服务端配置默认直播源后刷新。",
        ).assertIsDisplayed()
        composeRule.onNodeWithText("添加直播源").performClick()
        composeRule.onNodeWithText("M3U 地址").assertIsDisplayed()
        composeRule.onNodeWithText("EPG 地址（可选）").assertIsDisplayed()
    }

    @Test
    fun manualSource_showsEditAndDelete_serverSourceHidesThem() {
        val manual = liveSource("manual", "手动直播", "https://live.example/manual.m3u")
        val server = liveSource("server", "服务端直播", "https://live.example/server.m3u")
            .copy(origins = setOf(SourceOrigin.SERVER_DEFAULT))
        composeRule.setContent {
            LibreTvMobileTheme {
                LiveSourcesScreen(state = LiveSourcesUiState.Success(listOf(manual, server)))
            }
        }

        composeRule.onNodeWithText("手动直播").assertIsDisplayed()
        composeRule.onNodeWithText("服务端直播").assertIsDisplayed()
        composeRule.onAllNodesWithText("编辑").assertCountEquals(1)
        composeRule.onAllNodesWithText("删除").assertCountEquals(1)
    }

    @Test
    fun editManualSource_prefillsFieldsAndSavesChanges() {
        val manual = liveSource(
            id = "manual",
            name = "手动直播",
            url = "https://live.example/manual.m3u",
            epg = "https://e/manual.xml",
        )
        var saved: List<String?>? = null
        composeRule.setContent {
            LibreTvMobileTheme {
                LiveSourcesScreen(
                    state = LiveSourcesUiState.Success(listOf(manual)),
                    onUpdateManual = { id, name, url, epg ->
                        saved = listOf(id, name, url, epg)
                    },
                )
            }
        }

        composeRule.onNodeWithText("编辑").performClick()
        composeRule.onNodeWithText("编辑直播源").assertIsDisplayed()
        composeRule.onNodeWithText("https://live.example/manual.m3u").assertIsDisplayed()
        composeRule.onNodeWithText("https://e/manual.xml").assertIsDisplayed()
        composeRule.onNodeWithText("保存").performClick()

        assertEquals(
            listOf("manual", "手动直播", "https://live.example/manual.m3u", "https://e/manual.xml"),
            saved,
        )
    }

    @Test
    fun deleteManualSource_requiresConfirmation() {
        val manual = liveSource("manual", "手动直播", "https://live.example/manual.m3u")
        var deleted: String? = null
        composeRule.setContent {
            LibreTvMobileTheme {
                LiveSourcesScreen(
                    state = LiveSourcesUiState.Success(listOf(manual)),
                    onDeleteManual = { deleted = it },
                )
            }
        }

        composeRule.onNodeWithText("删除").performClick()
        composeRule.onNodeWithText("删除直播源").assertIsDisplayed()
        assertNull(deleted)

        composeRule.onNodeWithText("确认删除").performClick()

        assertEquals("manual", deleted)
    }

    @Test
    fun directOnlySource_showsDirectBadge_deleteOnlyAndDirectConfirm() {
        val direct = liveSource("direct", "直连直播", "https://live.example/direct.m3u")
            .copy(origins = setOf(SourceOrigin.DIRECT))
        var deletedManual: String? = null
        var deletedDirect: String? = null
        composeRule.setContent {
            LibreTvMobileTheme {
                LiveSourcesScreen(
                    state = LiveSourcesUiState.Success(listOf(direct)),
                    onDeleteManual = { deletedManual = it },
                    onDeleteDirect = { deletedDirect = it },
                )
            }
        }

        composeRule.onNodeWithText("直连直播").assertIsDisplayed()
        composeRule.onNodeWithText("直连").assertIsDisplayed()
        composeRule.onAllNodesWithText("编辑").assertCountEquals(0)
        composeRule.onAllNodesWithText("删除").assertCountEquals(1)
        composeRule.onNodeWithText("删除").performClick()
        composeRule.onNodeWithText("删除直播源").assertIsDisplayed()
        composeRule.onNodeWithText(
            "将从本机移除直连导入的「直连直播」。若该源同时由服务端或订阅下发，仅移除直连部分。",
        ).assertIsDisplayed()
        composeRule.onNodeWithText("确认删除").performClick()

        assertEquals("direct", deletedDirect)
        assertNull(deletedManual)
    }

    @Test
    fun mergedDirectAndManualSource_showsBothBadgesAndDispatchesManualDelete() {
        val merged = liveSource("merged", "合并直播", "https://live.example/merged.m3u")
            .copy(origins = setOf(SourceOrigin.SERVER_DEFAULT, SourceOrigin.MANUAL, SourceOrigin.DIRECT))
        var deletedManual: String? = null
        var deletedDirect: String? = null
        composeRule.setContent {
            LibreTvMobileTheme {
                LiveSourcesScreen(
                    state = LiveSourcesUiState.Success(listOf(merged)),
                    onDeleteManual = { deletedManual = it },
                    onDeleteDirect = { deletedDirect = it },
                )
            }
        }

        composeRule.onNodeWithText("服务端 · 手动 · 直连").assertIsDisplayed()
        composeRule.onAllNodesWithText("编辑").assertCountEquals(1)
        composeRule.onNodeWithText("删除").performClick()
        composeRule.onNodeWithText(
            "将从本机移除「合并直播」。若该源同时由服务端或订阅下发，仅移除手动添加部分。",
        ).assertIsDisplayed()
        composeRule.onNodeWithText("确认删除").performClick()

        assertEquals("merged", deletedManual)
        assertNull(deletedDirect)
    }

    @Test
    fun directAndServerSource_showsDirectLabelAndHidesEdit() {
        val directAndServer = liveSource("server-direct", "服务端直连", "https://live.example/sd.m3u")
            .copy(origins = setOf(SourceOrigin.SERVER_DEFAULT, SourceOrigin.DIRECT))
        composeRule.setContent {
            LibreTvMobileTheme {
                LiveSourcesScreen(state = LiveSourcesUiState.Success(listOf(directAndServer)))
            }
        }

        composeRule.onNodeWithText("服务端 · 直连").assertIsDisplayed()
        composeRule.onAllNodesWithText("编辑").assertCountEquals(0)
        composeRule.onAllNodesWithText("删除").assertCountEquals(1)
    }

    private fun liveSource(
        id: String,
        name: String,
        url: String,
        epg: String? = null,
    ): LiveSourceConfig = LiveSourceConfig(
        id = id,
        name = name,
        url = url,
        epg = epg,
    )
}
