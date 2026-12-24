package com.cyj4215.libretvmobile.ui.navigation

import com.cyj4215.libretvmobile.data.api.AnimeSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AnimeSummaryRouteCodecTest {
    @Test
    fun encodeDecode_roundTripsSummary() {
        val summary = AnimeSummary(
            id = "418229",
            nameCn = "中文名",
            name = "原名",
            cover = "https://lain.bgm.tv/x.jpg",
            summary = "简介",
            airDate = "2026-10-05",
            weekday = 4,
            score = "6.0",
            genres = listOf("治愈", "日常"),
        )

        assertEquals(summary, AnimeSummaryRouteCodec.decode(AnimeSummaryRouteCodec.encode(summary)))
    }

    @Test
    fun encodeDecode_handlesMissingOptionalFields() {
        val summary = AnimeSummary(id = "1", nameCn = "只有中文名")

        assertEquals(summary, AnimeSummaryRouteCodec.decode(AnimeSummaryRouteCodec.encode(summary)))
    }

    @Test
    fun decode_invalidOrEmptyInputReturnsNull() {
        assertNull(AnimeSummaryRouteCodec.decode("not-base64!!"))
        assertNull(AnimeSummaryRouteCodec.decode("e30"))
    }
}
