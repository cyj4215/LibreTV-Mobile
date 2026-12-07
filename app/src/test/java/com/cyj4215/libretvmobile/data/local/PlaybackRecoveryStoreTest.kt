package com.cyj4215.libretvmobile.data.local

import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.api.SourceOrigin
import com.cyj4215.libretvmobile.player.PlaybackRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaybackRecoveryStoreTest {
    @Test
    fun setThenConsume_returnsRequestOnce() {
        val store = PlaybackRecoveryStore()
        val request = playbackRequest()

        store.set(request)

        assertEquals(request, store.consume())
        assertNull(store.consume())
    }

    @Test
    fun consumeWithoutPending_returnsNull() {
        val store = PlaybackRecoveryStore()

        assertNull(store.consume())
    }

    @Test
    fun clear_removesPendingRequest() {
        val store = PlaybackRecoveryStore()
        store.set(playbackRequest())

        store.clear()

        assertNull(store.consume())
    }

    @Test
    fun activityDestroy_clearsPendingOnlyWhenFinishing() {
        val store = PlaybackRecoveryStore()
        val request = playbackRequest()

        store.set(request)
        store.clearOnActivityDestroy(isFinishing = false)
        assertEquals(request, store.consume())

        store.set(request)
        store.clearOnActivityDestroy(isFinishing = true)
        assertNull(store.consume())
    }

    private fun playbackRequest(): PlaybackRequest.Vod = PlaybackRequest.Vod(
        title = "测试影片",
        cover = "https://img.example.com/cover.jpg",
        source = SourceConfig(
            id = "source-id",
            key = "source-key",
            name = "测试源",
            url = "https://source.example.com/api.php/provide/vod",
            origins = setOf(SourceOrigin.SERVER_DEFAULT),
            sortOrder = 0,
        ),
        vodId = "vod-1",
        episodes = listOf(
            "https://cdn.example.com/1.m3u8",
            "https://cdn.example.com/2.m3u8",
        ),
        initialIndex = 1,
    )
}
