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
}
