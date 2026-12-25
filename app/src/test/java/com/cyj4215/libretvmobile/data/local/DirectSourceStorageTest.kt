package com.cyj4215.libretvmobile.data.local

import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.api.SourceOrigin
import com.cyj4215.libretvmobile.data.direct.DirectSubscription
import org.junit.Assert.assertEquals
import org.junit.Test

class DirectSourceStorageTest {
    @Test
    fun directSubscriptionCodec_roundTripsAndSkipsBlankUrls() {
        val items = listOf(
            DirectSubscription("https://a.example.com/list.json", "A 列表", 123L),
            DirectSubscription("https://b.example.com/list.json", "", 0L),
        )
        val encoded = DirectSubscriptionCodec.encode(items)
        assertEquals(items, DirectSubscriptionCodec.decode(encoded))
        assertEquals(emptyList<DirectSubscription>(), DirectSubscriptionCodec.decode(""))
        assertEquals(emptyList<DirectSubscription>(), DirectSubscriptionCodec.decode("not-json"))
    }

    @Test
    fun sourceCodec_roundTripsDirectOriginAndSubscriptionUrl() {
        val source = SourceConfig(
            id = "direct-id",
            key = "direct-id",
            name = "直连源",
            url = "https://direct.example.com/api.php/provide/vod",
            detail = "https://direct.example.com",
            origins = setOf(SourceOrigin.DIRECT),
            subscriptionUrl = "https://subs.example.com/list.json",
        )
        val decoded = SourceCodec.decode(SourceCodec.encode(listOf(source)))
        assertEquals(listOf(source), decoded)
    }

    @Test
    fun sourceCodec_decodesLegacyJsonWithoutSubscriptionUrl() {
        val legacy = """[{"id":"x","key":"k","name":"旧源","url":"https://old.example.com/api.php/provide/vod","origins":["MANUAL"],"enabled":true}]"""
        val decoded = SourceCodec.decode(legacy).single()
        assertEquals("", decoded.subscriptionUrl)
        assertEquals(SourceOrigin.MANUAL, decoded.origins.single())
    }

    @Test
    fun normalizeSubscriptionUrl_matchesLibreTvRules() {
        assertEquals(
            "https://subs.example.com/list.json",
            DirectSubscription.normalizeUrl(" https://subs.example.com/list.json/? "),
        )
        assertEquals(
            "https://subs.example.com/list.json",
            DirectSubscription.normalizeUrl("https://subs.example.com/list.json#"),
        )
    }
}
