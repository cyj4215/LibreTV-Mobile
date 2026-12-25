package com.cyj4215.libretvmobile.data.direct

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DirectClipboardClassifierTest {
    @Test
    fun httpsUrl_isSubscriptionUrl() {
        val raw = "https://subs.example.com/list.json"
        assertEquals(DirectClipboardContent.SubscriptionUrl(raw), DirectClipboardClassifier.classify(raw))
    }

    @Test
    fun httpUrl_isSubscriptionUrl() {
        val raw = "http://subs.example.com/api/vod?ac=list"
        assertEquals(DirectClipboardContent.SubscriptionUrl(raw), DirectClipboardClassifier.classify(raw))
    }

    @Test
    fun uppercaseScheme_isSubscriptionUrl() {
        assertEquals(
            DirectClipboardContent.SubscriptionUrl("HTTPS://subs.example.com/list.json"),
            DirectClipboardClassifier.classify("HTTPS://subs.example.com/list.json"),
        )
        assertEquals(
            DirectClipboardContent.SubscriptionUrl("Http://subs.example.com/list.json"),
            DirectClipboardClassifier.classify("Http://subs.example.com/list.json"),
        )
    }

    @Test
    fun urlWithSurroundingWhitespace_isTrimmed() {
        assertEquals(
            DirectClipboardContent.SubscriptionUrl("https://subs.example.com/list.json"),
            DirectClipboardClassifier.classify("  \n https://subs.example.com/list.json \t\r\n"),
        )
    }

    @Test
    fun urlWithBom_isCleaned() {
        assertEquals(
            DirectClipboardContent.SubscriptionUrl("https://subs.example.com/list.json"),
            DirectClipboardClassifier.classify("\uFEFFhttps://subs.example.com/list.json"),
        )
        assertEquals(
            DirectClipboardContent.SubscriptionUrl("https://subs.example.com/list.json"),
            DirectClipboardClassifier.classify(" \uFEFF https://subs.example.com/list.json\n"),
        )
        assertEquals(
            DirectClipboardContent.ConfigJson("{\"sources\":[]}"),
            DirectClipboardClassifier.classify("\uFEFF \uFEFF {\"sources\":[]} \n"),
        )
    }

    @Test
    fun jsonObject_isConfigJson() {
        val raw = """{"sources":[{"name":"A","url":"https://a.example.com"}]}"""
        assertEquals(DirectClipboardContent.ConfigJson(raw), DirectClipboardClassifier.classify(raw))
    }

    @Test
    fun jsonArray_isConfigJson() {
        val raw = """[{"name":"A","baseUrl":"https://a.example.com","enabled":true}]"""
        assertEquals(DirectClipboardContent.ConfigJson(raw), DirectClipboardClassifier.classify(raw))
    }

    @Test
    fun jsonWithWhitespaceNewlinesAndBom_isConfigJsonTrimmed() {
        val raw = "  \uFEFF\n{\n  \"sites\": [\n    {\"key\": \"a\"}\n  ]\n}\n\n"
        val expected = "{\n  \"sites\": [\n    {\"key\": \"a\"}\n  ]\n}"
        assertEquals(DirectClipboardContent.ConfigJson(expected), DirectClipboardClassifier.classify(raw))

        val array = "\n\n[\n  {\"name\": \"A\"}\n]\n"
        assertEquals(
            DirectClipboardContent.ConfigJson("[\n  {\"name\": \"A\"}\n]"),
            DirectClipboardClassifier.classify(array),
        )
    }

    @Test
    fun invalidJsonStartingWithBrace_stillConfigJson() {
        assertEquals(
            DirectClipboardContent.ConfigJson("{not json"),
            DirectClipboardClassifier.classify("{not json"),
        )
    }

    @Test
    fun null_isNull() {
        assertNull(DirectClipboardClassifier.classify(null))
    }

    @Test
    fun emptyOrBlankOrBomOnly_isNull() {
        assertNull(DirectClipboardClassifier.classify(""))
        assertNull(DirectClipboardClassifier.classify("   "))
        assertNull(DirectClipboardClassifier.classify("\n\t \r\n"))
        assertNull(DirectClipboardClassifier.classify("\uFEFF"))
        assertNull(DirectClipboardClassifier.classify(" \uFEFF \n"))
    }

    @Test
    fun plainText_isNull() {
        assertNull(DirectClipboardClassifier.classify("这是一段普通文字"))
        assertNull(DirectClipboardClassifier.classify("LibreTV 双源合集"))
        assertNull(DirectClipboardClassifier.classify("https://"))
        assertNull(DirectClipboardClassifier.classify("https://subs.example.com/list.json 复制链接"))
        assertNull(DirectClipboardClassifier.classify("https://subs.example.com/list.json https://other.example.com"))
    }

    @Test
    fun multilineText_isNull() {
        assertNull(
            DirectClipboardClassifier.classify(
                "https://subs.example.com/list.json\nhttps://other.example.com/list.json",
            ),
        )
        assertNull(
            DirectClipboardClassifier.classify(
                "第一行说明\nhttps://subs.example.com/list.json",
            ),
        )
    }

    @Test
    fun nonHttpSchemesAndSchemaless_isNull() {
        assertNull(DirectClipboardClassifier.classify("ftp://subs.example.com/list.json"))
        assertNull(DirectClipboardClassifier.classify("www.example.com"))
        assertNull(DirectClipboardClassifier.classify("subs.example.com/list.json"))
        assertNull(DirectClipboardClassifier.classify("magnet:?xt=urn:btih:abcdef"))
    }
}
