package com.cyj4215.libretvmobile.data.repository

import com.cyj4215.libretvmobile.data.api.LiveSourceConfig
import com.cyj4215.libretvmobile.data.api.SourceOrigin
import com.cyj4215.libretvmobile.data.api.UrlNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveSourceMergerTest {
    @Test
    fun merge_sameCanonicalUrl_preservesManualDisabledStateAndOrigins() {
        val url = "https://live.example/list.m3u"
        val server = LiveSourceConfig(
            id = "server",
            name = "服务器直播",
            url = url,
            origins = setOf(SourceOrigin.SERVER_DEFAULT),
        )
        val manual = LiveSourceConfig(
            id = "manual",
            name = "手动直播",
            url = url,
            enabled = false,
            origins = setOf(SourceOrigin.MANUAL),
        )

        val merged = LiveSourceMerger.merge(
            current = listOf(manual),
            serverDefaults = listOf(server),
            subscriptionSources = emptyList(),
            manual = listOf(manual),
        )

        assertEquals(1, merged.size)
        assertFalse(merged.single().enabled)
        assertTrue(merged.single().origins.contains(SourceOrigin.SERVER_DEFAULT))
        assertTrue(merged.single().origins.contains(SourceOrigin.MANUAL))
    }

    @Test
    fun merge_removesServerSourceThatNoLongerExistsButKeepsManual() {
        val oldServer = LiveSourceConfig(
            id = "old",
            name = "旧服务器源",
            url = "https://live.example/old.m3u",
            origins = setOf(SourceOrigin.SERVER_DEFAULT),
        )
        val manual = LiveSourceConfig(
            id = "manual",
            name = "手动源",
            url = "https://live.example/manual.m3u",
            origins = setOf(SourceOrigin.MANUAL),
        )

        val merged = LiveSourceMerger.merge(
            current = listOf(oldServer, manual),
            serverDefaults = emptyList(),
            subscriptionSources = emptyList(),
            manual = listOf(manual),
        )

        assertEquals(listOf(manual.copy(id = UrlNormalizer.sourceId(manual.url))), merged)
    }

    @Test
    fun merge_serverEntrySameUrlAsDirect_keepsDirectOriginAndSubscriptionUrl() {
        val url = "https://live.example/shared.m3u"
        val direct = LiveSourceConfig(
            id = "direct",
            name = "直连直播",
            url = url,
            origins = setOf(SourceOrigin.DIRECT),
            sortOrder = 2,
            subscriptionUrl = "https://subs.example.com/list.json",
        )
        val server = LiveSourceConfig(
            id = "server",
            name = "服务器直播",
            url = url,
            enabled = false,
            sortOrder = 5,
            origins = setOf(SourceOrigin.SERVER_DEFAULT),
        )

        val merged = LiveSourceMerger.merge(
            current = listOf(direct),
            serverDefaults = listOf(server),
            subscriptionSources = emptyList(),
            manual = emptyList(),
            direct = listOf(direct),
        )

        assertEquals(1, merged.size)
        val mergedItem = merged.single()
        assertEquals(setOf(SourceOrigin.SERVER_DEFAULT, SourceOrigin.DIRECT), mergedItem.origins)
        // 已有条目（直连）的启停/顺序优先于服务端默认
        assertTrue(mergedItem.enabled)
        assertEquals(2, mergedItem.sortOrder)
        assertEquals("https://subs.example.com/list.json", mergedItem.subscriptionUrl)
        assertEquals(UrlNormalizer.sourceId(url), mergedItem.id)
        assertEquals(mergedItem.id, mergedItem.key)
    }

    @Test
    fun merge_serverEntrySameUrlAsManualAndDirect_unionsAllOriginsInOrder() {
        val url = "https://live.example/all.m3u"
        val manual = LiveSourceConfig(
            id = "manual",
            name = "手动",
            url = url,
            origins = setOf(SourceOrigin.MANUAL),
        )
        val direct = LiveSourceConfig(
            id = "direct",
            name = "直连",
            url = url,
            origins = setOf(SourceOrigin.DIRECT),
            subscriptionUrl = "https://subs.example.com/direct.json",
        )
        val server = LiveSourceConfig(
            id = "server",
            name = "服务端",
            url = url,
            origins = setOf(SourceOrigin.SERVER_DEFAULT),
        )

        val merged = LiveSourceMerger.merge(
            current = listOf(manual, direct),
            serverDefaults = listOf(server),
            subscriptionSources = emptyList(),
            manual = listOf(manual),
            direct = listOf(direct),
        )

        assertEquals(1, merged.size)
        assertEquals(
            setOf(SourceOrigin.SERVER_DEFAULT, SourceOrigin.MANUAL, SourceOrigin.DIRECT),
            merged.single().origins,
        )
        assertEquals("https://subs.example.com/direct.json", merged.single().subscriptionUrl)
    }

    @Test
    fun merge_directOnlyLocalEntry_keepsDirectOriginAndSubscriptionUrl() {
        val direct = LiveSourceConfig(
            id = "direct",
            name = "直连 1",
            url = "https://live.example/direct.m3u",
            origins = setOf(SourceOrigin.DIRECT),
            sortOrder = 3,
            subscriptionUrl = "https://subs.example.com/direct.json",
        )
        val manual = LiveSourceConfig(
            id = "manual",
            name = "手动 1",
            url = "https://live.example/manual.m3u",
            origins = setOf(SourceOrigin.MANUAL),
        )

        val merged = LiveSourceMerger.merge(
            current = listOf(manual),
            serverDefaults = emptyList(),
            subscriptionSources = emptyList(),
            manual = listOf(manual),
            direct = listOf(direct),
        )

        assertEquals(2, merged.size)
        val mergedDirect = merged.first { it.url == direct.url }
        assertEquals(setOf(SourceOrigin.DIRECT), mergedDirect.origins)
        assertEquals("直连 1", mergedDirect.name)
        assertEquals(3, mergedDirect.sortOrder)
        assertEquals("https://subs.example.com/direct.json", mergedDirect.subscriptionUrl)
        assertEquals(UrlNormalizer.sourceId(direct.url), mergedDirect.id)
        assertEquals(mergedDirect.id, mergedDirect.key)

        val mergedManual = merged.first { it.url == manual.url }
        assertEquals(setOf(SourceOrigin.MANUAL), mergedManual.origins)
        assertEquals("", mergedManual.subscriptionUrl)
    }

    @Test
    fun merge_directOnlyEntryInServerLists_isFilteredOut() {
        val strayDirect = LiveSourceConfig(
            id = "stray",
            name = "混入服务端的直连",
            url = "https://live.example/stray.m3u",
            origins = setOf(SourceOrigin.DIRECT),
        )
        val manual = LiveSourceConfig(
            id = "manual",
            name = "手动",
            url = "https://live.example/manual.m3u",
            origins = setOf(SourceOrigin.MANUAL),
        )

        val merged = LiveSourceMerger.merge(
            current = listOf(manual),
            serverDefaults = listOf(strayDirect),
            subscriptionSources = listOf(strayDirect),
            manual = listOf(manual),
        )

        assertEquals(listOf("https://live.example/manual.m3u"), merged.map { it.url })
    }

    @Test
    fun merge_localEntrySameUrlAsDirect_preservesExistingStateAndPrefersNewFields() {
        val url = "https://live.example/dup.m3u"
        val existing = LiveSourceConfig(
            id = "existing",
            name = "旧名",
            url = url,
            epg = "https://epg.example.com/old.xml",
            enabled = false,
            origins = setOf(SourceOrigin.MANUAL),
            sortOrder = 7,
            subscriptionUrl = "https://subs.example.com/old.json",
        )
        val updatedDirect = LiveSourceConfig(
            id = "direct",
            name = "",
            url = url,
            origins = setOf(SourceOrigin.DIRECT),
            sortOrder = 1,
            subscriptionUrl = "https://subs.example.com/new.json",
        )

        val merged = LiveSourceMerger.merge(
            current = listOf(existing),
            serverDefaults = emptyList(),
            subscriptionSources = emptyList(),
            manual = emptyList(),
            direct = listOf(updatedDirect),
        )

        assertEquals(1, merged.size)
        val mergedItem = merged.single()
        assertEquals("旧名", mergedItem.name)
        assertEquals("https://epg.example.com/old.xml", mergedItem.epg)
        assertFalse(mergedItem.enabled)
        assertEquals(7, mergedItem.sortOrder)
        assertEquals(UrlNormalizer.sourceId(url), mergedItem.id)
        assertEquals(mergedItem.id, mergedItem.key)
        assertEquals(setOf(SourceOrigin.MANUAL, SourceOrigin.DIRECT), mergedItem.origins)
        assertEquals("https://subs.example.com/new.json", mergedItem.subscriptionUrl)
    }

    @Test
    fun merge_localEntryDropsDirectOriginWhenNoLongerDirectAndClearsSubscriptionUrl() {
        val url = "https://live.example/former-direct.m3u"
        val existing = LiveSourceConfig(
            id = "existing",
            name = "曾直连",
            url = url,
            origins = setOf(SourceOrigin.MANUAL, SourceOrigin.DIRECT),
            subscriptionUrl = "https://subs.example.com/old.json",
        )
        val manual = LiveSourceConfig(
            id = "manual",
            name = "曾直连",
            url = url,
            origins = setOf(SourceOrigin.MANUAL),
        )

        val merged = LiveSourceMerger.merge(
            current = listOf(existing),
            serverDefaults = emptyList(),
            subscriptionSources = emptyList(),
            manual = listOf(manual),
            direct = emptyList(),
        )

        assertEquals(1, merged.size)
        assertEquals(setOf(SourceOrigin.MANUAL), merged.single().origins)
        assertEquals("", merged.single().subscriptionUrl)
    }

    @Test
    fun merge_serverEpgFallbackAndLocalEpgOverride() {
        val url = "https://live.example/epg.m3u"
        val existing = LiveSourceConfig(
            id = "existing",
            name = "已有",
            url = url,
            epg = "https://epg.example.com/current.xml",
            origins = setOf(SourceOrigin.SERVER_DEFAULT),
        )
        val server = LiveSourceConfig(
            id = "server",
            name = "服务端",
            url = url,
            epg = null,
            origins = setOf(SourceOrigin.SERVER_DEFAULT),
        )
        // 服务端无 epg 时回退既有 epg
        assertEquals(
            "https://epg.example.com/current.xml",
            LiveSourceMerger.merge(listOf(existing), listOf(server), emptyList(), emptyList()).single().epg,
        )

        // 本地新条目 epg 优先于 base
        val localUrl = "https://live.example/local.m3u"
        val base = LiveSourceConfig(
            id = "base",
            name = "旧",
            url = localUrl,
            epg = "https://epg.example.com/old.xml",
            origins = setOf(SourceOrigin.MANUAL),
        )
        val fresh = base.copy(epg = "https://epg.example.com/new.xml")
        assertEquals(
            "https://epg.example.com/new.xml",
            LiveSourceMerger.merge(listOf(base), emptyList(), emptyList(), listOf(fresh)).single().epg,
        )
        val noEpg = base.copy(epg = null)
        assertEquals(
            "https://epg.example.com/old.xml",
            LiveSourceMerger.merge(listOf(base), emptyList(), emptyList(), listOf(noEpg)).single().epg,
        )
    }

    @Test
    fun merge_subscriptionUrlFallbackChain_serverAndLocal() {
        // 服务端条目同 URL：existing.subscriptionUrl 优先，其次 direct 条目
        val serverUrl = "https://live.example/server-chain.m3u"
        val serverExisting = LiveSourceConfig(
            id = "existing",
            name = "服务端旧",
            url = serverUrl,
            origins = setOf(SourceOrigin.SERVER_DEFAULT, SourceOrigin.DIRECT),
            subscriptionUrl = "https://subs.example.com/existing.json",
        )
        val serverDirect = LiveSourceConfig(
            id = "direct",
            name = "直连",
            url = serverUrl,
            origins = setOf(SourceOrigin.DIRECT),
            subscriptionUrl = "https://subs.example.com/direct.json",
        )
        val server = LiveSourceConfig(
            id = "server",
            name = "服务端新",
            url = serverUrl,
            origins = setOf(SourceOrigin.SERVER_DEFAULT),
        )
        val mergedServer = LiveSourceMerger.merge(
            current = listOf(serverExisting),
            serverDefaults = listOf(server),
            subscriptionSources = emptyList(),
            manual = emptyList(),
            direct = listOf(serverDirect),
        ).single()
        assertEquals("https://subs.example.com/existing.json", mergedServer.subscriptionUrl)

        val serverOnly = LiveSourceMerger.merge(
            current = emptyList(),
            serverDefaults = listOf(server),
            subscriptionSources = emptyList(),
            manual = emptyList(),
            direct = listOf(serverDirect),
        ).single()
        assertEquals("https://subs.example.com/direct.json", serverOnly.subscriptionUrl)

        // 本地条目：source.subscriptionUrl → direct 条目 → base
        val localUrl = "https://live.example/local-chain.m3u"
        val base = LiveSourceConfig(
            id = "base",
            name = "本地旧",
            url = localUrl,
            origins = setOf(SourceOrigin.MANUAL, SourceOrigin.DIRECT),
            subscriptionUrl = "https://subs.example.com/base.json",
        )
        val freshDirect = LiveSourceConfig(
            id = "direct",
            name = "本地新",
            url = localUrl,
            origins = setOf(SourceOrigin.DIRECT),
            subscriptionUrl = "https://subs.example.com/fresh.json",
        )
        assertEquals(
            "https://subs.example.com/fresh.json",
            LiveSourceMerger.merge(
                current = listOf(base),
                serverDefaults = emptyList(),
                subscriptionSources = emptyList(),
                manual = emptyList(),
                direct = listOf(freshDirect),
            ).single().subscriptionUrl,
        )
        assertEquals(
            "https://subs.example.com/base.json",
            LiveSourceMerger.merge(
                current = listOf(base),
                serverDefaults = emptyList(),
                subscriptionSources = emptyList(),
                manual = emptyList(),
                direct = listOf(freshDirect.copy(subscriptionUrl = "")),
            ).single().subscriptionUrl,
        )
    }
}
