package com.cyj4215.libretvmobile.data.transfer

import com.cyj4215.libretvmobile.data.api.LiveSourceConfig
import com.cyj4215.libretvmobile.data.api.RecommendPreference
import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.direct.DirectSubscription
import com.cyj4215.libretvmobile.data.local.HistoryEntry
import com.cyj4215.libretvmobile.data.local.PlaybackSettings
import com.cyj4215.libretvmobile.data.local.ThemeMode
import com.cyj4215.libretvmobile.data.local.WatchlistEntry

data class LocalDataSnapshot(
    val version: Int = 1,
    val sources: List<SourceConfig> = emptyList(),
    val liveSources: List<LiveSourceConfig> = emptyList(),
    val history: List<HistoryEntry> = emptyList(),
    val watchlist: List<WatchlistEntry> = emptyList(),
    val settings: PlaybackSettings = PlaybackSettings(),
    val themeMode: ThemeMode = ThemeMode.PAPER,
    val showLiveTab: Boolean = false,
    val progress: Map<String, Long> = emptyMap(),
    val recommendPreference: RecommendPreference? = null,
    val directSubscriptions: List<DirectSubscription> = emptyList(),
)
