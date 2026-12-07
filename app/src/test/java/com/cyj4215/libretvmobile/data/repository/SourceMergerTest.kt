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
