package com.cyj4215.libretvmobile.data.direct

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecommendedDirectSubscriptionsTest {
    private val entries = RecommendedDirectSubscriptions.entries

    @Test
    fun entries_hasTwoItems() {
        assertEquals(2, entries.size)
    }

    @Test
    fun idsAndUrls_areUnique() {
        assertEquals(entries.size, entries.map { it.id }.toSet().size)
        assertEquals(entries.size, entries.map { it.url }.toSet().size)
    }

    @Test
    fun urls_useJsDelivrMirror() {
        assertTrue(entries.all { it.url.startsWith("https://cdn.jsdelivr.net/gh/") })
    }

    @Test
    fun entries_matchSpecText() {
        val first = entries[0]
        assertEquals("libretv-dual-sources", first.id)
        assertEquals("LibreTV 双源合集", first.name)
        assertEquals(
            "https://cdn.jsdelivr.net/gh/haojun19980728-prog/libretv-source-list@main/libretv-sources.json",
            first.url,
        )
        assertEquals("约 41 个点播源 + 2 个直播源 · 第三方社区维护", first.note)

        val second = entries[1]
        assertEquals("libretv-available", second.id)
        assertEquals("LibreTV 可用源订阅", second.name)
        assertEquals(
            "https://cdn.jsdelivr.net/gh/rss1126/libretv-sources@main/libretv-sources.json",
            second.url,
        )
        assertEquals("约 39 个点播源 + 8 个直播源 · 第三方社区维护", second.note)
    }
}
