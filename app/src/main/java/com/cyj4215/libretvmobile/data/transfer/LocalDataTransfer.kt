package com.cyj4215.libretvmobile.data.transfer

import com.cyj4215.libretvmobile.data.local.AppPreferences
import com.cyj4215.libretvmobile.data.local.HistoryActions
import com.cyj4215.libretvmobile.data.local.PlaybackSettings
import com.cyj4215.libretvmobile.data.local.ThemeMode
import com.cyj4215.libretvmobile.data.local.WatchlistActions
import kotlinx.coroutines.flow.first

interface LocalDataTransfer {
    suspend fun export(): LocalDataSnapshot
    suspend fun import(snapshot: LocalDataSnapshot)
}

class DefaultLocalDataTransfer(
    private val preferences: AppPreferences,
    private val history: HistoryActions,
    private val watchlist: WatchlistActions,
) : LocalDataTransfer {
    override suspend fun export(): LocalDataSnapshot = LocalDataSnapshot(
        sources = preferences.sources.first(),
        liveSources = preferences.liveSources.first(),
        history = history.history.first(),
        watchlist = watchlist.entries.first(),
        settings = preferences.settings.first(),
        themeMode = preferences.themeMode.first(),
        showLiveTab = preferences.showLiveTab.first(),
        progress = history.progress(),
    )

    override suspend fun import(snapshot: LocalDataSnapshot) {
        preferences.setSources(snapshot.sources)
        preferences.setLiveSources(snapshot.liveSources)
        history.replace(snapshot.history)
        history.replaceProgress(snapshot.progress)
        watchlist.replace(snapshot.watchlist)
        preferences.updateSettings(
            snapshot.settings.copy(
                resumeThresholdMs = snapshot.settings.resumeThresholdMs.coerceAtLeast(0),
            ),
        )
        preferences.setThemeMode(snapshot.themeMode)
        preferences.setShowLiveTab(snapshot.showLiveTab)
    }
}
