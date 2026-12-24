package com.cyj4215.libretvmobile.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppDestinationTest {
    @Test
    fun fromRoute_discover_returnsDiscover() {
        assertEquals(AppDestination.DISCOVER, AppDestination.fromRoute("discover"))
        assertEquals(AppDestination.DISCOVER, AppDestination.fromRoute("discover?tab=1"))
    }

    @Test
    fun fromRoute_searchAndProfileMapToTopLevelDestinations() {
        assertEquals(AppDestination.SEARCH, AppDestination.fromRoute("search?query={query}"))
        assertEquals(AppDestination.PROFILE, AppDestination.fromRoute("profile"))
        assertEquals(AppDestination.LIVE, AppDestination.fromRoute("live"))
    }

    @Test
    fun fromRoute_animeMapsToTopLevelDestination() {
        assertEquals(AppDestination.ANIME, AppDestination.fromRoute("anime"))
        assertTrue(AppDestination.ANIME.isTopLevelRoute("anime"))
        assertNull(AppDestination.fromRoute("anime_detail/encoded"))
        assertNull(AppDestination.fromRoute("anime_find/encoded"))
        assertFalse(AppDestination.ANIME.isTopLevelRoute("anime_detail/encoded"))
    }

    @Test
    fun settingsRoute_isNotTopLevel() {
        assertNull(AppDestination.fromRoute("settings"))
        assertFalse(AppDestination.PROFILE.isTopLevelRoute("settings"))
    }

    @Test
    fun detailRoute_isNotTopLevel() {
        assertNull(AppDestination.fromRoute("detail/encoded"))
        assertFalse(AppDestination.DISCOVER.isTopLevelRoute("detail/encoded"))
    }
}
