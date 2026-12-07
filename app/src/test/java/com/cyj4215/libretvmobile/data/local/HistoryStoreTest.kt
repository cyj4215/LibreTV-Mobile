package com.cyj4215.libretvmobile.data.local

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.cyj4215.libretvmobile.data.api.SourceConfig
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.nio.file.Files

class HistoryStoreTest {
    @Test
    fun replace_replacesAllEntries() = runTest {
        val store = createStore()
        store.upsert(entry(vodId = "old"))

        store.replace(listOf(entry(vodId = "new")))

        assertEquals(listOf("new"), store.history.first().map { it.vodId })
    }

    @Test
    fun replace_withEmptyList_clearsHistory() = runTest {
        val store = createStore()
        store.upsert(entry(vodId = "old"))

        store.replace(emptyList())

        assertEquals(emptyList<String>(), store.history.first().map { it.vodId })
    }

    @Test
    fun remove_deletesEntryAndKeepsOthers() = runTest {
        val store = createStore()
        store.upsert(entry(vodId = "keep"))
        store.upsert(entry(vodId = "drop"))

        store.remove(entry(vodId = "drop"))

        assertEquals(listOf("keep"), store.history.first().map { it.vodId })
    }

    private fun TestScope.createStore(): HistoryStore {
        val dir = Files.createTempDirectory("history").toFile()
        val dataStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { File(dir, "history.preferences_pb") },
        )
        return HistoryStore(dataStore)
    }

    private fun entry(vodId: String): HistoryEntry = HistoryEntry(
        title = "测试历史",
        cover = "",
        source = SourceConfig(
            id = "source",
            name = "测试源",
            url = "https://source.example.com/api.php/provide/vod",
        ),
        vodId = vodId,
        episodes = listOf("https://cdn.example.com/$vodId.m3u8"),
        episodeIndex = 0,
        positionMs = 10_000,
        durationMs = 100_000,
        updatedAt = 1,
    )
}
