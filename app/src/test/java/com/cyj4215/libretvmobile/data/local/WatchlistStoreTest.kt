package com.cyj4215.libretvmobile.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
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
    fun upsert_addsEntryWithCanonicalId() = runTest {
        val store = WatchlistStore(createDataStore())

        store.upsert(entry(id = "source-a|1", title = "剧集 A"))

        val entries = store.entries.first()
        assertEquals(1, entries.size)
        assertEquals(watchlistCanonicalId("剧集 A"), entries.single().id)
        assertEquals("剧集 A", entries.single().title)
        assertEquals(WatchlistStatus.WANT_TO_WATCH, entries.single().status)
    }

    @Test
    fun upsert_crossSourceSameTitle_mergesIntoOneEntry() = runTest {
        val dataStore = createDataStore()
        val store = WatchlistStore(dataStore)
        store.upsert(
            entry(
                id = "source-a|1",
                title = "剧集 A",
                sourceId = "source-a",
                vodId = "1",
                cover = "old.jpg",
                addedAt = 100,
                updatedAt = 100,
            ),
        )

        store.upsert(
            entry(
                id = "source-b|2",
                title = "剧集 A",
                sourceId = "source-b",
                vodId = "2",
                cover = "new.jpg",
                status = WatchlistStatus.WATCHING,
                addedAt = 900,
                updatedAt = 200,
            ),
        )

        val entry = store.entries.first().single()
        assertEquals(watchlistCanonicalId("剧集 A"), entry.id)
        assertEquals("source-b", entry.sourceId)
        assertEquals("2", entry.vodId)
        assertEquals("new.jpg", entry.cover)
        assertEquals(WatchlistStatus.WATCHING, entry.status)
        assertEquals(100L, entry.addedAt)
        assertEquals(200L, entry.updatedAt)
        assertEquals(1, dataStore.rawEntries().size)
        assertEquals(watchlistCanonicalId("剧集 A"), dataStore.rawEntries().single().id)
    }

    @Test
    fun upsert_differentTitlesStaySeparate() = runTest {
        val store = WatchlistStore(createDataStore())
        store.upsert(entry(id = "source-a|1", title = "剧集 A"))
        store.upsert(entry(id = "source-a|2", title = "剧集 B"))

        val ids = store.entries.first().map { it.id }.toSet()
        assertEquals(
            setOf(watchlistCanonicalId("剧集 A"), watchlistCanonicalId("剧集 B")),
            ids,
        )
    }

    @Test
    fun sameTitleDifferentYears_stillMerged() = runTest {
        val store = WatchlistStore(createDataStore())
        store.upsert(entry(id = "source-a|1", title = "同名剧", year = "2024", addedAt = 100, updatedAt = 100))
        store.upsert(entry(id = "source-b|2", title = "同名剧", year = "2025", addedAt = 200, updatedAt = 200))

        val entry = store.entries.first().single()
        assertEquals(watchlistCanonicalId("同名剧"), entry.id)
        assertEquals("2025", entry.year)
        assertEquals(100L, entry.addedAt)
    }

    @Test
    fun upsert_titleVariants_mergeByNormalizedTitle() = runTest {
        val store = WatchlistStore(createDataStore())
        store.upsert(entry(id = "source-a|1", title = "剧集 A", addedAt = 100, updatedAt = 100))
        store.upsert(entry(id = "source-b|2", title = "剧集Ａ", addedAt = 200, updatedAt = 200))

        val entry = store.entries.first().single()
        assertEquals(watchlistCanonicalId("剧集A"), entry.id)
        assertEquals("剧集Ａ", entry.title)
        assertEquals(100L, entry.addedAt)
    }

    @Test
    fun legacyDuplicatesOnRead_mergeKeepingLatestAndEarliestAdded() = runTest {
        val dataStore = createDataStore()
        dataStore.seedRaw(
            listOf(
                entry(
                    id = "source-a|1",
                    title = "剧集 A",
                    sourceId = "source-a",
                    vodId = "1",
                    cover = "old.jpg",
                    addedAt = 50,
                    updatedAt = 100,
                ),
                entry(
                    id = "source-b|2",
                    title = "剧集 A",
                    sourceId = "source-b",
                    vodId = "2",
                    cover = "new.jpg",
                    status = WatchlistStatus.WATCHING,
                    addedAt = 80,
                    updatedAt = 300,
                ),
                entry(id = "source-c|1", title = "剧集 B", addedAt = 10, updatedAt = 200),
            ),
        )
        val store = WatchlistStore(dataStore)

        val entries = store.entries.first()

        assertEquals(2, entries.size)
        val merged = entries.first { it.title == "剧集 A" }
        assertEquals(watchlistCanonicalId("剧集 A"), merged.id)
        assertEquals(WatchlistStatus.WATCHING, merged.status)
        assertEquals(50L, merged.addedAt)
        assertEquals(300L, merged.updatedAt)
        assertEquals("new.jpg", merged.cover)
        assertEquals("source-b", merged.sourceId)
        assertEquals("2", merged.vodId)
        val other = entries.first { it.title == "剧集 B" }
        assertEquals(watchlistCanonicalId("剧集 B"), other.id)
        assertEquals(10L, other.addedAt)
        // Reading merges in memory without rewriting legacy storage.
        assertEquals(3, dataStore.rawEntries().size)
    }

    @Test
    fun setStatus_withLegacyId_updatesTitleGroupAndCleansStorage() = runTest {
        val dataStore = createDataStore()
        dataStore.seedRaw(
            listOf(
                entry(id = "source-a|1", title = "剧集 A", addedAt = 50, updatedAt = 100),
                entry(id = "source-a|2", title = "剧集 A", addedAt = 80, updatedAt = 300),
                entry(id = "source-b|1", title = "剧集 B", addedAt = 10, updatedAt = 200),
            ),
        )
        val store = WatchlistStore(dataStore)

        store.setStatus("source-a|2", WatchlistStatus.COMPLETED)

        val entries = store.entries.first()
        assertEquals(2, entries.size)
        val merged = entries.first { it.title == "剧集 A" }
        assertEquals(watchlistCanonicalId("剧集 A"), merged.id)
        assertEquals(WatchlistStatus.COMPLETED, merged.status)
        assertEquals(50L, merged.addedAt)
        assertEquals(listOf(watchlistCanonicalId("剧集 A"), watchlistCanonicalId("剧集 B")), dataStore.rawEntries().map { it.id }.sorted())
    }

    @Test
    fun setStatus_withCanonicalId_updatesLegacyGroup() = runTest {
        val dataStore = createDataStore()
        dataStore.seedRaw(
            listOf(
                entry(id = "source-a|1", title = "剧集 A", addedAt = 50, updatedAt = 100),
                entry(id = "source-b|2", title = "剧集 A", addedAt = 80, updatedAt = 300),
            ),
        )
        val store = WatchlistStore(dataStore)

        store.setStatus(watchlistCanonicalId("剧集 A"), WatchlistStatus.WATCHING)

        val merged = store.entries.first().single()
        assertEquals(watchlistCanonicalId("剧集 A"), merged.id)
        assertEquals(WatchlistStatus.WATCHING, merged.status)
        assertEquals(50L, merged.addedAt)
        assertEquals(1, dataStore.rawEntries().size)
        assertEquals(watchlistCanonicalId("剧集 A"), dataStore.rawEntries().single().id)
    }

    @Test
    fun remove_withLegacyId_removesWholeTitleGroup() = runTest {
        val dataStore = createDataStore()
        dataStore.seedRaw(
            listOf(
                entry(id = "source-a|1", title = "剧集 A", addedAt = 50, updatedAt = 100),
                entry(id = "source-a|2", title = "剧集 A", addedAt = 80, updatedAt = 300),
                entry(id = "source-b|1", title = "剧集 B", addedAt = 10, updatedAt = 200),
            ),
        )
        val store = WatchlistStore(dataStore)

        store.remove("source-a|2")

        val entries = store.entries.first()
        assertEquals(1, entries.size)
        assertEquals(watchlistCanonicalId("剧集 B"), entries.single().id)
        assertEquals(listOf(watchlistCanonicalId("剧集 B")), dataStore.rawEntries().map { it.id })
    }

    @Test
    fun remove_withCanonicalId_removesLegacyGroup() = runTest {
        val dataStore = createDataStore()
        dataStore.seedRaw(
            listOf(
                entry(id = "source-a|1", title = "剧集 A", addedAt = 50, updatedAt = 100),
                entry(id = "source-a|2", title = "剧集 A", addedAt = 80, updatedAt = 300),
                entry(id = "source-b|1", title = "剧集 B", addedAt = 10, updatedAt = 200),
            ),
        )
        val store = WatchlistStore(dataStore)

        store.remove(watchlistCanonicalId("剧集 A"))

        assertEquals(listOf(watchlistCanonicalId("剧集 B")), store.entries.first().map { it.id })
        assertEquals(1, dataStore.rawEntries().size)
        assertEquals(watchlistCanonicalId("剧集 B"), dataStore.rawEntries().single().id)
    }

    @Test
    fun remove_lastEntryClearsStorage() = runTest {
        val dataStore = createDataStore()
        val store = WatchlistStore(dataStore)
        store.upsert(entry(id = "source-a|1", title = "剧集 A"))

        store.remove(watchlistCanonicalId("剧集 A"))

        assertTrue(store.entries.first().isEmpty())
        assertTrue(dataStore.rawEntries().isEmpty())
    }

    @Test
    fun entries_sortedByUpdatedAtDescending() = runTest {
        val store = WatchlistStore(createDataStore())

        store.upsert(entry(id = "source-a|1", title = "剧集一", updatedAt = 100))
        store.upsert(entry(id = "source-b|1", title = "剧集二", updatedAt = 200))

        assertEquals(
            listOf(watchlistCanonicalId("剧集二"), watchlistCanonicalId("剧集一")),
            store.entries.first().map { it.id },
        )
    }

    @Test
    fun replace_mergesDuplicatesAndCanonicalizes() = runTest {
        val dataStore = createDataStore()
        val store = WatchlistStore(dataStore)
        store.upsert(entry(id = "source-a|1", title = "旧条目"))

        store.replace(
            listOf(
                entry(id = "source-a|1", title = "剧集 A", addedAt = 100, updatedAt = 100, cover = "old.jpg"),
                entry(
                    id = "source-b|2",
                    title = "剧集 A",
                    status = WatchlistStatus.WATCHING,
                    addedAt = 50,
                    updatedAt = 200,
                    cover = "new.jpg",
                ),
                entry(id = "source-c|1", title = "剧集 B", addedAt = 10, updatedAt = 150),
            ),
        )

        val entries = store.entries.first()
        assertEquals(2, entries.size)
        val merged = entries.first { it.title == "剧集 A" }
        assertEquals(watchlistCanonicalId("剧集 A"), merged.id)
        assertEquals(WatchlistStatus.WATCHING, merged.status)
        assertEquals(50L, merged.addedAt)
        assertEquals("new.jpg", merged.cover)
        val other = entries.first { it.title == "剧集 B" }
        assertEquals(watchlistCanonicalId("剧集 B"), other.id)
        assertEquals(2, dataStore.rawEntries().size)
        assertEquals(
            setOf(watchlistCanonicalId("剧集 A"), watchlistCanonicalId("剧集 B")),
            dataStore.rawEntries().map { it.id }.toSet(),
        )
    }

    @Test
    fun entries_emptyWhenNothingStored() = runTest {
        val store = WatchlistStore(createDataStore())

        assertTrue(store.entries.first().isEmpty())
    }

    private fun TestScope.createDataStore(): DataStore<Preferences> {
        val dir = Files.createTempDirectory("watchlist").toFile()
        return PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { File(dir, "watchlist.preferences_pb") },
        )
    }

    private suspend fun DataStore<Preferences>.seedRaw(entries: List<WatchlistEntry>) {
        edit { it[ENTRIES_KEY] = WatchlistCodec.encode(entries) }
    }

    private suspend fun DataStore<Preferences>.rawEntries(): List<WatchlistEntry> =
        WatchlistCodec.decode(data.first()[ENTRIES_KEY].orEmpty())

    private fun entry(
        id: String,
        title: String = "测试剧集",
        sourceId: String = "source-a",
        vodId: String = "1",
        cover: String = "https://img.example.com/post.jpg",
        year: String = "2026",
        status: WatchlistStatus = WatchlistStatus.WANT_TO_WATCH,
        addedAt: Long = 100,
        updatedAt: Long = 100,
    ): WatchlistEntry = WatchlistEntry(
        id = id,
        title = title,
        cover = cover,
        year = year,
        sourceId = sourceId,
        vodId = vodId,
        status = status,
        addedAt = addedAt,
        updatedAt = updatedAt,
    )

    private companion object {
        val ENTRIES_KEY = stringPreferencesKey("entries")
    }
}
