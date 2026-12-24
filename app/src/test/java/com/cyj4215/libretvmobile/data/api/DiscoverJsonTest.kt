package com.cyj4215.libretvmobile.data.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class DiscoverJsonTest {
    @Test
    fun parseDoubanItems_mapsIdTitleCoverRatingAndType() {
        val items = DiscoverJson.parseItems(
            """{"items":[{"id":"1","title":"繁花","cover":"https://img/1.jpg","rating":"8.7","isTv":true}]}""",
        )

        assertEquals(
            RecommendItem("1", "繁花", "https://img/1.jpg", "8.7", true),
            items.single(),
        )
    }

    @Test
    fun parseHotList_readsItems() {
        val items = DiscoverJson.parseItems(
            """{"items":[{"id":"2","title":"沙丘 2","cover":"https://img/2.jpg","rating":"8.3","isTv":false}]}""",
        )

        assertEquals("沙丘 2", items.single().title)
        assertFalse(items.single().isTv)
    }

    @Test
    fun parseItems_missingOptionalFieldsStayTolerant() {
        val items = DiscoverJson.parseItems("""{"items":[{"id":"3","title":"无评分"}]}""")

        assertEquals("无评分", items.single().title)
        assertEquals("", items.single().cover)
        assertEquals(null, items.single().rating)
        assertFalse(items.single().isTv)
    }
}
