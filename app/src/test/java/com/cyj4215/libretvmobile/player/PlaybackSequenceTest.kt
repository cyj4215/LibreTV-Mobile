package com.cyj4215.libretvmobile.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaybackSequenceTest {
    @Test
    fun sequence_advanceStopsAtLastEpisode() {
        val sequence = PlaybackSequence(episodeCount = 3, currentIndex = 2)

        assertNull(sequence.advance())
        assertEquals(2, sequence.currentIndex)
    }

    @Test
    fun sequence_previousStopsAtFirstEpisode() {
        val sequence = PlaybackSequence(episodeCount = 3, currentIndex = 0)

        assertNull(sequence.previous())
        assertEquals(0, sequence.currentIndex)
    }
}
