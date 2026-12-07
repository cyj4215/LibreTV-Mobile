package com.cyj4215.libretvmobile.data.local

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.api.SourceOrigin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
