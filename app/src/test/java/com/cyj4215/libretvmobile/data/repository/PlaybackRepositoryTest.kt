package com.cyj4215.libretvmobile.data.repository

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.api.SourceOrigin
import com.cyj4215.libretvmobile.data.local.AppPreferences
import com.cyj4215.libretvmobile.data.local.HistoryStore
import com.cyj4215.libretvmobile.data.local.PlaybackSettings
import com.cyj4215.libretvmobile.player.PlaybackRequest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class PlaybackRepositoryTest {
    @Test
    fun restorePosition_ignoresValuesAtOrBelowFiveSeconds() = runTest {
        val support = createSupport()
        val request = request()
        val repository = support.repository()
        repository.createHistoryEntry(request)
        support.historyStore.saveProgress(request.episodes.first(), 5_000)

        assertEquals(0, repository.restorePosition(request.episodes.first()))
    }

    @Test
    fun restorePosition_ignoresPositionsWithinTenSecondsOfEnd() = runTest {
        val support = createSupport()
        val request = request()
        val repository = support.repository()
        val entry = repository.createHistoryEntry(request).copy(
            durationMs = 100_000,
            positionMs = 95_000,
        )
        support.historyStore.upsert(entry)
        support.historyStore.saveProgress(request.episodes.first(), 95_000)

        assertEquals(0, repository.restorePosition(request.episodes.first()))
    }

    @Test
    fun savePosition_doesNotOverwriteHistoryWhenUnderThreshold() = runTest {
        val support = createSupport()
        val request = request()
        val repository = support.repository()
        val existing = repository.createHistoryEntry(request).copy(
            positionMs = 20_000,
            durationMs = 100_000,
        )
        support.historyStore.upsert(existing)

        repository.savePosition(request.episodes.first(), 3_000, 100_000)

        val stored = support.historyStore.history.first().single()
        assertEquals(20_000, stored.positionMs)
        assertEquals(0, support.historyStore.progressFor(request.episodes.first()))
    }


    @Test
    fun ensureHistoryEntry_updatesEpisodesAndIndexAfterServerRefresh() = runTest {
        val support = createSupport()
        val repository = support.repository()
        val oldRequest = request().copy(
            episodes = listOf(
                "https://cdn.example.com/old-1.m3u8",
                "https://cdn.example.com/old-2.m3u8",
            ),
            initialIndex = 0,
        )
        repository.ensureHistoryEntry(oldRequest)
        val refreshed = oldRequest.copy(
            episodes = listOf(
                "https://cdn.example.com/new-1.m3u8",
                "https://cdn.example.com/new-2.m3u8",
            ),
            initialIndex = 1,
        )

        repository.ensureHistoryEntry(refreshed)
        repository.savePosition(refreshed.episodes[1], 20_000, 100_000)

        val stored = support.historyStore.history.first().single()
        assertEquals(refreshed.episodes, stored.episodes)
        assertEquals(1, stored.episodeIndex)
        assertTrue(repository.restorePosition(refreshed.episodes[1]) > 0)
    }

    @Test
    fun completedEpisode_clearsResumePosition() = runTest {
        val support = createSupport()
        val request = request()
        val repository = support.repository()
        repository.createHistoryEntry(request)
        repository.savePosition(request.episodes.first(), 60_000, 100_000)
        assertTrue(repository.restorePosition(request.episodes.first()) > 0)

        repository.markCompleted(request.episodes.first())

        assertEquals(0, repository.restorePosition(request.episodes.first()))
    }

    @Test
    fun restorePosition_keepsLongEpisodeProgressAfterShortEpisodeWasSaved() = runTest {
        val support = createSupport()
        val request = request()
        val repository = support.repository()
        repository.createHistoryEntry(request)
        val longEpisode = request.episodes[0]
        val shortEpisode = request.episodes[1]

        // Long episode (40 min) watched to 30:00, then short episode (20 min) to 10:00.
        repository.savePosition(longEpisode, 1_800_000, 2_400_000)
        repository.ensureHistoryEntry(request.copy(initialIndex = 1))
        repository.savePosition(shortEpisode, 600_000, 1_200_000)

        // The short episode's duration must not suppress the long episode's resume.
        assertEquals(1_800_000, repository.restorePosition(longEpisode))
        assertEquals(600_000, repository.restorePosition(shortEpisode))
    }

    private fun TestScope.createSupport(): Support {
        val dir = Files.createTempDirectory("libretv-playback").toFile()
        val preferencesStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { File(dir, "preferences.preferences_pb") },
        )
        val historyDataStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { File(dir, "history.preferences_pb") },
        )
        return Support(
            preferences = AppPreferences(preferencesStore),
            historyStore = HistoryStore(historyDataStore),
        )
    }

    private fun Support.repository() = PlaybackRepository(
        historyStore = historyStore,
        preferences = preferences,
    )

    private fun request(): PlaybackRequest.Vod = PlaybackRequest.Vod(
        title = "测试剧集",
        cover = "https://img.example.com/cover.jpg",
        source = SourceConfig(
            id = "source-id",
            name = "测试源",
            url = "https://source.example.com/api.php/provide/vod",
            origins = setOf(SourceOrigin.SERVER_DEFAULT),
        ),
        vodId = "vod-1",
        episodes = listOf(
            "https://cdn.example.com/1.m3u8",
            "https://cdn.example.com/2.m3u8",
        ),
        initialIndex = 0,
    )

    private data class Support(
        val preferences: AppPreferences,
        val historyStore: HistoryStore,
    )
}
