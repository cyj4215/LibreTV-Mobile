package com.cyj4215.libretvmobile.data.repository

import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.api.SourceOrigin
import com.cyj4215.libretvmobile.data.api.UrlNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SourceMergerTest {
    @Test
    fun mergeSources_preservesManualEntriesAndEnableState() {
        val serverA = source(
            name = "服务端 A",
            url = "https://a.example.com/api.php/provide/vod",
            origins = setOf(SourceOrigin.SERVER_DEFAULT),
        )
        val manual = source(
            name = "手动源",
            url = "https://manual.example.com/api.php/provide/vod",
            origins = setOf(SourceOrigin.MANUAL),
        )
        val currentA = serverA.copy(enabled = false, sortOrder = 7)

        val merged = SourceMerger.merge(
            current = listOf(currentA, manual),
            serverDefaults = listOf(serverA),
            subscriptionSources = emptyList(),
            manual = listOf(manual),
        )

        assertEquals(2, merged.size)
        val a = merged.first { it.name == "服务端 A" }
        assertFalse(a.enabled)
        assertEquals(7, a.sortOrder)
        assertTrue(merged.any { it.name == "手动源" })
    }

    @Test
    fun mergeSources_deduplicatesSameCanonicalUrlAcrossProvenance() {
        val manual = source(
            name = "手动命名",
            url = "https://same.example.com/api.php/provide/vod/",
            origins = setOf(SourceOrigin.MANUAL),
        )
        val server = source(
            name = "服务端命名",
            url = "https://SAME.example.com/api.php/provide/vod",
            origins = setOf(SourceOrigin.SERVER_DEFAULT),
        )

        val merged = SourceMerger.merge(
            current = listOf(manual),
            serverDefaults = listOf(server),
            subscriptionSources = emptyList(),
            manual = listOf(manual),
        )

        assertEquals(1, merged.size)
        assertEquals("服务端命名", merged.single().name)
        assertEquals(
            setOf(SourceOrigin.SERVER_DEFAULT, SourceOrigin.MANUAL),
            merged.single().origins,
        )
    }

    @Test
    fun mergeSources_removesMissingServerDefaultsButKeepsManualEntries() {
        val currentServer = source(
            name = "已删除服务端源",
            url = "https://removed.example.com/api.php/provide/vod",
            origins = setOf(SourceOrigin.SERVER_DEFAULT),
        )
        val manual = source(
            name = "手动源",
            url = "https://manual.example.com/api.php/provide/vod",
            origins = setOf(SourceOrigin.MANUAL),
        )

        val merged = SourceMerger.merge(
            current = listOf(currentServer, manual),
            serverDefaults = emptyList(),
            subscriptionSources = emptyList(),
            manual = listOf(manual),
        )

        assertEquals(listOf("手动源"), merged.map { it.name })
    }

    @Test
    fun mergeSources_ordersServerSourcesBeforeManualSources() {
        val manual = source(
            name = "手动源",
            url = "https://manual.example.com/api.php/provide/vod",
            origins = setOf(SourceOrigin.MANUAL),
        )
        val server = source(
            name = "服务端源",
            url = "https://server.example.com/api.php/provide/vod",
            origins = setOf(SourceOrigin.SERVER_DEFAULT),
        )

        val merged = SourceMerger.merge(
            current = listOf(manual),
            serverDefaults = listOf(server),
            subscriptionSources = emptyList(),
            manual = listOf(manual),
        )

        assertEquals(listOf("服务端源", "手动源"), merged.map { it.name })
    }

    @Test
    fun mergeSources_preservesDirectEntriesAndEnableState() {
        val existingDirect = source(
            name = "直连源",
            url = "https://direct.example.com/api.php/provide/vod",
            origins = setOf(SourceOrigin.DIRECT),
        ).copy(enabled = false, sortOrder = 3)
        val server = source(
            name = "服务端源",
            url = "https://server.example.com/api.php/provide/vod",
            origins = setOf(SourceOrigin.SERVER_DEFAULT),
        )

        val merged = SourceMerger.merge(
            current = listOf(existingDirect, server),
            serverDefaults = listOf(server),
            subscriptionSources = emptyList(),
            manual = emptyList(),
            direct = listOf(existingDirect),
        )

        val direct = merged.first { it.name == "直连源" }
        assertEquals(SourceOrigin.DIRECT, direct.origins.single())
        assertEquals(false, direct.enabled)
        assertEquals(3, direct.sortOrder)
        assertEquals(UrlNormalizer.sourceId(direct.url), direct.key)
    }

    @Test
    fun mergeSources_sameUrlInServerAndDirect_keepsBothOriginsAndPrefersDirectKey() {
        val direct = source(
            name = "直连同名",
            url = "https://same.example.com/api.php/provide/vod",
            origins = setOf(SourceOrigin.DIRECT),
        )
        val server = source(
            name = "服务端同名",
            url = "https://same.example.com/api.php/provide/vod/",
            origins = setOf(SourceOrigin.SERVER_DEFAULT),
        )

        val merged = SourceMerger.merge(
            current = emptyList(),
            serverDefaults = listOf(server),
            subscriptionSources = emptyList(),
            manual = emptyList(),
            direct = listOf(direct),
        )

        assertEquals(1, merged.size)
        val item = merged.single()
        assertEquals(setOf(SourceOrigin.SERVER_DEFAULT, SourceOrigin.DIRECT), item.origins)
        assertEquals(UrlNormalizer.sourceId(item.url), item.key)
        assertEquals(UrlNormalizer.sourceId(item.url), item.id)
    }

    @Test
    fun mergeSources_directUpdateKeepsEnabledButTakesNewNameAndSubscriptionUrl() {
        val current = source(
            name = "旧名字",
            url = "https://direct.example.com/api.php/provide/vod",
            origins = setOf(SourceOrigin.DIRECT),
        ).copy(enabled = false, subscriptionUrl = "https://subs.example.com/list.json")
        val refreshed = current.copy(
            name = "新名字",
            subscriptionUrl = "https://subs.example.com/list.json",
        )

        val merged = SourceMerger.merge(
            current = listOf(current),
            serverDefaults = emptyList(),
            subscriptionSources = emptyList(),
            manual = emptyList(),
            direct = listOf(refreshed),
        ).single()

        assertEquals("新名字", merged.name)
        assertEquals(false, merged.enabled)
        assertEquals("https://subs.example.com/list.json", merged.subscriptionUrl)
    }

    private fun source(
        name: String,
        url: String,
        origins: Set<SourceOrigin>,
    ): SourceConfig = SourceConfig(
        id = UrlNormalizer.sourceId(url),
        name = name,
        url = url,
        origins = origins,
    )
}
