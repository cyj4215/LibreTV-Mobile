package com.cyj4215.libretvmobile.player

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackSessionTest {
    @Test
    fun vodSession_exposesSeekAndSpeedCapabilities() {
        assertTrue(PlaybackMode.VOD.supportsSeeking())
        assertTrue(PlaybackMode.VOD.supportsPlaybackSpeed())
    }

    @Test
    fun vodSession_exposesProgressAndHistoryCapability() {
        assertTrue(PlaybackMode.VOD.persistsResumeProgress())
    }

    @Test
    fun liveSession_exposesChannelNavigationWithoutResumeCapability() {
        assertFalse(PlaybackMode.LIVE.supportsSeeking())
        assertFalse(PlaybackMode.LIVE.supportsPlaybackSpeed())
        assertFalse(PlaybackMode.LIVE.persistsResumeProgress())
    }

    @Test(expected = IllegalArgumentException::class)
    fun liveSession_rejectsEmptyChannelList() {
        PlaybackSessionContract.requirePlayable(
            PlaybackRequest.Live(
                title = "空直播",
                channels = emptyList(),
                initialIndex = 0,
            ),
        )
    }
}
