package com.cyj4215.libretvmobile.data.local

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class SourceHealthStoreTest {
    @Test
    fun recordSuccess_setsCheckedAndSuccessTimes() = runTest {
        val store = createStore()

        store.recordSuccess("source-a", at = 1_000L)

        val health = store.health.first().getValue("source-a")
        assertEquals(1_000L, health.lastCheckedAt)
        assertEquals(1_000L, health.lastSuccessAt)
        assertNull(health.lastFailureKind)
        assertEquals(0, health.consecutiveFailures)
    }

    @Test
    fun recordFailure_incrementsConsecutiveFailures() = runTest {
        val store = createStore()

        store.recordFailure("source-a", kind = "timeout", at = 1_000L)
        store.recordFailure("source-a", kind = "timeout", at = 2_000L)

        val health = store.health.first().getValue("source-a")
        assertEquals(2_000L, health.lastCheckedAt)
        assertEquals("timeout", health.lastFailureKind)
        assertEquals(2, health.consecutiveFailures)
        assertNull(health.lastSuccessAt)
    }

    @Test
    fun recordFailureAfterSuccess_preservesLastSuccess() = runTest {
        val store = createStore()

        store.recordSuccess("source-a", at = 1_000L)
        store.recordFailure("source-a", kind = "http_500", at = 2_000L)

        val health = store.health.first().getValue("source-a")
        assertEquals(1_000L, health.lastSuccessAt)
        assertEquals(2_000L, health.lastCheckedAt)
        assertEquals("http_500", health.lastFailureKind)
        assertEquals(1, health.consecutiveFailures)
    }

    @Test
    fun recordSuccess_resetsConsecutiveFailures() = runTest {
        val store = createStore()
        store.recordFailure("source-a", kind = "timeout", at = 1_000L)
        store.recordFailure("source-a", kind = "timeout", at = 2_000L)

        store.recordSuccess("source-a", at = 3_000L)

        val health = store.health.first().getValue("source-a")
        assertEquals(0, health.consecutiveFailures)
        assertNull(health.lastFailureKind)
        assertEquals(3_000L, health.lastSuccessAt)
    }

    @Test
    fun clear_removesAllHealth() = runTest {
        val store = createStore()
        store.recordSuccess("source-a", at = 1_000L)
        store.recordFailure("source-b", kind = "network", at = 2_000L)

        store.clear()

        assertTrue(store.health.first().isEmpty())
    }

    private fun TestScope.createStore(): SourceHealthStore {
        val dir = Files.createTempDirectory("source-health").toFile()
        val dataStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { File(dir, "health.preferences_pb") },
        )
        return SourceHealthStore(dataStore)
    }
}
