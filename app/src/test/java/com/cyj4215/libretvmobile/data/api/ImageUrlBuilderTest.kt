package com.cyj4215.libretvmobile.data.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageUrlBuilderTest {
    @Test
    fun imageProxyMode_returnsServerProxyFirst() {
        val candidates = ImageUrlBuilder.candidates(
            baseUrl = "https://tv.example.com/base",
            rawUrl = "https://img.example.com/a.jpg",
            mode = ImageMode.PROXY,
        )

        assertEquals(
            "https://tv.example.com/base/api/proxy?url=https%3A%2F%2Fimg.example.com%2Fa.jpg",
            candidates.first(),
        )
        assertEquals("https://img.example.com/a.jpg", candidates.last())
    }

    @Test
    fun imageDirectMode_returnsRawFirst() {
        val candidates = ImageUrlBuilder.candidates(
            baseUrl = "https://tv.example.com",
            rawUrl = "https://img.example.com/a.jpg",
            mode = ImageMode.DIRECT,
        )

        assertEquals("https://img.example.com/a.jpg", candidates.first())
        assertTrue(candidates.last().contains("/api/proxy?url="))
    }

    @Test
    fun blankImage_returnsEmptyCandidates() {
        assertTrue(
            ImageUrlBuilder.candidates("https://tv.example.com", "", ImageMode.PROXY).isEmpty(),
        )
    }
}
