package com.cyj4215.libretvmobile.data.repository

import com.cyj4215.libretvmobile.data.local.AppPreferences
import com.cyj4215.libretvmobile.data.local.HistoryEntry
import com.cyj4215.libretvmobile.data.local.HistoryStore
import com.cyj4215.libretvmobile.player.PlaybackRequest
import kotlinx.coroutines.flow.first

class PlaybackRepository(
    private val historyStore: HistoryStore,
    private val preferences: AppPreferences,
) {
    suspend fun ensureHistoryEntry(request: PlaybackRequest.Vod): HistoryEntry {
        val existing = historyStore.history.first().firstOrNull {
            it.source.id == request.source.id && it.vodId == request.vodId
        } ?: return createHistoryEntry(request)
        val sameEpisode = existing.episodeIndex == request.initialIndex
        val refreshed = existing.copy(
            title = request.title,
            cover = request.cover,
            source = request.source,
            vodId = request.vodId,
            episodes = request.episodes,
            episodeIndex = request.initialIndex,
            positionMs = if (sameEpisode) existing.positionMs else 0,
            durationMs = if (sameEpisode) existing.durationMs else 0,
            updatedAt = System.currentTimeMillis(),
        )
        historyStore.upsert(refreshed)
        return refreshed
    }

    suspend fun autoplayNextEnabled(): Boolean = preferences.settings.first().autoplayNext

    suspend fun createHistoryEntry(request: PlaybackRequest.Vod): HistoryEntry {
        val entry = HistoryEntry(
            title = request.title,
            cover = request.cover,
            source = request.source,
            vodId = request.vodId,
            episodes = request.episodes,
            episodeIndex = request.initialIndex,
            positionMs = 0,
            durationMs = 0,
            updatedAt = System.currentTimeMillis(),
        )
        historyStore.upsert(entry)
        return entry
    }

    suspend fun restorePosition(url: String): Long {
        val settings = preferences.settings.first()
        if (!settings.resumeEnabled) return 0
        val position = historyStore.progressFor(url)
        if (position <= settings.resumeThresholdMs) return 0
        val entry = historyStore.history.first().firstOrNull { it.contains(url) }
        if (entry != null) {
            // A history entry only stores the duration of the episode it last saved.
            // Apply the near-end suppression only when that entry still describes this
            // URL and position; otherwise another (shorter) episode would hide progress.
            val entryMatchesProgress = entry.positionMs == position &&
                entry.episodes.getOrNull(entry.episodeIndex) == url
            if (
                entryMatchesProgress &&
                entry.durationMs > 10_000 &&
                position >= entry.durationMs - 10_000
            ) {
                return 0
            }
        }
        return position
    }

    suspend fun savePosition(url: String, positionMs: Long, durationMs: Long) {
        val settings = preferences.settings.first()
        if (!settings.resumeEnabled || positionMs <= settings.resumeThresholdMs) return
        val history = historyStore.history.first()
        val entry = history.firstOrNull { it.contains(url) } ?: return
        val episodeIndex = entry.episodes.indexOf(url).takeIf { it >= 0 } ?: entry.episodeIndex
        historyStore.upsert(
            entry.copy(
                episodeIndex = episodeIndex,
                positionMs = positionMs.coerceAtLeast(0),
                durationMs = durationMs.coerceAtLeast(0),
                updatedAt = System.currentTimeMillis(),
            ),
        )
        historyStore.saveProgress(url, positionMs)
    }

    suspend fun markCompleted(url: String) {
        historyStore.clearProgress(url)
        val entry = historyStore.history.first().firstOrNull { it.contains(url) } ?: return
        val episodeIndex = entry.episodes.indexOf(url).takeIf { it >= 0 } ?: entry.episodeIndex
        historyStore.upsert(
            entry.copy(
                episodeIndex = episodeIndex,
                positionMs = 0,
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun recentHistory(): List<HistoryEntry> = historyStore.history.first()

    private fun HistoryEntry.contains(url: String): Boolean = episodes.any { it == url }
}
