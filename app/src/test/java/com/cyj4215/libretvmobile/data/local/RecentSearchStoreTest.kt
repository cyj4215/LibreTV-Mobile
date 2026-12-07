package com.cyj4215.libretvmobile.data.local

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class RecentSearchStoreTest {
    @Test
    fun record_deduplicatesAndKeepsNewestFirst() = runTest {
        val store = createStore()

        store.record("繁花")
        store.record("三体")
        store.record("繁花")

        assertEquals(listOf("繁花", "三体"), store.queries.first())
    }

    @Test
    fun record_limitsToTenQueries() = runTest {
        val store = createStore()

        repeat(12) { index -> store.record("关键词$index") }

        val queries = store.queries.first()
        assertEquals(10, queries.size)
        assertEquals("关键词11", queries.first())
        assertEquals("关键词2", queries.last())
    }

    @Test
    fun record_trimsAndIgnoresBlankQueries() = runTest {
        val store = createStore()

        store.record("  繁花  ")
        store.record("   ")

        assertEquals(listOf("繁花"), store.queries.first())
    }

    @Test
    fun remove_deletesSingleQuery() = runTest {
        val store = createStore()
        store.record("繁花")
        store.record("三体")

        store.remove("繁花")

        assertEquals(listOf("三体"), store.queries.first())
    }

    @Test
    fun clear_removesAllQueries() = runTest {
        val store = createStore()
        store.record("繁花")
        store.record("三体")

        store.clear()

        assertTrue(store.queries.first().isEmpty())
    }

    private fun TestScope.createStore(): RecentSearchStore {
        val dir = Files.createTempDirectory("recent-searches").toFile()
        val dataStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { File(dir, "recent_searches.preferences_pb") },
        )
        return RecentSearchStore(dataStore)
    }
}
