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

class WatchlistStoreTest {
    @Test
    fun upsert_addsEntry() = runTest {
        val store = createStore()

        store.upsert(entry(id = "source-a|1", title = "剧集 A"))

        val entries = store.entries.first()
        assertEquals(1, entries.size)
        assertEquals("剧集 A", entries.single().title)
        assertEquals(WatchlistStatus.WANT_TO_WATCH, entries.single().status)
    }

    @Test
    fun upsert_sameIdReplacesOldEntry() = runTest {
        val store = createStore()
        store.upsert(
            entry(id = "source-a|1", title = "旧标题", addedAt = 100, updatedAt = 100),
        )

        store.upsert(
            entry(
                id = "source-a|1",
                title = "新标题",
                status = WatchlistStatus.WATCHING,
                addedAt = 900,
                updatedAt = 200,
            ),
        )

        val entries = store.entries.first()
        assertEquals(1, entries.size)
        assertEquals("新标题", entries.single().title)
        assertEquals(WatchlistStatus.WATCHING, entries.single().status)
        assertEquals(100L, entries.single().addedAt)
    }

    @Test
    fun setStatus_updatesStatus() = runTest {
        val store = createStore()
        store.upsert(entry(id = "source-a|1"))

        store.setStatus("source-a|1", WatchlistStatus.COMPLETED)

        assertEquals(WatchlistStatus.COMPLETED, store.entries.first().single().status)
    }

    @Test
    fun remove_deletesEntry() = runTest {
        val store = createStore()
        store.upsert(entry(id = "source-a|1"))
        store.upsert(entry(id = "source-b|2"))

        store.remove("source-a|1")

        assertEquals(listOf("source-b|2"), store.entries.first().map { it.id })
    }

    @Test
    fun entries_sortedByUpdatedAtDescending() = runTest {
        val store = createStore()

        store.upsert(entry(id = "older", updatedAt = 100))
        store.upsert(entry(id = "newer", updatedAt = 200))

        assertEquals(listOf("newer", "older"), store.entries.first().map { it.id })
    }

    @Test
    fun replace_replacesAllEntries() = runTest {
        val store = createStore()
        store.upsert(entry(id = "old"))

        store.replace(listOf(entry(id = "new", title = "新条目")))

        assertEquals(listOf("new"), store.entries.first().map { it.id })
        assertEquals("新条目", store.entries.first().single().title)
    }

    @Test
    fun entries_emptyWhenNothingStored() = runTest {
        val store = createStore()

        assertTrue(store.entries.first().isEmpty())
    }

    private fun TestScope.createStore(): WatchlistStore {
        val dir = Files.createTempDirectory("watchlist").toFile()
        val dataStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { File(dir, "watchlist.preferences_pb") },
        )
        return WatchlistStore(dataStore)
    }

    private fun entry(
        id: String,
        title: String = "测试剧集",
        status: WatchlistStatus = WatchlistStatus.WANT_TO_WATCH,
        addedAt: Long = 100,
        updatedAt: Long = 100,
    ): WatchlistEntry = WatchlistEntry(
        id = id,
        title = title,
        cover = "https://img.example.com/post.jpg",
        year = "2026",
        sourceId = "source-a",
        vodId = "1",
        status = status,
        addedAt = addedAt,
        updatedAt = updatedAt,
    )
}
