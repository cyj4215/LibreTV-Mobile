package com.cyj4215.libretvmobile.data.local

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.api.SourceOrigin
import com.cyj4215.libretvmobile.data.api.LiveChannel
import com.cyj4215.libretvmobile.data.api.LiveSourceConfig
import com.cyj4215.libretvmobile.data.api.RecommendPreference
import com.cyj4215.libretvmobile.data.api.RecommendSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AppPreferencesTest {
    @Test
    fun playbackSettings_defaultsMatchSpec() = runTest {
        val file = File.createTempFile("preferences-defaults", ".preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { file },
        )
        val preferences = AppPreferences(dataStore)

        val settings = preferences.settings.first()

        assertTrue(settings.autoplayNext)
        assertTrue(settings.resumeEnabled)
        assertEquals(5_000, settings.resumeThresholdMs)
    }

    @Test
    fun themeMode_defaultsToPaper() = runTest {
        val file = File.createTempFile("preferences-theme-default", ".preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { file },
        )
        val preferences = AppPreferences(dataStore)

        assertEquals(ThemeMode.PAPER, preferences.themeMode.first())
    }

    @Test
    fun themeMode_roundTripsInk() = runTest {
        val file = File.createTempFile("preferences-theme-roundtrip", ".preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { file },
        )
        val preferences = AppPreferences(dataStore)

        preferences.setThemeMode(ThemeMode.INK)

        assertEquals(ThemeMode.INK, preferences.themeMode.first())
    }

    @Test
    fun showLiveTab_defaultsToHidden() = runTest {
        val file = File.createTempFile("preferences-live-tab-default", ".preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { file },
        )
        val preferences = AppPreferences(dataStore)

        assertFalse(preferences.showLiveTab.first())
    }

    @Test
    fun showLiveTab_roundTripsEnabled() = runTest {
        val file = File.createTempFile("preferences-live-tab-roundtrip", ".preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { file },
        )
        val preferences = AppPreferences(dataStore)

        preferences.setShowLiveTab(true)

        assertTrue(preferences.showLiveTab.first())
    }

    @Test
    fun recommendPreference_roundTripsDoubanSelection() = runTest {
        val file = File.createTempFile("preferences-recommend", ".preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { file },
        )
        val preferences = AppPreferences(dataStore)
        val preference = RecommendPreference(
            source = RecommendSource.DOUBAN,
            doubanType = "tv",
            doubanTag = "国产剧",
        )

        preferences.setRecommendPreference(preference)

        assertEquals(preference, preferences.recommendPreference.first())
    }

    @Test
    fun liveSource_roundTripsEpgAndEnabled() = runTest {
        val file = File.createTempFile("preferences-live-source", ".preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { file },
        )
        val preferences = AppPreferences(dataStore)
        val source = LiveSourceConfig(
            id = "live-id",
            key = "live_0",
            name = "央视直播",
            url = "https://live.example/list.m3u",
            epg = "https://live.example/epg.xml",
            enabled = false,
            origins = setOf(SourceOrigin.SERVER_DEFAULT, SourceOrigin.MANUAL),
            sortOrder = 4,
        )

        preferences.setLiveSources(listOf(source))

        assertEquals(listOf(source), preferences.liveSources.first())
    }

    @Test
    fun liveSource_roundTripsDirectOriginAndSubscriptionUrl() = runTest {
        val file = File.createTempFile("preferences-live-direct", ".preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { file },
        )
        val preferences = AppPreferences(dataStore)
        val source = LiveSourceConfig(
            id = "direct-live-id",
            key = "direct-live-id",
            name = "直连直播",
            url = "https://live.example/direct.m3u8/",
            epg = "https://live.example/epg.xml",
            enabled = false,
            origins = setOf(SourceOrigin.DIRECT),
            sortOrder = 2,
            subscriptionUrl = "https://subs.example.com/list.json",
        )

        preferences.setLiveSources(listOf(source))

        assertEquals(listOf(source), preferences.liveSources.first())
    }

    @Test
    fun liveSource_decodesLegacyJsonWithoutSubscriptionUrlAsEmpty() = runTest {
        val file = File.createTempFile("preferences-live-legacy", ".preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { file },
        )
        val preferences = AppPreferences(dataStore)
        val legacy = LiveSourceCodec.encodeSources(
            listOf(
                LiveSourceConfig(
                    id = "legacy",
                    key = "legacy",
                    name = "旧直播",
                    url = "https://live.example/legacy.m3u",
                    origins = setOf(SourceOrigin.SERVER_DEFAULT),
                    sortOrder = 1,
                ),
            ),
        )
        assertEquals(false, legacy.contains("subscriptionUrl"))

        val decoded = LiveSourceCodec.decodeSources(legacy).single()
        assertEquals("", decoded.subscriptionUrl)
        assertEquals(setOf(SourceOrigin.SERVER_DEFAULT), decoded.origins)
    }

    @Test
    fun liveFavoritesAndLastChannel_roundTrip() = runTest {
        val file = File.createTempFile("preferences-live-state", ".preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { file },
        )
        val preferences = AppPreferences(dataStore)
        val channel = LiveChannel(
            id = "cctv1",
            name = "CCTV-1",
            url = "https://live.example/cctv1.m3u8",
            group = "央视",
            tvgId = "cctv1",
        )

        preferences.setLiveFavorites(setOf(channel.url))
        preferences.setLastLiveChannel(channel)

        assertEquals(setOf(channel.url), preferences.liveFavorites.first())
        assertEquals(channel, preferences.lastLiveChannel.first())
    }

    @Test
    fun setServerProfile_roundTripsVersionAndCapabilities() = runTest {
        val file = File.createTempFile("preferences-profile", ".preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { file },
        )
        val preferences = AppPreferences(dataStore)
        val profile = ServerProfile(
            version = "2.25.0",
            capabilities = ServerCapabilities(
                hasDiscoveryDefaults = true,
                hasLiveSources = true,
                hasSubscriptions = false,
            ),
            lastCheckedAt = 1_000L,
        )

        preferences.setServerProfile(profile)

        assertEquals(profile, preferences.serverProfile.first())
    }

    @Test
    fun clearServerConfig_clearsServerProfile() = runTest {
        val file = File.createTempFile("preferences-profile-clear", ".preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { file },
        )
        val preferences = AppPreferences(dataStore)
        preferences.setServerUrl("https://tv.example.com")
        preferences.setServerProfile(
            ServerProfile(
                version = "2.25.0",
                capabilities = ServerCapabilities(false, false, false),
                lastCheckedAt = 1_000L,
            ),
        )

        preferences.clearServerConfig()

        assertNull(preferences.serverProfile.first())
    }

    @Test
    fun sourceList_roundTripsOriginEnableStateAndOrder() = runTest {
        val file = File.createTempFile("preferences-sources", ".preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { file },
        )
        val preferences = AppPreferences(dataStore)
        val source = SourceConfig(
            id = "stable-id",
            key = "custom_1",
            name = "测试源",
            url = "https://source.example.com/api.php/provide/vod",
            detail = "https://source.example.com",
            isAdult = false,
            enabled = false,
            origins = setOf(SourceOrigin.SERVER_SUBSCRIPTION, SourceOrigin.MANUAL),
            sortOrder = 9,
        )

        preferences.setSources(listOf(source))

        assertEquals(listOf(source), preferences.sources.first())
        assertFalse(preferences.sources.first().single().enabled)
        assertEquals(9, preferences.sources.first().single().sortOrder)
    }
}
