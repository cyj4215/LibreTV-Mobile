package com.cyj4215.libretvmobile.data.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LiveJsonTest {
    @Test
    fun parseLivePlaylist_readsChannelsAndGroups() {
        val playlist = LiveJson.parsePlaylist(
            """{"name":"IPTV","groups":["央视"],"channels":[{"id":"c1","name":"CCTV-1","url":"https://live.example/1.m3u8","group":"央视","tvgId":"cctv1"}]}""",
        )

        assertEquals("CCTV-1", playlist.channels.single().name)
        assertEquals(listOf("央视"), playlist.groups)
        assertEquals("cctv1", playlist.channels.single().tvgId)
    }

    @Test
    fun parseLiveEpg_readsCurrentAndNext() {
        val epg = LiveJson.parseEpg(
            """{"channelId":"cctv1","current":{"start":1,"stop":2,"title":"新闻"},"next":{"start":2,"stop":3,"title":"焦点访谈"},"programs":[]}""",
        )

        assertEquals("新闻", epg.current?.title)
        assertEquals("焦点访谈", epg.next?.title)
    }

    @Test
    fun parseLiveEpg_missingProgramsStayTolerant() {
        val epg = LiveJson.parseEpg("""{"channelId":"empty"}""")

        assertNull(epg.current)
        assertNull(epg.next)
        assertEquals(emptyList<Any>(), epg.programs)
    }
}
