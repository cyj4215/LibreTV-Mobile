package com.cyj4215.libretvmobile.data.transfer

import com.cyj4215.libretvmobile.data.local.AppPreferences
import com.cyj4215.libretvmobile.data.local.HistoryActions
import com.cyj4215.libretvmobile.data.local.PlaybackSettings
import com.cyj4215.libretvmobile.data.local.ThemeMode
import com.cyj4215.libretvmobile.data.local.WatchlistActions
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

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
        recommendPreference = preferences.recommendPreference.first(),
        directSubscriptions = preferences.directSubscriptions.first(),
    )

    override suspend fun import(snapshot: LocalDataSnapshot) {
        // Snapshot everything first so a failed write can restore the stores written so far.
        val rollbackSnapshot = export()
        val undoSteps = mutableListOf<suspend () -> Unit>()
        try {
            preferences.setSources(snapshot.sources)
            undoSteps += { preferences.setSources(rollbackSnapshot.sources) }
            preferences.setLiveSources(snapshot.liveSources)
            undoSteps += { preferences.setLiveSources(rollbackSnapshot.liveSources) }
            preferences.setDirectSubscriptions(snapshot.directSubscriptions)
            undoSteps += {
                preferences.setDirectSubscriptions(rollbackSnapshot.directSubscriptions)
            }
            history.replace(snapshot.history)
            undoSteps += { history.replace(rollbackSnapshot.history) }
            history.replaceProgress(snapshot.progress)
            undoSteps += { history.replaceProgress(rollbackSnapshot.progress) }
            watchlist.replace(snapshot.watchlist)
            undoSteps += { watchlist.replace(rollbackSnapshot.watchlist) }
            preferences.updateSettings(
                snapshot.settings.copy(
                    resumeThresholdMs = snapshot.settings.resumeThresholdMs.coerceAtLeast(0),
                ),
            )
            undoSteps += { preferences.updateSettings(rollbackSnapshot.settings) }
            preferences.setThemeMode(snapshot.themeMode)
            undoSteps += { preferences.setThemeMode(rollbackSnapshot.themeMode) }
            snapshot.recommendPreference?.let { preference ->
                preferences.setRecommendPreference(preference)
                undoSteps += {
                    preferences.setRecommendPreference(rollbackSnapshot.recommendPreference)
                }
            }
            preferences.setShowLiveTab(snapshot.showLiveTab)
            undoSteps += { preferences.setShowLiveTab(rollbackSnapshot.showLiveTab) }
        } catch (error: Throwable) {
            restoreUndoSteps(undoSteps, error)
            throw error
        }
    }

    /**
     * Best-effort rollback: every restoring write is attempted even if one fails, and
     * rollback failures are attached as suppressed so the import failure stays primary.
     */
    private suspend fun restoreUndoSteps(undoSteps: List<suspend () -> Unit>, cause: Throwable) {
        withContext(NonCancellable) {
            for (undo in undoSteps.asReversed()) {
                try {
                    undo()
                } catch (rollbackError: Throwable) {
                    cause.addSuppressed(rollbackError)
                }
            }
        }
    }
}
